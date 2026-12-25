package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MikuDao {
    // Personas
    @Query("SELECT * FROM personas ORDER BY isBuiltIn DESC, createdAt ASC")
    fun observePersonas(): Flow<List<PersonaEntity>>

    @Query("SELECT COUNT(*) FROM personas")
    suspend fun getPersonaCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersona(persona: PersonaEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPersonas(personas: List<PersonaEntity>)

    @Query("DELETE FROM personas WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomPersona(id: String)

    // Conversations
    @Query("SELECT * FROM conversations ORDER BY isPinned DESC, updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversation(id: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: ConversationEntity)

    @Update
    suspend fun updateConversation(conversation: ConversationEntity)

    @Query("UPDATE conversations SET isPinned = :pinned WHERE id = :id")
    suspend fun setConversationPinned(id: String, pinned: Boolean)

    @Query("UPDATE conversations SET preview = :preview, messageCount = :count, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateConversationSummary(id: String, preview: String, count: Int, updatedAt: Long)

    @Query("UPDATE conversations SET title = :title WHERE id = :id")
    suspend fun updateConversationTitle(id: String, title: String)

    @Query("UPDATE conversations SET topic = :topic WHERE id = :id")
    suspend fun updateConversationTopic(id: String, topic: String)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("DELETE FROM conversations")
    suspend fun clearAllConversations()

    // Messages
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :conversationId")
    suspend fun getMessageCount(conversationId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity)

    @Query("UPDATE messages SET feedback = :feedback WHERE id = :id")
    suspend fun updateMessageFeedback(id: String, feedback: String)

    @Query("UPDATE messages SET content = :content WHERE id = :id")
    suspend fun updateMessageContent(id: String, content: String)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessage(id: String)

    // Studio Outputs
    @Query("SELECT * FROM studio_outputs ORDER BY isPinned DESC, createdAt DESC")
    fun observeStudioOutputs(): Flow<List<StudioOutputEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudioOutput(output: StudioOutputEntity)

    @Query("UPDATE studio_outputs SET isPinned = :pinned WHERE id = :id")
    suspend fun setStudioOutputPinned(id: String, pinned: Boolean)

    @Query("DELETE FROM studio_outputs WHERE id = :id")
    suspend fun deleteStudioOutput(id: String)

    @Query("DELETE FROM studio_outputs")
    suspend fun clearAllStudioOutputs()

    // Backup & Restore snapshots
    @Query("SELECT * FROM conversations ORDER BY createdAt ASC")
    suspend fun getAllConversationsOnce(): List<ConversationEntity>

    @Query("SELECT * FROM messages ORDER BY createdAt ASC")
    suspend fun getAllMessagesOnce(): List<MessageEntity>

    @Query("SELECT * FROM studio_outputs ORDER BY createdAt ASC")
    suspend fun getAllStudioOutputsOnce(): List<StudioOutputEntity>

    // Skill Files
    @Query("SELECT * FROM skills ORDER BY isEnabled DESC, isBuiltIn ASC, updatedAt DESC")
    fun observeSkills(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills ORDER BY updatedAt DESC")
    suspend fun getAllSkillsOnce(): List<SkillEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkill(skill: SkillEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSkillsIgnore(skills: List<SkillEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkillsReplace(skills: List<SkillEntity>)

    @Query("UPDATE skills SET isEnabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setSkillEnabled(id: String, enabled: Boolean, updatedAt: Long)

    @Query("DELETE FROM skills WHERE id = :id")
    suspend fun deleteSkill(id: String)

    // Artifacts (saved videos, images, and code creations)
    @Query("SELECT * FROM artifacts ORDER BY isPinned DESC, createdAt DESC")
    fun observeArtifacts(): Flow<List<ArtifactEntity>>

    @Query("SELECT * FROM artifacts ORDER BY createdAt DESC")
    suspend fun getAllArtifactsOnce(): List<ArtifactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArtifact(artifact: ArtifactEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArtifacts(artifacts: List<ArtifactEntity>)

    @Query("UPDATE artifacts SET isPinned = :pinned WHERE id = :id")
    suspend fun setArtifactPinned(id: String, pinned: Boolean)

    @Query("DELETE FROM artifacts WHERE id = :id")
    suspend fun deleteArtifact(id: String)

    @Query("DELETE FROM artifacts")
    suspend fun clearAllArtifacts()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversations(conversations: List<ConversationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<MessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudioOutputs(outputs: List<StudioOutputEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProjects(projects: List<ProjectEntity>)

    // Projects
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    suspend fun getAllProjectsOnce(): List<ProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProject(id: String)

    @Query("UPDATE projects SET customInstructions = :instructions, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProjectInstructions(id: String, instructions: String, updatedAt: Long)

    @Query("UPDATE projects SET installedSkillIdsJson = :skillsJson, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProjectSkills(id: String, skillsJson: String, updatedAt: Long)

    @Transaction
    suspend fun restoreBackup(
        conversations: List<ConversationEntity>,
        messages: List<MessageEntity>,
        studioOutputs: List<StudioOutputEntity>,
        skills: List<SkillEntity> = emptyList(),
        artifacts: List<ArtifactEntity> = emptyList(),
        projects: List<ProjectEntity> = emptyList()
    ) {
        if (conversations.isNotEmpty()) {
            insertConversations(conversations)
        }
        val validConvIds = conversations.map { it.id }.toSet()
        val safeMessages = messages.filter { it.conversationId in validConvIds }
        if (safeMessages.isNotEmpty()) {
            insertMessages(safeMessages)
        }
        if (studioOutputs.isNotEmpty()) {
            insertStudioOutputs(studioOutputs)
        }
        if (skills.isNotEmpty()) {
            insertSkillsReplace(skills)
        }
        if (artifacts.isNotEmpty()) {
            insertArtifacts(artifacts)
        }
        if (projects.isNotEmpty()) {
            insertProjects(projects)
        }
    }
}
