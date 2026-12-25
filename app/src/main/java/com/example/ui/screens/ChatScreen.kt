package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import android.net.Uri
import com.example.data.media.ReferenceVideoAnalyzer
import com.example.data.model.AgentActionRequest
import com.example.data.model.AgentActionStatus
import com.example.data.model.AiPersona
import com.example.data.ai.AiSecurity
import com.example.data.ai.MikuAiConfig
import com.example.data.auth.CustomTabHelper
import com.example.data.model.AppLanguage
import com.example.data.model.ArtifactItem
import com.example.data.model.ChatMessage
import com.example.data.model.CodingAgentMode
import com.example.data.model.Conversation
import com.example.data.model.GuestAiQuota
import com.example.data.model.LiveAiStatus
import com.example.data.model.MessageRole
import com.example.data.model.ProjectItem
import com.example.data.model.ReferenceVideoAttachment
import com.example.data.model.ResponseMode
import com.example.data.model.SkillFile
import com.example.data.model.SourceLink
import com.example.data.model.StatusKind
import com.example.data.model.StudentProfile
import com.example.data.model.WebSearchMode
import com.example.data.model.WorkspaceDependency
import com.example.data.model.WorkspaceFile
import com.example.data.model.MikuDefaults
import com.example.ui.components.AccentDot
import com.example.ui.components.AgentWorkspaceSheet
import com.example.ui.components.ChatComposer
import com.example.ui.components.CodePreviewDialog
import com.example.ui.components.GenerationProgressCard
import com.example.ui.components.LiveStatusPill
import com.example.ui.components.MikuAvatar
import com.example.ui.components.MikuMiniGameDialog
import com.example.ui.components.MikuProBadge
import com.example.ui.components.MultiChatSheet
import com.example.ui.components.MultiChatTabRow
import com.example.ui.components.ProjectManagerSheet
import com.example.ui.components.PythonVideoPreviewDialog
import com.example.ui.components.RichMarkdownText
import com.example.ui.components.SampleModeBanner
import com.example.ui.components.SkeletonShimmerLines
import com.example.ui.components.SkillFilesSheet
import com.example.ui.components.WelcomeStage
import com.example.ui.state.AutoMediaPreview
import com.example.ui.state.SkillCreatorUiState
import com.example.ui.strings.MikuStrings
import com.example.ui.theme.BengaliFontFamily
import com.example.ui.theme.StatusEmerald
import java.net.URI

