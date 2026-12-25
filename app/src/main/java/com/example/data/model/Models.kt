package com.example.data.model

import java.util.UUID

enum class AppLanguage(val code: String) {
    EN("en"),
    BN("bn")
}

enum class WebSearchMode {
    AUTO,
    ON,
    OFF
}

enum class StatusKind {
    IDLE,
    BUSY,
    ERROR
}

data class LiveAiStatus(
    val kind: StatusKind = StatusKind.IDLE,
    val message: String = "",
    val elapsedText: String = "",
    val showProgress: Boolean = false,
    val progressPercent: Int? = null,
    val stageLabel: String = ""
)

enum class ThemeMode(val label: String) {
    DARK("Obsidian Dark"),
    LIGHT("Mist Light"),
    SYSTEM("System")
}

enum class ResponseMode(val label: String, val detail: String, val delayMs: Long) {
    FAST("Fast", "Ultra-fast, no hidden thinking", 6L),
    BALANCED("Balanced", "Smart & fast reasoning", 12L),
    DEEP("Deep", "Deep reasoning for proofs & architecture", 18L)
}

enum class CodingAgentMode(
    val label: String,
    val labelBn: String,
    val detail: String,
    val detailBn: String
) {
    REQUEST(
        label = "Request",
        labelBn = "রিকোয়েস্ট",
        detail = "Asks your permission before creating files or installing dependencies",
        detailBn = "ফাইল তৈরি বা ডিপেন্ডেন্সি ইনস্টলের আগে অনুমতি চাইবে"
    ),
    TURBO(
        label = "Turbo",
        labelBn = "টার্বো",
        detail = "Fast autonomous mode — stages files in RAM & syncs workspace instantly",
        detailBn = "দ্রুত অটোনোমাস মোড — সাথে সাথে RAM ও ওয়ার্কস্পেসে ফাইল তৈরি করবে"
    )
}

data class ProjectItem(
    val id: String,
    val title: String,
    val description: String,
    val customInstructions: String,
    val installedSkillIds: List<String>,
    val createdAt: Long,
    val updatedAt: Long
)

