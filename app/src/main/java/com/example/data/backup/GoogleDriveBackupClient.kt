package com.example.data.backup

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.data.auth.AuthConfig
import com.example.data.auth.CustomTabHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class DriveAccessSession(
    val accessToken: String,
    val expiresAtMs: Long
) {
    fun isValid(nowMs: Long = System.currentTimeMillis()): Boolean =
        accessToken.isNotBlank() && nowMs < expiresAtMs
}

data class DriveBackupMetadata(
    val fileId: String,
    val name: String,
    val modifiedTime: String,
    val updatedExisting: Boolean
)

data class DriveBackupInfo(
    val fileId: String,
    val name: String,
    val modifiedTime: String,
    val sizeBytes: Long = 0L
)

sealed interface DriveAuthCallbackResult {
    data class Success(val session: DriveAccessSession) : DriveAuthCallbackResult
    data class Error(val message: String) : DriveAuthCallbackResult
}

sealed interface DriveApiResult<out T> {
    data class Success<T>(val data: T) : DriveApiResult<T>
    data object Unauthorized : DriveApiResult<Nothing>
    data class Error(val message: String) : DriveApiResult<Nothing>
}

class GoogleDriveBackupClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val apiBaseUrl: String = "https://www.googleapis.com"
) {
    private val secureRandom = SecureRandom()

    fun generateState(): String = randomBase64Url(32)

    fun generateKey(): String = randomBase64Url(32)

    private fun randomBase64Url(numBytes: Int): String {
        val bytes = ByteArray(numBytes)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(
            bytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    fun buildAuthorizeUrl(state: String, key: String): String {
        return Uri.parse(AuthConfig.DRIVE_AUTH_URL)
            .buildUpon()
            .appendQueryParameter("app_state", state)
            .appendQueryParameter("app_key", key)
            .build()
            .toString()
    }

    fun openCustomTab(context: Context, url: String): Boolean =
        CustomTabHelper.openUrl(context, url, httpsOnly = true)

    fun isDriveCallbackUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "com.aistudio.mikuai.qrvkzt") return false
        val path = uri.path?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        return path == "/drive" || path == "drive" || (host == "drive" && path.isEmpty())
    }

    fun handleCallback(
        callbackUri: Uri,
        expectedState: String,
        keyBase64Url: String,
        nowMs: Long = System.currentTimeMillis()
    ): DriveAuthCallbackResult {
        if (!isDriveCallbackUri(callbackUri)) {
            return DriveAuthCallbackResult.Error("Unexpected Google Drive callback link.")
        }

        val returnedState = callbackUri.getQueryParameter("state").orEmpty()
        if (returnedState.isBlank() || !constantTimeEquals(expectedState, returnedState)) {
            return DriveAuthCallbackResult.Error("Google Drive verification failed (invalid state).")
        }

        val errorParam = callbackUri.getQueryParameter("error")
        if (!errorParam.isNullOrBlank()) {
            return DriveAuthCallbackResult.Error(errorParam.trim())
        }

        val ivParam = callbackUri.getQueryParameter("iv").orEmpty().trim()
        val dataParam = callbackUri.getQueryParameter("data").orEmpty().trim()
        if (ivParam.isBlank() || dataParam.isBlank()) {
            return DriveAuthCallbackResult.Error("Google Drive callback was missing encrypted token data.")
        }

        val expiresInRaw = callbackUri.getQueryParameter("expires_in")?.trim()
        val expiresInSec = if (!expiresInRaw.isNullOrBlank()) {
            expiresInRaw.toLongOrNull()
                ?: return DriveAuthCallbackResult.Error("Invalid expires_in value from Google Drive.")
        } else {
            3600L
        }
        if (expiresInSec <= 0L) {
            return DriveAuthCallbackResult.Error("Google Drive token is already expired.")
        }

        return try {
            val keyBytes = decodeBase64Url(keyBase64Url)
            if (keyBytes.size != 32) {
                return DriveAuthCallbackResult.Error("Invalid encryption key length.")
            }
            val ivBytes = decodeBase64Url(ivParam)
            if (ivBytes.isEmpty()) {
                return DriveAuthCallbackResult.Error("Invalid initialization vector (iv).")
            }
            val cipherBytes = decodeBase64Url(dataParam)
            if (cipherBytes.size <= 16) {
                return DriveAuthCallbackResult.Error("Encrypted Drive token payload is malformed.")
            }

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val secretKey = SecretKeySpec(keyBytes, "AES")
            val gcmSpec = GCMParameterSpec(128, ivBytes)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec)
            val plainBytes = cipher.doFinal(cipherBytes)
            val accessToken = String(plainBytes, Charsets.UTF_8).trim()
            keyBytes.fill(0)
            plainBytes.fill(0)

            if (accessToken.isBlank()) {
                return DriveAuthCallbackResult.Error("Decrypted Google Drive token was empty.")
            }

            val ttlMs = if (expiresInSec > 10L) {
                (expiresInSec * 1000L) - 5_000L
            } else {
                expiresInSec * 1000L
            }
            DriveAuthCallbackResult.Success(
                DriveAccessSession(
                    accessToken = accessToken,
                    expiresAtMs = nowMs + ttlMs.coerceAtLeast(1_000L)
                )
            )
        } catch (_: Exception) {
            DriveAuthCallbackResult.Error("Could not decrypt Google Drive access token.")
        }
    }

    suspend fun uploadBackup(
        accessToken: String,
        backupJson: String
    ): DriveApiResult<DriveBackupMetadata> = withContext(Dispatchers.IO) {
        val existingId = when (val findResult = findBackupFileIdInternal(accessToken)) {
            is DriveApiResult.Success -> findResult.data
            is DriveApiResult.Unauthorized -> return@withContext DriveApiResult.Unauthorized
            is DriveApiResult.Error -> return@withContext findResult
        }

        val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        val request = if (!existingId.isNullOrBlank()) {
            val encodedId = URLEncoder.encode(existingId, "UTF-8")
            val url = "${apiBaseUrl.trimEnd('/')}/upload/drive/v3/files/$encodedId?uploadType=media&fields=id,name,modifiedTime"
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .patch(backupJson.toRequestBody(jsonMediaType))
                .build()
        } else {
            val metadataJson = JSONObject().apply {
                put("name", AuthConfig.DRIVE_BACKUP_FILENAME)
                put("parents", org.json.JSONArray().put("appDataFolder"))
            }.toString()
            val body = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadataJson.toRequestBody(jsonMediaType))
                .addPart(backupJson.toRequestBody(jsonMediaType))
                .build()
            val url = "${apiBaseUrl.trimEnd('/')}/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime"
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .post(body)
                .build()
        }

        executeDriveRequest(request) { responseBody ->
            val obj = JSONObject(responseBody)
            val id = obj.optString("id", existingId.orEmpty())
            val name = obj.optString("name", AuthConfig.DRIVE_BACKUP_FILENAME)
            val modifiedTime = obj.optString("modifiedTime", "")
            DriveBackupMetadata(
                fileId = id,
                name = name,
                modifiedTime = modifiedTime,
                updatedExisting = !existingId.isNullOrBlank()
            )
        }
    }

    suspend fun inspectBackup(accessToken: String): DriveApiResult<DriveBackupInfo?> =
        withContext(Dispatchers.IO) {
            findBackupInfoInternal(accessToken)
        }

    suspend fun downloadBackup(accessToken: String): DriveApiResult<String> = withContext(Dispatchers.IO) {
        val info = when (val findResult = findBackupInfoInternal(accessToken)) {
            is DriveApiResult.Success -> findResult.data
            is DriveApiResult.Unauthorized -> return@withContext DriveApiResult.Unauthorized
            is DriveApiResult.Error -> return@withContext findResult
        }

        if (info == null || info.fileId.isBlank()) {
            return@withContext DriveApiResult.Error(
                "No backup file (${AuthConfig.DRIVE_BACKUP_FILENAME}) found in Google Drive."
            )
        }

        val encodedId = URLEncoder.encode(info.fileId, "UTF-8")
        val url = "${apiBaseUrl.trimEnd('/')}/drive/v3/files/$encodedId?alt=media"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        executeDriveRequest(request) { responseBody ->
            if (responseBody.isBlank()) {
                throw IllegalStateException("Google Drive backup file is empty.")
            }
            responseBody
        }
    }

    private fun findBackupFileIdInternal(accessToken: String): DriveApiResult<String?> =
        when (val res = findBackupInfoInternal(accessToken)) {
            is DriveApiResult.Success -> DriveApiResult.Success(res.data?.fileId)
            is DriveApiResult.Unauthorized -> DriveApiResult.Unauthorized
            is DriveApiResult.Error -> res
        }

    private fun findBackupInfoInternal(accessToken: String): DriveApiResult<DriveBackupInfo?> {
        val query = "name='${AuthConfig.DRIVE_BACKUP_FILENAME}' and trashed=false"
        val url = Uri.parse("${apiBaseUrl.trimEnd('/')}/drive/v3/files")
            .buildUpon()
            .appendQueryParameter("spaces", "appDataFolder")
            .appendQueryParameter("q", query)
            .appendQueryParameter("orderBy", "modifiedTime desc")
            .appendQueryParameter("fields", "files(id,name,modifiedTime,size)")
            .appendQueryParameter("pageSize", "10")
            .build()
            .toString()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        return executeDriveRequest(request) { responseBody ->
            val obj = JSONObject(responseBody)
            val files = obj.optJSONArray("files")
            if (files == null || files.length() == 0) {
                null
            } else {
                val first = files.optJSONObject(0)
                val id = first?.optString("id")?.takeIf { it.isNotBlank() }
                if (first == null || id == null) {
                    null
                } else {
                    DriveBackupInfo(
                        fileId = id,
                        name = first.optString("name", AuthConfig.DRIVE_BACKUP_FILENAME),
                        modifiedTime = first.optString("modifiedTime", ""),
                        sizeBytes = first.optString("size").toLongOrNull() ?: 0L
                    )
                }
            }
        }
    }

    private inline fun <T> executeDriveRequest(
        request: Request,
        parser: (String) -> T
    ): DriveApiResult<T> {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (response.code == 401) {
                    return DriveApiResult.Unauthorized
                }
                if (!response.isSuccessful) {
                    return DriveApiResult.Error(parseDriveErrorMessage(response.code, rawBody))
                }
                DriveApiResult.Success(parser(rawBody))
            }
        } catch (e: IOException) {
            DriveApiResult.Error(e.localizedMessage ?: "Network error communicating with Google Drive.")
        } catch (e: Exception) {
            DriveApiResult.Error(e.localizedMessage ?: "Google Drive request failed.")
        }
    }

    private fun parseDriveErrorMessage(statusCode: Int, rawBody: String): String {
        val apiMessage = try {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
        return if (!apiMessage.isNullOrBlank()) {
            "Google Drive error ($statusCode): $apiMessage"
        } else {
            "Google Drive request failed (HTTP $statusCode)."
        }
    }

    private fun decodeBase64Url(value: String): ByteArray =
        Base64.decode(value.trim(), Base64.URL_SAFE or Base64.NO_WRAP)

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
