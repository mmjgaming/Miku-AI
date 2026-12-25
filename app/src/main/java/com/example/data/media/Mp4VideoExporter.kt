package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Hardware-accelerated H.264 MP4 video encoder (via Android MediaCodec + MediaMuxer) and
 * PNG image exporter with zero-permission MediaStore saving & FileProvider sharing.
 */
object Mp4VideoExporter {

    private const val MEDIA_DIR = "media"
    private const val ARTIFACTS_DIR = "artifacts"

    suspend fun exportPythonScriptToMp4(
        context: Context,
        compiled: PythonVideoEngine.CompiledScript,
        fileNamePrefix: String = "miku_python_video",
        targetWidthOverride: Int? = null,
        targetHeightOverride: Int? = null,
        fpsOverride: Int? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.Default) {
        val spec = compiled.spec
        val width = ((targetWidthOverride ?: spec.width) / 2 * 2).coerceIn(320, 1920)
        val height = ((targetHeightOverride ?: spec.height) / 2 * 2).coerceIn(320, 1920)
        val fps = (fpsOverride ?: spec.fps).coerceIn(15, 60)
        val totalFrames = (fps * spec.durationSec).toInt().coerceIn(1, 600)

        encodeFramesToMp4(
            context = context,
            width = width,
            height = height,
            fps = fps,
            totalFrames = totalFrames,
            fileNamePrefix = fileNamePrefix,
            drawFrame = { frameIdx, canvas ->
                val tSec = frameIdx.toFloat() / fps.toFloat()
                if (width != spec.width || height != spec.height) {
                    val saved = canvas.save()
                    canvas.scale(width.toFloat() / spec.width.toFloat(), height.toFloat() / spec.height.toFloat())
                    compiled.renderFrame(canvas, spec.width, spec.height, tSec, frameIdx)
                    canvas.restoreToCount(saved)
                } else {
                    compiled.renderFrame(canvas, width, height, tSec, frameIdx)
                }
            },
            onProgress = onProgress
        )
    }

