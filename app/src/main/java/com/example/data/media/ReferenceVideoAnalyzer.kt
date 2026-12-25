package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.ReferenceVideoAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Extracts real metadata and evenly spaced representative keyframes from a user-selected
 * example/reference video using Android's MediaMetadataRetriever (zero broad storage permissions).
 * Keyframes are passed as multimodal vision inputs so Miku Pro can faithfully match
 * layout, colors, pacing, typography, and motion according to the user's instructions.
 */
object ReferenceVideoAnalyzer {

    private const val MAX_KEYFRAMES = 4
    private const val MAX_KEYFRAME_DIM = 960

    suspend fun analyzeVideoUri(
        context: Context,
        uri: Uri,
        maxFrames: Int = MAX_KEYFRAMES
    ): ReferenceVideoAttachment? = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(context, uri)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 1280
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 720
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0

            val width = if (rotation == 90 || rotation == 270) rawH else rawW
            val height = if (rotation == 90 || rotation == 270) rawW else rawH
            val aspectLabel = detectAspectLabel(width, height)
            val durationSec = (durationMs / 1000f).coerceAtLeast(0f)

            val safeCount = maxFrames.coerceIn(1, MAX_KEYFRAMES)
            val frameDir = File(context.filesDir, "chat_images").apply { mkdirs() }
            val framePaths = mutableListOf<String>()
            val frameTimes = mutableListOf<Float>()

            val samplePointsMs: List<Long> = if (durationMs <= 500L) {
                listOf(0L)
            } else {
                (0 until safeCount).map { idx ->
                    val frac = (idx + 0.5) / safeCount.toDouble()
                    (durationMs * frac).toLong().coerceIn(0L, (durationMs - 100L).coerceAtLeast(0L))
                }
            }

            samplePointsMs.forEach { timeMs ->
                val rawBmp = runCatching {
                    retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                }.getOrNull() ?: return@forEach

                val scaled = scaleDownIfNeeded(rawBmp, MAX_KEYFRAME_DIM)
                val outFile = File(frameDir, "ref_vid_${UUID.randomUUID()}.jpg")
                runCatching {
                    FileOutputStream(outFile).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 84, out)
                    }
                    if (outFile.exists() && outFile.length() > 0L) {
                        framePaths.add(Uri.fromFile(outFile).toString())
                        frameTimes.add(timeMs / 1000f)
                    }
                }
                if (scaled !== rawBmp) rawBmp.recycle()
                scaled.recycle()
            }

            ReferenceVideoAttachment(
                uriString = uri.toString(),
                displayName = displayName,
                durationSec = durationSec,
                width = width,
                height = height,
                aspectLabel = aspectLabel,
                framePaths = framePaths,
                frameTimestampsSec = frameTimes
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun buildPromptContext(video: ReferenceVideoAttachment): String {
        val timesFormatted = video.frameTimestampsSec
            .joinToString(", ") { String.format(Locale.US, "%.1fs", it) }
        return buildString {
            append("[Reference Video Attached: \"${video.displayName}\" — ")
            append("${video.width}×${video.height} (${video.aspectLabel}), ")
            append("duration ${String.format(Locale.US, "%.1fs", video.durationSec)}")
            if (video.framePaths.isNotEmpty()) {
                append(", ${video.framePaths.size} ordered keyframes at $timesFormatted")
            }
            append("]\n")
            append("Analyze the attached keyframes in chronological order (style, lighting, palette, composition, typography, motion progression, and transitions). ")
            append("Recreate a matching high-quality video at ${video.aspectLabel} aspect ratio (${video.width}×${video.height} or nearest HD resolution) following the user's instructions.")
        }
    }

    internal fun detectAspectLabel(width: Int, height: Int): String {
        if (width <= 0 || height <= 0) return "16:9"
        val ratio = width.toFloat() / height.toFloat()
        return when {
            abs(ratio - (16f / 9f)) < 0.16f -> "16:9"
            abs(ratio - (9f / 16f)) < 0.16f -> "9:16"
            abs(ratio - 1f) < 0.12f -> "1:1"
            abs(ratio - (4f / 3f)) < 0.14f -> "4:3"
            abs(ratio - (3f / 4f)) < 0.14f -> "3:4"
            ratio > 1.8f -> "21:9"
            ratio > 1f -> "Landscape"
            else -> "Portrait"
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDim || largest <= 0) return bitmap
        val scale = maxDim.toFloat() / largest.toFloat()
        val newW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "reference_video.mp4"
    }
}
