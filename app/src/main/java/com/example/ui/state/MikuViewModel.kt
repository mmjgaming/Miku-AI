package com.example.ui.state

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.ai.AdBannerClient
import com.example.data.ai.AdBannerFetchResult
import com.example.data.ai.AdBannerInfo
import com.example.data.ai.AiSecurity
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.MikuAiConfig
import com.example.data.ai.MikuRemoteConfig
import com.example.data.ai.RemoteConfigSnapshot
import com.example.data.ai.TopicDetector
import com.example.data.ai.VersionComparator
import com.example.data.auth.AuthAccount
import com.example.data.auth.AuthConfig
import com.example.data.auth.AuthProvider
import com.example.data.auth.AuthResult
import com.example.data.auth.AuthStore
import com.example.data.auth.GoogleAuthClient
import com.example.data.auth.MikuAuthClient
import com.example.data.backup.DriveAccessSession
import com.example.data.backup.DriveApiResult
import com.example.data.backup.DriveAuthCallbackResult
import com.example.data.backup.GoogleDriveBackupClient
import com.example.data.update.AppUpdateClient
import com.example.data.update.AppUpdateInfo
import com.example.data.update.InstallSessionEvent
import com.example.data.update.UpdateCheckResult
import com.example.data.update.UpdateDownloadState
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import com.example.data.agent.MikuAgentWorkspace
import com.example.data.model.AgentActionRequest
import com.example.data.model.AgentActionStatus
import com.example.data.model.AgentActionType
import com.example.data.model.AiPersona
import com.example.data.model.AppLanguage
import com.example.data.model.ArtifactItem
import com.example.data.model.ArtifactKind
import com.example.data.model.ChatMessage
import com.example.data.model.CodingAgentMode
import com.example.data.model.Conversation
import com.example.data.model.DriveAutoBackupInterval
import com.example.data.model.GuestAiQuota
import com.example.data.model.LiveAiStatus
import com.example.data.model.MessageRole
import com.example.data.model.MikuDefaults
import com.example.data.model.ResponseMode
import com.example.data.model.SkillFile
import com.example.data.model.SourceLink
import com.example.data.model.StatusKind
import com.example.data.model.StudentProfile
import com.example.data.model.StudioOutput
import com.example.data.model.StudioTemplate
import com.example.data.model.ThemeMode
import com.example.data.model.WebSearchMode
import com.example.data.model.WorkspaceDependency
import com.example.data.model.WorkspaceFile
import com.example.data.model.ProjectItem
import com.example.data.repository.MikuRepository
import com.example.data.media.PythonVideoEngine
import com.example.data.skills.SkillFileCodec
import com.example.data.skills.SkillFileDraft
import com.example.service.BackgroundKeepAliveHelper
import com.example.service.MikuBackgroundService
import com.example.ui.components.MarkdownBlock
import com.example.ui.components.isRunnablePreviewCode
import com.example.ui.components.isSvgPreview
import com.example.ui.components.parseMarkdownBlocks
import com.example.ui.strings.MikuStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class AppDestination {
    CHAT,
    STUDIO,
    LIBRARY,
    SETTINGS
}

sealed interface StudioRunnerState {
    data object Idle : StudioRunnerState
    data object Generating : StudioRunnerState
    data class Ready(val output: String, val input: String, val option: String) : StudioRunnerState
    data class Error(val message: String) : StudioRunnerState
}

enum class PendingDriveAction {
    BACKUP,
    RESTORE
}

data class DriveRestorePreview(
    val rawJson: String,
    val conversationCount: Int,
    val messageCount: Int,
    val studioOutputCount: Int,
    val skillCount: Int = 0,
    val modifiedTime: String = "",
    val exportedAt: Long = 0L,
    val isOverwriteProtection: Boolean = false
)

data class DriveBackupUiState(
    val isBusy: Boolean = false,
    val isAutoBackingUp: Boolean = false,
    val busyMessage: String = "",
    val hasActiveToken: Boolean = false,
    val autoBackupEnabled: Boolean = false,
    val autoBackupInterval: DriveAutoBackupInterval = DriveAutoBackupInterval.AFTER_CHANGES,
    val lastBackupAtMs: Long = 0L,
    val hasPendingChanges: Boolean = false,
    val needsReconnect: Boolean = false,
    val pendingRestorePreview: DriveRestorePreview? = null,
    val lastResultMessage: String? = null,
    val errorMessage: String? = null
)

data class FileRestorePreview(
    val fileName: String,
    val rawJson: String,
    val conversationCount: Int,
    val messageCount: Int,
    val studioOutputCount: Int,
    val skillCount: Int = 0
)

data class LocalFileBackupUiState(
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val lastResultMessage: String? = null,
    val errorMessage: String? = null,
    val pendingRestorePreview: FileRestorePreview? = null
)

data class SkillCreatorUiState(
    val isGeneratingDraft: Boolean = false,
    val generatedDraft: SkillFileDraft? = null,
    val errorMessage: String? = null
)

data class BackgroundUiState(
    val activeTasksEnabled: Boolean = true,
    val keepAliveWhenIdle: Boolean = false,
    val isServiceRunning: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false
)

data class AutoMediaPreview(
    val id: String,
    val language: String,
    val code: String,
    val isPythonVideo: Boolean
)

