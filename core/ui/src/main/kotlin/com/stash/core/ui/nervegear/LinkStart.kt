package com.stash.core.ui.nervegear

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stash.core.ui.R
import com.stash.core.ui.ambient.rememberReducedMotion
import com.stash.core.ui.theme.StashControlEdgeLight
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Link Start (docs/DESIGN.md): the NerveGear intro, drawn over the app while it starts underneath. It is
 * Aincrad Music's own work on a Canvas, with no footage, voices or logos from the anime.
 *
 * It claims nothing about the app's real start-up (the diagnostic rings are decoration, with no "OK" on them),
 * asks for nothing and never holds the app: [onFinished] comes once, when the sequence ends, on Skip or on a tap
 * anywhere, and the caller takes the overlay away. [mode] follows the system's "Remove animations" unless given.
 */
@Composable
fun LinkStart(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    mode: LinkStartMode = rememberLinkStartMode(),
) {
    val finish by rememberUpdatedState(onFinished)
    val currentMode by rememberUpdatedState(mode)
    var done by remember { mutableStateOf(false) }
    val end: () -> Unit = {
        if (!done) {
            done = true
            finish()
        }
    }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (!done) {
            elapsed = withFrameMillis { it } - start
            if (elapsed >= LinkStartTimeline.totalMs(currentMode)) break
        }
        end()
    }
    // Recomposes on a change of stage only; the per-frame values are read in the draw and layer blocks.
    val stage by remember { derivedStateOf { frameOrLast(currentMode, elapsed).stage } }
    val ground = MaterialTheme.colorScheme.background
    val ink = MaterialTheme.colorScheme.onBackground
    val description = stringResource(R.string.link_start_description)

    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer { alpha = linkStartOverlayAlpha(currentMode, elapsed) }
            // A tap anywhere skips too; the Skip button is the named control.
            .pointerInput(Unit) { detectTapGestures { end() } },
    ) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = description }) {
            val frame = frameOrLast(currentMode, elapsed)
            // The reduced fade sits on the app's own ground, so taking it away changes nothing but the words.
            if (currentMode == LinkStartMode.REDUCED) drawRect(ground) else drawStage(frame)
        }
        if (stage == LinkStartStage.SESSION) {
            SessionPanels(
                panelAlpha = { index -> linkStartPanelAlpha(currentMode, elapsed, index) },
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Text(
            text = linkStartTitle(mode, stage),
            style = TitleStyle,
            color = if (mode == LinkStartMode.REDUCED) ink else titleColor(stage),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
                .graphicsLayer { alpha = linkStartTitleAlpha(currentMode, elapsed) },
        )
        OutlinedButton(
            onClick = end,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, StashControlEdgeLight),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = NerveGearPalette.OriginalPanel.copy(alpha = 0.92f),
                contentColor = NerveGearPalette.OriginalText,
            ),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Text(stringResource(R.string.link_start_skip))
        }
    }
}

/**
 * [LinkStartMode.REDUCED] under the system's "Remove animations", whatever was chosen; else [LinkStartMode.CINEMATIC]
 * when [cinematic] (Settings › Appearance › Link Start), or [LinkStartMode.STANDARD].
 */
@Composable
fun rememberLinkStartMode(cinematic: Boolean = false): LinkStartMode = when {
    rememberReducedMotion() -> LinkStartMode.REDUCED
    cinematic -> LinkStartMode.CINEMATIC
    else -> LinkStartMode.STANDARD
}

/** The three panels of the cinematic [LinkStartStage.SESSION]: what language, session and profile this start has. */
@Composable
private fun SessionPanels(panelAlpha: (Int) -> Float, modifier: Modifier = Modifier) {
    val language = remember {
        val locale = Locale.getDefault()
        locale.getDisplayName(locale).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }
    val rows = listOf(
        stringResource(R.string.link_start_language) to language,
        stringResource(R.string.link_start_session) to stringResource(R.string.link_start_session_local),
        stringResource(R.string.link_start_profile) to Build.MODEL.orEmpty().ifBlank { "Android" },
    )
    Column(
        modifier = modifier
            .widthIn(max = 360.dp)
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rows.forEachIndexed { index, (label, value) ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = panelAlpha(index) }
                    .border(1.dp, NerveGearPalette.Confirm, RoundedCornerShape(8.dp))
                    .background(NerveGearPalette.OriginalPanel.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    text = label.uppercase(Locale.getDefault()),
                    style = PanelLabelStyle,
                    color = NerveGearPalette.ConfirmFill,
                )
                Text(text = value, style = PanelValueStyle, color = NerveGearPalette.OriginalText)
            }
        }
    }
}