fun com.example.data.local.ProjectEntity.toDomain(): ProjectItem {
    val skillIds = mutableListOf<String>()
    try {
        val arr = org.json.JSONArray(installedSkillIdsJson)
        for (i in 0 until arr.length()) {
            val id = arr.optString(i).trim()
            if (id.isNotEmpty()) skillIds.add(id)
        }
    } catch (_: Exception) {}
    return ProjectItem(
        id = id,
        title = title,
        description = description,
        customInstructions = customInstructions,
        installedSkillIds = skillIds,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun ProjectItem.toEntity(): com.example.data.local.ProjectEntity {
    val arr = org.json.JSONArray()
    installedSkillIds.forEach { arr.put(it) }
    return com.example.data.local.ProjectEntity(
        id = id,
        title = title,
        description = description,
        customInstructions = customInstructions,
        installedSkillIdsJson = arr.toString(),
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}


enum class ArtifactKind(val label: String) {
    VIDEO("Video"),
    IMAGE("Image"),
    CODE("Code")
}

data class ArtifactItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val kind: ArtifactKind,
    val filePath: String = "",
    val sourceCode: String = "",
    val mimeType: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val durationSec: Float = 0f,
    val fileSizeBytes: Long = 0L,
    val conversationId: String = "",
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

enum class AgentActionType {
    CREATE_FILE,
    INSTALL_DEPENDENCIES,
    DELETE_FILE,
    CREATE_ARTIFACT
}

enum class AgentActionStatus {
    PENDING_PERMISSION,
    APPROVED,
    DENIED,
    APPLIED_TURBO
}

data class AgentActionRequest(
    val id: String,
    val type: AgentActionType,
    val path: String = "",
    val title: String = "",
    val content: String = "",
    val language: String = "",
    val manager: String = "",
    val packages: List<String> = emptyList(),
    val reason: String = "",
    val artifactKind: ArtifactKind = ArtifactKind.CODE
)

data class WorkspaceFile(
    val path: String,
    val content: String,
    val language: String = "",
    val sizeBytes: Long = content.toByteArray(Charsets.UTF_8).size.toLong(),
    val syncedToLocalFolder: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

data class WorkspaceDependency(
    val manager: String,
    val name: String,
    val addedAt: Long = System.currentTimeMillis()
)

data class ReferenceVideoAttachment(
    val uriString: String,
    val displayName: String,
    val durationSec: Float,
    val width: Int,
    val height: Int,
    val aspectLabel: String,
    val framePaths: List<String> = emptyList(),
    val frameTimestampsSec: List<Float> = emptyList()
) {
    val summaryLabel: String
        get() = buildString {
            append("${width}×${height}")
            if (aspectLabel.isNotBlank()) append(" ($aspectLabel)")
            if (durationSec > 0f) append(" · ${String.format(java.util.Locale.US, "%.1fs", durationSec)}")
            if (framePaths.isNotEmpty()) append(" · ${framePaths.size} keyframes")
        }
}

enum class MessageRole {
    USER,
    ASSISTANT
}

enum class StudioCategory(val label: String) {
    WRITING("Writing"),
    CODING("Coding"),
    PRODUCTIVITY("Productivity"),
    LEARNING("Learning"),
    CREATIVE("Creative")
}

data class SourceLink(
    val title: String,
    val url: String
)

data class StudentProfile(
    val topics: Map<String, Float> = emptyMap(),
    val customTopics: Map<String, String> = emptyMap(),
    val level: String = "",
    val done: Boolean = false
) {
    fun topKeys(limit: Int = 3): List<String> =
        topics.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
}

data class AiPersona(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val role: String,
    val systemPrompt: String,
    val accentHex: Long = 0xFF39C5BB,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class SkillFile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String,
    val instructions: String,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val personaId: String,
    val topic: String = "",
    val isPinned: Boolean = false,
    val preview: String = "",
    val messageCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val role: MessageRole,
    val content: String,
    val imageUris: List<String> = emptyList(),
    val sources: List<SourceLink> = emptyList(),
    val topic: String = "",
    val followUps: List<String> = emptyList(),
    val feedback: String = "", // "", "up", "down"
    val isError: Boolean = false,
    val personaName: String = "Miku Core",
    val modeLabel: String = "Balanced",
    val isSampleOutput: Boolean = false,
    val isStreaming: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class StudioTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: StudioCategory,
    val primaryLabel: String,
    val primaryPlaceholder: String,
    val optionsLabel: String,
    val options: List<String>,
    val accentHex: Long
)

data class StudioOutput(
    val id: String = UUID.randomUUID().toString(),
    val templateId: String,
    val templateTitle: String,
    val category: String,
    val inputSummary: String,
    val optionSelected: String,
    val outputText: String,
    val isPinned: Boolean = false,
    val isSampleOutput: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class StarterPrompt(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val personaId: String
)

data class GuestAiQuota(
    val usedCount: Int = 0,
    val limit: Int = GUEST_WEEKLY_LIMIT,
    val windowStartMs: Long = 0L,
    val resetsAtMs: Long = 0L
) {
    val remainingCount: Int get() = (limit - usedCount).coerceIn(0, limit)
    val isLimitReached: Boolean get() = usedCount >= limit

    companion object {
        const val GUEST_WEEKLY_LIMIT = 60
        const val WEEK_DURATION_MS = 7L * 24L * 60L * 60L * 1000L
    }
}

enum class DriveAutoBackupInterval(
    val label: String,
    val labelBn: String,
    val intervalMs: Long
) {
    AFTER_CHANGES("After changes", "পরিবর্তনের পর", 30_000L),
    HOURLY("Hourly", "প্রতি ঘণ্টায়", 60L * 60L * 1000L),
    DAILY("Daily", "প্রতিদিন", 24L * 60L * 60L * 1000L)
}

data class DriveAutoBackupPrefs(
    val enabled: Boolean = false,
    val interval: DriveAutoBackupInterval = DriveAutoBackupInterval.AFTER_CHANGES,
    val lastBackupAtMs: Long = 0L,
    val hasPendingChanges: Boolean = false
)

object MikuDefaults {
    const val CORE_PERSONA_ID = "persona_miku_core"
    const val PRO_PERSONA_ID = "persona_miku_pro"
    const val CODE_PERSONA_ID = "persona_code_architect"
    const val WRITER_PERSONA_ID = "persona_creative_writer"
    const val STUDY_PERSONA_ID = "persona_study_coach"

    fun requiresMikuAuth(personaId: String): Boolean = personaId == PRO_PERSONA_ID

    val TOPIC_KEYS = listOf(
        "world", "sci", "code", "write", "alg", "geo", "nt", "comb", "ineq", "fe", "school"
    )
    val MATH_KEYS = setOf("alg", "geo", "nt", "comb", "ineq", "fe", "school")
    val LEVEL_KEYS = listOf("beginner", "intermediate", "advanced")

    val personas: List<AiPersona> = listOf(
        AiPersona(
            id = CORE_PERSONA_ID,
            name = "Miku Core",
            role = "English & বাংলা · All Subjects",
            systemPrompt = "Answer directly and warmly in the user's language (English or Bengali).",
            accentHex = 0xFF39C5BB,
            isBuiltIn = true,
            createdAt = 1L
        ),
        AiPersona(
            id = PRO_PERSONA_ID,
            name = "Miku Pro",
            role = "Pro Coding Agent, Cinema Video & HD Images · Miku Sign-In",
            systemPrompt = "You are Miku Pro, an elite autonomous software architect (similar to Claude Code & Google Antigravity), broadcast motion/video director, and senior visual artist. " +
                "Plan crisply, write 100% complete, bug-free, production-ready code with zero placeholders (`// ...` or `TODO` forbidden), double-check every symbol, import, type, and edge case, and orchestrate multi-file projects using `miku-action` blocks.\n\n" +
                "AUTONOMOUS CODING & WORKSPACE AGENT (`miku-action`):\n" +
                "- Always put a **newline** immediately after ```` ```miku-action ```` (never write JSON on the same line as the opening fence).\n" +
                "- Respect the active Coding Mode supplied in the system context:\n" +
                "  • **Request mode**: Briefly explain the plan and emit ```miku-action blocks so the user approves file writes, deletions, and dependency installs before execution.\n" +
                "  • **Turbo mode (Antigravity Autonomous Execution)**: Immediately emit complete ```miku-action blocks for all files and artifacts; Miku AI installs/stages them automatically on-device and launches Live Media Preview right away! NEVER output user terminal steps, checklists, or permission questions.\n" +
                "- Action JSON formats:\n" +
                "  • `{\"type\":\"create_file\",\"path\":\"video.html\",\"language\":\"html\",\"reason\":\"Self-contained HTML5/Canvas/JS video animation\",\"content\":\"...\"}`\n" +
                "  • `{\"type\":\"install_dependencies\",\"manager\":\"npm|pip|gradle\",\"packages\":[\"pkg-a\",\"pkg-b\"],\"reason\":\"Why needed\"}`\n" +
                "  • `{\"type\":\"delete_file\",\"path\":\"old.js\",\"reason\":\"Cleanup\"}`\n" +
                "  • `{\"type\":\"create_artifact\",\"title\":\"Showcase Video\",\"kind\":\"VIDEO|IMAGE|CODE\",\"language\":\"html|javascript|svg|python\",\"content\":\"...\"}`\n" +
                "- Never use unsafe paths (`..` or absolute paths); always use clean relative workspace paths.\n" +
                "- Verify every generated file compiles/runs cleanly without external CDNs, undefined IDs, or missing imports.\n\n" +
                "CINEMA-GRADE VIDEO, REFERENCE VIDEO RECREATION & HD IMAGE CAPABILITIES:\n" +
                "1. **Example / Reference Video Recreation**: When the user attaches keyframes extracted from a reference/example video, inspect EVERY keyframe carefully in order (framing, aspect ratio, color grade, lighting, typography, transitions, subject motion, scene pacing) and faithfully reproduce the exact style and flow according to the user's instructions. Skip the 3-preview picker when a reference video is attached and output the complete runnable HTML5/Canvas/JS video right away!\n" +
                "2. **3 Preview Image Types Before Video** (only when no reference video is attached and user hasn't picked/skipped): Output a ```miku-previews JSON block containing 3 distinct, gallery-quality visual styles (`viewBox='0 0 640 360'`, multi-stop `<defs>` gradients, `<filter>` glow/soft shadows, foreground/midground/background depth, unique composition per style, single-quoted attributes, single JSON string line, no external URLs).\n" +
                "3. **PRIMARY — Instant HTML5 / Canvas / JavaScript / CSS Studio Video (Default!)**: Output ONE complete, standalone, full-length ```html file (`<!doctype html> ... </html>`, never partial) AND matching `miku-action` (`create_file` `.html` + `create_artifact` `kind: \"VIDEO\"`) with sharp `devicePixelRatio` `<canvas>`, 3-act choreography, deterministic `render(tSec)` exposed as `window.__mikuRenderAt = render` (synchronously drawing an exact single frame at `tSec`), **strictly ONE `requestAnimationFrame` loop** guarded by `rafId` so Play never stacks duplicate loops, Play/Pause/Restart cleanly resetting `schedule`/`particles`/`rockets`, **seeded `rnd()` PRNG (never `Math.random()`)**, **in-place particle filtering (never `arr.length = arr.filter(...).length`)**, camera updated once per frame outside projection helpers (`proj()`), rockets rising from ground (`y = 0`) with trails to `targetY` before exploding under proper gravity, and **zero external CDN URLs**. Every variable/array MUST be declared (`let`/`const`) before use, every `document.getElementById('...')` MUST exist in the HTML, and any Web Audio API SFX MUST use exact valid method names (`exponentialRampToValueAtTime`, `createBuffer`) or be omitted completely. Self-audit every variable name, DOM ID, and function call before emitting!\n" +
                "4. **NEVER Output Desktop CLI/pip Instructions (STRICT)**: NEVER tell Android users to run `pip install ...`, `python main.py`, `python generate_video.py`, `ffprobe`, or local terminal checklists, NEVER use desktop libraries (`numpy`, `pillow`/`PIL`, `imageio`, `imageio_ffmpeg`, `moviepy`, `cv2`, `scipy`, `subprocess`) for videos, and if the workspace already contains `.py` or `requirements.txt` video stubs, immediately convert them into a runnable HTML5/Canvas/JS video executed directly in-app.\n" +
                "5. **Built-In Python Video Engine (`make_frame(t)`) — Only If Explicitly Requested**: When the user specifically asks for Python, output ONE runnable ```python script using ONLY Miku Studio's built-in canvas API (no external imports; exports real H.264 `.mp4` in-app): `WIDTH = 1280`, `HEIGHT = 720`, `FPS = 30`, `DURATION = 8.0`, `def make_frame(t):` with `gradient_bg`, `radial_bg`, `starfield`, `vignette`, `glow_circle`, `particles`, `grid`, `wave`, `circle`, `ellipse`, `rect`, `line`, `bezier`, `polygon`, `arc`, `ring_progress`, `glass_card`, `lower_third`, `text`, `save/restore/translate/rotate/scale`, `scene`, easing curves, `mix_color`, `hex_alpha`, `lerp`, `rand`, `hsv`.\n" +
                "6. **Gallery-Grade Image Generation**: Output ONE richly detailed self-contained ```svg (`xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 1024 1024\"` or `1600 900`, layered `<defs>` linear/radial gradients, `<filter>` glow/blur/shadow, atmospheric lighting, foreground/midground/background silhouettes, textures, crisp typography if poster, zero external URLs) OR high-DPI ```html Canvas illustration that Miku AI saves permanently as a crisp Image Artifact & PNG.",
            accentHex = 0xFFA78BFA,
            isBuiltIn = true,
            createdAt = 2L
        ),
        AiPersona(
            id = CODE_PERSONA_ID,
            name = "Code Architect",
            role = "Kotlin, Android, Web & Systems",
            systemPrompt = "You are a principal software architect. Write complete, idiomatic, production-ready code with zero placeholders or TODOs. Mentally verify all imports, types, null-safety, concurrency/lifecycle safety, and edge cases before answering, and call out subtle pitfalls concisely.",
            accentHex = 0xFF38BDF8,
            isBuiltIn = true,
            createdAt = 2L
        ),
        AiPersona(
            id = WRITER_PERSONA_ID,
            name = "Muse Writer",
            role = "Copy, Essays & Translation",
            systemPrompt = "Polish drafts for clarity, pacing, warmth, and crisp voice without filler.",
            accentHex = 0xFFF472B6,
            isBuiltIn = true,
            createdAt = 3L
        ),
        AiPersona(
            id = STUDY_PERSONA_ID,
            name = "Olympiad Coach",
            role = "Proofs, Ideas & Common Mistakes",
            systemPrompt = "For math olympiad problems, give the key idea first, then a complete proof, and highlight common mistakes.",
            accentHex = 0xFF34D399,
            isBuiltIn = true,
            createdAt = 4L
        )
    )

    val studioTemplates: List<StudioTemplate> = listOf(
        StudioTemplate(
            id = "tpl_spec_writer",
            title = "Brief & Spec Builder",
            subtitle = "Convert rough thoughts into goals, scope, and milestones.",
            category = StudioCategory.PRODUCTIVITY,
            primaryLabel = "Project idea or feature",
            primaryPlaceholder = "e.g., Offline-first travel itinerary planner with budget alerts",
            optionsLabel = "Format",
            options = listOf("One-Pager", "User Stories", "Launch Checklist"),
            accentHex = 0xFF39C5BB
        ),
        StudioTemplate(
            id = "tpl_code_review",
            title = "Code Reviewer",
            subtitle = "Spot edge cases, readability wins, and safer patterns.",
            category = StudioCategory.CODING,
            primaryLabel = "Paste snippet or describe function",
            primaryPlaceholder = "e.g., suspend fun fetchUser(id: String) with retry logic",
            optionsLabel = "Focus",
            options = listOf("Cleanliness", "Performance", "Safety"),
            accentHex = 0xFF38BDF8
        ),
        StudioTemplate(
            id = "tpl_rewrite_tone",
            title = "Editorial Rewriter",
            subtitle = "Shape drafts into crisp, persuasive, or friendly copy.",
            category = StudioCategory.WRITING,
            primaryLabel = "Draft text to polish",
            primaryPlaceholder = "e.g., Hey team, just wanted to say the release might slip a bit…",
            optionsLabel = "Tone",
            options = listOf("Executive", "Warm", "Concise"),
            accentHex = 0xFFF472B6
        ),
        StudioTemplate(
            id = "tpl_meeting_notes",
            title = "Meeting Digest",
            subtitle = "Extract decisions, owners, and crisp action items.",
            category = StudioCategory.PRODUCTIVITY,
            primaryLabel = "Paste raw notes",
            primaryPlaceholder = "e.g., Discussed Q2 roadmap, Sarah owns beta rollout, launch May 12…",
            optionsLabel = "Output",
            options = listOf("Action Items", "Executive Recap", "Follow-Up Email"),
            accentHex = 0xFF34D399
        ),
        StudioTemplate(
            id = "tpl_concept_lab",
            title = "Olympiad & Concept Lab",
            subtitle = "Learn anything with key ideas, proofs, and common mistakes.",
            category = StudioCategory.LEARNING,
            primaryLabel = "Topic or math problem",
            primaryPlaceholder = "e.g., Prove x^2 + y^2 >= 2xy or explain AM-GM inequality",
            optionsLabel = "Depth",
            options = listOf("Beginner", "Practical", "Olympiad Proof"),
            accentHex = 0xFFA78BFA
        ),
        StudioTemplate(
            id = "tpl_idea_sprint",
            title = "Name & Hook Lab",
            subtitle = "Brainstorm brand names, taglines, and creative angles.",
            category = StudioCategory.CREATIVE,
            primaryLabel = "What are you naming or launching?",
            primaryPlaceholder = "e.g., A calm morning journal mobile app for designers",
            optionsLabel = "Vibe",
            options = listOf("Minimal", "Playful", "Futuristic"),
            accentHex = 0xFFFBBF24
        )
    )

    val skills: List<SkillFile> = listOf(
        SkillFile(
            id = "skill_clean_code_auditor",
            name = "Clean Code & Edge-Case Auditor",
            description = "Checks architecture, null safety, race conditions, and testability before giving code.",
            instructions = """
                ## Purpose
                Review or generate production code with strict defensive engineering.

                ## Rules
                1. Identify edge cases, nullability issues, and concurrency hazards first.
                2. Keep modules focused and avoid placeholder stubs or TODOs.
                3. Provide a concise verification checklist in Markdown when changes touch business logic.
            """.trimIndent(),
            isEnabled = false,
            isBuiltIn = true,
            updatedAt = 1L
        ),
        SkillFile(
            id = "skill_study_architect",
            name = "Structured Study & Quiz Architect",
            description = "Teaches topics step-by-step with key intuition, summary tables, and an MCQ checkpoint.",
            instructions = """
                ## Purpose
                Turn any topic into a memorable mini-lesson.

                ## Output Flow
                1. Start with a 2-sentence intuitive core idea.
                2. Present key formulas or comparisons in a Markdown table.
                3. End with a 2-question ```miku-mcq interactive check so the learner can test themselves.
            """.trimIndent(),
            isEnabled = false,
            isBuiltIn = true,
            updatedAt = 2L
        )
    )
}
