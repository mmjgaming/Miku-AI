package com.example.data.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * On-device Python cinematic animation & motion-graphics renderer for Miku Pro.
 * Supports `def make_frame(t):`, gradients, radial glows, vignettes, particles, starfields,
 * glass cards, lower thirds, bezier ribbons, waves, matrix transforms, easing curves,
 * Pillow `ImageDraw` calls, and HD MP4 export via [Mp4VideoExporter].
 */
object PythonVideoEngine {

    data class VideoSpec(
        val width: Int = 1280,
        val height: Int = 720,
        val fps: Int = 30,
        val durationSec: Float = 6.0f,
        val hasMakeFrame: Boolean = false
    ) {
        val totalFrames: Int get() = max(1, (fps * durationSec).roundToInt().coerceAtMost(450))
    }

    fun hasDesktopPythonVideoImports(code: String): Boolean {
        val lower = code.lowercase()
        val desktopImports = listOf(
            "import numpy", "from numpy",
            "import imageio", "from imageio",
            "import moviepy", "from moviepy",
            "import cv2", "from cv2",
            "import pil", "from pil",
            "import scipy", "from scipy",
            "import subprocess", "import matplotlib", "from matplotlib"
        )
        return desktopImports.any { it in lower }
    }

    fun isRunnablePythonVideo(code: String): Boolean {
        val trimmed = code.trimStart().lowercase()
        val lower = code.lowercase()
        if (trimmed.startsWith("<!doctype") ||
            trimmed.startsWith("<html") ||
            trimmed.startsWith("<svg") ||
            trimmed.startsWith("<script") ||
            "</script>" in lower ||
            "document.getelementbyid" in lower ||
            "requestanimationframe" in lower ||
            "getcontext(" in lower
        ) {
            return false
        }
        if (hasDesktopPythonVideoImports(code)) {
            return false
        }
        val hasDef = "def make_frame" in lower || "def draw" in lower || "def render" in lower
        val hasDrawCall = listOf(
            "circle(", "glow_circle(", "rect(", "rectangle(", "glass_card(", "lower_third(",
            "ellipse(", "line(", "bezier(", "polygon(", "arc(", "ring_progress(",
            "background(", "gradient_bg(", "radial_bg(", "starfield(", "particles(",
            "wave(", "grid(", "turtle.", "pygame.draw"
        ).any { it in lower }
        return hasDef || hasDrawCall
    }

    class CompiledScript(
        val spec: VideoSpec,
        private val globals: List<Stmt>,
        private val functions: Map<String, FuncDef>,
        private val entryFuncName: String?,
        val moduleNames: List<String> = emptyList()
    ) {
        fun renderFrame(canvas: Canvas, width: Int, height: Int, tSec: Float, frameIndex: Int) {
            val scope = linkedMapOf<String, Any?>(
                "t" to tSec.toDouble(),
                "frame" to frameIndex.toDouble(),
                "W" to width.toDouble(),
                "H" to height.toDouble(),
                "WIDTH" to width.toDouble(),
                "HEIGHT" to height.toDouble(),
                "FPS" to spec.fps.toDouble(),
                "DURATION" to spec.durationSec.toDouble(),
                "pi" to PI,
                "tau" to (2.0 * PI),
                "e" to kotlin.math.E,
                "True" to true,
                "False" to false,
                "None" to null
            )
            val interp = Interpreter(canvas, width.toFloat(), height.toFloat(), spec, functions, scope)
            // Always draw dark base canvas in case script omits background()
            canvas.drawColor(Color.rgb(11, 16, 32))
            try {
                try {
                    interp.execBlock(globals)
                } catch (_: ReturnSignal) {
                }
                if (entryFuncName != null) {
                    val fn = functions[entryFuncName]
                    if (fn != null) {
                        val argVal = if (entryFuncName.contains("frame", ignoreCase = true) && fn.params.firstOrNull() == "frame") {
                            frameIndex.toDouble()
                        } else {
                            tSec.toDouble()
                        }
                        interp.invokeFunc(fn, listOf(argVal))
                    }
                }
            } finally {
                interp.unwindSaves()
            }
        }
    }

    fun compile(source: String): CompiledScript {
        val rawLines = source.lines()
        val parsedLines = parseIndentedLines(rawLines)
        val functions = linkedMapOf<String, FuncDef>()
        val topStmts = mutableListOf<Stmt>()

        var idx = 0
        while (idx < parsedLines.size) {
            val line = parsedLines[idx]
            if (line.indent == 0 && line.text.startsWith("def ") && line.text.endsWith(":")) {
                val header = line.text.removePrefix("def ").removeSuffix(":").trim()
                val parenOpen = header.indexOf('(')
                val parenClose = header.lastIndexOf(')')
                if (parenOpen > 0 && parenClose > parenOpen) {
                    val name = header.substring(0, parenOpen).trim()
                    val paramSpecStr = header.substring(parenOpen + 1, parenClose).trim()
                    val params = mutableListOf<String>()
                    val defaults = linkedMapOf<String, String>()
                    if (paramSpecStr.isNotEmpty()) {
                        splitTopLevelArgs(paramSpecStr).forEach { specPart ->
                            val eq = findTopLevelAssign(specPart)
                            if (eq > 0) {
                                val pName = specPart.substring(0, eq).trim()
                                val defExpr = specPart.substring(eq + 1).trim()
                                if (pName.isNotEmpty()) {
                                    params.add(pName)
                                    defaults[pName] = defExpr
                                }
                            } else {
                                val pName = specPart.trim()
                                if (pName.isNotEmpty()) params.add(pName)
                            }
                        }
                    }
                    val (body, nextIdx) = parseBlock(parsedLines, idx + 1, parentIndent = line.indent)
                    functions[name] = FuncDef(name, params, defaults, body)
                    idx = nextIdx
                    continue
                }
            }
            val (stmt, nextIdx) = parseStatement(parsedLines, idx)
            if (stmt != null) topStmts.add(stmt)
            idx = nextIdx
        }

        // Extract WIDTH, HEIGHT, FPS, DURATION constants if assigned at top-level
        val tempScope = linkedMapOf<String, Any?>(
            "pi" to PI,
            "tau" to (2.0 * PI),
            "e" to kotlin.math.E,
            "True" to true,
            "False" to false
        )
        val dummyInterp = Interpreter(null, 720f, 720f, VideoSpec(), functions, tempScope)
        topStmts.forEach { stmt ->
            if (stmt is Stmt.Assign && stmt.name in setOf("W", "H", "WIDTH", "HEIGHT", "FPS", "DURATION", "width", "height", "fps", "duration")) {
                try {
                    tempScope[stmt.name] = dummyInterp.eval(stmt.expr)
                } catch (_: Exception) {
                }
            }
        }

        val w = (numOrNull(tempScope["WIDTH"]) ?: numOrNull(tempScope["W"]) ?: numOrNull(tempScope["width"]) ?: 1280.0).toInt().coerceIn(240, 1280)
        val h = (numOrNull(tempScope["HEIGHT"]) ?: numOrNull(tempScope["H"]) ?: numOrNull(tempScope["height"]) ?: 720.0).toInt().coerceIn(240, 1280)
        val fps = (numOrNull(tempScope["FPS"]) ?: numOrNull(tempScope["fps"]) ?: 30.0).toInt().coerceIn(10, 60)
        val duration = (numOrNull(tempScope["DURATION"]) ?: numOrNull(tempScope["duration"]) ?: 6.0).toFloat().coerceIn(1.0f, 15.0f)

        val entryFunc = when {
            functions.containsKey("make_frame") -> "make_frame"
            functions.containsKey("draw") -> "draw"
            functions.containsKey("render") -> "render"
            else -> null
        }

        return CompiledScript(
            spec = VideoSpec(
                width = w - (w % 2),
                height = h - (h % 2),
                fps = fps,
                durationSec = duration,
                hasMakeFrame = entryFunc != null
            ),
            globals = topStmts,
            functions = functions,
            entryFuncName = entryFunc
        )
    }

    /**
     * Picks the best entry `.py` script from an in-memory RAM workspace map for multi-file video rendering.
     */
    fun findRunnableProjectEntry(workspaceFiles: Map<String, String>): String? {
        val pyFiles = workspaceFiles.filterKeys { it.endsWith(".py", ignoreCase = true) }
        if (pyFiles.isEmpty()) return null
        val preferredNames = listOf("main.py", "video.py", "scene.py", "animation.py", "app.py", "render.py")
        for (preferred in preferredNames) {
            val match = pyFiles.keys.firstOrNull {
                it.equals(preferred, ignoreCase = true) || it.substringAfterLast('/').equals(preferred, ignoreCase = true)
            }
            if (match != null && isRunnablePythonVideo(pyFiles[match].orEmpty())) return match
        }
        return pyFiles.entries.firstOrNull { (_, src) ->
            "def make_frame" in src.lowercase() || "def render" in src.lowercase()
        }?.key ?: pyFiles.entries.firstOrNull { (_, src) -> isRunnablePythonVideo(src) }?.key
    }