/**
 * The cinematic panels' opacity: the [index]th comes in over its own fifth of [LinkStartStage.SESSION], one after
 * another, and all three stay until the welcome. Nothing outside that stage.
 */
internal fun linkStartPanelAlpha(mode: LinkStartMode, elapsedMs: Long, index: Int): Float {
    val frame = LinkStartTimeline.frameAt(mode, elapsedMs) ?: return 0f
    if (frame.stage != LinkStartStage.SESSION) return 0f
    return easeOut((frame.progress * 5f - index).coerceIn(0f, 1f))
}

/** The brand words on screen. Not translated: they are the app's name and the sequence's. */
internal fun linkStartTitle(mode: LinkStartMode, stage: LinkStartStage): String = when {
    mode == LinkStartMode.REDUCED -> "AINCRAD MUSIC"
    stage == LinkStartStage.VISOR || stage == LinkStartStage.WHITEOUT -> "LINK START"
    stage == LinkStartStage.WELCOME -> "WELCOME TO AINCRAD MUSIC"
    else -> ""
}

/** The whole overlay's opacity: full until its last quarter second, then a fade that shows the app. */
internal fun linkStartOverlayAlpha(mode: LinkStartMode, elapsedMs: Long): Float {
    val fadeMs = if (mode == LinkStartMode.REDUCED) 200f else 250f
    return ((LinkStartTimeline.totalMs(mode) - elapsedMs) / fadeMs).coerceIn(0f, 1f)
}

/** The title's opacity: it comes in with the visor, goes with the whiteout and comes back for the welcome. */
internal fun linkStartTitleAlpha(mode: LinkStartMode, elapsedMs: Long): Float {
    val frame = LinkStartTimeline.frameAt(mode, elapsedMs) ?: return 0f
    return when (frame.stage) {
        // In over half a second, however long the visor lasts (0.5 s standard, 4 s cinematic).
        LinkStartStage.VISOR -> easeOut((frame.progress * stageMs(mode, LinkStartStage.VISOR) / TITLE_IN_MS).coerceIn(0f, 1f))
        LinkStartStage.WHITEOUT -> 1f - frame.progress
        LinkStartStage.WELCOME -> (frame.progress / 0.3f).coerceIn(0f, 1f)
        else -> 0f
    }
}

private const val TITLE_IN_MS = 500f

private fun stageMs(mode: LinkStartMode, stage: LinkStartStage): Float =
    LinkStartTimeline.spans(mode).firstOrNull { it.stage == stage }?.durationMs?.toFloat() ?: TITLE_IN_MS

private fun frameOrLast(mode: LinkStartMode, elapsedMs: Long): LinkStartFrame =
    LinkStartTimeline.frameAt(mode, elapsedMs) ?: LinkStartTimeline.lastFrame(mode)

private fun titleColor(stage: LinkStartStage): Color =
    if (stage == LinkStartStage.WELCOME) NerveGearPalette.OriginalText else NerveGearPalette.DiagnosticIce

// System sans until a licensed condensed face is chosen (DESIGN.md). In sp, so it follows the font size setting.
private val TitleStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 22.sp,
    letterSpacing = 6.sp,
)

private val PanelLabelStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 11.sp,
    letterSpacing = 2.sp,
)

private val PanelValueStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 16.sp,
)

private val PrismColors = listOf(
    NerveGearPalette.DiagnosticCyan,
    NerveGearPalette.Gold,
    NerveGearPalette.Cancel,
    NerveGearPalette.DiagnosticViolet,
    NerveGearPalette.DiagnosticIce,
)

private val TunnelColors = listOf(Color.White, Color(0xFF63D8FF), Color(0xFF174FB9), Color(0xFF091F54))

private fun easeOut(t: Float): Float = 1f - (1f - t) * (1f - t)

