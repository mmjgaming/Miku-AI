package com.example.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AppLanguage
import com.example.data.model.LiveAiStatus
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusEmerald
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val GAME_PREFS = "miku_minigame_prefs"
private const val KEY_BEST_SCORE = "beat_catch_best_score"

private enum class BeatKind { TEAL, VIOLET, GOLD, GLITCH }

private data class FallingBeat(
    val id: Long,
    val xFraction: Float,
    val yFraction: Float,
    val speedPerSec: Float,
    val radiusFraction: Float,
    val kind: BeatKind,
    val phase: Float
)

private data class CatchBurst(
    val xFraction: Float,
    val yFraction: Float,
    val color: Color,
    val ageSec: Float,
    val label: String
)

private val MikuCyan = Color(0xFF39C5BB)
private val MikuViolet = Color(0xFFA78BFA)
private val MikuGold = Color(0xFFFBBF24)
private val MikuCoral = Color(0xFFF87171)

/**
 * Lightweight Compose Canvas arcade mini-game ("Miku Beat Catch") so users can play
 * while Miku AI thinks, writes multi-file code, or renders images/videos.
 */
@Composable
fun MikuMiniGameDialog(
    isGenerating: Boolean,
    liveStatus: LiveAiStatus,
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences(GAME_PREFS, Context.MODE_PRIVATE)
    }

    var score by remember { mutableIntStateOf(0) }
    var bestScore by remember { mutableIntStateOf(prefs.getInt(KEY_BEST_SCORE, 0)) }
    var lives by remember { mutableIntStateOf(3) }
    var combo by remember { mutableIntStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }
    var isGameOver by remember { mutableStateOf(false) }
    var paddleX by remember { mutableFloatStateOf(0.5f) }
    var catchFlash by remember { mutableFloatStateOf(0f) }

    val beats = remember { mutableStateListOf<FallingBeat>() }
    val bursts = remember { mutableStateListOf<CatchBurst>() }
    var nextId by remember { mutableStateOf(1L) }
    var spawnTimer by remember { mutableFloatStateOf(0.25f) }
    var elapsedPlaySec by remember { mutableFloatStateOf(0f) }

    val multiplier = when {
        combo >= 18 -> 4
        combo >= 10 -> 3
        combo >= 5 -> 2
        else -> 1
    }

    fun updateBest(newScore: Int) {
        if (newScore > bestScore) {
            bestScore = newScore
            prefs.edit().putInt(KEY_BEST_SCORE, newScore).apply()
        }
    }

    fun resetGame() {
        score = 0
        lives = 3
        combo = 0
        isPaused = false
        isGameOver = false
        paddleX = 0.5f
        catchFlash = 0f
        spawnTimer = 0.2f
        elapsedPlaySec = 0f
        beats.clear()
        bursts.clear()
    }

    LaunchedEffect(isPaused, isGameOver) {
        if (isPaused || isGameOver) return@LaunchedEffect
        var lastNanos = 0L
        while (!isPaused && !isGameOver) {
            val frameNanos = withFrameNanos { it }
            if (lastNanos == 0L) {
                lastNanos = frameNanos
                continue
            }
            val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = frameNanos
            elapsedPlaySec += dt

            if (catchFlash > 0f) {
                catchFlash = (catchFlash - dt * 3.8f).coerceAtLeast(0f)
            }

            // Spawn falling beats with gentle difficulty ramp
            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                val ramp = (elapsedPlaySec / 55f).coerceIn(0f, 1f)
                val roll = Random.nextFloat()
                val kind = when {
                    roll < 0.14f + ramp * 0.09f -> BeatKind.GLITCH
                    roll < 0.25f -> BeatKind.GOLD
                    roll < 0.48f -> BeatKind.VIOLET
                    else -> BeatKind.TEAL
                }
                val baseSpeed = when (kind) {
                    BeatKind.GOLD -> 0.48f
                    BeatKind.VIOLET -> 0.40f
                    BeatKind.GLITCH -> 0.36f
                    BeatKind.TEAL -> 0.33f
                }
                beats.add(
                    FallingBeat(
                        id = nextId++,
                        xFraction = 0.10f + Random.nextFloat() * 0.80f,
                        yFraction = -0.06f,
                        speedPerSec = baseSpeed + ramp * 0.28f + Random.nextFloat() * 0.06f,
                        radiusFraction = if (kind == BeatKind.GOLD) 0.036f else 0.042f,
                        kind = kind,
                        phase = Random.nextFloat() * (2f * PI.toFloat())
                    )
                )
                spawnTimer = (0.78f - ramp * 0.36f) + Random.nextFloat() * 0.22f
            }

            val paddleHalfWidth = 0.145f
            val paddleY = 0.885f
            val catchZoneTop = paddleY - 0.045f
            val catchZoneBottom = paddleY + 0.040f

            // Advance beats & check catches
            var i = beats.lastIndex
            while (i >= 0) {
                val b = beats[i]
                val nextY = b.yFraction + b.speedPerSec * dt
                val caught = nextY in catchZoneTop..catchZoneBottom &&
                    abs(b.xFraction - paddleX) <= paddleHalfWidth + b.radiusFraction * 0.65f

                if (caught) {
                    beats.removeAt(i)
                    when (b.kind) {
                        BeatKind.GLITCH -> {
                            combo = 0
                            lives = (lives - 1).coerceAtLeast(0)
                            bursts.add(CatchBurst(b.xFraction, paddleY, MikuCoral, 0f, "-1 ♥"))
                            if (lives <= 0) {
                                isGameOver = true
                            }
                        }

                        BeatKind.TEAL -> {
                            combo += 1
                            val gained = 10 * multiplier
                            score += gained
                            updateBest(score)
                            catchFlash = 1f
                            bursts.add(CatchBurst(b.xFraction, paddleY, MikuCyan, 0f, "+$gained"))
                        }

                        BeatKind.VIOLET -> {
                            combo += 1
                            val gained = 25 * multiplier
                            score += gained
                            updateBest(score)
                            catchFlash = 1f
                            bursts.add(CatchBurst(b.xFraction, paddleY, MikuViolet, 0f, "+$gained"))
                        }

                        BeatKind.GOLD -> {
                            combo += 1
                            val gained = 40 * multiplier
                            score += gained
                            updateBest(score)
                            catchFlash = 1f
                            bursts.add(CatchBurst(b.xFraction, paddleY, MikuGold, 0f, "+$gained"))
                        }
                    }
                } else if (nextY > 1.06f) {
                    beats.removeAt(i)
                    if (b.kind != BeatKind.GLITCH) {
                        combo = 0
                        lives = (lives - 1).coerceAtLeast(0)
                        bursts.add(CatchBurst(b.xFraction, 0.96f, MikuCoral, 0f, "MISS"))
                        if (lives <= 0) {
                            isGameOver = true
                        }
                    }
                } else {
                    beats[i] = b.copy(yFraction = nextY)
                }
                i--
            }

            // Advance visual catch bursts
            var j = bursts.lastIndex
            while (j >= 0) {
                val burst = bursts[j]
                val nextAge = burst.ageSec + dt
                if (nextAge >= 0.45f) {
                    bursts.removeAt(j)
                } else {
                    bursts[j] = burst.copy(ageSec = nextAge)
                }
                j--
            }
        }
    }

    val bn = language == AppLanguage.BN

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp)
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("miku_minigame_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MikuCyan.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MikuCyan.copy(alpha = 0.16f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SportsEsports,
                                contentDescription = null,
                                tint = MikuCyan,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (bn) "মিকু বিট ক্যাচ" else "Miku Beat Catch",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (bn) "ড্র্যাগ বা ট্যাপ করে নোট ধরুন · লাল ✕ এড়িয়ে চলুন"
                                else "Drag or tap to catch beats · Dodge red ✕",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(
                            onClick = { if (!isGameOver) isPaused = !isPaused },
                            modifier = Modifier.testTag("minigame_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (isPaused) "Resume game" else "Pause game"
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("minigame_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close mini-game"
                            )
                        }
                    }
                }

                // Live AI status banner (shows progress while waiting, or "Ready!" button once done)
                if (isGenerating) {
                    val pct = (liveStatus.progressPercent ?: 12).coerceIn(0, 100)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MikuCyan.copy(alpha = 0.28f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MikuCyan)
                                    )
                                    Text(
                                        text = liveStatus.stageLabel.ifBlank { liveStatus.message.ifBlank { "Working…" } },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = MikuCyan
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MikuCyan.copy(alpha = 0.16f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((pct / 100f).coerceIn(0.05f, 1f))
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.horizontalGradient(listOf(MikuCyan, MikuViolet))
                                        )
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StatusEmerald.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (bn) "মিকুর উত্তর তৈরি!" else "Miku finished! Ready to view.",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FilledTonalButton(
                                onClick = onDismiss,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.testTag("minigame_view_reply_button")
                            ) {
                                Text(
                                    text = if (bn) "দেখুন" else "View",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }

                // HUD: Score, Best, Combo, Lives
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HudStat(label = if (bn) "স্কোর" else "SCORE", value = score.toString(), color = MikuCyan)
                        HudStat(label = if (bn) "সর্বোচ্চ" else "BEST", value = bestScore.toString(), color = MikuViolet)
                        HudStat(
                            label = if (bn) "কম্বো" else "COMBO",
                            value = "x$multiplier",
                            color = if (multiplier >= 2) MikuGold else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(3) { idx ->
                            Icon(
                                imageVector = if (idx < lives) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (idx < lives) "Heart remaining" else "Heart lost",
                                tint = if (idx < lives) MikuCoral else MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Arcade Canvas Arena
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF0A1018),
                                    Color(0xFF101927),
                                    Color(0xFF0E1722)
                                )
                            )
                        )
                        .testTag("minigame_canvas")
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                if (size.width > 0) {
                                    paddleX = (offset.x / size.width.toFloat()).coerceIn(0.14f, 0.86f)
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                if (size.width > 0) {
                                    paddleX = (change.position.x / size.width.toFloat()).coerceIn(0.14f, 0.86f)
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height

                        // Subtle synthwave lane grid lines
                        val laneColor = Color.White.copy(alpha = 0.05f)
                        for (lane in 1..4) {
                            val lx = w * (lane / 5f)
                            drawLine(
                                color = laneColor,
                                start = Offset(lx, 0f),
                                end = Offset(lx, h),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        val catcherLineY = h * 0.885f
                        drawLine(
                            color = MikuCyan.copy(alpha = 0.14f),
                            start = Offset(0f, catcherLineY),
                            end = Offset(w, catcherLineY),
                            strokeWidth = 1.dp.toPx()
                        )

                        // Falling beats
                        beats.forEach { beat ->
                            val cx = beat.xFraction * w
                            val cy = beat.yFraction * h
                            val r = beat.radiusFraction * w

                            when (beat.kind) {
                                BeatKind.TEAL -> {
                                    drawCircle(color = MikuCyan.copy(alpha = 0.24f), radius = r * 1.45f, center = Offset(cx, cy))
                                    drawCircle(color = MikuCyan, radius = r, center = Offset(cx, cy))
                                    drawCircle(color = Color.White.copy(alpha = 0.8f), radius = r * 0.35f, center = Offset(cx - r * 0.25f, cy - r * 0.25f))
                                }

                                BeatKind.VIOLET -> {
                                    val pulse = 1f + sin(elapsedPlaySec * 8f + beat.phase) * 0.12f
                                    drawCircle(color = MikuViolet.copy(alpha = 0.26f), radius = r * 1.55f * pulse, center = Offset(cx, cy))
                                    val diamond = Path().apply {
                                        moveTo(cx, cy - r * 1.15f)
                                        lineTo(cx + r * 1.05f, cy)
                                        lineTo(cx, cy + r * 1.15f)
                                        lineTo(cx - r * 1.05f, cy)
                                        close()
                                    }
                                    drawPath(diamond, color = MikuViolet)
                                    drawCircle(color = Color.White.copy(alpha = 0.75f), radius = r * 0.28f, center = Offset(cx, cy))
                                }

                                BeatKind.GOLD -> {
                                    drawCircle(color = MikuGold.copy(alpha = 0.30f), radius = r * 1.75f, center = Offset(cx, cy))
                                    val star = Path()
                                    val points = 8
                                    for (p in 0 until points) {
                                        val angle = (p * PI / 4.0) + elapsedPlaySec * 3.5f
                                        val rad = if (p % 2 == 0) r * 1.3f else r * 0.56f
                                        val sx = cx + (cos(angle) * rad).toFloat()
                                        val sy = cy + (sin(angle) * rad).toFloat()
                                        if (p == 0) star.moveTo(sx, sy) else star.lineTo(sx, sy)
                                    }
                                    star.close()
                                    drawPath(star, color = MikuGold)
                                }

                                BeatKind.GLITCH -> {
                                    drawCircle(color = MikuCoral.copy(alpha = 0.22f), radius = r * 1.35f, center = Offset(cx, cy))
                                    val s = r * 0.75f
                                    drawLine(
                                        color = MikuCoral,
                                        start = Offset(cx - s, cy - s),
                                        end = Offset(cx + s, cy + s),
                                        strokeWidth = 3.5.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                    drawLine(
                                        color = MikuCoral,
                                        start = Offset(cx + s, cy - s),
                                        end = Offset(cx - s, cy + s),
                                        strokeWidth = 3.5.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }

                        // Catch burst rings
                        bursts.forEach { burst ->
                            val t = (burst.ageSec / 0.45f).coerceIn(0f, 1f)
                            val radius = (16f + t * 38f).dp.toPx()
                            drawCircle(
                                color = burst.color.copy(alpha = (1f - t) * 0.75f),
                                radius = radius,
                                center = Offset(burst.xFraction * w, burst.yFraction * h),
                                style = Stroke(width = (3f - t * 2f).coerceAtLeast(1f).dp.toPx())
                            )
                        }

                        // Player paddle catcher
                        val paddleW = w * 0.29f
                        val paddleH = 14.dp.toPx()
                        val marginPx = 8.dp.toPx()
                        val maxLeft = (w - paddleW - marginPx).coerceAtLeast(marginPx)
                        val left = (paddleX * w - paddleW / 2f).coerceIn(marginPx, maxLeft)
                        val top = catcherLineY - paddleH / 2f

                        // Glow halo behind paddle
                        drawRoundRect(
                            color = MikuCyan.copy(alpha = 0.25f + catchFlash * 0.4f),
                            topLeft = Offset(left - 6.dp.toPx(), top - 5.dp.toPx()),
                            size = Size(paddleW + 12.dp.toPx(), paddleH + 10.dp.toPx()),
                            cornerRadius = CornerRadius(paddleH, paddleH)
                        )
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = if (catchFlash > 0.2f) listOf(Color.White, MikuCyan, MikuViolet)
                                else listOf(MikuCyan, MikuViolet)
                            ),
                            topLeft = Offset(left, top),
                            size = Size(paddleW, paddleH),
                            cornerRadius = CornerRadius(paddleH / 2f, paddleH / 2f)
                        )
                    }

                    // Legend chip in top-left
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.45f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MikuGold,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "+10  +25  +40",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }

                    // Pause / Game Over overlays
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isPaused && !isGameOver,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.58f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = if (bn) "বিরতি" else "Paused",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Button(
                                    onClick = { isPaused = false },
                                    colors = ButtonDefaults.buttonColors(containerColor = MikuCyan, contentColor = Color.Black),
                                    modifier = Modifier.testTag("minigame_resume_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.size(6.dp))
                                    Text(if (bn) "চালিয়ে যান" else "Resume")
                                }
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isGameOver,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.68f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Text(
                                    text = if (bn) "খেলা শেষ!" else "Game Over!",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (bn) "স্কোর: $score  ·  সর্বোচ্চ: $bestScore"
                                    else "Score: $score  ·  Best: $bestScore",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                    color = MikuCyan
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { resetGame() },
                                        colors = ButtonDefaults.buttonColors(containerColor = MikuCyan, contentColor = Color.Black),
                                        modifier = Modifier.testTag("minigame_restart_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text(if (bn) "আবার খেলুন" else "Play Again")
                                    }
                                    if (!isGenerating) {
                                        FilledTonalButton(
                                            onClick = onDismiss,
                                            modifier = Modifier.testTag("minigame_gameover_view_reply")
                                        ) {
                                            Text(if (bn) "উত্তর দেখুন" else "View Reply")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudStat(
    label: String,
    value: String,
    color: Color
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}