@OptIn(ExperimentalCoroutinesApi::class)
class MikuViewModel(
    private val repository: MikuRepository,
    private val authStore: AuthStore,
    private val mikuAuthClient: MikuAuthClient,
    private val googleAuthClient: GoogleAuthClient,
    private val driveBackupClient: GoogleDriveBackupClient,
    private val updateClient: AppUpdateClient,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val autoBackupDebounceMs: Long = 10_000L,
    private val appContext: Context? = null,
    private val adBannerClient: AdBannerClient = AdBannerClient(),
    private val remoteConfigRefresher: suspend () -> RemoteConfigSnapshot = { MikuRemoteConfig.refreshAll() },
    private val appVersionName: String = BuildConfig.VERSION_NAME
) : ViewModel() {

    val appVersionLabel: String = updateClient.currentVersionLabel

    private val _legalTermsAccepted = MutableStateFlow(repository.isLegalTermsAccepted())
    val legalTermsAccepted: StateFlow<Boolean> = _legalTermsAccepted.asStateFlow()

    private val _minRequiredVersion = MutableStateFlow(MikuRemoteConfig.getMinRequiredVersion())
    val minRequiredVersion: StateFlow<String> = _minRequiredVersion.asStateFlow()

    private val _forceUpdateRequired = MutableStateFlow(
        VersionComparator.isOlderThan(appVersionName, _minRequiredVersion.value)
    )
    val forceUpdateRequired: StateFlow<Boolean> = _forceUpdateRequired.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val updateState: StateFlow<UpdateCheckResult> = _updateState.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _updateFeedUrl = MutableStateFlow(updateClient.loadFeedUrl())
    val updateFeedUrl: StateFlow<String> = _updateFeedUrl.asStateFlow()

    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()

    private val _startupAdBanner = MutableStateFlow<AdBannerInfo?>(null)
    val startupAdBanner: StateFlow<AdBannerInfo?> = _startupAdBanner.asStateFlow()

    private var updateDownloadJob: Job? = null
    private var autoLaunchInstallPending = false

    private val _authAccount = MutableStateFlow(authStore.loadAccount())
    val authAccount: StateFlow<AuthAccount?> = _authAccount.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _showMikuProGate = MutableStateFlow(false)
    val showMikuProGate: StateFlow<Boolean> = _showMikuProGate.asStateFlow()

    // Drive access token is held strictly in memory and never persisted to disk
    private var driveAccessSession: DriveAccessSession? = null
    private var pendingDriveAction: PendingDriveAction? = null
    private var didAutoReauthOn401: Boolean = false
    private var autoBackupJob: Job? = null

    private val initialDriveAutoPrefs = repository.loadDriveAutoBackupPrefs()
    private val _driveBackupState = MutableStateFlow(
        DriveBackupUiState(
            autoBackupEnabled = initialDriveAutoPrefs.enabled,
            autoBackupInterval = initialDriveAutoPrefs.interval,
            lastBackupAtMs = initialDriveAutoPrefs.lastBackupAtMs,
            hasPendingChanges = initialDriveAutoPrefs.hasPendingChanges,
            needsReconnect = initialDriveAutoPrefs.enabled && (
                initialDriveAutoPrefs.hasPendingChanges ||
                    initialDriveAutoPrefs.lastBackupAtMs == 0L ||
                    (nowProvider() - initialDriveAutoPrefs.lastBackupAtMs) >= initialDriveAutoPrefs.interval.intervalMs
                )
        )
    )
    val driveBackupState: StateFlow<DriveBackupUiState> = _driveBackupState.asStateFlow()

    private val _localFileBackupState = MutableStateFlow(LocalFileBackupUiState())
    val localFileBackupState: StateFlow<LocalFileBackupUiState> = _localFileBackupState.asStateFlow()

    private val _freshRestorePromptDismissed = MutableStateFlow(false)
    val freshRestorePromptDismissed: StateFlow<Boolean> = _freshRestorePromptDismissed.asStateFlow()

    private val _skillCreatorState = MutableStateFlow(SkillCreatorUiState())
    val skillCreatorState: StateFlow<SkillCreatorUiState> = _skillCreatorState.asStateFlow()

    private val _backgroundState = MutableStateFlow(
        BackgroundUiState(
            activeTasksEnabled = repository.loadBackgroundTasksEnabled(),
            keepAliveWhenIdle = repository.loadKeepAliveWhenIdle(),
            isServiceRunning = MikuBackgroundService.isRunning.value,
            isIgnoringBatteryOptimizations = appContext?.let {
                BackgroundKeepAliveHelper.isIgnoringBatteryOptimizations(it)
            } ?: false
        )
    )
    val backgroundState: StateFlow<BackgroundUiState> = _backgroundState.asStateFlow()

    private val _codingMode = MutableStateFlow(repository.loadCodingAgentMode())
    val codingMode: StateFlow<CodingAgentMode> = _codingMode.asStateFlow()

    private val sessionRateLimiter = AiSecurity.SessionRateLimiter(
        maxRequestsPerMinute = MikuAiConfig.MAX_REQUESTS_PER_MINUTE,
        nowProvider = nowProvider
    )

    private val _connectedFolderUri = MutableStateFlow(repository.loadWorkspaceFolderUri())
    val connectedFolderUri: StateFlow<String?> = _connectedFolderUri.asStateFlow()

    private val _workspaceFiles = MutableStateFlow<List<WorkspaceFile>>(emptyList())
    val workspaceFiles: StateFlow<List<WorkspaceFile>> = _workspaceFiles.asStateFlow()

    private val _workspaceDependencies = MutableStateFlow<List<WorkspaceDependency>>(emptyList())
    val workspaceDependencies: StateFlow<List<WorkspaceDependency>> = _workspaceDependencies.asStateFlow()

    private val _actionStatuses = MutableStateFlow<Map<String, AgentActionStatus>>(emptyMap())
    val actionStatuses: StateFlow<Map<String, AgentActionStatus>> = _actionStatuses.asStateFlow()

    private var userManuallyOpenedConversation = false

    private val _guestAiQuota = MutableStateFlow(repository.loadGuestAiQuota(nowProvider()))
    val guestAiQuota: StateFlow<GuestAiQuota> = _guestAiQuota.asStateFlow()

    private val _showGuestLimitDialog = MutableStateFlow(false)
    val showGuestLimitDialog: StateFlow<Boolean> = _showGuestLimitDialog.asStateFlow()

    private val _showSignInRequiredDialog = MutableStateFlow(false)
    val showSignInRequiredDialog: StateFlow<Boolean> = _showSignInRequiredDialog.asStateFlow()

    private val _signInRequiredReason = MutableStateFlow<String?>(null)
    val signInRequiredReason: StateFlow<String?> = _signInRequiredReason.asStateFlow()

    private var pendingUnlockMikuPro = false

    val isSignedInWithMiku: Boolean
        get() = _authAccount.value?.provider == AuthProvider.MIKU

    val isLiveAiEnabled: Boolean = repository.isLiveAiEnabled
    val activeModelName: String = repository.activeModelName
    val isWebSearchConfigured: Boolean = repository.isWebSearchConfigured
    val webSearchProviderLabel: String = repository.webSearchProviderLabel

    private val _language = MutableStateFlow(repository.loadLanguage())
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _webSearchMode = MutableStateFlow(repository.loadWebSearchMode())
    val webSearchMode: StateFlow<WebSearchMode> = _webSearchMode.asStateFlow()

    private val _studentProfile = MutableStateFlow(repository.loadStudentProfile())
    val studentProfile: StateFlow<StudentProfile> = _studentProfile.asStateFlow()

    private val _liveStatus = MutableStateFlow(
        LiveAiStatus(StatusKind.IDLE, MikuStrings.ready(repository.loadLanguage()))
    )
    val liveStatus: StateFlow<LiveAiStatus> = _liveStatus.asStateFlow()

    private val _chatTopic = MutableStateFlow("")
    val chatTopic: StateFlow<String> = _chatTopic.asStateFlow()

    private val _currentDestination = MutableStateFlow(AppDestination.CHAT)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _themeMode = MutableStateFlow(repository.loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _responseMode = MutableStateFlow(repository.loadResponseMode())
    val responseMode: StateFlow<ResponseMode> = _responseMode.asStateFlow()

    private val _activePersonaId = MutableStateFlow(repository.loadActivePersonaId())
    val activePersonaId: StateFlow<String> = _activePersonaId.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _streamingMessage = MutableStateFlow<ChatMessage?>(null)
    val streamingMessage: StateFlow<ChatMessage?> = _streamingMessage.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _activeStudioTemplate = MutableStateFlow<StudioTemplate?>(null)
    val activeStudioTemplate: StateFlow<StudioTemplate?> = _activeStudioTemplate.asStateFlow()

    private val _studioRunnerState = MutableStateFlow<StudioRunnerState>(StudioRunnerState.Idle)
    val studioRunnerState: StateFlow<StudioRunnerState> = _studioRunnerState.asStateFlow()

    val personas: StateFlow<List<AiPersona>> = repository.observePersonas()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MikuDefaults.personas
        )

    val conversations: StateFlow<List<Conversation>> = repository.observeConversations()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val studioOutputs: StateFlow<List<StudioOutput>> = repository.observeStudioOutputs()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val skills: StateFlow<List<SkillFile>> = repository.observeSkills()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val artifacts: StateFlow<List<ArtifactItem>> = repository.observeArtifacts()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val projects: StateFlow<List<ProjectItem>> = repository.observeProjects()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    val activeProject: StateFlow<ProjectItem?> = combine(projects, activeProjectId) { list, id ->
        list.firstOrNull { it.id == id }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    private val _showProjectManager = MutableStateFlow(false)
    val showProjectManager: StateFlow<Boolean> = _showProjectManager.asStateFlow()

    fun setShowProjectManager(show: Boolean) {
        _showProjectManager.value = show
    }

    fun setActiveProjectId(id: String?) {
        _activeProjectId.value = id
        showToast(if (id == null) "Project deselected" else "Project activated")
    }

    fun createProject(title: String, description: String, instructions: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = "proj_${System.currentTimeMillis()}"
            val item = ProjectItem(
                id = id,
                title = title,
                description = description,
                customInstructions = instructions,
                installedSkillIds = emptyList(),
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            repository.insertProject(item)
            _activeProjectId.value = id
            markDriveBackupDirty()
            withContext(Dispatchers.Main) {
                showToast("Project '$title' created & activated")
            }
        }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (_activeProjectId.value == id) {
                _activeProjectId.value = null
            }
            repository.deleteProject(id)
            markDriveBackupDirty()
            withContext(Dispatchers.Main) {
                showToast("Project deleted")
            }
        }
    }

    fun updateProjectInstructions(id: String, instructions: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProjectInstructions(id, instructions)
            markDriveBackupDirty()
            withContext(Dispatchers.Main) {
                showToast("Instructions updated")
            }
        }
    }

    fun updateProjectSkills(id: String, skillIds: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProjectSkills(id, skillIds)
            markDriveBackupDirty()
            withContext(Dispatchers.Main) {
                showToast("Project skills updated")
            }
        }
    }

    val activeMessages: StateFlow<List<ChatMessage>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId == null) flowOf(emptyList()) else repository.observeMessages(convId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private var streamJob: Job? = null
    private var timerJob: Job? = null
    private var slowJob: Job? = null
    private var almostJob: Job? = null
    private var lastAttemptedPrompt: String = ""
    private var lastAttemptedImages: List<String> = emptyList()

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            appContext?.let { ctx ->
                val loaded = withContext(Dispatchers.IO) {
                    MikuAgentWorkspace.loadWorkspaceFilesFromAppPrivate(ctx)
                }
                if (loaded.isNotEmpty()) {
                    _workspaceFiles.value = loaded
                }
            }
            val loadedDeps = repository.loadWorkspaceDependencies()
            if (loadedDeps.isNotEmpty()) {
                _workspaceDependencies.value = loadedDeps
            }
            // Restore the last active conversation if the OS killed and restarted the process
            val lastId = repository.loadLastActiveConversationId()
            if (lastId != null && !userManuallyOpenedConversation && _activeConversationId.value == null) {
                val existing = repository.observeConversations().first()
                val match = existing.firstOrNull { it.id == lastId }
                if (match != null && !userManuallyOpenedConversation && _activeConversationId.value == null) {
                    _activeConversationId.value = match.id
                    _chatTopic.value = match.topic
                } else if (match == null) {
                    repository.saveLastActiveConversationId(null)
                }
            }
        }
        viewModelScope.launch {
            MikuBackgroundService.isRunning.collect { running ->
                _backgroundState.value = _backgroundState.value.copy(isServiceRunning = running)
            }
        }
        viewModelScope.launch {
            combine(
                _isGenerating,
                _studioRunnerState,
                _driveBackupState
            ) { generating, studioState, driveState ->
                Triple(
                    generating,
                    studioState is StudioRunnerState.Generating,
                    driveState.isBusy || driveState.isAutoBackingUp
                )
            }.collect { (generating, studioBusy, driveBusy) ->
                syncBackgroundService(generating, studioBusy, driveBusy)
            }
        }
        refreshRemoteConfig()
        refreshStartupBanner()
        checkForUpdates(userInitiated = false)
    }

    fun acceptLegalTerms() {
        repository.setLegalTermsAccepted(true)
        _legalTermsAccepted.value = true
    }

    fun refreshRemoteConfig() {
        viewModelScope.launch {
            val snapshot = runCatching { remoteConfigRefresher() }.getOrNull()
            if (snapshot != null) {
                _minRequiredVersion.value = snapshot.minRequiredVersion
                _forceUpdateRequired.value = VersionComparator.isOlderThan(
                    currentVersion = appVersionName,
                    requiredVersion = snapshot.minRequiredVersion
                )
            }
        }
    }

    fun refreshStartupBanner(appVersion: String = appVersionName) {
        viewModelScope.launch {
            when (val result = adBannerClient.fetchStartupBanner(appVersion)) {
                is AdBannerFetchResult.Show -> {
                    _startupAdBanner.value = result.banner
                }
                is AdBannerFetchResult.Hidden,
                is AdBannerFetchResult.Blocked,
                is AdBannerFetchResult.Failed -> {
                    _startupAdBanner.value = null
                }
            }
        }
    }

    fun dismissAdBanner() {
        _startupAdBanner.value = null
    }

    fun checkForUpdates(userInitiated: Boolean = true) {
        if (_updateState.value is UpdateCheckResult.Checking) return
        viewModelScope.launch {
            _updateState.value = UpdateCheckResult.Checking
            val result = updateClient.checkForUpdate()
            _updateState.value = result
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _availableUpdate.value = result.info
                    if (userInitiated) {
                        _statusToast.value = "Update available: ${result.info.latestLabel}"
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _availableUpdate.value = null
                    if (userInitiated) {
                        _statusToast.value = "You're up to date (${updateClient.currentVersionLabel})"
                    }
                }
                is UpdateCheckResult.Unavailable -> {
                    if (userInitiated) {
                        _statusToast.value = result.message
                    }
                }
                else -> Unit
            }
        }
    }

    fun saveUpdateFeedUrl(rawUrl: String): Boolean {
        val saved = updateClient.saveFeedUrl(rawUrl)
        if (saved) {
            _updateFeedUrl.value = updateClient.loadFeedUrl()
            _statusToast.value = "Update source saved"
            checkForUpdates(userInitiated = true)
        } else {
            _statusToast.value = "Enter owner/repo or a valid https:// URL"
        }
        return saved
    }

    fun startInAppUpdate(info: AppUpdateInfo) {
        if (_updateDownloadState.value is UpdateDownloadState.Downloading) return
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _updateDownloadState.value = UpdateDownloadState.Downloading(
                progress = 0f,
                bytesRead = 0L,
                totalBytes = -1L
            )
            val result = updateClient.downloadApk(info) { progressState ->
                _updateDownloadState.value = progressState
            }
            autoLaunchInstallPending = result is UpdateDownloadState.ReadyToInstall
            _updateDownloadState.value = result
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        autoLaunchInstallPending = false
        _updateDownloadState.value = UpdateDownloadState.Idle
    }

    fun consumeAutoLaunchInstall(): File? {
        if (!autoLaunchInstallPending) return null
        val state = _updateDownloadState.value
        if (state is UpdateDownloadState.ReadyToInstall) {
            autoLaunchInstallPending = false
            return state.apkFile
        }
        return null
    }

    fun onAppResumed() {
        val state = _updateDownloadState.value
        if (state is UpdateDownloadState.NeedsInstallPermission && updateClient.canRequestInstall()) {
            autoLaunchInstallPending = true
            _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(state.apkFile)
        }
        refreshGuestQuota()
        validDriveTokenOrNull()
        refreshBackgroundStatus()
        scheduleAutoBackupIfNeeded(immediate = false)
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        if (_updateDownloadState.value is UpdateDownloadState.Installing) return
        installApkInternal(context, apkFile)
    }

    fun reopenApkInstaller(context: Context, apkFile: File) {
        installApkInternal(context, apkFile)
    }

    private fun installApkInternal(context: Context, apkFile: File) {
        autoLaunchInstallPending = false
        _updateDownloadState.value = UpdateDownloadState.Installing(apkFile)
        viewModelScope.launch {
            updateClient.installApk(context, apkFile) { event ->
                when (event) {
                    is InstallSessionEvent.PendingUserAction -> {
                        _updateDownloadState.value = UpdateDownloadState.Installing(event.apkFile)
                    }
                    is InstallSessionEvent.FallbackLaunched -> {
                        _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(event.apkFile)
                    }
                    is InstallSessionEvent.NeedsPermission -> {
                        _updateDownloadState.value = UpdateDownloadState.NeedsInstallPermission(event.apkFile)
                    }
                    InstallSessionEvent.Success -> {
                        _availableUpdate.value = null
                        _updateDownloadState.value = UpdateDownloadState.Idle
                        _statusToast.value = "Update installed!"
                    }
                    is InstallSessionEvent.Cancelled -> {
                        _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(event.apkFile)
                        _statusToast.value = "Installation cancelled. Tap Install when ready."
                    }
                    is InstallSessionEvent.SignatureMismatch -> {
                        _updateDownloadState.value = UpdateDownloadState.SignatureMismatch(
                            apkFile = event.apkFile,
                            installedSha1 = event.installedSha1,
                            updateSha1 = event.updateSha1
                        )
                    }
                    is InstallSessionEvent.Failed -> {
                        _updateDownloadState.value = UpdateDownloadState.Error(event.message)
                    }
                }
            }
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        try {
            context.startActivity(updateClient.createUnknownSourcesSettingsIntent())
        } catch (_: Exception) {
            _statusToast.value = "Open Android Settings → Install unknown apps to allow Miku AI."
        }
    }

    fun saveUpdateApkToDownloads(context: Context) {
        val state = _updateDownloadState.value as? UpdateDownloadState.SignatureMismatch ?: return
        val versionLabel = _availableUpdate.value?.latestLabel ?: "latest"
        viewModelScope.launch {
            val saved = updateClient.saveApkToDownloads(state.apkFile, versionLabel)
            saved.onSuccess { displayPath ->
                _updateDownloadState.value = state.copy(savedToDownloadsPath = displayPath)
                _statusToast.value = "Saved APK to $displayPath"
            }.onFailure {
                val shareIntent = updateClient.createShareApkIntent(state.apkFile)
                if (shareIntent != null) {
                    runCatching {
                        context.startActivity(
                            android.content.Intent.createChooser(shareIntent, "Save Miku AI APK")
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        _updateDownloadState.value = state.copy(savedToDownloadsPath = "Exported via Share sheet")
                    }.onFailure {
                        _statusToast.value = "Unable to export APK file."
                    }
                } else {
                    _statusToast.value = "Unable to export APK file."
                }
            }
        }
    }

    fun openDownloadsForUpdate(context: Context) {
        try {
            context.startActivity(updateClient.createOpenDownloadsIntent())
        } catch (_: Exception) {
            _statusToast.value = "Open your Files app → Downloads → MikuAI to install the saved APK."
        }
    }

    fun uninstallCurrentAppForUpdate(context: Context) {
        try {
            context.startActivity(updateClient.createUninstallSelfIntent())
        } catch (_: Exception) {
            try {
                context.startActivity(updateClient.createAppDetailsSettingsIntent())
            } catch (_: Exception) {
                _statusToast.value = "Open Android Settings → Apps → Miku AI to uninstall the old copy."
            }
        }
    }

    fun activePersona(): AiPersona {
        val list = personas.value
        val candidate = list.firstOrNull { it.id == _activePersonaId.value }
            ?: list.firstOrNull()
            ?: MikuDefaults.personas.first()
        if (MikuDefaults.requiresMikuAuth(candidate.id) && !isSignedInWithMiku) {
            return list.firstOrNull { it.id == MikuDefaults.CORE_PERSONA_ID }
                ?: MikuDefaults.personas.first()
        }
        return candidate
    }

    fun activeConversation(): Conversation? {
        val id = _activeConversationId.value ?: return null
        return conversations.value.firstOrNull { it.id == id }
    }

    fun navigateTo(destination: AppDestination) {
        _currentDestination.value = destination
        refreshGuestQuota()
    }

    // Coding Agent Mode (Request vs Turbo), RAM/Local Workspace & Artifacts
    fun setCodingAgentMode(mode: CodingAgentMode) {
        _codingMode.value = mode
        repository.saveCodingAgentMode(mode)
        _statusToast.value = if (mode == CodingAgentMode.TURBO) {
            "Turbo mode ON — autonomous RAM & workspace execution"
        } else {
            "Request mode ON — asks permission before file/dependency actions"
        }
    }

    fun connectWorkspaceFolder(uri: Uri) {
        val raw = uri.toString()
        _connectedFolderUri.value = raw
        repository.saveWorkspaceFolderUri(raw)
        _statusToast.value = "Local storage folder connected"
    }

    fun disconnectWorkspaceFolder() {
        _connectedFolderUri.value = null
        repository.saveWorkspaceFolderUri(null)
        _statusToast.value = "Local storage folder unlinked"
    }

    fun syncAllWorkspaceFilesToFolder(context: Context) {
        val treeUri = _connectedFolderUri.value ?: return
        val files = _workspaceFiles.value
        if (files.isEmpty()) {
            _statusToast.value = "Workspace is empty"
            return
        }
        viewModelScope.launch {
            var synced = 0
            val updated = files.map { f ->
                val ok = MikuAgentWorkspace.writeToSafTreeFolder(context, treeUri, f.path, f.content)
                if (ok) synced++
                f.copy(syncedToLocalFolder = f.syncedToLocalFolder || ok)
            }
            _workspaceFiles.value = updated
            _statusToast.value = "Synced $synced/${files.size} files to local folder"
        }
    }

    fun approveAgentAction(action: AgentActionRequest, switchToTurbo: Boolean = false) {
        val currentStatus = _actionStatuses.value[action.id]
        if (currentStatus == AgentActionStatus.APPROVED || currentStatus == AgentActionStatus.APPLIED_TURBO) {
            return
        }
        if (switchToTurbo) {
            _codingMode.value = CodingAgentMode.TURBO
            repository.saveCodingAgentMode(CodingAgentMode.TURBO)
        }
        val appliedStatus = if (switchToTurbo || _codingMode.value == CodingAgentMode.TURBO) {
            AgentActionStatus.APPLIED_TURBO
        } else {
            AgentActionStatus.APPROVED
        }
        _actionStatuses.value = _actionStatuses.value + (action.id to appliedStatus)

        viewModelScope.launch {
            val ctx = appContext
            val folderUri = _connectedFolderUri.value
            when (action.type) {
                AgentActionType.CREATE_FILE -> {
                    val safePath = MikuAgentWorkspace.sanitizeRelativePath(action.path) ?: return@launch
                    val writtenAppPrivate = ctx?.let {
                        MikuAgentWorkspace.writeToAppPrivate(it, safePath, action.content) != null
                    } ?: false
                    val syncedFolder = if (ctx != null && folderUri != null) {
                        MikuAgentWorkspace.writeToSafTreeFolder(ctx, folderUri, safePath, action.content)
                    } else false
                    val newEntry = WorkspaceFile(
                        path = safePath,
                        content = action.content,
                        language = action.language.ifBlank { MikuAgentWorkspace.inferLanguageFromPath(safePath) },
                        sizeBytes = action.content.toByteArray(Charsets.UTF_8).size.toLong(),
                        syncedToLocalFolder = syncedFolder,
                        updatedAt = nowProvider()
                    )
                    _workspaceFiles.value = (_workspaceFiles.value.filterNot { it.path == safePath } + newEntry)
                        .sortedBy { it.path }
                    val destLabel = when {
                        syncedFolder -> "RAM & local folder"
                        writtenAppPrivate -> "RAM & app workspace"
                        else -> "RAM workspace"
                    }
                    markDriveBackupDirty()
                    _statusToast.value = "Saved $safePath to $destLabel"
                }

                AgentActionType.DELETE_FILE -> {
                    val safePath = MikuAgentWorkspace.sanitizeRelativePath(action.path) ?: return@launch
                    ctx?.let { MikuAgentWorkspace.deleteFromAppPrivate(it, safePath) }
                    _workspaceFiles.value = _workspaceFiles.value.filterNot { it.path == safePath }
                    markDriveBackupDirty()
                    _statusToast.value = "Deleted $safePath from workspace"
                }

                AgentActionType.INSTALL_DEPENDENCIES -> {
                    val existing = _workspaceDependencies.value
                    val added = action.packages.map { pkg ->
                        WorkspaceDependency(manager = action.manager, name = pkg, addedAt = nowProvider())
                    }
                    val merged = (existing + added)
                        .distinctBy { "${it.manager}:${it.name}" }
                    _workspaceDependencies.value = merged
                    repository.saveWorkspaceDependencies(merged)
                    val (manifestPath, manifestContent) = MikuAgentWorkspace.buildDependencyManifest(action.manager, merged)
                    ctx?.let { MikuAgentWorkspace.writeToAppPrivate(it, manifestPath, manifestContent) }
                    val syncedFolder = if (ctx != null && folderUri != null) {
                        MikuAgentWorkspace.writeToSafTreeFolder(ctx, folderUri, manifestPath, manifestContent)
                    } else false
                    val manifestFile = WorkspaceFile(
                        path = manifestPath,
                        content = manifestContent,
                        language = MikuAgentWorkspace.inferLanguageFromPath(manifestPath),
                        sizeBytes = manifestContent.toByteArray(Charsets.UTF_8).size.toLong(),
                        syncedToLocalFolder = syncedFolder,
                        updatedAt = nowProvider()
                    )
                    _workspaceFiles.value = (_workspaceFiles.value.filterNot { it.path == manifestPath } + manifestFile)
                        .sortedBy { it.path }
                    markDriveBackupDirty()
                    _statusToast.value = "Added ${action.packages.size} ${action.manager} dependencies to $manifestPath"
                }

                AgentActionType.CREATE_ARTIFACT -> {
                    val item = ArtifactItem(
                        title = action.title.ifBlank { "Pro Artifact" },
                        kind = action.artifactKind,
                        sourceCode = action.content,
                        mimeType = when (action.artifactKind) {
                            ArtifactKind.VIDEO -> "video/mp4"
                            ArtifactKind.IMAGE -> "image/png"
                            ArtifactKind.CODE -> "text/plain"
                        },
                        fileSizeBytes = action.content.toByteArray(Charsets.UTF_8).size.toLong(),
                        conversationId = _activeConversationId.value.orEmpty(),
                        createdAt = nowProvider()
                    )
                    repository.saveArtifact(item)
                    scheduleAutoBackupIfNeeded(immediate = false)
                    _statusToast.value = "Saved artifact: ${item.title}"
                }
            }
        }
    }

    fun installVideoRenderDependencies(packages: List<String> = MikuAgentWorkspace.VIDEO_RENDER_DEPS.map { it.packageName }) {
        val clean = packages.mapNotNull { MikuAgentWorkspace.sanitizePackageName(it) }.distinct()
        if (clean.isEmpty()) return
        val req = AgentActionRequest(
            id = "video_deps_${clean.sorted().joinToString("_").hashCode()}",
            type = AgentActionType.INSTALL_DEPENDENCIES,
            title = "Video Rendering Dependencies",
            manager = "pip",
            packages = clean,
            reason = "Manifest for modular Python video rendering (requirements.txt)"
        )
        approveAgentAction(req, switchToTurbo = false)
    }

    private val _pendingAutoMediaPreview = MutableStateFlow<AutoMediaPreview?>(null)
    val pendingAutoMediaPreview: StateFlow<AutoMediaPreview?> = _pendingAutoMediaPreview.asStateFlow()

    fun consumeAutoMediaPreview(id: String) {
        if (_pendingAutoMediaPreview.value?.id == id) {
            _pendingAutoMediaPreview.value = null
        }
    }

    internal fun processFinishedMessageAutomation(rawOrCleanReply: String) {
        if (rawOrCleanReply.isBlank() || _codingMode.value != CodingAgentMode.TURBO) return
        val blocks = parseMarkdownBlocks(rawOrCleanReply)

        var htmlCandidate: Pair<String, String>? = null
        var pythonCandidate: String? = null

        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.AgentAction -> {
                    val act = block.action
                    if (act.type != AgentActionType.DELETE_FILE) {
                        approveAgentAction(act, switchToTurbo = false)
                    }
                    if (act.type == AgentActionType.CREATE_FILE || act.type == AgentActionType.CREATE_ARTIFACT) {
                        val lang = act.language.trim().lowercase()
                        val code = act.content
                        if (code.isNotBlank()) {
                            val isPy = lang in setOf("python", "py") &&
                                PythonVideoEngine.isRunnablePythonVideo(code) &&
                                !PythonVideoEngine.hasDesktopPythonVideoImports(code)
                            val isHtmlVideo = !isPy &&
                                isRunnablePreviewCode(lang, code) &&
                                !isSvgPreview(lang, code)
                            if (isHtmlVideo && htmlCandidate == null) {
                                htmlCandidate = lang.ifBlank { "html" } to code
                            } else if (isPy && pythonCandidate == null) {
                                pythonCandidate = code
                            }
                        }
                    }
                }

                is MarkdownBlock.Code -> {
                    val lang = block.language.trim().lowercase()
                    val code = block.code
                    val isPy = lang in setOf("python", "py") &&
                        PythonVideoEngine.isRunnablePythonVideo(code) &&
                        !PythonVideoEngine.hasDesktopPythonVideoImports(code)
                    val isHtmlVideo = !isPy &&
                        isRunnablePreviewCode(lang, code) &&
                        !isSvgPreview(lang, code)
                    if (isHtmlVideo && htmlCandidate == null) {
                        htmlCandidate = lang.ifBlank { "html" } to code
                    } else if (isPy && pythonCandidate == null) {
                        pythonCandidate = code
                    }
                }

                else -> Unit
            }
        }

        val webPreview = htmlCandidate
        val pyPreview = pythonCandidate
        when {
            webPreview != null -> {
                _pendingAutoMediaPreview.value = AutoMediaPreview(
                    id = "${nowProvider()}_${webPreview.second.hashCode()}",
                    language = webPreview.first,
                    code = webPreview.second,
                    isPythonVideo = false
                )
            }
            pyPreview != null -> {
                _pendingAutoMediaPreview.value = AutoMediaPreview(
                    id = "${nowProvider()}_${pyPreview.hashCode()}",
                    language = "python",
                    code = pyPreview,
                    isPythonVideo = true
                )
            }
        }
    }

    fun denyAgentAction(action: AgentActionRequest) {
        _actionStatuses.value = _actionStatuses.value + (action.id to AgentActionStatus.DENIED)
        _statusToast.value = "Permission denied for ${action.path.ifBlank { action.title }}"
    }

    fun deleteWorkspaceFile(path: String) {
        viewModelScope.launch {
            appContext?.let { MikuAgentWorkspace.deleteFromAppPrivate(it, path) }
            _workspaceFiles.value = _workspaceFiles.value.filterNot { it.path == path }
            markDriveBackupDirty()
            _statusToast.value = "Removed $path"
        }
    }

    fun clearWorkspace() {
        viewModelScope.launch {
            appContext?.let { MikuAgentWorkspace.clearAppPrivateWorkspace(it) }
            _workspaceFiles.value = emptyList()
            _workspaceDependencies.value = emptyList()
            repository.saveWorkspaceDependencies(emptyList())
            markDriveBackupDirty()
            _statusToast.value = "Workspace cleared"
        }
    }

    fun saveArtifact(artifact: ArtifactItem) {
        viewModelScope.launch {
            val enriched = if (artifact.conversationId.isBlank()) {
                artifact.copy(conversationId = _activeConversationId.value.orEmpty())
            } else artifact
            repository.saveArtifact(enriched)
            scheduleAutoBackupIfNeeded(immediate = false)
        }
    }

    fun togglePinArtifact(id: String, currentlyPinned: Boolean) {
        viewModelScope.launch {
            repository.setArtifactPinned(id, !currentlyPinned)
            scheduleAutoBackupIfNeeded(immediate = false)
        }
    }

    fun deleteArtifact(id: String) {
        viewModelScope.launch {
            val existing = artifacts.value.firstOrNull { it.id == id }
            if (existing != null && existing.filePath.isNotBlank()) {
                runCatching { File(existing.filePath).delete() }
            }
            repository.deleteArtifact(id)
            scheduleAutoBackupIfNeeded(immediate = false)
            _statusToast.value = "Artifact deleted"
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        if (inForeground) {
            refreshGuestQuota()
            validDriveTokenOrNull()
            refreshBackgroundStatus()
            scheduleAutoBackupIfNeeded(immediate = false)
        } else {
            syncBackgroundService(
                generating = _isGenerating.value,
                studioBusy = _studioRunnerState.value is StudioRunnerState.Generating,
                driveBusy = _driveBackupState.value.isBusy || _driveBackupState.value.isAutoBackingUp
            )
        }
    }

    fun setBackgroundTasksEnabled(enabled: Boolean) {
        repository.saveBackgroundTasksEnabled(enabled)
        _backgroundState.value = _backgroundState.value.copy(activeTasksEnabled = enabled)
        syncBackgroundService(
            generating = _isGenerating.value,
            studioBusy = _studioRunnerState.value is StudioRunnerState.Generating,
            driveBusy = _driveBackupState.value.isBusy || _driveBackupState.value.isAutoBackingUp
        )
        _statusToast.value = if (enabled) {
            "Background task protection enabled"
        } else {
            "Background task protection disabled"
        }
    }

    fun setKeepAliveWhenIdle(enabled: Boolean) {
        repository.saveKeepAliveWhenIdle(enabled)
        _backgroundState.value = _backgroundState.value.copy(keepAliveWhenIdle = enabled)
        syncBackgroundService(
            generating = _isGenerating.value,
            studioBusy = _studioRunnerState.value is StudioRunnerState.Generating,
            driveBusy = _driveBackupState.value.isBusy || _driveBackupState.value.isAutoBackingUp
        )
        _statusToast.value = if (enabled) {
            "Miku AI will stay alive in the background"
        } else {
            "Idle background service stopped"
        }
    }

    fun refreshBackgroundStatus() {
        val ctx = appContext ?: return
        _backgroundState.value = _backgroundState.value.copy(
            isServiceRunning = MikuBackgroundService.isRunning.value,
            isIgnoringBatteryOptimizations = BackgroundKeepAliveHelper.isIgnoringBatteryOptimizations(ctx)
        )
    }

    fun openBatteryOptimizationSettings(context: Context) {
        runCatching {
            context.startActivity(BackgroundKeepAliveHelper.createBatterySettingsIntent(context))
        }.onFailure {
            runCatching {
                context.startActivity(BackgroundKeepAliveHelper.createAppDetailsFallbackIntent(context))
            }.onFailure {
                _statusToast.value = "Open Android Settings → Apps → Miku AI → Battery → Unrestricted."
            }
        }
    }

    private fun syncBackgroundService(
        generating: Boolean,
        studioBusy: Boolean,
        driveBusy: Boolean
    ) {
        val ctx = appContext ?: return
        val bg = _backgroundState.value
        val activeTask = when {
            generating && bg.activeTasksEnabled -> Triple(
                "Miku AI is generating a reply…",
                "Keeping your response running smoothly in the background.",
                true
            )
            studioBusy && bg.activeTasksEnabled -> Triple(
                "Miku AI Studio is working…",
                "Finishing your Studio output in the background.",
                true
            )
            driveBusy && bg.activeTasksEnabled -> Triple(
                "Syncing with Google Drive…",
                "Backing up or restoring your Miku AI data.",
                true
            )
            bg.keepAliveWhenIdle -> Triple(
                "Miku AI is active",
                "Preventing Android from closing your session in the background.",
                false
            )
            else -> null
        }
        if (activeTask != null) {
            BackgroundKeepAliveHelper.startOrUpdate(
                context = ctx,
                title = activeTask.first,
                content = activeTask.second,
                showProgress = activeTask.third
            )
        } else {
            BackgroundKeepAliveHelper.stop(ctx)
        }
    }

    fun openGuestSignInPrompt() {
        refreshGuestQuota()
        _showGuestLimitDialog.value = true
    }

    fun dismissGuestLimitDialog() {
        _showGuestLimitDialog.value = false
    }

    fun dismissSignInRequiredDialog() {
        _showSignInRequiredDialog.value = false
        _signInRequiredReason.value = null
    }

    private fun hasValidAccountToken(): Boolean =
        _authAccount.value != null && !authStore.loadAccountToken().isNullOrBlank()

    private fun requireChatSignIn(
        reason: String = "Please sign in with your Miku Account or Google to chat with Miku AI."
    ): Boolean {
        if (hasValidAccountToken()) return true
        _signInRequiredReason.value = reason
        _showSignInRequiredDialog.value = true
        return false
    }

    private fun handleSessionExpired(message: String) {
        authStore.clearAccountToken()
        authStore.clearAccount()
        _authAccount.value = null
        _authError.value = message
        pendingUnlockMikuPro = false
        if (MikuDefaults.requiresMikuAuth(_activePersonaId.value)) {
            _activePersonaId.value = MikuDefaults.CORE_PERSONA_ID
            repository.saveActivePersonaId(MikuDefaults.CORE_PERSONA_ID)
        }
        _signInRequiredReason.value = message
        _showSignInRequiredDialog.value = true
        refreshGuestQuota()
    }

    fun refreshGuestQuota(): GuestAiQuota {
        val refreshed = repository.loadGuestAiQuota(nowProvider())
        _guestAiQuota.value = refreshed
        return refreshed
    }

    private fun consumeGuestAiUseIfNeeded() {
        if (_authAccount.value != null) return
        _guestAiQuota.value = repository.recordGuestAiUse(nowProvider())
    }

    // Authentication (Miku Account & Google Sign-In via Custom Tabs)
    fun dismissAuthError() {
        _authError.value = null
    }

    fun startMikuAuth(context: Context) {
        val state = mikuAuthClient.generateState()
        authStore.savePendingOAuthState(state)
        _authError.value = null
        val url = mikuAuthClient.buildAuthorizeUrl(state)
        if (!mikuAuthClient.openCustomTab(context, url)) {
            _authError.value = "Could not open browser for Miku sign-in."
        }
    }

    fun dismissMikuProGate() {
        _showMikuProGate.value = false
        pendingUnlockMikuPro = false
    }

    fun startMikuAuthForPro(context: Context) {
        pendingUnlockMikuPro = true
        _showMikuProGate.value = false
        startMikuAuth(context)
    }

    fun isMikuCallbackUri(uri: Uri): Boolean = mikuAuthClient.isAllowedCallbackUri(uri)

    fun handleMikuOAuthCallback(uri: Uri) {
        if (!mikuAuthClient.isAllowedCallbackUri(uri)) return
        val expectedState = authStore.consumePendingOAuthState()
        if (expectedState.isNullOrBlank()) {
            _authError.value = "No active sign-in session found or it expired. Please try again."
            _currentDestination.value = AppDestination.SETTINGS
            return
        }
        _authError.value = null
        when (val result = mikuAuthClient.handleCallback(uri, expectedState)) {
            is AuthResult.Success -> {
                val token = result.accountToken?.trim().orEmpty()
                if (token.isEmpty()) {
                    pendingUnlockMikuPro = false
                    _authError.value = "Miku Account sign-in failed: missing account token."
                    _currentDestination.value = AppDestination.SETTINGS
                    return
                }
                if (!authStore.saveAccountToken(token)) {
                    pendingUnlockMikuPro = false
                    _authError.value = "Could not securely save your sign-in token on this device."
                    _currentDestination.value = AppDestination.SETTINGS
                    return
                }
                authStore.saveAccount(result.account)
                _authAccount.value = result.account
                _showGuestLimitDialog.value = false
                _showSignInRequiredDialog.value = false
                _signInRequiredReason.value = null
                refreshGuestQuota()
                if (pendingUnlockMikuPro) {
                    pendingUnlockMikuPro = false
                    _activePersonaId.value = MikuDefaults.PRO_PERSONA_ID
                    repository.saveActivePersonaId(MikuDefaults.PRO_PERSONA_ID)
                    _statusToast.value = "Miku Pro unlocked! Welcome, ${result.account.name}"
                } else {
                    _statusToast.value = "Welcome, ${result.account.name}"
                }
            }
            AuthResult.Cancelled -> {
                pendingUnlockMikuPro = false
                _statusToast.value = "Miku sign-in cancelled"
            }
            is AuthResult.Error -> {
                pendingUnlockMikuPro = false
                _authError.value = result.message
                _currentDestination.value = AppDestination.SETTINGS
            }
        }
    }

    // Google Drive Backup & Restore (in-memory AES-GCM decrypted token + Drive v3 appDataFolder)
    fun isDriveCallbackUri(uri: Uri): Boolean = driveBackupClient.isDriveCallbackUri(uri)

    fun dismissDriveError() {
        _driveBackupState.value = _driveBackupState.value.copy(errorMessage = null)
    }

    fun dismissFreshRestorePrompt() {
        _freshRestorePromptDismissed.value = true
    }

    fun cancelDriveRestorePreview() {
        _driveBackupState.value = _driveBackupState.value.copy(pendingRestorePreview = null)
    }

    fun confirmDriveRestore() {
        val preview = _driveBackupState.value.pendingRestorePreview ?: return
        if (_driveBackupState.value.isBusy) return
        viewModelScope.launch {
            _driveBackupState.value = _driveBackupState.value.copy(
                isBusy = true,
                busyMessage = "Restoring chats, Studio outputs & skills…",
                errorMessage = null,
                pendingRestorePreview = null
            )
            try {
                val summary = repository.importBackupJson(preview.rawJson)
                reloadWorkspaceFromStorage()
                val savedPrefs = repository.recordDriveBackupSuccess(nowProvider())
                _freshRestorePromptDismissed.value = true
                didAutoReauthOn401 = false
                val msg = "Restored ${summary.conversationCount} chats, ${summary.studioOutputCount} Studio outputs, ${summary.skillCount} skills, ${summary.projectCount} projects & ${summary.workspaceFileCount} workspace files."
                _driveBackupState.value = _driveBackupState.value.copy(
                    isBusy = false,
                    busyMessage = "",
                    hasActiveToken = validDriveTokenOrNull() != null,
                    lastBackupAtMs = savedPrefs.lastBackupAtMs,
                    hasPendingChanges = false,
                    needsReconnect = false,
                    lastResultMessage = msg,
                    errorMessage = null
                )
                _statusToast.value = msg
            } catch (e: CancellationException) {
                _driveBackupState.value = _driveBackupState.value.copy(
                    isBusy = false,
                    busyMessage = ""
                )
                throw e
            } catch (e: Exception) {
                _driveBackupState.value = _driveBackupState.value.copy(
                    isBusy = false,
                    busyMessage = "",
                    hasActiveToken = validDriveTokenOrNull() != null,
                    errorMessage = e.localizedMessage ?: "Failed to restore backup file."
                )
            }
        }
    }

    private fun isBackupDueBySchedule(state: DriveBackupUiState = _driveBackupState.value): Boolean {
        if (state.lastBackupAtMs <= 0L) return true
        return (nowProvider() - state.lastBackupAtMs) >= state.autoBackupInterval.intervalMs
    }

    private fun validDriveTokenOrNull(): String? {
        val session = driveAccessSession
        return if (session != null && session.isValid(nowProvider())) {
            val current = _driveBackupState.value
            if (!current.hasActiveToken || current.needsReconnect) {
                _driveBackupState.value = current.copy(
                    hasActiveToken = true,
                    needsReconnect = false
                )
            }
            session.accessToken
        } else {
            driveAccessSession = null
            val current = _driveBackupState.value
            val shouldReconnect = current.autoBackupEnabled &&
                (current.hasPendingChanges || isBackupDueBySchedule(current))
            if (current.hasActiveToken || current.needsReconnect != shouldReconnect) {
                _driveBackupState.value = current.copy(
                    hasActiveToken = false,
                    needsReconnect = shouldReconnect
                )
            }
            null
        }
    }

    fun setDriveAutoBackupEnabled(context: Context, enabled: Boolean) {
        val saved = repository.saveDriveAutoBackupEnabled(enabled)
        if (!enabled) {
            autoBackupJob?.cancel()
            autoBackupJob = null
            _driveBackupState.value = _driveBackupState.value.copy(
                autoBackupEnabled = false,
                autoBackupInterval = saved.interval,
                lastBackupAtMs = saved.lastBackupAtMs,
                hasPendingChanges = saved.hasPendingChanges,
                needsReconnect = false,
                isAutoBackingUp = false
            )
            _statusToast.value = "Google Drive auto backup disabled"
            return
        }

        val token = validDriveTokenOrNull()
        _driveBackupState.value = _driveBackupState.value.copy(
            autoBackupEnabled = true,
            autoBackupInterval = saved.interval,
            lastBackupAtMs = saved.lastBackupAtMs,
            hasPendingChanges = saved.hasPendingChanges,
            needsReconnect = token == null,
            errorMessage = null
        )
        if (token != null) {
            _statusToast.value = "Google Drive auto backup enabled"
            scheduleAutoBackupIfNeeded(
                immediate = saved.hasPendingChanges || saved.lastBackupAtMs == 0L
            )
        } else {
            // Explicit user tap enabling auto backup: launch Drive auth once so first backup runs immediately
            pendingDriveAction = PendingDriveAction.BACKUP
            startDriveAuth(context)
        }
    }

    fun setDriveAutoBackupInterval(interval: DriveAutoBackupInterval) {
        val saved = repository.saveDriveAutoBackupInterval(interval)
        val hasToken = validDriveTokenOrNull() != null
        val updated = _driveBackupState.value.copy(
            autoBackupInterval = saved.interval,
            lastBackupAtMs = saved.lastBackupAtMs,
            hasPendingChanges = saved.hasPendingChanges
        )
        _driveBackupState.value = updated.copy(
            needsReconnect = updated.autoBackupEnabled && !hasToken &&
                (updated.hasPendingChanges || isBackupDueBySchedule(updated))
        )
        scheduleAutoBackupIfNeeded(immediate = false)
    }

    fun reconnectDriveForAutoBackup(context: Context) {
        if (_driveBackupState.value.isBusy || _driveBackupState.value.isAutoBackingUp) return
        didAutoReauthOn401 = false
        _driveBackupState.value = _driveBackupState.value.copy(errorMessage = null)
        val token = validDriveTokenOrNull()
        if (token != null) {
            executeDriveBackup(context = context, accessToken = token, isAuto = false)
        } else {
            pendingDriveAction = PendingDriveAction.BACKUP
            startDriveAuth(context)
        }
    }

    private fun markDriveBackupDirty() {
        val saved = repository.markDriveBackupPending()
        val hasToken = validDriveTokenOrNull() != null
        val current = _driveBackupState.value
        _driveBackupState.value = current.copy(
            hasPendingChanges = saved.hasPendingChanges,
            needsReconnect = current.autoBackupEnabled && !hasToken
        )
        scheduleAutoBackupIfNeeded(immediate = false)
    }

    private fun scheduleAutoBackupIfNeeded(immediate: Boolean = false) {
        autoBackupJob?.cancel()
        autoBackupJob = null

        val state = _driveBackupState.value
        if (!state.autoBackupEnabled) return

        val now = nowProvider()
        val neverBackedUp = state.lastBackupAtMs <= 0L
        val elapsedSinceLast = if (neverBackedUp) Long.MAX_VALUE else (now - state.lastBackupAtMs).coerceAtLeast(0L)
        val dueBySchedule = neverBackedUp || elapsedSinceLast >= state.autoBackupInterval.intervalMs
        val needsUpload = when (state.autoBackupInterval) {
            DriveAutoBackupInterval.AFTER_CHANGES -> state.hasPendingChanges || neverBackedUp
            DriveAutoBackupInterval.HOURLY,
            DriveAutoBackupInterval.DAILY -> neverBackedUp || (state.hasPendingChanges && dueBySchedule)
        }

        val token = validDriveTokenOrNull()
        if (token == null) {
            if (needsUpload || state.hasPendingChanges) {
                _driveBackupState.value = _driveBackupState.value.copy(needsReconnect = true)
            }
            return
        }

        val waitMs = when {
            immediate && (state.hasPendingChanges || neverBackedUp || dueBySchedule) -> 0L
            needsUpload && state.autoBackupInterval == DriveAutoBackupInterval.AFTER_CHANGES -> autoBackupDebounceMs
            needsUpload -> autoBackupDebounceMs
            state.hasPendingChanges && !dueBySchedule -> (state.autoBackupInterval.intervalMs - elapsedSinceLast).coerceAtLeast(autoBackupDebounceMs)
            else -> return
        }

        autoBackupJob = viewModelScope.launch {
            if (waitMs > 0L) {
                delay(waitMs)
            }
            val latest = _driveBackupState.value
            if (!latest.autoBackupEnabled || latest.isBusy || latest.isAutoBackingUp) return@launch
            val freshToken = validDriveTokenOrNull() ?: run {
                _driveBackupState.value = _driveBackupState.value.copy(needsReconnect = true)
                return@launch
            }
            if (!latest.hasPendingChanges && latest.lastBackupAtMs > 0L && !immediate) return@launch
            executeDriveBackup(context = null, accessToken = freshToken, isAuto = true)
        }
    }

    fun backUpToGoogleDrive(context: Context) {
        if (_driveBackupState.value.isBusy || _driveBackupState.value.isAutoBackingUp) return
        didAutoReauthOn401 = false
        _driveBackupState.value = _driveBackupState.value.copy(errorMessage = null)
        val token = validDriveTokenOrNull()
        if (token != null) {
            executeDriveBackup(context = context, accessToken = token, isAuto = false)
        } else {
            pendingDriveAction = PendingDriveAction.BACKUP
            startDriveAuth(context)
        }
    }

    fun restoreFromGoogleDrive(context: Context) {
        if (_driveBackupState.value.isBusy || _driveBackupState.value.isAutoBackingUp) return
        didAutoReauthOn401 = false
        _driveBackupState.value = _driveBackupState.value.copy(errorMessage = null)
        val token = validDriveTokenOrNull()
        if (token != null) {
            executeDriveRestore(context, token)
        } else {
            pendingDriveAction = PendingDriveAction.RESTORE
            startDriveAuth(context)
        }
    }

    private fun startDriveAuth(context: Context) {
        val state = driveBackupClient.generateState()
        val key = driveBackupClient.generateKey()
        authStore.savePendingDriveAuth(state, key)
        val url = driveBackupClient.buildAuthorizeUrl(state, key)
        if (!driveBackupClient.openCustomTab(context, url)) {
            authStore.consumePendingDriveAuth()
            pendingDriveAction = null
            _driveBackupState.value = _driveBackupState.value.copy(
                isBusy = false,
                busyMessage = "",
                errorMessage = "Could not open browser for Google Drive authorization."
            )
        }
    }

    fun handleDriveOAuthCallback(uri: Uri) {
        if (!driveBackupClient.isDriveCallbackUri(uri)) return
        val pending = authStore.consumePendingDriveAuth()
        if (pending == null) {
            pendingDriveAction = null
            _driveBackupState.value = _driveBackupState.value.copy(
                isBusy = false,
                busyMessage = "",
                errorMessage = "No active Google Drive authorization session found or it expired. Please try again."
            )
            _currentDestination.value = AppDestination.SETTINGS
            return
        }
        val (expectedState, key) = pending
        when (val result = driveBackupClient.handleCallback(uri, expectedState, key)) {
            is DriveAuthCallbackResult.Error -> {
                pendingDriveAction = null
                driveAccessSession = null
                _driveBackupState.value = _driveBackupState.value.copy(
                    isBusy = false,
                    busyMessage = "",
                    hasActiveToken = false,
                    errorMessage = result.message
                )
                _currentDestination.value = AppDestination.SETTINGS
            }

            is DriveAuthCallbackResult.Success -> {
                driveAccessSession = result.session
                val action = pendingDriveAction
                pendingDriveAction = null
                _driveBackupState.value = _driveBackupState.value.copy(
                    hasActiveToken = true,
                    needsReconnect = false,
                    errorMessage = null
                )
                when (action) {
                    PendingDriveAction.BACKUP -> executeDriveBackup(null, result.session.accessToken, isAuto = false)
                    PendingDriveAction.RESTORE -> executeDriveRestore(null, result.session.accessToken)
                    null -> {
                        val state = _driveBackupState.value
                        if (state.autoBackupEnabled && (state.hasPendingChanges || isBackupDueBySchedule(state))) {
                            scheduleAutoBackupIfNeeded(immediate = true)
                        } else {
                            _driveBackupState.value = _driveBackupState.value.copy(
                                lastResultMessage = "Google Drive connected in memory."
                            )
                            _statusToast.value = "Google Drive authorized"
                        }
                    }
                }
            }
        }
    }

    private fun executeDriveBackup(context: Context?, accessToken: String, isAuto: Boolean = false) {
        if (isAuto && (_driveBackupState.value.isBusy || _driveBackupState.value.isAutoBackingUp)) return
        viewModelScope.launch {
            _driveBackupState.value = if (isAuto) {
                _driveBackupState.value.copy(
                    isAutoBackingUp = true,
                    errorMessage = null
                )
            } else {
                _driveBackupState.value.copy(
                    isBusy = true,
                    busyMessage = "Preparing backup…",
                    errorMessage = null
                )
            }
            try {
                val (backupJson, summary) = repository.exportBackupJson(appVersionLabel)
                // Protect any existing Google Drive backup from being overwritten by an empty fresh-install database
                if (summary.conversationCount == 0 && summary.studioOutputCount == 0 && summary.projectCount == 0 && summary.workspaceFileCount == 0) {
                    if (!isAuto) {
                        _driveBackupState.value = _driveBackupState.value.copy(
                            busyMessage = "Checking Google Drive for existing backup…"
                        )
                    }
                    when (val inspectRes = driveBackupClient.inspectBackup(accessToken)) {
                        is DriveApiResult.Success -> {
                            val remoteInfo = inspectRes.data
                            if (remoteInfo != null) {
                                val downloadRes = driveBackupClient.downloadBackup(accessToken)
                                if (downloadRes is DriveApiResult.Success) {
                                    val parsed = runCatching {
                                        repository.parseBackupJson(downloadRes.data)
                                    }.getOrNull()
                                    if (parsed != null && (parsed.summary.conversationCount > 0 || parsed.summary.studioOutputCount > 0 || parsed.summary.projectCount > 0 || parsed.summary.workspaceFileCount > 0)) {
                                        didAutoReauthOn401 = false
                                        _driveBackupState.value = _driveBackupState.value.copy(
                                            isBusy = false,
                                            isAutoBackingUp = false,
                                            busyMessage = "",
                                            hasActiveToken = validDriveTokenOrNull() != null,
                                            pendingRestorePreview = DriveRestorePreview(
                                                rawJson = downloadRes.data,
                                                conversationCount = parsed.summary.conversationCount,
                                                messageCount = parsed.summary.messageCount,
                                                studioOutputCount = parsed.summary.studioOutputCount,
                                                skillCount = parsed.summary.skillCount,
                                                modifiedTime = remoteInfo.modifiedTime,
                                                exportedAt = parsed.exportedAt,
                                                isOverwriteProtection = true
                                            ),
                                            errorMessage = null
                                        )
                                        return@launch
                                    }
                                } else if (downloadRes is DriveApiResult.Error) {
                                    _driveBackupState.value = _driveBackupState.value.copy(
                                        isBusy = false,
                                        isAutoBackingUp = false,
                                        busyMessage = "",
                                        hasActiveToken = validDriveTokenOrNull() != null,
                                        errorMessage = if (isAuto) "Auto backup paused: ${downloadRes.message}" else downloadRes.message
                                    )
                                    return@launch
                                }
                            }
                        }

                        DriveApiResult.Unauthorized -> {
                            driveAccessSession = null
                            _driveBackupState.value = _driveBackupState.value.copy(
                                isBusy = false,
                                isAutoBackingUp = false,
                                busyMessage = "",
                                hasActiveToken = false,
                                needsReconnect = _driveBackupState.value.autoBackupEnabled,
                                errorMessage = if (isAuto) null else "Google Drive authorization expired. Please sign in to Drive again."
                            )
                            return@launch
                        }

                        is DriveApiResult.Error -> {
                            _driveBackupState.value = _driveBackupState.value.copy(
                                isBusy = false,
                                isAutoBackingUp = false,
                                busyMessage = "",
                                hasActiveToken = validDriveTokenOrNull() != null,
                                errorMessage = if (isAuto) "Auto backup paused: ${inspectRes.message}" else inspectRes.message
                            )
                            return@launch
                        }
                    }
                }
                if (!isAuto) {
                    _driveBackupState.value = _driveBackupState.value.copy(
                        busyMessage = "Uploading to Google Drive…"
                    )
                }
                when (val result = driveBackupClient.uploadBackup(accessToken, backupJson)) {
                    is DriveApiResult.Success -> {
                        didAutoReauthOn401 = false
                        val savedPrefs = repository.recordDriveBackupSuccess(nowProvider())
                        val actionVerb = when {
                            isAuto && result.data.updatedExisting -> "Auto-updated"
                            isAuto -> "Auto-saved"
                            result.data.updatedExisting -> "Updated"
                            else -> "Saved"
                        }
                        val msg = "$actionVerb backup (${summary.conversationCount} chats, ${summary.studioOutputCount} Studio, ${summary.projectCount} projects, ${summary.workspaceFileCount} files, ${summary.artifactCount} artifacts)."
                        _driveBackupState.value = _driveBackupState.value.copy(
                            isBusy = false,
                            isAutoBackingUp = false,
                            busyMessage = "",
                            hasActiveToken = validDriveTokenOrNull() != null,
                            lastBackupAtMs = savedPrefs.lastBackupAtMs,
                            hasPendingChanges = false,
                            needsReconnect = false,
                            lastResultMessage = msg,
                            errorMessage = null
                        )
                        if (!isAuto) {
                            _statusToast.value = msg
                        }
                    }

                    DriveApiResult.Unauthorized -> {
                        driveAccessSession = null
                        if (isAuto) {
                            _driveBackupState.value = _driveBackupState.value.copy(
                                isBusy = false,
                                isAutoBackingUp = false,
                                busyMessage = "",
                                hasActiveToken = false,
                                needsReconnect = true
                            )
                        } else if (!didAutoReauthOn401 && context != null) {
                            didAutoReauthOn401 = true
                            pendingDriveAction = PendingDriveAction.BACKUP
                            _driveBackupState.value = _driveBackupState.value.copy(
                                isBusy = false,
                                isAutoBackingUp = false,
                                busyMessage = "",
                                hasActiveToken = false
                            )
                            startDriveAuth(context)
                        } else {
                            _driveBackupState.value = _driveBackupState.value.copy(
                                isBusy = false,
                                isAutoBackingUp = false,
                                busyMessage = "",
                                hasActiveToken = false,
                                needsReconnect = _driveBackupState.value.autoBackupEnabled,
                                errorMessage = "Google Drive authorization expired. Please tap Back up again."
                            )
                        }
                    }

                    is DriveApiResult.Error -> {
                        _driveBackupState.value = _driveBackupState.value.copy(
                            isBusy = false,
                            isAutoBackingUp = false,
                            busyMessage = "",
                            hasActiveToken = validDriveTokenOrNull() != null,
                            errorMessage = if (isAuto) "Auto backup failed: ${result.message}" else result.message
                        )
                    }
                }
            } catch (e: CancellationException) {
                _driveBackupState.value = _driveBackupState.value.copy(
                    isBusy = false,
                    isAutoBackingUp = false,
                    busyMessage = ""
                )
                throw e
            } catch (e: Exception) {
                val baseMsg = e.localizedMessage ?: "Failed to create backup."
                _driveBackupState.value = _driveBackupState.value.copy(
                    isBusy = false,
                    isAutoBackingUp = false,
                    busyMessage = "",
                    hasActiveToken = validDriveTokenOrNull() != null,
                    errorMessage = if (isAuto) "Auto backup failed: $baseMsg" else baseMsg
                )
            }
        }
    }

    private fun executeDriveRestore(context: Context?, accessToken: String) {
        viewModelScope.launch {
            _driveBackupState.value = _driveBackupState.value.copy(
                isBusy = true,
                busyMessage = "Checking Google Drive backup…",
                errorMessage = null,
                pendingRestorePreview = null
            )
            try {
                val remoteInfo = when (val inspectRes = driveBackupClient.inspectBackup(accessToken)) {
                    is DriveApiResult.Success -> inspectRes.data
                    DriveApiResult.Unauthorized -> {
                        driveAccessSession = null
                        if (!didAutoReauthOn401 && context != null) {
                            didAutoReauthOn401 = true
                            pendingDriveAction = PendingDriveAction.RESTORE
                            _driveBackupState.value = _driveBackupState.value.copy(
                                isBusy = false,
                                busyMessage = "",
                                hasActiveToken = false
                            )
                            startDriveAuth(context)
                        } else {
                            _driveBackupState.value = _driveBackupState.value.copy(
                                isBusy = false,
                                busyMessage = "",
                                hasActiveToken = false,
                                errorMessage = "Google Drive authorization expired. Please tap Restore again."
                            )
                        }
                        return@launch
                    }
                    is DriveApiResult.Error -> {
                        _driveBackupState.value = _driveBackupState.value.copy(
                            isBusy = false,
                            busyMessage = "",
                            hasActiveToken = validDriveTokenOrNull() != null,
                            errorMessage = inspectRes.message
                        )
                        _statusToast.value = inspectRes.message
                        return@launch
                    }
                }

                if (remoteInfo == null) {
                    val notFoundMsg = "No backup found in Google Drive yet. Back up first on your other device."
                    _driveBackupState.value = _driveBackupState.value.copy(
                        isBusy = false,
                        busyMessage = "",
                        hasActiveToken = validDriveTokenOrNull() != null,
                        errorMessage = notFoundMsg
                    )
                    _statusToast.value = notFoundMsg
                    return@launch
                }

                _driveBackupState.value = _driveBackupState.value.copy(
                    busyMessage = "Downloading backup preview from Google Drive…"
                )
                when (val result = driveBackupClient.downloadBackup(accessToken)) {
                    is DriveApiResult.Success -> {
                        val parsed = repository.parseBackupJson(result.data)
                        didAutoReauthOn401 = false
                        _driveBackupState.value = _driveBackupState.value.copy(
                            isBusy = false,
                            busyMessage = "",
                            hasActiveToken = validDriveTokenOrNull() != null,
                            pendingRestorePreview = DriveRestorePreview(
                                rawJson = result.data,
                                conversationCount = parsed.summary.conversationCount,
                                messageCount = parsed.summary.messageCount,
                                studioOutputCount = parsed.summary.studioOutputCount,
                                skillCount = parsed.summary.skillCount,
                                modifiedTime = remoteInfo.modifiedTime,
                                exportedAt = parsed.exportedAt,
                                isOverwriteProtection = false
                            ),
                            errorMessage = null
                        )
                    }

                    DriveApiResult.Unauthorized -> {
                        driveAccessSession = null
                        if (!didAutoReauthOn401 && context != null) {
                            didAutoReauthOn401 = true
                            pendingDriveAction = PendingDriveAction.RESTORE
                            _driveBackupState.value = _driveBackupState.value.copy(
                                isBusy = false,
                                busyMessage = "",
                                hasActiveToken = false
                            )
                            startDriveAuth(context)
                        } else {
                            _driveBackupState.value = _driveBackupState.value.copy(
                                isBusy = false,
                                busyMessage = "",
                                hasActiveToken = false,
                                errorMessage = "Google Drive authorization expired. Please tap Restore again."
                            )
                        }
                    }

                    is DriveApiResult.Error -> {
                        _driveBackupState.value = _driveBackupState.value.copy(
                            isBusy = false,
                            busyMessage = "",
                            hasActiveToken = validDriveTokenOrNull() != null,
                            errorMessage = result.message
                        )
                        _statusToast.value = result.message
                    }
                }
            } catch (e: CancellationException) {
                _driveBackupState.value = _driveBackupState.value.copy(
                    isBusy = false,
                    busyMessage = ""
                )
                throw e
            } catch (e: Exception) {
                _driveBackupState.value = _driveBackupState.value.copy(
                    isBusy = false,
                    busyMessage = "",
                    hasActiveToken = validDriveTokenOrNull() != null,
                    errorMessage = e.localizedMessage ?: "Failed to read backup file from Google Drive."
                )
            }
        }
    }

    // Local File Export & Select-File Restore (SAF zero-permission documents)
    fun suggestedBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        return "miku-ai-backup-$stamp.json"
    }

    fun dismissLocalBackupError() {
        _localFileBackupState.value = _localFileBackupState.value.copy(errorMessage = null)
    }

    fun cancelRestoreFromFile() {
        _localFileBackupState.value = _localFileBackupState.value.copy(pendingRestorePreview = null)
    }

    fun exportDataToUri(context: Context, uri: Uri) {
        if (_localFileBackupState.value.isBusy) return
        viewModelScope.launch {
            _localFileBackupState.value = _localFileBackupState.value.copy(
                isBusy = true,
                busyMessage = "Exporting data to file…",
                errorMessage = null
            )
            try {
                val (backupJson, summary) = repository.exportBackupJson(appVersionLabel)
                val fileName = withContext(Dispatchers.IO) {
                    val outStream = runCatching {
                        context.contentResolver.openOutputStream(uri, "wt")
                    }.getOrNull() ?: context.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Could not open the selected file for writing.")
                    outStream.use { stream ->
                        stream.write(backupJson.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    }
                    resolveUriDisplayName(context, uri)
                }
                val msg = "Exported ${summary.conversationCount} chats, ${summary.studioOutputCount} Studio, ${summary.skillCount} skills, ${summary.projectCount} projects, ${summary.workspaceFileCount} workspace files & ${summary.artifactCount} artifacts to $fileName."
                _localFileBackupState.value = _localFileBackupState.value.copy(
                    isBusy = false,
                    busyMessage = "",
                    lastResultMessage = msg,
                    errorMessage = null
                )
                _statusToast.value = msg
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _localFileBackupState.value = _localFileBackupState.value.copy(
                    isBusy = false,
                    busyMessage = "",
                    errorMessage = e.localizedMessage ?: "Could not export backup file."
                )
            }
        }
    }

    fun inspectBackupFileForRestore(context: Context, uri: Uri) {
        if (_localFileBackupState.value.isBusy) return
        viewModelScope.launch {
            _localFileBackupState.value = _localFileBackupState.value.copy(
                isBusy = true,
                busyMessage = "Reading selected file…",
                errorMessage = null,
                pendingRestorePreview = null
            )
            try {
                val (fileName, rawJson) = withContext(Dispatchers.IO) {
                    val maxBytes = 50 * 1024 * 1024 // 50 MB guard
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Could not open the selected file.")
                    val text = input.use { stream ->
                        val buffer = ByteArrayOutputStream()
                        val chunk = ByteArray(16 * 1024)
                        var total = 0
                        while (true) {
                            val read = stream.read(chunk)
                            if (read < 0) break
                            total += read
                            if (total > maxBytes) {
                                throw IllegalArgumentException("Selected file is too large (max 50 MB).")
                            }
                            buffer.write(chunk, 0, read)
                        }
                        buffer.toString("UTF-8")
                    }
                    resolveUriDisplayName(context, uri) to text
                }
                if (rawJson.isBlank()) {
                    throw IllegalArgumentException("Selected backup file is empty.")
                }
                val parsed = repository.parseBackupJson(rawJson)
                _localFileBackupState.value = _localFileBackupState.value.copy(
                    isBusy = false,
                    busyMessage = "",
                    pendingRestorePreview = FileRestorePreview(
                        fileName = fileName,
                        rawJson = rawJson,
                        conversationCount = parsed.summary.conversationCount,
                        messageCount = parsed.summary.messageCount,
                        studioOutputCount = parsed.summary.studioOutputCount,
                        skillCount = parsed.summary.skillCount
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _localFileBackupState.value = _localFileBackupState.value.copy(
                    isBusy = false,
                    busyMessage = "",
                    pendingRestorePreview = null,
                    errorMessage = e.localizedMessage ?: "Selected file is not a valid Miku backup."
                )
            }
        }
    }

    fun confirmRestoreFromFile() {
        val preview = _localFileBackupState.value.pendingRestorePreview ?: return
        if (_localFileBackupState.value.isBusy) return
        viewModelScope.launch {
            _localFileBackupState.value = _localFileBackupState.value.copy(
                isBusy = true,
                busyMessage = "Restoring chats & Studio outputs…",
                errorMessage = null,
                pendingRestorePreview = null
            )
            try {
                val summary = repository.importBackupJson(preview.rawJson)
                reloadWorkspaceFromStorage()
                markDriveBackupDirty()
                val msg = "Restored ${summary.conversationCount} chats, ${summary.studioOutputCount} Studio, ${summary.skillCount} skills, ${summary.projectCount} projects & ${summary.workspaceFileCount} workspace files from ${preview.fileName}."
                _localFileBackupState.value = _localFileBackupState.value.copy(
                    isBusy = false,
                    busyMessage = "",
                    lastResultMessage = msg,
                    errorMessage = null
                )
                _statusToast.value = msg
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _localFileBackupState.value = _localFileBackupState.value.copy(
                    isBusy = false,
                    busyMessage = "",
                    errorMessage = e.localizedMessage ?: "Could not restore data from file."
                )
            }
        }
    }

    private fun resolveUriDisplayName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "backup.json"
    }

    fun isGoogleCallbackUri(uri: Uri): Boolean = googleAuthClient.isGoogleCallbackUri(uri)

    fun signInWithGoogle(context: Context) {
        if (_isAuthBusy.value) return
        val state = googleAuthClient.generateState()
        val key = googleAuthClient.generateKey()
        authStore.savePendingGoogleAuth(state, key)
        _authError.value = null
        val url = googleAuthClient.buildAuthorizeUrl(state, key)
        if (!googleAuthClient.openCustomTab(context, url)) {
            authStore.consumePendingGoogleAuth()
            _authError.value = "Could not open browser for Google sign-in."
        }
    }

    fun handleGoogleOAuthCallback(uri: Uri) {
        if (!googleAuthClient.isGoogleCallbackUri(uri)) return
        val pending = authStore.consumePendingGoogleAuth()
        if (pending == null) {
            _authError.value = "Google sign-in failed: no active session found or it expired. Please try again."
            _currentDestination.value = AppDestination.SETTINGS
            return
        }
        val (expectedState, key) = pending
        _authError.value = null
        when (val result = googleAuthClient.handleCallback(uri, expectedState, key)) {
            is AuthResult.Success -> {
                val token = result.accountToken?.trim().orEmpty()
                if (token.isEmpty()) {
                    _authError.value = "Google sign-in failed: missing account token."
                    _currentDestination.value = AppDestination.SETTINGS
                    return
                }
                if (!authStore.saveAccountToken(token)) {
                    _authError.value = "Could not securely save your sign-in token on this device."
                    _currentDestination.value = AppDestination.SETTINGS
                    return
                }
                authStore.saveAccount(result.account)
                _authAccount.value = result.account
                _showGuestLimitDialog.value = false
                _showSignInRequiredDialog.value = false
                _signInRequiredReason.value = null
                refreshGuestQuota()
                _statusToast.value = "Signed in as ${result.account.name}"
            }
            AuthResult.Cancelled -> {
                _statusToast.value = "Google sign-in cancelled"
            }
            is AuthResult.Error -> {
                _authError.value = result.message
                _currentDestination.value = AppDestination.SETTINGS
            }
        }
    }

    fun signOut(@Suppress("UNUSED_PARAMETER") context: Context) {
        viewModelScope.launch {
            authStore.clearAccountToken()
            authStore.clearAccount()
            _authAccount.value = null
            _authError.value = null
            _showSignInRequiredDialog.value = false
            _signInRequiredReason.value = null
            pendingUnlockMikuPro = false
            if (MikuDefaults.requiresMikuAuth(_activePersonaId.value)) {
                _activePersonaId.value = MikuDefaults.CORE_PERSONA_ID
                repository.saveActivePersonaId(MikuDefaults.CORE_PERSONA_ID)
            }
            refreshGuestQuota()
            _statusToast.value = "Signed out"
        }
    }

    fun toggleLanguage() {
        val next = if (_language.value == AppLanguage.BN) AppLanguage.EN else AppLanguage.BN
        _language.value = next
        repository.saveLanguage(next)
        if (!_isGenerating.value) {
            _liveStatus.value = LiveAiStatus(StatusKind.IDLE, MikuStrings.ready(next))
        }
    }

    fun cycleWebSearchMode() {
        val next = when (_webSearchMode.value) {
            WebSearchMode.AUTO -> WebSearchMode.ON
            WebSearchMode.ON -> WebSearchMode.OFF
            WebSearchMode.OFF -> WebSearchMode.AUTO
        }
        _webSearchMode.value = next
        repository.saveWebSearchMode(next)
        if (next == WebSearchMode.ON && !isWebSearchConfigured) {
            _statusToast.value = "Add TAVILY_API_KEY or LANGSEARCH_API_KEY in AI Studio Secrets."
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        repository.saveThemeMode(mode)
    }

    fun setResponseMode(mode: ResponseMode) {
        _responseMode.value = mode
        repository.saveResponseMode(mode)
    }

    fun selectPersona(personaId: String) {
        if (MikuDefaults.requiresMikuAuth(personaId) && !isSignedInWithMiku) {
            pendingUnlockMikuPro = true
            _showMikuProGate.value = true
            return
        }
        _activePersonaId.value = personaId
        repository.saveActivePersonaId(personaId)
    }

    // Student Profile & Onboarding
    fun completeOnboarding(selectedKeys: Set<String>, level: String) {
        val current = _studentProfile.value
        val updatedTopics = current.topics.toMutableMap()
        selectedKeys.forEach { key ->
            updatedTopics[key] = maxOf(updatedTopics[key] ?: 0f, 3f)
        }
        val updated = current.copy(
            topics = updatedTopics,
            level = level,
            done = true
        )
        _studentProfile.value = updated
        repository.saveStudentProfile(updated)
    }

    fun skipOnboarding() {
        val updated = _studentProfile.value.copy(done = true)
        _studentProfile.value = updated
        repository.saveStudentProfile(updated)
    }

    fun addCustomTopic(label: String): String {
        val clean = label.replace(Regex("[^\\p{L}\\p{N} &\\-+.]"), "").trim().take(30)
        if (clean.isEmpty()) return ""
        val (updated, key) = TopicDetector.resolveOrAddTopic(_studentProfile.value, clean)
        _studentProfile.value = updated
        repository.saveStudentProfile(updated)
        return key
    }

    fun resetInterests() {
        val updated = _studentProfile.value.copy(done = false)
        _studentProfile.value = updated
        repository.saveStudentProfile(updated)
        _currentDestination.value = AppDestination.CHAT
        startNewChat()
    }

    fun startNewChat() {
        stopGeneration()
        userManuallyOpenedConversation = true
        _activeConversationId.value = null
        repository.saveLastActiveConversationId(null)
        _chatTopic.value = ""
        _liveStatus.value = LiveAiStatus(StatusKind.IDLE, MikuStrings.newChatStatus(_language.value))
        _currentDestination.value = AppDestination.CHAT
    }

    fun openConversation(conversationId: String) {
        stopGeneration()
        userManuallyOpenedConversation = true
        _activeConversationId.value = conversationId
        repository.saveLastActiveConversationId(conversationId)
        conversations.value.firstOrNull { it.id == conversationId }?.let { conv ->
            _chatTopic.value = conv.topic
            if (personas.value.any { it.id == conv.personaId }) {
                if (MikuDefaults.requiresMikuAuth(conv.personaId) && !isSignedInWithMiku) {
                    _activePersonaId.value = MikuDefaults.CORE_PERSONA_ID
                    repository.saveActivePersonaId(MikuDefaults.CORE_PERSONA_ID)
                } else {
                    selectPersona(conv.personaId)
                }
            }
        }
        _currentDestination.value = AppDestination.CHAT
    }

    private suspend fun reloadWorkspaceFromStorage() {
        appContext?.let { ctx ->
            val loaded = withContext(Dispatchers.IO) {
                MikuAgentWorkspace.loadWorkspaceFilesFromAppPrivate(ctx)
            }
            _workspaceFiles.value = loaded
        }
        _workspaceDependencies.value = repository.loadWorkspaceDependencies()
    }

    private fun startStatusTimers(startMs: Long) {
        stopStatusTimers()
        timerJob = viewModelScope.launch {
            while (true) {
                val secs = (System.currentTimeMillis() - startMs) / 1000.0
                val formatted = String.format(Locale.US, "%.1fs", secs)
                val current = _liveStatus.value
                val nextPct = if (_streamingMessage.value?.content.isNullOrBlank()) {
                    val ramped = (6 + (secs * 3.0).toInt()).coerceIn(6, 28)
                    maxOf(current.progressPercent ?: 6, ramped)
                } else {
                    current.progressPercent
                }
                _liveStatus.value = current.copy(
                    elapsedText = formatted,
                    progressPercent = nextPct
                )
                delay(120L)
            }
        }
        slowJob = viewModelScope.launch {
            delay(9_000L)
            if (_isGenerating.value && _streamingMessage.value?.content.isNullOrBlank()) {
                _liveStatus.value = _liveStatus.value.copy(
                    message = MikuStrings.slow(_language.value),
                    stageLabel = "Thinking deeply…"
                )
            }
        }
        almostJob = viewModelScope.launch {
            delay(22_000L)
            if (_isGenerating.value && _streamingMessage.value?.content.isNullOrBlank()) {
                _liveStatus.value = _liveStatus.value.copy(
                    message = MikuStrings.almost(_language.value),
                    stageLabel = "Still preparing output…"
                )
            }
        }
    }

    private fun stopStatusTimers() {
        timerJob?.cancel()
        slowJob?.cancel()
        almostJob?.cancel()
        timerJob = null
        slowJob = null
        almostJob = null
    }

    fun sendMessage(
        rawText: String,
        imageUris: List<String> = emptyList(),
        personaOverrideId: String? = null
    ) {
        val trimmed = rawText.trim().take(MikuAiConfig.MAX_INPUT_CHARS)
        if (trimmed.isEmpty() && imageUris.isEmpty()) return
        if (_isGenerating.value) return

        if (!requireChatSignIn()) {
            return
        }

        if (personaOverrideId != null) {
            if (MikuDefaults.requiresMikuAuth(personaOverrideId) && !isSignedInWithMiku) {
                pendingUnlockMikuPro = true
                _showMikuProGate.value = true
                return
            }
            selectPersona(personaOverrideId)
        }
        val lang = _language.value
        val persona = activePersona()
        val promptToSend = trimmed.ifBlank { MikuStrings.attImagePrompt(lang) }

        val safetyCheck = AiSecurity.checkMessageSafety(promptToSend)
        if (!safetyCheck.isAllowed) {
            postChatPolicyNotice(
                promptToSend = promptToSend,
                imageUris = imageUris,
                persona = persona,
                noticeText = AiSecurity.SAFETY_BLOCK_MESSAGE,
                skipSavingUserMessage = false,
                isRateLimit = false
            )
            return
        }

        val rateLimit = sessionRateLimiter.tryAcquire()
        if (!rateLimit.allowed) {
            postChatPolicyNotice(
                promptToSend = promptToSend,
                imageUris = imageUris,
                persona = persona,
                noticeText = "Rate limit reached (max ${MikuAiConfig.MAX_REQUESTS_PER_MINUTE} messages per minute per session). Please wait ${rateLimit.retryAfterSeconds}s before sending another message.",
                skipSavingUserMessage = false,
                isRateLimit = true
            )
            return
        }

        lastAttemptedPrompt = promptToSend
        lastAttemptedImages = imageUris

        val updatedProfile = TopicDetector.learnFromText(_studentProfile.value, promptToSend, 2f)
            .copy(done = true)
        _studentProfile.value = updatedProfile
        repository.saveStudentProfile(updatedProfile)

        val detected = TopicDetector.detectTopic(promptToSend)
        if (detected != null && _chatTopic.value.isBlank()) {
            _chatTopic.value = detected
        }

        launchChatGeneration(
            promptToSend = promptToSend,
            imageUris = imageUris,
            persona = persona,
            lang = lang,
            detectedTopic = detected,
            skipSavingUserMessage = false,
            historyOverride = null
        )
    }

    private fun postChatPolicyNotice(
        promptToSend: String,
        imageUris: List<String>,
        persona: AiPersona,
        noticeText: String,
        skipSavingUserMessage: Boolean,
        isRateLimit: Boolean
    ) {
        val mode = _responseMode.value
        viewModelScope.launch {
            val convId = _activeConversationId.value ?: run {
                val title = if (isRateLimit) promptToSend.take(44) else "Safety Notice"
                val created = repository.createConversation(
                    title = title,
                    personaId = persona.id,
                    topic = _chatTopic.value
                )
                _activeConversationId.value = created.id
                repository.saveLastActiveConversationId(created.id)
                created.id
            }
            if (!skipSavingUserMessage) {
                repository.saveMessage(
                    ChatMessage(
                        conversationId = convId,
                        role = MessageRole.USER,
                        content = promptToSend,
                        imageUris = imageUris,
                        personaName = persona.name,
                        modeLabel = mode.label
                    )
                )
            }
            repository.saveMessage(
                ChatMessage(
                    conversationId = convId,
                    role = MessageRole.ASSISTANT,
                    content = noticeText,
                    isError = isRateLimit,
                    personaName = persona.name,
                    modeLabel = if (isRateLimit) "Rate Limit" else "Safety Filter"
                )
            )
            _liveStatus.value = LiveAiStatus(
                kind = StatusKind.ERROR,
                message = if (isRateLimit) "Rate limit reached" else "Blocked by safety filter",
                elapsedText = "",
                showProgress = false
            )
        }
    }

    private fun launchChatGeneration(
        promptToSend: String,
        imageUris: List<String>,
        persona: AiPersona,
        lang: AppLanguage,
        detectedTopic: String?,
        skipSavingUserMessage: Boolean,
        historyOverride: List<ChatMessage>?
    ) {
        val mode = _responseMode.value
        val startMs = System.currentTimeMillis()
        _isGenerating.value = true
        val looksMediaPrompt = listOf("video", "animation", "image", "draw", "svg", "render", "mp4", "png", "logo", "poster")
            .any { it in promptToSend.lowercase() }
        _liveStatus.value = LiveAiStatus(
            kind = StatusKind.BUSY,
            message = if (looksMediaPrompt) "Thinking & planning scene…" else MikuStrings.working(lang),
            elapsedText = "0.0s",
            showProgress = true,
            progressPercent = 6,
            stageLabel = if (looksMediaPrompt) "Thinking & planning scene…" else "Thinking…"
        )
        startStatusTimers(startMs)

        streamJob = viewModelScope.launch {
            var collectedSources: List<SourceLink> = emptyList()
            var latestRaw = ""
            var convId = ""
            try {
                convId = _activeConversationId.value ?: run {
                    val title = promptToSend.take(44)
                    val created = repository.createConversation(
                        title = title,
                        personaId = persona.id,
                        topic = _chatTopic.value
                    )
                    _activeConversationId.value = created.id
                    repository.saveLastActiveConversationId(created.id)
                    created.id
                }

                val historySnapshot = historyOverride ?: activeMessages.value
                if (!skipSavingUserMessage) {
                    val userMsg = ChatMessage(
                        conversationId = convId,
                        role = MessageRole.USER,
                        content = promptToSend,
                        imageUris = imageUris,
                        personaName = persona.name,
                        modeLabel = mode.label
                    )
                    repository.saveMessage(userMsg)
                }

                val draftAssistant = ChatMessage(
                    conversationId = convId,
                    role = MessageRole.ASSISTANT,
                    content = "",
                    personaName = persona.name,
                    modeLabel = mode.label,
                    isSampleOutput = !isLiveAiEnabled,
                    isStreaming = true
                )
                _streamingMessage.value = draftAssistant

                val activeProj = activeProject.value
                val globalEnabledSkills = skills.value.filter { it.isEnabled }
                val projSkillIds = activeProj?.installedSkillIds.orEmpty()
                val effectiveSkills = if (projSkillIds.isNotEmpty()) {
                    skills.value.filter { it.id in projSkillIds || it.isEnabled }
                } else {
                    globalEnabledSkills
                }

                val wsContext = MikuAgentWorkspace.formatWorkspaceSnapshot(
                    files = _workspaceFiles.value,
                    dependencies = _workspaceDependencies.value,
                    hasConnectedFolder = _connectedFolderUri.value != null
                )
                val projInstructions = activeProj?.customInstructions.orEmpty()
                val fullContext = buildString {
                    if (projInstructions.isNotBlank()) {
                        append("Active Project (${activeProj?.title}) Custom AI Instructions:\n$projInstructions\n\n")
                    }
                    append(wsContext)
                }

                repository.streamChatReply(
                    prompt = promptToSend,
                    history = historySnapshot,
                    persona = persona,
                    mode = mode,
                    language = lang,
                    profile = _studentProfile.value,
                    imageUris = imageUris,
                    webSearchMode = _webSearchMode.value,
                    activeSkills = effectiveSkills,
                    codingMode = _codingMode.value,
                    workspaceContext = fullContext
                ).collect { event ->
                    when (event) {
                        is AiStreamEvent.Activity -> {
                            val actLower = event.message.lowercase()
                            val pct = when {
                                "search" in actLower || "web" in actLower -> 20
                                "read" in actLower || "fetch" in actLower -> 26
                                "writ" in actLower || "generat" in actLower -> 36
                                else -> maxOf(_liveStatus.value.progressPercent ?: 10, 14)
                            }
                            _liveStatus.value = _liveStatus.value.copy(
                                kind = StatusKind.BUSY,
                                message = event.message,
                                stageLabel = event.message,
                                progressPercent = pct,
                                showProgress = true
                            )
                        }

                        is AiStreamEvent.SourcesFound -> {
                            collectedSources = event.sources
                            _streamingMessage.value = _streamingMessage.value?.copy(
                                sources = collectedSources
                            )
                            _liveStatus.value = _liveStatus.value.copy(
                                stageLabel = "Sources ready · generating…",
                                progressPercent = maxOf(_liveStatus.value.progressPercent ?: 24, 28)
                            )
                        }

                        is AiStreamEvent.Token -> {
                            slowJob?.cancel()
                            almostJob?.cancel()
                            latestRaw = event.fullText
                            val len = latestRaw.length
                            val lowerRaw = latestRaw.lowercase()
                            val stage = when {
                                "```miku-action" in lowerRaw && "install_dependencies" in lowerRaw ->
                                    "Preparing project dependencies…"
                                "```miku-action" in lowerRaw && "create_file" in lowerRaw ->
                                    "Creating modular RAM files…"
                                "```miku-previews" in lowerRaw ->
                                    "Generating preview images…"
                                "```python" in lowerRaw && "make_frame" in lowerRaw ->
                                    "Generating Python video engine code…"
                                "```html" in lowerRaw || "```javascript" in lowerRaw || "```js" in lowerRaw ->
                                    "Generating HTML5/JS video scene…"
                                "<svg" in lowerRaw ->
                                    "Generating visual scene…"
                                len < 140 -> "Thinking & drafting…"
                                else -> "Generating…"
                            }
                            val pct = (30 + (len / 28)).coerceIn(30, 94)
                            _liveStatus.value = _liveStatus.value.copy(
                                kind = StatusKind.BUSY,
                                message = stage,
                                stageLabel = stage,
                                progressPercent = maxOf(_liveStatus.value.progressPercent ?: 30, pct),
                                showProgress = true
                            )
                            _streamingMessage.value = draftAssistant.copy(
                                content = TopicDetector.sanitizeStreaming(latestRaw),
                                sources = collectedSources
                            )
                        }

                        is AiStreamEvent.Done -> {
                            _liveStatus.value = _liveStatus.value.copy(
                                stageLabel = "Finalizing & saving…",
                                progressPercent = 98
                            )
                        }
                    }
                }

                val meta = TopicDetector.parseReplyMeta(latestRaw)
                val finalTopic = if (meta.topicLabel.isNotBlank()) {
                    val (profAfterTopic, key) = TopicDetector.resolveOrAddTopic(_studentProfile.value, meta.topicLabel)
                    _studentProfile.value = profAfterTopic
                    repository.saveStudentProfile(profAfterTopic)
                    key
                } else {
                    _chatTopic.value.ifBlank { detectedTopic.orEmpty() }
                }

                if (finalTopic.isNotBlank()) {
                    _chatTopic.value = finalTopic
                    repository.updateConversationTopic(convId, finalTopic)
                }

                if (meta.cleanText.isNotBlank()) {
                    repository.saveMessage(
                        draftAssistant.copy(
                            content = meta.cleanText,
                            sources = collectedSources,
                            topic = finalTopic,
                            followUps = meta.nextSuggestions,
                            isStreaming = false,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    processFinishedMessageAutomation(meta.cleanText)
                    consumeGuestAiUseIfNeeded()
                    markDriveBackupDirty()
                }

                stopStatusTimers()
                val elapsedSec = String.format(Locale.US, "%.1f", (System.currentTimeMillis() - startMs) / 1000.0)
                _liveStatus.value = LiveAiStatus(
                    kind = StatusKind.IDLE,
                    message = MikuStrings.done(lang, elapsedSec, collectedSources.size),
                    elapsedText = "",
                    showProgress = false
                )
            } catch (e: CancellationException) {
                stopStatusTimers()
                val partial = _streamingMessage.value
                if (partial != null && partial.content.isNotBlank() && convId.isNotBlank()) {
                    repository.saveMessage(
                        partial.copy(
                            content = partial.content.trim(),
                            sources = collectedSources,
                            isStreaming = false,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    consumeGuestAiUseIfNeeded()
                    markDriveBackupDirty()
                }
                _liveStatus.value = LiveAiStatus(
                    kind = StatusKind.IDLE,
                    message = MikuStrings.stopped(lang),
                    elapsedText = "",
                    showProgress = false
                )
                throw e
            } catch (e: Exception) {
                stopStatusTimers()
                val isSafetyViolation = e is AiSecurity.SafetyPolicyViolationException
                val isAuthExpired = e is AiSecurity.UnauthorizedException || e is AiSecurity.AuthRequiredException
                val isForbidden = e is AiSecurity.ForbiddenException
                val msgText = when {
                    isSafetyViolation -> AiSecurity.SAFETY_BLOCK_MESSAGE
                    isAuthExpired -> AiSecurity.sanitizeErrorForUi(
                        e,
                        "Your session has expired. Please sign in again."
                    )
                    isForbidden -> AiSecurity.sanitizeErrorForUi(
                        e,
                        "Access denied. Your account cannot send messages right now."
                    )
                    else -> AiSecurity.sanitizeErrorForUi(e, "Request failed.")
                }
                if (isAuthExpired) {
                    handleSessionExpired(msgText)
                }
                if (convId.isNotBlank()) {
                    repository.saveMessage(
                        ChatMessage(
                            conversationId = convId,
                            role = MessageRole.ASSISTANT,
                            content = msgText,
                            isError = !isSafetyViolation,
                            personaName = persona.name,
                            modeLabel = when {
                                isSafetyViolation -> "Safety Filter"
                                isAuthExpired -> "Sign in required"
                                isForbidden -> "Account Notice"
                                else -> mode.label
                            }
                        )
                    )
                } else {
                    _statusToast.value = msgText
                }
                _liveStatus.value = LiveAiStatus(
                    kind = StatusKind.ERROR,
                    message = when {
                        isSafetyViolation -> "Blocked by safety filter"
                        isAuthExpired -> "Sign in required"
                        isForbidden -> "Account restricted"
                        else -> MikuStrings.errorStatus(lang)
                    },
                    elapsedText = "",
                    showProgress = false
                )
            } finally {
                _streamingMessage.value = null
                _isGenerating.value = false
            }
        }
    }

    fun stopGeneration() {
        streamJob?.cancel()
        streamJob = null
        stopStatusTimers()
        _isGenerating.value = false
        _streamingMessage.value = null
    }

    fun regenerateLastReply() {
        if (_isGenerating.value) return
        if (!requireChatSignIn()) {
            return
        }
        val messages = activeMessages.value
        val userIdx = messages.indexOfLast { it.role == MessageRole.USER }
        if (userIdx < 0) return
        val lastUser = messages[userIdx]
        val persona = activePersona()
        if (!AiSecurity.checkMessageSafety(lastUser.content).isAllowed) {
            postChatPolicyNotice(
                promptToSend = lastUser.content,
                imageUris = lastUser.imageUris,
                persona = persona,
                noticeText = AiSecurity.SAFETY_BLOCK_MESSAGE,
                skipSavingUserMessage = true,
                isRateLimit = false
            )
            return
        }
        val rateLimit = sessionRateLimiter.tryAcquire()
        if (!rateLimit.allowed) {
            postChatPolicyNotice(
                promptToSend = lastUser.content,
                imageUris = lastUser.imageUris,
                persona = persona,
                noticeText = "Rate limit reached (max ${MikuAiConfig.MAX_REQUESTS_PER_MINUTE} messages per minute per session). Please wait ${rateLimit.retryAfterSeconds}s before trying again.",
                skipSavingUserMessage = true,
                isRateLimit = true
            )
            return
        }
        val historyBefore = messages.subList(0, userIdx).toList()
        val trailingToDelete = messages.drop(userIdx + 1)
        viewModelScope.launch {
            trailingToDelete.forEach { repository.deleteMessage(it.id) }
            launchChatGeneration(
                promptToSend = lastUser.content,
                imageUris = lastUser.imageUris,
                persona = persona,
                lang = _language.value,
                detectedTopic = TopicDetector.detectTopic(lastUser.content),
                skipSavingUserMessage = true,
                historyOverride = historyBefore
            )
        }
    }

    fun retryErrorMessage(errorMessage: ChatMessage) {
        if (_isGenerating.value) return
        if (!requireChatSignIn()) {
            return
        }
        val messages = activeMessages.value
        val errIdx = messages.indexOfFirst { it.id == errorMessage.id }
        val userIdx = if (errIdx >= 0) {
            (errIdx - 1 downTo 0).firstOrNull { messages[it].role == MessageRole.USER } ?: -1
        } else {
            messages.indexOfLast { it.role == MessageRole.USER }
        }
        viewModelScope.launch {
            repository.deleteMessage(errorMessage.id)
            if (userIdx >= 0) {
                val userMsg = messages[userIdx]
                val persona = activePersona()
                if (!AiSecurity.checkMessageSafety(userMsg.content).isAllowed) {
                    postChatPolicyNotice(
                        promptToSend = userMsg.content,
                        imageUris = userMsg.imageUris,
                        persona = persona,
                        noticeText = AiSecurity.SAFETY_BLOCK_MESSAGE,
                        skipSavingUserMessage = true,
                        isRateLimit = false
                    )
                    return@launch
                }
                val rateLimit = sessionRateLimiter.tryAcquire()
                if (!rateLimit.allowed) {
                    postChatPolicyNotice(
                        promptToSend = userMsg.content,
                        imageUris = userMsg.imageUris,
                        persona = persona,
                        noticeText = "Rate limit reached (max ${MikuAiConfig.MAX_REQUESTS_PER_MINUTE} messages per minute per session). Please wait ${rateLimit.retryAfterSeconds}s before trying again.",
                        skipSavingUserMessage = true,
                        isRateLimit = true
                    )
                    return@launch
                }
                val historyBefore = messages.subList(0, userIdx).toList()
                launchChatGeneration(
                    promptToSend = userMsg.content,
                    imageUris = userMsg.imageUris,
                    persona = persona,
                    lang = _language.value,
                    detectedTopic = TopicDetector.detectTopic(userMsg.content),
                    skipSavingUserMessage = true,
                    historyOverride = historyBefore
                )
            } else if (lastAttemptedPrompt.isNotBlank() || lastAttemptedImages.isNotEmpty()) {
                sendMessage(rawText = lastAttemptedPrompt, imageUris = lastAttemptedImages)
            }
        }
    }

    fun updateMessageContent(messageId: String, content: String) {
        viewModelScope.launch {
            repository.updateMessageContent(messageId, content)
        }
    }

    fun setMessageFeedback(messageId: String, currentFeedback: String, clickedValue: String) {
        val next = if (currentFeedback == clickedValue) "" else clickedValue
        viewModelScope.launch {
            repository.updateMessageFeedback(messageId, next)
        }
    }

    fun togglePinConversation(conversationId: String, currentPinned: Boolean) {
        viewModelScope.launch {
            repository.setConversationPinned(conversationId, !currentPinned)
            markDriveBackupDirty()
        }
    }

    fun renameConversation(conversationId: String, title: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.renameConversation(conversationId, title)
            markDriveBackupDirty()
            _statusToast.value = "Renamed conversation"
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == conversationId) {
                _activeConversationId.value = null
                repository.saveLastActiveConversationId(null)
                _chatTopic.value = ""
            }
            repository.deleteConversation(conversationId)
            markDriveBackupDirty()
            _statusToast.value = "Conversation deleted"
        }
    }

    // Studio
    fun openStudioTemplate(template: StudioTemplate) {
        _activeStudioTemplate.value = template
        _studioRunnerState.value = StudioRunnerState.Idle
    }

    fun closeStudioTemplate() {
        _activeStudioTemplate.value = null
        _studioRunnerState.value = StudioRunnerState.Idle
    }

    fun runStudioTemplate(input: String, option: String) {
        val template = _activeStudioTemplate.value ?: return
        if (!requireChatSignIn()) {
            _studioRunnerState.value = StudioRunnerState.Error("Please sign in to use Miku AI Studio.")
            return
        }
        if (input.isBlank()) {
            _studioRunnerState.value = StudioRunnerState.Error("Please enter a prompt or snippet first.")
            return
        }
        val trimmedInput = input.trim()
        if (!AiSecurity.checkMessageSafety(trimmedInput).isAllowed) {
            _studioRunnerState.value = StudioRunnerState.Error(AiSecurity.SAFETY_BLOCK_MESSAGE)
            return
        }
        val rateLimit = sessionRateLimiter.tryAcquire()
        if (!rateLimit.allowed) {
            _studioRunnerState.value = StudioRunnerState.Error(
                "Rate limit reached (max ${MikuAiConfig.MAX_REQUESTS_PER_MINUTE} messages per minute). Please wait ${rateLimit.retryAfterSeconds}s."
            )
            return
        }
        viewModelScope.launch {
            _studioRunnerState.value = StudioRunnerState.Generating
            try {
                val activeProj = activeProject.value
                val globalEnabledSkills = skills.value.filter { it.isEnabled }
                val projSkillIds = activeProj?.installedSkillIds.orEmpty()
                val effectiveSkills = if (projSkillIds.isNotEmpty()) {
                    skills.value.filter { it.id in projSkillIds || it.isEnabled }
                } else {
                    globalEnabledSkills
                }

                val result = repository.runStudioTool(
                    template = template,
                    input = trimmedInput,
                    option = option,
                    persona = activePersona(),
                    language = _language.value,
                    activeSkills = effectiveSkills
                )
                consumeGuestAiUseIfNeeded()
                _studioRunnerState.value = StudioRunnerState.Ready(
                    output = result,
                    input = trimmedInput,
                    option = option
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiSecurity.UnauthorizedException) {
                val msg = AiSecurity.sanitizeErrorForUi(e, "Your session has expired. Please sign in again.")
                handleSessionExpired(msg)
                _studioRunnerState.value = StudioRunnerState.Error(msg)
            } catch (e: AiSecurity.AuthRequiredException) {
                val msg = AiSecurity.sanitizeErrorForUi(e, "Please sign in to chat with Miku AI.")
                handleSessionExpired(msg)
                _studioRunnerState.value = StudioRunnerState.Error(msg)
            } catch (e: AiSecurity.ForbiddenException) {
                _studioRunnerState.value = StudioRunnerState.Error(
                    AiSecurity.sanitizeErrorForUi(e, "Access denied. Your account cannot send messages right now.")
                )
            } catch (e: Exception) {
                _studioRunnerState.value = StudioRunnerState.Error(
                    AiSecurity.sanitizeErrorForUi(e, "Failed to generate Studio output.")
                )
            }
        }
    }

    fun saveStudioResultToLibrary(template: StudioTemplate, input: String, option: String, outputText: String) {
        viewModelScope.launch {
            repository.saveStudioOutput(
                StudioOutput(
                    templateId = template.id,
                    templateTitle = template.title,
                    category = template.category.label,
                    inputSummary = input.trim().take(120),
                    optionSelected = option,
                    outputText = outputText,
                    isSampleOutput = !isLiveAiEnabled
                )
            )
            markDriveBackupDirty()
            _statusToast.value = "Saved to Library"
        }
    }

    fun continueStudioResultInChat(template: StudioTemplate, input: String, outputText: String) {
        viewModelScope.launch {
            val persona = activePersona()
            val conv = repository.createConversation(
                title = template.title,
                personaId = persona.id
            )
            repository.saveMessage(
                ChatMessage(
                    conversationId = conv.id,
                    role = MessageRole.USER,
                    content = "[${template.title}] $input",
                    personaName = persona.name,
                    modeLabel = _responseMode.value.label
                )
            )
            repository.saveMessage(
                ChatMessage(
                    conversationId = conv.id,
                    role = MessageRole.ASSISTANT,
                    content = outputText,
                    personaName = persona.name,
                    modeLabel = _responseMode.value.label,
                    isSampleOutput = !isLiveAiEnabled
                )
            )
            markDriveBackupDirty()
            _activeConversationId.value = conv.id
            repository.saveLastActiveConversationId(conv.id)
            closeStudioTemplate()
            _currentDestination.value = AppDestination.CHAT
        }
    }

    fun togglePinStudioOutput(id: String, currentPinned: Boolean) {
        viewModelScope.launch {
            repository.setStudioOutputPinned(id, !currentPinned)
            markDriveBackupDirty()
        }
    }

    fun deleteStudioOutput(id: String) {
        viewModelScope.launch {
            repository.deleteStudioOutput(id)
            markDriveBackupDirty()
            _statusToast.value = "Studio output deleted"
        }
    }

    // Personas
    fun savePersona(persona: AiPersona) {
        viewModelScope.launch {
            repository.savePersona(persona)
            selectPersona(persona.id)
            _statusToast.value = "Persona saved"
        }
    }

    fun deleteCustomPersona(personaId: String) {
        viewModelScope.launch {
            repository.deleteCustomPersona(personaId)
            if (_activePersonaId.value == personaId) {
                selectPersona(MikuDefaults.CORE_PERSONA_ID)
            }
            _statusToast.value = "Persona removed"
        }
    }

    // Skill Files (SKILL.md creation, import, export, toggle, AI drafting)
    fun saveSkill(skill: SkillFile) {
        val cleanName = skill.name.trim()
        val cleanInstructions = skill.instructions.trim()
        if (cleanName.isBlank() || cleanInstructions.isBlank()) return
        viewModelScope.launch {
            repository.saveSkill(
                skill.copy(
                    name = cleanName.take(64),
                    description = skill.description.trim().take(180),
                    instructions = cleanInstructions,
                    updatedAt = System.currentTimeMillis()
                )
            )
            markDriveBackupDirty()
            _statusToast.value = "Skill saved: $cleanName"
        }
    }

    fun saveSkillFromChat(name: String, description: String, instructions: String) {
        saveSkill(
            SkillFile(
                name = name,
                description = description,
                instructions = instructions,
                isEnabled = true,
                isBuiltIn = false
            )
        )
    }

    fun toggleSkillEnabled(skillId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setSkillEnabled(skillId, enabled)
            markDriveBackupDirty()
        }
    }

    fun deleteSkill(skillId: String) {
        viewModelScope.launch {
            repository.deleteSkill(skillId)
            markDriveBackupDirty()
            _statusToast.value = "Skill removed"
        }
    }

    fun suggestedSkillFileName(skillName: String): String =
        SkillFileCodec.suggestedFileName(skillName)

    fun importSkillFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val (fileName, rawText) = withContext(Dispatchers.IO) {
                    val maxBytes = 2 * 1024 * 1024 // 2 MB cap for skill files
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Could not open the selected skill file.")
                    val text = input.use { stream ->
                        val buffer = ByteArrayOutputStream()
                        val chunk = ByteArray(8 * 1024)
                        var total = 0
                        while (true) {
                            val read = stream.read(chunk)
                            if (read < 0) break
                            total += read
                            if (total > maxBytes) {
                                throw IllegalArgumentException("Skill file is too large (max 2 MB).")
                            }
                            buffer.write(chunk, 0, read)
                        }
                        buffer.toString("UTF-8")
                    }
                    resolveUriDisplayName(context, uri) to text
                }
                val draft = SkillFileCodec.parseImportedText(rawText, fileName)
                val imported = SkillFile(
                    name = draft.name,
                    description = draft.description,
                    instructions = draft.instructions,
                    isEnabled = true,
                    isBuiltIn = false
                )
                repository.saveSkill(imported)
                markDriveBackupDirty()
                _statusToast.value = "Imported & enabled skill: ${imported.name}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusToast.value = e.localizedMessage ?: "Could not import skill file."
            }
        }
    }

    fun exportSkillToUri(context: Context, skill: SkillFile, uri: Uri) {
        viewModelScope.launch {
            try {
                val markdown = SkillFileCodec.toSkillMarkdown(skill)
                val fileName = withContext(Dispatchers.IO) {
                    val outStream = runCatching {
                        context.contentResolver.openOutputStream(uri, "wt")
                    }.getOrNull() ?: context.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Could not open file for writing.")
                    outStream.use { stream ->
                        stream.write(markdown.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    }
                    resolveUriDisplayName(context, uri)
                }
                _statusToast.value = "Exported skill to $fileName"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusToast.value = e.localizedMessage ?: "Could not export skill file."
            }
        }
    }

    fun generateSkillDraftWithAi(goal: String) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isBlank() || _skillCreatorState.value.isGeneratingDraft) return
        if (!requireChatSignIn()) {
            _skillCreatorState.value = SkillCreatorUiState(
                isGeneratingDraft = false,
                errorMessage = "Please sign in with your Miku Account or Google to chat with Miku AI."
            )
            return
        }
        if (!AiSecurity.checkMessageSafety(cleanGoal).isAllowed) {
            _skillCreatorState.value = SkillCreatorUiState(
                isGeneratingDraft = false,
                errorMessage = AiSecurity.SAFETY_BLOCK_MESSAGE
            )
            return
        }
        val rateLimit = sessionRateLimiter.tryAcquire()
        if (!rateLimit.allowed) {
            _skillCreatorState.value = SkillCreatorUiState(
                isGeneratingDraft = false,
                errorMessage = "Rate limit reached (max ${MikuAiConfig.MAX_REQUESTS_PER_MINUTE} messages per minute). Please wait ${rateLimit.retryAfterSeconds}s."
            )
            return
        }
        viewModelScope.launch {
            _skillCreatorState.value = SkillCreatorUiState(isGeneratingDraft = true)
            try {
                val draft = repository.generateSkillDraft(
                    goal = cleanGoal,
                    persona = activePersona(),
                    language = _language.value
                )
                consumeGuestAiUseIfNeeded()
                _skillCreatorState.value = SkillCreatorUiState(
                    isGeneratingDraft = false,
                    generatedDraft = draft
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiSecurity.UnauthorizedException) {
                val msg = AiSecurity.sanitizeErrorForUi(e, "Your session has expired. Please sign in again.")
                handleSessionExpired(msg)
                _skillCreatorState.value = SkillCreatorUiState(
                    isGeneratingDraft = false,
                    errorMessage = msg
                )
            } catch (e: AiSecurity.AuthRequiredException) {
                val msg = AiSecurity.sanitizeErrorForUi(e, "Please sign in to chat with Miku AI.")
                handleSessionExpired(msg)
                _skillCreatorState.value = SkillCreatorUiState(
                    isGeneratingDraft = false,
                    errorMessage = msg
                )
            } catch (e: AiSecurity.ForbiddenException) {
                _skillCreatorState.value = SkillCreatorUiState(
                    isGeneratingDraft = false,
                    errorMessage = AiSecurity.sanitizeErrorForUi(
                        e,
                        "Access denied. Your account cannot send messages right now."
                    )
                )
            } catch (e: Exception) {
                _skillCreatorState.value = SkillCreatorUiState(
                    isGeneratingDraft = false,
                    errorMessage = AiSecurity.sanitizeErrorForUi(e, "Failed to generate skill draft.")
                )
            }
        }
    }

    fun consumeGeneratedSkillDraft() {
        _skillCreatorState.value = _skillCreatorState.value.copy(generatedDraft = null)
    }

    fun dismissSkillDraftError() {
        _skillCreatorState.value = _skillCreatorState.value.copy(errorMessage = null)
    }

    fun clearAllLocalHistory() {
        viewModelScope.launch {
            stopGeneration()
            _activeConversationId.value = null
            repository.saveLastActiveConversationId(null)
            _chatTopic.value = ""
            repository.clearAllLocalHistory()
            _statusToast.value = "Local history cleared"
        }
    }

    fun showToast(message: String) {
        _statusToast.value = message
    }

    fun consumeToast() {
        _statusToast.value = null
    }

    override fun onCleared() {
        autoBackupJob?.cancel()
        autoBackupJob = null
        driveAccessSession = null
        pendingDriveAction = null
        updateClient.release()
        stopStatusTimers()
        super.onCleared()
    }
}

class MikuViewModelFactory(
    private val repository: MikuRepository,
    private val authStore: AuthStore,
    private val mikuAuthClient: MikuAuthClient,
    private val googleAuthClient: GoogleAuthClient,
    private val driveBackupClient: GoogleDriveBackupClient,
    private val updateClient: AppUpdateClient,
    private val appContext: Context? = null,
    private val adBannerClient: AdBannerClient = AdBannerClient()
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MikuViewModel::class.java)) {
            return MikuViewModel(
                repository = repository,
                authStore = authStore,
                mikuAuthClient = mikuAuthClient,
                googleAuthClient = googleAuthClient,
                driveBackupClient = driveBackupClient,
                updateClient = updateClient,
                appContext = appContext,
                adBannerClient = adBannerClient
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
