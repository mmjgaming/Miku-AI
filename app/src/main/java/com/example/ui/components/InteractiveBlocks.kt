package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.media.Mp4VideoExporter
import com.example.data.media.PythonVideoEngine
import com.example.data.model.ArtifactItem
import com.example.data.model.ArtifactKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale

data class McqQuestion(
    val question: String,
    val options: List<String>,
    val multiSelect: Boolean = false
)

data class ChecklistEntry(
    val text: String,
    val done: Boolean
)

data class PreviewImageOption(
    val style: String,
    val title: String,
    val description: String,
    val svg: String
)

@Composable
fun McqQuizCard(
    questions: List<McqQuestion>,
    onSubmitAnswer: ((String) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val selections = remember(questions) { mutableStateMapOf<Int, Set<Int>>() }
    var submitted by remember(questions) { mutableStateOf(false) }
    var skipped by remember(questions) { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mcq_quiz_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Quiz,
                    contentDescription = "Multiple choice question",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (questions.size > 1) "INTERACTIVE QUIZ · ${questions.size} QUESTIONS" else "MULTIPLE CHOICE QUESTION",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            questions.forEachIndexed { qIdx, q ->
                val picked = selections[qIdx].orEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (questions.size > 1) "${qIdx + 1}. ${q.question}" else q.question,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (q.multiSelect) {
                        Text(
                            text = "Select one or more",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    q.options.forEachIndexed { optIdx, option ->
                        val isSelected = optIdx in picked
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mcq_option_${qIdx}_$optIdx")
                                .clickable(enabled = !submitted) {
                                    val next = if (q.multiSelect) {
                                        if (isSelected) picked - optIdx else picked + optIdx
                                    } else {
                                        setOf(optIdx)
                                    }
                                    selections[qIdx] = next
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        q.multiSelect && isSelected -> Icons.Rounded.CheckBox
                                        q.multiSelect -> Icons.Rounded.CheckBoxOutlineBlank
                                        isSelected -> Icons.Rounded.RadioButtonChecked
                                        else -> Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            val allAnswered = questions.indices.all { !selections[it].isNullOrEmpty() }
            if (onSubmitAnswer != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            skipped = true
                            submitted = true
                            onSubmitAnswer("Skip this question and continue.")
                        },
                        enabled = !submitted,
                        modifier = Modifier.testTag("mcq_skip_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(if (skipped) "Skipped" else "Skip")
                    }

                    Button(
                        onClick = {
                            val answerSummary = if (questions.size == 1) {
                                val q = questions[0]
                                val chosen = selections[0].orEmpty().sorted().mapNotNull { q.options.getOrNull(it) }
                                "My answer to \"${q.question}\": ${chosen.joinToString(", ")}"
                            } else {
                                buildString {
                                    append("My answers:\n")
                                    questions.forEachIndexed { idx, q ->
                                        val chosen = selections[idx].orEmpty().sorted().mapNotNull { q.options.getOrNull(it) }
                                        append("${idx + 1}. ${q.question} → ${chosen.joinToString(", ")}\n")
                                    }
                                }.trim()
                            }
                            submitted = true
                            onSubmitAnswer(answerSummary)
                        },
                        enabled = allAnswered && !submitted,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mcq_submit_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = if (submitted && !skipped) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            when {
                                skipped -> "Skipped"
                                submitted -> "Answer Sent"
                                else -> "Send Answer"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PreviewImageSelectorCard(
    question: String,
    options: List<PreviewImageOption>,
    onGenerateVideo: ((PreviewImageOption) -> Unit)?,
    onSkip: (() -> Unit)?,
    onInspectSvg: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedIdx by remember(options) { mutableIntStateOf(0) }
    var lastStatus by remember(options) { mutableStateOf<String?>(null) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("preview_image_selector_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Collections,
                    contentDescription = "Preview image styles",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "PREVIEW IMAGES · ${options.size} TYPES",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (question.isNotBlank()) {
                Text(
                    text = question,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                options.forEachIndexed { idx, opt ->
                    val isSelected = selectedIdx == idx
                    Surface(
                        modifier = Modifier
                            .width(220.dp)
                            .testTag("preview_image_option_$idx")
                            .clickable {
                                selectedIdx = idx
                                lastStatus = null
                            },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.background)
                            ) {
                                SvgPreviewThumbnail(
                                    svg = opt.svg,
                                    modifier = Modifier.fillMaxSize()
                                )
                                // Transparent interaction layer so taps select card instead of WebView eating touch
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable {
                                            selectedIdx = idx
                                            lastStatus = null
                                        }
                                )
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp),
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f)
                                ) {
                                    Text(
                                        text = opt.style,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (onInspectSvg != null) {
                                        IconButton(
                                            onClick = { onInspectSvg(opt.svg) },
                                            modifier = Modifier.testTag("preview_inspect_$idx")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.OpenInFull,
                                                contentDescription = "Inspect ${opt.style} preview",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected preview",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(end = 4.dp)
                                                .size(20.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = opt.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (opt.description.isNotBlank()) {
                                    Text(
                                        text = opt.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (lastStatus != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = lastStatus!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            val chosenOption = options.getOrNull(selectedIdx)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onSkip != null) {
                    OutlinedButton(
                        onClick = {
                            lastStatus = "Skipped preview selection"
                            onSkip()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("preview_skip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Skip")
                    }
                }

                if (onGenerateVideo != null && chosenOption != null) {
                    Button(
                        onClick = {
                            lastStatus = "Generating video for ${chosenOption.style}…"
                            onGenerateVideo(chosenOption)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preview_generate_video_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "Generate Video (${chosenOption.style})",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SvgPreviewThumbnail(
    svg: String,
    modifier: Modifier = Modifier
) {
    val html = remember(svg) { wrapPreviewSvgHtml(svg) }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.rgb(11, 16, 32))
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                isClickable = false
                isFocusable = false
                settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    domStorageEnabled = false
                    blockNetworkLoads = true
                    blockNetworkImage = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    useWideViewPort = false
                    loadWithOverviewMode = false
                    cacheMode = WebSettings.LOAD_NO_CACHE
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean = true

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val scheme = request?.url?.scheme?.lowercase().orEmpty()
                        return if (scheme == "data" || scheme == "about") null
                        else WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    }
                }
                setOnTouchListener { _, _ -> false }
            }
        },
        update = { webView ->
            if (webView.tag != html) {
                webView.tag = html
                webView.loadDataWithBaseURL(SANDBOX_BASE_URL, html, "text/html", "utf-8", null)
            }
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.destroy()
        }
    )
}

internal fun wrapPreviewSvgHtml(svg: String): String {
    val cleanSvg = normalizeSvgMarkup(svg)
    return """
    <!doctype html>
    <html>
    <head>
      <meta charset="utf-8" />
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
      <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src data:;">
      <style>
        * { box-sizing: border-box; }
        html, body {
          margin: 0; padding: 0; width: 100%; height: 100%;
          overflow: hidden; background: #0B1020;
        }
        .svg-stage {
          position: fixed;
          top: 0;
          right: 0;
          bottom: 0;
          left: 0;
        }
        .svg-stage > svg {
          width: 100% !important;
          height: 100% !important;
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

@Composable
fun InteractiveChecklistCard(
    title: String,
    items: List<ChecklistEntry>,
    onToggleItem: (index: Int, checked: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val doneCount = items.count { it.done }
    val progress = if (items.isNotEmpty()) doneCount.toFloat() / items.size.toFloat() else 0f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("interactive_checklist_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TaskAlt,
                        contentDescription = "Checklist",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title.ifBlank { "Checklist" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$doneCount / ${items.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
            )

            items.forEachIndexed { idx, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleItem(idx, !entry.done) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = entry.done,
                        onCheckedChange = { onToggleItem(idx, it) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDecoration = if (entry.done) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (entry.done) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun PythonVideoPreviewDialog(
    code: String,
    onCopy: () -> Unit,
    onFeedback: (String) -> Unit,
    onSaveArtifact: ((ArtifactItem) -> Unit)? = null,
    workspaceFiles: Map<String, String> = emptyMap(),
    entryPath: String = "main.py",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDesktopOnly = remember(code) { PythonVideoEngine.hasDesktopPythonVideoImports(code) }
    val compiled = remember(code, workspaceFiles, entryPath, isDesktopOnly) {
        if (isDesktopOnly) null
        else runCatching { PythonVideoEngine.compileProject(code, workspaceFiles, entryPath) }.getOrNull()
    }

    var isPlaying by remember { mutableStateOf(true) }
    var currentTimeSec by remember { mutableFloatStateOf(0f) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportStageLabel by remember { mutableStateOf("Generating…") }
    var exportDetailText by remember { mutableStateOf("") }
    var exportedMp4 by remember { mutableStateOf<File?>(null) }
    var renderError by remember { mutableStateOf<String?>(null) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    // 0 = Script/Auto HD, 1 = HD 720p, 2 = FHD 1080p, 3 = 60 FPS
    var qualityPreset by remember { mutableIntStateOf(0) }

    val spec = compiled?.spec ?: PythonVideoEngine.VideoSpec()

    LaunchedEffect(isPlaying, compiled) {
        if (!isPlaying || compiled == null) return@LaunchedEffect
        var lastNs = 0L
        while (isPlaying) {
            withFrameMillis { frameMs ->
                val dt = if (lastNs == 0L) 0f else ((frameMs - lastNs).coerceIn(0L, 64L) / 1000f)
                lastNs = frameMs
                val next = currentTimeSec + dt
                currentTimeSec = if (next >= spec.durationSec) 0f else next
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = 12.dp, vertical = 24.dp)
                .testTag("python_video_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Miku Pro Video Studio",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Python RAM Renderer · ${spec.width}×${spec.height} · ${spec.fps} FPS · ${spec.durationSec}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy Python code",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("python_video_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (compiled == null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = if (isDesktopOnly) {
                                "This script uses desktop Python libraries (numpy, PIL, imageio, or moviepy). Ask Miku AI to convert it to a Live HTML5 Video or built-in make_frame(t) script."
                            } else {
                                "Could not parse this Python animation script for on-device preview. You can copy it or ask Miku AI to regenerate it as a Live HTML5 Video."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    if (compiled.moduleNames.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = "Entry: $entryPath",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            compiled.moduleNames.forEach { mod ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                                ) {
                                    Text(
                                        text = "+ $mod",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                    val aspect = (spec.width.toFloat() / spec.height.toFloat()).coerceIn(0.45f, 2.2f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspect)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawIntoCanvas { composeCanvas ->
                                val native = composeCanvas.nativeCanvas
                                val saveCount = native.save()
                                val sx = size.width / spec.width.toFloat()
                                val sy = size.height / spec.height.toFloat()
                                val result = try {
                                    native.scale(sx, sy)
                                    val frameIdx = (currentTimeSec * spec.fps).toInt()
                                    runCatching {
                                        compiled.renderFrame(native, spec.width, spec.height, currentTimeSec, frameIdx)
                                    }
                                } finally {
                                    runCatching { native.restoreToCount(saveCount) }
                                }
                                val err = result.exceptionOrNull()
                                if (err != null) {
                                    val detail = err.localizedMessage?.takeIf { it.isNotBlank() }
                                        ?: err.message?.takeIf { it.isNotBlank() }
                                        ?: err::class.java.simpleName
                                    val msg = "Frame render error (${String.format(Locale.US, "%.1fs", currentTimeSec)}): $detail"
                                    if (renderError != msg) {
                                        mainHandler.post { if (renderError != msg) renderError = msg }
                                    }
                                } else if (renderError != null) {
                                    mainHandler.post { if (renderError != null) renderError = null }
                                }
                            }
                        }
                    }

                    // Playback Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { isPlaying = !isPlaying },
                            modifier = Modifier.testTag("python_video_play_pause")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play"
                            )
                        }
                        IconButton(
                            onClick = {
                                currentTimeSec = 0f
                                isPlaying = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = "Restart"
                            )
                        }
                        Slider(
                            value = currentTimeSec.coerceIn(0f, spec.durationSec),
                            onValueChange = {
                                isPlaying = false
                                currentTimeSec = it
                            },
                            valueRange = 0f..spec.durationSec,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = String.format(Locale.US, "%.1fs", currentTimeSec),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isExporting) {
                        GenerationProgressCard(
                            stageLabel = exportStageLabel,
                            detailText = exportDetailText,
                            progressPercent = (exportProgress * 100).toInt().coerceIn(0, 100),
                            isMediaGeneration = true
                        )
                    }

                    if (renderError != null) {
                        Text(
                            text = renderError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    // Export quality presets (preserves source aspect ratio)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val presets = listOf("Auto", "720p", "1080p", "60 FPS")
                        presets.forEachIndexed { idx, label ->
                            FilterChip(
                                selected = qualityPreset == idx,
                                onClick = { if (!isExporting) qualityPreset = idx },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                modifier = Modifier.testTag("video_preset_$idx")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (isExporting) return@Button
                                isExporting = true
                                exportProgress = 0.06f
                                exportStageLabel = if (compiled.moduleNames.isNotEmpty()) {
                                    "Linking ${compiled.moduleNames.size + 1} RAM modules…"
                                } else {
                                    "Compiling Python scene in RAM…"
                                }
                                exportDetailText = "Preparing H.264 hardware encoder"
                                renderError = null
                                scope.launch {
                                    try {
                                        val isPortrait = spec.height > spec.width
                                        val targetW = when (qualityPreset) {
                                            1 -> if (isPortrait) 720 else 1280
                                            2 -> if (isPortrait) 1080 else 1920
                                            3 -> spec.width
                                            else -> null
                                        }
                                        val targetH = when (qualityPreset) {
                                            1 -> if (isPortrait) 1280 else 720
                                            2 -> if (isPortrait) 1920 else 1080
                                            3 -> spec.height
                                            else -> null
                                        }
                                        val targetFps = if (qualityPreset == 3) 60 else null
                                        val actualW = targetW ?: spec.width
                                        val actualH = targetH ?: spec.height
                                        val actualFps = targetFps ?: spec.fps
                                        val estFrames = (actualFps * spec.durationSec).toInt().coerceIn(1, 600)
                                        val file = Mp4VideoExporter.exportPythonScriptToMp4(
                                            context = context,
                                            compiled = compiled,
                                            targetWidthOverride = targetW,
                                            targetHeightOverride = targetH,
                                            fpsOverride = targetFps,
                                            onProgress = { p ->
                                                exportProgress = 0.10f + p * 0.78f
                                                val doneFrames = (p * estFrames).toInt().coerceIn(1, estFrames)
                                                exportStageLabel = "Rendering video frames…"
                                                exportDetailText = "Frame $doneFrames/$estFrames · ${actualW}×${actualH} @ ${actualFps} FPS"
                                            }
                                        )
                                        exportProgress = 0.93f
                                        exportStageLabel = "Saving artifact…"
                                        exportDetailText = "Storing MP4 in Artifacts & Movies/MikuAI"
                                        val artifactFile = Mp4VideoExporter.copyToPersistentArtifact(
                                            context = context,
                                            sourceFile = file,
                                            isVideo = true,
                                            prefix = "miku_pro_video"
                                        )
                                        exportedMp4 = artifactFile
                                        Mp4VideoExporter.saveToDeviceGallery(context, file, isVideo = true)
                                        exportProgress = 1f
                                        val qualityTag = when (qualityPreset) {
                                            1 -> "HD 720p"
                                            2 -> "FHD 1080p"
                                            3 -> "60fps"
                                            else -> "${actualW}×${actualH}"
                                        }
                                        onSaveArtifact?.invoke(
                                            ArtifactItem(
                                                title = "Miku Pro Video ($qualityTag)",
                                                kind = ArtifactKind.VIDEO,
                                                filePath = artifactFile.absolutePath,
                                                sourceCode = code,
                                                mimeType = "video/mp4",
                                                width = actualW,
                                                height = actualH,
                                                durationSec = spec.durationSec,
                                                fileSizeBytes = artifactFile.length()
                                            )
                                        )
                                        onFeedback("Saved as Artifact & Movies/MikuAI")
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        renderError = e.localizedMessage ?: "MP4 export failed on this device."
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            },
                            enabled = !isExporting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_python_mp4_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Save MP4")
                        }

                        OutlinedButton(
                            onClick = {
                                if (isExporting) return@OutlinedButton
                                isExporting = true
                                exportProgress = 0.2f
                                exportStageLabel = "Generating PNG frame…"
                                exportDetailText = "Rendering ${spec.width}×${spec.height} from RAM modules"
                                renderError = null
                                scope.launch {
                                    try {
                                        val pngFile = withContext(Dispatchers.Default) {
                                            val bmp = Bitmap.createBitmap(spec.width, spec.height, Bitmap.Config.ARGB_8888)
                                            try {
                                                val c = Canvas(bmp)
                                                compiled.renderFrame(
                                                    c,
                                                    spec.width,
                                                    spec.height,
                                                    currentTimeSec,
                                                    (currentTimeSec * spec.fps).toInt()
                                                )
                                                Mp4VideoExporter.saveBitmapAsPng(context, bmp, "miku_python_frame")
                                            } finally {
                                                if (!bmp.isRecycled) bmp.recycle()
                                            }
                                        }
                                        exportProgress = 0.72f
                                        exportStageLabel = "Saving artifact…"
                                        exportDetailText = "Writing lossless PNG"
                                        val artifactFile = Mp4VideoExporter.copyToPersistentArtifact(
                                            context = context,
                                            sourceFile = pngFile,
                                            isVideo = false,
                                            prefix = "miku_pro_frame"
                                        )
                                        Mp4VideoExporter.saveToDeviceGallery(context, pngFile, isVideo = false)
                                        exportProgress = 1f
                                        onSaveArtifact?.invoke(
                                            ArtifactItem(
                                                title = "Video Frame (${spec.width}×${spec.height})",
                                                kind = ArtifactKind.IMAGE,
                                                filePath = artifactFile.absolutePath,
                                                sourceCode = code,
                                                mimeType = "image/png",
                                                width = spec.width,
                                                height = spec.height,
                                                fileSizeBytes = artifactFile.length()
                                            )
                                        )
                                        onFeedback("Saved as Artifact & Pictures/MikuAI")
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        renderError = e.localizedMessage ?: "Could not save PNG image."
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            },
                            enabled = !isExporting,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Save PNG")
                        }
                    }

                    val mp4File = exportedMp4
                    if (mp4File != null && mp4File.exists()) {
                        FilledTonalButton(
                            onClick = {
                                Mp4VideoExporter.shareMediaFile(context, mp4File, isVideo = true)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Share Rendered MP4 (${mp4File.length() / 1024} KB)")
                        }
                    }
                }
            }
        }
    }
}
