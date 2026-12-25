package com.example.data.agent

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.ai.AiSecurity
import com.example.data.model.AgentActionRequest
import com.example.data.model.AgentActionType
import com.example.data.model.ArtifactKind
import com.example.data.model.WorkspaceDependency
import com.example.data.model.WorkspaceFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Play-compliant, Claude-Code / Antigravity-style workspace manager:
 * - Stages project files in an in-memory RAM buffer for instant edits & previews.
 * - Persists a safe mirror inside app-private storage (filesDir/miku_workspace/).
 * - Optionally writes real files directly into a user-selected local storage folder
 *   using Android's zero-broad-permission Storage Access Framework (OpenDocumentTree).
 * - Tracks npm/pip/gradle dependencies in real manifest files without Dynamic Code Loading.
 */
object MikuAgentWorkspace {

    private const val WORKSPACE_DIR = "miku_workspace"
    private const val MAX_FILE_BYTES = 1024 * 1024 // 1 MB per generated text file
    private val SAFE_PACKAGE_REGEX = Regex("^[A-Za-z0-9@._:/\\-+]{1,120}$")

    data class VideoDepPreset(
        val packageName: String,
        val manager: String,
        val label: String,
        val purpose: String
    )

    val VIDEO_RENDER_DEPS: List<VideoDepPreset> = listOf(
        VideoDepPreset("pillow", "pip", "Pillow", "Frames, sprites & typography"),
        VideoDepPreset("numpy", "pip", "NumPy", "Fast vector math & particle buffers"),
        VideoDepPreset("moviepy", "pip", "MoviePy", "Timeline clips, transitions & MP4"),
        VideoDepPreset("opencv-python", "pip", "OpenCV", "Motion blur, filters & camera FX"),
        VideoDepPreset("imageio-ffmpeg", "pip", "FFmpeg", "HD/FHD H.264 video encoding"),
        VideoDepPreset("scipy", "pip", "SciPy", "Physics easing & waveform curves")
    )