private fun DrawScope.drawStage(frame: LinkStartFrame) {
    val p = frame.progress
    when (frame.stage) {
        LinkStartStage.VISOR -> drawVisor(p)
        // Dark to light once, over 0.4 s: a single change, not a flash.
        LinkStartStage.WHITEOUT ->
            drawRect(lerp(NerveGearPalette.SwordsmanBackground, NerveGearPalette.OriginalBackground, easeOut(p)))
        LinkStartStage.PRISM -> drawPrism(p)
        LinkStartStage.DIAGNOSTICS -> {
            drawRect(NerveGearPalette.OriginalBackground)
            drawRings(p, alpha = 1f)
        }
        // The panels are laid over this in Compose; the rings stay faintly behind them.
        LinkStartStage.SESSION, LinkStartStage.WELCOME -> {
            drawRect(NerveGearPalette.OriginalBackground)
            drawRings(1f, alpha = 0.25f)
        }
        LinkStartStage.TUNNEL -> drawTunnel(p)
    }
}

/** The visor: two cyan lines opening across the dark. */
private fun DrawScope.drawVisor(p: Float) {
    drawRect(NerveGearPalette.SwordsmanBackground)
    val e = easeOut(p)
    val width = size.width * 0.8f * e
    val x0 = (size.width - width) / 2f
    val gap = 56.dp.toPx()
    for (y in listOf(center.y - gap, center.y + gap)) {
        drawLine(
            color = NerveGearPalette.DiagnosticCyan.copy(alpha = e),
            start = Offset(x0, y),
            end = Offset(x0 + width, y),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/** Prism rays of every diagnostic colour, reaching out from the centre as they turn. */
private fun DrawScope.drawPrism(p: Float) {
    drawRect(NerveGearPalette.OriginalBackground)
    val reach = hypot(size.width, size.height) / 2f * easeOut(p)
    val rays = 16
    val half = (PI / 72).toFloat()
    val turn = (p * PI / 9).toFloat()
    for (i in 0 until rays) {
        val a = (i * 2 * PI / rays).toFloat() + turn
        val ray = Path().apply {
            moveTo(center.x, center.y)
            lineTo(center.x + reach * cos(a - half), center.y + reach * sin(a - half))
            lineTo(center.x + reach * cos(a + half), center.y + reach * sin(a + half))
            close()
        }
        drawPath(ray, PrismColors[i % PrismColors.size].copy(alpha = 0.8f))
    }
}

/** Diagnostic rings: a cyan double ring in an ice halo, with violet and mint arcs going round. Decoration only. */
private fun DrawScope.drawRings(p: Float, alpha: Float) {
    val r = size.minDimension * 0.22f * (0.9f + 0.1f * easeOut(p))
    drawCircle(NerveGearPalette.DiagnosticCyan.copy(alpha = alpha), r, center, style = Stroke(6.dp.toPx()))
    drawCircle(NerveGearPalette.DiagnosticCyan.copy(alpha = alpha), r - 12.dp.toPx(), center, style = Stroke(2.dp.toPx()))
    drawCircle(NerveGearPalette.DiagnosticIce.copy(alpha = 0.6f * alpha), r + 20.dp.toPx(), center, style = Stroke(8.dp.toPx()))
    val arcR = r + 36.dp.toPx()
    val arcTopLeft = Offset(center.x - arcR, center.y - arcR)
    val arcSize = Size(arcR * 2, arcR * 2)
    val arcStroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
    drawArc(
        color = NerveGearPalette.DiagnosticViolet.copy(alpha = alpha),
        startAngle = -90f + 360f * p,
        sweepAngle = 100f,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = arcStroke,
    )
    drawArc(
        color = NerveGearPalette.DiagnosticMint.copy(alpha = alpha),
        startAngle = 90f - 360f * p,
        sweepAngle = 60f,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = arcStroke,
    )
}

/** The cyan tunnel into the app: a widening glow with rings running outwards. */
private fun DrawScope.drawTunnel(p: Float) {
    val maxR = hypot(size.width, size.height) / 2f
    drawRect(Brush.radialGradient(TunnelColors, center = center, radius = maxR * (0.5f + 1.5f * easeOut(p))))
    for (k in 0 until 6) {
        val f = (k / 6f + p) % 1f
        if (f > 0.02f) {
            drawCircle(Color.White.copy(alpha = 0.35f * (1f - f)), maxR * f, center, style = Stroke(2.dp.toPx()))
        }
    }
}
