package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.agent.MikuAgentWorkspace
import com.example.data.media.PythonVideoEngine
import com.example.data.model.AgentActionRequest
import com.example.data.model.AgentActionStatus
import com.example.data.model.ArtifactItem
import com.example.data.model.CodingAgentMode
import com.example.data.skills.SkillFileCodec
import com.example.ui.theme.BengaliFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ReadingFontFamily
import org.json.JSONArray
import org.json.JSONObject

internal sealed interface MarkdownBlock {
    data class Heading(val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Numbered(val number: String, val text: String) : MarkdownBlock
    data class Checklist(
        val title: String,
        val items: List<ChecklistEntry>,
        val rawLineIndices: List<Int>,
        val jsonBlockIndex: Int = -1
    ) : MarkdownBlock
    data class Mcq(val questions: List<McqQuestion>) : MarkdownBlock
    data class PreviewGallery(val question: String, val options: List<PreviewImageOption>) : MarkdownBlock
    data class SkillDraft(val name: String, val description: String, val instructions: String) : MarkdownBlock
    data class AgentAction(val action: AgentActionRequest) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Code(val language: String, val code: String) : MarkdownBlock
    data class MathDisplay(val expression: String) : MarkdownBlock
}

@Composable
fun RichMarkdownText(
    content: String,
    modifier: Modifier = Modifier,
    useEditorialFont: Boolean = false,
    onCopyCode: ((String) -> Unit)? = null,
    onSubmitMcqAnswer: ((String) -> Unit)? = null,
    onSubmitPreviewPrompt: ((String) -> Unit)? = null,
    onSaveSkill: ((String, String, String) -> Unit)? = null,
    onContentMutated: ((String) -> Unit)? = null,
    onMediaFeedback: ((String) -> Unit)? = null,
    codingMode: CodingAgentMode = CodingAgentMode.REQUEST,
    actionStatuses: Map<String, AgentActionStatus> = emptyMap(),
    onApproveAgentAction: ((AgentActionRequest) -> Unit)? = null,
    onApproveAgentActionTurbo: ((AgentActionRequest) -> Unit)? = null,
    onDenyAgentAction: ((AgentActionRequest) -> Unit)? = null,
    onSaveArtifact: ((ArtifactItem) -> Unit)? = null,
    workspaceFiles: Map<String, String> = emptyMap()
) {
    val blocks = remember(content) { parseMarkdownBlocks(content) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeInlineBg = MaterialTheme.colorScheme.surfaceContainerHighest
    var previewCode by remember { mutableStateOf<Pair<String, String>?>(null) }
    var previewPythonCode by remember { mutableStateOf<String?>(null) }

    val hasBengali = remember(content) { content.any { it in '\u0980'..'\u09FF' } }
    val readingFamily = when {
        hasBengali -> BengaliFontFamily
        useEditorialFont -> ReadingFontFamily
        else -> MaterialTheme.typography.bodyLarge.fontFamily
    }
    val baseBodyStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = readingFamily)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    Text(
                        text = remember(block.text, primaryColor, codeInlineBg) {
                            formatInlineMarkdown(block.text, primaryColor, codeInlineBg)
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = readingFamily),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                is MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                is MarkdownBlock.Code -> {
                    val isHtmlOrSvg = remember(block.language, block.code) {
                        isRunnablePreviewCode(block.language, block.code)
                    }
                    val isSvg = remember(block.language, block.code, isHtmlOrSvg) {
                        isHtmlOrSvg && isSvgPreview(block.language, block.code)
                    }
                    val isPyLang = remember(block.language) {
                        block.language.lowercase() in setOf("python", "py")
                    }
                    val isDesktopPy = remember(isPyLang, block.code) {
                        isPyLang && PythonVideoEngine.hasDesktopPythonVideoImports(block.code)
                    }
                    val isPythonVideo = remember(isPyLang, isDesktopPy, block.code) {
                        isPyLang && !isDesktopPy && PythonVideoEngine.isRunnablePythonVideo(block.code)
                    }
                    val canConvertDesktopVideo = isDesktopPy && onSubmitPreviewPrompt != null
                    CodeBlockCard(
                        language = block.language,
                        code = block.code,
                        actionLabel = when {
                            isPythonVideo -> "Render Video"
                            canConvertDesktopVideo -> "Convert to Live Video"
                            isHtmlOrSvg && !isSvg -> "Watch & Save MP4"
                            isSvg -> "Preview"
                            else -> null
                        },
                        isVideoAction = isPythonVideo || canConvertDesktopVideo || (isHtmlOrSvg && !isSvg),
                        onRunPreview = when {
                            isPythonVideo -> { { previewPythonCode = block.code } }
                            canConvertDesktopVideo -> {
                                {
                                    onSubmitPreviewPrompt?.invoke(
                                        buildConvertDesktopVideoPrompt(block.code)
                                    )
                                }
                            }
                            isHtmlOrSvg -> { { previewCode = block.language to block.code } }
                            else -> null
                        },
                        onCopy = { onCopyCode?.invoke(block.code) }
                    )
                }

                is MarkdownBlock.MathDisplay -> {
                    MathDisplayCard(
                        expression = block.expression,
                        onCopy = { onCopyCode?.invoke(block.expression) }
                    )
                }

                is MarkdownBlock.Table -> {
                    MarkdownTableCard(
                        headers = block.headers,
                        rows = block.rows,
                        primaryColor = primaryColor,
                        codeInlineBg = codeInlineBg,
                        onCopyTable = {
                            val tsv = buildString {
                                append(block.headers.joinToString("\t"))
                                block.rows.forEach { row ->
                                    append('\n')
                                    append(row.joinToString("\t"))
                                }
                            }
                            onCopyCode?.invoke(tsv)
                        }
                    )
                }

                is MarkdownBlock.Mcq -> {
                    McqQuizCard(
                        questions = block.questions,
                        onSubmitAnswer = onSubmitMcqAnswer
                    )
                }

                is MarkdownBlock.PreviewGallery -> {
                    val actionSink = onSubmitPreviewPrompt ?: onSubmitMcqAnswer
                    PreviewImageSelectorCard(
                        question = block.question,
                        options = block.options,
                        onGenerateVideo = if (actionSink != null) {
                            { option ->
                                actionSink(
                                    "Generate the video now based on my selected preview image: " +
                                        "${option.style} — \"${option.title}\" (${option.description}). " +
                                        "Output a complete, self-contained HTML5 / Canvas / JavaScript animation inside one ```html block (zero external URLs, no pip install commands)."
                                )
                            }
                        } else null,
                        onSkip = if (actionSink != null) {
                            { actionSink("Skip preview image selection and generate the best video directly.") }
                        } else null,
                        onInspectSvg = { svg ->
                            previewCode = "svg" to svg
                        }
                    )
                }

                is MarkdownBlock.SkillDraft -> {
                    ChatSkillDraftCard(
                        name = block.name,
                        description = block.description,
                        instructions = block.instructions,
                        onSaveAndEnable = onSaveSkill
                    )
                }

                is MarkdownBlock.AgentAction -> {
                    val status = actionStatuses[block.action.id] ?: AgentActionStatus.PENDING_PERMISSION
                    AgentActionCard(
                        action = block.action,
                        status = status,
                        codingMode = codingMode,
                        onApprove = { act -> onApproveAgentAction?.invoke(act) },
                        onApproveAndTurbo = { act -> onApproveAgentActionTurbo?.invoke(act) },
                        onDeny = { act -> onDenyAgentAction?.invoke(act) },
                        onCopyContent = onCopyCode,
                        onRunPreview = { lang, content -> previewCode = lang to content },
                        onRunPythonPreview = { pyContent -> previewPythonCode = pyContent },
                        onConvertDesktopVideo = onSubmitPreviewPrompt?.let { submit ->
                            { legacyCode -> submit(buildConvertDesktopVideoPrompt(legacyCode)) }
                        }
                    )
                }

                is MarkdownBlock.Checklist -> {
                    var localItems by remember(block) { mutableStateOf(block.items) }
                    InteractiveChecklistCard(
                        title = block.title,
                        items = localItems,
                        onToggleItem = { itemIdx, newChecked ->
                            localItems = localItems.mapIndexed { i, entry ->
                                if (i == itemIdx) entry.copy(done = newChecked) else entry
                            }
                            if (onContentMutated != null) {
                                val updated = applyChecklistToggle(content, block, itemIdx, newChecked)
                                if (updated != content) {
                                    onContentMutated(updated)
                                }
                            }
                        }
                    )
                }

                is MarkdownBlock.Numbered -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = baseBodyStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = primaryColor,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = remember(block.text, primaryColor, codeInlineBg) {
                                formatInlineMarkdown(block.text, primaryColor, codeInlineBg)
                            },
                            style = baseBodyStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = baseBodyStyle.copy(fontWeight = FontWeight.Bold),
                            color = primaryColor,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = remember(block.text, primaryColor, codeInlineBg) {
                                formatInlineMarkdown(block.text, primaryColor, codeInlineBg)
                            },
                            style = baseBodyStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = remember(block.text, primaryColor, codeInlineBg) {
                            formatInlineMarkdown(block.text, primaryColor, codeInlineBg)
                        },
                        style = baseBodyStyle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    val pendingPreview = previewCode
    if (pendingPreview != null) {
        CodePreviewDialog(
            language = pendingPreview.first,
            code = pendingPreview.second,
            onCopy = { onCopyCode?.invoke(pendingPreview.second) },
            onFeedback = { msg -> onMediaFeedback?.invoke(msg) ?: onCopyCode?.invoke(msg) },
            onSaveArtifact = onSaveArtifact,
            onDismiss = { previewCode = null }
        )
    }

    val pendingPy = previewPythonCode
    if (pendingPy != null) {
        PythonVideoPreviewDialog(
            code = pendingPy,
            onCopy = { onCopyCode?.invoke(pendingPy) },
            onFeedback = { msg -> onMediaFeedback?.invoke(msg) ?: onCopyCode?.invoke(msg) },
            onSaveArtifact = onSaveArtifact,
            workspaceFiles = workspaceFiles,
            onDismiss = { previewPythonCode = null }
        )
    }
}

@Composable
private fun MarkdownTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    primaryColor: Color,
    codeInlineBg: Color,
    onCopyTable: () -> Unit
) {
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    val colWidths = remember(headers, rows, colCount) {
        (0 until colCount).map { colIdx ->
            val headerLen = headers.getOrNull(colIdx)?.length ?: 0
            val maxRowLen = rows.maxOfOrNull { it.getOrNull(colIdx)?.length ?: 0 } ?: 0
            val maxChars = maxOf(headerLen, maxRowLen)
            (maxChars * 7.6f + 26f).coerceIn(88f, 220f).dp
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("markdown_table_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TableChart,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "TABLE · ${rows.size} ROWS",
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryColor
                    )
                }
                IconButton(onClick = onCopyTable) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy table",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier
                        .background(primaryColor.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (c in 0 until colCount) {
                        val headerText = headers.getOrNull(c).orEmpty()
                        Text(
                            text = formatInlineMarkdown(headerText, primaryColor, codeInlineBg),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryColor,
                            modifier = Modifier.width(colWidths[c])
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                rows.forEachIndexed { idx, row ->
                    Row(
                        modifier = Modifier
                            .background(
                                if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.35f)
                                else Color.Transparent
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        for (c in 0 until colCount) {
                            val cellText = row.getOrNull(c).orEmpty()
                            Text(
                                text = formatInlineMarkdown(cellText, primaryColor, codeInlineBg),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.width(colWidths[c])
                            )
                        }
                    }
                    if (idx != rows.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MathDisplayCard(
    expression: String,
    onCopy: () -> Unit
) {
    val pretty = remember(expression) { formatLatexSymbols(expression) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
            ) {
                Text(
                    text = pretty,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy formula",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    actionLabel: String?,
    isVideoAction: Boolean,
    onRunPreview: (() -> Unit)?,
    onCopy: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.ifBlank { "code" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (actionLabel != null && onRunPreview != null) {
                        TextButton(
                            onClick = onRunPreview,
                            modifier = Modifier.testTag("run_code_preview_button")
                        ) {
                            Icon(
                                imageVector = if (isVideoAction) Icons.Rounded.Movie else Icons.Rounded.PlayArrow,
                                contentDescription = actionLabel,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onCopy) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy code",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            ) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private fun buildConvertDesktopVideoPrompt(legacyPythonCode: String): String =
    "Convert this Python video script directly into a complete, self-contained HTML5 / Canvas / JavaScript (`<!doctype html>` with `window.__mikuRenderAt`) video and emit both `miku-action` (`create_file` `.html` and `create_artifact` `kind: \"VIDEO\"`) and a ```html block so it plays live and exports as MP4 inside Miku AI. Do NOT output pip install or python CLI instructions:\n\n```python\n${legacyPythonCode.take(5_000)}\n```"

private val HEADING_REGEX = Regex("^#{1,4}\\s+(.*)")
private val TASK_REGEX = Regex("^(?:[-*]\\s+)?\\[( |x|X)\\]\\s+(.*)")
private val NUMBERED_REGEX = Regex("^(\\d+)[.)]\\s+(.*)")
private val HR_REGEX = Regex("^([-*_])\\s*(\\1\\s*){2,}$")
private val TABLE_SEP_REGEX = Regex("^\\|?\\s*:?-{1,}:?\\s*(\\|\\s*:?-{1,}:?\\s*)+\\|?$")

private fun splitTableCells(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

private fun parseMcqJson(raw: String): List<McqQuestion>? {
    return try {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            parseMcqArray(arr)
        } else {
            val obj = JSONObject(trimmed)
            if (obj.has("questions")) {
                parseMcqArray(obj.getJSONArray("questions"))
            } else {
                parseSingleMcq(obj)?.let { listOf(it) }
            }
        }
    } catch (_: Exception) {
        null
    }
}

private fun parseMcqArray(arr: JSONArray): List<McqQuestion>? {
    val list = buildList {
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            parseSingleMcq(item)?.let(::add)
        }
    }
    return list.takeIf { it.isNotEmpty() }
}

private fun parseSingleMcq(obj: JSONObject): McqQuestion? {
    val q = obj.optString("question").trim()
    val optsArr = obj.optJSONArray("options") ?: return null
    val options = buildList {
        for (i in 0 until optsArr.length()) {
            val opt = optsArr.optString(i).trim()
            if (opt.isNotEmpty()) add(opt)
        }
    }
    if (q.isEmpty() || options.size < 2) return null
    val multi = obj.optBoolean("multiSelect", obj.optBoolean("multi_select", false))
    return McqQuestion(question = q, options = options, multiSelect = multi)
}

internal fun parsePreviewGalleryJson(raw: String): Pair<String, List<PreviewImageOption>>? {
    val sanitized = raw.trim()
        .replace("\r\n", "\n")
    val parsedPair = runCatching {
        if (sanitized.startsWith("[")) {
            val arr = JSONArray(sanitized)
            "" to parsePreviewOptionsArray(arr)
        } else {
            val obj = JSONObject(sanitized)
            val question = obj.optString("question", obj.optString("prompt", obj.optString("title", ""))).trim()
            val arr = obj.optJSONArray("options")
                ?: obj.optJSONArray("previews")
                ?: obj.optJSONArray("images")
                ?: return@runCatching null
            question to parsePreviewOptionsArray(arr)
        }
    }.getOrNull()

    if (parsedPair != null && parsedPair.second.isNotEmpty()) {
        return parsedPair.first to parsedPair.second.take(3)
    }

    // Fallback when model embeds literal newlines inside "svg" JSON string values
    val collapsed = sanitized.replace("\n", " ")
    return runCatching {
        if (collapsed.startsWith("[")) {
            val arr = JSONArray(collapsed)
            val opts = parsePreviewOptionsArray(arr).take(3)
            if (opts.isEmpty()) null else "" to opts
        } else {
            val obj = JSONObject(collapsed)
            val question = obj.optString("question", obj.optString("prompt", obj.optString("title", ""))).trim()
            val arr = obj.optJSONArray("options")
                ?: obj.optJSONArray("previews")
                ?: obj.optJSONArray("images")
                ?: return@runCatching null
            val opts = parsePreviewOptionsArray(arr).take(3)
            if (opts.isEmpty()) null else question to opts
        }
    }.getOrNull()
}

private fun parsePreviewOptionsArray(arr: JSONArray): List<PreviewImageOption> {
    val defaultStyles = listOf("Cinematic", "Minimal Vector", "Neon Anime")
    return buildList {
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val style = item.optString("style", item.optString("type", defaultStyles.getOrElse(i) { "Style ${i + 1}" })).trim()
                .ifEmpty { defaultStyles.getOrElse(i) { "Style ${i + 1}" } }
            val title = item.optString("title", item.optString("label", "Concept ${i + 1}")).trim()
                .ifEmpty { "Concept ${i + 1}" }
            val desc = item.optString("description", item.optString("desc", "")).trim()
            val rawSvg = item.optString("svg", "").trim()
            val svg = if (rawSvg.contains("<svg", ignoreCase = true) && rawSvg.contains("</svg>", ignoreCase = true)) {
                rawSvg
            } else {
                buildFallbackPreviewSvg(index = i, style = style, title = title)
            }
            add(PreviewImageOption(style = style, title = title, description = desc, svg = svg))
        }
    }
}

private fun buildFallbackPreviewSvg(index: Int, style: String, title: String): String {
    val palettes = listOf(
        Triple("#0F172A", "#38BDF8", "#A855F7"),
        Triple("#18181B", "#39C5BB", "#FDE047"),
        Triple("#1E1B4B", "#F472B6", "#60A5FA")
    )
    val (bg, c1, c2) = palettes[index % palettes.size]
    val safeTitle = title.replace("<", "").replace(">", "").take(26)
    val safeStyle = style.replace("<", "").replace(">", "").take(22)
    return """
        <svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 400 240'>
          <defs>
            <linearGradient id='g$index' x1='0' y1='0' x2='1' y2='1'>
              <stop offset='0%' stop-color='$bg'/>
              <stop offset='55%' stop-color='$c1' stop-opacity='0.35'/>
              <stop offset='100%' stop-color='$c2' stop-opacity='0.45'/>
            </linearGradient>
          </defs>
          <rect width='400' height='240' fill='url(#g$index)'/>
          <circle cx='300' cy='80' r='56' fill='$c1' fill-opacity='0.32'/>
          <circle cx='120' cy='165' r='74' fill='$c2' fill-opacity='0.24'/>
          <path d='M0 190 Q 100 130 200 175 T 400 155 L 400 240 L 0 240 Z' fill='$c1' fill-opacity='0.25'/>
          <text x='24' y='198' fill='#F8FAFC' font-family='sans-serif' font-size='18' font-weight='bold'>$safeTitle</text>
          <text x='24' y='220' fill='$c1' font-family='sans-serif' font-size='12'>$safeStyle</text>
        </svg>
    """.trimIndent()
}

private fun parseChecklistJson(raw: String, jsonBlockIndex: Int): MarkdownBlock.Checklist? {
    return try {
        val obj = JSONObject(raw.trim())
        val title = obj.optString("title", "Checklist").trim()
        val arr = obj.optJSONArray("items") ?: return null
        val entries = buildList {
            for (i in 0 until arr.length()) {
                when (val rawItem = arr.opt(i)) {
                    is JSONObject -> {
                        val txt = rawItem.optString("text").trim()
                        if (txt.isNotEmpty()) {
                            add(ChecklistEntry(txt, rawItem.optBoolean("done", false)))
                        }
                    }
                    is String -> {
                        if (rawItem.trim().isNotEmpty()) add(ChecklistEntry(rawItem.trim(), false))
                    }
                }
            }
        }
        if (entries.isEmpty()) null
        else MarkdownBlock.Checklist(
            title = title,
            items = entries,
            rawLineIndices = emptyList(),
            jsonBlockIndex = jsonBlockIndex
        )
    } catch (_: Exception) {
        null
    }
}

private fun applyChecklistToggle(
    raw: String,
    block: MarkdownBlock.Checklist,
    itemIdx: Int,
    checked: Boolean
): String {
    if (block.jsonBlockIndex >= 0) {
        val regex = Regex("```(?:miku-checklist|checklist)\\s*\\n([\\s\\S]*?)\\n```", RegexOption.IGNORE_CASE)
        val matches = regex.findAll(raw).toList()
        val targetMatch = matches.getOrNull(block.jsonBlockIndex) ?: return raw
        val jsonBody = targetMatch.groupValues[1]
        val updatedJson = try {
            val obj = JSONObject(jsonBody.trim())
            val arr = obj.optJSONArray("items") ?: return raw
            if (itemIdx !in 0 until arr.length()) return raw
            when (val entry = arr.opt(itemIdx)) {
                is JSONObject -> entry.put("done", checked)
                is String -> arr.put(itemIdx, JSONObject().put("text", entry).put("done", checked))
            }
            obj.toString()
        } catch (_: Exception) {
            return raw
        }
        return raw.replaceRange(targetMatch.groups[1]!!.range, updatedJson)
    }

    val lineIndex = block.rawLineIndices.getOrNull(itemIdx) ?: return raw
    val lines = raw.lines().toMutableList()
    val original = lines.getOrNull(lineIndex) ?: return raw
    val mark = if (checked) "x" else " "
    lines[lineIndex] = original.replaceFirst(Regex("\\[( |x|X)\\]"), "[$mark]")
    return lines.joinToString("\n")
}

internal fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val lines = raw.lines()
    val result = mutableListOf<MarkdownBlock>()
    val paragraphBuffer = mutableListOf<String>()
    val tableBuffer = mutableListOf<String>()
    val taskEntries = mutableListOf<ChecklistEntry>()
    val taskLineIndices = mutableListOf<Int>()
    var inCode = false
    var inMath = false
    var codeLang = ""
    var checklistJsonCount = 0
    val codeBuffer = mutableListOf<String>()
    val mathBuffer = mutableListOf<String>()

    fun flushParagraph() {
        val text = paragraphBuffer.joinToString("\n").trim()
        if (text.isNotEmpty()) result.add(MarkdownBlock.Paragraph(text))
        paragraphBuffer.clear()
    }

    fun flushTasks() {
        if (taskEntries.isEmpty()) return
        result.add(
            MarkdownBlock.Checklist(
                title = "Checklist",
                items = taskEntries.toList(),
                rawLineIndices = taskLineIndices.toList()
            )
        )
        taskEntries.clear()
        taskLineIndices.clear()
    }

    fun flushTable() {
        if (tableBuffer.isEmpty()) return
        if (tableBuffer.size >= 2 && TABLE_SEP_REGEX.matches(tableBuffer[1].trim())) {
            val headers = splitTableCells(tableBuffer[0])
            val rows = tableBuffer.drop(2)
                .filter { it.contains('|') }
                .map { splitTableCells(it) }
            result.add(MarkdownBlock.Table(headers, rows))
        } else {
            tableBuffer.forEach { paragraphBuffer.add(it) }
        }
        tableBuffer.clear()
    }

    for (lineIdx in lines.indices) {
        val line = lines[lineIdx]
        val trimmed = line.trim()

        fun emitCodeBlock(lang: String, rawCode: String) {
            val normLang = lang.lowercase()
            when {
                normLang == "miku-mcq" || normLang == "mcq" -> {
                    val parsed = parseMcqJson(rawCode)
                    if (parsed != null) {
                        result.add(MarkdownBlock.Mcq(parsed))
                    } else {
                        result.add(MarkdownBlock.Code(lang, rawCode))
                    }
                }
                normLang == "miku-previews" || normLang == "previews" -> {
                    val parsed = parsePreviewGalleryJson(rawCode)
                    if (parsed != null) {
                        result.add(MarkdownBlock.PreviewGallery(parsed.first, parsed.second))
                    } else {
                        result.add(MarkdownBlock.Code(lang, rawCode))
                    }
                }
                normLang == "miku-checklist" || normLang == "checklist" -> {
                    val idx = checklistJsonCount++
                    val parsed = parseChecklistJson(rawCode, idx)
                    if (parsed != null) {
                        result.add(parsed)
                    } else {
                        result.add(MarkdownBlock.Code(lang, rawCode))
                    }
                }
                normLang == "miku-skill" || normLang == "skill" -> {
                    val parsed = runCatching { SkillFileCodec.parseAiSkillDraftResponse(rawCode, "Custom Skill") }.getOrNull()
                    if (parsed != null && parsed.instructions.isNotBlank()) {
                        result.add(MarkdownBlock.SkillDraft(parsed.name, parsed.description, parsed.instructions))
                    } else {
                        result.add(MarkdownBlock.Code(lang, rawCode))
                    }
                }
                normLang == "miku-action" || normLang == "action" -> {
                    val parsed = MikuAgentWorkspace.parseActionBlock(rawCode)
                    if (parsed != null) {
                        result.add(MarkdownBlock.AgentAction(parsed))
                    } else {
                        result.add(MarkdownBlock.Code(lang, rawCode))
                    }
                }
                else -> {
                    result.add(MarkdownBlock.Code(lang, rawCode))
                }
            }
        }

        if (inCode) {
            if (trimmed.startsWith("```")) {
                emitCodeBlock(codeLang, codeBuffer.joinToString("\n"))
                codeBuffer.clear()
                codeLang = ""
                inCode = false
            } else if (trimmed.endsWith("```") && codeLang.lowercase() in setOf(
                    "miku-action", "action", "miku-mcq", "mcq",
                    "miku-previews", "previews", "miku-checklist", "checklist",
                    "miku-skill", "skill"
                )
            ) {
                val withoutFence = line.substringBeforeLast("```")
                if (withoutFence.isNotBlank()) codeBuffer.add(withoutFence)
                emitCodeBlock(codeLang, codeBuffer.joinToString("\n"))
                codeBuffer.clear()
                codeLang = ""
                inCode = false
            } else {
                codeBuffer.add(line)
            }
            continue
        }
        if (inMath) {
            if (trimmed.endsWith("\\]") || trimmed.endsWith("$$")) {
                val remainder = trimmed.removeSuffix("\\]").removeSuffix("$$").trim()
                if (remainder.isNotEmpty()) mathBuffer.add(remainder)
                result.add(MarkdownBlock.MathDisplay(mathBuffer.joinToString("\n")))
                mathBuffer.clear()
                inMath = false
            } else {
                mathBuffer.add(trimmed)
            }
            continue
        }

        // Table detection: starts with '|' OR consecutive pipe lines with separator row
        val nextLineTrimmed = lines.getOrNull(lineIdx + 1)?.trim().orEmpty()
        val looksLikeTableStart = tableBuffer.isEmpty() &&
            trimmed.contains('|') &&
            (trimmed.startsWith('|') || TABLE_SEP_REGEX.matches(nextLineTrimmed))
        val continuesTable = tableBuffer.isNotEmpty() && trimmed.contains('|')
        if (looksLikeTableStart || continuesTable) {
            flushParagraph()
            flushTasks()
            tableBuffer.add(trimmed)
            continue
        }
        flushTable()

        if (TASK_REGEX.matches(trimmed)) {
            flushParagraph()
            val m = TASK_REGEX.find(trimmed)!!
            taskEntries.add(ChecklistEntry(text = m.groupValues[2].trim(), done = m.groupValues[1] != " "))
            taskLineIndices.add(lineIdx)
            continue
        }
        flushTasks()

        when {
            trimmed.startsWith("```") -> {
                flushParagraph()
                val afterFence = trimmed.removePrefix("```").trim()
                val inlineJsonIdx = afterFence.indexOfAny(charArrayOf('{', '['))
                if (inlineJsonIdx > 0) {
                    val tag = afterFence.substring(0, inlineJsonIdx).trim()
                    val inlineBody = afterFence.substring(inlineJsonIdx)
                    val normTag = tag.lowercase()
                    if (normTag in setOf(
                            "miku-action", "action", "miku-mcq", "mcq",
                            "miku-previews", "previews", "miku-checklist", "checklist",
                            "miku-skill", "skill"
                        )
                    ) {
                        val closeIdx = inlineBody.indexOf("```")
                        if (closeIdx >= 0) {
                            val jsonPart = inlineBody.substring(0, closeIdx)
                            emitCodeBlock(tag, jsonPart)
                            val trailing = inlineBody.substring(closeIdx + 3).trim()
                            if (trailing.isNotEmpty()) paragraphBuffer.add(trailing)
                        } else {
                            codeLang = tag
                            codeBuffer.add(inlineBody)
                            inCode = true
                        }
                    } else {
                        codeLang = afterFence
                        inCode = true
                    }
                } else {
                    codeLang = afterFence
                    inCode = true
                }
            }

            (trimmed.startsWith("\\[") && trimmed.endsWith("\\]") && trimmed.length > 4) ||
                (trimmed.startsWith("$$") && trimmed.endsWith("$$") && trimmed.length > 4) -> {
                flushParagraph()
                val expr = trimmed.removePrefix("\\[").removeSuffix("\\]")
                    .removePrefix("$$").removeSuffix("$$").trim()
                result.add(MarkdownBlock.MathDisplay(expr))
            }

            trimmed.startsWith("\\[") || trimmed == "$$" -> {
                flushParagraph()
                inMath = true
                val remainder = trimmed.removePrefix("\\[").removePrefix("$$").trim()
                if (remainder.isNotEmpty()) mathBuffer.add(remainder)
            }

            trimmed.isEmpty() -> flushParagraph()
            HR_REGEX.matches(trimmed) -> {
                flushParagraph()
                result.add(MarkdownBlock.Divider)
            }

            HEADING_REGEX.matches(trimmed) -> {
                flushParagraph()
                val title = HEADING_REGEX.find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
                result.add(MarkdownBlock.Heading(title))
            }

            NUMBERED_REGEX.matches(trimmed) -> {
                flushParagraph()
                val m = NUMBERED_REGEX.find(trimmed)!!
                result.add(MarkdownBlock.Numbered(number = m.groupValues[1], text = m.groupValues[2].trim()))
            }

            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                flushParagraph()
                result.add(MarkdownBlock.Bullet(trimmed.drop(2).trim()))
            }

            else -> paragraphBuffer.add(trimmed)
        }
    }
    flushTable()
    flushTasks()
    if (inCode && codeBuffer.isNotEmpty()) {
        val codeContent = codeBuffer.joinToString("\n")
        when (codeLang.lowercase()) {
            "miku-previews", "previews" -> result.add(MarkdownBlock.Paragraph("Generating 3 preview images…"))
            "miku-skill", "skill" -> result.add(MarkdownBlock.Paragraph("Drafting SKILL.md skill file…"))
            "miku-action", "action" -> result.add(MarkdownBlock.Paragraph("Preparing workspace action…"))
            "miku-mcq", "mcq", "miku-checklist", "checklist" ->
                result.add(MarkdownBlock.Paragraph("Loading interactive block…"))
            else -> result.add(MarkdownBlock.Code(codeLang, codeContent))
        }
    }
    if (inMath && mathBuffer.isNotEmpty()) {
        result.add(MarkdownBlock.MathDisplay(mathBuffer.joinToString("\n")))
    }
    flushParagraph()
    return result
}

private fun formatInlineMarkdown(
    text: String,
    accentColor: Color,
    inlineCodeBg: Color
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("\\(", i) -> {
                val end = text.indexOf("\\)", i + 2)
                if (end != -1) {
                    val expr = formatLatexSymbols(text.substring(i + 2, end).trim())
                    withStyle(
                        SpanStyle(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            background = inlineCodeBg,
                            color = accentColor
                        )
                    ) {
                        append(" $expr ")
                    }
                    i = end + 2
                } else {
                    append(text[i]); i++
                }
            }

            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end != -1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i]); i++
                }
            }

            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            background = inlineCodeBg,
                            color = accentColor
                        )
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    append(text[i]); i++
                }
            }

            text[i] == '[' -> {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket != -1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen != -1) {
                        withStyle(SpanStyle(color = accentColor, textDecoration = TextDecoration.Underline)) {
                            append(text.substring(i + 1, closeBracket))
                        }
                        i = closeParen + 1
                        continue
                    }
                }
                append(text[i]); i++
            }

            text[i] == '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end != -1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i]); i++
                }
            }

            else -> {
                append(text[i]); i++
            }
        }
    }
}

