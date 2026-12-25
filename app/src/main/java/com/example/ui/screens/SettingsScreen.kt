package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Interests
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.auth.AuthAccount
import com.example.data.auth.AuthProvider
import com.example.data.update.AppUpdateInfo
import com.example.data.update.UpdateCheckResult
import com.example.data.model.AiPersona
import com.example.data.model.AppLanguage
import com.example.data.model.DriveAutoBackupInterval
import com.example.data.model.GuestAiQuota
import com.example.data.model.MikuDefaults
import com.example.data.ai.MikuAiConfig
import com.example.data.auth.CustomTabHelper
import com.example.data.model.ProjectItem
import com.example.ui.components.MikuProBadge
import com.example.data.model.ResponseMode
import com.example.data.model.SkillFile
import com.example.data.model.StudentProfile
import com.example.data.model.ThemeMode
import com.example.ui.components.AccountCard
import com.example.ui.components.ProjectManagerSheet
import com.example.ui.components.SkillFilesSheet
import com.example.ui.state.BackgroundUiState
import com.example.ui.state.DriveBackupUiState
import com.example.ui.state.LocalFileBackupUiState
import com.example.ui.state.SkillCreatorUiState
import com.example.ui.strings.MikuStrings
import com.example.ui.components.AccentDot
import com.example.ui.components.SectionHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PERSONA_ACCENTS = listOf(
    0xFF39C5BB,
    0xFF38BDF8,
    0xFFF472B6,
    0xFF34D399,
    0xFFA78BFA,
    0xFFFBBF24
)