    fun parseActionBlock(rawJson: String): AgentActionRequest? {
        val cleaned = rawJson.trim()
        if (cleaned.isEmpty()) return null
        return try {
            val obj = JSONObject(cleaned)
            val rawType = obj.optString("type", obj.optString("action", "")).trim().lowercase()
            val type = when (rawType) {
                "create_file", "write_file", "edit_file", "update_file" -> AgentActionType.CREATE_FILE
                "install_dependencies", "install_dependency", "add_dependency", "add_packages" -> AgentActionType.INSTALL_DEPENDENCIES
                "delete_file", "remove_file" -> AgentActionType.DELETE_FILE
                "create_artifact", "save_artifact", "artifact" -> AgentActionType.CREATE_ARTIFACT
                else -> return null
            }
            val rawPath = obj.optString("path", obj.optString("file", "")).trim()
            val safePath = if (type == AgentActionType.CREATE_FILE || type == AgentActionType.DELETE_FILE) {
                sanitizeRelativePath(rawPath) ?: return null
            } else {
                sanitizeRelativePath(rawPath).orEmpty()
            }
            val content = obj.optString("content", obj.optString("code", ""))
            val manager = obj.optString("manager", "npm").trim().lowercase()
                .takeIf { it in setOf("npm", "pip", "gradle", "maven", "cargo") } ?: "npm"
            val pkgArr = obj.optJSONArray("packages")
            val packages = buildList {
                if (pkgArr != null) {
                    for (i in 0 until pkgArr.length()) {
                        val pkg = sanitizePackageName(pkgArr.optString(i, ""))
                        if (pkg != null) add(pkg)
                    }
                } else {
                    val single = sanitizePackageName(obj.optString("package", ""))
                    if (single != null) add(single)
                }
            }.distinct().take(25)

            if (type == AgentActionType.INSTALL_DEPENDENCIES && packages.isEmpty()) {
                return null
            }

            val rawKind = obj.optString("kind", "CODE").trim().uppercase()
            val artKind = ArtifactKind.entries.firstOrNull { it.name == rawKind } ?: ArtifactKind.CODE
            val title = obj.optString("title", safePath.substringAfterLast('/').ifBlank { "Artifact" })
                .trim().take(80)
            val reason = obj.optString("reason", obj.optString("description", "")).trim().take(220)
            val lang = obj.optString("language", inferLanguageFromPath(safePath)).trim().take(24)

            val id = stableActionId(rawType, safePath, title, manager, packages.joinToString(","), content.take(128))
            AgentActionRequest(
                id = id,
                type = type,
                path = safePath,
                title = title,
                content = content.take(MAX_FILE_BYTES),
                language = lang,
                manager = manager,
                packages = packages,
                reason = reason,
                artifactKind = artKind
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Rejects absolute paths, null bytes, backslashes, and `..` traversal segments.
     */
    fun sanitizeRelativePath(rawPath: String): String? {
        val raw = AiSecurity.stripUnsafeControlChars(rawPath).trim()
        if (raw.isEmpty() || raw.length > 180 || raw.startsWith("/") || raw.contains('\\') || raw.contains('\u0000')) {
            return null
        }
        val segments = raw.split('/')
        if (segments.any { seg -> seg.isBlank() || seg == "." || seg == ".." }) {
            return null
        }
        return segments.joinToString("/")
    }

    fun sanitizePackageName(raw: String): String? {
        val cleaned = raw.trim()
        return if (cleaned.matches(SAFE_PACKAGE_REGEX) && !cleaned.contains("..")) cleaned else null
    }

    fun inferLanguageFromPath(path: String): String {
        return when (path.substringAfterLast('.', "").lowercase()) {
            "kt", "kts" -> "kotlin"
            "py" -> "python"
            "js", "mjs", "cjs" -> "javascript"
            "ts", "tsx" -> "typescript"
            "jsx" -> "jsx"
            "html", "htm" -> "html"
            "css" -> "css"
            "svg" -> "svg"
            "json" -> "json"
            "md" -> "markdown"
            "xml" -> "xml"
            "yaml", "yml" -> "yaml"
            "java" -> "java"
            "sh" -> "bash"
            else -> "text"
        }
    }

    fun loadWorkspaceFilesFromAppPrivate(context: Context): List<WorkspaceFile> {
        val root = File(context.filesDir, WORKSPACE_DIR)
        if (!root.exists()) return emptyList()
        return root.walkTopDown()
            .filter { it.isFile && AiSecurity.isFileInsideAllowedDirs(it, listOf(root)) }
            .take(100)
            .mapNotNull { file ->
                runCatching {
                    val rel = file.relativeTo(root).path.replace('\\', '/')
                    val content = file.readText(Charsets.UTF_8).take(MAX_FILE_BYTES)
                    WorkspaceFile(
                        path = rel,
                        content = content,
                        language = inferLanguageFromPath(rel),
                        sizeBytes = file.length(),
                        syncedToLocalFolder = false,
                        updatedAt = file.lastModified()
                    )
                }.getOrNull()
            }
            .sortedBy { it.path }
            .toList()
    }

    suspend fun writeToAppPrivate(context: Context, relativePath: String, content: String): File? =
        withContext(Dispatchers.IO) {
            val safePath = sanitizeRelativePath(relativePath) ?: return@withContext null
            val root = File(context.filesDir, WORKSPACE_DIR).apply { mkdirs() }
            val target = File(root, safePath)
            if (!AiSecurity.isFileInsideAllowedDirs(target, listOf(root))) return@withContext null
            runCatching {
                target.parentFile?.mkdirs()
                target.writeText(content.take(MAX_FILE_BYTES), Charsets.UTF_8)
                target
            }.getOrNull()
        }

    suspend fun deleteFromAppPrivate(context: Context, relativePath: String): Boolean =
        withContext(Dispatchers.IO) {
            val safePath = sanitizeRelativePath(relativePath) ?: return@withContext false
            val root = File(context.filesDir, WORKSPACE_DIR)
            val target = File(root, safePath)
            if (!AiSecurity.isFileInsideAllowedDirs(target, listOf(root))) return@withContext false
            !target.exists() || target.delete()
        }

    suspend fun clearAppPrivateWorkspace(context: Context) = withContext(Dispatchers.IO) {
        val root = File(context.filesDir, WORKSPACE_DIR)
        if (root.exists()) {
            runCatching { root.deleteRecursively() }
        }
    }

    /**
     * Writes a relative file path into a user-granted SAF tree URI (OpenDocumentTree).
     * Creates nested subdirectories cleanly using DocumentsContract APIs with zero broad storage permissions.
     */
    suspend fun writeToSafTreeFolder(
        context: Context,
        treeUriString: String,
        relativePath: String,
        content: String
    ): Boolean = withContext(Dispatchers.IO) {
        val safePath = sanitizeRelativePath(relativePath) ?: return@withContext false
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return@withContext false
        runCatching {
            val resolver = context.contentResolver
            val parts = safePath.split('/')
            val fileName = parts.last()
            val dirParts = parts.dropLast(1)

            var currentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            for (folderName in dirParts) {
                currentDocId = findChildDocId(context, treeUri, currentDocId, folderName, isDir = true)
                    ?: run {
                        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDocId)
                        val created = DocumentsContract.createDocument(
                            resolver,
                            parentUri,
                            DocumentsContract.Document.MIME_TYPE_DIR,
                            folderName
                        ) ?: return@withContext false
                        DocumentsContract.getDocumentId(created)
                    }
            }

            val existingFileId = findChildDocId(context, treeUri, currentDocId, fileName, isDir = false)
            val targetDocUri = if (existingFileId != null) {
                DocumentsContract.buildDocumentUriUsingTree(treeUri, existingFileId)
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDocId)
                DocumentsContract.createDocument(
                    resolver,
                    parentUri,
                    mimeForFile(fileName),
                    fileName
                ) ?: return@withContext false
            }

            resolver.openOutputStream(targetDocUri, "wt")?.use { out ->
                out.write(content.take(MAX_FILE_BYTES).toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return@withContext false
            true
        }.getOrDefault(false)
    }

    private fun findChildDocId(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        displayName: String,
        isDir: Boolean
    ): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        return runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2).orEmpty()
                    val matchesType = if (isDir) mime == DocumentsContract.Document.MIME_TYPE_DIR
                    else mime != DocumentsContract.Document.MIME_TYPE_DIR
                    if (name == displayName && matchesType) return@use id
                }
                null
            }
        }.getOrNull()
    }

    private fun mimeForFile(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "json" -> "application/json"
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "js", "mjs" -> "text/javascript"
            "svg" -> "image/svg+xml"
            "md" -> "text/markdown"
            else -> "text/plain"
        }
    }

    /**
     * Generates/updates real manifest content (`package.json`, `requirements.txt`, or `dependencies.gradle.kts`)
     * for requested dependencies so the workspace stays exportable and ready to build.
     */
    fun buildDependencyManifest(
        manager: String,
        allDependencies: List<WorkspaceDependency>
    ): Pair<String, String> {
        val matching = allDependencies.filter { it.manager == manager }.map { it.name }.distinct().sorted()
        return when (manager) {
            "pip" -> "requirements.txt" to matching.joinToString("\n")
            "gradle", "maven" -> "dependencies.gradle.kts" to buildString {
                appendLine("// Managed by Miku Pro Workspace")
                appendLine("dependencies {")
                matching.forEach { pkg ->
                    val coords = if (pkg.contains(":")) pkg else "com.example:$pkg:+"
                    appendLine("    implementation(\"$coords\")")
                }
                append("}")
            }
            else -> "package.json" to buildString {
                val obj = JSONObject()
                obj.put("name", "miku-pro-workspace")
                obj.put("private", true)
                obj.put("version", "1.0.0")
                val deps = JSONObject()
                matching.forEach { pkg -> deps.put(pkg, "latest") }
                obj.put("dependencies", deps)
                append(obj.toString(2))
            }
        }
    }

    fun formatWorkspaceSnapshot(
        files: List<WorkspaceFile>,
        dependencies: List<WorkspaceDependency>,
        hasConnectedFolder: Boolean
    ): String {
        if (files.isEmpty() && dependencies.isEmpty() && !hasConnectedFolder) return ""
        return buildString {
            appendLine("Connected local folder (SAF): ${if (hasConnectedFolder) "YES" else "NO (staged in RAM + app-private workspace)"}")
            if (files.isNotEmpty()) {
                appendLine("Files in RAM workspace (${files.size}):")
                files.take(25).forEach { f ->
                    appendLine("- ${f.path} (${f.sizeBytes} bytes)")
                }
            }
            if (dependencies.isNotEmpty()) {
                appendLine("Dependencies (${dependencies.size}):")
                dependencies.take(30).forEach { d ->
                    appendLine("- [${d.manager}] ${d.name}")
                }
            }
        }.trim()
    }

    private fun stableActionId(vararg parts: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(parts.joinToString("|").toByteArray(Charsets.UTF_8))
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }
}
