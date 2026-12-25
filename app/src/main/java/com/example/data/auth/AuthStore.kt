package com.example.data.auth

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

class AuthStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("miku_auth_prefs", Context.MODE_PRIVATE)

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

    fun clearAccount() {
        prefs.edit().remove(KEY_ACCOUNT).apply()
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
