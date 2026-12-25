package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.data.model.AiPersona
import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.CodingAgentMode
import com.example.data.model.MessageRole
import com.example.data.model.ResponseMode
import com.example.data.model.SkillFile
import com.example.data.model.SourceLink
import com.example.data.model.StudentProfile
import com.example.data.model.StudioTemplate
import com.example.data.model.WebSearchMode
import com.example.data.skills.SkillFileCodec
import com.example.data.skills.SkillFileDraft
import com.example.ui.strings.MikuStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

class AiConfigurationException(message: String) : IllegalStateException(message)

class MikuAiRepository(
    private val context: Context,
    private val remoteChatUrlProvider: () -> String = { MikuRemoteConfig.getChatUrl() },
    private val remoteChatClient: RemoteChatClient? = null,
    private val accountTokenProvider: () -> String? = { null }
) : AiRepository {

    private val searchHttpClient: OkHttpClient = OkHttpClient.Builder()
        .retryOnConnectionFailure(true)
        .connectionPool(ConnectionPool(4, 30, TimeUnit.SECONDS))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val chatHttpClient: OkHttpClient = OkHttpClient.Builder()
        .retryOnConnectionFailure(true)
        .connectionPool(ConnectionPool(4, 45, TimeUnit.SECONDS))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(MikuAiConfig.CHAT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val webSearchClient = WebSearchClient(searchHttpClient)
    private val linkReaderClient = LinkReaderClient(searchHttpClient)
    private val activeRemoteChatClient = remoteChatClient ?: RemoteChatClient(chatHttpClient)

    override val isLiveAiEnabled: Boolean
        get() = true

    override val activeModelName: String
        get() = "Miku Cloud"

    override val isWebSearchConfigured: Boolean
        get() = MikuAiConfig.isWebSearchConfigured

    override val webSearchProviderLabel: String
        get() = MikuAiConfig.webSearchProviderLabel

    private val requestRateLimiter = AiSecurity.SessionRateLimiter(MikuAiConfig.MAX_REQUESTS_PER_MINUTE)
    private val searchTimestamps = ArrayDeque<Long>()
    private val rateLock = Any()

    private fun checkAndRecordSearch() {
        val now = System.currentTimeMillis()
        val windowStart = now - 60_000L
        synchronized(rateLock) {
            while (searchTimestamps.isNotEmpty() && searchTimestamps.first() <= windowStart) {
                searchTimestamps.removeFirst()
            }
            if (searchTimestamps.size >= MikuAiConfig.MAX_SEARCHES_PER_MINUTE) {
                throw AiSecurity.RateLimitExceededException(
                    "Search rate limit reached (${MikuAiConfig.MAX_SEARCHES_PER_MINUTE} searches/min). Please wait a few seconds."
                )
            }
            searchTimestamps.addLast(now)
        }
    }

    override fun streamChatReply(
        prompt: String,
        history: List<ChatMessage>,
        persona: AiPersona,
        mode: ResponseMode,
        language: AppLanguage,
        profile: StudentProfile,
        imageUris: List<String>,
        webSearchMode: WebSearchMode,
        activeSkills: List<SkillFile>,
        codingMode: CodingAgentMode,
        workspaceContext: String
    ): Flow<AiStreamEvent> = flow {
        val safePrompt = AiSecurity.sanitizeUserPrompt(prompt)
        if (safePrompt.isEmpty() && imageUris.isEmpty()) {
            throw IOException("Message is empty or contains no readable text.")
        }

        // Strict pre-API input filter before any web search or chat call.
        val safetyCheck = AiSecurity.checkMessageSafety(safePrompt)
        if (!safetyCheck.isAllowed) {
            Log.w(TAG, "Blocked unsafe prompt category=${safetyCheck.category ?: "policy"}")
            throw AiSecurity.SafetyPolicyViolationException(AiSecurity.SAFETY_BLOCK_MESSAGE)
        }

        val accountToken = accountTokenProvider()?.trim().orEmpty()
        if (accountToken.isEmpty()) {
            throw AiSecurity.AuthRequiredException()
        }

        val remoteChatUrl = AiSecurity.sanitizeHttpsUrlOrNull(remoteChatUrlProvider())
            ?: if (remoteChatClient != null) remoteChatUrlProvider().trim().takeIf { it.isNotBlank() } else null
        if (remoteChatUrl == null) {
            throw AiConfigurationException(
                "Chat server address is invalid or insecure."
            )
        }

        val rateLimit = requestRateLimiter.tryAcquire()
        if (!rateLimit.allowed) {
            throw AiSecurity.RateLimitExceededException(
                "Rate limit reached (max ${MikuAiConfig.MAX_REQUESTS_PER_MINUTE} messages/min). Please wait ${rateLimit.retryAfterSeconds}s before trying again."
            )
        }

        val collectedSources = mutableListOf<SourceLink>()
        val extraContext = StringBuilder()

        val urls = TopicDetector.extractUrls(safePrompt)
        if (urls.isNotEmpty()) {
            emit(AiStreamEvent.Activity(MikuStrings.openingLink(language)))
            val pages = coroutineScope {
                urls.map { url ->
                    async(Dispatchers.IO) {
                        runCatching { linkReaderClient.readPage(url) }.getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }
            pages.forEach { page ->
                collectedSources.add(SourceLink(page.title, page.url))
                extraContext.append("Page \"${page.title}\" (${page.url}):\n${page.snippet}\n\n")
            }
            emit(
                AiStreamEvent.Activity(
                    if (pages.isNotEmpty()) MikuStrings.readLink(language, pages.first().title.take(48))
                    else MikuStrings.noLink(language)
                )
            )
        } else {
            val shouldSearch = when (webSearchMode) {
                WebSearchMode.ON -> MikuAiConfig.isWebSearchConfigured
                WebSearchMode.AUTO -> MikuAiConfig.isWebSearchConfigured && TopicDetector.shouldAutoSearch(safePrompt)
                WebSearchMode.OFF -> false
            }
            if (shouldSearch) {
                emit(AiStreamEvent.Activity(MikuStrings.searching(language)))
                try {
                    checkAndRecordSearch()
                    val snippets = webSearchClient.search(safePrompt)
                    if (snippets.isNotEmpty()) {
                        snippets.forEach { s ->
                            collectedSources.add(SourceLink(s.title, s.url))
                            extraContext.append("Source \"${s.title}\" (${s.url}): ${s.content}\n")
                        }
                        emit(AiStreamEvent.Activity(MikuStrings.foundSources(language, snippets.size)))
                    } else {
                        emit(AiStreamEvent.Activity(MikuStrings.noResults(language)))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Web search failed: ${AiSecurity.sanitizeLogMessage(e.javaClass.simpleName + ": " + e.message.orEmpty())}")
                    emit(AiStreamEvent.Activity(MikuStrings.searchFail(language)))
                }
            }
        }

        if (collectedSources.isNotEmpty()) {
            emit(AiStreamEvent.SourcesFound(collectedSources.toList()))
        }

        val currentEncodedImages = imageUris
            .take(MikuAiConfig.MAX_CHAT_IMAGES)
            .mapNotNull { encodeImageToDataUrl(it) }
        if (imageUris.isNotEmpty() && currentEncodedImages.isEmpty()) {
            throw IOException("Could not read the attached image file. Please remove and re-attach the image.")
        }

        val followUpImages = if (currentEncodedImages.isEmpty()) {
            val prevUserWithImage = history.takeLast(3).lastOrNull {
                it.role == MessageRole.USER && it.imageUris.isNotEmpty()
            }
            prevUserWithImage?.imageUris?.take(1)?.mapNotNull { encodeImageToDataUrl(it) }.orEmpty()
        } else {
            emptyList()
        }

        val effectiveImages = (if (currentEncodedImages.isNotEmpty()) currentEncodedImages else followUpImages)
            .take(MikuAiConfig.MAX_CHAT_IMAGES)

        emit(
            AiStreamEvent.Activity(
                when {
                    currentEncodedImages.isNotEmpty() -> MikuStrings.sendingImages(language, currentEncodedImages.size)
                    collectedSources.isNotEmpty() -> MikuStrings.thinkingSources(language)
                    else -> MikuStrings.thinking(language)
                }
            )
        )

        val promptForServer = if (extraContext.isNotBlank() && safePrompt.length < MikuAiConfig.MAX_INPUT_CHARS - 64) {
            val remainingBudget = (MikuAiConfig.MAX_INPUT_CHARS - safePrompt.length - 16).coerceAtLeast(0)
            val fenced = AiSecurity.sanitizeUntrustedContext(extraContext.toString(), maxChars = remainingBudget)
            if (fenced.isNotBlank()) "$safePrompt\n\n$fenced" else safePrompt
        } else {
            safePrompt
        }

        try {
            val remoteReply = activeRemoteChatClient.sendChat(
                endpointUrl = remoteChatUrl,
                history = history,
                prompt = promptForServer,
                imageDataUrls = effectiveImages,
                accountToken = accountToken
            )
            emit(AiStreamEvent.Activity(MikuStrings.writing(language)))
            emit(AiStreamEvent.Token(remoteReply))
            emit(AiStreamEvent.Done)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiSecurity.SafetyPolicyViolationException) {
            throw e
        } catch (e: AiSecurity.RateLimitExceededException) {
            throw e
        } catch (e: AiSecurity.AuthRequiredException) {
            throw e
        } catch (e: AiSecurity.UnauthorizedException) {
            throw e
        } catch (e: AiSecurity.ForbiddenException) {
            throw e
        } catch (e: Exception) {
            Log.w(
                TAG,
                "Remote chat request failed: " +
                    AiSecurity.sanitizeLogMessage(
                        AiSecurity.redactSecrets(
                            "${e.javaClass.simpleName}: ${e.message.orEmpty()}",
                            listOf(accountToken)
                        )
                    )
            )
            if (e.message == MikuAiConfig.SERVER_BLOCKING_MESSAGE) {
                throw e
            }
            throw IOException(formatFriendlyFailure(e, language), e)
        }
    }.flowOn(Dispatchers.IO)

    private fun formatFriendlyFailure(error: Throwable, language: AppLanguage): String {
        val raw = error.message.orEmpty()
        val isBn = language == AppLanguage.BN
        val lower = raw.lowercase()
        return when {
            raw == MikuAiConfig.SERVER_BLOCKING_MESSAGE -> MikuAiConfig.SERVER_BLOCKING_MESSAGE
            lower.contains("connection abort") || lower.contains("connection reset") ||
                error is SocketException || error is EOFException ->
                if (isBn) {
                    "ইন্টারনেট সংযোগ বিচ্ছিন্ন হয়েছে। আবার চেষ্টা করতে নিচের Retry বোতামে ট্যাপ করুন।"
                } else {
                    "Network connection was interrupted before the reply finished. Tap Retry below to try again."
                }
            lower.contains("timeout") || error is SocketTimeoutException ->
                if (isBn) {
                    "সার্ভার থেকে উত্তর আসতে বেশি সময় লাগছে। আবার চেষ্টা করতে Retry চাপুন।"
                } else {
                    "The server took too long to respond (100s timeout). Tap Retry to try again."
                }
            else -> AiSecurity.redactSecrets(raw).ifBlank { "Unable to complete request. Tap Retry to try again." }
        }
    }

    override suspend fun generateStudioOutput(
        template: StudioTemplate,
        input: String,
        selectedOption: String,
        persona: AiPersona,
        language: AppLanguage,
        activeSkills: List<SkillFile>
    ): String = withContext(Dispatchers.IO) {
        val studioPrompt = buildString {
            append("Workflow: ${template.title} (${template.category.label})\n")
            append("${template.optionsLabel}: $selectedOption\n")
            append("Task: ${template.subtitle}\n\n")
            append("User Input:\n$input\n\n")
            append("Respond cleanly with clear markdown headings, tables or checklists where appropriate, and actionable output.")
        }.take(MikuAiConfig.MAX_INPUT_CHARS)

        val buffer = StringBuilder()
        streamChatReply(
            prompt = studioPrompt,
            history = emptyList(),
            persona = persona,
            mode = ResponseMode.BALANCED,
            language = language,
            profile = StudentProfile(),
            imageUris = emptyList(),
            webSearchMode = WebSearchMode.OFF,
            activeSkills = activeSkills
        ).collect { event ->
            if (event is AiStreamEvent.Token) {
                buffer.clear()
                buffer.append(TopicDetector.sanitizeStreaming(event.fullText))
            }
        }
        buffer.toString()
    }

    override suspend fun generateSkillDraft(
        goal: String,
        persona: AiPersona,
        language: AppLanguage
    ): SkillFileDraft = withContext(Dispatchers.IO) {
        val draftPrompt = buildString {
            append("Design a reusable Miku AI Skill File (SKILL.md) for the user's goal below.\n")
            append("Goal: ").append(goal.trim()).append("\n\n")
            append("Return ONLY ONE JSON object inside a ```miku-skill code block with fields:\n")
            append("- \"name\": concise skill title (2-5 words)\n")
            append("- \"description\": 1 clear sentence explaining when and why the AI should follow this skill\n")
            append("- \"instructions\": detailed, practical Markdown guidelines (## Purpose, ## Rules, ## Workflow, ## Output Format) the AI will follow whenever this skill is active.\n")
            append("Do not include any extra explanation outside the ```miku-skill block.")
        }.take(MikuAiConfig.MAX_INPUT_CHARS)
        val buffer = StringBuilder()
        streamChatReply(
            prompt = draftPrompt,
            history = emptyList(),
            persona = persona,
            mode = ResponseMode.BALANCED,
            language = language,
            profile = StudentProfile(),
            imageUris = emptyList(),
            webSearchMode = WebSearchMode.OFF,
            activeSkills = emptyList()
        ).collect { event ->
            if (event is AiStreamEvent.Token) {
                buffer.clear()
                buffer.append(TopicDetector.sanitizeStreaming(event.fullText))
            }
        }
        SkillFileCodec.parseAiSkillDraftResponse(buffer.toString(), goal)
    }

    private fun readImageBytes(uriString: String): ByteArray? {
        val uri = Uri.parse(uriString)
        val allowedRoots = listOf(
            File(context.filesDir, "chat_images"),
            context.cacheDir
        )
        return when (uri.scheme?.lowercase()) {
            null, "" -> {
                val target = File(uriString)
                if (!target.exists() || !AiSecurity.isFileInsideAllowedDirs(target, allowedRoots)) {
                    return null
                }
                target.inputStream().use { AiSecurity.readBytesCapped(it, AiSecurity.MAX_IMAGE_BYTES, throwOnOverflow = true) }
            }
            "file" -> {
                val path = uri.path ?: return null
                val target = File(path)
                if (!target.exists() || !AiSecurity.isFileInsideAllowedDirs(target, allowedRoots)) {
                    return null
                }
                target.inputStream().use { AiSecurity.readBytesCapped(it, AiSecurity.MAX_IMAGE_BYTES, throwOnOverflow = true) }
            }
            "content" -> context.contentResolver.openInputStream(uri)?.use {
                AiSecurity.readBytesCapped(it, AiSecurity.MAX_IMAGE_BYTES, throwOnOverflow = true)
            }
            else -> null
        }
    }

    private fun encodeImageToDataUrl(uriString: String): String? {
        return try {
            val originalBytes = readImageBytes(uriString) ?: return null
            if (originalBytes.isEmpty()) return null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(originalBytes, 0, originalBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > MikuAiConfig.MAX_IMAGE_DIMENSION_PX ||
                bounds.outHeight / sampleSize > MikuAiConfig.MAX_IMAGE_DIMENSION_PX
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(originalBytes, 0, originalBytes.size, decodeOpts)
                ?: return null

            val oriented = applyExifOrientation(decoded, originalBytes)
            if (oriented !== decoded) {
                decoded.recycle()
            }
            val result = encodeBitmapToDataUrl(oriented)
            oriented.recycle()
            result
        } catch (e: Exception) {
            Log.w(TAG, "Failed to encode attached image: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, rawBytes: ByteArray): Bitmap {
        return try {
            val exif = ExifInterface(ByteArrayInputStream(rawBytes))
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                else -> return bitmap
            }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    companion object {
        private const val TAG = "MikuAiRepo"

        /**
         * Resizes [source] so neither dimension exceeds [maxDimensionPx] (default 1280 px)
         * and JPEG-compresses iteratively until the `data:image/jpeg;base64,...` string is
         * strictly shorter than [maxDataUrlChars] (default 900,000 characters).
         */
        internal fun encodeBitmapToDataUrl(
            source: Bitmap,
            maxDimensionPx: Int = MikuAiConfig.MAX_IMAGE_DIMENSION_PX,
            maxDataUrlChars: Int = MikuAiConfig.MAX_IMAGE_DATA_URL_CHARS
        ): String? {
            if (source.width <= 0 || source.height <= 0) return null

            var working = scaleDownIfNeeded(source, maxDimensionPx)
            try {
                val qualities = intArrayOf(86, 74, 62, 50, 38)
                repeat(4) {
                    for (quality in qualities) {
                        val out = ByteArrayOutputStream()
                        working.compress(Bitmap.CompressFormat.JPEG, quality, out)
                        val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        val dataUrl = "data:image/jpeg;base64,$encoded"
                        if (dataUrl.length < maxDataUrlChars) {
                            return dataUrl
                        }
                    }
                    val nextW = (working.width * 0.78f).roundToInt().coerceAtLeast(1)
                    val nextH = (working.height * 0.78f).roundToInt().coerceAtLeast(1)
                    if (nextW == working.width && nextH == working.height) return null
                    val next = Bitmap.createScaledBitmap(working, nextW, nextH, true)
                    if (working !== source && working !== next) {
                        working.recycle()
                    }
                    working = next
                }
                return null
            } finally {
                if (working !== source && !working.isRecycled) {
                    working.recycle()
                }
            }
        }

        internal fun scaleDownIfNeeded(source: Bitmap, maxDimensionPx: Int): Bitmap {
            val longest = max(source.width, source.height)
            if (longest <= maxDimensionPx) return source
            val scale = maxDimensionPx.toFloat() / longest.toFloat()
            val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }
    }
}
