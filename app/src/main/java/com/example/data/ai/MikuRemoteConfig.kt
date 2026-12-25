package com.example.data.ai

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class RemoteConfigSnapshot(
    val chatUrl: String = MikuAiConfig.DEFAULT_CHAT_URL,
    val minRequiredVersion: String = MikuAiConfig.DEFAULT_MIN_REQUIRED_VERSION
)

object VersionComparator {
    fun parseNumericSegments(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.').map { segment ->
            val digits = segment.trim().takeWhile { it.isDigit() }
            digits.toIntOrNull() ?: 0
        }
    }

    /**
     * Compares dotted version numbers segment by segment numerically
     * (for example, "10.9" is lower than "10.50").
     */
    fun isOlderThan(currentVersion: String, requiredVersion: String): Boolean {
        val currentParts = parseNumericSegments(currentVersion)
        val requiredParts = parseNumericSegments(requiredVersion)
        if (currentParts.isEmpty() || requiredParts.isEmpty()) return false
        val maxLen = maxOf(currentParts.size, requiredParts.size)
        for (i in 0 until maxLen) {
            val cur = currentParts.getOrElse(i) { 0 }
            val req = requiredParts.getOrElse(i) { 0 }
            if (cur != req) return cur < req
        }
        return false
    }
}

/**
 * Manages Firebase Remote Config keys:
 * - "chat_url" (default: [MikuAiConfig.DEFAULT_CHAT_URL])
 * - "min_required_version" (default: [MikuAiConfig.DEFAULT_MIN_REQUIRED_VERSION])
 */
object MikuRemoteConfig {

    @Volatile
    private var configured = false

    fun getChatUrl(): String {
        val raw = runCatching {
            val rc = Firebase.remoteConfig
            ensureDefaults(rc)
            rc.getString(MikuAiConfig.REMOTE_CONFIG_CHAT_URL_KEY)
        }.getOrNull().orEmpty()

        return AiSecurity.sanitizeHttpsUrlOrNull(raw) ?: MikuAiConfig.DEFAULT_CHAT_URL
    }

    fun getMinRequiredVersion(): String {
        val raw = runCatching {
            val rc = Firebase.remoteConfig
            ensureDefaults(rc)
            rc.getString(MikuAiConfig.REMOTE_CONFIG_MIN_REQUIRED_VERSION_KEY)
        }.getOrNull().orEmpty().trim()

        return if (VersionComparator.parseNumericSegments(raw).isNotEmpty()) {
            raw
        } else {
            MikuAiConfig.DEFAULT_MIN_REQUIRED_VERSION
        }
    }

    suspend fun refreshAll(): RemoteConfigSnapshot = withContext(Dispatchers.IO) {
        try {
            val rc = Firebase.remoteConfig
            ensureDefaults(rc)
            val minFetchSeconds = if (BuildConfig.DEBUG) 60L else 3_600L
            val settings = remoteConfigSettings {
                minimumFetchIntervalInSeconds = minFetchSeconds
            }
            rc.setConfigSettingsAsync(settings).await()
            rc.fetchAndActivate().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fall back to cached or default Remote Config values when offline/unavailable.
        }
        RemoteConfigSnapshot(
            chatUrl = getChatUrl(),
            minRequiredVersion = getMinRequiredVersion()
        )
    }

    suspend fun refresh(): String = refreshAll().chatUrl

    private fun ensureDefaults(rc: FirebaseRemoteConfig) {
        if (!configured) {
            synchronized(this) {
                if (!configured) {
                    rc.setDefaultsAsync(
                        mapOf(
                            MikuAiConfig.REMOTE_CONFIG_CHAT_URL_KEY to MikuAiConfig.DEFAULT_CHAT_URL,
                            MikuAiConfig.REMOTE_CONFIG_MIN_REQUIRED_VERSION_KEY to MikuAiConfig.DEFAULT_MIN_REQUIRED_VERSION
                        )
                    )
                    configured = true
                }
            }
        }
    }
}
