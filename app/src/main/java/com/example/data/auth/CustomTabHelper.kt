package com.example.data.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import com.example.data.ai.AiSecurity

object CustomTabHelper {

    /**
     * Opens [url] in an Android Custom Tab (never a WebView).
     * When [httpsOnly] is true, validates that [url] uses https:// without embedded credentials.
     */
    fun openUrl(
        context: Context,
        url: String,
        httpsOnly: Boolean = true
    ): Boolean {
        val validated = if (httpsOnly) {
            AiSecurity.sanitizeHttpsUrlOrNull(url)
        } else {
            AiSecurity.sanitizeExternalUrlOrNull(url)
        } ?: return false

        val uri = Uri.parse(validated)
        return try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(context, uri)
            true
        } catch (_: Exception) {
            try {
                val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
