package com.royalplus.launcher

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser

private const val LOGO_LOOP_MS = 20_000L
private const val LOGO_W = 755f
private const val LOGO_CANVAS_H = 222f
private const val NAME_X = 35f
private const val NAME_W = 689f
private const val NAME_BASELINE = 210f
private const val NAME_FONT = 24f
private const val NAME_SPACE_W = 15.5f

private val CinemaEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val StampEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val ArcEase = CubicBezierEasing(0.25f, 1f, 0.35f, 1f)
private val SweepEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private val PulseEase = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

private object RoyalPlusPaths {
    private val letterData = listOf(
        "M 35 68 H 112 C 132 68 142 78 142 93 C 142 106 133 115 116 117 L 145 154 H 118 L 91 118 H 58 V 154 H 35 V 92 H 58 V 102 H 108 C 115 102 119 99 119 94 C 119 89 115 86 108 86 H 35 Z",
        "M 192 68 H 254 C 276 68 288 80 288 102 V 120 C 288 142 276 154 254 154 H 192 C 170 154 158 142 158 120 V 102 C 158 80 170 68 192 68 Z M 195 88 C 185 88 181 93 181 103 V 119 C 181 129 185 134 195 134 H 251 C 261 134 265 129 265 119 V 103 C 265 93 261 88 251 88 Z",
        "M 296 68 H 323 L 357 107 L 391 68 H 418 L 369 124 V 154 H 345 V 124 Z",
        "M 455 68 H 483 L 534 154 H 508 L 497 135 H 441 L 430 154 H 404 Z M 469 90 L 451 118 H 487 Z",
        "M 548 68 H 572 V 134 H 635 V 154 H 548 Z"
    )
    val letters: List<Path> = letterData.map { PathParser().parsePathString(it).toPath() }
    val royalClip: Path = Path().apply { letters.forEach { addPath(it) } }
    val royalAndroid: List<android.graphics.Path> = letters.map { it.asAndroidPath() }
    val crown: Path = PathParser().parsePathString("M 44 54 L 36 25 L 64 41 L 86 16 L 108 41 L 136 25 L 128 54 Z").toPath()
    val crownAndroid: android.graphics.Path = crown.asAndroidPath()
    val plus: Path = PathParser().parsePathString("M 677 93 H 689 V 107 H 703 V 119 H 689 V 133 H 677 V 119 H 663 V 107 H 677 Z").toPath()
    val plusAndroid: android.graphics.Path = plus.asAndroidPath()
    val arc: Path = PathParser().parsePathString("M 594 71 H 680 C 708 71 724 89 724 112 C 724 135 708 151 680 151 H 652").toPath()
}

private class LogoPaints {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val name = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
}

private class StampKey(
    val p: Float,
    val ty: Float,
    val sc: Float,
    val rot: Float,
    val a: Float,
    val col: Color,
    val glow: Float,
    val glowA: Float
)

private val StampKeys = listOf(
    StampKey(0f, -95f, 2.3f, 0f, 0f, Color.White, 0f, 0f),
    StampKey(0.32f, 4f, 0.92f, 0f, 1f, Color.White, 0f, 0f),
    StampKey(0.45f, 0f, 1f, 0f, 1f, Color.White, 0f, 0f),
    StampKey(0.80f, 0f, 1.08f, 360f, 1f, Color(0xFFFFD700), 14f, 0.95f),
    StampKey(1f, 0f, 1f, 360f, 1f, Color(0xFFF5C542), 10f, 0.8f)
)

private class PlusState(
    val ty: Float,
    val sc: Float,
    val rot: Float,
    val a: Float,
    val col: Color,
    val glow: Float,
    val glowCol: Color,
    val glowA: Float
)

private fun lerpF(a: Float, b: Float, f: Float): Float = a + (b - a) * f

private fun progress(t: Float, delay: Float, duration: Float, easing: Easing): Float {
    if (t <= delay) return 0f
    return easing.transform(((t - delay) / duration).coerceIn(0f, 1f))
}