    /**
     * Reusable streaming H.264 MP4 encoder so frame sources (like WebView snapshots)
     * can push one frame at a time straight to MediaCodec without buffering hundreds of Bitmaps in RAM.
     */
    class Mp4StreamEncoder(
        outFile: File,
        width: Int,
        height: Int,
        fps: Int
    ) {
        val evenW: Int = (width - (width % 2)).coerceAtLeast(240)
        val evenH: Int = (height - (height % 2)).coerceAtLeast(240)
        private val safeFps: Int = fps.coerceIn(10, 60)
        private val frameDurationUs: Long = 1_000_000L / safeFps

        private val codec: MediaCodec
        private val inputSurface: android.view.Surface
        private val muxer: MediaMuxer
        private val bufferInfo = MediaCodec.BufferInfo()
        private var trackIndex = -1
        private var muxerStarted = false
        private var frameIndexForPts = 0L
        private var closed = false

        init {
            if (outFile.exists()) outFile.delete()
            // Cinema-grade H.264 bitrate scaling across 720p, 1080p, and 60fps renders
            val bitrate = (evenW.toLong() * evenH.toLong() * safeFps.toLong() * 22L / 100L)
                .toInt()
                .coerceIn(5_000_000, 16_000_000)

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, evenW, evenH).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, safeFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    setInteger(
                        MediaFormat.KEY_BITRATE_MODE,
                        MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
                    )
                }
            }

            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            try {
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = codec.createInputSurface()
                codec.start()
                muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            } catch (e: Exception) {
                runCatching { codec.release() }
                throw e
            }
        }

        fun encodeFrame(drawFrame: (Canvas) -> Unit) {
            check(!closed) { "Encoder already closed." }
            val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                inputSurface.lockHardwareCanvas()
            } else {
                inputSurface.lockCanvas(null)
            }
            try {
                drawFrame(canvas)
            } finally {
                inputSurface.unlockCanvasAndPost(canvas)
            }
            drainEncoder(endOfStream = false)
        }

        fun finish() {
            if (closed) return
            closed = true
            try {
                drainEncoder(endOfStream = true)
            } finally {
                releaseInternal()
            }
        }

        fun abort() {
            if (closed) return
            closed = true
            releaseInternal()
        }

        private fun releaseInternal() {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { inputSurface.release() }
            runCatching {
                if (muxerStarted) muxer.stop()
                muxer.release()
            }
        }

        private fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) {
                codec.signalEndOfInputStream()
            }
            var emptyLoops = 0
            while (true) {
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                        emptyLoops++
                        if (emptyLoops > 250) break
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        emptyLoops = 0
                        val encodedData = codec.getOutputBuffer(outIdx)
                        if (encodedData != null) {
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0 && muxerStarted) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                bufferInfo.presentationTimeUs = frameIndexForPts * frameDurationUs
                                frameIndexForPts++
                                muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }
        }
    }

    fun createOutputFile(context: Context, fileNamePrefix: String = "miku_video"): File {
        val outDir = File(context.cacheDir, MEDIA_DIR).apply { mkdirs() }
        return File(outDir, "${fileNamePrefix}_${System.currentTimeMillis()}.mp4")
    }

    suspend fun encodeFramesToMp4(
        context: Context,
        width: Int,
        height: Int,
        fps: Int,
        totalFrames: Int,
        fileNamePrefix: String = "miku_video",
        drawFrame: (frameIndex: Int, canvas: Canvas) -> Unit,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.Default) {
        val outFile = createOutputFile(context, fileNamePrefix)
        val encoder = Mp4StreamEncoder(outFile, width, height, fps)
        try {
            for (i in 0 until totalFrames) {
                coroutineContext.ensureActive()
                encoder.encodeFrame { canvas -> drawFrame(i, canvas) }
                onProgress((i + 1).toFloat() / totalFrames.toFloat())
            }
            encoder.finish()
            outFile
        } catch (e: Exception) {
            encoder.abort()
            outFile.delete()
            throw e
        }
    }

    suspend fun saveBitmapAsPng(
        context: Context,
        bitmap: Bitmap,
        namePrefix: String = "miku_image"
    ): File = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, MEDIA_DIR).apply { mkdirs() }
        val file = File(outDir, "${namePrefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        file
    }

    /**
     * Copies a generated video or image into persistent app storage (filesDir/artifacts/)
     * so saved Artifacts stay playable and viewable even after Android clears cacheDir.
     */
    suspend fun copyToPersistentArtifact(
        context: Context,
        sourceFile: File,
        isVideo: Boolean,
        prefix: String = "artifact"
    ): File = withContext(Dispatchers.IO) {
        val artifactsDir = File(context.filesDir, ARTIFACTS_DIR).apply { mkdirs() }
        val ext = if (isVideo) "mp4" else "png"
        val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "artifact" }
        val dest = File(artifactsDir, "${safePrefix}_${System.currentTimeMillis()}.$ext")
        sourceFile.inputStream().use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output)
            }
        }
        dest
    }

    suspend fun saveToDeviceGallery(
        context: Context,
        sourceFile: File,
        isVideo: Boolean
    ): Uri? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists()) return@withContext null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                sourceFile
            )
        }
        val mime = if (isVideo) "video/mp4" else "image/png"
        val collection = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                if (isVideo) "${Environment.DIRECTORY_MOVIES}/MikuAI" else "${Environment.DIRECTORY_PICTURES}/MikuAI"
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val itemUri = resolver.insert(collection, values) ?: return@withContext null
        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            itemUri
        } catch (_: Exception) {
            resolver.delete(itemUri, null, null)
            null
        }
    }

    fun shareMediaFile(context: Context, file: File, isVideo: Boolean) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = if (isVideo) "video/mp4" else "image/png"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, if (isVideo) "Share MP4 Video" else "Share PNG Image"))
    }
}
