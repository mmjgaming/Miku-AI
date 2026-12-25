package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ai.MikuAiConfig
import com.example.data.auth.AuthProvider
import com.example.data.auth.CustomTabHelper
import com.example.data.model.AppLanguage
import com.example.data.model.MikuDefaults
import com.example.data.update.UpdateDownloadState
import com.example.ui.components.FirstLaunchLegalScreen
import com.example.ui.components.ForceUpdateDialog
import com.example.ui.components.GuestTrialLimitDialog
import com.example.ui.components.MikuAvatar
import com.example.ui.components.MikuProAuthDialog
import com.example.ui.components.TopAdBanner
import com.example.ui.components.TopUpdateBanner
import com.example.ui.components.UpdateDetailsDialog
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.state.AppDestination
import com.example.ui.state.MikuViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class NavTab(
    val destination: AppDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navTabs = listOf(
    NavTab(
        AppDestination.CHAT,
        R.string.nav_chat,
        Icons.Rounded.ChatBubble,
        Icons.Outlined.ChatBubbleOutline,
        "nav_chat"
    ),
    NavTab(
        AppDestination.STUDIO,
        R.string.nav_studio,
        Icons.Rounded.AutoAwesome,
        Icons.Outlined.AutoAwesome,
        "nav_studio"
    ),
    NavTab(
        AppDestination.LIBRARY,
        R.string.nav_library,
        Icons.Rounded.Bookmarks,
        Icons.Outlined.Bookmarks,
        "nav_library"
    ),
    NavTab(
        AppDestination.SETTINGS,
        R.string.nav_settings,
        Icons.Rounded.Tune,
        Icons.Outlined.Tune,
        "nav_settings"
    )
)

@Composable
fun MikuApp(viewModel: MikuViewModel) {
    val destination by viewModel.currentDestination.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val responseMode by viewModel.responseMode.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val webSearchMode by viewModel.webSearchMode.collectAsStateWithLifecycle()
    val studentProfile by viewModel.studentProfile.collectAsStateWithLifecycle()
    val liveStatus by viewModel.liveStatus.collectAsStateWithLifecycle()
    val chatTopic by viewModel.chatTopic.collectAsStateWithLifecycle()
    val authAccount by viewModel.authAccount.collectAsStateWithLifecycle()
    val isAuthBusy by viewModel.isAuthBusy.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val driveBackupState by viewModel.driveBackupState.collectAsStateWithLifecycle()
    val freshRestorePromptDismissed by viewModel.freshRestorePromptDismissed.collectAsStateWithLifecycle()
    val localFileBackupState by viewModel.localFileBackupState.collectAsStateWithLifecycle()
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val skillCreatorState by viewModel.skillCreatorState.collectAsStateWithLifecycle()
    val backgroundState by viewModel.backgroundState.collectAsStateWithLifecycle()
    val showMikuProGate by viewModel.showMikuProGate.collectAsStateWithLifecycle()
    val guestAiQuota by viewModel.guestAiQuota.collectAsStateWithLifecycle()
    val showGuestLimitDialog by viewModel.showGuestLimitDialog.collectAsStateWithLifecycle()
    val showSignInRequiredDialog by viewModel.showSignInRequiredDialog.collectAsStateWithLifecycle()
    val signInRequiredReason by viewModel.signInRequiredReason.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()
    val updateFeedUrl by viewModel.updateFeedUrl.collectAsStateWithLifecycle()
    val personas by viewModel.personas.collectAsStateWithLifecycle()
    val activePersonaId by viewModel.activePersonaId.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val streamingMessage by viewModel.streamingMessage.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val studioOutputs by viewModel.studioOutputs.collectAsStateWithLifecycle()
    val artifacts by viewModel.artifacts.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val codingMode by viewModel.codingMode.collectAsStateWithLifecycle()
    val connectedFolderUri by viewModel.connectedFolderUri.collectAsStateWithLifecycle()
    val workspaceFiles by viewModel.workspaceFiles.collectAsStateWithLifecycle()
    val workspaceDependencies by viewModel.workspaceDependencies.collectAsStateWithLifecycle()
    val actionStatuses by viewModel.actionStatuses.collectAsStateWithLifecycle()
    val pendingAutoMediaPreview by viewModel.pendingAutoMediaPreview.collectAsStateWithLifecycle()
    val activeStudioTemplate by viewModel.activeStudioTemplate.collectAsStateWithLifecycle()
    val studioRunnerState by viewModel.studioRunnerState.collectAsStateWithLifecycle()
    val toast by viewModel.statusToast.collectAsStateWithLifecycle()
    val startupAdBanner by viewModel.startupAdBanner.collectAsStateWithLifecycle()
    val legalTermsAccepted by viewModel.legalTermsAccepted.collectAsStateWithLifecycle()
    val forceUpdateRequired by viewModel.forceUpdateRequired.collectAsStateWithLifecycle()
    val minRequiredVersion by viewModel.minRequiredVersion.collectAsStateWithLifecycle()

    var showUpdateDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.onAppResumed()
                    viewModel.setAppInForeground(true)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.setAppInForeground(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.setAppInForeground(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(updateDownloadState) {
        val readyFile = viewModel.consumeAutoLaunchInstall()
        if (readyFile != null) {
            viewModel.launchApkInstaller(context, readyFile)
        }
    }

    LaunchedEffect(toast) {
        val message = toast
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeToast()
        }
    }

    if (!legalTermsAccepted) {
        FirstLaunchLegalScreen(onAccepted = viewModel::acceptLegalTerms)
        if (forceUpdateRequired) {
            ForceUpdateDialog(minRequiredVersion = minRequiredVersion)
        }
        return
    }

    if (destination != AppDestination.CHAT) {
        BackHandler {
            viewModel.navigateTo(AppDestination.CHAT)
        }
    }

    val activePersona = remember(personas, activePersonaId) {
        personas.firstOrNull { it.id == activePersonaId }
            ?: personas.firstOrNull()
            ?: MikuDefaults.personas.first()
    }
    val activeConversation = remember(conversations, activeConversationId) {
        conversations.firstOrNull { it.id == activeConversationId }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 2.dp
                    ) {
                        navTabs.forEach { tab ->
                            val selected = tab.destination == destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(tab.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets(0, 0, 0, 0)),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        header = {
                            Box(modifier = Modifier.padding(top = 12.dp, bottom = 16.dp)) {
                                MikuAvatar(size = 40.dp)
                            }
                        }
                    ) {
                        navTabs.forEach { tab ->
                            val selected = tab.destination == destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(tab.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    val handleUpdateClick: () -> Unit = {
                        val info = availableUpdate
                        if (info != null) {
                            showUpdateDialog = true
                            when (val state = updateDownloadState) {
                                UpdateDownloadState.Idle, is UpdateDownloadState.Error ->
                                    viewModel.startInAppUpdate(info)
                                is UpdateDownloadState.NeedsInstallPermission ->
                                    viewModel.openInstallPermissionSettings(context)
                                is UpdateDownloadState.ReadyToInstall ->
                                    viewModel.launchApkInstaller(context, state.apkFile)
                                is UpdateDownloadState.SignatureMismatch,
                                is UpdateDownloadState.Installing,
                                is UpdateDownloadState.Downloading -> Unit
                            }
                        }
                    }
                    TopUpdateBanner(
                        updateInfo = availableUpdate,
                        downloadState = updateDownloadState,
                        language = language,
                        onUpdateClick = handleUpdateClick
                    )
                    TopAdBanner(
                        banner = startupAdBanner,
                        onBannerClick = { rawUrl ->
                            CustomTabHelper.openUrl(context, rawUrl, httpsOnly = true)
                        },
                        onDismiss = viewModel::dismissAdBanner
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (destination) {
                        AppDestination.CHAT -> ChatScreen(
                            conversation = activeConversation,
                            conversations = conversations,
                            messages = messages,
                            streamingMessage = streamingMessage,
                            personas = personas,
                            activePersona = activePersona,
                            language = language,
                            liveStatus = liveStatus,
                            chatTopic = chatTopic,
                            studentProfile = studentProfile,
                            responseMode = responseMode,
                            webSearchMode = webSearchMode,
                            isGenerating = isGenerating,
                            isLiveAiEnabled = viewModel.isLiveAiEnabled,
                            isMikuAccountSignedIn = authAccount?.provider == AuthProvider.MIKU,
                            guestQuota = if (authAccount == null) guestAiQuota else null,
                            onOpenGuestSignIn = viewModel::openGuestSignInPrompt,
                            onSelectPersona = viewModel::selectPersona,
                            onToggleLanguage = viewModel::toggleLanguage,
                            onResponseModeChange = viewModel::setResponseMode,
                            onCycleWebSearchMode = viewModel::cycleWebSearchMode,
                            onCompleteOnboarding = viewModel::completeOnboarding,
                            onSkipOnboarding = viewModel::skipOnboarding,
                            onAddCustomTopic = viewModel::addCustomTopic,
                            onSendMessage = viewModel::sendMessage,
                            onStopGeneration = viewModel::stopGeneration,
                            onRegenerate = viewModel::regenerateLastReply,
                            onRetryMessage = viewModel::retryErrorMessage,
                            onUpdateMessageContent = viewModel::updateMessageContent,
                            onFeedback = viewModel::setMessageFeedback,
                            onNewChat = viewModel::startNewChat,
                            onSelectConversation = viewModel::openConversation,
                            onTogglePin = viewModel::togglePinConversation,
                            onRenameConversation = viewModel::renameConversation,
                            onDeleteConversation = viewModel::deleteConversation,
                            onCopyFeedback = viewModel::showToast,
                            skills = skills,
                            skillCreatorState = skillCreatorState,
                            onToggleSkill = viewModel::toggleSkillEnabled,
                            onSaveSkill = viewModel::saveSkill,
                            onSaveSkillFromChat = viewModel::saveSkillFromChat,
                            onDeleteSkill = viewModel::deleteSkill,
                            onImportSkillUri = { uri -> viewModel.importSkillFromUri(context, uri) },
                            onExportSkillUri = { skill, uri -> viewModel.exportSkillToUri(context, skill, uri) },
                            onGenerateSkillWithAi = viewModel::generateSkillDraftWithAi,
                            onConsumeGeneratedSkillDraft = viewModel::consumeGeneratedSkillDraft,
                            onDismissSkillDraftError = viewModel::dismissSkillDraftError,
                            showDriveRestoreBanner = conversations.isEmpty() && studioOutputs.isEmpty() && !freshRestorePromptDismissed,
                            isDriveRestoreBusy = driveBackupState.isBusy,
                            onSignInAndRestoreFromDrive = { viewModel.restoreFromGoogleDrive(context) },
                            onDismissDriveRestoreBanner = viewModel::dismissFreshRestorePrompt,
                            codingMode = codingMode,
                            workspaceFiles = workspaceFiles,
                            workspaceDependencies = workspaceDependencies,
                            connectedFolderUri = connectedFolderUri,
                            actionStatuses = actionStatuses,
                            onSetCodingMode = viewModel::setCodingAgentMode,
                            onConnectWorkspaceFolder = viewModel::connectWorkspaceFolder,
                            onDisconnectWorkspaceFolder = viewModel::disconnectWorkspaceFolder,
                            onSyncAllWorkspaceFiles = { viewModel.syncAllWorkspaceFilesToFolder(context) },
                            onApproveAgentAction = { action -> viewModel.approveAgentAction(action, switchToTurbo = false) },
                            onApproveAgentActionTurbo = { action -> viewModel.approveAgentAction(action, switchToTurbo = true) },
                            onDenyAgentAction = viewModel::denyAgentAction,
                            onDeleteWorkspaceFile = viewModel::deleteWorkspaceFile,
                            onClearWorkspace = viewModel::clearWorkspace,
                            onInstallVideoDeps = viewModel::installVideoRenderDependencies,
                            onSaveArtifact = viewModel::saveArtifact,
                            pendingAutoMediaPreview = pendingAutoMediaPreview,
                            onConsumeAutoMediaPreview = viewModel::consumeAutoMediaPreview,
                            projects = projects,
                            activeProject = activeProject,
                            onCreateProject = viewModel::createProject,
                            onDeleteProject = viewModel::deleteProject,
                            onSelectActiveProject = viewModel::setActiveProjectId,
                            onUpdateProjectInstructions = viewModel::updateProjectInstructions,
                            onUpdateProjectSkills = viewModel::updateProjectSkills
                        )

                        AppDestination.STUDIO -> StudioScreen(
                            isLiveAiEnabled = viewModel.isLiveAiEnabled,
                            activeTemplate = activeStudioTemplate,
                            runnerState = studioRunnerState,
                            onOpenTemplate = viewModel::openStudioTemplate,
                            onCloseTemplate = viewModel::closeStudioTemplate,
                            onRunTemplate = viewModel::runStudioTemplate,
                            onSaveOutput = viewModel::saveStudioResultToLibrary,
                            onContinueInChat = viewModel::continueStudioResultInChat,
                            onCopyFeedback = viewModel::showToast
                        )

                        AppDestination.LIBRARY -> LibraryScreen(
                            conversations = conversations,
                            studioOutputs = studioOutputs,
                            isLiveAiEnabled = viewModel.isLiveAiEnabled,
                            onOpenConversation = viewModel::openConversation,
                            onTogglePinConversation = viewModel::togglePinConversation,
                            onRenameConversation = viewModel::renameConversation,
                            onDeleteConversation = viewModel::deleteConversation,
                            onTogglePinStudioOutput = viewModel::togglePinStudioOutput,
                            onDeleteStudioOutput = viewModel::deleteStudioOutput,
                            onCopyFeedback = viewModel::showToast,
                            artifacts = artifacts,
                            onTogglePinArtifact = viewModel::togglePinArtifact,
                            onDeleteArtifact = viewModel::deleteArtifact,
                            onSaveArtifact = viewModel::saveArtifact
                        )

                        AppDestination.SETTINGS -> SettingsScreen(
                            personas = personas,
                            activePersonaId = activePersonaId,
                            language = language,
                            studentProfile = studentProfile,
                            authAccount = authAccount,
                            isAuthBusy = isAuthBusy,
                            authError = authError,
                            appVersionLabel = viewModel.appVersionLabel,
                            updateState = updateState,
                            availableUpdate = availableUpdate,
                            updateFeedUrl = updateFeedUrl,
                            onCheckForUpdates = { viewModel.checkForUpdates(userInitiated = true) },
                            onOpenUpdateDialog = handleUpdateClick,
                            onSaveUpdateFeedUrl = viewModel::saveUpdateFeedUrl,
                            themeMode = themeMode,
                            responseMode = responseMode,
                            isLiveAiEnabled = viewModel.isLiveAiEnabled,
                            activeModelName = viewModel.activeModelName,
                            isWebSearchConfigured = viewModel.isWebSearchConfigured,
                            webSearchProviderLabel = viewModel.webSearchProviderLabel,
                            onStartMikuAuth = viewModel::startMikuAuth,
                            onSignInGoogle = viewModel::signInWithGoogle,
                            onSignOut = viewModel::signOut,
                            onDismissAuthError = viewModel::dismissAuthError,
                            onSelectPersona = viewModel::selectPersona,
                            onSavePersona = viewModel::savePersona,
                            onDeletePersona = viewModel::deleteCustomPersona,
                            onThemeModeChange = viewModel::setThemeMode,
                            onResponseModeChange = viewModel::setResponseMode,
                            onResetInterests = viewModel::resetInterests,
                            onClearAllHistory = viewModel::clearAllLocalHistory,
                            driveBackupState = driveBackupState,
                            onBackUpToDrive = viewModel::backUpToGoogleDrive,
                            onRestoreFromDrive = viewModel::restoreFromGoogleDrive,
                            onToggleDriveAutoBackup = viewModel::setDriveAutoBackupEnabled,
                            onSelectDriveAutoBackupInterval = viewModel::setDriveAutoBackupInterval,
                            onReconnectDrive = viewModel::reconnectDriveForAutoBackup,
                            onDismissDriveError = viewModel::dismissDriveError,
                            localFileBackupState = localFileBackupState,
                            suggestedBackupFileName = viewModel::suggestedBackupFileName,
                            onExportDataToUri = viewModel::exportDataToUri,
                            onSelectBackupFile = viewModel::inspectBackupFileForRestore,
                            onConfirmFileRestore = viewModel::confirmRestoreFromFile,
                            onCancelFileRestore = viewModel::cancelRestoreFromFile,
                            onDismissLocalBackupError = viewModel::dismissLocalBackupError,
                            skills = skills,
                            skillCreatorState = skillCreatorState,
                            onToggleSkill = viewModel::toggleSkillEnabled,
                            onSaveSkill = viewModel::saveSkill,
                            onDeleteSkill = viewModel::deleteSkill,
                            onImportSkillUri = viewModel::importSkillFromUri,
                            onExportSkillUri = viewModel::exportSkillToUri,
                            onGenerateSkillWithAi = viewModel::generateSkillDraftWithAi,
                            onConsumeGeneratedSkillDraft = viewModel::consumeGeneratedSkillDraft,
                            onDismissSkillDraftError = viewModel::dismissSkillDraftError,
                            backgroundState = backgroundState,
                            onToggleBackgroundTasks = viewModel::setBackgroundTasksEnabled,
                            onToggleKeepAliveIdle = viewModel::setKeepAliveWhenIdle,
                            onOpenBatterySettings = viewModel::openBatteryOptimizationSettings,
                            guestQuota = if (authAccount == null) guestAiQuota else null,
                            projects = projects,
                            activeProject = activeProject,
                            onCreateProject = viewModel::createProject,
                            onDeleteProject = viewModel::deleteProject,
                            onSelectActiveProject = viewModel::setActiveProjectId,
                            onUpdateProjectInstructions = viewModel::updateProjectInstructions,
                            onUpdateProjectSkills = viewModel::updateProjectSkills
                        )
                    }
                    }
                }
            }
        }
    }

    val pendingUpdate = availableUpdate
    if (showUpdateDialog && pendingUpdate != null) {
        UpdateDetailsDialog(
            info = pendingUpdate,
            downloadState = updateDownloadState,
            language = language,
            onStartUpdate = { viewModel.startInAppUpdate(pendingUpdate) },
            onAllowInstallPermission = { viewModel.openInstallPermissionSettings(context) },
            onInstallNow = {
                when (val state = updateDownloadState) {
                    is UpdateDownloadState.ReadyToInstall -> viewModel.launchApkInstaller(context, state.apkFile)
                    is UpdateDownloadState.Installing -> viewModel.reopenApkInstaller(context, state.apkFile)
                    else -> Unit
                }
            },
            onSaveMismatchApk = { viewModel.saveUpdateApkToDownloads(context) },
            onUninstallForCleanUpdate = { viewModel.uninstallCurrentAppForUpdate(context) },
            onCancelDownload = { viewModel.cancelUpdateDownload() },
            onDismiss = { showUpdateDialog = false }
        )
    }

    if (showMikuProGate) {
        MikuProAuthDialog(
            language = language,
            isSignedInWithOtherProvider = authAccount != null && authAccount?.provider != AuthProvider.MIKU,
            onSignInWithMiku = {
                viewModel.startMikuAuthForPro(context)
            },
            onSignUpWithMiku = {
                viewModel.startMikuAuthForPro(context)
            },
            onDismiss = viewModel::dismissMikuProGate
        )
    }

    if (showGuestLimitDialog && authAccount == null) {
        GuestTrialLimitDialog(
            language = language,
            guestQuota = guestAiQuota,
            onSignInWithMiku = {
                viewModel.dismissGuestLimitDialog()
                viewModel.startMikuAuth(context)
            },
            onSignInWithGoogle = {
                viewModel.dismissGuestLimitDialog()
                viewModel.signInWithGoogle(context)
            },
            onDismiss = viewModel::dismissGuestLimitDialog
        )
    }

    if (showSignInRequiredDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSignInRequiredDialog,
            title = { Text(text = stringResource(R.string.sign_in_required_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = signInRequiredReason ?: stringResource(R.string.sign_in_required_default),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedButton(
                        onClick = {
                            viewModel.dismissSignInRequiredDialog()
                            viewModel.signInWithGoogle(context)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signin_required_google_button")
                    ) {
                        Text(text = "Sign in with Google")
                    }
                    TextButton(
                        onClick = {
                            CustomTabHelper.openUrl(context, MikuAiConfig.TERMS_URL)
                        },
                        modifier = Modifier.testTag("signin_required_terms_button")
                    ) {
                        Text(text = stringResource(R.string.terms_privacy_label))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissSignInRequiredDialog()
                        viewModel.startMikuAuth(context)
                    },
                    modifier = Modifier.testTag("signin_required_miku_button")
                ) {
                    Text(text = "Sign in with Miku")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissSignInRequiredDialog) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
            modifier = Modifier.testTag("signin_required_dialog")
        )
    }

    val pendingDriveRestore = driveBackupState.pendingRestorePreview
    if (pendingDriveRestore != null) {
        val dateText = remember(pendingDriveRestore.exportedAt, pendingDriveRestore.modifiedTime) {
            when {
                pendingDriveRestore.exportedAt > 0L ->
                    SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
                        .format(Date(pendingDriveRestore.exportedAt))
                pendingDriveRestore.modifiedTime.isNotBlank() ->
                    pendingDriveRestore.modifiedTime.take(16).replace('T', ' ')
                else -> ""
            }
        }
        AlertDialog(
            onDismissRequest = viewModel::cancelDriveRestorePreview,
            title = {
                Text(
                    when {
                        pendingDriveRestore.isOverwriteProtection && language == AppLanguage.BN ->
                            "Google Drive-এ আগের ব্যাকআপ পাওয়া গেছে"
                        pendingDriveRestore.isOverwriteProtection ->
                            "Existing Google Drive backup found"
                        language == AppLanguage.BN ->
                            "Google Drive থেকে রিস্টোর করবেন?"
                        else ->
                            "Restore from Google Drive?"
                    }
                )
            },
            text = {
                val countsLine = if (language == AppLanguage.BN) {
                    "${pendingDriveRestore.conversationCount}টি চ্যাট (${pendingDriveRestore.messageCount} মেসেজ), ${pendingDriveRestore.studioOutputCount}টি স্টুডিও আউটপুট এবং ${pendingDriveRestore.skillCount}টি স্কিল পাওয়া গেছে।"
                } else {
                    "Found ${pendingDriveRestore.conversationCount} chats (${pendingDriveRestore.messageCount} messages), " +
                        "${pendingDriveRestore.studioOutputCount} Studio outputs, and ${pendingDriveRestore.skillCount} skills."
                }
                val dateLine = if (dateText.isNotBlank()) {
                    if (language == AppLanguage.BN) "\nব্যাকআপের সময়: $dateText" else "\nLast saved: $dateText"
                } else ""
                val extraLine = if (pendingDriveRestore.isOverwriteProtection) {
                    if (language == AppLanguage.BN) {
                        "\n\nনতুন ইনস্টলে থাকা খালি ডেটা দিয়ে আপনার ক্লাউড ব্যাকআপ ওভাররাইট করা হয়নি। আপনি কি আগের ডেটা রিস্টোর করতে চান?"
                    } else {
                        "\n\nTo protect your cloud data, your existing backup was not overwritten. Restore it to this device now?"
                    }
                } else {
                    if (language == AppLanguage.BN) {
                        "\n\nএকই আইডির তথ্য আপডেট হবে।"
                    } else {
                        "\n\nMatching items on this device will be updated."
                    }
                }
                Text(countsLine + dateLine + extraLine)
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmDriveRestore,
                    modifier = Modifier.testTag("confirm_drive_restore_button")
                ) {
                    Text(if (language == AppLanguage.BN) "রিস্টোর করুন" else "Restore backup")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::cancelDriveRestorePreview,
                    modifier = Modifier.testTag("cancel_drive_restore_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            modifier = Modifier.testTag("drive_restore_confirm_dialog")
        )
    }

    if (forceUpdateRequired) {
        ForceUpdateDialog(minRequiredVersion = minRequiredVersion)
    }
}