private fun plusState(t: Float): PlusState {
    val x = ((t - 900f) / 1800f).coerceIn(0f, 1f)
    var i = 0
    while (i < StampKeys.size - 2 && x > StampKeys[i + 1].p) i++
    val k0 = StampKeys[i]
    val k1 = StampKeys[i + 1]
    val span = k1.p - k0.p
    val e = StampEase.transform(if (span <= 0f) 1f else ((x - k0.p) / span).coerceIn(0f, 1f))
    var state = PlusState(
        ty = lerpF(k0.ty, k1.ty, e),
        sc = lerpF(k0.sc, k1.sc, e),
        rot = lerpF(k0.rot, k1.rot, e),
        a = lerpF(k0.a, k1.a, e),
        col = lerp(k0.col, k1.col, e),
        glow = lerpF(k0.glow, k1.glow, e),
        glowCol = Color(0xFFFFD700),
        glowA = lerpF(k0.glowA, k1.glowA, e)
    )
    if (t >= 2700f) {
        val phase = ((t - 2700f) % 2500f) / 2500f
        val tri = if (phase < 0.5f) phase * 2f else 2f - phase * 2f
        val v = PulseEase.transform(tri)
        state = PlusState(
            ty = state.ty,
            sc = state.sc,
            rot = state.rot,
            a = 1f,
            col = lerp(Color(0xFFF5C542), Color(0xFFFFF099), v),
            glow = lerpF(8f, 18f, v),
            glowCol = lerp(Color(0xFFFFD700), Color(0xFFFFDF50), v),
            glowA = lerpF(0.65f, 1f, v)
        )
    }
    return state
}

private fun goldBrush(alpha: Float, start: Offset, end: Offset): Brush = Brush.linearGradient(
    colorStops = listOf(
        0f to Color(0xFFFFF6C3).copy(alpha = alpha),
        0.35f to Color(0xFFE5B84B).copy(alpha = alpha),
        0.7f to Color(0xFFB07E19).copy(alpha = alpha),
        1f to Color(0xFFFFE47A).copy(alpha = alpha)
    ),
    start = start,
    end = end
)

private fun Paint.setGlow(radius: Float, color: Color) {
    if (radius <= 0f) clearShadowLayer() else setShadowLayer(radius, 0f, 0f, color.toArgb())
}

private fun DrawScope.drawNativePath(path: android.graphics.Path, paint: Paint) {
    drawContext.canvas.nativeCanvas.drawPath(path, paint)
}