    /**
     * Compiles a multi-file Python video project directly from RAM (`workspaceFiles`).
     * Supports `import character`, `import character as ch`, `from background import draw_sky`,
     * `from effects import *`, and nested packages like `from scenes.intro import draw_intro`.
     * Prevents circular import loops with a visited set.
     */
    fun compileProject(
        entrySource: String,
        workspaceFiles: Map<String, String>,
        entryPath: String = "main.py"
    ): CompiledScript {
        if (workspaceFiles.isEmpty()) return compile(entrySource)

        val visited = linkedSetOf<String>()
        val loadedModules = mutableListOf<String>()
        val mergedGlobals = mutableListOf<Stmt>()
        val mergedFunctions = linkedMapOf<String, FuncDef>()

        fun normalizeModKey(path: String): String =
            path.trim().replace('\\', '/').removePrefix("./")

        fun resolveModuleFile(moduleRef: String): Pair<String, String>? {
            val cleanRef = moduleRef.trim().trimStart('.').replace('.', '/')
            if (cleanRef.isEmpty()) return null
            val candidates = listOf(
                "$cleanRef.py",
                "$cleanRef/__init__.py",
                "src/$cleanRef.py",
                "scenes/$cleanRef.py"
            )
            for (cand in candidates) {
                val found = workspaceFiles.entries.firstOrNull { (k, _) ->
                    normalizeModKey(k).equals(cand, ignoreCase = true)
                }
                if (found != null) return normalizeModKey(found.key) to found.value
            }
            // Fallback: basename match (e.g. `import character` matching `video/character.py`)
            val baseName = "${cleanRef.substringAfterLast('/')}.py"
            val fallback = workspaceFiles.entries.firstOrNull { (k, _) ->
                normalizeModKey(k).substringAfterLast('/').equals(baseName, ignoreCase = true)
            }
            return fallback?.let { normalizeModKey(it.key) to it.value }
        }

        fun extractImports(source: String): List<Triple<String, String?, List<String>?>> {
            // Triple(moduleRef, aliasOrNull, importedSymbolsOrNull; emptyList means `*`)
            val out = mutableListOf<Triple<String, String?, List<String>?>>()
            for (raw in source.lines()) {
                val t = stripCommentRespectingStrings(raw).trim()
                if (t.startsWith("import ")) {
                    val rest = t.removePrefix("import ").trim()
                    rest.split(',').forEach { part ->
                        val pieces = part.trim().split(Regex("\\s+as\\s+"), limit = 2)
                        val mod = pieces[0].trim()
                        val alias = pieces.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
                        if (mod.isNotEmpty()) out.add(Triple(mod, alias, null))
                    }
                } else if (t.startsWith("from ") && " import " in t) {
                    val withoutFrom = t.removePrefix("from ")
                    val mod = withoutFrom.substringBefore(" import ").trim()
                    val symbolsRaw = withoutFrom.substringAfter(" import ").trim()
                    if (mod.isNotEmpty()) {
                        if (symbolsRaw == "*") {
                            out.add(Triple(mod, null, emptyList()))
                        } else {
                            val syms = symbolsRaw.split(',')
                                .map { it.trim().substringBefore(" as ").trim() }
                                .filter { it.isNotEmpty() }
                            out.add(Triple(mod, null, syms))
                        }
                    }
                }
            }
            return out
        }

        fun parseSingleUnit(source: String): Pair<List<Stmt>, Map<String, FuncDef>> {
            val parsedLines = parseIndentedLines(source.lines())
            val funcs = linkedMapOf<String, FuncDef>()
            val stmts = mutableListOf<Stmt>()
            var idx = 0
            while (idx < parsedLines.size) {
                val line = parsedLines[idx]
                if (line.indent == 0 && line.text.startsWith("def ") && line.text.endsWith(":")) {
                    val header = line.text.removePrefix("def ").removeSuffix(":").trim()
                    val parenOpen = header.indexOf('(')
                    val parenClose = header.lastIndexOf(')')
                    if (parenOpen > 0 && parenClose > parenOpen) {
                        val name = header.substring(0, parenOpen).trim()
                        val paramSpecStr = header.substring(parenOpen + 1, parenClose).trim()
                        val params = mutableListOf<String>()
                        val defaults = linkedMapOf<String, String>()
                        if (paramSpecStr.isNotEmpty()) {
                            splitTopLevelArgs(paramSpecStr).forEach { specPart ->
                                val eq = findTopLevelAssign(specPart)
                                if (eq > 0) {
                                    val pName = specPart.substring(0, eq).trim()
                                    val defExpr = specPart.substring(eq + 1).trim()
                                    if (pName.isNotEmpty()) {
                                        params.add(pName)
                                        defaults[pName] = defExpr
                                    }
                                } else {
                                    val pName = specPart.trim()
                                    if (pName.isNotEmpty()) params.add(pName)
                                }
                            }
                        }
                        val (body, nextIdx) = parseBlock(parsedLines, idx + 1, parentIndent = line.indent)
                        funcs[name] = FuncDef(name, params, defaults, body)
                        idx = nextIdx
                        continue
                    }
                }
                val (stmt, nextIdx) = parseStatement(parsedLines, idx)
                if (stmt != null) stmts.add(stmt)
                idx = nextIdx
            }
            return stmts to funcs
        }

        fun loadModule(pathKey: String, source: String, modName: String?, alias: String?, symbols: List<String>?, isEntry: Boolean) {
            val normPath = normalizeModKey(pathKey)
            if (!visited.add(normPath)) return

            for ((impMod, impAlias, impSyms) in extractImports(source)) {
                val resolved = resolveModuleFile(impMod) ?: continue
                loadModule(resolved.first, resolved.second, impMod, impAlias, impSyms, isEntry = false)
            }

            val (stmts, funcs) = parseSingleUnit(source)
            if (!isEntry) {
                loadedModules.add(normPath)
                val shortName = modName?.substringAfterLast('.') ?: normPath.substringAfterLast('/').removeSuffix(".py")
                val qualPrefix = alias ?: shortName
                // Prefix top-level assignments so `character.PRIMARY_COLOR` resolves cleanly alongside direct names
                stmts.forEach { stmt ->
                    mergedGlobals.add(stmt)
                    if (stmt is Stmt.Assign && !stmt.name.contains('.')) {
                        mergedGlobals.add(Stmt.Assign("$qualPrefix.${stmt.name}", stmt.name))
                        if (shortName != qualPrefix) {
                            mergedGlobals.add(Stmt.Assign("$shortName.${stmt.name}", stmt.name))
                        }
                    }
                }
                funcs.forEach { (fnName, fnDef) ->
                    mergedFunctions["$qualPrefix.$fnName"] = fnDef
                    mergedFunctions["$shortName.$fnName"] = fnDef
                    if (symbols == null || symbols.isEmpty() || fnName in symbols) {
                        mergedFunctions.putIfAbsent(fnName, fnDef)
                    } else if (!mergedFunctions.containsKey(fnName)) {
                        // Also allow intra-module helper calls inside the imported file
                        mergedFunctions[fnName] = fnDef
                    }
                }
            } else {
                mergedGlobals.addAll(stmts)
                funcs.forEach { (fnName, fnDef) -> mergedFunctions[fnName] = fnDef }
            }
        }

        loadModule(entryPath, entrySource, modName = null, alias = null, symbols = null, isEntry = true)

        // Extract WIDTH, HEIGHT, FPS, DURATION constants if assigned at top-level
        val tempScope = linkedMapOf<String, Any?>(
            "pi" to PI,
            "tau" to (2.0 * PI),
            "e" to kotlin.math.E,
            "True" to true,
            "False" to false
        )
        val dummyInterp = Interpreter(null, 720f, 720f, VideoSpec(), mergedFunctions, tempScope)
        mergedGlobals.forEach { stmt ->
            if (stmt is Stmt.Assign && stmt.name in setOf("W", "H", "WIDTH", "HEIGHT", "FPS", "DURATION", "width", "height", "fps", "duration")) {
                try {
                    tempScope[stmt.name] = dummyInterp.eval(stmt.expr)
                } catch (_: Exception) {
                }
            }
        }

        val w = (numOrNull(tempScope["WIDTH"]) ?: numOrNull(tempScope["W"]) ?: numOrNull(tempScope["width"]) ?: 1280.0).toInt().coerceIn(240, 1280)
        val h = (numOrNull(tempScope["HEIGHT"]) ?: numOrNull(tempScope["H"]) ?: numOrNull(tempScope["height"]) ?: 720.0).toInt().coerceIn(240, 1280)
        val fps = (numOrNull(tempScope["FPS"]) ?: numOrNull(tempScope["fps"]) ?: 30.0).toInt().coerceIn(10, 60)
        val duration = (numOrNull(tempScope["DURATION"]) ?: numOrNull(tempScope["duration"]) ?: 6.0).toFloat().coerceIn(1.0f, 15.0f)

        val entryFunc = when {
            mergedFunctions.containsKey("make_frame") -> "make_frame"
            mergedFunctions.containsKey("draw") -> "draw"
            mergedFunctions.containsKey("render") -> "render"
            else -> null
        }

        return CompiledScript(
            spec = VideoSpec(
                width = w - (w % 2),
                height = h - (h % 2),
                fps = fps,
                durationSec = duration,
                hasMakeFrame = entryFunc != null
            ),
            globals = mergedGlobals,
            functions = mergedFunctions,
            entryFuncName = entryFunc,
            moduleNames = loadedModules
        )
    }

    private data class IndentedLine(val indent: Int, val text: String)