@Composable
fun ChatScreen(
    conversation: Conversation?,
    conversations: List<Conversation>,
    messages: List<ChatMessage>,
    streamingMessage: ChatMessage?,
    personas: List<AiPersona>,
    activePersona: AiPersona,
    language: AppLanguage,
    liveStatus: LiveAiStatus,
    chatTopic: String,
    studentProfile: StudentProfile,
    responseMode: ResponseMode,
    webSearchMode: WebSearchMode,
    isGenerating: Boolean,
    isLiveAiEnabled: Boolean,
    isMikuAccountSignedIn: Boolean,
    guestQuota: GuestAiQuota?,
    onOpenGuestSignIn: () -> Unit,
    onSelectPersona: (String) -> Unit,
    onToggleLanguage: () -> Unit,
    onResponseModeChange: (ResponseMode) -> Unit,
    onCycleWebSearchMode: () -> Unit,
    onCompleteOnboarding: (Set<String>, String) -> Unit,
    onSkipOnboarding: () -> Unit,
    onAddCustomTopic: (String) -> String,
    onSendMessage: (String, List<String>, String?) -> Unit,
    onStopGeneration: () -> Unit,
    onRegenerate: () -> Unit,
    onRetryMessage: (ChatMessage) -> Unit,
    onUpdateMessageContent: (String, String) -> Unit,
    onFeedback: (String, String, String) -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    skills: List<SkillFile> = emptyList(),
    skillCreatorState: SkillCreatorUiState = SkillCreatorUiState(),
    onToggleSkill: (String, Boolean) -> Unit = { _, _ -> },
    onSaveSkill: (SkillFile) -> Unit = {},
    onSaveSkillFromChat: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteSkill: (String) -> Unit = {},
    onImportSkillUri: (Uri) -> Unit = {},
    onExportSkillUri: (SkillFile, Uri) -> Unit = { _, _ -> },
    onGenerateSkillWithAi: (String) -> Unit = {},
    onConsumeGeneratedSkillDraft: () -> Unit = {},
    onDismissSkillDraftError: () -> Unit = {},
    showDriveRestoreBanner: Boolean = false,
    isDriveRestoreBusy: Boolean = false,
    onSignInAndRestoreFromDrive: () -> Unit = {},
    onDismissDriveRestoreBanner: () -> Unit = {},
    codingMode: CodingAgentMode = CodingAgentMode.REQUEST,
    workspaceFiles: List<WorkspaceFile> = emptyList(),
    workspaceDependencies: List<WorkspaceDependency> = emptyList(),
    connectedFolderUri: String? = null,
    actionStatuses: Map<String, AgentActionStatus> = emptyMap(),
    onSetCodingMode: (CodingAgentMode) -> Unit = {},
    onConnectWorkspaceFolder: (Uri) -> Unit = {},
    onDisconnectWorkspaceFolder: () -> Unit = {},
    onSyncAllWorkspaceFiles: () -> Unit = {},
    onApproveAgentAction: (AgentActionRequest) -> Unit = {},
    onApproveAgentActionTurbo: (AgentActionRequest) -> Unit = {},
    onDenyAgentAction: (AgentActionRequest) -> Unit = {},
    onDeleteWorkspaceFile: (String) -> Unit = {},
    onClearWorkspace: () -> Unit = {},
    onInstallVideoDeps: (List<String>) -> Unit = {},
    onSaveArtifact: (ArtifactItem) -> Unit = {},
    pendingAutoMediaPreview: AutoMediaPreview? = null,
    onConsumeAutoMediaPreview: (String) -> Unit = {},
    projects: List<ProjectItem> = emptyList(),
    activeProject: ProjectItem? = null,
    onCreateProject: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteProject: (String) -> Unit = {},
    onSelectActiveProject: (String?) -> Unit = {},
    onUpdateProjectInstructions: (String, String) -> Unit = { _, _ -> },
    onUpdateProjectSkills: (String, List<String>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val attachedImageUris = remember { mutableStateListOf<String>() }
    val attachedUrls = remember { mutableStateListOf<String>() }
    var referenceVideo by remember { mutableStateOf<ReferenceVideoAttachment?>(null) }
    var isAnalyzingVideo by remember { mutableStateOf(false) }
    var personaMenuOpen by remember { mutableStateOf(false) }
    var showMultiChatSheet by remember { mutableStateOf(false) }
    var showSkillsSheet by remember { mutableStateOf(false) }
    var showWorkspaceSheet by remember { mutableStateOf(false) }
    var showProjectsSheet by remember { mutableStateOf(false) }
    var showMiniGame by remember { mutableStateOf(false) }
    var autoHtmlPreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var autoPythonPreview by remember { mutableStateOf<String?>(null) }

    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    LaunchedEffect(pendingAutoMediaPreview?.id) {
        val preview = pendingAutoMediaPreview ?: return@LaunchedEffect
        onConsumeAutoMediaPreview(preview.id)
        if (preview.isPythonVideo) {
            autoPythonPreview = preview.code
            autoHtmlPreview = null
        } else {
            autoHtmlPreview = preview.language to preview.code
            autoPythonPreview = null
        }
    }

    val displayedMessages = remember(messages, streamingMessage) {
        if (streamingMessage != null) messages + streamingMessage else messages
    }

    LaunchedEffect(displayedMessages.size, streamingMessage?.content?.length) {
        if (displayedMessages.isNotEmpty()) {
            listState.animateScrollToItem(displayedMessages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header Bar with Online Avatar, Persona Selector, EN/বাং Toggle, Pin, New Chat
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.95f),
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box {
                        MikuAvatar(size = 38.dp)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(StatusEmerald)
                                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                        )
                    }

                    Box {
                        Surface(
                            modifier = Modifier
                                .testTag("persona_selector_button")
                                .minimumInteractiveComponentSize()
                                .clickable { personaMenuOpen = true },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AccentDot(hexColor = activePersona.accentHex, size = 8.dp)
                                Text(
                                    text = activePersona.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (MikuDefaults.requiresMikuAuth(activePersona.id)) {
                                    MikuProBadge(isLocked = !isMikuAccountSignedIn)
                                }
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Choose persona",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = personaMenuOpen,
                            onDismissRequest = { personaMenuOpen = false }
                        ) {
                            personas.forEach { persona ->
                                val isPro = MikuDefaults.requiresMikuAuth(persona.id)
                                DropdownMenuItem(
                                    leadingIcon = { AccentDot(hexColor = persona.accentHex, size = 10.dp) },
                                    text = {
                                        Column {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = persona.name,
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                if (isPro) {
                                                    MikuProBadge(isLocked = !isMikuAccountSignedIn)
                                                }
                                            }
                                            Text(
                                                text = persona.role,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        onSelectPersona(persona.id)
                                        personaMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Bilingual EN / বাং toggle
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("language_toggle_button")
                            .clickable(onClick = onToggleLanguage),
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = if (language == AppLanguage.BN) "EN" else "বাং",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = if (language == AppLanguage.EN) BengaliFontFamily else MaterialTheme.typography.labelLarge.fontFamily
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    if (conversation != null) {
                        IconButton(
                            onClick = { onTogglePin(conversation.id, conversation.isPinned) },
                            modifier = Modifier.testTag("pin_chat_button")
                        ) {
                            Icon(
                                imageVector = if (conversation.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = stringResource(
                                    if (conversation.isPinned) R.string.chat_unpin else R.string.chat_pin
                                ),
                                tint = if (conversation.isPinned) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { showMultiChatSheet = true },
                        modifier = Modifier.testTag("multi_chat_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Forum,
                                contentDescription = if (language == AppLanguage.BN) "সব চ্যাট" else "All chats",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                            if (conversations.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Text(
                                        text = if (conversations.size > 9) "9+" else conversations.size.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onNewChat,
                        modifier = Modifier.testTag("new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.chat_new),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        MultiChatTabRow(
            conversations = conversations,
            activeConversationId = conversation?.id,
            language = language,
            onSelectConversation = onSelectConversation,
            onNewChat = onNewChat,
            onOpenAllChats = { showMultiChatSheet = true }
        )

        if (activeProject != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp)
                    .padding(horizontal = 14.dp, vertical = 2.dp)
                    .clickable { showProjectsSheet = true }
                    .testTag("active_project_header_chip"),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderSpecial,
                        contentDescription = "Active project",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Project: ${activeProject.title}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activeProject.customInstructions.isNotBlank()) {
                        Text(
                            text = "· Instructions active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    if (activeProject.installedSkillIds.isNotEmpty()) {
                        Text(
                            text = "· ${activeProject.installedSkillIds.size} skills",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "Manage",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Centered Live AI Activity Pill + optional active Topic Badge + guest trial pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 820.dp)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveStatusPill(
                    status = liveStatus,
                    modifier = Modifier.weight(1f, fill = false)
                )
                AnimatedVisibility(visible = isGenerating) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("play_minigame_status_button")
                            .clickable { showMiniGame = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SportsEsports,
                                contentDescription = if (language == AppLanguage.BN) "মিনি গেম খেলুন" else "Play mini-game while waiting",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (language == AppLanguage.BN) "গেম" else "Game",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (guestQuota != null) {
                val exhausted = guestQuota.isLimitReached
                val remaining = guestQuota.remainingCount
                val limit = guestQuota.limit
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (exhausted) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (exhausted) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("guest_trial_pill")
                        .clickable(onClick = onOpenGuestSignIn)
                ) {
                    Text(
                        text = when {
                            exhausted && language == AppLanguage.BN ->
                                "সাপ্তাহিক ফ্রি AI সীমা ($limit/$limit) শেষ · সাইন ইন করুন"
                            exhausted ->
                                "Weekly free limit ($limit/$limit) reached · Sign in"
                            language == AppLanguage.BN ->
                                "ফ্রি AI: ${remaining}/${limit}টি বাকি (সাপ্তাহিক) · সাইন ইন"
                            else ->
                                "Free AI: $remaining/$limit left this week · Sign in"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (exhausted) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            AnimatedVisibility(visible = chatTopic.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier.testTag("active_topic_badge")
                ) {
                    Text(
                        text = MikuStrings.topicName(language, chatTopic, studentProfile.customTopics),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 820.dp)
                .padding(horizontal = 14.dp)
        ) {
            if (!isLiveAiEnabled) {
                SampleModeBanner(compact = displayedMessages.isNotEmpty())
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (displayedMessages.isEmpty()) {
                if (showDriveRestoreBanner) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .testTag("fresh_restore_drive_card"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (language == AppLanguage.BN) {
                                        "আগের ডেটা ফিরিয়ে আনুন"
                                    } else {
                                        "Reinstalled? Restore your data"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (language == AppLanguage.BN) {
                                        "Google Drive-এ সাইন ইন করে চ্যাট, স্টুডিও ও স্কিল রিস্টোর করুন।"
                                    } else {
                                        "Sign in to Google Drive to restore chats, Studio outputs & skills."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = onSignInAndRestoreFromDrive,
                                enabled = !isDriveRestoreBusy,
                                modifier = Modifier.testTag("fresh_restore_drive_button")
                            ) {
                                Text(
                                    if (language == AppLanguage.BN) "রিস্টোর" else "Restore"
                                )
                            }
                            IconButton(
                                onClick = onDismissDriveRestoreBanner,
                                modifier = Modifier.testTag("dismiss_fresh_restore_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss restore banner",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                WelcomeStage(
                    language = language,
                    studentProfile = studentProfile,
                    onCompleteOnboarding = onCompleteOnboarding,
                    onSkipOnboarding = onSkipOnboarding,
                    onAddCustomTopic = onAddCustomTopic,
                    onStarterClick = { prompt ->
                        onSendMessage(prompt, emptyList(), null)
                    },
                    onProStarterClick = { prompt ->
                        onSendMessage(prompt, emptyList(), MikuDefaults.PRO_PERSONA_ID)
                    },
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(displayedMessages, key = { it.id }) { msg ->
                        val isSafetyNotice = msg.content == AiSecurity.SAFETY_BLOCK_MESSAGE
                        val isLastAssistant =
                            msg.role == MessageRole.ASSISTANT && !msg.isStreaming && msg.id == displayedMessages.lastOrNull()?.id
                        MessageRow(
                            message = msg,
                            language = language,
                            studentProfile = studentProfile,
                            showActions = !msg.isStreaming && msg.content.isNotBlank() && !isSafetyNotice,
                            showRegenerate = (isLastAssistant || msg.isError) && !isGenerating && !isSafetyNotice,
                            showFollowUps = isLastAssistant && !isGenerating && !msg.isError && !isSafetyNotice,
                            onCopy = { text ->
                                clipboard.setText(AnnotatedString(text))
                                onCopyFeedback(MikuStrings.copied(language))
                            },
                            onFeedback = { value ->
                                onFeedback(msg.id, msg.feedback, value)
                            },
                            onRegenerate = {
                                if (msg.isError) onRetryMessage(msg) else onRegenerate()
                            },
                            onRetryError = { onRetryMessage(msg) },
                            onSubmitMcqAnswer = { answer ->
                                onSendMessage(answer, emptyList(), null)
                            },
                            onSubmitPreviewPrompt = { prompt ->
                                val targetPersona = if (isMikuAccountSignedIn) MikuDefaults.PRO_PERSONA_ID else null
                                onSendMessage(prompt, emptyList(), targetPersona)
                            },
                            onSaveSkill = onSaveSkillFromChat,
                            onContentMutated = { updatedContent ->
                                onUpdateMessageContent(msg.id, updatedContent)
                            },
                            onMediaFeedback = onCopyFeedback,
                            codingMode = codingMode,
                            actionStatuses = actionStatuses,
                            onApproveAgentAction = onApproveAgentAction,
                            onApproveAgentActionTurbo = onApproveAgentActionTurbo,
                            onDenyAgentAction = onDenyAgentAction,
                            liveStatus = if (msg.isStreaming) liveStatus else null,
                            workspaceFileMap = workspaceFiles.associate { it.path to it.content },
                            onSaveArtifact = onSaveArtifact,
                            onPlayGame = { showMiniGame = true },
                            onFollowUpClick = { prompt ->
                                onSendMessage(prompt, emptyList(), null)
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            ChatComposer(
                text = inputText,
                onTextChange = { inputText = it },
                language = language,
                attachedImageUris = attachedImageUris,
                onAddImage = { uri ->
                    if (attachedImageUris.size < MikuAiConfig.MAX_CHAT_IMAGES && uri !in attachedImageUris) {
                        attachedImageUris.add(uri)
                    }
                },
                onRemoveImage = { uri -> attachedImageUris.remove(uri) },
                attachedUrls = attachedUrls,
                onAddUrl = { url ->
                    if (attachedUrls.size < 3 && url !in attachedUrls) {
                        attachedUrls.add(url)
                    }
                },
                onRemoveUrl = { url -> attachedUrls.remove(url) },
                responseMode = responseMode,
                onResponseModeChange = onResponseModeChange,
                webSearchMode = webSearchMode,
                onCycleWebSearchMode = onCycleWebSearchMode,
                activeSkillsCount = skills.count { it.isEnabled },
                onOpenSkills = { showSkillsSheet = true },
                activeProjectTitle = activeProject?.title,
                onOpenProjects = { showProjectsSheet = true },
                referenceVideo = referenceVideo,
                isAnalyzingVideo = isAnalyzingVideo,
                onAnalyzingVideoChange = { isAnalyzingVideo = it },
                onReferenceVideoSelected = { referenceVideo = it },
                codingMode = codingMode,
                onToggleCodingMode = {
                    val next = if (codingMode == CodingAgentMode.REQUEST) CodingAgentMode.TURBO else CodingAgentMode.REQUEST
                    onSetCodingMode(next)
                },
                workspaceFileCount = workspaceFiles.size,
                onOpenWorkspace = { showWorkspaceSheet = true },
                isGenerating = isGenerating,
                onSend = {
                    val base = inputText.trim()
                    val urlsBlock = attachedUrls.joinToString("\n")
                    val videoContext = referenceVideo?.let { ReferenceVideoAnalyzer.buildPromptContext(it) }.orEmpty()
                    val combined = listOf(videoContext, base, urlsBlock).filter { it.isNotEmpty() }.joinToString("\n\n")
                    val finalText = combined.ifBlank {
                        if (attachedImageUris.isNotEmpty()) MikuStrings.attImagePrompt(language)
                        else MikuStrings.attPagePrompt(language)
                    }
                    val framesAndImages = buildList {
                        referenceVideo?.framePaths?.forEach { add(it) }
                        attachedImageUris.forEach { add(it) }
                    }.distinct().take(MikuAiConfig.MAX_CHAT_IMAGES)
                    val targetPersona = if (referenceVideo != null && isMikuAccountSignedIn) MikuDefaults.PRO_PERSONA_ID else null
                    inputText = ""
                    attachedImageUris.clear()
                    attachedUrls.clear()
                    referenceVideo = null
                    onSendMessage(finalText, framesAndImages, targetPersona)
                },
                onStop = onStopGeneration,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            Text(
                text = stringResource(R.string.chat_disclaimer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                    .testTag("chat_disclaimer_text")
            )
        }
    }

    if (showMultiChatSheet) {
        MultiChatSheet(
            conversations = conversations,
            activeConversationId = conversation?.id,
            language = language,
            onSelectConversation = onSelectConversation,
            onNewChat = onNewChat,
            onTogglePin = onTogglePin,
            onRename = onRenameConversation,
            onDelete = onDeleteConversation,
            onDismiss = { showMultiChatSheet = false }
        )
    }

    if (showSkillsSheet) {
        SkillFilesSheet(
            skills = skills,
            language = language,
            creatorState = skillCreatorState,
            onToggleSkill = onToggleSkill,
            onSaveSkill = onSaveSkill,
            onDeleteSkill = onDeleteSkill,
            onImportSkillUri = onImportSkillUri,
            onExportSkillUri = onExportSkillUri,
            onGenerateSkillWithAi = onGenerateSkillWithAi,
            onConsumeGeneratedDraft = onConsumeGeneratedSkillDraft,
            onDismissDraftError = onDismissSkillDraftError,
            onDismiss = { showSkillsSheet = false }
        )
    }

    if (showWorkspaceSheet) {
        AgentWorkspaceSheet(
            language = language,
            codingMode = codingMode,
            workspaceFiles = workspaceFiles,
            dependencies = workspaceDependencies,
            connectedFolderUri = connectedFolderUri,
            onSetCodingMode = onSetCodingMode,
            onConnectFolder = onConnectWorkspaceFolder,
            onDisconnectFolder = onDisconnectWorkspaceFolder,
            onSyncAllToFolder = onSyncAllWorkspaceFiles,
            onDeleteFile = onDeleteWorkspaceFile,
            onClearWorkspace = onClearWorkspace,
            onCopyFeedback = onCopyFeedback,
            onInstallVideoDeps = onInstallVideoDeps,
            onSaveArtifact = onSaveArtifact,
            onDismiss = { showWorkspaceSheet = false }
        )
    }

    if (showProjectsSheet) {
        ProjectManagerSheet(
            projects = projects,
            activeProjectId = activeProject?.id,
            allSkills = skills,
            language = language,
            onCreateProject = onCreateProject,
            onDeleteProject = onDeleteProject,
            onSelectActiveProject = onSelectActiveProject,
            onUpdateInstructions = onUpdateProjectInstructions,
            onUpdateProjectSkills = onUpdateProjectSkills,
            onDismiss = { showProjectsSheet = false }
        )
    }

    if (showMiniGame) {
        MikuMiniGameDialog(
            isGenerating = isGenerating,
            liveStatus = liveStatus,
            language = language,
            onDismiss = { showMiniGame = false }
        )
    }

    val activeAutoHtml = autoHtmlPreview
    if (activeAutoHtml != null) {
        CodePreviewDialog(
            language = activeAutoHtml.first,
            code = activeAutoHtml.second,
            onCopy = {
                clipboard.setText(AnnotatedString(activeAutoHtml.second))
                onCopyFeedback("Copied code")
            },
            onFeedback = onCopyFeedback,
            onSaveArtifact = onSaveArtifact,
            onDismiss = { autoHtmlPreview = null }
        )
    }

    val activeAutoPy = autoPythonPreview
    if (activeAutoPy != null) {
        PythonVideoPreviewDialog(
            code = activeAutoPy,
            onCopy = {
                clipboard.setText(AnnotatedString(activeAutoPy))
                onCopyFeedback("Copied Python script")
            },
            onFeedback = onCopyFeedback,
            onSaveArtifact = onSaveArtifact,
            workspaceFiles = workspaceFiles.associate { it.path to it.content },
            onDismiss = { autoPythonPreview = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageRow(
    message: ChatMessage,
    language: AppLanguage,
    studentProfile: StudentProfile,
    showActions: Boolean,
    showRegenerate: Boolean,
    showFollowUps: Boolean,
    onCopy: (String) -> Unit,
    onFeedback: (String) -> Unit,
    onRegenerate: () -> Unit,
    onRetryError: () -> Unit,
    onSubmitMcqAnswer: (String) -> Unit,
    onSubmitPreviewPrompt: (String) -> Unit,
    onSaveSkill: (String, String, String) -> Unit,
    onContentMutated: (String) -> Unit,
    onMediaFeedback: (String) -> Unit,
    codingMode: CodingAgentMode = CodingAgentMode.REQUEST,
    actionStatuses: Map<String, AgentActionStatus> = emptyMap(),
    onApproveAgentAction: (AgentActionRequest) -> Unit = {},
    onApproveAgentActionTurbo: (AgentActionRequest) -> Unit = {},
    onDenyAgentAction: (AgentActionRequest) -> Unit = {},
    onSaveArtifact: (ArtifactItem) -> Unit = {},
    liveStatus: LiveAiStatus? = null,
    workspaceFileMap: Map<String, String> = emptyMap(),
    onPlayGame: (() -> Unit)? = null,
    onFollowUpClick: (String) -> Unit
) {
    val context = LocalContext.current

    if (message.role == MessageRole.USER) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End
        ) {
            if (message.imageUris.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    message.imageUris.forEach { uri ->
                        AsyncImage(
                            model = uri,
                            contentDescription = "User attached image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 160.dp, height = 120.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                }
            }
            Surface(
                modifier = Modifier.widthIn(max = 310.dp),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                MikuAvatar(size = 24.dp)
                Text(
                    text = message.personaName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = if (message.isSampleOutput) "${message.modeLabel} · SAMPLE" else message.modeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            val isSafetyNotice = message.content == AiSecurity.SAFETY_BLOCK_MESSAGE
            val showWarningStyle = message.isError || isSafetyNotice
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isSafetyNotice) Modifier.testTag("safety_warning_message") else Modifier
                    ),
                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
                color = if (showWarningStyle) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    1.dp,
                    if (showWarningStyle) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    if (message.isStreaming && liveStatus != null && liveStatus.kind == StatusKind.BUSY) {
                        val stage = liveStatus.stageLabel.ifBlank { liveStatus.message.ifBlank { "Thinking…" } }
                        val looksMedia = listOf("video", "image", "render", "python", "scene", "preview", "ram")
                            .any { it in stage.lowercase() }
                        GenerationProgressCard(
                            stageLabel = stage,
                            detailText = if (message.content.isBlank()) {
                                "Preparing response…"
                            } else {
                                "Streaming live output (${message.content.length} chars)"
                            },
                            progressPercent = liveStatus.progressPercent ?: 12,
                            elapsedText = liveStatus.elapsedText,
                            isMediaGeneration = looksMedia,
                            onPlayGame = onPlayGame,
                            modifier = Modifier.padding(bottom = if (message.content.isNotBlank()) 10.dp else 8.dp)
                        )
                    }
                    if (message.content.isBlank() && message.isStreaming) {
                        SkeletonShimmerLines()
                    } else if (isSafetyNotice) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Safety filter notice",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    } else if (message.isError) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            if (showRegenerate) {
                                FilledTonalButton(
                                    onClick = onRetryError,
                                    modifier = Modifier.testTag("retry_message_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(MikuStrings.retry(language))
                                }
                            }
                        }
                    } else {
                        RichMarkdownText(
                            content = message.content,
                            useEditorialFont = true,
                            onCopyCode = onCopy,
                            onSubmitMcqAnswer = onSubmitMcqAnswer,
                            onSubmitPreviewPrompt = onSubmitPreviewPrompt,
                            onSaveSkill = onSaveSkill,
                            onContentMutated = onContentMutated,
                            onMediaFeedback = onMediaFeedback,
                            codingMode = codingMode,
                            actionStatuses = actionStatuses,
                            onApproveAgentAction = onApproveAgentAction,
                            onApproveAgentActionTurbo = onApproveAgentActionTurbo,
                            onDenyAgentAction = onDenyAgentAction,
                            onSaveArtifact = onSaveArtifact,
                            workspaceFiles = workspaceFileMap
                        )
                    }

                    // Clickable Web Source Chips
                    if (message.sources.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = MikuStrings.sourcesLabel(language),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            message.sources.forEachIndexed { idx, source ->
                                SourceChip(
                                    index = idx + 1,
                                    source = source,
                                    onClick = {
                                        val safeUrl = AiSecurity.sanitizeExternalUrlOrNull(source.url)
                                        if (safeUrl != null) {
                                            CustomTabHelper.openUrl(context, safeUrl, httpsOnly = false)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Action Row: Copy, Thumbs Up/Down, Retry
                    AnimatedVisibility(visible = showActions) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onCopy(message.content) },
                                modifier = Modifier.testTag("copy_message_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = MikuStrings.copy(language),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            if (!message.isError) {
                                IconButton(
                                    onClick = { onFeedback("up") },
                                    modifier = Modifier.testTag("thumbs_up_button")
                                ) {
                                    Icon(
                                        imageVector = if (message.feedback == "up") Icons.Rounded.ThumbUp
                                        else Icons.Outlined.ThumbUp,
                                        contentDescription = "Helpful",
                                        tint = if (message.feedback == "up") MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onFeedback("down") },
                                    modifier = Modifier.testTag("thumbs_down_button")
                                ) {
                                    Icon(
                                        imageVector = if (message.feedback == "down") Icons.Rounded.ThumbDown
                                        else Icons.Outlined.ThumbDown,
                                        contentDescription = "Not helpful",
                                        tint = if (message.feedback == "down") MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            if (showRegenerate) {
                                IconButton(
                                    onClick = onRegenerate,
                                    modifier = Modifier.testTag("regenerate_message_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = MikuStrings.retry(language),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Follow-up Suggestion Chips
            if (showFollowUps) {
                val suggestions = remember(message.followUps, message.topic, language, studentProfile.customTopics) {
                    if (message.followUps.isNotEmpty()) {
                        message.followUps
                    } else if (message.topic.isNotBlank()) {
                        val label = MikuStrings.topicName(language, message.topic, studentProfile.customTopics)
                        MikuStrings.followUpDefaults(language, label)
                    } else {
                        emptyList()
                    }
                }
                if (suggestions.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestions.forEachIndexed { idx, prompt ->
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("followup_chip_$idx")
                                    .clickable { onFollowUpClick(prompt) },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceChip(
    index: Int,
    source: SourceLink,
    onClick: () -> Unit
) {
    val domain = remember(source.url) {
        try {
            URI(source.url).host.orEmpty().removePrefix("www.")
        } catch (_: Exception) {
            source.title.take(20)
        }
    }
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("source_chip_$index")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "[$index] $domain",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
