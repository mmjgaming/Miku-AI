package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ai.AiSecurity
import com.example.data.media.Mp4VideoExporter
import com.example.data.model.ArtifactItem
import com.example.data.model.ArtifactKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import kotlin.math.max

internal const val SANDBOX_BASE_URL = "https://sandbox.miku.local/"
private const val SANDBOX_CSP =
    "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data: blob:; font-src data:;\">"

internal fun isJavaScriptPreview(language: String, code: String): Boolean {
    val lang = language.trim().lowercase()
    if (lang !in setOf("js", "javascript", "mjs")) return false
    val lower = code.lowercase()
    return "canvas" in lower ||
        "getcontext(" in lower ||
        "requestanimationframe" in lower ||
        "document." in lower ||
        "ctx." in lower ||
        "innerwidth" in lower ||
        "createelementns" in lower ||
        "audiocontext" in lower
}

internal fun isRunnablePreviewCode(language: String, code: String): Boolean {
    val lang = language.trim().lowercase()
    val trimmed = code.trimStart().lowercase()
    return lang == "html" ||
        lang == "htm" ||
        lang == "svg" ||
        isJavaScriptPreview(lang, code) ||
        trimmed.startsWith("<!doctype html") ||
        trimmed.startsWith("<html") ||
        trimmed.contains("<canvas") ||
        (trimmed.contains("<svg") && trimmed.contains("</svg>"))
}

/**
 * Repairs common LLM-generated SVG quirks so Android WebView always renders visibly:
 * - unescapes double-escaped JSON quotes (`\"`, `\'`, `\n`)
 * - extracts the exact `<svg>...</svg>` block
 * - adds missing `xmlns="http://www.w3.org/2000/svg"`
 * - ensures a valid `viewBox` and `preserveAspectRatio="xMidYMid meet"`
 * - strips root percentage/auto width/height attributes that collapse inside WebView flexboxes
 */
