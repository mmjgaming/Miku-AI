package com.example.data.ai

import com.example.data.model.AiPersona
import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.ResponseMode
import com.example.data.model.SkillFile
import com.example.data.model.SourceLink
import com.example.data.model.StudentProfile
import com.example.data.model.StudioTemplate
import com.example.data.model.WebSearchMode
import com.example.data.skills.SkillFileDraft
import kotlinx.coroutines.flow.Flow

sealed interface AiStreamEvent {
    data class Activity(val message: String) : AiStreamEvent
    data class SourcesFound(val sources: List<SourceLink>) : AiStreamEvent
    data class Token(val fullText: String) : AiStreamEvent
    data object Done : AiStreamEvent
}

interface AiRepository {
    val isLiveAiEnabled: Boolean
    val activeModelName: String
    val isWebSearchConfigured: Boolean
    val webSearchProviderLabel: String

    fun streamChatReply(
        prompt: String,
        history: List<ChatMessage>,
        persona: AiPersona,
        mode: ResponseMode,
        language: AppLanguage,
        profile: StudentProfile,
        imageUris: List<String> = emptyList(),
        webSearchMode: WebSearchMode = WebSearchMode.AUTO,
        activeSkills: List<SkillFile> = emptyList(),
        codingMode: com.example.data.model.CodingAgentMode = com.example.data.model.CodingAgentMode.REQUEST,
        workspaceContext: String = ""
    ): Flow<AiStreamEvent>

    suspend fun generateStudioOutput(
        template: StudioTemplate,
        input: String,
        selectedOption: String,
        persona: AiPersona,
        language: AppLanguage,
        activeSkills: List<SkillFile> = emptyList()
    ): String

    suspend fun generateSkillDraft(
        goal: String,
        persona: AiPersona,
        language: AppLanguage
    ): SkillFileDraft
}
