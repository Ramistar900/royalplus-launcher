package com.royalplus.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** True for the Syrian country values used across the app (code, English or Arabic name). */
internal fun isSyriaCountry(value: String?): Boolean {
    val normalized = value.orEmpty().trim().lowercase()
    return normalized in setOf("sy", "syr", "syria", "syrian arab republic", "سوريا", "سورية")
}

/**
 * The current Syrian flag (2025): green, white and black horizontal bands with three
 * red stars in the white band. Drawn as vector so it does not depend on the emoji font.
 */
@Composable
internal fun SyrianFlag(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) { drawSyrianFlag() }
}

private fun DrawScope.drawSyrianFlag() {
    val width = size.width
    val band = size.height / 3f
    drawRect(Color(0xFF007A3D), topLeft = Offset.Zero, size = Size(width, band))
    drawRect(Color.White, topLeft = Offset(0f, band), size = Size(width, band))
    drawRect(Color.Black, topLeft = Offset(0f, band * 2f), size = Size(width, band))

    // Stars are about half the height of the white band, centred across the band.
    val starHeight = band * 0.5f
    val outerRadius = starHeight / (1f + cos(PI / 5).toFloat())
    val centerY = band * 1.5f
    for (fraction in listOf(0.25f, 0.5f, 0.75f)) {
        drawPath(starPath(width * fraction, centerY, outerRadius, outerRadius * 0.382f), Color(0xFFCE1126))
    }
}

private fun starPath(cx: Float, cy: Float, outer: Float, inner: Float): Path {
    val path = Path()
    for (point in 0 until 10) {
        val radius = if (point % 2 == 0) outer else inner
        val angle = -PI / 2 + point * PI / 5
        val x = cx + radius * cos(angle).toFloat()
        val y = cy + radius * sin(angle).toFloat()
        if (point == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}
