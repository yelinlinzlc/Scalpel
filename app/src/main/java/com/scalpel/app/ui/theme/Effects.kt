package com.scalpel.app.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

private fun DrawScope.blob(center: Offset, radius: Float, color: Color, alpha: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            0f to color.copy(alpha = alpha),
            0.5f to color.copy(alpha = alpha * 0.38f),
            1f to Color.Transparent,
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/** Very soft top haze — the only ambient light of the default theme. */
private fun DrawScope.drawGlowBlobs(pal: ScalpelPalette, t: Float, t2: Float) {
    val w = size.width
    val h = size.height
    blob(Offset(w * (0.15f + 0.10f * t), h * (0.00f + 0.03f * t2)), w * 0.95f, pal.accent, 0.055f)
    blob(Offset(w * (0.95f - 0.10f * t2), h * (0.62f + 0.08f * t)), w * 0.75f, pal.accent2, 0.025f)
    blob(Offset(w * (0.50f + 0.15f * (t - 0.5f)), h * 1.04f), w * 0.9f, pal.accent, 0.03f)
}

private fun DrawScope.drawAurora(pal: ScalpelPalette, t: Float, t2: Float) {
    val w = size.width
    val h = size.height
    blob(Offset(w * (0.02f + 0.28f * t), h * (0.00f + 0.12f * t2)), w * 1.05f, pal.accent, 0.11f)
    blob(Offset(w * (1.00f - 0.34f * t2), h * (0.30f + 0.20f * t)), w * 0.95f, pal.accent2, 0.06f)
    blob(Offset(w * (0.20f + 0.55f * t2), h * (0.78f + 0.14f * t)), w * 1.0f, pal.accent, 0.055f)
    blob(Offset(w * (0.85f - 0.25f * t), h * (0.95f - 0.10f * t2)), w * 0.8f, pal.accent2, 0.04f)
    val dy = h * (0.18f + 0.08f * t2)
    drawRect(
        Brush.linearGradient(
            listOf(Color.Transparent, pal.accent2.copy(alpha = 0.025f), pal.accent.copy(alpha = 0.03f), Color.Transparent),
            start = Offset(0f, dy),
            end = Offset(w, dy + h * 0.28f),
        ),
        topLeft = Offset(0f, dy),
        size = Size(w, h * 0.30f),
    )
}

private fun DrawScope.drawAmbient(pal: ScalpelPalette, t: Float, t2: Float) {
    when (pal.bgStyle) {
        "aurora" -> drawAurora(pal, t, t2)
        "glow" -> drawGlowBlobs(pal, t, t2)
    }
}

/**
 * Full-screen themed background: deep neutral gradient + an optional, very soft light haze.
 *
 * Performance: the static layer reads no animated state, so Compose retains its display list and
 * never redraws it; only when "ambient motion" is enabled does an overlay animate per frame.
 */
@Composable
fun ScalpelBackground(modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val animated = pal.ambient && pal.bgStyle != "plain"

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(pal.bgTop, pal.bgBottom), startY = 0f, endY = h))
        if (!animated) drawAmbient(pal, 0.42f, 0.55f)
        // Whisper-thin top edge light
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.Transparent, pal.accent.copy(alpha = 0.18f), Color.Transparent),
                startX = 0f, endX = w,
            ),
            topLeft = Offset(0f, 0f),
            size = Size(w, 1.dp.toPx()),
        )
    }

    if (animated) {
        val transition = rememberInfiniteTransition(label = "bgAmbient")
        val phase by transition.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(20000, easing = LinearEasing), RepeatMode.Reverse),
            label = "phase",
        )
        val phase2 by transition.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(28000, easing = LinearEasing), RepeatMode.Reverse),
            label = "phase2",
        )
        Canvas(modifier) {
            drawAmbient(pal, phase, phase2)
        }
    }
}

/** A thin horizontal light beam sweeping top→bottom inside the composable bounds (off by default). */
@Composable
fun ScanlineBeam(
    modifier: Modifier = Modifier,
    color: Color = LocalPalette.current.accent,
    enabled: Boolean = LocalPalette.current.scanline,
    durationMs: Int = 4600,
) {
    if (!enabled) return
    val transition = rememberInfiniteTransition(label = "scanBeam")
    val p by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(durationMs, easing = LinearEasing), RepeatMode.Restart),
        label = "beam",
    )
    Canvas(modifier.clipToBounds()) {
        val y = size.height * (p * 1.28f - 0.12f)
        val h = 24.dp.toPx()
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, color.copy(alpha = 0.06f), color.copy(alpha = 0.22f)),
                startY = y - h, endY = y,
            ),
            topLeft = Offset(0f, y - h),
            size = Size(size.width, h),
        )
        drawLine(color.copy(alpha = 0.40f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    }
}

/** Pulsing alpha helper (returns 1f when pulse effects are disabled). Prefer draw-phase animation. */
@Composable
fun rememberPulseAlpha(
    min: Float = 0.35f,
    max: Float = 1f,
    durationMs: Int = 1400,
    enabled: Boolean = LocalPalette.current.pulse,
): Float {
    if (!enabled) return 1f
    val transition = rememberInfiniteTransition(label = "pulse")
    val a by transition.animateFloat(
        min, max,
        infiniteRepeatable(tween(durationMs, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseAlpha",
    )
    return a
}
