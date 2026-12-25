package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.data.ai.AiRepository
import com.example.data.ai.AiStreamEvent
import com.example.data.local.ArtifactEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.MikuDao
import com.example.data.local.PersonaEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.SkillEntity
import com.example.data.local.StudioOutputEntity
import com.example.data.model.AiPersona
import com.example.data.model.AppLanguage
import com.example.data.model.ArtifactItem
import com.example.data.model.ArtifactKind
import com.example.data.model.ChatMessage
import com.example.data.model.CodingAgentMode
import com.example.data.model.Conversation
import com.example.data.model.DriveAutoBackupInterval
import com.example.data.model.DriveAutoBackupPrefs
import com.example.data.model.GuestAiQuota
import com.example.data.model.MessageRole
import com.example.data.model.MikuDefaults
import com.example.data.model.ProjectItem
import com.example.data.model.ResponseMode
import com.example.data.model.SkillFile
import com.example.data.model.SourceLink
import com.example.data.model.StudentProfile
import com.example.data.model.StudioOutput
import com.example.data.model.StudioTemplate
import com.example.data.model.ThemeMode
import com.example.data.agent.MikuAgentWorkspace
import com.example.data.model.WebSearchMode
import com.example.data.model.WorkspaceDependency
import com.example.data.model.WorkspaceFile
import com.example.data.model.toDomain
import com.example.data.model.toEntity
import com.example.data.skills.SkillFileDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class MikuRepository(
    context: Context,
    private val dao: MikuDao,
    val aiRepository: AiRepository
) {
    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("miku_ai_prefs", Context.MODE_PRIVATE)

    val isLiveAiEnabled: Boolean get() = aiRepository.isLiveAiEnabled
    val activeModelName: String get() = aiRepository.activeModelName
    val isWebSearchConfigured: Boolean get() = aiRepository.isWebSearchConfigured
    val webSearchProviderLabel: String get() = aiRepository.webSearchProviderLabel

    fun observePersonas(): Flow<List<AiPersona>> =
        dao.observePersonas().map { list -> list.map { it.toDomain() } }

    fun observeConversations(): Flow<List<Conversation>> =
        dao.observeConversations().map { list -> list.map { it.toDomain() } }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { list -> list.map { it.toDomain() } }

    fun observeStudioOutputs(): Flow<List<StudioOutput>> =
        dao.observeStudioOutputs().map { list -> list.map { it.toDomain() } }

    fun observeSkills(): Flow<List<SkillFile>> =
        dao.observeSkills().map { list -> list.map { it.toDomain() } }

    fun observeArtifacts(): Flow<List<ArtifactItem>> =
        dao.observeArtifacts().map { list -> list.map { it.toDomain() } }

    fun observeProjects(): Flow<List<ProjectItem>> =
        dao.observeProjects().map { list -> list.map { it.toDomain() } }

    suspend fun insertProject(project: ProjectItem) =
        dao.insertProject(project.toEntity())

    suspend fun deleteProject(id: String) =
        dao.deleteProject(id)

    suspend fun updateProjectInstructions(id: String, instructions: String) =
        dao.updateProjectInstructions(id, instructions, System.currentTimeMillis())

    suspend fun updateProjectSkills(id: String, skillIds: List<String>) {
        val arr = JSONArray()
        skillIds.forEach { arr.put(it) }
        dao.updateProjectSkills(id, arr.toString(), System.currentTimeMillis())
    }

    suspend fun ensureSeeded() {
        // OnConflictStrategy.IGNORE ensures existing installs receive newly added built-in personas and starter skills
        dao.insertPersonas(MikuDefaults.personas.map { it.toEntity() })
        dao.insertSkillsIgnore(MikuDefaults.skills.map { it.toEntity() })
    }

    // Settings Preferences
    fun loadThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.DARK
    }

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun loadLanguage(): AppLanguage {
        val raw = prefs.getString(KEY_LANGUAGE, AppLanguage.EN.name)
        return AppLanguage.entries.firstOrNull { it.name == raw } ?: AppLanguage.EN
    }

    fun saveLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.name).apply()
    }

    fun loadWebSearchMode(): WebSearchMode {
        val raw = prefs.getString(KEY_WEB_SEARCH_MODE, WebSearchMode.AUTO.name)
        return WebSearchMode.entries.firstOrNull { it.name == raw } ?: WebSearchMode.AUTO
    }

    fun saveWebSearchMode(mode: WebSearchMode) {
        prefs.edit().putString(KEY_WEB_SEARCH_MODE, mode.name).apply()
    }

    fun loadResponseMode(): ResponseMode {
        val raw = prefs.getString(KEY_RESPONSE_MODE, ResponseMode.BALANCED.name)
        return ResponseMode.entries.firstOrNull { it.name == raw } ?: ResponseMode.BALANCED
    }

    fun saveResponseMode(mode: ResponseMode) {
        prefs.edit().putString(KEY_RESPONSE_MODE, mode.name).apply()
    }

    fun loadCodingAgentMode(): CodingAgentMode {
        val raw = prefs.getString(KEY_CODING_AGENT_MODE, CodingAgentMode.REQUEST.name)
        return CodingAgentMode.entries.firstOrNull { it.name == raw } ?: CodingAgentMode.REQUEST
    }

    fun saveCodingAgentMode(mode: CodingAgentMode) {
        prefs.edit().putString(KEY_CODING_AGENT_MODE, mode.name).apply()
    }

    fun loadWorkspaceFolderUri(): String? =
        prefs.getString(KEY_WORKSPACE_FOLDER_URI, null)?.takeIf { it.isNotBlank() }

    fun saveWorkspaceFolderUri(uriString: String?) {
        val editor = prefs.edit()
        if (uriString.isNullOrBlank()) editor.remove(KEY_WORKSPACE_FOLDER_URI)
        else editor.putString(KEY_WORKSPACE_FOLDER_URI, uriString)
        editor.apply()
    }

    fun loadActivePersonaId(): String =
        prefs.getString(KEY_ACTIVE_PERSONA, MikuDefaults.CORE_PERSONA_ID) ?: MikuDefaults.CORE_PERSONA_ID

    fun saveActivePersonaId(personaId: String) {
        prefs.edit().putString(KEY_ACTIVE_PERSONA, personaId).apply()
    }

    fun isLegalTermsAccepted(): Boolean =
        prefs.getBoolean(KEY_LEGAL_TERMS_ACCEPTED, false)

    fun setLegalTermsAccepted(accepted: Boolean) {
        prefs.edit().putBoolean(KEY_LEGAL_TERMS_ACCEPTED, accepted).apply()
    }

    fun loadGuestAiQuota(nowMs: Long = System.currentTimeMillis()): GuestAiQuota {
        var usedCount = prefs.getInt(KEY_GUEST_AI_USED_COUNT, 0).coerceAtLeast(0)
        var windowStartMs = prefs.getLong(KEY_GUEST_AI_WINDOW_START_MS, 0L).coerceAtLeast(0L)

        // Reset automatically once 7 days have elapsed (or if system clock jumped backward)
        if (windowStartMs > 0L && (nowMs - windowStartMs >= GuestAiQuota.WEEK_DURATION_MS || nowMs < windowStartMs)) {
            usedCount = 0
            windowStartMs = 0L
            prefs.edit()
                .putInt(KEY_GUEST_AI_USED_COUNT, 0)
                .putLong(KEY_GUEST_AI_WINDOW_START_MS, 0L)
                .apply()
        }

        val clampedUsed = usedCount.coerceAtMost(GuestAiQuota.GUEST_WEEKLY_LIMIT)
        val resetsAtMs = if (windowStartMs > 0L && clampedUsed > 0) {
            windowStartMs + GuestAiQuota.WEEK_DURATION_MS
        } else {
            0L
        }
        return GuestAiQuota(
            usedCount = clampedUsed,
            limit = GuestAiQuota.GUEST_WEEKLY_LIMIT,
            windowStartMs = if (clampedUsed > 0) windowStartMs else 0L,
            resetsAtMs = resetsAtMs
        )
    }

    fun recordGuestAiUse(nowMs: Long = System.currentTimeMillis()): GuestAiQuota {
        val current = loadGuestAiQuota(nowMs)
        val newStart = if (current.windowStartMs > 0L && current.usedCount > 0) {
            current.windowStartMs
        } else {
            nowMs
        }
        val newUsed = (current.usedCount + 1).coerceAtMost(GuestAiQuota.GUEST_WEEKLY_LIMIT)
        prefs.edit()
            .putInt(KEY_GUEST_AI_USED_COUNT, newUsed)
            .putLong(KEY_GUEST_AI_WINDOW_START_MS, newStart)
            .remove(KEY_GUEST_AI_USED_MS)
            .apply()
        return GuestAiQuota(
            usedCount = newUsed,
            limit = GuestAiQuota.GUEST_WEEKLY_LIMIT,
            windowStartMs = newStart,
            resetsAtMs = newStart + GuestAiQuota.WEEK_DURATION_MS
        )
    }

    // Google Drive Auto-Backup Preferences (metadata only; tokens & API keys are never persisted)
    fun loadDriveAutoBackupPrefs(): DriveAutoBackupPrefs {
        val enabled = prefs.getBoolean(KEY_DRIVE_AUTO_BACKUP_ENABLED, false)
        val rawInterval = prefs.getString(KEY_DRIVE_AUTO_BACKUP_INTERVAL, DriveAutoBackupInterval.AFTER_CHANGES.name)
        val interval = DriveAutoBackupInterval.entries.firstOrNull { it.name == rawInterval }
            ?: DriveAutoBackupInterval.AFTER_CHANGES
        val lastBackupAtMs = prefs.getLong(KEY_DRIVE_LAST_BACKUP_AT_MS, 0L).coerceAtLeast(0L)
        val hasPending = prefs.getBoolean(KEY_DRIVE_AUTO_BACKUP_PENDING, false)
        return DriveAutoBackupPrefs(
            enabled = enabled,
            interval = interval,
            lastBackupAtMs = lastBackupAtMs,
            hasPendingChanges = hasPending
        )
    }

    fun saveDriveAutoBackupEnabled(enabled: Boolean): DriveAutoBackupPrefs {
        prefs.edit().putBoolean(KEY_DRIVE_AUTO_BACKUP_ENABLED, enabled).apply()
        return loadDriveAutoBackupPrefs()
    }

    fun saveDriveAutoBackupInterval(interval: DriveAutoBackupInterval): DriveAutoBackupPrefs {
        prefs.edit().putString(KEY_DRIVE_AUTO_BACKUP_INTERVAL, interval.name).apply()
        return loadDriveAutoBackupPrefs()
    }

    fun markDriveBackupPending(): DriveAutoBackupPrefs {
        prefs.edit().putBoolean(KEY_DRIVE_AUTO_BACKUP_PENDING, true).apply()
        return loadDriveAutoBackupPrefs()
    }

    fun recordDriveBackupSuccess(timestampMs: Long = System.currentTimeMillis()): DriveAutoBackupPrefs {
        prefs.edit()
            .putLong(KEY_DRIVE_LAST_BACKUP_AT_MS, timestampMs.coerceAtLeast(0L))
            .putBoolean(KEY_DRIVE_AUTO_BACKUP_PENDING, false)
            .apply()
        return loadDriveAutoBackupPrefs()
    }

    // Background Reliability & Process-Kill Recovery Preferences
    fun loadBackgroundTasksEnabled(): Boolean =
        prefs.getBoolean(KEY_BACKGROUND_TASKS_ENABLED, true)

    fun saveBackgroundTasksEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BACKGROUND_TASKS_ENABLED, enabled).apply()
    }

    fun loadKeepAliveWhenIdle(): Boolean =
        prefs.getBoolean(KEY_KEEP_ALIVE_WHEN_IDLE, false)

    fun saveKeepAliveWhenIdle(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_ALIVE_WHEN_IDLE, enabled).apply()
    }

    fun loadLastActiveConversationId(): String? =
        prefs.getString(KEY_LAST_ACTIVE_CONVERSATION_ID, null)?.takeIf { it.isNotBlank() }

    fun saveLastActiveConversationId(conversationId: String?) {
        val editor = prefs.edit()
        if (conversationId.isNullOrBlank()) {
            editor.remove(KEY_LAST_ACTIVE_CONVERSATION_ID)
        } else {
            editor.putString(KEY_LAST_ACTIVE_CONVERSATION_ID, conversationId)
        }
        editor.apply()
    }

    // Student Profile (Interests & Level)
    fun loadStudentProfile(): StudentProfile {
        val raw = prefs.getString(KEY_STUDENT_PROFILE, null) ?: return StudentProfile()
        return try {
            val obj = JSONObject(raw)
            val topicsObj = obj.optJSONObject("topics") ?: JSONObject()
            val topics = buildMap {
                topicsObj.keys().forEach { k -> put(k, topicsObj.optDouble(k, 0.0).toFloat()) }
            }
            val customObj = obj.optJSONObject("customTopics") ?: JSONObject()
            val custom = buildMap {
                customObj.keys().forEach { k -> put(k, customObj.optString(k)) }
            }
            StudentProfile(
                topics = topics,
                customTopics = custom,
                level = obj.optString("level", ""),
                done = obj.optBoolean("done", false)
            )
        } catch (_: Exception) {
            StudentProfile()
        }
    }

    fun saveStudentProfile(profile: StudentProfile) {
        val obj = JSONObject().apply {
            put("topics", JSONObject().apply {
                profile.topics.forEach { (k, v) -> put(k, v.toDouble()) }
            })
            put("customTopics", JSONObject().apply {
                profile.customTopics.forEach { (k, v) -> put(k, v) }
            })
            put("level", profile.level)
            put("done", profile.done)
        }
        prefs.edit().putString(KEY_STUDENT_PROFILE, obj.toString()).apply()
    }

    // Conversations & Messages
    suspend fun createConversation(title: String, personaId: String, topic: String = ""): Conversation {
        val now = System.currentTimeMillis()
        val conversation = Conversation(
            title = title.trim().ifBlank { "New Conversation" }.take(48),
            personaId = personaId,
            topic = topic,
            createdAt = now,
            updatedAt = now
        )
        dao.insertConversation(conversation.toEntity())
        return conversation
    }

    suspend fun saveMessage(message: ChatMessage) {
        dao.insertMessage(message.toEntity())
        val count = dao.getMessageCount(message.conversationId)
        val preview = message.content
            .replace("\n", " ")
            .replace("**", "")
            .replace("*", "")
            .trim()
            .take(110)
        dao.updateConversationSummary(
            id = message.conversationId,
            preview = preview,
            count = count,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateConversationTopic(conversationId: String, topic: String) {
        dao.updateConversationTopic(conversationId, topic)
    }

    suspend fun updateMessageFeedback(messageId: String, feedback: String) {
        dao.updateMessageFeedback(messageId, feedback)
    }

    suspend fun updateMessageContent(messageId: String, content: String) {
        dao.updateMessageContent(messageId, content)
    }

    suspend fun deleteMessage(id: String) = dao.deleteMessage(id)

    suspend fun setConversationPinned(id: String, pinned: Boolean) =
        dao.setConversationPinned(id, pinned)

    suspend fun renameConversation(id: String, title: String) =
        dao.updateConversationTitle(id, title.trim().take(48))

    suspend fun deleteConversation(id: String) = dao.deleteConversation(id)

    // Personas
    suspend fun savePersona(persona: AiPersona) = dao.insertPersona(persona.toEntity())

    suspend fun deleteCustomPersona(id: String) = dao.deleteCustomPersona(id)

    // Studio Outputs
    suspend fun saveStudioOutput(output: StudioOutput) = dao.insertStudioOutput(output.toEntity())

    suspend fun setStudioOutputPinned(id: String, pinned: Boolean) =
        dao.setStudioOutputPinned(id, pinned)

    suspend fun deleteStudioOutput(id: String) = dao.deleteStudioOutput(id)

    // Skill Files
    suspend fun saveSkill(skill: SkillFile) =
        dao.insertSkill(skill.copy(updatedAt = System.currentTimeMillis()).toEntity())

    suspend fun setSkillEnabled(id: String, enabled: Boolean) =
        dao.setSkillEnabled(id, enabled, System.currentTimeMillis())

    suspend fun deleteSkill(id: String) = dao.deleteSkill(id)

    // Artifacts
    suspend fun saveArtifact(artifact: ArtifactItem) =
        dao.insertArtifact(artifact.toEntity())

    suspend fun setArtifactPinned(id: String, pinned: Boolean) =
        dao.setArtifactPinned(id, pinned)

    suspend fun deleteArtifact(id: String) = dao.deleteArtifact(id)

    suspend fun clearAllLocalHistory() {
        dao.clearAllConversations()
        dao.clearAllStudioOutputs()
        dao.clearAllArtifacts()
    }

    data class BackupSummary(
        val conversationCount: Int,
        val messageCount: Int,
        val studioOutputCount: Int,
        val skillCount: Int = 0,
        val artifactCount: Int = 0,
        val projectCount: Int = 0,
        val workspaceFileCount: Int = 0,
        val workspaceDependencyCount: Int = 0
    )

    fun loadWorkspaceDependencies(): List<WorkspaceDependency> {
        val raw = prefs.getString(KEY_WORKSPACE_DEPS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val manager = obj.optString("manager", "pip").trim()
                    val name = obj.optString("name", "").trim()
                    if (name.isBlank()) continue
                    add(
                        WorkspaceDependency(
                            manager = manager,
                            name = name,
                            addedAt = obj.optLong("addedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveWorkspaceDependencies(deps: List<WorkspaceDependency>) {
        val arr = JSONArray()
        deps.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("manager", d.manager)
                    put("name", d.name)
                    put("addedAt", d.addedAt)
                }
            )
        }
        prefs.edit().putString(KEY_WORKSPACE_DEPS, arr.toString()).apply()
    }

    /**
     * Serializes conversations, messages, Studio outputs, skill files, artifacts, projects,
     * RAM/app-private workspace files (e.g. character.py, main.py), and dependencies.
     * API keys, OAuth tokens, and account credentials are never included.
     */
    suspend fun exportBackupJson(appVersion: String): Pair<String, BackupSummary> {
        val conversations = dao.getAllConversationsOnce()
        val messages = dao.getAllMessagesOnce()
        val studioOutputs = dao.getAllStudioOutputsOnce()
        val skills = dao.getAllSkillsOnce()
        val projects = dao.getAllProjectsOnce()
        val workspaceFiles = MikuAgentWorkspace.loadWorkspaceFilesFromAppPrivate(appContext)
        val workspaceDeps = loadWorkspaceDependencies()

        val convArray = JSONArray()
        conversations.forEach { c ->
            convArray.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("title", c.title)
                    put("personaId", c.personaId)
                    put("topic", c.topic)
                    put("isPinned", c.isPinned)
                    put("preview", c.preview)
                    put("messageCount", c.messageCount)
                    put("createdAt", c.createdAt)
                    put("updatedAt", c.updatedAt)
                }
            )
        }

        val msgArray = JSONArray()
        messages.forEach { m ->
            msgArray.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("conversationId", m.conversationId)
                    put("role", m.role)
                    put("content", m.content)
                    put("imageUrisJson", m.imageUrisJson)
                    put("sourcesJson", m.sourcesJson)
                    put("topic", m.topic)
                    put("followUpsJson", m.followUpsJson)
                    put("feedback", m.feedback)
                    put("isError", m.isError)
                    put("personaName", m.personaName)
                    put("modeLabel", m.modeLabel)
                    put("isSampleOutput", m.isSampleOutput)
                    put("createdAt", m.createdAt)
                }
            )
        }

        val studioArray = JSONArray()
        studioOutputs.forEach { s ->
            studioArray.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("templateId", s.templateId)
                    put("templateTitle", s.templateTitle)
                    put("category", s.category)
                    put("inputSummary", s.inputSummary)
                    put("optionSelected", s.optionSelected)
                    put("outputText", s.outputText)
                    put("isPinned", s.isPinned)
                    put("isSampleOutput", s.isSampleOutput)
                    put("createdAt", s.createdAt)
                }
            )
        }

        val skillArray = JSONArray()
        skills.forEach { sk ->
            skillArray.put(
                JSONObject().apply {
                    put("id", sk.id)
                    put("name", sk.name)
                    put("description", sk.description)
                    put("instructions", sk.instructions)
                    put("isEnabled", sk.isEnabled)
                    put("isBuiltIn", sk.isBuiltIn)
                    put("updatedAt", sk.updatedAt)
                }
            )
        }

        val projArray = JSONArray()
        projects.forEach { p ->
            projArray.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("title", p.title)
                    put("description", p.description)
                    put("customInstructions", p.customInstructions)
                    put("installedSkillIdsJson", p.installedSkillIdsJson)
                    put("createdAt", p.createdAt)
                    put("updatedAt", p.updatedAt)
                }
            )
        }

        val root = JSONObject().apply {
            val artifacts = dao.getAllArtifactsOnce()
            val artArray = JSONArray()
            artifacts.forEach { a ->
                artArray.put(
                    JSONObject().apply {
                        put("id", a.id)
                        put("title", a.title)
                        put("kind", a.kind)
                        put("filePath", "") // local absolute paths are device-specific; sourceCode re-renders cleanly
                        put("sourceCode", a.sourceCode)
                        put("mimeType", a.mimeType)
                        put("width", a.width)
                        put("height", a.height)
                        put("durationSec", a.durationSec.toDouble())
                        put("fileSizeBytes", a.fileSizeBytes)
                        put("conversationId", a.conversationId)
                        put("isPinned", a.isPinned)
                        put("createdAt", a.createdAt)
                    }
                )
            }
            val wsFilesArray = JSONArray()
            workspaceFiles.forEach { f ->
                wsFilesArray.put(
                    JSONObject().apply {
                        put("path", f.path)
                        put("content", f.content)
                        put("language", f.language)
                        put("sizeBytes", f.sizeBytes)
                        put("updatedAt", f.updatedAt)
                    }
                )
            }
            val wsDepsArray = JSONArray()
            workspaceDeps.forEach { d ->
                wsDepsArray.put(
                    JSONObject().apply {
                        put("manager", d.manager)
                        put("name", d.name)
                        put("addedAt", d.addedAt)
                    }
                )
            }
            put("backupFormatVersion", 5)
            put("appVersion", appVersion)
            put("exportedAt", System.currentTimeMillis())
            put("conversations", convArray)
            put("messages", msgArray)
            put("studioOutputs", studioArray)
            put("skills", skillArray)
            put("artifacts", artArray)
            put("projects", projArray)
            put("workspaceFiles", wsFilesArray)
            put("workspaceDependencies", wsDepsArray)
        }

        val artifactCount = root.optJSONArray("artifacts")?.length() ?: 0
        return root.toString() to BackupSummary(
            conversationCount = conversations.size,
            messageCount = messages.size,
            studioOutputCount = studioOutputs.size,
            skillCount = skills.size,
            artifactCount = artifactCount,
            projectCount = projects.size,
            workspaceFileCount = workspaceFiles.size,
            workspaceDependencyCount = workspaceDeps.size
        )
    }

    data class ParsedBackupData(
        val conversations: List<ConversationEntity>,
        val messages: List<MessageEntity>,
        val studioOutputs: List<StudioOutputEntity>,
        val skills: List<SkillEntity>,
        val artifacts: List<ArtifactEntity> = emptyList(),
        val projects: List<ProjectEntity> = emptyList(),
        val workspaceFiles: List<WorkspaceFile> = emptyList(),
        val workspaceDependencies: List<WorkspaceDependency> = emptyList(),
        val summary: BackupSummary,
        val exportedAt: Long
    )

    fun parseBackupJson(rawJson: String): ParsedBackupData {
        val root = JSONObject(rawJson)
        if (!root.has("conversations") && !root.has("studioOutputs") && !root.has("skills") &&
            !root.has("artifacts") && !root.has("projects") && !root.has("workspaceFiles")
        ) {
            throw IllegalArgumentException("Selected file is not a valid Miku AI backup (.json).")
        }

        val convArr = root.optJSONArray("conversations") ?: JSONArray()
        val conversations = buildList {
            for (i in 0 until convArr.length()) {
                val obj = convArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isBlank()) continue
                add(
                    ConversationEntity(
                        id = id,
                        title = obj.optString("title", "Conversation"),
                        personaId = obj.optString("personaId", MikuDefaults.CORE_PERSONA_ID),
                        topic = obj.optString("topic", ""),
                        isPinned = obj.optBoolean("isPinned", false),
                        preview = obj.optString("preview", ""),
                        messageCount = obj.optInt("messageCount", 0),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val validConvIds = conversations.map { it.id }.toSet()
        val msgArr = root.optJSONArray("messages") ?: JSONArray()
        val messages = buildList {
            for (i in 0 until msgArr.length()) {
                val obj = msgArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val convId = obj.optString("conversationId").trim()
                if (id.isBlank() || convId.isBlank() || convId !in validConvIds) continue
                add(
                    MessageEntity(
                        id = id,
                        conversationId = convId,
                        role = obj.optString("role", MessageRole.USER.name),
                        content = obj.optString("content", ""),
                        imageUrisJson = obj.optString("imageUrisJson", "[]"),
                        sourcesJson = obj.optString("sourcesJson", "[]"),
                        topic = obj.optString("topic", ""),
                        followUpsJson = obj.optString("followUpsJson", "[]"),
                        feedback = obj.optString("feedback", ""),
                        isError = obj.optBoolean("isError", false),
                        personaName = obj.optString("personaName", "Miku Core"),
                        modeLabel = obj.optString("modeLabel", "Balanced"),
                        isSampleOutput = obj.optBoolean("isSampleOutput", false),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val studioArr = root.optJSONArray("studioOutputs") ?: JSONArray()
        val studioOutputs = buildList {
            for (i in 0 until studioArr.length()) {
                val obj = studioArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isBlank()) continue
                add(
                    StudioOutputEntity(
                        id = id,
                        templateId = obj.optString("templateId", ""),
                        templateTitle = obj.optString("templateTitle", "Studio Output"),
                        category = obj.optString("category", "Writing"),
                        inputSummary = obj.optString("inputSummary", ""),
                        optionSelected = obj.optString("optionSelected", ""),
                        outputText = obj.optString("outputText", ""),
                        isPinned = obj.optBoolean("isPinned", false),
                        isSampleOutput = obj.optBoolean("isSampleOutput", false),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val skillArr = root.optJSONArray("skills") ?: JSONArray()
        val skills = buildList {
            for (i in 0 until skillArr.length()) {
                val obj = skillArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim()
                val instructions = obj.optString("instructions").trim()
                if (id.isBlank() || name.isBlank() || instructions.isBlank()) continue
                add(
                    SkillEntity(
                        id = id,
                        name = name,
                        description = obj.optString("description", ""),
                        instructions = instructions,
                        isEnabled = obj.optBoolean("isEnabled", false),
                        isBuiltIn = obj.optBoolean("isBuiltIn", false),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val artArr = root.optJSONArray("artifacts") ?: JSONArray()
        val artifacts = buildList {
            for (i in 0 until artArr.length()) {
                val obj = artArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("title").trim()
                if (id.isBlank() || title.isBlank()) continue
                add(
                    ArtifactEntity(
                        id = id,
                        title = title,
                        kind = obj.optString("kind", ArtifactKind.CODE.name),
                        filePath = "",
                        sourceCode = obj.optString("sourceCode", ""),
                        mimeType = obj.optString("mimeType", ""),
                        width = obj.optInt("width", 0),
                        height = obj.optInt("height", 0),
                        durationSec = obj.optDouble("durationSec", 0.0).toFloat(),
                        fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                        conversationId = obj.optString("conversationId", ""),
                        isPinned = obj.optBoolean("isPinned", false),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val projArr = root.optJSONArray("projects") ?: JSONArray()
        val projects = buildList {
            for (i in 0 until projArr.length()) {
                val obj = projArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("title").trim()
                if (id.isBlank() || title.isBlank()) continue
                add(
                    ProjectEntity(
                        id = id,
                        title = title,
                        description = obj.optString("description", ""),
                        customInstructions = obj.optString("customInstructions", ""),
                        installedSkillIdsJson = obj.optString("installedSkillIdsJson", "[]"),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val wsFilesArr = root.optJSONArray("workspaceFiles") ?: JSONArray()
        val workspaceFiles = buildList {
            for (i in 0 until wsFilesArr.length()) {
                val obj = wsFilesArr.optJSONObject(i) ?: continue
                val safePath = MikuAgentWorkspace.sanitizeRelativePath(obj.optString("path", "")) ?: continue
                val content = obj.optString("content", "")
                add(
                    WorkspaceFile(
                        path = safePath,
                        content = content,
                        language = obj.optString("language", MikuAgentWorkspace.inferLanguageFromPath(safePath)),
                        sizeBytes = content.toByteArray(Charsets.UTF_8).size.toLong(),
                        syncedToLocalFolder = false,
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val wsDepsArr = root.optJSONArray("workspaceDependencies") ?: JSONArray()
        val workspaceDeps = buildList {
            for (i in 0 until wsDepsArr.length()) {
                val obj = wsDepsArr.optJSONObject(i) ?: continue
                val pkg = MikuAgentWorkspace.sanitizePackageName(obj.optString("name", "")) ?: continue
                val mgr = obj.optString("manager", "pip").trim().lowercase()
                    .takeIf { it in setOf("npm", "pip", "gradle", "maven", "cargo") } ?: "pip"
                add(
                    WorkspaceDependency(
                        manager = mgr,
                        name = pkg,
                        addedAt = obj.optLong("addedAt", System.currentTimeMillis())
                    )
                )
            }
        }

        return ParsedBackupData(
            conversations = conversations,
            messages = messages,
            studioOutputs = studioOutputs,
            skills = skills,
            artifacts = artifacts,
            projects = projects,
            workspaceFiles = workspaceFiles,
            workspaceDependencies = workspaceDeps,
            summary = BackupSummary(
                conversationCount = conversations.size,
                messageCount = messages.size,
                studioOutputCount = studioOutputs.size,
                skillCount = skills.size,
                artifactCount = artifacts.size,
                projectCount = projects.size,
                workspaceFileCount = workspaceFiles.size,
                workspaceDependencyCount = workspaceDeps.size
            ),
            exportedAt = root.optLong("exportedAt", 0L)
        )
    }

    suspend fun importBackupJson(rawJson: String): BackupSummary {
        val parsed = parseBackupJson(rawJson)
        dao.restoreBackup(
            conversations = parsed.conversations,
            messages = parsed.messages,
            studioOutputs = parsed.studioOutputs,
            skills = parsed.skills,
            artifacts = parsed.artifacts,
            projects = parsed.projects
        )
        if (parsed.workspaceFiles.isNotEmpty()) {
            parsed.workspaceFiles.forEach { wf ->
                MikuAgentWorkspace.writeToAppPrivate(appContext, wf.path, wf.content)
            }
        }
        if (parsed.workspaceDependencies.isNotEmpty()) {
            val merged = (loadWorkspaceDependencies() + parsed.workspaceDependencies)
                .distinctBy { "${it.manager}:${it.name}" }
            saveWorkspaceDependencies(merged)
        }
        return parsed.summary
    }

    // AI Passthrough
    fun streamChatReply(
        prompt: String,
        history: List<ChatMessage>,
        persona: AiPersona,
        mode: ResponseMode,
        language: AppLanguage,
        profile: StudentProfile,
        imageUris: List<String>,
        webSearchMode: WebSearchMode,
        activeSkills: List<SkillFile> = emptyList(),
        codingMode: CodingAgentMode = CodingAgentMode.REQUEST,
        workspaceContext: String = ""
    ): Flow<AiStreamEvent> = aiRepository.streamChatReply(
        prompt = prompt,
        history = history,
        persona = persona,
        mode = mode,
        language = language,
        profile = profile,
        imageUris = imageUris,
        webSearchMode = webSearchMode,
        activeSkills = activeSkills,
        codingMode = codingMode,
        workspaceContext = workspaceContext
    )

    suspend fun runStudioTool(
        template: StudioTemplate,
        input: String,
        option: String,
        persona: AiPersona,
        language: AppLanguage,
        activeSkills: List<SkillFile> = emptyList()
    ): String = aiRepository.generateStudioOutput(template, input, option, persona, language, activeSkills)

    suspend fun generateSkillDraft(
        goal: String,
        persona: AiPersona,
        language: AppLanguage
    ): SkillFileDraft = aiRepository.generateSkillDraft(goal, persona, language)

    // JSON helpers
    private fun encodeSources(list: List<SourceLink>): String {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("title", it.title).put("url", it.url)) }
        return arr.toString()
    }

    private fun decodeSources(raw: String): List<SourceLink> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isNotBlank()) add(SourceLink(obj.optString("title", url), url))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeStrings(list: List<String>): String = JSONArray(list).toString()

    private fun decodeStrings(raw: String): List<String> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i)
                    if (item.isNotBlank()) add(item)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun PersonaEntity.toDomain() = AiPersona(
        id = id,
        name = name,
        role = role,
        systemPrompt = systemPrompt,
        accentHex = accentHex,
        isBuiltIn = isBuiltIn,
        createdAt = createdAt
    )

    private fun AiPersona.toEntity() = PersonaEntity(
        id = id,
        name = name,
        role = role,
        systemPrompt = systemPrompt,
        accentHex = accentHex,
        isBuiltIn = isBuiltIn,
        createdAt = createdAt
    )

    private fun ConversationEntity.toDomain() = Conversation(
        id = id,
        title = title,
        personaId = personaId,
        topic = topic,
        isPinned = isPinned,
        preview = preview,
        messageCount = messageCount,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun Conversation.toEntity() = ConversationEntity(
        id = id,
        title = title,
        personaId = personaId,
        topic = topic,
        isPinned = isPinned,
        preview = preview,
        messageCount = messageCount,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun MessageEntity.toDomain() = ChatMessage(
        id = id,
        conversationId = conversationId,
        role = MessageRole.entries.firstOrNull { it.name == role } ?: MessageRole.USER,
        content = content,
        imageUris = decodeStrings(imageUrisJson),
        sources = decodeSources(sourcesJson),
        topic = topic,
        followUps = decodeStrings(followUpsJson),
        feedback = feedback,
        isError = isError,
        personaName = personaName,
        modeLabel = modeLabel,
        isSampleOutput = isSampleOutput,
        createdAt = createdAt
    )

    private fun ChatMessage.toEntity() = MessageEntity(
        id = id,
        conversationId = conversationId,
        role = role.name,
        content = content,
        imageUrisJson = encodeStrings(imageUris),
        sourcesJson = encodeSources(sources),
        topic = topic,
        followUpsJson = encodeStrings(followUps),
        feedback = feedback,
        isError = isError,
        personaName = personaName,
        modeLabel = modeLabel,
        isSampleOutput = isSampleOutput,
        createdAt = createdAt
    )

    private fun StudioOutputEntity.toDomain() = StudioOutput(
        id = id,
        templateId = templateId,
        templateTitle = templateTitle,
        category = category,
        inputSummary = inputSummary,
        optionSelected = optionSelected,
        outputText = outputText,
        isPinned = isPinned,
        isSampleOutput = isSampleOutput,
        createdAt = createdAt
    )

    private fun StudioOutput.toEntity() = StudioOutputEntity(
        id = id,
        templateId = templateId,
        templateTitle = templateTitle,
        category = category,
        inputSummary = inputSummary,
        optionSelected = optionSelected,
        outputText = outputText,
        isPinned = isPinned,
        isSampleOutput = isSampleOutput,
        createdAt = createdAt
    )

    private fun SkillEntity.toDomain() = SkillFile(
        id = id,
        name = name,
        description = description,
        instructions = instructions,
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn,
        updatedAt = updatedAt
    )

    private fun SkillFile.toEntity() = SkillEntity(
        id = id,
        name = name,
        description = description,
        instructions = instructions,
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn,
        updatedAt = updatedAt
    )

    private fun ArtifactEntity.toDomain() = ArtifactItem(
        id = id,
        title = title,
        kind = ArtifactKind.entries.firstOrNull { it.name == kind } ?: ArtifactKind.CODE,
        filePath = filePath,
        sourceCode = sourceCode,
        mimeType = mimeType,
        width = width,
        height = height,
        durationSec = durationSec,
        fileSizeBytes = fileSizeBytes,
        conversationId = conversationId,
        isPinned = isPinned,
        createdAt = createdAt
    )

    private fun ArtifactItem.toEntity() = ArtifactEntity(
        id = id,
        title = title,
        kind = kind.name,
        filePath = filePath,
        sourceCode = sourceCode,
        mimeType = mimeType,
        width = width,
        height = height,
        durationSec = durationSec,
        fileSizeBytes = fileSizeBytes,
        conversationId = conversationId,
        isPinned = isPinned,
        createdAt = createdAt
    )

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_WEB_SEARCH_MODE = "web_search_mode"
        private const val KEY_RESPONSE_MODE = "response_mode"
        private const val KEY_CODING_AGENT_MODE = "coding_agent_mode"
        private const val KEY_WORKSPACE_FOLDER_URI = "workspace_folder_uri"
        private const val KEY_WORKSPACE_DEPS = "workspace_dependencies_json"
        private const val KEY_ACTIVE_PERSONA = "active_persona_id"
        private const val KEY_STUDENT_PROFILE = "student_profile_json"
        private const val KEY_GUEST_AI_USED_MS = "guest_ai_used_ms"
        private const val KEY_GUEST_AI_USED_COUNT = "guest_ai_used_count"
        private const val KEY_GUEST_AI_WINDOW_START_MS = "guest_ai_window_start_ms"
        private const val KEY_DRIVE_AUTO_BACKUP_ENABLED = "drive_auto_backup_enabled"
        private const val KEY_DRIVE_AUTO_BACKUP_INTERVAL = "drive_auto_backup_interval"
        private const val KEY_DRIVE_LAST_BACKUP_AT_MS = "drive_last_backup_at_ms"
        private const val KEY_DRIVE_AUTO_BACKUP_PENDING = "drive_auto_backup_pending"
        private const val KEY_BACKGROUND_TASKS_ENABLED = "bg_tasks_enabled"
        private const val KEY_KEEP_ALIVE_WHEN_IDLE = "bg_keep_alive_when_idle"
        private const val KEY_LAST_ACTIVE_CONVERSATION_ID = "last_active_conversation_id"
        private const val KEY_LEGAL_TERMS_ACCEPTED = "legal_terms_accepted_v1"
    }
}
