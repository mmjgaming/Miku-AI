package com.example.data.ai

import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AdBannerInfo(
    val text: String,
    val url: String?
)

sealed interface AdBannerFetchResult {
    data class Show(val banner: AdBannerInfo) : AdBannerFetchResult
    data object Hidden : AdBannerFetchResult
    data class Blocked(val message: String = MikuAiConfig.SERVER_BLOCKING_MESSAGE) : AdBannerFetchResult
    data object Failed : AdBannerFetchResult
}

/**
 * Fetches startup promotional banner configuration from [MikuAiConfig.AD_BANNER_ENDPOINT].
 * Strictly enforces HTTPS-only click destinations and surfaces HTML blocking responses.
 */
class AdBannerClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .retryOnConnectionFailure(true)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val endpointBaseUrl: String = MikuAiConfig.AD_BANNER_ENDPOINT
) {
    suspend fun fetchStartupBanner(
        appVersion: String = BuildConfig.VERSION_NAME
    ): AdBannerFetchResult = withContext(Dispatchers.IO) {
        try {
            val encodedVersion = URLEncoder.encode(appVersion.trim(), "UTF-8")
            val separator = if ('?' in endpointBaseUrl) "&" else "?"
            val requestUrl = "$endpointBaseUrl${separator}version=$encodedVersion"

            val request = Request.Builder()
                .url(requestUrl)
                .header("Accept", "application/json")
                .header("Referer", MikuAiConfig.SITE_URL)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                val contentType = response.header("Content-Type")
                val rawBody = response.body?.string().orEmpty()
                if (AiSecurity.isHtmlResponse(contentType, rawBody)) {
                    return@withContext AdBannerFetchResult.Blocked(MikuAiConfig.SERVER_BLOCKING_MESSAGE)
                }
                if (!response.isSuccessful || rawBody.isBlank()) {
                    return@withContext AdBannerFetchResult.Failed
                }

                val json = JSONObject(rawBody)
                val show = json.optBoolean("show", false)
                if (!show) {
                    return@withContext AdBannerFetchResult.Hidden
                }

                val text = AiSecurity.stripUnsafeControlChars(json.optString("text", "")).trim()
                if (text.isBlank()) {
                    return@withContext AdBannerFetchResult.Hidden
                }

                val safeHttpsUrl = AiSecurity.sanitizeHttpsUrlOrNull(json.optString("url", ""))
                AdBannerFetchResult.Show(
                    AdBannerInfo(
                        text = text,
                        url = safeHttpsUrl
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            AdBannerFetchResult.Failed
        }
    }
}
