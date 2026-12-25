package com.example.data.auth

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface TokenCipher {
    fun encrypt(plaintext: String): String?
    fun decrypt(ciphertext: String): String?
}

/**
 * Encrypts sensitive account tokens using an AES-256-GCM key backed by AndroidKeyStore.
 * Never falls back to plaintext storage if the keystore is unavailable.
 */
class AndroidKeystoreTokenCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : TokenCipher {

    override fun encrypt(plaintext: String): String? {
        if (plaintext.isBlank()) return null
        return try {
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val plainBytes = plaintext.toByteArray(Charsets.UTF_8)
            val encryptedBytes = try {
                cipher.doFinal(plainBytes)
            } finally {
                plainBytes.fill(0)
            }
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
            "$ivB64:$dataB64"
        } catch (_: Exception) {
            null
        }
    }

    override fun decrypt(ciphertext: String): String? {
        val parts = ciphertext.split(':', limit = 2)
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return null
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val entry = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry ?: return null
            val secretKey = entry.secretKey ?: return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encryptedBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            if (iv.isEmpty() || encryptedBytes.size <= GCM_TAG_BYTES) return null

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(encryptedBytes)
            try {
                String(plainBytes, Charsets.UTF_8).takeIf { it.isNotBlank() }
            } finally {
                plainBytes.fill(0)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "miku_account_token_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
    }
}

class AuthStore(
    context: Context,
    private val tokenCipher: TokenCipher = AndroidKeystoreTokenCipher()
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("miku_auth_prefs", Context.MODE_PRIVATE)
    private val secureTokenPrefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("miku_secure_token_prefs", Context.MODE_PRIVATE)

    fun loadAccount(): AuthAccount? {
        val raw = prefs.getString(KEY_ACCOUNT, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val userId = obj.optString("userId")
            if (userId.isBlank()) return null
            val providerName = obj.optString("provider", AuthProvider.MIKU.name)
            val provider = AuthProvider.entries.firstOrNull { it.name == providerName }
                ?: AuthProvider.MIKU
            AuthAccount(
                provider = provider,
                userId = userId,
                name = obj.optString("name", "Miku User"),
                email = obj.optString("email", ""),
                photoUrl = obj.optString("photoUrl").takeIf { it.isNotBlank() },
                signedInAt = obj.optLong("signedInAt", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveAccount(account: AuthAccount) {
        val obj = JSONObject().apply {
            put("provider", account.provider.name)
            put("userId", account.userId)
            put("name", account.name)
            put("email", account.email)
            put("photoUrl", account.photoUrl.orEmpty())
            put("signedInAt", account.signedInAt)
        }
        prefs.edit().putString(KEY_ACCOUNT, obj.toString()).apply()
    }

    fun saveAccountToken(token: String): Boolean {
        val clean = token.trim()
        if (clean.isEmpty()) return false
        val encrypted = tokenCipher.encrypt(clean) ?: return false
        return secureTokenPrefs.edit().putString(KEY_ENCRYPTED_ACCOUNT_TOKEN, encrypted).commit()
    }

    fun loadAccountToken(): String? {
        val encrypted = secureTokenPrefs.getString(KEY_ENCRYPTED_ACCOUNT_TOKEN, null) ?: return null
        val decrypted = tokenCipher.decrypt(encrypted)?.trim()
        if (decrypted.isNullOrEmpty()) {
            // Clear unreadable/invalidated blob so the user cleanly signs in again.
            clearAccountToken()
            return null
        }
        return decrypted
    }

    fun clearAccountToken() {
        secureTokenPrefs.edit().remove(KEY_ENCRYPTED_ACCOUNT_TOKEN).commit()
    }

    fun clearAccount() {
        prefs.edit().remove(KEY_ACCOUNT).apply()
        clearAccountToken()
    }

    fun savePendingOAuthState(state: String) {
        prefs.edit()
            .putString(KEY_PENDING_STATE, state)
            .putLong(KEY_PENDING_TS, System.currentTimeMillis())
            .apply()
    }

    fun consumePendingOAuthState(): String? {
        val state = prefs.getString(KEY_PENDING_STATE, null)
        val ts = prefs.getLong(KEY_PENDING_TS, 0L)
        prefs.edit()
            .remove(KEY_PENDING_STATE)
            .remove(KEY_PENDING_TS)
            .apply()
        if (state.isNullOrBlank()) return null
        if (System.currentTimeMillis() - ts > 10 * 60_000L) return null
        return state
    }

    fun savePendingDriveAuth(state: String, key: String) {
        prefs.edit()
            .putString(KEY_DRIVE_PENDING_STATE, state)
            .putString(KEY_DRIVE_PENDING_KEY, key)
            .putLong(KEY_DRIVE_PENDING_TS, System.currentTimeMillis())
            .apply()
    }

    fun consumePendingDriveAuth(): Pair<String, String>? {
        val state = prefs.getString(KEY_DRIVE_PENDING_STATE, null)
        val key = prefs.getString(KEY_DRIVE_PENDING_KEY, null)
        val ts = prefs.getLong(KEY_DRIVE_PENDING_TS, 0L)
        prefs.edit()
            .remove(KEY_DRIVE_PENDING_STATE)
            .remove(KEY_DRIVE_PENDING_KEY)
            .remove(KEY_DRIVE_PENDING_TS)
            .apply()
        if (state.isNullOrBlank() || key.isNullOrBlank()) return null
        if (System.currentTimeMillis() - ts > 10 * 60_000L) return null
        return state to key
    }

    fun savePendingGoogleAuth(state: String, key: String) {
        prefs.edit()
            .putString(KEY_GOOGLE_PENDING_STATE, state)
            .putString(KEY_GOOGLE_PENDING_KEY, key)
            .putLong(KEY_GOOGLE_PENDING_TS, System.currentTimeMillis())
            .apply()
    }

    fun consumePendingGoogleAuth(): Pair<String, String>? {
        val state = prefs.getString(KEY_GOOGLE_PENDING_STATE, null)
        val key = prefs.getString(KEY_GOOGLE_PENDING_KEY, null)
        val ts = prefs.getLong(KEY_GOOGLE_PENDING_TS, 0L)
        prefs.edit()
            .remove(KEY_GOOGLE_PENDING_STATE)
            .remove(KEY_GOOGLE_PENDING_KEY)
            .remove(KEY_GOOGLE_PENDING_TS)
            .apply()
        if (state.isNullOrBlank() || key.isNullOrBlank()) return null
        if (System.currentTimeMillis() - ts > 10 * 60_000L) return null
        return state to key
    }

    companion object {
        private const val KEY_ACCOUNT = "signed_in_account_json"
        private const val KEY_ENCRYPTED_ACCOUNT_TOKEN = "encrypted_account_token_v1"
        private const val KEY_PENDING_STATE = "miku_oauth_state"
        private const val KEY_PENDING_TS = "miku_oauth_ts"
        private const val KEY_DRIVE_PENDING_STATE = "drive_oauth_state"
        private const val KEY_DRIVE_PENDING_KEY = "drive_oauth_key"
        private const val KEY_DRIVE_PENDING_TS = "drive_oauth_ts"
        private const val KEY_GOOGLE_PENDING_STATE = "google_oauth_state"
        private const val KEY_GOOGLE_PENDING_KEY = "google_oauth_key"
        private const val KEY_GOOGLE_PENDING_TS = "google_oauth_ts"
    }
}
