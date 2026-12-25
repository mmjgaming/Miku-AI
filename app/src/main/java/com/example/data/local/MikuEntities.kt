package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "personas")
data class PersonaEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String,
    val systemPrompt: String,
    val accentHex: Long,
    val isBuiltIn: Boolean,
    val createdAt: Long
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val personaId: String,
    val topic: String,
    val isPinned: Boolean,
    val preview: String,
    val messageCount: Int,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val imageUrisJson: String,
    val sourcesJson: String,
    val topic: String,
    val followUpsJson: String,
    val feedback: String,
    val isError: Boolean,
    val personaName: String,
    val modeLabel: String,
    val isSampleOutput: Boolean,
    val createdAt: Long
)

@Entity(tableName = "studio_outputs")
data class StudioOutputEntity(
    @PrimaryKey val id: String,
    val templateId: String,
    val templateTitle: String,
    val category: String,
    val inputSummary: String,
    val optionSelected: String,
    val outputText: String,
    val isPinned: Boolean,
    val isSampleOutput: Boolean,
    val createdAt: Long
)

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val instructions: String,
    val isEnabled: Boolean,
    val isBuiltIn: Boolean,
    val updatedAt: Long
)

@Entity(tableName = "artifacts")
data class ArtifactEntity(
    @PrimaryKey val id: String,
    val title: String,
    val kind: String,
    val filePath: String,
    val sourceCode: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val durationSec: Float,
    val fileSizeBytes: Long,
    val conversationId: String,
    val isPinned: Boolean,
    val createdAt: Long
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val customInstructions: String,
    val installedSkillIdsJson: String,
    val createdAt: Long,
    val updatedAt: Long
)