    private fun parseIndentedLines(rawLines: List<String>): List<IndentedLine> {
        val out = mutableListOf<IndentedLine>()
        for (raw in rawLines) {
            val cleaned = stripCommentRespectingStrings(raw)
            val trimmed = cleaned.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("import ") || trimmed.startsWith("from ")) continue
            val indent = cleaned.takeWhile { it == ' ' || it == '\t' }
                .sumOf { if (it == '\t') 4 else 1 }
            out.add(IndentedLine(indent, trimmed))
        }
        return out
    }

    private fun stripCommentRespectingStrings(line: String): String {
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (i in line.indices) {
            val c = line[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\') {
                escaped = true
                continue
            }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (c == '#' && !inSingle && !inDouble) return line.substring(0, i)
        }
        return line
    }

    private fun parseBlock(lines: List<IndentedLine>, startIdx: Int, parentIndent: Int): Pair<List<Stmt>, Int> {
        val stmts = mutableListOf<Stmt>()
        var idx = startIdx
        if (idx >= lines.size || lines[idx].indent <= parentIndent) {
            return stmts to idx
        }
        val blockIndent = lines[idx].indent
        while (idx < lines.size && lines[idx].indent >= blockIndent) {
            if (lines[idx].indent > blockIndent) {
                // Skip stray over-indented line safely
                idx++
                continue
            }
            val (stmt, nextIdx) = parseStatement(lines, idx)
            if (stmt != null) stmts.add(stmt)
            idx = nextIdx
        }
        return stmts to idx
    }

    private fun parseStatement(lines: List<IndentedLine>, idx: Int): Pair<Stmt?, Int> {
        val line = lines[idx]
        val text = line.text

        // for var in iterable:
        if (text.startsWith("for ") && text.endsWith(":")) {
            val inner = text.removePrefix("for ").removeSuffix(":").trim()
            val inIdx = inner.indexOf(" in ")
            if (inIdx > 0) {
                val varNames = inner.substring(0, inIdx).split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val iterExpr = inner.substring(inIdx + 4).trim()
                val (body, nextIdx) = parseBlock(lines, idx + 1, line.indent)
                return Stmt.ForLoop(varNames, iterExpr, body) to nextIdx
            }
        }

        // if / elif / else
        if (text.startsWith("if ") && text.endsWith(":")) {
            val branches = mutableListOf<Pair<String?, List<Stmt>>>()
            val cond = text.removePrefix("if ").removeSuffix(":").trim()
            val (firstBody, afterFirst) = parseBlock(lines, idx + 1, line.indent)
            branches.add(cond to firstBody)

            var cur = afterFirst
            while (cur < lines.size && lines[cur].indent == line.indent) {
                val t = lines[cur].text
                if (t.startsWith("elif ") && t.endsWith(":")) {
                    val elifCond = t.removePrefix("elif ").removeSuffix(":").trim()
                    val (elifBody, nextCur) = parseBlock(lines, cur + 1, line.indent)
                    branches.add(elifCond to elifBody)
                    cur = nextCur
                } else if (t == "else:") {
                    val (elseBody, nextCur) = parseBlock(lines, cur + 1, line.indent)
                    branches.add(null to elseBody)
                    cur = nextCur
                    break
                } else {
                    break
                }
            }
            return Stmt.IfChain(branches) to cur
        }

        if (text.startsWith("return")) {
            val expr = text.removePrefix("return").trim()
            return Stmt.Return(expr.ifEmpty { null }) to (idx + 1)
        }
        if (text == "pass" || text == "break" || text == "continue") {
            return Stmt.NoOp to (idx + 1)
        }

        // Compound assignments += -= *= /=
        for (op in listOf("+=", "-=", "*=", "/=")) {
            val pos = findTopLevelToken(text, op)
            if (pos > 0) {
                val target = text.substring(0, pos).trim()
                val rhs = text.substring(pos + op.length).trim()
                val binOp = op.first()
                return Stmt.Assign(target, "$target $binOp ($rhs)") to (idx + 1)
            }
        }

        // Assignment =
        val eqPos = findTopLevelAssign(text)
        if (eqPos > 0) {
            val lhs = text.substring(0, eqPos).trim()
            val rhs = text.substring(eqPos + 1).trim()
            if (',' in lhs) {
                return Stmt.MultiAssign(lhs.split(',').map { it.trim() }, rhs) to (idx + 1)
            }
            return Stmt.Assign(lhs, rhs) to (idx + 1)
        }

        return Stmt.ExprStmt(text) to (idx + 1)
    }

    private fun findTopLevelAssign(s: String): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                    '=' -> {
                        val prev = s.getOrNull(i - 1)
                        val next = s.getOrNull(i + 1)
                        if (depth == 0 && prev != '=' && prev != '!' && prev != '<' && prev != '>' && next != '=') {
                            return i
                        }
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun findTopLevelToken(s: String, token: String): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i <= s.length - token.length) {
            val c = s[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                }
                if (depth == 0 && s.startsWith(token, i)) return i
            }
            i++
        }
        return -1
    }

    data class FuncDef(
        val name: String,
        val params: List<String>,
        val defaults: Map<String, String> = emptyMap(),
        val body: List<Stmt>
    )

    sealed interface Stmt {
        data object NoOp : Stmt
        data class Assign(val name: String, val expr: String) : Stmt
        data class MultiAssign(val names: List<String>, val expr: String) : Stmt
        data class ExprStmt(val expr: String) : Stmt
        data class Return(val expr: String?) : Stmt
        data class ForLoop(val varNames: List<String>, val iterExpr: String, val body: List<Stmt>) : Stmt
        data class IfChain(val branches: List<Pair<String?, List<Stmt>>>) : Stmt
    }

    private class ReturnSignal(val value: Any?) : RuntimeException()

    private class Interpreter(
        private val canvas: Canvas?,
        private val width: Float,
        private val height: Float,
        private val spec: VideoSpec,
        private val functions: Map<String, FuncDef>,
        private val scope: MutableMap<String, Any?>
    ) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        private var loopOps = 0
        private var callDepth = 0
        private var saveDepth = 0

        fun unwindSaves() {
            val c = canvas ?: return
            while (saveDepth > 0) {
                runCatching { c.restore() }
                saveDepth--
            }
        }

        private fun safeFloat(v: Double, fallback: Float = 0f): Float =
            if (v.isFinite()) v.toFloat() else fallback

        private fun safeRadius(v: Double, minR: Float = 1f): Float =
            if (v.isFinite()) max(minR, v.toFloat()) else minR

        private fun safeUnit(v: Double, fallback: Double = 0.0): Double =
            if (v.isFinite()) v.coerceIn(0.0, 1.0) else fallback

        private fun safeAlpha(v: Double?, fallback: Double = 1.0): Double =
            if (v != null && v.isFinite()) v.coerceIn(0.0, 1.0) else fallback

        private fun safeFinite(v: Double, fallback: Double = 0.0): Double =
            if (v.isFinite()) v else fallback

        fun execBlock(stmts: List<Stmt>) {
            for (stmt in stmts) {
                if (loopOps > 80_000) return
                when (stmt) {
                    Stmt.NoOp -> Unit
                    is Stmt.Assign -> scope[stmt.name] = eval(stmt.expr)
                    is Stmt.MultiAssign -> {
                        val values = (eval(stmt.expr) as? List<*>) ?: emptyList<Any?>()
                        stmt.names.forEachIndexed { i, n -> scope[n] = values.getOrNull(i) }
                    }
                    is Stmt.ExprStmt -> eval(stmt.expr)
                    is Stmt.Return -> throw ReturnSignal(stmt.expr?.let(::eval))
                    is Stmt.ForLoop -> {
                        val iter = eval(stmt.iterExpr)
                        val items = when (iter) {
                            is Iterable<*> -> iter
                            is Array<*> -> iter.toList()
                            else -> emptyList<Any?>()
                        }
                        for (item in items) {
                            loopOps++
                            if (loopOps > 80_000) break
                            if (stmt.varNames.size == 1) {
                                scope[stmt.varNames[0]] = item
                            } else {
                                val tuple = (item as? List<*>) ?: listOf(item)
                                stmt.varNames.forEachIndexed { i, n -> scope[n] = tuple.getOrNull(i) }
                            }
                            execBlock(stmt.body)
                        }
                    }
                    is Stmt.IfChain -> {
                        for ((cond, branchBody) in stmt.branches) {
                            if (cond == null || isTruthy(eval(cond))) {
                                execBlock(branchBody)
                                break
                            }
                        }
                    }
                }
            }
        }

        fun invokeFunc(fn: FuncDef, args: List<Any?>, kwargs: Map<String, Any?> = emptyMap()): Any? {
            if (callDepth >= 32) return null
            callDepth++
            val saved = fn.params.map { it to scope[it] }
            val hadKeys = fn.params.associateWith { scope.containsKey(it) }
            try {
                fn.params.forEachIndexed { i, p ->
                    val bound = when {
                        kwargs.containsKey(p) -> kwargs[p]
                        i < args.size -> args[i]
                        fn.defaults.containsKey(p) -> eval(fn.defaults[p].orEmpty())
                        else -> null
                    }
                    scope[p] = bound
                }
                execBlock(fn.body)
                return null
            } catch (ret: ReturnSignal) {
                return ret.value
            } finally {
                callDepth--
                saved.forEach { (k, v) ->
                    if (hadKeys[k] == true) scope[k] = v else scope.remove(k)
                }
            }
        }

        fun eval(raw: String): Any? {
            val expr = raw.trim()
            if (expr.isEmpty()) return null
            if (expr == "True") return true
            if (expr == "False") return false
            if (expr == "None") return null

            // Inline ternary: a if cond else b
            val ifPos = findKeywordOutsideParens(expr, " if ")
            val elsePos = if (ifPos > 0) findKeywordOutsideParens(expr.substring(ifPos + 4), " else ") else -1
            if (ifPos > 0 && elsePos >= 0) {
                val trueExpr = expr.substring(0, ifPos)
                val condExpr = expr.substring(ifPos + 4, ifPos + 4 + elsePos)
                val falseExpr = expr.substring(ifPos + 4 + elsePos + 6)
                return if (isTruthy(eval(condExpr))) eval(trueExpr) else eval(falseExpr)
            }

            // Parentheses / tuple / list literal at top level
            if (expr.startsWith("(") && expr.endsWith(")") && matchingClose(expr, 0) == expr.lastIndex) {
                val inner = expr.substring(1, expr.length - 1).trim()
                val parts = splitTopLevelArgs(inner)
                return if (parts.size <= 1 && !inner.endsWith(",")) eval(inner)
                else parts.map { eval(it) }
            }
            if (expr.startsWith("[") && expr.endsWith("]") && matchingClose(expr, 0) == expr.lastIndex) {
                val inner = expr.substring(1, expr.length - 1).trim()
                if (inner.isEmpty()) return emptyList<Any?>()
                return splitTopLevelArgs(inner).map { eval(it) }
            }

            // Boolean & comparison operators
            findKeywordOutsideParens(expr, " or ").takeIf { it > 0 }?.let { idx ->
                return isTruthy(eval(expr.substring(0, idx))) || isTruthy(eval(expr.substring(idx + 4)))
            }
            findKeywordOutsideParens(expr, " and ").takeIf { it > 0 }?.let { idx ->
                return isTruthy(eval(expr.substring(0, idx))) && isTruthy(eval(expr.substring(idx + 5)))
            }
            if (expr.startsWith("not ")) {
                return !isTruthy(eval(expr.removePrefix("not ")))
            }

            for (cmp in listOf("<=", ">=", "==", "!=", "<", ">")) {
                val pos = findOperatorOutsideParens(expr, cmp)
                if (pos > 0) {
                    val l = eval(expr.substring(0, pos))
                    val r = eval(expr.substring(pos + cmp.length))
                    val ln = numOrNull(l)
                    val rn = numOrNull(r)
                    return if (ln != null && rn != null) {
                        when (cmp) {
                            "<=" -> ln <= rn
                            ">=" -> ln >= rn
                            "==" -> ln == rn
                            "!=" -> ln != rn
                            "<" -> ln < rn
                            else -> ln > rn
                        }
                    } else {
                        when (cmp) {
                            "==" -> l == r
                            "!=" -> l != r
                            else -> false
                        }
                    }
                }
            }

            // + and - (binary)
            findLastAdditiveOperator(expr)?.let { (pos, op) ->
                val l = eval(expr.substring(0, pos))
                val r = eval(expr.substring(pos + 1))
                if (op == '+' && (l is String || r is String)) {
                    return "${valueToStr(l)}${valueToStr(r)}"
                }
                if (op == '+' && l is List<*> && r is List<*>) {
                    return l + r
                }
                val ln = numOrNull(l) ?: 0.0
                val rn = numOrNull(r) ?: 0.0
                return if (op == '+') ln + rn else ln - rn
            }

            // *, /, //, %
            findLastMultiplicativeOperator(expr)?.let { (pos, op) ->
                val l = eval(expr.substring(0, pos))
                val r = eval(expr.substring(pos + op.length))
                val ln = numOrNull(l) ?: 0.0
                val rn = numOrNull(r) ?: 1.0
                return when (op) {
                    "*" -> ln * rn
                    "//" -> if (rn == 0.0) 0.0 else floor(ln / rn)
                    "/" -> if (rn == 0.0) 0.0 else ln / rn
                    else -> if (rn == 0.0) 0.0 else ln % rn
                }
            }

            // ** exponent
            findFirstPowerOperator(expr)?.let { pos ->
                val ln = numOrNull(eval(expr.substring(0, pos))) ?: 0.0
                val rn = numOrNull(eval(expr.substring(pos + 2))) ?: 1.0
                val res = ln.pow(rn)
                return if (res.isFinite()) res else 0.0
            }

            // Unary + / -
            if (expr.startsWith("-")) return -(numOrNull(eval(expr.substring(1))) ?: 0.0)
            if (expr.startsWith("+")) return numOrNull(eval(expr.substring(1))) ?: 0.0

            // String / f-string literal
            if ((expr.startsWith("f\"") || expr.startsWith("f'")) && expr.length >= 3) {
                val quote = expr[1]
                if (expr.last() == quote) {
                    return evalFString(expr.substring(2, expr.length - 1))
                }
            }
            if (expr.length >= 2 && ((expr.startsWith("\"") && expr.endsWith("\"")) || (expr.startsWith("'") && expr.endsWith("'")))) {
                return expr.substring(1, expr.length - 1)
                    .replace("\\\"", "\"")
                    .replace("\\'", "'")
                    .replace("\\\\", "\\")
            }

            // Numeric literal
            expr.toDoubleOrNull()?.let { return it }

            // Indexing obj[idx]
            if (expr.endsWith("]")) {
                val openIdx = findMatchingOpenBracket(expr, expr.lastIndex)
                if (openIdx > 0) {
                    val target = eval(expr.substring(0, openIdx))
                    val indexVal = (numOrNull(eval(expr.substring(openIdx + 1, expr.lastIndex))) ?: 0.0).toInt()
                    return when (target) {
                        is List<*> -> target.getOrNull(if (indexVal < 0) target.size + indexVal else indexVal)
                        is String -> target.getOrNull(if (indexVal < 0) target.length + indexVal else indexVal)?.toString()
                        else -> null
                    }
                }
            }

            // Function / method call name(args...)
            if (expr.endsWith(")")) {
                val openParen = findMatchingOpenParen(expr, expr.lastIndex)
                if (openParen > 0) {
                    val callee = expr.substring(0, openParen).trim()
                    val argStr = expr.substring(openParen + 1, expr.lastIndex).trim()
                    val (posArgs, kwArgs) = parseCallArgs(argStr)
                    return callByName(callee, posArgs, kwArgs)
                }
            }

            // Dotted math constant like math.pi
            if (expr.startsWith("math.")) {
                return when (expr.removePrefix("math.")) {
                    "pi" -> PI
                    "tau" -> 2.0 * PI
                    "e" -> kotlin.math.E
                    else -> null
                }
            }

            return scope[expr]
        }

        private fun evalFString(template: String): String {
            val out = StringBuilder()
            var i = 0
            while (i < template.length) {
                if (template[i] == '{') {
                    val close = template.indexOf('}', i + 1)
                    if (close > i) {
                        val exprPart = template.substring(i + 1, close)
                        val colonIdx = exprPart.indexOf(':')
                        val valExpr = if (colonIdx > 0) exprPart.substring(0, colonIdx) else exprPart
                        val v = eval(valExpr)
                        if (colonIdx > 0 && v is Number) {
                            val fmt = exprPart.substring(colonIdx + 1)
                            val decimals = Regex("\\.(\\d+)f").find(fmt)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 12)
                            if (decimals != null) {
                                out.append(String.format(java.util.Locale.US, "%.${decimals}f", safeFinite(v.toDouble())))
                            } else {
                                out.append(valueToStr(v))
                            }
                        } else {
                            out.append(valueToStr(v))
                        }
                        i = close + 1
                        continue
                    }
                }
                out.append(template[i])
                i++
            }
            return out.toString()
        }

        private fun parseCallArgs(argStr: String): Pair<List<Any?>, Map<String, Any?>> {
            if (argStr.isBlank()) return emptyList<Any?>() to emptyMap()
            val positional = mutableListOf<Any?>()
            val kwargs = linkedMapOf<String, Any?>()
            splitTopLevelArgs(argStr).forEach { part ->
                val eq = findTopLevelAssign(part)
                if (eq > 0 && part.substring(0, eq).trim().all { it.isLetterOrDigit() || it == '_' }) {
                    val key = part.substring(0, eq).trim()
                    val v = eval(part.substring(eq + 1))
                    kwargs[key] = v
                } else {
                    positional.add(eval(part))
                }
            }
            return positional to kwargs
        }

        private fun callByName(callee: String, pos: List<Any?>, kw: Map<String, Any?>): Any? {
            val cleanName = callee.substringAfterLast('.')
            val c = canvas

            // User-defined Python functions (supports qualified module calls like `character.draw_hero`)
            functions[callee]?.let { return invokeFunc(it, pos, kw) }
            if ('.' in callee) {
                functions[cleanName]?.let { return invokeFunc(it, pos, kw) }
            }

            return when (cleanName) {
                // Math
                "sin" -> sin(num(pos, 0))
                "cos" -> cos(num(pos, 0))
                "tan" -> tan(num(pos, 0))
                "sqrt" -> sqrt(max(0.0, num(pos, 0)))
                "abs" -> abs(num(pos, 0))
                "pow" -> {
                    val res = num(pos, 0).pow(num(pos, 1))
                    if (res.isFinite()) res else 0.0
                }
                "atan2" -> atan2(num(pos, 0), num(pos, 1))
                "hypot" -> hypot(num(pos, 0), num(pos, 1))
                "floor" -> floor(num(pos, 0))
                "ceil" -> ceil(num(pos, 0))
                "radians" -> Math.toRadians(num(pos, 0))
                "degrees" -> Math.toDegrees(num(pos, 0))
                "min" -> {
                    val list = (pos.firstOrNull() as? List<*>)?.mapNotNull(::numOrNull) ?: pos.mapNotNull(::numOrNull)
                    list.minOrNull() ?: 0.0
                }
                "max" -> {
                    val list = (pos.firstOrNull() as? List<*>)?.mapNotNull(::numOrNull) ?: pos.mapNotNull(::numOrNull)
                    list.maxOrNull() ?: 0.0
                }
                "round" -> {
                    val rawDigits = kw["ndigits"]?.let(::numOrNull) ?: pos.getOrNull(1)?.let(::numOrNull) ?: 0.0
                    val digits = if (rawDigits.isFinite()) rawDigits.toInt().coerceIn(0, 12) else 0
                    val factor = 10.0.pow(digits)
                    val res = kotlin.math.round(safeFinite(num(pos, 0)) * factor) / factor
                    if (res.isFinite()) res else 0.0
                }
                "int" -> (numOrNull(pos.firstOrNull()) ?: valueToStr(pos.firstOrNull()).toDoubleOrNull() ?: 0.0).toInt().toDouble()
                "float" -> numOrNull(pos.firstOrNull()) ?: valueToStr(pos.firstOrNull()).toDoubleOrNull() ?: 0.0
                "str" -> valueToStr(pos.firstOrNull())
                "len" -> when (val x = pos.firstOrNull()) {
                    is List<*> -> x.size.toDouble()
                    is String -> x.length.toDouble()
                    else -> 0.0
                }
                "range" -> buildRange(pos)
                "enumerate" -> {
                    val iterable = (pos.firstOrNull() as? List<*>) ?: emptyList<Any?>()
                    iterable.mapIndexed { idx, v -> listOf(idx.toDouble(), v) }
                }
                "zip" -> {
                    val lists = pos.map { (it as? List<*>) ?: emptyList<Any?>() }
                    val minSize = lists.minOfOrNull { it.size } ?: 0
                    (0 until minSize).map { i -> lists.map { it[i] } }
                }
                "rand" -> {
                    val seed = num(pos, 0, kw["seed"])
                    val raw = sin(seed * 12.9898 + 78.233) * 43758.5453
                    raw - floor(raw)
                }

                // Easing & timeline helpers for smooth professional motion graphics
                "lerp" -> {
                    val a = num(pos, 0)
                    val b = num(pos, 1)
                    val f = num(pos, 2)
                    a + (b - a) * f
                }
                "clamp" -> {
                    val v = safeFinite(num(pos, 0))
                    val b1 = safeFinite(num(pos, 1))
                    val b2 = safeFinite(num(pos, 2))
                    v.coerceIn(min(b1, b2), max(b1, b2))
                }
                "scene", "progress" -> {
                    val t = safeFinite(num(pos, 0))
                    val start = safeFinite(num(pos, 1))
                    val end = safeFinite(num(pos, 2))
                    if (end <= start) 1.0 else safeUnit((t - start) / (end - start))
                }
                "smoothstep" -> {
                    val e0 = safeFinite(num(pos, 0))
                    val e1 = safeFinite(num(pos, 1))
                    val x = if (e1 == e0) 0.0 else safeUnit((safeFinite(num(pos, 2)) - e0) / (e1 - e0))
                    x * x * (3.0 - 2.0 * x)
                }
                "ease_in" -> {
                    val x = safeUnit(num(pos, 0))
                    x * x
                }
                "ease_out" -> {
                    val x = safeUnit(num(pos, 0))
                    1.0 - (1.0 - x) * (1.0 - x)
                }
                "ease_in_out" -> {
                    val x = safeUnit(num(pos, 0))
                    if (x < 0.5) 2.0 * x * x else 1.0 - (-2.0 * x + 2.0).pow(2.0) / 2.0
                }
                "ease_out_cubic" -> {
                    val x = safeUnit(num(pos, 0))
                    1.0 - (1.0 - x).pow(3.0)
                }
                "ease_in_out_cubic" -> {
                    val x = safeUnit(num(pos, 0))
                    if (x < 0.5) 4.0 * x * x * x else 1.0 - (-2.0 * x + 2.0).pow(3.0) / 2.0
                }
                "ease_out_back" -> {
                    val x = safeUnit(num(pos, 0))
                    val c1 = 1.70158
                    val c3 = c1 + 1.0
                    1.0 + c3 * (x - 1.0).pow(3.0) + c1 * (x - 1.0).pow(2.0)
                }
                "ease_out_elastic" -> {
                    val x = safeUnit(num(pos, 0))
                    when {
                        x <= 0.0 -> 0.0
                        x >= 1.0 -> 1.0
                        else -> 2.0.pow(-10.0 * x) * sin((x * 10.0 - 0.75) * (2.0 * PI / 3.0)) + 1.0
                    }
                }
                "ease_out_bounce" -> {
                    var x = safeUnit(num(pos, 0))
                    val n1 = 7.5625
                    val d1 = 2.75
                    when {
                        x < 1.0 / d1 -> n1 * x * x
                        x < 2.0 / d1 -> { x -= 1.5 / d1; n1 * x * x + 0.75 }
                        x < 2.5 / d1 -> { x -= 2.25 / d1; n1 * x * x + 0.9375 }
                        else -> { x -= 2.625 / d1; n1 * x * x + 0.984375 }
                    }
                }

                // Colors
                "rgb", "rgba" -> Color.argb(
                    (numOrNull(kw["a"] ?: pos.getOrNull(3))?.let { if (it <= 1.0) it * 255.0 else it } ?: 255.0)
                        .let { if (it.isFinite()) it.toInt().coerceIn(0, 255) else 255 },
                    safeFinite(num(pos, 0)).toInt().coerceIn(0, 255),
                    safeFinite(num(pos, 1)).toInt().coerceIn(0, 255),
                    safeFinite(num(pos, 2)).toInt().coerceIn(0, 255)
                )
                "hsv" -> {
                    val hDeg = (((safeFinite(num(pos, 0)) % 360.0) + 360.0).toFloat()) % 360f
                    val s = safeUnit(numOrNull(pos.getOrNull(1)) ?: 1.0, 1.0).toFloat()
                    val v = safeUnit(numOrNull(pos.getOrNull(2)) ?: 1.0, 1.0).toFloat()
                    val alpha = safeUnit(numOrNull(kw["a"] ?: pos.getOrNull(3)) ?: 1.0, 1.0).toFloat()
                    val base = Color.HSVToColor(floatArrayOf(hDeg, s, v))
                    Color.argb((alpha * 255).toInt(), Color.red(base), Color.green(base), Color.blue(base))
                }
                "hex_alpha" -> {
                    val base = parseColor(pos.getOrNull(0), Color.WHITE)
                    val a = (numOrNull(pos.getOrNull(1) ?: kw["alpha"]) ?: 1.0).coerceIn(0.0, 1.0)
                    applyAlpha(base, a)
                }
                "mix_color" -> {
                    val c1 = parseColor(pos.getOrNull(0), Color.BLACK)
                    val c2 = parseColor(pos.getOrNull(1), Color.WHITE)
                    val f = num(pos, 2).coerceIn(0.0, 1.0).toFloat()
                    Color.argb(
                        (Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * f).toInt().coerceIn(0, 255),
                        (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * f).toInt().coerceIn(0, 255),
                        (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * f).toInt().coerceIn(0, 255),
                        (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * f).toInt().coerceIn(0, 255)
                    )
                }

                // Matrix transforms (camera zoom, logo rotation, Ken Burns motion)
                "save" -> {
                    if (c != null) {
                        c.save()
                        saveDepth++
                    }
                    null
                }
                "restore" -> {
                    if (c != null && saveDepth > 0) {
                        c.restore()
                        saveDepth--
                    }
                    null
                }
                "translate" -> {
                    c?.translate(safeFloat(num(pos, 0, kw["x"])), safeFloat(num(pos, 1, kw["y"])))
                    null
                }
                "rotate" -> {
                    val deg = safeFloat(num(pos, 0, kw["deg"] ?: kw["angle"]))
                    val px = numOrNull(kw["cx"] ?: pos.getOrNull(1))?.let { safeFloat(it) }
                    val py = numOrNull(kw["cy"] ?: pos.getOrNull(2))?.let { safeFloat(it) }
                    if (c != null) {
                        if (px != null && py != null) c.rotate(deg, px, py) else c.rotate(deg)
                    }
                    null
                }
                "scale" -> {
                    val sx = safeFloat(num(pos, 0, kw["sx"]), 1f)
                    val sy = numOrNull(kw["sy"] ?: pos.getOrNull(1))?.let { safeFloat(it, sx) } ?: sx
                    val px = numOrNull(kw["cx"] ?: pos.getOrNull(2))?.let { safeFloat(it) }
                    val py = numOrNull(kw["cy"] ?: pos.getOrNull(3))?.let { safeFloat(it) }
                    if (c != null && sx != 0f && sy != 0f) {
                        if (px != null && py != null) c.scale(sx, sy, px, py) else c.scale(sx, sy)
                    }
                    null
                }

                // Studio backdrops & atmospheric lighting
                "background", "clear" -> {
                    val color = parseColor(kw["color"] ?: kw["fill"] ?: pos.firstOrNull(), Color.rgb(11, 16, 32))
                    c?.drawColor(color)
                    null
                }
                "gradient_bg" -> {
                    if (c != null) {
                        val c1 = parseColor(kw["color1"] ?: pos.getOrNull(0), Color.rgb(8, 12, 28))
                        val c2 = parseColor(kw["color2"] ?: pos.getOrNull(1), Color.rgb(22, 34, 68))
                        val rawAngle = numOrNull(kw["angle"] ?: kw["angle_deg"] ?: pos.getOrNull(2)) ?: 135.0
                        val angleRad = Math.toRadians(if (rawAngle.isFinite()) rawAngle else 135.0)
                        val cx = width / 2f
                        val cy = height / 2f
                        val diag = max(1f, hypot(width.toDouble(), height.toDouble()).toFloat() / 2f)
                        val dx = safeFloat(cos(angleRad) * diag, diag * 0.7f)
                        val dy = safeFloat(sin(angleRad) * diag, diag * 0.7f)
                        val endX = if (abs(dx) < 0.5f && abs(dy) < 0.5f) cx + 1f else cx + dx
                        val endY = if (abs(dx) < 0.5f && abs(dy) < 0.5f) cy + 1f else cy + dy
                        paint.shader = LinearGradient(cx - dx, cy - dy, endX, endY, c1, c2, Shader.TileMode.CLAMP)
                        paint.style = Paint.Style.FILL
                        c.drawRect(0f, 0f, width, height, paint)
                        paint.shader = null
                    }
                    null
                }
                "radial_bg" -> {
                    if (c != null) {
                        val centerColor = parseColor(kw["center"] ?: kw["inner"] ?: pos.getOrNull(0), Color.rgb(28, 48, 86))
                        val edgeColor = parseColor(kw["edge"] ?: kw["outer"] ?: pos.getOrNull(1), Color.rgb(6, 9, 18))
                        val cx = safeFloat(numOrNull(kw["cx"] ?: pos.getOrNull(2)) ?: (width / 2.0), width / 2f)
                        val cy = safeFloat(numOrNull(kw["cy"] ?: pos.getOrNull(3)) ?: (height / 2.0), height / 2f)
                        val rad = safeRadius(numOrNull(kw["radius"] ?: pos.getOrNull(4)) ?: (max(width, height) * 0.72), 10f)
                        paint.shader = RadialGradient(cx, cy, rad, centerColor, edgeColor, Shader.TileMode.CLAMP)
                        paint.style = Paint.Style.FILL
                        c.drawRect(0f, 0f, width, height, paint)
                        paint.shader = null
                    }
                    null
                }
                "vignette" -> {
                    if (c != null) {
                        val rawStr = numOrNull(kw["strength"] ?: pos.getOrNull(0)) ?: 0.5
                        val strength = (if (rawStr.isFinite()) rawStr else 0.5).coerceIn(0.0, 1.0)
                        val outer = Color.argb((strength * 255).toInt(), 0, 0, 0)
                        val rad = max(10f, hypot(width.toDouble(), height.toDouble()).toFloat() * 0.58f)
                        paint.shader = RadialGradient(
                            width / 2f,
                            height / 2f,
                            rad,
                            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, outer),
                            floatArrayOf(0f, 0.55f, 1f),
                            Shader.TileMode.CLAMP
                        )
                        paint.style = Paint.Style.FILL
                        c.drawRect(0f, 0f, width, height, paint)
                        paint.shader = null
                    }
                    null
                }
                "glow_circle" -> {
                    if (c != null) {
                        val cx = safeFloat(num(pos, 0, kw["x"]))
                        val cy = safeFloat(num(pos, 1, kw["y"]))
                        val r = safeRadius(num(pos, 2, kw["r"]), 1f)
                        val base = parseColor(kw["color"] ?: kw["fill"] ?: pos.getOrNull(3), Color.CYAN)
                        val rawInt = numOrNull(kw["intensity"] ?: kw["alpha"] ?: pos.getOrNull(4)) ?: 0.85
                        val intensity = (if (rawInt.isFinite()) rawInt else 0.85).coerceIn(0.0, 1.0)
                        paint.shader = RadialGradient(
                            cx, cy, r,
                            intArrayOf(applyAlpha(base, intensity), applyAlpha(base, intensity * 0.35), applyAlpha(base, 0.0)),
                            floatArrayOf(0f, 0.45f, 1f),
                            Shader.TileMode.CLAMP
                        )
                        paint.style = Paint.Style.FILL
                        c.drawCircle(cx, cy, r, paint)
                        paint.shader = null
                    }
                    null
                }
                "starfield" -> {
                    if (c != null) {
                        val count = (numOrNull(kw["count"] ?: pos.getOrNull(0)) ?: 90.0).let { if (it.isFinite()) it.toInt() else 90 }.coerceIn(5, 300)
                        val tVal = (numOrNull(kw["t"] ?: pos.getOrNull(1)) ?: (numOrNull(scope["t"]) ?: 0.0)).let { if (it.isFinite()) it else 0.0 }
                        val speed = (numOrNull(kw["speed"] ?: pos.getOrNull(2)) ?: 1.0).let { if (it.isFinite()) it else 1.0 }
                        val col = parseColor(kw["color"] ?: pos.getOrNull(3), Color.WHITE)
                        paint.style = Paint.Style.FILL
                        for (i in 0 until count) {
                            val hx = pseudoRand(i * 1.13 + 0.7)
                            val hy = pseudoRand(i * 2.41 + 1.9)
                            val depth = 0.35 + pseudoRand(i * 3.77) * 0.85
                            val drift = ((hx - tVal * speed * depth * 0.06) % 1.0 + 1.0) % 1.0
                            val sx = safeFloat(drift * width)
                            val sy = safeFloat(hy * height)
                            val twinkle = 0.35 + 0.65 * (0.5 + 0.5 * sin(tVal * 3.2 + i * 1.7))
                            paint.color = applyAlpha(col, twinkle * depth.coerceAtMost(1.0))
                            c.drawCircle(sx, sy, safeRadius(depth * 2.4, 0.5f), paint)
                        }
                    }
                    null
                }
                "particles" -> {
                    if (c != null) {
                        val count = (numOrNull(kw["count"] ?: pos.getOrNull(0)) ?: 40.0).let { if (it.isFinite()) it.toInt() else 40 }.coerceIn(5, 200)
                        val tVal = (numOrNull(kw["t"] ?: pos.getOrNull(1)) ?: (numOrNull(scope["t"]) ?: 0.0)).let { if (it.isFinite()) it else 0.0 }
                        val col = parseColor(kw["color"] ?: pos.getOrNull(2), Color.parseColor("#39C5BB"))
                        val maxSize = safeRadius(numOrNull(kw["size"] ?: pos.getOrNull(3)) ?: 10.0, 2f).coerceIn(2f, 48f)
                        val speed = (numOrNull(kw["speed"] ?: pos.getOrNull(4)) ?: 1.0).let { if (it.isFinite()) it else 1.0 }
                        paint.style = Paint.Style.FILL
                        for (i in 0 until count) {
                            val seedX = pseudoRand(i * 4.17 + 0.3)
                            val seedY = pseudoRand(i * 7.31 + 1.1)
                            val depth = 0.3 + pseudoRand(i * 5.91) * 0.7
                            val px = safeFloat((((seedX + sin(tVal * 0.5 * speed + i) * 0.04) % 1.0 + 1.0) % 1.0) * width)
                            val py = safeFloat((((seedY - tVal * 0.045 * speed * depth) % 1.0 + 1.0) % 1.0) * height)
                            val pr = max(1f, maxSize * depth.toFloat())
                            paint.shader = RadialGradient(
                                px, py, pr,
                                applyAlpha(col, 0.42 * depth),
                                applyAlpha(col, 0.0),
                                Shader.TileMode.CLAMP
                            )
                            c.drawCircle(px, py, pr, paint)
                        }
                        paint.shader = null
                    }
                    null
                }
                "grid" -> {
                    if (c != null) {
                        val spacing = safeRadius(numOrNull(kw["spacing"] ?: pos.getOrNull(0)) ?: 56.0, 16f).coerceIn(16f, 240f)
                        val col = parseColor(kw["color"] ?: pos.getOrNull(1), Color.parseColor("#39C5BB"))
                        val alpha = safeAlpha(numOrNull(kw["alpha"] ?: pos.getOrNull(2)), 0.14)
                        val rawOx = safeFloat(numOrNull(kw["offset_x"] ?: pos.getOrNull(3)) ?: 0.0)
                        val rawOy = safeFloat(numOrNull(kw["offset_y"] ?: pos.getOrNull(4)) ?: 0.0)
                        val ox = (rawOx % spacing + spacing) % spacing
                        val oy = (rawOy % spacing + spacing) % spacing
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = 1.5f
                        paint.color = applyAlpha(col, alpha)
                        var x = ox - spacing
                        var guard = 0
                        while (x <= width + spacing && guard < 200) {
                            c.drawLine(x, 0f, x, height, paint)
                            x += spacing
                            guard++
                        }
                        var y = oy - spacing
                        guard = 0
                        while (y <= height + spacing && guard < 200) {
                            c.drawLine(0f, y, width, y, paint)
                            y += spacing
                            guard++
                        }
                    }
                    null
                }
                "wave" -> {
                    if (c != null) {
                        val baseY = safeFloat(numOrNull(kw["y"] ?: pos.getOrNull(0)) ?: (height * 0.65), height * 0.65f)
                        val amp = safeFloat(numOrNull(kw["amplitude"] ?: pos.getOrNull(1)) ?: 40.0, 40f)
                        val freq = safeFloat(numOrNull(kw["freq"] ?: pos.getOrNull(2)) ?: 2.0, 2f)
                        val phase = safeFloat(numOrNull(kw["phase"] ?: pos.getOrNull(3)) ?: 0.0, 0f)
                        val col = parseColor(kw["color"] ?: pos.getOrNull(4), Color.parseColor("#39C5BB"))
                        val strokeW = safeRadius(numOrNull(kw["width"] ?: pos.getOrNull(5)) ?: 4.0, 0.5f)
                        val fillBottom = isTruthy(kw["fill_bottom"] ?: pos.getOrNull(6))
                        val alpha = safeAlpha(numOrNull(kw["alpha"]), 1.0)
                        val path = Path()
                        val steps = 64
                        for (i in 0..steps) {
                            val fx = i.toFloat() / steps.toFloat()
                            val px = fx * width
                            val py = safeFloat(baseY + sin(fx * freq * 2f * PI.toFloat() + phase).toDouble() * amp, baseY)
                            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        if (fillBottom) {
                            val fillPath = Path(path).apply {
                                lineTo(width, height)
                                lineTo(0f, height)
                                close()
                            }
                            val gradTop = safeFloat((baseY - amp).toDouble(), 0f)
                            val gradBottom = if (abs(height - gradTop) < 0.5f) gradTop + 1f else height
                            paint.style = Paint.Style.FILL
                            paint.shader = LinearGradient(
                                0f, gradTop, 0f, gradBottom,
                                applyAlpha(col, alpha * 0.42),
                                applyAlpha(col, 0.0),
                                Shader.TileMode.CLAMP
                            )
                            c.drawPath(fillPath, paint)
                            paint.shader = null
                        }
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = strokeW
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.color = applyAlpha(col, alpha)
                        c.drawPath(path, paint)
                    }
                    null
                }
                "bezier" -> {
                    if (c != null) {
                        val path = Path().apply {
                            moveTo(safeFloat(num(pos, 0)), safeFloat(num(pos, 1)))
                            cubicTo(
                                safeFloat(num(pos, 2)), safeFloat(num(pos, 3)),
                                safeFloat(num(pos, 4)), safeFloat(num(pos, 5)),
                                safeFloat(num(pos, 6)), safeFloat(num(pos, 7))
                            )
                        }
                        val col = parseColor(kw["color"] ?: pos.getOrNull(8), Color.parseColor("#39C5BB"))
                        val strokeW = safeRadius(numOrNull(kw["width"] ?: pos.getOrNull(9)) ?: 4.0, 0.5f)
                        val alpha = safeAlpha(numOrNull(kw["alpha"]), 1.0)
                        paint.style = Paint.Style.STROKE
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.strokeWidth = strokeW
                        paint.color = applyAlpha(col, alpha)
                        c.drawPath(path, paint)
                    }
                    null
                }
                "glass_card" -> {
                    if (c != null) {
                        val x = safeFloat(num(pos, 0, kw["x"]))
                        val y = safeFloat(num(pos, 1, kw["y"]))
                        val wVal = safeFloat(num(pos, 2, kw["w"] ?: kw["width"]))
                        val hVal = safeFloat(num(pos, 3, kw["h"] ?: kw["height"]))
                        val radius = safeRadius(numOrNull(kw["radius"] ?: pos.getOrNull(4)) ?: 24.0, 0f)
                        val fillCol = parseColor(kw["fill"] ?: kw["color"], Color.WHITE)
                        val fillAlpha = safeAlpha(numOrNull(kw["alpha"]), 0.12)
                        val borderCol = parseColor(kw["border_color"] ?: kw["border"] ?: kw["outline"], Color.WHITE)
                        val borderAlpha = safeAlpha(numOrNull(kw["border_alpha"]), 0.28)
                        val rect = RectF(x, y, x + wVal, y + hVal)
                        paint.style = Paint.Style.FILL
                        paint.color = applyAlpha(fillCol, fillAlpha)
                        c.drawRoundRect(rect, radius, radius, paint)
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = 2f
                        paint.color = applyAlpha(borderCol, borderAlpha)
                        c.drawRoundRect(rect, radius, radius, paint)
                    }
                    null
                }
                "lower_third" -> {
                    if (c != null) {
                        val title = valueToStr(pos.getOrNull(0) ?: kw["title"])
                        val subtitle = valueToStr(pos.getOrNull(1) ?: kw["subtitle"])
                        val x = safeFloat(numOrNull(kw["x"] ?: pos.getOrNull(2)) ?: 64.0, 64f)
                        val y = safeFloat(numOrNull(kw["y"] ?: pos.getOrNull(3)) ?: (height - 132.0), height - 132f)
                        val prog = safeUnit(numOrNull(kw["prog"] ?: kw["progress"] ?: kw["p"] ?: pos.getOrNull(4)) ?: 1.0, 1.0)
                        val eased = 1.0 - (1.0 - prog).pow(3.0)
                        val accent = parseColor(kw["accent"] ?: kw["color"] ?: pos.getOrNull(5), Color.parseColor("#39C5BB"))
                        val panelW = max(320f, min(width - x * 2f, max(title.length * 22f, subtitle.length * 14f) + 64f))
                        val panelH = if (subtitle.isNotBlank()) 92f else 62f
                        val slideX = safeFloat(x - (1.0 - eased) * 80.0, x)
                        c.save()
                        try {
                            paint.style = Paint.Style.FILL
                            paint.color = applyAlpha(Color.rgb(10, 15, 28), 0.78 * eased)
                            c.drawRoundRect(RectF(slideX, y, slideX + panelW, y + panelH), 18f, 18f, paint)
                            paint.color = applyAlpha(accent, eased)
                            c.drawRoundRect(RectF(slideX, y, slideX + 8f, y + panelH), 4f, 4f, paint)
                            textPaint.textAlign = Paint.Align.LEFT
                            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                            textPaint.textSize = 32f
                            textPaint.color = applyAlpha(Color.WHITE, eased)
                            c.drawText(title, slideX + 26f, y + 40f, textPaint)
                            if (subtitle.isNotBlank()) {
                                textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                                textPaint.textSize = 21f
                                textPaint.color = applyAlpha(Color.rgb(203, 213, 225), eased)
                                c.drawText(subtitle, slideX + 26f, y + 72f, textPaint)
                            }
                            textPaint.textAlign = Paint.Align.CENTER
                            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                        } finally {
                            c.restore()
                        }
                    }
                    null
                }
                "ring_progress" -> {
                    if (c != null) {
                        val cx = safeFloat(num(pos, 0, kw["x"]))
                        val cy = safeFloat(num(pos, 1, kw["y"]))
                        val r = safeRadius(num(pos, 2, kw["r"]), 4f)
                        val prog = safeUnit(num(pos, 3, kw["prog"] ?: kw["progress"] ?: kw["p"])).toFloat()
                        val col = parseColor(kw["color"] ?: pos.getOrNull(4), Color.parseColor("#39C5BB"))
                        val bgCol = parseColor(kw["bg_color"] ?: pos.getOrNull(5), Color.argb(60, 255, 255, 255))
                        val strokeW = safeRadius(numOrNull(kw["width"] ?: pos.getOrNull(6)) ?: 12.0, 1f)
                        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = strokeW
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.color = bgCol
                        c.drawOval(rect, paint)
                        paint.color = col
                        c.drawArc(rect, -90f, prog * 360f, false, paint)
                    }
                    null
                }

                // Canvas drawing primitives (Miku Python + PIL ImageDraw compatible)
                "circle" -> {
                    if (c != null) {
                        val cx = safeFloat(num(pos, 0, kw["x"]))
                        val cy = safeFloat(num(pos, 1, kw["y"]))
                        val r = safeRadius(num(pos, 2, kw["r"]), 0.5f)
                        val alpha = safeAlpha(numOrNull(kw["alpha"]), 1.0)
                        val fillArg = kw["color"] ?: kw["fill"] ?: pos.getOrNull(3)
                        val strokeWidth = safeRadius(numOrNull(kw["stroke"] ?: kw["width"] ?: pos.getOrNull(4)) ?: 0.0, 0f)
                        if (strokeWidth > 0f) {
                            paint.style = Paint.Style.STROKE
                            paint.strokeWidth = strokeWidth
                            paint.color = applyAlpha(parseColor(kw["outline"] ?: fillArg, Color.CYAN), alpha)
                            c.drawCircle(cx, cy, r, paint)
                        }
                        if (strokeWidth <= 0f || kw["fill"] != null) {
                            paint.style = Paint.Style.FILL
                            paint.color = applyAlpha(parseColor(fillArg, Color.CYAN), alpha)
                            c.drawCircle(cx, cy, r, paint)
                        }
                    }
                    null
                }
                "ellipse" -> {
                    if (c != null) {
                        val bounds = extractBounds(pos)
                        val alpha = safeAlpha(numOrNull(kw["alpha"]), 1.0)
                        val fill = kw["fill"] ?: kw["color"] ?: pos.getOrNull(if (pos.size >= 5) 4 else 1)
                        val outline = kw["outline"]
                        val widthVal = safeRadius(numOrNull(kw["width"]) ?: 2.0, 0.5f)
                        if (fill != null) {
                            paint.style = Paint.Style.FILL
                            paint.color = applyAlpha(parseColor(fill, Color.WHITE), alpha)
                            c.drawOval(bounds, paint)
                        }
                        if (outline != null) {
                            paint.style = Paint.Style.STROKE
                            paint.strokeWidth = widthVal
                            paint.color = applyAlpha(parseColor(outline, Color.WHITE), alpha)
                            c.drawOval(bounds, paint)
                        }
                    }
                    null
                }
                "rect", "rectangle" -> {
                    if (c != null) {
                        val alpha = safeAlpha(numOrNull(kw["alpha"]), 1.0)
                        if (callee.contains("draw.", ignoreCase = true) || pos.firstOrNull() is List<*>) {
                            val bounds = extractBounds(pos)
                            val fill = kw["fill"] ?: kw["color"]
                            val outline = kw["outline"]
                            val widthVal = safeRadius(numOrNull(kw["width"]) ?: 2.0, 0.5f)
                            val radius = safeRadius(numOrNull(kw["radius"]) ?: 0.0, 0f)
                            if (fill != null || outline == null) {
                                paint.style = Paint.Style.FILL
                                paint.color = applyAlpha(parseColor(fill, Color.WHITE), alpha)
                                c.drawRoundRect(bounds, radius, radius, paint)
                            }
                            if (outline != null) {
                                paint.style = Paint.Style.STROKE
                                paint.strokeWidth = widthVal
                                paint.color = applyAlpha(parseColor(outline, Color.WHITE), alpha)
                                c.drawRoundRect(bounds, radius, radius, paint)
                            }
                        } else {
                            val x = safeFloat(num(pos, 0, kw["x"]))
                            val y = safeFloat(num(pos, 1, kw["y"]))
                            val wVal = safeFloat(num(pos, 2, kw["w"] ?: kw["width"]))
                            val hVal = safeFloat(num(pos, 3, kw["h"] ?: kw["height"]))
                            val col = applyAlpha(parseColor(kw["color"] ?: kw["fill"] ?: pos.getOrNull(4), Color.WHITE), alpha)
                            val radius = safeRadius(numOrNull(kw["radius"] ?: pos.getOrNull(5)) ?: 0.0, 0f)
                            paint.style = Paint.Style.FILL
                            paint.color = col
                            c.drawRoundRect(RectF(x, y, x + wVal, y + hVal), radius, radius, paint)
                        }
                    }
                    null
                }
                "line" -> {
                    if (c != null) {
                        val pts = extractPointList(pos)
                        val alpha = safeAlpha(numOrNull(kw["alpha"]), 1.0)
                        val col = applyAlpha(parseColor(kw["color"] ?: kw["fill"] ?: pos.getOrNull(4), Color.WHITE), alpha)
                        val strokeW = safeRadius(numOrNull(kw["width"] ?: pos.getOrNull(5)) ?: 3.0, 0.5f)
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = strokeW
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.color = col
                        if (pts.size >= 2) {
                            for (i in 0 until pts.size - 1) {
                                c.drawLine(pts[i].first, pts[i].second, pts[i + 1].first, pts[i + 1].second, paint)
                            }
                        } else if (pos.size >= 4) {
                            c.drawLine(
                                safeFloat(num(pos, 0)),
                                safeFloat(num(pos, 1)),
                                safeFloat(num(pos, 2)),
                                safeFloat(num(pos, 3)),
                                paint
                            )
                        }
                    }
                    null
                }
                "polygon" -> {
                    if (c != null) {
                        val alpha = safeAlpha(numOrNull(kw["alpha"]), 1.0)
                        val rawPts = (pos.firstOrNull() as? List<*>) ?: emptyList<Any?>()
                        val pts = rawPts.mapNotNull { item ->
                            val pair = item as? List<*> ?: return@mapNotNull null
                            val px = numOrNull(pair.getOrNull(0))?.let { safeFloat(it) } ?: return@mapNotNull null
                            val py = numOrNull(pair.getOrNull(1))?.let { safeFloat(it) } ?: return@mapNotNull null
                            px to py
                        }
                        if (pts.size >= 3) {
                            val path = Path().apply {
                                moveTo(pts[0].first, pts[0].second)
                                for (i in 1 until pts.size) lineTo(pts[i].first, pts[i].second)
                                close()
                            }
                            paint.style = Paint.Style.FILL
                            paint.color = applyAlpha(parseColor(kw["color"] ?: kw["fill"] ?: pos.getOrNull(1), Color.CYAN), alpha)
                            c.drawPath(path, paint)
                            kw["outline"]?.let { outCol ->
                                paint.style = Paint.Style.STROKE
                                paint.strokeWidth = safeRadius(numOrNull(kw["width"]) ?: 2.0, 0.5f)
                                paint.color = applyAlpha(parseColor(outCol, Color.WHITE), alpha)
                                c.drawPath(path, paint)
                            }
                        }
                    }
                    null
                }
                "arc" -> {
                    if (c != null) {
                        val alpha = safeAlpha(numOrNull(kw["alpha"]), 1.0)
                        val bounds = if (pos.firstOrNull() is List<*>) {
                            extractBounds(pos)
                        } else {
                            val x = safeFloat(num(pos, 0))
                            val y = safeFloat(num(pos, 1))
                            val wVal = safeFloat(num(pos, 2))
                            val hVal = safeFloat(num(pos, 3))
                            RectF(x, y, x + wVal, y + hVal)
                        }
                        val offset = if (pos.firstOrNull() is List<*>) 1 else 4
                        val startDeg = safeFloat(num(pos, offset, kw["start"]))
                        val endOrSweep = safeFloat(num(pos, offset + 1, kw["end"] ?: kw["sweep"]))
                        val sweep = if (kw.containsKey("end")) endOrSweep - startDeg else endOrSweep
                        paint.style = Paint.Style.STROKE
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.strokeWidth = safeRadius(numOrNull(kw["width"] ?: pos.getOrNull(offset + 3)) ?: 4.0, 0.5f)
                        paint.color = applyAlpha(parseColor(kw["color"] ?: kw["fill"] ?: pos.getOrNull(offset + 2), Color.CYAN), alpha)
                        c.drawArc(bounds, startDeg, sweep, false, paint)
                    }
                    null
                }
                "text" -> {
                    if (c != null) {
                        val (x, y, label) = if (pos.firstOrNull() is List<*>) {
                            val xy = pos.firstOrNull() as List<*>
                            Triple(
                                safeFloat(numOrNull(xy.getOrNull(0)) ?: (width / 2.0), width / 2f),
                                safeFloat(numOrNull(xy.getOrNull(1)) ?: (height / 2.0), height / 2f),
                                valueToStr(pos.getOrNull(1) ?: kw["text"])
                            )
                        } else if (pos.firstOrNull() is String) {
                            Triple(
                                safeFloat(numOrNull(kw["x"] ?: pos.getOrNull(1)) ?: (width / 2.0), width / 2f),
                                safeFloat(numOrNull(kw["y"] ?: pos.getOrNull(2)) ?: (height / 2.0), height / 2f),
                                valueToStr(pos.getOrNull(0))
                            )
                        } else {
                            Triple(
                                safeFloat(num(pos, 0)),
                                safeFloat(num(pos, 1)),
                                valueToStr(pos.getOrNull(2) ?: kw["text"])
                            )
                        }
                        val sizePx = safeRadius(numOrNull(kw["size"] ?: pos.getOrNull(3)) ?: 36.0, 10f).coerceIn(10f, 200f)
                        val colorArg = kw["color"] ?: kw["fill"] ?: pos.getOrNull(4)
                        val alpha = safeAlpha(numOrNull(kw["alpha"]), 1.0)
                        val align = valueToStr(kw["align"]).lowercase()
                        val bold = if (kw.containsKey("bold")) isTruthy(kw["bold"]) else true
                        val shadow = if (kw.containsKey("shadow")) isTruthy(kw["shadow"]) else false
                        textPaint.textSize = sizePx
                        textPaint.typeface = Typeface.create(
                            Typeface.SANS_SERIF,
                            if (bold) Typeface.BOLD else Typeface.NORMAL
                        )
                        textPaint.textAlign = when (align) {
                            "left" -> Paint.Align.LEFT
                            "right" -> Paint.Align.RIGHT
                            else -> Paint.Align.CENTER
                        }
                        if (shadow) {
                            textPaint.setShadowLayer(sizePx * 0.2f, 0f, sizePx * 0.08f, applyAlpha(Color.BLACK, alpha * 0.7))
                        } else {
                            textPaint.clearShadowLayer()
                        }
                        textPaint.color = applyAlpha(parseColor(colorArg, Color.WHITE), alpha)
                        c.drawText(label, x, y, textPaint)
                        textPaint.clearShadowLayer()
                        textPaint.textAlign = Paint.Align.CENTER
                    }
                    null
                }
                "new", "Draw" -> null
                else -> null
            }
        }

        private fun applyAlpha(color: Int, alpha: Double): Int {
            val safeA = if (alpha.isFinite()) alpha.coerceIn(0.0, 1.0) else 0.0
            val a = (Color.alpha(color) * safeA).toInt().coerceIn(0, 255)
            return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
        }

        private fun pseudoRand(seed: Double): Double {
            val raw = sin(safeFinite(seed) * 12.9898 + 78.233) * 43758.5453
            return raw - floor(raw)
        }

        private fun buildRange(pos: List<Any?>): List<Double> {
            val start: Int
            val stop: Int
            val step: Int
            when (pos.size) {
                0 -> return emptyList()
                1 -> {
                    start = 0
                    stop = safeFinite(num(pos, 0)).toInt()
                    step = 1
                }
                2 -> {
                    start = safeFinite(num(pos, 0)).toInt()
                    stop = safeFinite(num(pos, 1)).toInt()
                    step = 1
                }
                else -> {
                    start = safeFinite(num(pos, 0)).toInt()
                    stop = safeFinite(num(pos, 1)).toInt()
                    step = safeFinite(num(pos, 2)).toInt().takeIf { it != 0 } ?: 1
                }
            }
            val result = ArrayList<Double>()
            var cur = start
            var safety = 0
            while ((if (step > 0) cur < stop else cur > stop) && safety < 5_000) {
                result.add(cur.toDouble())
                cur += step
                safety++
            }
            return result
        }

        private fun extractBounds(pos: List<Any?>): RectF {
            val first = pos.firstOrNull() as? List<*>
            return if (first != null) {
                if (first.size >= 4) {
                    RectF(
                        safeFloat(numOrNull(first[0]) ?: 0.0),
                        safeFloat(numOrNull(first[1]) ?: 0.0),
                        safeFloat(numOrNull(first[2]) ?: 0.0),
                        safeFloat(numOrNull(first[3]) ?: 0.0)
                    )
                } else if (first.size == 2 && first[0] is List<*> && first[1] is List<*>) {
                    val p0 = first[0] as List<*>
                    val p1 = first[1] as List<*>
                    RectF(
                        safeFloat(numOrNull(p0.getOrNull(0)) ?: 0.0),
                        safeFloat(numOrNull(p0.getOrNull(1)) ?: 0.0),
                        safeFloat(numOrNull(p1.getOrNull(0)) ?: 0.0),
                        safeFloat(numOrNull(p1.getOrNull(1)) ?: 0.0)
                    )
                } else RectF()
            } else {
                RectF(
                    safeFloat(num(pos, 0)),
                    safeFloat(num(pos, 1)),
                    safeFloat(num(pos, 2)),
                    safeFloat(num(pos, 3))
                )
            }
        }

        private fun extractPointList(pos: List<Any?>): List<Pair<Float, Float>> {
            val list = (pos.firstOrNull() as? List<*>) ?: return emptyList()
            if (list.size == 4 && numOrNull(list[0]) != null) {
                return listOf(
                    safeFloat(numOrNull(list[0]) ?: 0.0) to safeFloat(numOrNull(list[1]) ?: 0.0),
                    safeFloat(numOrNull(list[2]) ?: 0.0) to safeFloat(numOrNull(list[3]) ?: 0.0)
                )
            }
            return list.mapNotNull { entry ->
                val pair = entry as? List<*> ?: return@mapNotNull null
                val x = numOrNull(pair.getOrNull(0))?.let { safeFloat(it) } ?: return@mapNotNull null
                val y = numOrNull(pair.getOrNull(1))?.let { safeFloat(it) } ?: return@mapNotNull null
                x to y
            }
        }

        private fun parseColor(raw: Any?, fallback: Int): Int {
            return when (raw) {
                is Number -> raw.toInt()
                is String -> {
                    val s = raw.trim()
                    try {
                        when {
                            s.startsWith("#") && s.length == 4 -> {
                                val r = s[1].toString().repeat(2)
                                val g = s[2].toString().repeat(2)
                                val b = s[3].toString().repeat(2)
                                Color.parseColor("#$r$g$b")
                            }
                            s.startsWith("#") && s.length == 5 -> {
                                val r = s[1].toString().repeat(2)
                                val g = s[2].toString().repeat(2)
                                val b = s[3].toString().repeat(2)
                                val a = s[4].toString().repeat(2)
                                Color.parseColor("#$a$r$g$b")
                            }
                            s.startsWith("#") -> Color.parseColor(s)
                            s.lowercase().startsWith("rgba(") && s.endsWith(")") -> {
                                val parts = s.substring(5, s.length - 1).split(',').map { it.trim().toDoubleOrNull() ?: 0.0 }
                                val aVal = parts.getOrNull(3) ?: 1.0
                                val aInt = if (aVal <= 1.0) (aVal * 255).toInt() else aVal.toInt()
                                Color.argb(aInt.coerceIn(0, 255), parts.getOrElse(0) { 0.0 }.toInt().coerceIn(0, 255), parts.getOrElse(1) { 0.0 }.toInt().coerceIn(0, 255), parts.getOrElse(2) { 0.0 }.toInt().coerceIn(0, 255))
                            }
                            s.lowercase().startsWith("rgb(") && s.endsWith(")") -> {
                                val parts = s.substring(4, s.length - 1).split(',').map { it.trim().toDoubleOrNull() ?: 0.0 }
                                Color.rgb(parts.getOrElse(0) { 0.0 }.toInt().coerceIn(0, 255), parts.getOrElse(1) { 0.0 }.toInt().coerceIn(0, 255), parts.getOrElse(2) { 0.0 }.toInt().coerceIn(0, 255))
                            }
                            else -> Color.parseColor(s.lowercase())
                        }
                    } catch (_: Exception) {
                        fallback
                    }
                }
                is List<*> -> {
                    val r = numOrNull(raw.getOrNull(0))?.toInt()?.coerceIn(0, 255) ?: return fallback
                    val g = numOrNull(raw.getOrNull(1))?.toInt()?.coerceIn(0, 255) ?: return fallback
                    val b = numOrNull(raw.getOrNull(2))?.toInt()?.coerceIn(0, 255) ?: return fallback
                    val aRaw = numOrNull(raw.getOrNull(3)) ?: 255.0
                    val a = (if (aRaw <= 1.0) aRaw * 255.0 else aRaw).toInt().coerceIn(0, 255)
                    Color.argb(a, r, g, b)
                }
                else -> fallback
            }
        }

        private fun num(pos: List<Any?>, idx: Int, fallbackVal: Any? = null): Double =
            numOrNull(fallbackVal) ?: numOrNull(pos.getOrNull(idx)) ?: 0.0
    }

    private fun numOrNull(v: Any?): Double? = when (v) {
        is Double -> v
        is Int -> v.toDouble()
        is Float -> v.toDouble()
        is Long -> v.toDouble()
        else -> null
    }

    private fun valueToStr(v: Any?): String = when (v) {
        null -> ""
        is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
        else -> v.toString()
    }

    private fun isTruthy(v: Any?): Boolean = when (v) {
        null -> false
        is Boolean -> v
        is Number -> v.toDouble() != 0.0
        is String -> v.isNotEmpty()
        is Collection<*> -> v.isNotEmpty()
        else -> true
    }

    private fun isEscapedQuote(s: String, idx: Int): Boolean {
        var backslashes = 0
        var j = idx - 1
        while (j >= 0 && s[j] == '\\') {
            backslashes++
            j--
        }
        return backslashes % 2 == 1
    }

    private fun splitTopLevelArgs(s: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var inSingle = false
        var inDouble = false
        var start = 0
        for (i in s.indices) {
            val c = s[i]
            if (c == '\'' && !inDouble && !isEscapedQuote(s, i)) inSingle = !inSingle
            else if (c == '"' && !inSingle && !isEscapedQuote(s, i)) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                    ',' -> if (depth == 0) {
                        val part = s.substring(start, i).trim()
                        if (part.isNotEmpty()) out.add(part)
                        start = i + 1
                    }
                }
            }
        }
        val tail = s.substring(start).trim()
        if (tail.isNotEmpty()) out.add(tail)
        return out
    }

    private fun matchingClose(s: String, openIdx: Int): Int {
        val open = s[openIdx]
        val close = when (open) {
            '(' -> ')'
            '[' -> ']'
            '{' -> '}'
            else -> return -1
        }
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in openIdx until s.length) {
            val c = s[i]
            if (c == '\'' && !inDouble && !isEscapedQuote(s, i)) inSingle = !inSingle
            else if (c == '"' && !inSingle && !isEscapedQuote(s, i)) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                if (c == open) depth++
                else if (c == close) {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun findMatchingOpenParen(s: String, closeIdx: Int): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in closeIdx downTo 0) {
            val c = s[i]
            if (c == '\'' && !inDouble && !isEscapedQuote(s, i)) inSingle = !inSingle
            else if (c == '"' && !inSingle && !isEscapedQuote(s, i)) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                if (c == ')') depth++
                else if (c == '(') {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun findMatchingOpenBracket(s: String, closeIdx: Int): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in closeIdx downTo 0) {
            val c = s[i]
            if (c == '\'' && !inDouble && !isEscapedQuote(s, i)) inSingle = !inSingle
            else if (c == '"' && !inSingle && !isEscapedQuote(s, i)) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                if (c == ']') depth++
                else if (c == '[') {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun findKeywordOutsideParens(s: String, kw: String): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in 0..s.length - kw.length) {
            val c = s[i]
            if (c == '\'' && !inDouble && !isEscapedQuote(s, i)) inSingle = !inSingle
            else if (c == '"' && !inSingle && !isEscapedQuote(s, i)) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                }
                if (depth == 0 && s.startsWith(kw, i)) return i
            }
        }
        return -1
    }

    private fun findOperatorOutsideParens(s: String, op: String): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in 0..s.length - op.length) {
            val c = s[i]
            if (c == '\'' && !inDouble && !isEscapedQuote(s, i)) inSingle = !inSingle
            else if (c == '"' && !inSingle && !isEscapedQuote(s, i)) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                }
                if (depth == 0 && s.startsWith(op, i)) return i
            }
        }
        return -1
    }

    private fun findLastAdditiveOperator(s: String): Pair<Int, Char>? {
        var depth = 0
        var inSingle = false
        var inDouble = false
        var match: Pair<Int, Char>? = null
        for (i in s.indices) {
            val c = s[i]
            if (c == '\'' && !inDouble && !isEscapedQuote(s, i)) inSingle = !inSingle
            else if (c == '"' && !inSingle && !isEscapedQuote(s, i)) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                    '+', '-' -> if (depth == 0 && i > 0) {
                        val trimmedBefore = s.substring(0, i).trimEnd()
                        val prev = trimmedBefore.lastOrNull()
                        val isSciExponent = (prev == 'e' || prev == 'E') &&
                            s[i - 1] == prev &&
                            trimmedBefore.length >= 2 &&
                            (trimmedBefore[trimmedBefore.length - 2].isDigit() || trimmedBefore[trimmedBefore.length - 2] == '.')
                        if (!isSciExponent && prev != null && prev !in setOf('+', '-', '*', '/', '%', '=', '<', '>', '(', '[', ',', ':')) {
                            match = i to c
                        }
                    }
                }
            }
        }
        return match
    }

    private fun findLastMultiplicativeOperator(s: String): Pair<Int, String>? {
        var depth = 0
        var inSingle = false
        var inDouble = false
        var match: Pair<Int, String>? = null
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                    '*' -> if (depth == 0 && s.getOrNull(i + 1) != '*' && s.getOrNull(i - 1) != '*') {
                        match = i to "*"
                    }
                    '/' -> if (depth == 0) {
                        if (s.getOrNull(i + 1) == '/') {
                            match = i to "//"
                            i++
                        } else {
                            match = i to "/"
                        }
                    }
                    '%' -> if (depth == 0) match = i to "%"
                }
            }
            i++
        }
        return match
    }

    private fun findFirstPowerOperator(s: String): Int? {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in 0 until s.length - 1) {
            val c = s[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                }
                if (depth == 0 && s[i] == '*' && s[i + 1] == '*') return i
            }
        }
        return null
    }
}