internal fun normalizeSvgMarkup(raw: String): String {
    var s = raw.trim()
    if (s.contains("\\\"") || (s.contains("\\n") && !s.contains('\n'))) {
        s = s.replace("\\\"", "\"")
            .replace("\\'", "'")
            .replace("\\n", "\n")
            .replace("\\t", " ")
    }
    val startIdx = s.indexOf("<svg", ignoreCase = true)
    val endIdx = s.lastIndexOf("</svg>", ignoreCase = true)
    if (startIdx >= 0 && endIdx > startIdx) {
        s = s.substring(startIdx, endIdx + 6)
    } else if (startIdx >= 0) {
        s = s.substring(startIdx) + "</svg>"
    } else {
        return """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 240" preserveAspectRatio="xMidYMid meet">
              <rect width="400" height="240" fill="#0F172A"/>
              <text x="200" y="126" fill="#94A3B8" font-family="sans-serif" font-size="16" text-anchor="middle">Invalid SVG markup</text>
            </svg>
        """.trimIndent()
    }

    val openTagEnd = s.indexOf('>')
    if (openTagEnd <= 0) return s

    var openTag = s.substring(0, openTagEnd)
    val bodyAndClose = s.substring(openTagEnd)

    val viewBoxRegex = Regex("""viewBox\s*=\s*['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
    val widthAttrRegex = Regex("""\bwidth\s*=\s*['"]\s*([0-9.]+)(?:px)?\s*['"]""", RegexOption.IGNORE_CASE)
    val heightAttrRegex = Regex("""\bheight\s*=\s*['"]\s*([0-9.]+)(?:px)?\s*['"]""", RegexOption.IGNORE_CASE)

    val existingVb = viewBoxRegex.find(openTag)?.groupValues?.getOrNull(1)?.trim()
    val attrW = widthAttrRegex.find(openTag)?.groupValues?.getOrNull(1)?.toFloatOrNull()
    val attrH = heightAttrRegex.find(openTag)?.groupValues?.getOrNull(1)?.toFloatOrNull()

    // Remove root width/height/style dimensions that can conflict with responsive full-stage CSS
    openTag = openTag
        .replace(Regex("""\s+width\s*=\s*['"][^'"]*['"]""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+height\s*=\s*['"][^'"]*['"]""", RegexOption.IGNORE_CASE), "")

    if (!openTag.contains("xmlns=", ignoreCase = true)) {
        openTag += """ xmlns="http://www.w3.org/2000/svg""""
    }
    if (existingVb.isNullOrBlank()) {
        val w = attrW?.takeIf { it > 0f }?.toInt() ?: 400
        val h = attrH?.takeIf { it > 0f }?.toInt() ?: 240
        openTag += """ viewBox="0 0 $w $h""""
    }
    if (!openTag.contains("preserveAspectRatio=", ignoreCase = true)) {
        openTag += """ preserveAspectRatio="xMidYMid meet""""
    }

    return AiSecurity.sanitizeSvgForStaticPreview("$openTag$bodyAndClose")
}

internal fun extractSvgAspectRatio(svg: String): Float {
    val vb = Regex("""viewBox\s*=\s*['"]\s*[-\d.]+\s+[-\d.]+\s+([\d.]+)\s+([\d.]+)\s*['"]""", RegexOption.IGNORE_CASE)
        .find(svg)
    val w = vb?.groupValues?.getOrNull(1)?.toFloatOrNull()
    val h = vb?.groupValues?.getOrNull(2)?.toFloatOrNull()
    return if (w != null && h != null && w > 0f && h > 0f) {
        (w / h).coerceIn(0.45f, 2.2f)
    } else {
        16f / 9f
    }
}

internal enum class PreviewAspectPreset(val label: String, val ratio: Float?) {
    AUTO("Fit", null),
    WIDE_16_9("16:9", 16f / 9f),
    PORTRAIT_9_16("9:16", 9f / 16f),
    SQUARE_1_1("1:1", 1f)
}

internal enum class PreviewQualityPreset(val label: String, val maxLongEdge: Int, val fps: Int) {
    HD_720("HD 720p", 1280, 30),
    FHD_1080("FHD 1080p", 1920, 30),
    SMOOTH_60("60 FPS", 1280, 60)
}

internal fun detectMediaAspectRatio(language: String, code: String): Float? {
    if (isSvgPreview(language, code)) {
        val normalized = normalizeSvgMarkup(code)
        val vb = Regex("""viewBox\s*=\s*['"]\s*[-\d.]+\s+[-\d.]+\s+([\d.]+)\s+([\d.]+)\s*['"]""", RegexOption.IGNORE_CASE)
            .find(normalized)
        val w = vb?.groupValues?.getOrNull(1)?.toFloatOrNull()
        val h = vb?.groupValues?.getOrNull(2)?.toFloatOrNull()
        if (w != null && h != null && w > 0f && h > 0f) {
            return (w / h).coerceIn(0.45f, 2.2f)
        }
        return null
    }

    val canvasTagRegex = Regex(
        """<canvas[^>]*\bwidth\s*=\s*['"]?\s*(\d{2,4})\s*['"]?[^>]*\bheight\s*=\s*['"]?\s*(\d{2,4})""",
        RegexOption.IGNORE_CASE
    )
    canvasTagRegex.find(code)?.let { match ->
        val w = match.groupValues[1].toFloatOrNull()
        val h = match.groupValues[2].toFloatOrNull()
        if (w != null && h != null && w > 0f && h > 0f) {
            return (w / h).coerceIn(0.45f, 2.2f)
        }
    }

    val jsW = Regex("""\b(?:W|WIDTH|canvas\.width)\s*=\s*(\d{3,4})\b""").find(code)?.groupValues?.getOrNull(1)?.toFloatOrNull()
    val jsH = Regex("""\b(?:H|HEIGHT|canvas\.height)\s*=\s*(\d{3,4})\b""").find(code)?.groupValues?.getOrNull(1)?.toFloatOrNull()
    if (jsW != null && jsH != null && jsW > 0f && jsH > 0f) {
        return (jsW / jsH).coerceIn(0.45f, 2.2f)
    }

    return null
}

internal fun computeTargetDimensions(
    stageWidth: Int,
    stageHeight: Int,
    maxLongEdge: Int,
    maxClamp: Int = 1920
): Pair<Int, Int> {
    val safeW = stageWidth.coerceAtLeast(1)
    val safeH = stageHeight.coerceAtLeast(1)
    val aspect = safeW.toFloat() / safeH.toFloat()
    val clampedLong = maxLongEdge.coerceIn(240, maxClamp)
    val rawW: Int
    val rawH: Int
    if (safeW >= safeH) {
        rawW = clampedLong
        rawH = (clampedLong / aspect).toInt()
    } else {
        rawH = clampedLong
        rawW = (clampedLong * aspect).toInt()
    }
    val evenW = ((rawW + 1) / 2 * 2).coerceIn(240, maxClamp)
    val evenH = ((rawH + 1) / 2 * 2).coerceIn(240, maxClamp)
    return evenW to evenH
}

internal fun isSvgPreview(language: String, code: String): Boolean {
    val lang = language.trim().lowercase()
    val lower = code.trimStart().lowercase()
    return lang == "svg" || (lower.contains("<svg") && !lower.startsWith("<!doctype") && !lower.startsWith("<html"))
}

internal fun wrapForSandboxedPreview(language: String, code: String): String {
    val trimmed = code.trimStart()
    val lower = trimmed.lowercase()

    return when {
        isSvgPreview(language, code) -> {
            val cleanSvg = normalizeSvgMarkup(code)
            """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
              $SANDBOX_CSP
              <style>
                * { box-sizing: border-box; }
                html, body {
                  margin: 0;
                  padding: 0;
                  width: 100%;
                  height: 100%;
                  background: #0b0e14;
                  overflow: hidden;
                }
                .svg-stage {
                  position: fixed;
                  top: 12px;
                  right: 12px;
                  bottom: 12px;
                  left: 12px;
                  display: block;
                }
                .svg-stage > svg {
                  width: 100% !important;
                  height: 100% !important;
                  max-width: 100% !important;
                  max-height: 100% !important;
                  display: block;
                }
              </style>
            </head>
            <body>
              <div class="svg-stage">$cleanSvg</div>
            </body>
            </html>
            """.trimIndent()
        }

        lower.startsWith("<!doctype") || lower.startsWith("<html") -> {
            val hardened = AiSecurity.stripUnsafePreviewMetaTags(trimmed)
            val hardenedLower = hardened.lowercase()
            val headIdx = hardenedLower.indexOf("<head")
            if (headIdx != -1) {
                val closeBracket = hardened.indexOf('>', headIdx)
                if (closeBracket != -1) {
                    hardened.substring(0, closeBracket + 1) +
                        "\n$SANDBOX_CSP\n" +
                        hardened.substring(closeBracket + 1)
                } else {
                    "$SANDBOX_CSP\n$hardened"
                }
            } else {
                "$SANDBOX_CSP\n$hardened"
            }
        }

        isJavaScriptPreview(language, code) -> {
            val safeScript = code.replace("</script", "<\\/script", ignoreCase = true)
            """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
              $SANDBOX_CSP
              <style>
                * { box-sizing: border-box; }
                html, body {
                  margin: 0; padding: 0; width: 100%; height: 100%;
                  background: #0b0e14; color: #ebf3f5;
                  font-family: system-ui, -apple-system, sans-serif;
                  overflow: hidden;
                }
                canvas { display: block; width: 100%; height: 100%; }
                #miku-err {
                  position: fixed; left: 12px; right: 12px; bottom: 12px;
                  padding: 8px 12px; border-radius: 10px;
                  background: rgba(127, 29, 29, 0.88); color: #fee2e2;
                  font: 12px/1.4 ui-monospace, monospace; display: none;
                }
              </style>
            </head>
            <body>
              <canvas id="canvas"></canvas>
              <div id="miku-err"></div>
              <script>
                window.addEventListener('error', function(e) {
                  var el = document.getElementById('miku-err');
                  el.style.display = 'block';
                  el.textContent = 'Script error: ' + (e.message || e);
                });
                const canvas = document.getElementById('canvas');
                const c = canvas;
                const ctx = canvas.getContext('2d');
                function resizeMikuCanvas() {
                  const dpr = Math.min(window.devicePixelRatio || 1, 2);
                  canvas.width = Math.max(1, Math.floor(window.innerWidth * dpr));
                  canvas.height = Math.max(1, Math.floor(window.innerHeight * dpr));
                }
                resizeMikuCanvas();
                window.addEventListener('resize', resizeMikuCanvas);
              </script>
              <script>
              try {
              $safeScript
              } catch (err) {
                const el = document.getElementById('miku-err');
                el.style.display = 'block';
                el.textContent = 'Runtime error: ' + (err && err.message ? err.message : err);
              }
              </script>
            </body>
            </html>
            """.trimIndent()
        }

        else -> """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              $SANDBOX_CSP
              <style>
                html, body {
                  margin: 0; padding: 12px; width: 100%; height: 100%;
                  box-sizing: border-box;
                  background: #0b0e14; color: #e5e7eb;
                  font-family: system-ui, -apple-system, sans-serif;
                  overflow: hidden;
                }
              </style>
            </head>
            <body>${AiSecurity.stripUnsafePreviewMetaTags(code)}</body>
            </html>
        """.trimIndent()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CodePreviewDialog(
    language: String,
    code: String,
    onCopy: () -> Unit,
    onFeedback: ((String) -> Unit)? = null,
    onSaveArtifact: ((ArtifactItem) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reloadKey by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isPageLoading by remember(language, code, reloadKey) { mutableStateOf(true) }
    var isRecording by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportStageLabel by remember { mutableStateOf("Generating…") }
    var exportDetailText by remember { mutableStateOf("") }
    var exportedFile by remember { mutableStateOf<Pair<File, Boolean>?>(null) }
    var exportError by remember { mutableStateOf<String?>(null) }
    val svgMode = remember(language, code) { isSvgPreview(language, code) }
    val safeHtml = remember(language, code) { wrapForSandboxedPreview(language, code) }
    val detectedRatio = remember(language, code) { detectMediaAspectRatio(language, code) }
    var aspectPreset by remember(language, code) { mutableStateOf(PreviewAspectPreset.AUTO) }
    var qualityPreset by remember(language, code) { mutableStateOf(PreviewQualityPreset.FHD_1080) }
    var durationSec by remember(language, code) { mutableIntStateOf(8) }
    val activeAspectRatio = aspectPreset.ratio ?: detectedRatio

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 24.dp)
                .testTag("code_preview_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Live Media Preview",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Offline sandbox · ${language.ifBlank { "html" }.uppercase()} · ${qualityPreset.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { reloadKey++ },
                            modifier = Modifier.testTag("preview_reload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Replay animation",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.testTag("preview_copy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy code",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("preview_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close preview",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val stageModifier = if (activeAspectRatio == null) {
                        Modifier.fillMaxSize()
                    } else {
                        val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else activeAspectRatio
                        if (containerRatio > activeAspectRatio) {
                            Modifier.fillMaxHeight().aspectRatio(activeAspectRatio)
                        } else {
                            Modifier.fillMaxWidth().aspectRatio(activeAspectRatio)
                        }
                    }

                    Box(
                        modifier = stageModifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    setBackgroundColor(AndroidColor.rgb(11, 14, 20))
                                    settings.apply {
                                        // Enable JS strictly for local offline animation/canvas rendering;
                                        // all network, file, content, and storage access stay disabled.
                                        javaScriptEnabled = !svgMode
                                        allowFileAccess = false
                                        allowContentAccess = false
                                        @Suppress("DEPRECATION")
                                        allowFileAccessFromFileURLs = false
                                        @Suppress("DEPRECATION")
                                        allowUniversalAccessFromFileURLs = false
                                        domStorageEnabled = false
                                        @Suppress("DEPRECATION")
                                        databaseEnabled = false
                                        blockNetworkLoads = true
                                        blockNetworkImage = true
                                        javaScriptCanOpenWindowsAutomatically = false
                                        setSupportMultipleWindows(false)
                                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                        cacheMode = WebSettings.LOAD_NO_CACHE
                                        useWideViewPort = !svgMode
                                        loadWithOverviewMode = !svgMode
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            isPageLoading = false
                                        }

                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean = true

                                        override fun shouldInterceptRequest(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): WebResourceResponse? {
                                            val scheme = request?.url?.scheme?.lowercase().orEmpty()
                                            return if (scheme == "data" || scheme == "about" || scheme == "blob") {
                                                null
                                            } else {
                                                WebResourceResponse(
                                                    "text/plain",
                                                    "utf-8",
                                                    403,
                                                    "Blocked",
                                                    emptyMap(),
                                                    ByteArrayInputStream(ByteArray(0))
                                                )
                                            }
                                        }
                                    }
                                    tag = ""
                                    webViewRef = this
                                }
                            },
                            update = { webView ->
                                webViewRef = webView
                                webView.settings.javaScriptEnabled = !svgMode
                                webView.settings.useWideViewPort = !svgMode
                                webView.settings.loadWithOverviewMode = !svgMode
                                val contentKey = "$reloadKey:${safeHtml.hashCode()}"
                                if (webView.tag != contentKey) {
                                    webView.tag = contentKey
                                    isPageLoading = true
                                    webView.loadDataWithBaseURL(
                                        SANDBOX_BASE_URL,
                                        safeHtml,
                                        "text/html",
                                        "utf-8",
                                        null
                                    )
                                }
                            },
                            onRelease = { webView ->
                                if (webViewRef === webView) webViewRef = null
                                webView.stopLoading()
                                webView.loadUrl("about:blank")
                                webView.destroy()
                            }
                        )

                        if (isPageLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Aspect Ratio, Quality & Duration selector strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PreviewAspectPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = aspectPreset == preset,
                            onClick = { if (!isRecording) aspectPreset = preset },
                            enabled = !isRecording,
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("preview_aspect_${preset.name.lowercase()}")
                        )
                    }
                    if (!svgMode) {
                        PreviewQualityPreset.entries.forEach { q ->
                            FilterChip(
                                selected = qualityPreset == q,
                                onClick = { if (!isRecording) qualityPreset = q },
                                enabled = !isRecording,
                                label = { Text(q.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("preview_quality_${q.name.lowercase()}")
                            )
                        }
                        listOf(5, 8, 12).forEach { secs ->
                            FilterChip(
                                selected = durationSec == secs,
                                onClick = { if (!isRecording) durationSec = secs },
                                enabled = !isRecording,
                                label = { Text("${secs}s", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("preview_duration_${secs}s")
                            )
                        }
                    }
                }

                if (isRecording) {
                    GenerationProgressCard(
                        stageLabel = exportStageLabel,
                        detailText = exportDetailText,
                        progressPercent = (exportProgress * 100).toInt().coerceIn(0, 100),
                        isMediaGeneration = true,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                if (exportError != null) {
                    Text(
                        text = exportError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val view = webViewRef ?: return@OutlinedButton
                            if (view.width <= 0 || view.height <= 0 || isRecording) return@OutlinedButton
                            isRecording = true
                            exportProgress = 0.15f
                            exportStageLabel = "Thinking & preparing canvas…"
                            exportDetailText = "Rendering ultra-sharp raster buffer in RAM"
                            exportError = null
                            scope.launch {
                                try {
                                    val desiredEdge = max(qualityPreset.maxLongEdge, max(view.width, view.height) * 2)
                                        .coerceAtMost(2048)
                                    val (targetW, targetH) = computeTargetDimensions(
                                        stageWidth = view.width,
                                        stageHeight = view.height,
                                        maxLongEdge = desiredEdge,
                                        maxClamp = 2048
                                    )
                                    val bmp = withContext(Dispatchers.Main) {
                                        Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also {
                                            val c = Canvas(it)
                                            c.drawColor(AndroidColor.rgb(11, 14, 20))
                                            c.scale(targetW.toFloat() / view.width.toFloat(), targetH.toFloat() / view.height.toFloat())
                                            view.draw(c)
                                        }
                                    }
                                    exportProgress = 0.58f
                                    exportStageLabel = "Generating PNG image…"
                                    val w = bmp.width
                                    val h = bmp.height
                                    exportDetailText = "${w}×${h} lossless RGBA"
                                    val file = try {
                                        Mp4VideoExporter.saveBitmapAsPng(context, bmp, "miku_art")
                                    } finally {
                                        if (!bmp.isRecycled) bmp.recycle()
                                    }
                                    exportProgress = 0.90f
                                    exportStageLabel = "Saving artifact…"
                                    exportDetailText = "Storing in app Artifacts & gallery"
                                    val artifactFile = Mp4VideoExporter.copyToPersistentArtifact(
                                        context = context,
                                        sourceFile = file,
                                        isVideo = false,
                                        prefix = "miku_art"
                                    )
                                    Mp4VideoExporter.saveToDeviceGallery(context, file, isVideo = false)
                                    exportProgress = 1f
                                    onSaveArtifact?.invoke(
                                        ArtifactItem(
                                            title = if (svgMode) "SVG Artwork (${w}×${h})" else "HTML Artwork (${w}×${h})",
                                            kind = ArtifactKind.IMAGE,
                                            filePath = artifactFile.absolutePath,
                                            sourceCode = code,
                                            mimeType = "image/png",
                                            width = w,
                                            height = h,
                                            fileSizeBytes = artifactFile.length()
                                        )
                                    )
                                    exportedFile = artifactFile to false
                                    onFeedback?.invoke("Saved as Artifact & Pictures/MikuAI")
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    exportError = e.localizedMessage ?: "Failed to save PNG image."
                                } finally {
                                    isRecording = false
                                }
                            }
                        },
                        enabled = !isRecording,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preview_save_png_button")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Save PNG")
                    }

                    Button(
                        onClick = {
                            val view = webViewRef ?: return@Button
                            if (view.width <= 0 || view.height <= 0 || isRecording) return@Button
                            isRecording = true
                            exportProgress = 0.05f
                            exportStageLabel = "Initializing H.264 encoder…"
                            exportDetailText = "Preparing ${qualityPreset.label} · ${durationSec}s RAM frame buffer"
                            exportError = null
                            scope.launch {
                                val fps = qualityPreset.fps
                                val totalFrames = (fps * durationSec).coerceIn(30, 720)
                                val (targetW, targetH) = computeTargetDimensions(
                                    stageWidth = view.width,
                                    stageHeight = view.height,
                                    maxLongEdge = qualityPreset.maxLongEdge,
                                    maxClamp = 1920
                                )
                                val outFile = Mp4VideoExporter.createOutputFile(context, "miku_animation")
                                var encoder: Mp4VideoExporter.Mp4StreamEncoder? = null
                                var frameBmp: Bitmap? = null
                                val blitPaint = Paint(
                                    Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
                                )
                                try {
                                    val hasDeterministicHook = if (!svgMode) {
                                        withContext(Dispatchers.Main) {
                                            withTimeoutOrNull(800L) {
                                                val done = CompletableDeferred<Boolean>()
                                                view.evaluateJavascript(
                                                    "(function(){return typeof window.__mikuRenderAt==='function';})()"
                                                ) { res ->
                                                    done.complete(res?.trim()?.equals("true", ignoreCase = true) == true)
                                                }
                                                done.await()
                                            } ?: false
                                        }
                                    } else {
                                        false
                                    }

                                    encoder = Mp4VideoExporter.Mp4StreamEncoder(outFile, targetW, targetH, fps)
                                    frameBmp = Bitmap.createBitmap(encoder.evenW, encoder.evenH, Bitmap.Config.ARGB_8888)
                                    val bmp = frameBmp
                                    val enc = encoder
                                    val sx = enc.evenW.toFloat() / view.width.toFloat()
                                    val sy = enc.evenH.toFloat() / view.height.toFloat()
                                    val frameStepDelayMs = if (hasDeterministicHook) 14L else (1000L / fps).coerceIn(14L, 33L)

                                    for (i in 0 until totalFrames) {
                                        coroutineContext.ensureActive()
                                        if (hasDeterministicHook) {
                                            val tSec = String.format(Locale.US, "%.5f", i.toDouble() / fps.toDouble())
                                            withContext(Dispatchers.Main) {
                                                val stepped = CompletableDeferred<Unit>()
                                                view.evaluateJavascript(
                                                    "if(typeof window.__mikuRenderAt==='function'){window.__mikuRenderAt($tSec);}"
                                                ) { stepped.complete(Unit) }
                                                withTimeoutOrNull(180L) { stepped.await() }
                                            }
                                        }
                                        withContext(Dispatchers.Main) {
                                            val c = Canvas(bmp)
                                            c.drawColor(AndroidColor.rgb(11, 14, 20))
                                            c.scale(sx, sy)
                                            view.draw(c)
                                        }
                                        withContext(Dispatchers.Default) {
                                            enc.encodeFrame { codecCanvas ->
                                                codecCanvas.drawBitmap(bmp, 0f, 0f, blitPaint)
                                            }
                                        }
                                        val frac = (i + 1).toFloat() / totalFrames.toFloat()
                                        exportProgress = 0.08f + frac * 0.80f
                                        exportStageLabel = if (hasDeterministicHook) {
                                            "Rendering deterministic studio frames…"
                                        } else {
                                            "Rendering video frames…"
                                        }
                                        exportDetailText = "Frame ${i + 1}/$totalFrames · ${enc.evenW}×${enc.evenH} @ ${fps} FPS"
                                        delay(frameStepDelayMs)
                                    }
                                    exportProgress = 0.92f
                                    exportStageLabel = "Finalizing & saving artifact…"
                                    exportDetailText = "Muxing H.264 MP4 stream"
                                    withContext(Dispatchers.Default) {
                                        enc.finish()
                                    }
                                    encoder = null
                                    val artifactFile = Mp4VideoExporter.copyToPersistentArtifact(
                                        context = context,
                                        sourceFile = outFile,
                                        isVideo = true,
                                        prefix = "miku_animation"
                                    )
                                    Mp4VideoExporter.saveToDeviceGallery(context, outFile, isVideo = true)
                                    exportProgress = 1f
                                    onSaveArtifact?.invoke(
                                        ArtifactItem(
                                            title = "HTML5 Video (${enc.evenW}×${enc.evenH} · ${fps}fps)",
                                            kind = ArtifactKind.VIDEO,
                                            filePath = artifactFile.absolutePath,
                                            sourceCode = code,
                                            mimeType = "video/mp4",
                                            width = enc.evenW,
                                            height = enc.evenH,
                                            durationSec = totalFrames.toFloat() / fps.toFloat(),
                                            fileSizeBytes = artifactFile.length()
                                        )
                                    )
                                    exportedFile = artifactFile to true
                                    onFeedback?.invoke("Saved as Artifact & Movies/MikuAI")
                                } catch (e: CancellationException) {
                                    encoder?.abort()
                                    outFile.delete()
                                    throw e
                                } catch (e: Exception) {
                                    encoder?.abort()
                                    outFile.delete()
                                    exportError = e.localizedMessage ?: "Failed to record MP4 video."
                                } finally {
                                    frameBmp?.recycle()
                                    isRecording = false
                                }
                            }
                        },
                        enabled = !isRecording,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preview_save_mp4_button")
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Save MP4")
                    }
                }

                exportedFile?.let { (file, isVideo) ->
                    if (file.exists()) {
                        FilledTonalButton(
                            onClick = { Mp4VideoExporter.shareMediaFile(context, file, isVideo) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .testTag("preview_share_media_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(if (isVideo) "Share MP4 Video" else "Share PNG Image")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
