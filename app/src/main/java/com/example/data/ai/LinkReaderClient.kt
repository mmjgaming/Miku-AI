package com.example.data.ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI

data class ExtractedPage(
    val title: String,
    val url: String,
    val snippet: String
)

class LinkReaderClient(
    private val client: OkHttpClient,
    private val urlValidator: (String) -> URI? = { AiSecurity.validateFetchableExternalUrl(it) }
) {
    private val noRedirectClient: OkHttpClient = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val titleRegex = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val stripBlocksRegex = Regex("<(script|style|noscript|svg|header|footer|nav|iframe|object|embed)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val tagRegex = Regex("<[^>]+>")
    private val whitespaceRegex = Regex("\\s+")

    suspend fun readPage(url: String): ExtractedPage? = withContext(Dispatchers.IO) {
        var currentUrl = url
        try {
            repeat(MAX_REDIRECT_HOPS + 1) { hop ->
                val uri = urlValidator(currentUrl) ?: return@withContext null
                val request = Request.Builder()
                    .url(uri.toString())
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) MikuAI/1.0")
                    .header("Accept", "text/html,application/xhtml+xml,text/plain")
                    .get()
                    .build()

                noRedirectClient.newCall(request).execute().use { response ->
                    if (response.code in REDIRECT_CODES) {
                        if (hop >= MAX_REDIRECT_HOPS) return@withContext null
                        val location = response.header("Location")?.trim().orEmpty()
                        if (location.isBlank()) return@withContext null
                        currentUrl = uri.resolve(location).toString()
                        return@repeat
                    }
                    if (!response.isSuccessful) return@withContext null
                    val contentType = response.header("Content-Type").orEmpty().lowercase()
                    if (!contentType.contains("text") && !contentType.contains("html") && !contentType.contains("xml")) {
                        return@withContext null
                    }
                    val bodyStream = response.body?.byteStream() ?: return@withContext null
                    val bytes = AiSecurity.readBytesCapped(bodyStream, AiSecurity.MAX_LINK_RESPONSE_BYTES)
                    val raw = bytes.toString(Charsets.UTF_8)
                    if (raw.isBlank()) return@withContext null

                    val rawTitle = titleRegex.find(raw)?.groupValues?.getOrNull(1)
                        ?.let { decodeEntities(it) }
                        ?.replace(whitespaceRegex, " ")
                        ?.let { AiSecurity.sanitizeUntrustedContext(it, maxChars = 80) }
                        .orEmpty()
                        .ifBlank { uri.host.orEmpty().removePrefix("www.").take(80) }

                    val cleanedText = decodeEntities(
                        raw.replace(stripBlocksRegex, " ")
                            .replace(tagRegex, " ")
                    ).replace(whitespaceRegex, " ")
                        .let { AiSecurity.sanitizeUntrustedContext(it, maxChars = 2_400) }

                    return@withContext if (cleanedText.isBlank()) null
                    else ExtractedPage(title = rawTitle, url = uri.toString(), snippet = cleanedText)
                }
            }
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading link ${AiSecurity.safeLogOrigin(currentUrl)}", e)
            null
        }
    }

    private fun decodeEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")

    companion object {
        private const val TAG = "LinkReaderClient"
        private const val MAX_REDIRECT_HOPS = 3
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
