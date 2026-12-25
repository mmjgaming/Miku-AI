package com.example.data.ai

import com.example.data.model.ChatMessage
import com.example.data.model.MessageRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Sends chat requests to the Firebase Remote Config `chat_url` endpoint
 * (defaulting to [MikuAiConfig.DEFAULT_CHAT_URL]) using the strict server contract:
 *
 * POST JSON:
 * `{"token":"...","messages":[{"role":"user"|"assistant","content":"plain text"}],"images":["data:image/jpeg;base64,..."]}`
 * Response JSON:
 * `{"reply":"..."}` or `{"error":"..."}`
 */
class RemoteChatClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val urlValidator: (String) -> String? = AiSecurity::sanitizeHttpsUrlOrNull
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun sendChat(
        endpointUrl: String,
        history: List<ChatMessage>,
        prompt: String,
        imageDataUrls: List<String>,
        accountToken: String
    ): String = withContext(Dispatchers.IO) {
        val cleanToken = accountToken.trim()
        if (cleanToken.isEmpty()) {
            throw AiSecurity.AuthRequiredException()
        }

        val safePrompt = AiSecurity.sanitizeUserPrompt(prompt)
        if (!AiSecurity.checkMessageSafety(safePrompt).isAllowed) {
            throw AiSecurity.SafetyPolicyViolationException(AiSecurity.SAFETY_BLOCK_MESSAGE)
        }
        if (safePrompt.isBlank() && imageDataUrls.isEmpty()) {
            throw IOException("Message is empty or contains no readable text.")
        }

        val validatedUrl = urlValidator(endpointUrl)
            ?: throw IOException("Remote chat endpoint URL is invalid or insecure.")

        val effectivePrompt = safePrompt.ifBlank { "Analyze this image." }
        val messages = buildMessagesJson(
            history = history,
            prompt = effectivePrompt
        )
        val imagesArray = JSONArray().apply {
            imageDataUrls
                .asSequence()
                .filter {
                    it.startsWith("data:image/jpeg;base64,") &&
                        it.length < MikuAiConfig.MAX_IMAGE_DATA_URL_CHARS
                }
                .take(MikuAiConfig.MAX_CHAT_IMAGES)
                .forEach { put(it) }
        }

        val payload = JSONObject().apply {
            put("token", cleanToken)
            put("messages", messages)
            put("images", imagesArray)
        }

        val request = Request.Builder()
            .url(validatedUrl)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("Referer", MikuAiConfig.SITE_URL)
            .header("X-Title", MikuAiConfig.SITE_NAME)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val secretsToScrub = listOf(cleanToken)
        try {
            httpClient.newCall(request).execute().use { response ->
                val contentType = response.header("Content-Type")
                val rawBody = response.body?.string().orEmpty()
                if (AiSecurity.isHtmlResponse(contentType, rawBody)) {
                    throw IOException(MikuAiConfig.SERVER_BLOCKING_MESSAGE)
                }
                if (response.code == 401) {
                    throw AiSecurity.UnauthorizedException(
                        "Your session has expired. Please sign in again."
                    )
                }
                if (response.code == 403) {
                    val forbiddenMessage = extractErrorMessage(rawBody, secretsToScrub)
                        .ifBlank { "Access denied. Your account cannot send messages right now." }
                    throw AiSecurity.ForbiddenException(forbiddenMessage)
                }
                if (!response.isSuccessful) {
                    throw IOException(parseRemoteError(rawBody, response.code, secretsToScrub))
                }
                if (rawBody.isBlank()) {
                    throw IOException("Empty response from remote Miku chat server.")
                }

                val trimmed = rawBody.trim()
                val json = try {
                    JSONObject(trimmed)
                } catch (_: Exception) {
                    throw IOException("Invalid JSON response from Miku chat server.")
                }

                if (json.has("error") && !json.isNull("error")) {
                    val errMsg = extractErrorFromJson(json, secretsToScrub)
                    if (errMsg.isNotBlank()) {
                        throw IOException(errMsg.take(400))
                    }
                }

                val reply = AiSecurity.redactSecrets(json.optString("reply", ""), secretsToScrub).trim()
                if (reply.isBlank() || reply == "null") {
                    throw IOException("Remote Miku chat server returned an empty reply.")
                }
                reply
            }
        } catch (e: CancellationException) {
            throw e
        }
    }

    private fun buildMessagesJson(
        history: List<ChatMessage>,
        prompt: String
    ): JSONArray {
        val turns = mutableListOf<Pair<String, String>>()
        history.forEach { msg ->
            val isSafetyNotice = msg.content == AiSecurity.SAFETY_BLOCK_MESSAGE
            val isBlockedUser = msg.role == MessageRole.USER &&
                !AiSecurity.checkMessageSafety(msg.content).isAllowed
            val cleanContent = AiSecurity.stripUnsafeControlChars(msg.content).trim()
            if (cleanContent.isNotEmpty() && !msg.isError && !isSafetyNotice && !isBlockedUser) {
                val role = if (msg.role == MessageRole.USER) "user" else "assistant"
                turns.add(role to cleanContent.take(MikuAiConfig.MAX_INPUT_CHARS))
            }
        }
        turns.add("user" to prompt.take(MikuAiConfig.MAX_INPUT_CHARS))

        val cappedTurns = turns.takeLast(MikuAiConfig.MAX_CHAT_MESSAGES)
        return JSONArray().apply {
            cappedTurns.forEach { (role, content) ->
                put(
                    JSONObject()
                        .put("role", role)
                        .put("content", content)
                )
            }
        }
    }

    private fun extractErrorFromJson(json: JSONObject, extraSecrets: Collection<String>): String {
        val raw = json.optJSONObject("error")?.optString("message")
            ?: json.optString("error")
            ?: json.optString("message")
        val cleaned = AiSecurity.redactSecrets(AiSecurity.stripUnsafeControlChars(raw), extraSecrets)
            .trim()
            .take(300)
        return if (cleaned.isNotBlank() && cleaned != "null") cleaned else ""
    }

    private fun extractErrorMessage(rawBody: String, extraSecrets: Collection<String>): String {
        return try {
            extractErrorFromJson(JSONObject(rawBody), extraSecrets)
        } catch (_: Exception) {
            ""
        }
    }

    private fun parseRemoteError(
        rawBody: String,
        statusCode: Int,
        extraSecrets: Collection<String>
    ): String {
        val safe = extractErrorMessage(rawBody, extraSecrets)
        return if (safe.isNotBlank()) "HTTP $statusCode: $safe" else "HTTP $statusCode error"
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(MikuAiConfig.CHAT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