private fun formatLatexSymbols(raw: String): String = raw
    .replace("\\geq", "≥")
    .replace("\\ge", "≥")
    .replace("\\leq", "≤")
    .replace("\\le", "≤")
    .replace("\\neq", "≠")
    .replace("\\ne", "≠")
    .replace("\\approx", "≈")
    .replace("\\equiv", "≡")
    .replace("\\times", "×")
    .replace("\\cdot", "·")
    .replace("\\pm", "±")
    .replace("\\sqrt", "√")
    .replace("\\infty", "∞")
    .replace("\\sum", "∑")
    .replace("\\prod", "∏")
    .replace("\\int", "∫")
    .replace("\\Rightarrow", "⇒")
    .replace("\\implies", "⇒")
    .replace("\\Leftrightarrow", "⇔")
    .replace("\\iff", "⇔")
    .replace("\\rightarrow", "→")
    .replace("\\to", "→")
    .replace("\\in", "∈")
    .replace("\\notin", "∉")
    .replace("\\subset", "⊂")
    .replace("\\forall", "∀")
    .replace("\\exists", "∃")
    .replace("\\alpha", "α")
    .replace("\\beta", "β")
    .replace("\\gamma", "γ")
    .replace("\\delta", "δ")
    .replace("\\theta", "θ")
    .replace("\\lambda", "λ")
    .replace("\\pi", "π")
    .replace("\\sigma", "σ")
    .replace("\\phi", "φ")
    .replace("\\angle", "∠")
    .replace("\\triangle", "△")
    .replace("\\circ", "°")
    .replace("\\ldots", "…")
    .replace("\\cdots", "⋯")
    .replace("\\quad", "  ")
    .replace("\\,", " ")
