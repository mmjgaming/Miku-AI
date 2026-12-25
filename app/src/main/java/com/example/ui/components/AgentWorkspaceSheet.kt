package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.agent.MikuAgentWorkspace
import com.example.data.media.PythonVideoEngine
import com.example.data.model.AgentActionRequest
import com.example.data.model.AgentActionStatus
import com.example.data.model.AgentActionType
import com.example.data.model.AppLanguage
import com.example.data.model.ArtifactItem
import com.example.data.model.CodingAgentMode
import com.example.data.model.WorkspaceDependency
import com.example.data.model.WorkspaceFile
import com.example.ui.theme.MonoFontFamily

@Composable
fun AgentActionCard(
    action: AgentActionRequest,
    status: AgentActionStatus,
    codingMode: CodingAgentMode,
    onApprove: (AgentActionRequest) -> Unit,
    onApproveAndTurbo: (AgentActionRequest) -> Unit,
    onDeny: (AgentActionRequest) -> Unit,
    onCopyContent: ((String) -> Unit)? = null,
    onRunPreview: ((language: String, content: String) -> Unit)? = null,
    onRunPythonPreview: ((content: String) -> Unit)? = null,
    onConvertDesktopVideo: ((content: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var expanded by remember(action.id) { mutableStateOf(false) }

    // Automatically apply in Turbo mode (idempotent via status tracking in ViewModel)
    LaunchedEffect(action.id, codingMode, status) {
        if (codingMode == CodingAgentMode.TURBO && status == AgentActionStatus.PENDING_PERMISSION) {
            onApprove(action)
        }
    }

    val accentColor = when (status) {
        AgentActionStatus.APPROVED, AgentActionStatus.APPLIED_TURBO -> Color(0xFF34D399)
        AgentActionStatus.DENIED -> MaterialTheme.colorScheme.error
        AgentActionStatus.PENDING_PERMISSION -> if (action.type == AgentActionType.DELETE_FILE) {
            MaterialTheme.colorScheme.error
        } else {
            Color(0xFFA78BFA)
        }
    }

    val headerLabel = when (action.type) {
        AgentActionType.CREATE_FILE -> "CREATE FILE"
        AgentActionType.INSTALL_DEPENDENCIES -> "INSTALL DEPENDENCIES · ${action.manager.uppercase()}"
        AgentActionType.DELETE_FILE -> "DELETE FILE"
        AgentActionType.CREATE_ARTIFACT -> "SAVE ${action.artifactKind.label.uppercase()} ARTIFACT"
    }

    val icon = when (action.type) {
        AgentActionType.CREATE_FILE -> Icons.Rounded.CreateNewFolder
        AgentActionType.INSTALL_DEPENDENCIES -> Icons.Rounded.Inventory2
        AgentActionType.DELETE_FILE -> Icons.Rounded.DeleteOutline
        AgentActionType.CREATE_ARTIFACT -> Icons.Rounded.AutoAwesome
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("agent_action_card_${action.id.take(8)}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = headerLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = when (status) {
                            AgentActionStatus.PENDING_PERMISSION -> "Permission"
                            AgentActionStatus.APPROVED -> "Allowed"
                            AgentActionStatus.APPLIED_TURBO -> "Turbo"
                            AgentActionStatus.DENIED -> "Denied"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            if (action.path.isNotBlank()) {
                Text(
                    text = action.path,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
            } else if (action.title.isNotBlank()) {
                Text(
                    text = action.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (action.reason.isNotBlank()) {
                Text(
                    text = action.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (action.packages.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    action.packages.forEach { pkg ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = pkg,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (action.content.isNotBlank()) {
                val canRunWebPreview = remember(action.language, action.content) {
                    isRunnablePreviewCode(action.language, action.content)
                }
                val isPyAction = remember(action.language, action.path) {
                    action.language.lowercase() in setOf("python", "py") ||
                        action.path.lowercase().endsWith(".py")
                }
                val isDesktopPy = remember(isPyAction, action.content) {
                    isPyAction && PythonVideoEngine.hasDesktopPythonVideoImports(action.content)
                }
                val canRunPython = remember(isPyAction, isDesktopPy, action.content) {
                    isPyAction && !isDesktopPy && PythonVideoEngine.isRunnablePythonVideo(action.content)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Hide preview" else "Preview (${action.content.lines().size} lines)")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (canRunWebPreview && onRunPreview != null) {
                            FilledTonalButton(
                                onClick = { onRunPreview(action.language, action.content) },
                                modifier = Modifier.testTag("agent_action_run_preview")
                            ) {
                                Icon(
                                    imageVector = if (isSvgPreview(action.language, action.content)) Icons.Rounded.PlayArrow else Icons.Rounded.Movie,
                                    contentDescription = "Run HTML/JS preview",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(if (isSvgPreview(action.language, action.content)) "Preview" else "Watch")
                            }
                        } else if (canRunPython && onRunPythonPreview != null) {
                            FilledTonalButton(
                                onClick = { onRunPythonPreview(action.content) },
                                modifier = Modifier.testTag("agent_action_run_python")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Movie,
                                    contentDescription = "Render Python video",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Render Video")
                            }
                        } else if (isDesktopPy && onConvertDesktopVideo != null) {
                            FilledTonalButton(
                                onClick = { onConvertDesktopVideo(action.content) },
                                modifier = Modifier.testTag("agent_action_convert_video")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Movie,
                                    contentDescription = "Convert script to runnable live video",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Convert to Live Video")
                            }
                        }
                        if (onCopyContent != null) {
                            IconButton(onClick = { onCopyContent(action.content) }) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy file content",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = expanded) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = action.content.take(2_000),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .padding(10.dp)
                                .horizontalScroll(rememberScrollState())
                        )
                    }
                }
            }

            if (status == AgentActionStatus.PENDING_PERMISSION) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onDeny(action) },
                        modifier = Modifier.testTag("agent_action_deny"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Deny")
                    }
                    FilledTonalButton(
                        onClick = { onApproveAndTurbo(action) },
                        modifier = Modifier.testTag("agent_action_turbo"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Turbo")
                    }
                    Button(
                        onClick = { onApprove(action) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("agent_action_approve"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFA78BFA),
                            contentColor = Color(0xFF130F23)
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Allow")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentWorkspaceSheet(
    language: AppLanguage,
    codingMode: CodingAgentMode,
    workspaceFiles: List<WorkspaceFile>,
    dependencies: List<WorkspaceDependency>,
    connectedFolderUri: String?,
    onSetCodingMode: (CodingAgentMode) -> Unit,
    onConnectFolder: (Uri) -> Unit,
    onDisconnectFolder: () -> Unit,
    onSyncAllToFolder: () -> Unit,
    onDeleteFile: (String) -> Unit,
    onClearWorkspace: () -> Unit,
    onCopyFeedback: (String) -> Unit,
    onInstallVideoDeps: (List<String>) -> Unit = {},
    onSaveArtifact: ((ArtifactItem) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isBn = language == AppLanguage.BN
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var previewFile by remember { mutableStateOf<WorkspaceFile?>(null) }
    var showRamVideoStudio by remember { mutableStateOf(false) }
    val ramFileMap = remember(workspaceFiles) { workspaceFiles.associate { it.path to it.content } }
    val runnableEntry = remember(ramFileMap) { PythonVideoEngine.findRunnableProjectEntry(ramFileMap) }
    val pyModuleCount = remember(workspaceFiles) { workspaceFiles.count { it.path.endsWith(".py", ignoreCase = true) } }
    val installedPipNames = remember(dependencies) {
        dependencies.filter { it.manager == "pip" }.map { it.name.lowercase() }.toSet()
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            onConnectFolder(uri)
        }
    }

    val totalRamBytes = remember(workspaceFiles) {
        workspaceFiles.sumOf { it.sizeBytes }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = Color(0xFFA78BFA),
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = if (isBn) "Miku Pro ওয়ার্কস্পেস" else "Miku Pro Agent Workspace",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${workspaceFiles.size} files · ${formatBytes(totalRamBytes)} in RAM · ${dependencies.size} deps",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close workspace")
                }
            }

            // Coding Agent Mode Selector (Request vs Turbo)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isBn) "কোডিং মোড" else "Coding Execution Mode",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CodingAgentMode.entries.forEach { mode ->
                            val selected = mode == codingMode
                            val icon = if (mode == CodingAgentMode.TURBO) Icons.Rounded.Bolt else Icons.Rounded.Security
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("workspace_mode_${mode.name.lowercase()}")
                                    .clickable { onSetCodingMode(mode) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    if (mode == CodingAgentMode.TURBO) Color(0xFFA78BFA).copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) {
                                        if (mode == CodingAgentMode.TURBO) Color(0xFFA78BFA)
                                        else MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (mode == CodingAgentMode.TURBO) Color(0xFFA78BFA)
                                            else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (isBn) mode.labelBn else mode.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = if (isBn) mode.detailBn else mode.detail,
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

            // Local Storage Folder Connection (Play-safe SAF OpenDocumentTree)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isBn) "লোকাল স্টোরেজ ফোল্ডার" else "Local Storage Folder",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = if (connectedFolderUri != null) {
                            "Connected · ${Uri.decode(connectedFolderUri.substringAfterLast('/'))}"
                        } else {
                            if (isBn) "ঐচ্ছিকভাবে আপনার ফোনের একটি ফোল্ডার নির্বাচন করুন যাতে Miku Pro সরাসরি সেখানে ফাইল লিখতে পারে।"
                            else "Connect a folder so Miku Pro can write real project files straight into your device storage (via Android folder permission)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { folderLauncher.launch(null) },
                            modifier = Modifier.testTag("workspace_pick_folder_button")
                        ) {
                            Text(if (connectedFolderUri != null) "Change folder" else "Connect folder")
                        }
                        if (connectedFolderUri != null) {
                            FilledTonalButton(onClick = onSyncAllToFolder) {
                                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Sync all")
                            }
                            TextButton(onClick = onDisconnectFolder) {
                                Text("Unlink")
                            }
                        }
                    }
                }
            }

            // Multi-File RAM Video Studio launcher
            if (runnableEntry != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workspace_ram_video_card"),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBn) "RAM মাল্টি-ফাইল ভিডিও স্টুডিও" else "Multi-File RAM Video Studio",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Entry: $runnableEntry · $pyModuleCount Python file(s) ready in RAM",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = { showRamVideoStudio = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("workspace_render_ram_video_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(if (isBn) "RAM থেকে ভিডিও রেন্ডার করুন" else "Render Video from RAM")
                        }
                    }
                }
            }

            // Video Rendering Dependencies (Play-safe requirements.txt manifest)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("workspace_video_deps_card"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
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
                                imageVector = Icons.Rounded.Inventory2,
                                contentDescription = null,
                                tint = Color(0xFFA78BFA),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isBn) "ভিডিও রেন্ডার ডিপেন্ডেন্সি" else "Video Render Dependencies",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val allInstalled = MikuAgentWorkspace.VIDEO_RENDER_DEPS.all {
                            it.packageName.lowercase() in installedPipNames
                        }
                        FilledTonalButton(
                            onClick = {
                                onInstallVideoDeps(MikuAgentWorkspace.VIDEO_RENDER_DEPS.map { it.packageName })
                            },
                            enabled = !allInstalled,
                            modifier = Modifier.testTag("install_all_video_deps_button")
                        ) {
                            Icon(
                                imageVector = if (allInstalled) Icons.Rounded.DownloadDone else Icons.Rounded.Inventory2,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(if (allInstalled) "Installed" else "Install All", maxLines = 1)
                        }
                    }
                    Text(
                        text = "Adds video pipeline packages to requirements.txt in RAM & synced folder for pro Python scenes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MikuAgentWorkspace.VIDEO_RENDER_DEPS.forEach { preset ->
                            val isInstalled = preset.packageName.lowercase() in installedPipNames
                            Surface(
                                modifier = Modifier
                                    .testTag("video_dep_${preset.packageName}")
                                    .clickable(enabled = !isInstalled) {
                                        onInstallVideoDeps(listOf(preset.packageName))
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isInstalled) Color(0xFF34D399).copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(
                                    1.dp,
                                    if (isInstalled) Color(0xFF34D399).copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (isInstalled) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = Color(0xFF34D399),
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isInstalled) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = preset.packageName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Staged Dependencies
            if (dependencies.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Installed Manifest (${dependencies.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        dependencies.forEach { dep ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            ) {
                                Text(
                                    text = "${dep.manager}: ${dep.name}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Workspace Files List
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Workspace Files (${workspaceFiles.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (workspaceFiles.isNotEmpty()) {
                    TextButton(onClick = onClearWorkspace) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (workspaceFiles.isEmpty()) {
                Text(
                    text = "Ask Miku Pro to build an app, script, or project — staged files and dependency manifests appear here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                workspaceFiles.forEach { file ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { previewFile = file },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.path,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatBytes(file.sizeBytes)} · ${if (file.syncedToLocalFolder) "Synced to folder" else "RAM + App workspace"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(file.content))
                                onCopyFeedback("Copied ${file.path}")
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy file", modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onDeleteFile(file.path) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete file", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = previewFile != null) {
                previewFile?.let { f ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = f.path,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(onClick = { previewFile = null }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close preview", modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                text = f.content.take(3_500),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRamVideoStudio && runnableEntry != null) {
        val entrySource = ramFileMap[runnableEntry].orEmpty()
        PythonVideoPreviewDialog(
            code = entrySource,
            onCopy = {
                clipboard.setText(AnnotatedString(entrySource))
                onCopyFeedback("Copied $runnableEntry")
            },
            onFeedback = onCopyFeedback,
            onSaveArtifact = onSaveArtifact,
            workspaceFiles = ramFileMap,
            entryPath = runnableEntry,
            onDismiss = { showRamVideoStudio = false }
        )
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
