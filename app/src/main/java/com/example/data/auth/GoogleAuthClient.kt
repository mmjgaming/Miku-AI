package com.example.data.auth

import android.content.Context
import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Browser-based Google Sign-In using Custom Tabs and AES/GCM/NoPadding encrypted callback payload.
 */
class GoogleAuthClient {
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
        return Uri.parse(AuthConfig.GOOGLE_LOGIN_URL)
            .buildUpon()
            .appendQueryParameter("app_state", state)
            .appendQueryParameter("app_key", key)
            .build()
            .toString()
    }

    fun openCustomTab(context: Context, url: String): Boolean =
        CustomTabHelper.openUrl(context, url, httpsOnly = true)

    fun isGoogleCallbackUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "com.aistudio.mikuai.qrvkzt") return false
        val path = uri.path?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        return path == "/google" || path == "google" || (host == "google" && path.isEmpty())
    }

    fun handleCallback(
        callbackUri: Uri,
        expectedState: String,
        keyBase64Url: String
    ): AuthResult {
        if (!isGoogleCallbackUri(callbackUri)) {
            return AuthResult.Error("Google sign-in failed: unexpected callback link.")
        }

        val returnedState = callbackUri.getQueryParameter("state").orEmpty()
        if (returnedState.isBlank() || !constantTimeEquals(expectedState, returnedState)) {
            return AuthResult.Error("Google sign-in failed: invalid state.")
        }

        val errorParam = callbackUri.getQueryParameter("error")
        if (!errorParam.isNullOrBlank()) {
            return AuthResult.Error("Google sign-in failed: ${errorParam.trim()}")
        }

        val ivParam = callbackUri.getQueryParameter("iv").orEmpty().trim()
        val dataParam = callbackUri.getQueryParameter("data").orEmpty().trim()
        if (ivParam.isBlank() || dataParam.isBlank()) {
            return AuthResult.Error("Google sign-in failed: missing encrypted response.")
        }

        return try {
            val keyBytes = decodeBase64Url(keyBase64Url)
            if (keyBytes.size != 32) {
                return AuthResult.Error("Google sign-in failed: invalid key length.")
            }
            val ivBytes = decodeBase64Url(ivParam)
            if (ivBytes.isEmpty()) {
                keyBytes.fill(0)
                return AuthResult.Error("Google sign-in failed: invalid initialization vector.")
            }
            val cipherBytes = decodeBase64Url(dataParam)
            if (cipherBytes.size <= 16) {
                keyBytes.fill(0)
                return AuthResult.Error("Google sign-in failed: malformed payload.")
            }

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val secretKey = SecretKeySpec(keyBytes, "AES")
            val gcmSpec = GCMParameterSpec(128, ivBytes)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec)
            val plainBytes = cipher.doFinal(cipherBytes)
            val jsonText = String(plainBytes, Charsets.UTF_8)
            keyBytes.fill(0)
            plainBytes.fill(0)

            val obj = JSONObject(jsonText)
            val sub = obj.optString("sub").trim()
            if (sub.isBlank()) {
                return AuthResult.Error("Google sign-in failed: missing user ID (sub).")
            }
            val token = obj.optString("token").trim()
            if (token.isBlank()) {
                return AuthResult.Error("Google sign-in failed: missing account token.")
            }
            val email = obj.optString("email").trim()
            val name = obj.optString("name").trim().ifBlank { email.ifBlank { "Google User" } }

            AuthResult.Success(
                account = AuthAccount(
                    provider = AuthProvider.GOOGLE,
                    userId = sub,
                    name = name,
                    email = email
                ),
                accountToken = token
            )
        } catch (_: Exception) {
            AuthResult.Error("Google sign-in failed: could not decrypt user profile.")
        }
    }

    private fun decodeBase64Url(value: String): ByteArray =
        Base64.decode(value.trim(), Base64.URL_SAFE or Base64.NO_WRAP)

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }
}
