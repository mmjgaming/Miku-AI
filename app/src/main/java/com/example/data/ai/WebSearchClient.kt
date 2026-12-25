package com.example.data.ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class WebSearchSnippet(
    val title: String,
    val url: String,
    val content: String
)

class WebSearchClient(
    private val client: OkHttpClient
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun search(query: String, maxResults: Int = 5): List<WebSearchSnippet> =
        withContext(Dispatchers.IO) {
            val cleaned = AiSecurity.sanitizeUserPrompt(query).take(400)
            if (cleaned.isEmpty() || !AiSecurity.checkMessageSafety(cleaned).isAllowed) {
                return@withContext emptyList()
            }

            if (MikuAiConfig.isTavilyConfigured) {
                try {
                    val results = searchTavily(cleaned, maxResults)
                    if (results.isNotEmpty()) return@withContext results
                } catch (e: Exception) {
                    Log.w(TAG, "Tavily search failed (${AiSecurity.sanitizeLogMessage(e.javaClass.simpleName)})")
                }
            }

            if (MikuAiConfig.isLangSearchConfigured) {
                try {
                    return@withContext searchLangSearch(cleaned, maxResults)
                } catch (e: Exception) {
                    Log.w(TAG, "LangSearch failed (${AiSecurity.sanitizeLogMessage(e.javaClass.simpleName)})")
                }
            }

            emptyList()
        }

    private fun searchTavily(query: String, maxResults: Int): List<WebSearchSnippet> {
        val body = JSONObject().apply {
            put("api_key", MikuAiConfig.tavilyKey())
            put("query", query)
            put("search_depth", "basic")
            put("max_results", maxResults)
            put("include_answer", false)
        }
        val request = Request.Builder()
            .url(MikuAiConfig.TAVILY_ENDPOINT)
            .post(body.toString().toRequestBody(jsonType))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Tavily HTTP ${response.code}")
            }
            val bodyStream = response.body?.byteStream() ?: return emptyList()
            val raw = AiSecurity.readBytesCapped(bodyStream, AiSecurity.MAX_SEARCH_RESPONSE_BYTES).toString(Charsets.UTF_8)
            val json = JSONObject(raw)
            val arr = json.optJSONArray("results") ?: JSONArray()
            return buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = AiSecurity.sanitizeUntrustedContext(item.optString("title"), maxChars = 120)
                    val safeUrl = AiSecurity.sanitizeExternalUrlOrNull(item.optString("url")) ?: continue
                    val content = AiSecurity.sanitizeUntrustedContext(item.optString("content"), maxChars = 360)
                    if (title.isNotEmpty() && content.isNotEmpty()) {
                        add(WebSearchSnippet(title, safeUrl, content))
                    }
                }
            }
        }
    }

    private fun searchLangSearch(query: String, maxResults: Int): List<WebSearchSnippet> {
        val body = JSONObject().apply {
            put("query", query)
            put("freshness", "noLimit")
            put("summary", true)
            put("count", maxResults)
        }
        val request = Request.Builder()
            .url(MikuAiConfig.LANGSEARCH_ENDPOINT)
            .header("Authorization", "Bearer ${MikuAiConfig.langSearchKey()}")
            .post(body.toString().toRequestBody(jsonType))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("LangSearch HTTP ${response.code}")
            }
            val bodyStream = response.body?.byteStream() ?: return emptyList()
            val raw = AiSecurity.readBytesCapped(bodyStream, AiSecurity.MAX_SEARCH_RESPONSE_BYTES).toString(Charsets.UTF_8)
            val root = JSONObject(raw)
            val data = root.optJSONObject("data") ?: root
            val webPages = data.optJSONObject("webPages")
            val values = webPages?.optJSONArray("value") ?: JSONArray()
            return buildList {
                for (i in 0 until values.length()) {
                    val item = values.optJSONObject(i) ?: continue
                    val title = AiSecurity.sanitizeUntrustedContext(item.optString("name"), maxChars = 120)
                    val safeUrl = AiSecurity.sanitizeExternalUrlOrNull(item.optString("url")) ?: continue
                    val snippetRaw = item.optString("summary").ifBlank { item.optString("snippet") }
                    val snippet = AiSecurity.sanitizeUntrustedContext(snippetRaw, maxChars = 360)
                    if (title.isNotEmpty() && snippet.isNotEmpty()) {
                        add(WebSearchSnippet(title, safeUrl, snippet))
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "WebSearchClient"
    }
}
