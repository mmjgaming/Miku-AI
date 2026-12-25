package com.example.data.ai

import com.example.BuildConfig

object MikuAiConfig {
    const val DEFAULT_CHAT_URL = "https://miku-ai.42web.io/app/secrets.php"
    const val REMOTE_CONFIG_CHAT_URL_KEY = "chat_url"
    const val REMOTE_CONFIG_MIN_REQUIRED_VERSION_KEY = "min_required_version"
    const val DEFAULT_MIN_REQUIRED_VERSION = "10.50"
    const val FORCE_UPDATE_URL = "https://github.com/mmjgaming/Miku-AI/releases/latest"
    const val TERMS_URL = "https://miku-ai.42web.io/#terms"

    const val AD_BANNER_ENDPOINT = "https://miku-ai.42web.io/ai/advataize.php"
    const val SERVER_BLOCKING_MESSAGE = "The server is blocking app requests"

    const val MAX_CHAT_MESSAGES = 8
    const val MAX_CHAT_IMAGES = 3
    const val MAX_INPUT_CHARS = 4_000
    const val MAX_IMAGE_DIMENSION_PX = 1_280
    const val MAX_IMAGE_DATA_URL_CHARS = 900_000
    const val CHAT_READ_TIMEOUT_SECONDS = 100L

    const val TAVILY_ENDPOINT = "https://api.tavily.com/search"
    const val LANGSEARCH_ENDPOINT = "https://api.langsearch.com/v1/web-search"

    const val SITE_URL = "https://miku-ai.42web.io"
    const val SITE_NAME = "Miku AI"
    const val SUPPORT_EMAIL = "support@mmjplaysyt.aleeas.com"

    const val MAX_REQUESTS_PER_MINUTE = 10
    const val MAX_SEARCHES_PER_MINUTE = 10
    const val SAFETY_BLOCK_MESSAGE =
        "Sorry, Miku AI cannot process requests related to hacking, fraud, or illegal activities."

    const val CHAT_DISCLAIMER =
        "Disclaimer: AI can make mistakes. Verify important info and consult a professional for medical, legal, or financial advice. Illegal use is strictly prohibited."

    const val LEGAL_CONSENT_LABEL = "I am 18 or older and accept the Terms"

    fun tavilyKey(): String = cleanSecret(BuildConfig.TAVILY_API_KEY)
    fun langSearchKey(): String = cleanSecret(BuildConfig.LANGSEARCH_API_KEY)

    private fun cleanSecret(raw: String): String =
        raw.trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .removePrefix("Bearer ")
            .removePrefix("bearer ")
            .trim()

    fun isKeyConfigured(key: String): Boolean =
        key.isNotBlank() && !key.startsWith("MY_")

    fun configuredSecretValues(): List<String> = listOf(
        tavilyKey(),
        langSearchKey()
    ).filter { isKeyConfigured(it) && it.length >= 6 }.distinct()

    val isTavilyConfigured: Boolean
        get() = isKeyConfigured(tavilyKey())

    val isLangSearchConfigured: Boolean
        get() = isKeyConfigured(langSearchKey())

    val isWebSearchConfigured: Boolean
        get() = isTavilyConfigured || isLangSearchConfigured

    val webSearchProviderLabel: String
        get() = when {
            isTavilyConfigured && isLangSearchConfigured -> "Tavily + LangSearch"
            isTavilyConfigured -> "Tavily"
            isLangSearchConfigured -> "LangSearch"
            else -> "Not configured"
        }
}