private fun DrawScope.drawRoyalPlusLogo(t: Float, paints: LogoPaints) {
    // Golden aura behind the logo
    val aura = progress(t, 400f, 3000f, CinemaEase)
    if (aura > 0f) {
        val k = 0.8f + 0.2f * aura
        val gold = Color(0xFFE6B94C)
        val brush = Brush.radialGradient(
            colorStops = listOf(0f to gold.copy(alpha = 0.22f * aura), 0.7f to gold.copy(alpha = 0f)),
            center = Offset(377f, 92f),
            radius = 330f
        )
        scale(k, k * 0.3f, Offset(377f, 92f)) {
            drawCircle(brush = brush, radius = 330f, center = Offset(377f, 92f))
        }
    }

    // Crown drops in from above with a gold glow
    val crownP = progress(t, 850f, 1100f, CinemaEase)
    if (crownP > 0f) {
        translate(top = -22f * (1f - crownP)) {
            val gold = goldBrush(crownP, Offset(36f, 16f), Offset(136f, 54f))
            paints.fill.color = Color(0xFFFFD700).copy(alpha = crownP).toArgb()
            paints.fill.maskFilter = null
            paints.fill.setGlow(10f * 0.5f, Color(0xFFFFD700).copy(alpha = 0.55f * crownP))
            drawNativePath(RoyalPlusPaths.crownAndroid, paints.fill)
            paints.fill.clearShadowLayer()
            drawPath(RoyalPlusPaths.crown, gold)
            drawRoundRect(
                brush = gold,
                topLeft = Offset(44f, 57f),
                size = Size(84f, 4.5f),
                cornerRadius = CornerRadius(2f, 2f)
            )
            val jewel = Color(0xFFFFF6C3).copy(alpha = crownP)
            drawCircle(jewel, radius = 4.2f, center = Offset(36f, 22f))
            drawCircle(jewel, radius = 5f, center = Offset(86f, 12f))
            drawCircle(jewel, radius = 4.2f, center = Offset(136f, 22f))
        }
    }

    // ROYAL letters with a cinematic focus-in (blur, scale, fade)
    val royalP = progress(t, 100f, 1300f, CinemaEase)
    if (royalP > 0f) {
        val k = 1.06f - 0.06f * royalP
        val blur = (1f - royalP) * 13.3f
        scale(k, k, Offset(350f, 110f)) {
            paints.fill.color = Color.White.copy(alpha = royalP).toArgb()
            paints.fill.clearShadowLayer()
            paints.fill.maskFilter =
                if (blur > 0.5f) BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) else null
            RoyalPlusPaths.royalAndroid.forEach { drawNativePath(it, paints.fill) }
            paints.fill.maskFilter = null
        }
    }

    // Gold light sweep, clipped to the ROYAL letters
    if (t >= 2500f) {
        val phase = (t - 2500f) % 4500f
        val p = if (phase >= 1575f) 1f else SweepEase.transform(phase / 1575f)
        val tx = -800f + 1650f * p
        clipPath(RoyalPlusPaths.royalClip) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color(0x8CFFEBA0), Color.Transparent),
                    startX = tx,
                    endX = tx + 160f
                ),
                topLeft = Offset(tx, 60f),
                size = Size(160f, 105f)
            )
        }
    }

    // "+" frame drawn as a stroke
    val arcP = progress(t, 600f, 1000f, ArcEase)
    if (arcP > 0f) {
        val pm = PathMeasure()
        pm.setPath(RoyalPlusPaths.arc, false)
        val seg = Path()
        pm.getSegment(0f, pm.length * arcP, seg, true)
        drawPath(seg, Color.White, style = Stroke(width = 6f, cap = StrokeCap.Round))
    }

    // "+" sign stamps down, spins and turns gold, then pulses
    val ps = plusState(t)
    if (ps.a > 0f) {
        translate(top = ps.ty) {
            scale(ps.sc, Offset(683f, 113f)) {
                rotate(ps.rot, Offset(683f, 113f)) {
                    paints.fill.color = ps.col.copy(alpha = ps.a).toArgb()
                    paints.fill.maskFilter = null
                    paints.fill.setGlow(ps.glow * 0.5f, ps.glowCol.copy(alpha = ps.glowA))
                    drawNativePath(RoyalPlusPaths.plusAndroid, paints.fill)
                    paints.fill.clearShadowLayer()
                }
            }
        }
    }

    // Base line draws in from the left
    val lineP = progress(t, 1200f, 1100f, StampEase)
    if (lineP > 0f) {
        drawLine(
            color = Color.White,
            start = Offset(NAME_X, 173f),
            end = Offset(NAME_X + 689f * lineP, 173f),
            strokeWidth = 3.5f,
            cap = StrokeCap.Round
        )
    }

    // Name row, spaced evenly across the base line
    val nameP = progress(t, 1450f, 1200f, CinemaEase)
    if (nameP > 0f) {
        val blur = (1f - nameP) * 6.7f
        val dy = 11.1f * (1f - nameP)
        val p = paints.name
        p.textSize = NAME_FONT
        p.color = Color.White.copy(alpha = nameP).toArgb()
        p.maskFilter = if (blur > 0.5f) BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) else null
        val items: List<String?> = listOf("R", "A", "M", "İ", null, "A", "L", "A", "H", "M", "E", "D")
        val widths = items.map { if (it == null) NAME_SPACE_W else p.measureText(it) }
        val gap = (NAME_W - widths.sum()) / (items.size - 1)
        var x = NAME_X
        items.forEachIndexed { i, s ->
            if (s != null) {
                drawContext.canvas.nativeCanvas.drawText(s, x, NAME_BASELINE + dy, p)
            }
            x += widths[i] + gap
        }
        p.maskFilter = null
    }
}

/**
 * Animated ROYAL+ logo with the name row, recreating the motion of the
 * original HTML logo (aura, crown drop, ROYAL focus-in, gold sweep,
 * "+" stamp and pulse, base line, name reveal). Restarts every 20 seconds.
 */
@Composable
fun RoyalPlusAnimatedLogo(
    modifier: Modifier = Modifier,
    motionEnabled: Boolean = true
) {
    val paints = remember { LogoPaints() }
    var clock by remember { mutableFloatStateOf(if (motionEnabled) 0f else 4000f) }
    LaunchedEffect(motionEnabled) {
        if (!motionEnabled) {
            clock = 4000f
            return@LaunchedEffect
        }
        var start = -1L
        while (true) {
            withInfiniteAnimationFrameMillis { frame ->
                if (start < 0L) start = frame
                clock = ((frame - start) % LOGO_LOOP_MS).toFloat()
            }
        }
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(LOGO_W / LOGO_CANVAS_H)) {
        val t = clock
        scale(size.width / LOGO_W, Offset.Zero) {
            drawRoyalPlusLogo(t, paints)
        }
    }
}