@Composable
fun SettingsScreen(
    personas: List<AiPersona>,
    activePersonaId: String,
    language: AppLanguage,
    studentProfile: StudentProfile,
    authAccount: AuthAccount?,
    isAuthBusy: Boolean,
    authError: String?,
    appVersionLabel: String,
    updateState: UpdateCheckResult,
    availableUpdate: AppUpdateInfo?,
    updateFeedUrl: String,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onSaveUpdateFeedUrl: (String) -> Boolean,
    themeMode: ThemeMode,
    responseMode: ResponseMode,
    isLiveAiEnabled: Boolean,
    activeModelName: String,
    isWebSearchConfigured: Boolean,
    webSearchProviderLabel: String,
    onStartMikuAuth: (Context) -> Unit,
    onSignInGoogle: (Context) -> Unit,
    onSignOut: (Context) -> Unit,
    onDismissAuthError: () -> Unit,
    onSelectPersona: (String) -> Unit,
    onSavePersona: (AiPersona) -> Unit,
    onDeletePersona: (String) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onResponseModeChange: (ResponseMode) -> Unit,
    onResetInterests: () -> Unit,
    onClearAllHistory: () -> Unit,
    driveBackupState: DriveBackupUiState = DriveBackupUiState(),
    onBackUpToDrive: (Context) -> Unit = {},
    onRestoreFromDrive: (Context) -> Unit = {},
    onToggleDriveAutoBackup: (Context, Boolean) -> Unit = { _, _ -> },
    onSelectDriveAutoBackupInterval: (DriveAutoBackupInterval) -> Unit = {},
    onReconnectDrive: (Context) -> Unit = {},
    onDismissDriveError: () -> Unit = {},
    localFileBackupState: LocalFileBackupUiState = LocalFileBackupUiState(),
    suggestedBackupFileName: () -> String = { "miku-ai-backup.json" },
    onExportDataToUri: (Context, Uri) -> Unit = { _, _ -> },
    onSelectBackupFile: (Context, Uri) -> Unit = { _, _ -> },
    onConfirmFileRestore: () -> Unit = {},
    onCancelFileRestore: () -> Unit = {},
    onDismissLocalBackupError: () -> Unit = {},
    skills: List<SkillFile> = emptyList(),
    skillCreatorState: SkillCreatorUiState = SkillCreatorUiState(),
    onToggleSkill: (String, Boolean) -> Unit = { _, _ -> },
    onSaveSkill: (SkillFile) -> Unit = {},
    onDeleteSkill: (String) -> Unit = {},
    onImportSkillUri: (Context, Uri) -> Unit = { _, _ -> },
    onExportSkillUri: (Context, SkillFile, Uri) -> Unit = { _, _, _ -> },
    onGenerateSkillWithAi: (String) -> Unit = {},
    onConsumeGeneratedSkillDraft: () -> Unit = {},
    onDismissSkillDraftError: () -> Unit = {},
    backgroundState: BackgroundUiState = BackgroundUiState(),
    onToggleBackgroundTasks: (Boolean) -> Unit = {},
    onToggleKeepAliveIdle: (Boolean) -> Unit = {},
    onOpenBatterySettings: (Context) -> Unit = {},
    guestQuota: GuestAiQuota? = null,
    projects: List<ProjectItem> = emptyList(),
    activeProject: ProjectItem? = null,
    onCreateProject: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteProject: (String) -> Unit = {},
    onSelectActiveProject: (String?) -> Unit = {},
    onUpdateProjectInstructions: (String, String) -> Unit = { _, _ -> },
    onUpdateProjectSkills: (String, List<String>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var editingPersona by remember { mutableStateOf<AiPersona?>(null) }
    var showCreatePersona by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showFeedUrlDialog by remember { mutableStateOf(false) }
    var showSkillsSheet by remember { mutableStateOf(false) }
    var showProjectsSheet by remember { mutableStateOf(false) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingNotificationAction?.invoke()
        pendingNotificationAction = null
    }

    val ensureNotificationThen: (() -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingNotificationAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportDataToUri(context, uri)
        }
    }

    val restoreFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onSelectBackupFile(context, uri)
        }
    }

    val importSkillLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportSkillUri(context, uri)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Customize Miku AI's voice, workspace theme, and local storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Account (Miku Account OAuth + Google Sign-In)
            item {
                AccountCard(
                    account = authAccount,
                    language = language,
                    isAuthBusy = isAuthBusy,
                    authError = authError,
                    onSignInMiku = { onStartMikuAuth(context) },
                    onSignUpMiku = { onStartMikuAuth(context) },
                    onSignInGoogle = { onSignInGoogle(context) },
                    onSignOut = { onSignOut(context) },
                    onDismissError = onDismissAuthError,
                    guestQuota = guestQuota
                )
            }

            // AI Engine Status Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = if (isLiveAiEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.CloudOff,
                            contentDescription = "AI Engine status",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isLiveAiEnabled) "Miku AI models are active" else "Miku AI Setup Needed",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isLiveAiEnabled) {
                                    "Engine: $activeModelName · Web Search: $webSearchProviderLabel. All chats & Studio outputs are saved locally on your device."
                                } else {
                                    stringResource(R.string.api_notice_detail)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (language == AppLanguage.BN) {
                                    "নিরাপত্তা সক্রিয়: প্রম্পট সেফটি ফিল্টার, মিনিটে ১০ মেসেজ সীমা, নিরাপদ লিংক যাচাই, সিক্রেট রিডাকশন ও স্যান্ডবক্স প্রিভিউ।"
                                } else {
                                    "AI Safeguards: Strict input safety filter, 10 msg/min rate limit, verified links, secret redaction & sandboxed previews."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("ai_security_safeguards_note")
                            )
                            Text(
                                text = "Support: support@mmjplaysyt.aleeas.com",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Personas Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SectionHeader(
                        title = stringResource(R.string.personas_section),
                        subtitle = "Tap to activate a voice for Chat & Studio"
                    )
                    FilledTonalButton(
                        onClick = { showCreatePersona = true },
                        modifier = Modifier.testTag("create_persona_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("New")
                    }
                }
            }

            items(personas, key = { it.id }) { persona ->
                val isSelected = persona.id == activePersonaId
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectPersona(persona.id) },
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AccentDot(hexColor = persona.accentHex, size = 14.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = persona.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (MikuDefaults.requiresMikuAuth(persona.id)) {
                                    MikuProBadge(isLocked = authAccount?.provider != AuthProvider.MIKU)
                                }
                                if (isSelected) {
                                    Text(
                                        text = "ACTIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                text = persona.role,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!persona.isBuiltIn) {
                            IconButton(onClick = { editingPersona = persona }) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit persona",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { onDeletePersona(persona.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete persona",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Appearance
            item {
                SectionHeader(title = stringResource(R.string.appearance_section))
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = mode == themeMode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Default Response Mode
            item {
                SectionHeader(
                    title = "Default Response Mode",
                    subtitle = "Balances sample depth and streaming pace"
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResponseMode.entries.forEach { mode ->
                        FilterChip(
                            selected = mode == responseMode,
                            onClick = { onResponseModeChange(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }

            // Personalization (Interests & Level)
            item {
                val topLabels = remember(studentProfile, language) {
                    studentProfile.topKeys(3).map {
                        MikuStrings.topicName(language, it, studentProfile.customTopics)
                    }
                }
                val levelLabel = remember(studentProfile.level, language) {
                    if (studentProfile.level.isNotBlank()) MikuStrings.levelName(language, studentProfile.level) else ""
                }
                val summary = buildString {
                    if (topLabels.isNotEmpty()) append(topLabels.joinToString(" · "))
                    else append(if (language == AppLanguage.BN) "এখনও কোনো আগ্রহ বাছাই করা হয়নি" else "No interests selected yet")
                    if (levelLabel.isNotBlank()) append(" ($levelLabel)")
                }
                SectionHeader(
                    title = if (language == AppLanguage.BN) "আগ্রহ ও লেভেল" else "Interests & level",
                    subtitle = summary
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onResetInterests,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_interests_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Interests,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(if (language == AppLanguage.BN) "আগ্রহ পরিবর্তন করুন" else "Update interests & level")
                }
            }

            // App Version & Updates
            item {
                val isChecking = updateState is UpdateCheckResult.Checking
                val statusSubtitle = when (updateState) {
                    UpdateCheckResult.Idle -> "Installed: Miku AI $appVersionLabel"
                    UpdateCheckResult.Checking -> "Checking for updates…"
                    is UpdateCheckResult.UpdateAvailable -> "New update ready: ${updateState.info.latestLabel} (installed $appVersionLabel)"
                    is UpdateCheckResult.UpToDate -> "You're up to date · $appVersionLabel"
                    is UpdateCheckResult.Unavailable -> "$appVersionLabel · ${updateState.message}"
                }
                SectionHeader(
                    title = if (language == AppLanguage.BN) "সংস্করণ ও আপডেট" else "Version & updates",
                    subtitle = statusSubtitle
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (availableUpdate != null) {
                        Button(
                            onClick = onOpenUpdateDialog,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_install_update_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                if (language == AppLanguage.BN) "আপডেট করুন · ${availableUpdate.latestLabel}"
                                else "Update to ${availableUpdate.latestLabel}"
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onCheckForUpdates,
                            enabled = !isChecking,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("check_updates_button")
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(if (language == AppLanguage.BN) "আপডেট খুঁজুন" else "Check for updates")
                        }
                        TextButton(
                            onClick = { showFeedUrlDialog = true },
                            modifier = Modifier.testTag("edit_update_feed_button")
                        ) {
                            Text(if (language == AppLanguage.BN) "সোর্স" else "Source")
                        }
                    }
                }
            }

            // Google Drive Backup & Restore
            item {
                SectionHeader(
                    title = if (language == AppLanguage.BN) "Google Drive ব্যাকআপ" else "Google Drive Backup",
                    subtitle = if (language == AppLanguage.BN) {
                        "অ্যাপ মুছে ফেললেও Drive-এ সাইন ইন করে সব চ্যাট, স্টুডিও ও স্কিল ফিরিয়ে আনুন"
                    } else {
                        "Persists after uninstall · Backs up chats, Studio, skills, projects, workspace files & video deps"
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drive_backup_card"),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (driveBackupState.hasActiveToken) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (driveBackupState.hasActiveToken) {
                                    Icons.Rounded.CloudDone
                                } else {
                                    Icons.Rounded.CloudUpload
                                },
                                contentDescription = "Google Drive backup status",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (driveBackupState.isBusy) {
                                        driveBackupState.busyMessage.ifBlank { "Working with Google Drive…" }
                                    } else if (driveBackupState.hasActiveToken) {
                                        if (language == AppLanguage.BN) "Drive সেশন সক্রিয় (শুধু মেমোরিতে)" else "Drive authorized (in memory)"
                                    } else {
                                        if (language == AppLanguage.BN) "miku-android-backup.json" else "miku-android-backup.json"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val detailText = driveBackupState.lastResultMessage
                                    ?: if (language == AppLanguage.BN) {
                                        "আপনার গোপন অ্যাপ ফোল্ডারে এনক্রিপ্টেড অনুমোদনের মাধ্যমে চ্যাট, স্টুডিও ও স্কিল ব্যাকআপ ও রিস্টোর করুন।"
                                    } else {
                                        "Backs up chats, Studio, skills, projects, artifacts, RAM workspace files & dependencies to your hidden Google Drive appDataFolder."
                                    }
                                Text(
                                    text = detailText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (driveBackupState.lastBackupAtMs > 0L) {
                                    val formatted = remember(driveBackupState.lastBackupAtMs) {
                                        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                                            .format(Date(driveBackupState.lastBackupAtMs))
                                    }
                                    Text(
                                        text = if (language == AppLanguage.BN) {
                                            "সর্বশেষ ব্যাকআপ: $formatted"
                                        } else {
                                            "Last backed up: $formatted"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        // Auto Backup Toggle & Schedule
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    enabled = !driveBackupState.isBusy
                                ) {
                                    onToggleDriveAutoBackup(context, !driveBackupState.autoBackupEnabled)
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                tint = if (driveBackupState.autoBackupEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (language == AppLanguage.BN) "অটো ব্যাকআপ" else "Auto backup",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (language == AppLanguage.BN) {
                                        "Drive সেশন সক্রিয় থাকলে নিজেই ব্যাকআপ হবে (টোকেন শুধু মেমোরিতে থাকে)"
                                    } else {
                                        "Uploads automatically while Drive is authorized in memory"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = driveBackupState.autoBackupEnabled,
                                onCheckedChange = { checked ->
                                    onToggleDriveAutoBackup(context, checked)
                                },
                                enabled = !driveBackupState.isBusy,
                                modifier = Modifier.testTag("drive_auto_backup_switch")
                            )
                        }

                        if (driveBackupState.autoBackupEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DriveAutoBackupInterval.entries.forEach { interval ->
                                    val selected = driveBackupState.autoBackupInterval == interval
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectDriveAutoBackupInterval(interval) },
                                        label = {
                                            Text(
                                                text = if (language == AppLanguage.BN) interval.labelBn else interval.label,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        modifier = Modifier.testTag("drive_interval_${interval.name.lowercase(Locale.US)}")
                                    )
                                }
                            }

                            if (driveBackupState.isAutoBackingUp) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = if (language == AppLanguage.BN) {
                                                "ব্যাকগ্রাউন্ডে অটো ব্যাকআপ চলছে…"
                                            } else {
                                                "Auto-backing up to Google Drive…"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            } else if (driveBackupState.needsReconnect || !driveBackupState.hasActiveToken) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier.testTag("drive_reconnect_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                driveBackupState.hasPendingChanges && language == AppLanguage.BN ->
                                                    "নতুন পরিবর্তন অপেক্ষায় · অটো ব্যাকআপের জন্য পুনরায় যুক্ত করুন"
                                                driveBackupState.hasPendingChanges ->
                                                    "Changes waiting · Reconnect Drive to auto-back up"
                                                language == AppLanguage.BN ->
                                                    "অটো ব্যাকআপ সক্রিয় করতে Drive পুনরায় যুক্ত করুন"
                                                else ->
                                                    "Reconnect Drive to resume auto backup"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { onReconnectDrive(context) },
                                            enabled = !driveBackupState.isBusy,
                                            modifier = Modifier.testTag("drive_reconnect_button")
                                        ) {
                                            Text(if (language == AppLanguage.BN) "যুক্ত করুন" else "Reconnect")
                                        }
                                    }
                                }
                            } else if (driveBackupState.hasPendingChanges) {
                                Text(
                                    text = if (language == AppLanguage.BN) {
                                        "নতুন পরিবর্তন শনাক্ত হয়েছে — শিগগিরই অটো ব্যাকআপ হবে।"
                                    } else {
                                        "Changes queued — auto backup will run automatically."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!driveBackupState.errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = driveBackupState.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = onDismissDriveError) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Dismiss Drive error",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onBackUpToDrive(context) },
                                enabled = !driveBackupState.isBusy && !driveBackupState.isAutoBackingUp,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drive_backup_button")
                            ) {
                                if (driveBackupState.isBusy || driveBackupState.isAutoBackingUp) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudUpload,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(if (language == AppLanguage.BN) "ব্যাকআপ" else "Back up")
                            }

                            OutlinedButton(
                                onClick = { onRestoreFromDrive(context) },
                                enabled = !driveBackupState.isBusy && !driveBackupState.isAutoBackingUp,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drive_restore_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(if (language == AppLanguage.BN) "রিস্টোর" else "Restore")
                            }
                        }
                    }
                }
            }

            // AI Projects & Instructions
            item {
                SectionHeader(
                    title = if (language == AppLanguage.BN) "এআই প্রজেক্ট ও নির্দেশিকা" else "Projects & AI Instructions",
                    subtitle = if (language == AppLanguage.BN) {
                        "প্রজেক্ট অনুযায়ী কাস্টম নির্দেশিকা ও স্কিল ফাইল পরিচালনা করুন"
                    } else {
                        "Custom instruction box & skill files per project"
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_projects_card"),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (activeProject != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderSpecial,
                                contentDescription = "Projects",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (activeProject != null) "Active: ${activeProject.title}"
                                    else if (projects.isNotEmpty()) "${projects.size} projects available"
                                    else "No project selected",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (activeProject != null && activeProject.customInstructions.isNotBlank()) {
                                        "Instructions: ${activeProject.customInstructions.take(60)}…"
                                    } else {
                                        "Create projects, fill instruction boxes, and assign skill files."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Button(
                            onClick = { showProjectsSheet = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manage_projects_button")
                        ) {
                            Icon(Icons.Rounded.FolderSpecial, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(if (language == AppLanguage.BN) "প্রজেক্ট পরিচালনা" else "Manage Projects")
                        }
                    }
                }
            }

            // AI Skill Files (SKILL.md)
            item {
                val enabledCount = skills.count { it.isEnabled }
                SectionHeader(
                    title = if (language == AppLanguage.BN) "স্কিল ফাইল (SKILL.md)" else "Skill Files (SKILL.md)",
                    subtitle = if (language == AppLanguage.BN) {
                        "AI-কে নির্দিষ্ট নিয়মে চালান বা AI দিয়ে নতুন স্কিল তৈরি করুন"
                    } else {
                        "Teach AI reusable workflows · Create with AI or import/export .md files"
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_skills_card"),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (enabledCount > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = "Skill files",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$enabledCount active · ${skills.size} saved",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (enabledCount > 0) {
                                        skills.filter { it.isEnabled }.joinToString(", ") { it.name }
                                    } else {
                                        "Tap Manage Skills to create one with AI, edit instructions, or toggle skills on."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showSkillsSheet = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("manage_skills_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (language == AppLanguage.BN) "স্কিল পরিচালনা" else "Manage Skills")
                            }
                            OutlinedButton(
                                onClick = {
                                    importSkillLauncher.launch(arrayOf("text/markdown", "text/plain", "application/json", "*/*"))
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_import_skill_button")
                            ) {
                                Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (language == AppLanguage.BN) "ইমপোর্ট .md" else "Import .md")
                            }
                        }
                    }
                }
            }

            // Export & Restore File (Device JSON)
            item {
                SectionHeader(
                    title = if (language == AppLanguage.BN) "ডেটা এক্সপোর্ট ও রিস্টোর ফাইল" else "Export & Restore File",
                    subtitle = if (language == AppLanguage.BN) {
                        "ব্যাকআপ .json ফাইল সংরক্ষণ করুন বা ডিভাইস থেকে ফাইল বেছে রিস্টোর করুন · API কী থাকে না"
                    } else {
                        "Save a portable .json backup or pick a file from your device · API keys and tokens are never exported"
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_file_backup_card"),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Local file backup",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (localFileBackupState.isBusy) {
                                        localFileBackupState.busyMessage.ifBlank { "Processing backup file…" }
                                    } else {
                                        if (language == AppLanguage.BN) "অফলাইন JSON ব্যাকআপ" else "Portable JSON Backup"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val fileDetail = localFileBackupState.lastResultMessage
                                    ?: if (language == AppLanguage.BN) {
                                        "চ্যাট, স্টুডিও আউটপুট এবং স্কিল ফাইল রপ্তানি বা পুনরুদ্ধার করুন।"
                                    } else {
                                        "Exports & restores chats, Studio, skills, projects, artifacts, workspace files & dependencies as JSON."
                                    }
                                Text(
                                    text = fileDetail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!localFileBackupState.errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = localFileBackupState.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = onDismissLocalBackupError) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Dismiss file error",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { exportFileLauncher.launch(suggestedBackupFileName()) },
                                enabled = !localFileBackupState.isBusy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_data_button")
                            ) {
                                if (localFileBackupState.isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(if (language == AppLanguage.BN) "ডেটা এক্সপোর্ট" else "Export data")
                            }

                            OutlinedButton(
                                onClick = {
                                    restoreFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                enabled = !localFileBackupState.isBusy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("restore_file_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FileOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(if (language == AppLanguage.BN) "ফাইল রিস্টোর" else "Restore file")
                            }
                        }
                    }
                }
            }

            // Background Reliability & Battery
            item {
                SectionHeader(
                    title = if (language == AppLanguage.BN) "ব্যাকগ্রাউন্ড ও ব্যাটারি" else "Background & Battery",
                    subtitle = if (language == AppLanguage.BN) {
                        "অন্য অ্যাপে গেলে বা স্ক্রিন বন্ধ থাকলেও AI ও ব্যাকআপ চালু রাখুন"
                    } else {
                        "Keeps AI replies, Studio tools & Drive backups running when switching apps"
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("background_settings_card"),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (backgroundState.isServiceRunning || backgroundState.keepAliveWhenIdle) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryChargingFull,
                                contentDescription = "Background reliability",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (backgroundState.isServiceRunning) {
                                        if (language == AppLanguage.BN) "ব্যাকগ্রাউন্ড সুরক্ষা সক্রিয়" else "Background protection active"
                                    } else if (backgroundState.isIgnoringBatteryOptimizations) {
                                        if (language == AppLanguage.BN) "ব্যাটারি: সীমাবদ্ধতা মুক্ত" else "Battery: Unrestricted"
                                    } else {
                                        if (language == AppLanguage.BN) "ব্যাটারি: অপ্টিমাইজড" else "Battery: Optimized"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (language == AppLanguage.BN) {
                                        "অ্যাপ বন্ধ হয়ে গেলে সর্বশেষ চ্যাটটি স্বয়ংক্রিয়ভাবে আবার খুলবে।"
                                    } else {
                                        "Your last open chat is automatically restored if the system closes the app."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val next = !backgroundState.activeTasksEnabled
                                    if (next) ensureNotificationThen { onToggleBackgroundTasks(true) }
                                    else onToggleBackgroundTasks(false)
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (language == AppLanguage.BN) "কাজ চলার সময় ব্যাকগ্রাউন্ডে চালু রাখুন" else "Protect active tasks",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (language == AppLanguage.BN) {
                                        "AI উত্তর, স্টুডিও ও Google Drive ব্যাকআপের সময় নোটিফিকেশন দেখিয়ে চালু রাখে"
                                    } else {
                                        "Shows a quiet notification during AI replies, Studio jobs & Drive sync"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = backgroundState.activeTasksEnabled,
                                onCheckedChange = { checked ->
                                    if (checked) ensureNotificationThen { onToggleBackgroundTasks(true) }
                                    else onToggleBackgroundTasks(false)
                                },
                                modifier = Modifier.testTag("bg_tasks_switch")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val next = !backgroundState.keepAliveWhenIdle
                                    if (next) ensureNotificationThen { onToggleKeepAliveIdle(true) }
                                    else onToggleKeepAliveIdle(false)
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (language == AppLanguage.BN) "নিষ্ক্রিয় থাকলেও ব্যাকগ্রাউন্ডে সচল রাখুন" else "Keep alive when idle",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (language == AppLanguage.BN) {
                                        "ফোন যেন অ্যাপ বন্ধ করে না দেয় বা Drive সেশন মুছে না যায় (Stop বাটনে বন্ধ করা যাবে)"
                                    } else {
                                        "Reduces background kills & keeps your Drive session ready · tap Stop in notification anytime"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = backgroundState.keepAliveWhenIdle,
                                onCheckedChange = { checked ->
                                    if (checked) ensureNotificationThen { onToggleKeepAliveIdle(true) }
                                    else onToggleKeepAliveIdle(false)
                                },
                                modifier = Modifier.testTag("bg_keep_alive_switch")
                            )
                        }

                        OutlinedButton(
                            onClick = { onOpenBatterySettings(context) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("battery_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryChargingFull,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                if (language == AppLanguage.BN) {
                                    "ব্যাটারি অপ্টিমাইজেশন সেটিংস খুলুন"
                                } else {
                                    "Battery optimization settings"
                                }
                            )
                        }
                    }
                }
            }

            // Clear Local Data & Legal
            item {
                SectionHeader(title = stringResource(R.string.data_section))
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { CustomTabHelper.openUrl(context, MikuAiConfig.TERMS_URL) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_terms_privacy_button")
                ) {
                    Text(stringResource(R.string.terms_privacy_label))
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showClearDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clear_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(R.string.clear_history))
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showCreatePersona) {
        PersonaEditorDialog(
            initial = null,
            onDismiss = { showCreatePersona = false },
            onSave = { persona ->
                onSavePersona(persona)
                showCreatePersona = false
            }
        )
    }

    if (editingPersona != null) {
        PersonaEditorDialog(
            initial = editingPersona,
            onDismiss = { editingPersona = null },
            onSave = { persona ->
                onSavePersona(persona)
                editingPersona = null
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.clear_history_confirm)) },
            text = { Text(stringResource(R.string.clear_history_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAllHistory()
                        showClearDialog = false
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val pendingFilePreview = localFileBackupState.pendingRestorePreview
    if (pendingFilePreview != null) {
        AlertDialog(
            onDismissRequest = onCancelFileRestore,
            title = {
                Text(
                    if (language == AppLanguage.BN) "নির্বাচিত ফাইল থেকে রিস্টোর করবেন?"
                    else "Restore from selected file?"
                )
            },
            text = {
                Text(
                    if (language == AppLanguage.BN) {
                        "${pendingFilePreview.fileName} ফাইল থেকে ${pendingFilePreview.conversationCount}টি চ্যাট (${pendingFilePreview.messageCount} মেসেজ), ${pendingFilePreview.studioOutputCount}টি স্টুডিও আউটপুট এবং ${pendingFilePreview.skillCount}টি স্কিল পুনরুদ্ধার হবে।"
                    } else {
                        "File: ${pendingFilePreview.fileName}\n\n" +
                            "This will restore ${pendingFilePreview.conversationCount} chats " +
                            "(${pendingFilePreview.messageCount} messages), " +
                            "${pendingFilePreview.studioOutputCount} Studio outputs, and " +
                            "${pendingFilePreview.skillCount} skills to this device, overwriting matching items."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmFileRestore,
                    modifier = Modifier.testTag("confirm_file_restore_button")
                ) {
                    Text(if (language == AppLanguage.BN) "রিস্টোর" else "Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelFileRestore) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            modifier = Modifier.testTag("file_restore_confirm_dialog")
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
            onImportSkillUri = { uri -> onImportSkillUri(context, uri) },
            onExportSkillUri = { skill, uri -> onExportSkillUri(context, skill, uri) },
            onGenerateSkillWithAi = onGenerateSkillWithAi,
            onConsumeGeneratedDraft = onConsumeGeneratedSkillDraft,
            onDismissDraftError = onDismissSkillDraftError,
            onDismiss = { showSkillsSheet = false }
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

    if (showFeedUrlDialog) {
        var draft by remember(updateFeedUrl) { mutableStateOf(updateFeedUrl) }
        var feedError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showFeedUrlDialog = false },
            title = { Text("GitHub update source") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter your GitHub repository (owner/repo) or repo URL. Releases tagged like v10.15 will automatically show the Update button at the top.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            feedError = null
                        },
                        singleLine = true,
                        label = { Text("owner/repo or GitHub URL") },
                        placeholder = { Text("username/miku-ai") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_feed_url_input")
                    )
                    if (feedError != null) {
                        Text(
                            text = feedError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (onSaveUpdateFeedUrl(draft)) {
                            showFeedUrlDialog = false
                        } else {
                            feedError = "Enter owner/repo or a valid https:// URL."
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showFeedUrlDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun PersonaEditorDialog(
    initial: AiPersona?,
    onDismiss: () -> Unit,
    onSave: (AiPersona) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var role by remember { mutableStateOf(initial?.role ?: "") }
    var prompt by remember { mutableStateOf(initial?.systemPrompt ?: "") }
    var accent by remember { mutableLongStateOf(initial?.accentHex ?: PERSONA_ACCENTS.first()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (initial == null) R.string.persona_create else R.string.persona_edit))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("Persona name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Short role / specialty") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Instructions") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PERSONA_ACCENTS.forEach { hex ->
                        val selected = hex == accent
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface
                                    else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { accent = hex }
                        )
                    }
                }
                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isBlank()) {
                        error = "Please enter a persona name."
                    } else {
                        onSave(
                            if (initial == null) {
                                AiPersona(
                                    name = name.trim(),
                                    role = role.trim().ifBlank { "Custom Assistant" },
                                    systemPrompt = prompt.trim().ifBlank { "Be helpful, concise, and structured." },
                                    accentHex = accent,
                                    isBuiltIn = false
                                )
                            } else {
                                initial.copy(
                                    name = name.trim(),
                                    role = role.trim().ifBlank { "Custom Assistant" },
                                    systemPrompt = prompt.trim().ifBlank { "Be helpful, concise, and structured." },
                                    accentHex = accent
                                )
                            }
                        )
                    }
                }
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
