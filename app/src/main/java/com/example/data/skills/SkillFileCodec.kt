package com.example.data.skills

import com.example.data.ai.AiSecurity
import com.example.data.model.SkillFile
import org.json.JSONObject
import java.util.Locale

data class SkillFileDraft(
    val name: String,
    val description: String,
    val instructions: String
)

object SkillFileCodec {

    fun toSkillMarkdown(skill: SkillFile): String {
        val safeName = skill.name.trim().replace("\n", " ")
        val safeDesc = skill.description.trim().replace("\n", " ")
        val body = skill.instructions.trim()
        return buildString {
            append("---\n")
            append("name: ").append(safeName).append('\n')
            if (safeDesc.isNotBlank()) {
                append("description: ").append(safeDesc).append('\n')
            }
            append("---\n\n")
            append(body)
            append('\n')
        }
    }

    fun suggestedFileName(skillName: String): String {
        val slug = skillName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(36)
            .ifBlank { "custom-skill" }
        return "$slug-SKILL.md"
    }

    fun parseImportedText(rawText: String, fallbackFileName: String = "Imported Skill"): SkillFileDraft {
        val normalized = AiSecurity.stripUnsafeControlChars(rawText.replace("\r\n", "\n")).trim()
        if (normalized.isBlank()) {
            throw IllegalArgumentException("Selected skill file is empty.")
        }

        // 1. Try JSON format first
        if (normalized.startsWith("{")) {
            val jsonDraft = parseJsonDraft(normalized)
            if (jsonDraft != null) return jsonDraft
        }

        // 2. Try YAML frontmatter (--- ... ---)
        val frontmatterRegex = Regex("^---\\s*\\n([\\s\\S]*?)\\n---\\s*\\n?([\\s\\S]*)$")
        val match = frontmatterRegex.find(normalized)
        if (match != null) {
            val header = match.groupValues[1]
            val body = match.groupValues[2].trim()
            var fmName = ""
            var fmDesc = ""
            header.lines().forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim().lowercase(Locale.US)
                    val value = line.substring(idx + 1).trim()
                        .removeSurrounding("\"")
                        .removeSurrounding("'")
                    when (key) {
                        "name", "title" -> if (value.isNotBlank()) fmName = value
                        "description", "summary" -> if (value.isNotBlank()) fmDesc = value
                    }
                }
            }
            val cleanName = fmName.ifBlank { cleanFileStem(fallbackFileName) }
            val cleanBody = AiSecurity.sanitizeSkillContent(body.ifBlank { normalized })
            val cleanDesc = fmDesc.ifBlank { firstMeaningfulLine(cleanBody).take(140) }
            return SkillFileDraft(
                name = AiSecurity.sanitizeSkillContent(cleanName, AiSecurity.MAX_SKILL_NAME_CHARS),
                description = AiSecurity.sanitizeSkillContent(cleanDesc, AiSecurity.MAX_SKILL_DESC_CHARS),
                instructions = cleanBody
            )
        }

        // 3. Plain Markdown / Text
        val lines = normalized.lines()
        val firstHeading = lines.firstOrNull { it.trim().startsWith("#") }
            ?.trim()
            ?.trimStart('#')
            ?.trim()
        val resolvedName = firstHeading?.takeIf { it.isNotBlank() } ?: cleanFileStem(fallbackFileName)
        val resolvedDesc = firstMeaningfulLine(
            lines.filterNot { it.trim().startsWith("#") }.joinToString("\n")
        ).ifBlank { "Custom Markdown skill instructions" }

        return SkillFileDraft(
            name = AiSecurity.sanitizeSkillContent(resolvedName, AiSecurity.MAX_SKILL_NAME_CHARS),
            description = AiSecurity.sanitizeSkillContent(resolvedDesc, AiSecurity.MAX_SKILL_DESC_CHARS),
            instructions = AiSecurity.sanitizeSkillContent(normalized)
        )
    }

    fun parseAiSkillDraftResponse(rawText: String, fallbackGoal: String): SkillFileDraft {
        val trimmed = rawText.trim()
        // Check fenced ```miku-skill, ```skill, ```json, or ```markdown blocks
        val fenceRegex = Regex("```(?:miku-skill|skill|json|markdown|md)?\\s*\\n([\\s\\S]*?)\\n```", RegexOption.IGNORE_CASE)
        val fenced = fenceRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        val candidate = fenced ?: trimmed

        parseJsonDraft(candidate)?.let { return it }

        val firstBrace = candidate.indexOf('{')
        val lastBrace = candidate.lastIndexOf('}')
        if (firstBrace in 0 until lastBrace) {
            parseJsonDraft(candidate.substring(firstBrace, lastBrace + 1))?.let { return it }
        }

        return parseImportedText(candidate, fallbackGoal.take(40).ifBlank { "AI Skill" })
    }

    fun parseJsonDraft(rawJson: String): SkillFileDraft? {
        return try {
            val obj = JSONObject(rawJson.trim())
            val name = obj.optString("name").ifBlank { obj.optString("title") }.trim()
            val description = obj.optString("description").ifBlank { obj.optString("summary") }.trim()
            val instructions = obj.optString("instructions")
                .ifBlank { obj.optString("prompt") }
                .ifBlank { obj.optString("content") }
                .trim()
            if (name.isBlank() && instructions.isBlank()) return null
            SkillFileDraft(
                name = AiSecurity.sanitizeSkillContent(name.ifBlank { "Custom Skill" }, AiSecurity.MAX_SKILL_NAME_CHARS),
                description = AiSecurity.sanitizeSkillContent(
                    description.ifBlank { firstMeaningfulLine(instructions).take(140) },
                    AiSecurity.MAX_SKILL_DESC_CHARS
                ),
                instructions = AiSecurity.sanitizeSkillContent(instructions.ifBlank { description })
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun cleanFileStem(fileName: String): String {
        return fileName
            .substringAfterLast('/')
            .substringBeforeLast('.')
            .removeSuffix("-SKILL")
            .removeSuffix("_SKILL")
            .removeSuffix(".skill")
            .replace('-', ' ')
            .replace('_', ' ')
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            .ifBlank { "Custom Skill" }
    }

    private fun firstMeaningfulLine(text: String): String {
        return text.lines()
            .map { it.trim().trimStart('#', '-', '*', ' ') }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
            .take(140)
    }
}
