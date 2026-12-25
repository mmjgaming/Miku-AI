package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.media.Mp4VideoExporter
import com.example.data.media.PythonVideoEngine
import com.example.data.model.ArtifactItem
import com.example.data.model.ArtifactKind
import com.example.data.model.Conversation
import com.example.data.model.StudioOutput
import com.example.ui.components.CodePreviewDialog
import com.example.ui.components.PythonVideoPreviewDialog
import com.example.ui.components.RichMarkdownText
import com.example.ui.components.SampleModeBanner
import com.example.ui.components.isRunnablePreviewCode
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    ARTIFACTS("Artifacts"),
    PINNED("Pinned"),
    CHATS("Chats"),
    STUDIO("Studio")
}

private sealed class LibraryEntry(val sortKey: Long, val isPinned: Boolean) {
    data class ChatItem(val conversation: Conversation) :
        LibraryEntry(conversation.updatedAt, conversation.isPinned)

    data class StudioItem(val output: StudioOutput) :
        LibraryEntry(output.createdAt, output.isPinned)

    data class ArtifactEntry(val artifact: ArtifactItem) :
        LibraryEntry(artifact.createdAt, artifact.isPinned)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    conversations: List<Conversation>,
    studioOutputs: List<StudioOutput>,
    isLiveAiEnabled: Boolean,
    onOpenConversation: (String) -> Unit,
    onTogglePinConversation: (String, Boolean) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onTogglePinStudioOutput: (String, Boolean) -> Unit,
    onDeleteStudioOutput: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    artifacts: List<ArtifactItem> = emptyList(),
    onTogglePinArtifact: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteArtifact: (String) -> Unit = {},
    onSaveArtifact: (ArtifactItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var previewOutput by remember { mutableStateOf<StudioOutput?>(null) }
    var previewArtifact by remember { mutableStateOf<ArtifactItem?>(null) }
    var pendingDeleteChat by remember { mutableStateOf<Conversation?>(null) }
    var pendingDeleteOutput by remember { mutableStateOf<StudioOutput?>(null) }
    var pendingDeleteArtifact by remember { mutableStateOf<ArtifactItem?>(null) }
    var pendingRenameChat by remember { mutableStateOf<Conversation?>(null) }

    val clipboard = LocalClipboardManager.current

    val entries = remember(conversations, studioOutputs, artifacts, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        val list = mutableListOf<LibraryEntry>()
        if (filter == LibraryFilter.ALL || filter == LibraryFilter.CHATS || filter == LibraryFilter.PINNED) {
            conversations.forEach { conv ->
                val matchesFilter = filter != LibraryFilter.PINNED || conv.isPinned
                val matchesQuery = q.isEmpty() ||
                    conv.title.lowercase().contains(q) ||
                    conv.preview.lowercase().contains(q)
                if (matchesFilter && matchesQuery) list.add(LibraryEntry.ChatItem(conv))
            }
        }
        if (filter == LibraryFilter.ALL || filter == LibraryFilter.ARTIFACTS || filter == LibraryFilter.PINNED) {
            artifacts.forEach { art ->
                val matchesFilter = filter != LibraryFilter.PINNED || art.isPinned
                val matchesQuery = q.isEmpty() ||
                    art.title.lowercase().contains(q) ||
                    art.kind.label.lowercase().contains(q) ||
                    art.sourceCode.lowercase().contains(q)
                if (matchesFilter && matchesQuery) list.add(LibraryEntry.ArtifactEntry(art))
            }
        }
        if (filter == LibraryFilter.ALL || filter == LibraryFilter.STUDIO || filter == LibraryFilter.PINNED) {
            studioOutputs.forEach { out ->
                val matchesFilter = filter != LibraryFilter.PINNED || out.isPinned
                val matchesQuery = q.isEmpty() ||
                    out.templateTitle.lowercase().contains(q) ||
                    out.inputSummary.lowercase().contains(q) ||
                    out.outputText.lowercase().contains(q)
                if (matchesFilter && matchesQuery) list.add(LibraryEntry.StudioItem(out))
            }
        }
        list.sortedWith(compareByDescending<LibraryEntry> { it.isPinned }.thenByDescending { it.sortKey })
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.library_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${conversations.size} chats · ${artifacts.size} artifacts · ${studioOutputs.size} studio saves",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.library_search_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search library"
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LibraryFilter.entries.forEach { item ->
                    FilterChip(
                        selected = filter == item,
                        onClick = { filter = item },
                        label = { Text(item.label) },
                        modifier = Modifier.testTag("library_filter_${item.name.lowercase()}")
                    )
                }
            }

            if (entries.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_chats_1797845599641),
                        contentDescription = "Empty library illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 220.dp, height = 160.dp)
                            .clip(RoundedCornerShape(22.dp))
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (searchQuery.isBlank()) {
                            stringResource(R.string.library_empty_title)
                        } else {
                            "No matching items"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (searchQuery.isBlank()) {
                            stringResource(R.string.library_empty_subtitle)
                        } else {
                            "Try a different keyword or filter."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(
                        items = entries,
                        key = { entry ->
                            when (entry) {
                                is LibraryEntry.ChatItem -> "c_${entry.conversation.id}"
                                is LibraryEntry.StudioItem -> "s_${entry.output.id}"
                                is LibraryEntry.ArtifactEntry -> "a_${entry.artifact.id}"
                            }
                        }
                    ) { entry ->
                        when (entry) {
                            is LibraryEntry.ChatItem -> {
                                val conv = entry.conversation
                                LibraryCard(
                                    badge = "CHAT · ${conv.messageCount} msgs",
                                    isChat = true,
                                    title = conv.title,
                                    preview = conv.preview.ifBlank { "No messages yet" },
                                    timestamp = conv.updatedAt,
                                    isPinned = conv.isPinned,
                                    onClick = { onOpenConversation(conv.id) },
                                    onTogglePin = { onTogglePinConversation(conv.id, conv.isPinned) },
                                    onRename = { pendingRenameChat = conv },
                                    onDelete = { pendingDeleteChat = conv }
                                )
                            }

                            is LibraryEntry.StudioItem -> {
                                val out = entry.output
                                LibraryCard(
                                    badge = "STUDIO · ${out.optionSelected}",
                                    isChat = false,
                                    title = out.templateTitle,
                                    preview = out.inputSummary,
                                    timestamp = out.createdAt,
                                    isPinned = out.isPinned,
                                    onClick = { previewOutput = out },
                                    onTogglePin = { onTogglePinStudioOutput(out.id, out.isPinned) },
                                    onRename = null,
                                    onDelete = { pendingDeleteOutput = out }
                                )
                            }

                            is LibraryEntry.ArtifactEntry -> {
                                val art = entry.artifact
                                val meta = buildString {
                                    if (art.width > 0 && art.height > 0) append("${art.width}×${art.height}")
                                    if (art.durationSec > 0f) {
                                        if (isNotEmpty()) append(" · ")
                                        append(String.format(Locale.US, "%.1fs", art.durationSec))
                                    }
                                    if (art.fileSizeBytes > 0L) {
                                        if (isNotEmpty()) append(" · ")
                                        val kb = art.fileSizeBytes / 1024L
                                        append(if (kb >= 1024L) String.format(Locale.US, "%.1f MB", kb / 1024f) else "${kb} KB")
                                    }
                                }.ifBlank {
                                    if (art.sourceCode.isNotBlank()) "Code artifact · tap to inspect or render" else "Saved artifact"
                                }
                                LibraryCard(
                                    badge = "ARTIFACT · ${art.kind.label.uppercase()}",
                                    isChat = false,
                                    title = art.title,
                                    preview = meta,
                                    timestamp = art.createdAt,
                                    isPinned = art.isPinned,
                                    onClick = { previewArtifact = art },
                                    onTogglePin = { onTogglePinArtifact(art.id, art.isPinned) },
                                    onRename = null,
                                    onDelete = { pendingDeleteArtifact = art }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (previewOutput != null) {
        val output = previewOutput!!
        ModalBottomSheet(
            onDismissRequest = { previewOutput = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = output.templateTitle,
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Input: ${output.inputSummary}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isLiveAiEnabled) {
                    SampleModeBanner(compact = true)
                }
                RichMarkdownText(
                    content = output.outputText,
                    onCopyCode = {
                        clipboard.setText(AnnotatedString(it))
                        onCopyFeedback("Code copied")
                    }
                )
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(output.outputText))
                        onCopyFeedback("Copied to clipboard")
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Copy full output")
                }
            }
        }
    }

    if (pendingRenameChat != null) {
        val conv = pendingRenameChat!!
        var newTitle by remember(conv.id) { mutableStateOf(conv.title) }
        AlertDialog(
            onDismissRequest = { pendingRenameChat = null },
            title = { Text("Rename conversation") },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    singleLine = true,
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameConversation(conv.id, newTitle)
                        pendingRenameChat = null
                    }
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRenameChat = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (pendingDeleteChat != null) {
        val conv = pendingDeleteChat!!
        AlertDialog(
            onDismissRequest = { pendingDeleteChat = null },
            title = { Text(stringResource(R.string.library_delete_title)) },
            text = { Text("Delete \"${conv.title}\"? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteConversation(conv.id)
                        pendingDeleteChat = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteChat = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (pendingDeleteOutput != null) {
        val out = pendingDeleteOutput!!
        AlertDialog(
            onDismissRequest = { pendingDeleteOutput = null },
            title = { Text(stringResource(R.string.library_delete_title)) },
            text = { Text(stringResource(R.string.library_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteStudioOutput(out.id)
                        pendingDeleteOutput = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteOutput = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (pendingDeleteArtifact != null) {
        val art = pendingDeleteArtifact!!
        AlertDialog(
            onDismissRequest = { pendingDeleteArtifact = null },
            title = { Text("Delete artifact?") },
            text = { Text("Delete \"${art.title}\" from your app Artifacts? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteArtifact(art.id)
                        pendingDeleteArtifact = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteArtifact = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    previewArtifact?.let { art ->
        ArtifactViewerDialog(
            artifact = art,
            onCopyCode = { code ->
                clipboard.setText(AnnotatedString(code))
                onCopyFeedback("Source code copied")
            },
            onFeedback = onCopyFeedback,
            onSaveArtifact = onSaveArtifact,
            onDismiss = { previewArtifact = null }
        )
    }
}

@Composable
private fun ArtifactViewerDialog(
    artifact: ArtifactItem,
    onCopyCode: (String) -> Unit,
    onFeedback: (String) -> Unit,
    onSaveArtifact: (ArtifactItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaFile = remember(artifact.filePath) {
        artifact.filePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    }
    var showRerenderPython by remember { mutableStateOf(false) }
    var showRerenderWeb by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 24.dp)
                .testTag("artifact_viewer_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = when (artifact.kind) {
                                ArtifactKind.VIDEO -> Icons.Rounded.Movie
                                ArtifactKind.IMAGE -> Icons.Rounded.Image
                                ArtifactKind.CODE -> Icons.Rounded.Code
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = artifact.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(artifact.kind.label)
                                    if (artifact.width > 0 && artifact.height > 0) append(" · ${artifact.width}×${artifact.height}")
                                    if (artifact.durationSec > 0f) append(" · ${String.format(Locale.US, "%.1fs", artifact.durationSec)}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("artifact_viewer_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close artifact")
                    }
                }

                when {
                    artifact.kind == ArtifactKind.VIDEO && mediaFile != null -> {
                        val aspect = if (artifact.width > 0 && artifact.height > 0) {
                            (artifact.width.toFloat() / artifact.height.toFloat()).coerceIn(0.5f, 2.2f)
                        } else 16f / 9f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(aspect)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        val controller = MediaController(ctx)
                                        controller.setAnchorView(this)
                                        setMediaController(controller)
                                        setVideoURI(Uri.fromFile(mediaFile))
                                        setOnPreparedListener { mp ->
                                            mp.isLooping = true
                                            start()
                                        }
                                    }
                                },
                                onRelease = { vv ->
                                    runCatching { vv.stopPlayback() }
                                }
                            )
                        }
                    }

                    artifact.kind == ArtifactKind.IMAGE && mediaFile != null -> {
                        AsyncImage(
                            model = mediaFile,
                            contentDescription = artifact.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.background)
                        )
                    }

                    artifact.sourceCode.isNotBlank() -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = artifact.sourceCode,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .horizontalScroll(rememberScrollState())
                            )
                        }
                    }

                    else -> {
                        Text(
                            text = "This artifact's local media file is not on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (mediaFile != null && (artifact.kind == ArtifactKind.VIDEO || artifact.kind == ArtifactKind.IMAGE)) {
                    val isVideo = artifact.kind == ArtifactKind.VIDEO
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    Mp4VideoExporter.saveToDeviceGallery(context, mediaFile, isVideo = isVideo)
                                    onFeedback(if (isVideo) "Saved to Movies/MikuAI" else "Saved to Pictures/MikuAI")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Gallery")
                        }
                        Button(
                            onClick = { Mp4VideoExporter.shareMediaFile(context, mediaFile, isVideo = isVideo) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Share")
                        }
                    }
                }

                if (artifact.sourceCode.isNotBlank()) {
                    val canRunWeb = remember(artifact.sourceCode) {
                        isRunnablePreviewCode("", artifact.sourceCode)
                    }
                    val isDesktopPy = remember(artifact.sourceCode, canRunWeb) {
                        !canRunWeb && PythonVideoEngine.hasDesktopPythonVideoImports(artifact.sourceCode)
                    }
                    val canRunPython = remember(artifact.sourceCode, canRunWeb, isDesktopPy) {
                        !canRunWeb && !isDesktopPy && PythonVideoEngine.isRunnablePythonVideo(artifact.sourceCode)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onCopyCode(artifact.sourceCode) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Copy Code")
                        }
                        if (canRunWeb || canRunPython) {
                            Button(
                                onClick = {
                                    if (canRunWeb) showRerenderWeb = true else showRerenderPython = true
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Re-render")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRerenderPython) {
        PythonVideoPreviewDialog(
            code = artifact.sourceCode,
            onCopy = { onCopyCode(artifact.sourceCode) },
            onFeedback = onFeedback,
            onSaveArtifact = onSaveArtifact,
            onDismiss = { showRerenderPython = false }
        )
    }

    if (showRerenderWeb) {
        val lang = if (artifact.sourceCode.contains("<svg", ignoreCase = true) && !artifact.sourceCode.contains("<!doctype", ignoreCase = true)) "svg" else "html"
        CodePreviewDialog(
            language = lang,
            code = artifact.sourceCode,
            onCopy = { onCopyCode(artifact.sourceCode) },
            onFeedback = onFeedback,
            onSaveArtifact = onSaveArtifact,
            onDismiss = { showRerenderWeb = false }
        )
    }
}

@Composable
private fun LibraryCard(
    badge: String,
    isChat: Boolean,
    title: String,
    preview: String,
    timestamp: Long,
    isPinned: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: () -> Unit
) {
    val dateLabel = remember(timestamp) {
        SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()).format(Date(timestamp))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isChat) Icons.Rounded.ChatBubbleOutline else Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (isChat) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isChat) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    )
                }
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 10.dp)
                )
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp)
            )

            Text(
                text = preview,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onTogglePin) {
                    Icon(
                        imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (isPinned) "Unpin item" else "Pin item",
                        tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (onRename != null) {
                    IconButton(onClick = onRename) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Rename conversation",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete item",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
