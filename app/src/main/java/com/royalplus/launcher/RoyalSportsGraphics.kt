package com.royalplus.launcher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.royal.adaptive.LocalRoyalAdaptiveProfile

internal enum class RoyalSportsGlyph(val label: String) {
    FOOTBALL("كرة القدم"),
    TODAY_MATCHES("مباريات اليوم"),
    FIXTURES("جدول المباريات"),
    LIVE("النتائج المباشرة"),
    RESULTS("نتائج المباريات"),
    TEAMS("الفرق"),
    GOAL("المرمى"),
    REFRESH("تحديث"),
    NATIONAL_TEAMS("المنتخبات"),
    DOMESTIC_LEAGUES("الدوريات المحلية"),
    INTERNATIONAL_GROUPS("البطولات الدولية"),
    FAVORITES("الفرق المفضلة"),
    STANDINGS("الترتيب")
}

private val SportsNavy = Color(0xFF102334)
private val SportsGreen = Color(0xFF43C77A)
private val SportsGold = Color(0xFFFFD36A)
private val SportsPearl = Color(0xFFF4F1E7)
private val SportsLive = Color(0xFFFF716B)

@Composable
internal fun royalSportsIconSize(base: Dp, max: Dp = 96.dp): Dp {
    val profile = LocalRoyalAdaptiveProfile.current
    val widthBoost = ((profile.windowWidthDp.value - 1280f) / 2560f)
        .coerceIn(0f, 0.15f)
    val scaled = profile.iconSize(base).value * (1f + widthBoost)
    return scaled.coerceIn(base.value, max.value).dp
}

@Composable
internal fun RoyalSportsIcon(
    icon: RoyalSportsGlyph,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    rotationDegrees: Float = 0f
) {
    Box(modifier.semantics {
        this.contentDescription = contentDescription ?: icon.label
    }) {
        Canvas(Modifier.fillMaxSize()) {
            val edge = size.minDimension
            val scale = edge / 64f
            val offsetX = (size.width - edge) / 2f
            val offsetY = (size.height - edge) / 2f
            withTransform({
                translate(offsetX, offsetY)
                scale(scale, scale, pivot = Offset.Zero)
            }) {
                drawRoundRect(
                    color = SportsNavy,
                    topLeft = Offset(3f, 3f),
                    size = Size(58f, 58f),
                    cornerRadius = CornerRadius(17f, 17f)
                )
                drawCircle(
                    color = SportsGreen.copy(alpha = 0.075f),
                    radius = 24f,
                    center = Offset(32f, 32f)
                )
                drawRoundRect(
                    color = SportsGreen.copy(alpha = 0.36f),
                    topLeft = Offset(3.5f, 3.5f),
                    size = Size(57f, 57f),
                    cornerRadius = CornerRadius(16.5f, 16.5f),
                    style = Stroke(1.2f)
                )
                when (icon) {
                    RoyalSportsGlyph.FOOTBALL -> rotate(degrees = rotationDegrees, pivot = Offset(32f, 32f)) { drawSoccerBall() }
                    RoyalSportsGlyph.TODAY_MATCHES -> drawCalendar()
                    RoyalSportsGlyph.FIXTURES -> drawFixtureList()
                    RoyalSportsGlyph.LIVE -> drawLiveBoard()
                    RoyalSportsGlyph.RESULTS -> drawTrophy()
                    RoyalSportsGlyph.TEAMS -> drawTeams()
                    RoyalSportsGlyph.GOAL -> drawGoal()
                    RoyalSportsGlyph.REFRESH -> drawRefresh()
                    RoyalSportsGlyph.NATIONAL_TEAMS -> drawNationalTeams()
                    RoyalSportsGlyph.DOMESTIC_LEAGUES -> drawLeagueShield()
                    RoyalSportsGlyph.INTERNATIONAL_GROUPS -> drawGlobeCup()
                    RoyalSportsGlyph.FAVORITES -> drawFavoriteStar()
                    RoyalSportsGlyph.STANDINGS -> drawStandingsBars()
                }
            }
        }
    }
}

@Composable
internal fun RoyalRotatingFootballIcon(
    modifier: Modifier = Modifier,
    contentDescription: String = "الرياضة"
) {
    val transition = rememberInfiniteTransition(label = "royal_sports_ball_rotation")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing)
        ),
        label = "royal_sports_ball_angle"
    )
    RoyalSportsIcon(
        icon = RoyalSportsGlyph.FOOTBALL,
        modifier = modifier,
        contentDescription = contentDescription,
        rotationDegrees = rotation
    )
}

private fun DrawScope.drawSoccerBall() {
    val center = Offset(32f, 32f)
    val ballRadius = 22f
    drawCircle(SportsPearl, radius = ballRadius, center = center)

    // A clean, symmetric five-panel center: every seam follows the same
    // radial direction from a pentagon vertex to the ball's outer edge.
    val innerRadius = 9.6f
    val seamRadius = 20.2f
    val angles = (0..4).map { index -> Math.toRadians((-90.0 + index * 72.0)) }
    val inner = angles.map { angle ->
        Offset(
            center.x + kotlin.math.cos(angle).toFloat() * innerRadius,
            center.y + kotlin.math.sin(angle).toFloat() * innerRadius
        )
    }
    val outer = angles.map { angle ->
        Offset(
            center.x + kotlin.math.cos(angle).toFloat() * seamRadius,
            center.y + kotlin.math.sin(angle).toFloat() * seamRadius
        )
    }
    val pentagon = Path().apply {
        moveTo(inner.first().x, inner.first().y)
        inner.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
    drawPath(pentagon, SportsNavy)
    inner.indices.forEach { index ->
        drawLine(
            color = SportsNavy,
            start = inner[index],
            end = outer[index],
            strokeWidth = 2.6f
        )
    }
    drawCircle(SportsGold, radius = ballRadius, center = center, style = Stroke(1.6f))
}

private fun DrawScope.drawCalendar() {
    drawRoundRect(
        SportsPearl,
        topLeft = Offset(13f, 15f),
        size = Size(38f, 36f),
        cornerRadius = CornerRadius(6f, 6f),
        style = Stroke(3f)
    )
    drawLine(SportsGold, Offset(13f, 25f), Offset(51f, 25f), 3f)
    drawLine(SportsGreen, Offset(23f, 11f), Offset(23f, 20f), 3.4f)
    drawLine(SportsGreen, Offset(41f, 11f), Offset(41f, 20f), 3.4f)
    drawCircle(SportsGold, 3.2f, Offset(24f, 35f))
    drawCircle(SportsGreen, 3.2f, Offset(39f, 35f))
    drawCircle(SportsPearl, 2f, Offset(24f, 44f))
}

private fun DrawScope.drawFixtureList() {
    drawRoundRect(
        SportsPearl,
        topLeft = Offset(17f, 12f),
        size = Size(30f, 42f),
        cornerRadius = CornerRadius(5f, 5f),
        style = Stroke(2.8f)
    )
    drawRoundRect(
        SportsGold,
        topLeft = Offset(25f, 9f),
        size = Size(14f, 8f),
        cornerRadius = CornerRadius(3f, 3f)
    )
    listOf(24f, 34f, 44f).forEachIndexed { index, y ->
        drawCircle(if (index == 1) SportsGreen else SportsGold, 2.3f, Offset(25f, y))
        drawLine(SportsPearl, Offset(31f, y), Offset(41f, y), 2.3f)
    }
}

private fun DrawScope.drawLiveBoard() {
    drawRoundRect(
        SportsPearl,
        topLeft = Offset(10f, 15f),
        size = Size(44f, 31f),
        cornerRadius = CornerRadius(5f, 5f),
        style = Stroke(2.8f)
    )
    drawCircle(SportsLive, 4f, Offset(20f, 25f))
    drawLine(SportsGreen, Offset(29f, 25f), Offset(45f, 25f), 3f)
    drawLine(SportsGold, Offset(17f, 35f), Offset(47f, 35f), 2.6f)
    drawLine(SportsPearl, Offset(23f, 51f), Offset(41f, 51f), 2.8f)
    drawLine(SportsPearl, Offset(32f, 46f), Offset(32f, 51f), 2.8f)
}

private fun DrawScope.drawTrophy() {
    val cup = Path().apply {
        moveTo(21f, 14f)
        lineTo(43f, 14f)
        lineTo(40f, 30f)
        quadraticTo(38f, 39f, 32f, 39f)
        quadraticTo(26f, 39f, 24f, 30f)
        close()
    }
    drawPath(cup, SportsGold)
    drawArc(
        SportsGreen,
        startAngle = 80f,
        sweepAngle = 200f,
        useCenter = false,
        topLeft = Offset(12f, 16f),
        size = Size(17f, 18f),
        style = Stroke(3f)
    )
    drawArc(
        SportsGreen,
        startAngle = -100f,
        sweepAngle = 200f,
        useCenter = false,
        topLeft = Offset(35f, 16f),
        size = Size(17f, 18f),
        style = Stroke(3f)
    )
    drawLine(SportsPearl, Offset(32f, 39f), Offset(32f, 47f), 3.4f)
    drawRoundRect(
        SportsGreen,
        topLeft = Offset(21f, 47f),
        size = Size(22f, 5f),
        cornerRadius = CornerRadius(2f, 2f)
    )
}

private fun DrawScope.drawTeams() {
    drawCircle(SportsGold, 6.5f, Offset(23f, 23f))
    drawCircle(SportsGreen, 5.7f, Offset(42f, 25f))
    drawArc(
        SportsGold,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(10f, 29f),
        size = Size(26f, 25f),
        style = Stroke(5.5f)
    )
    drawArc(
        SportsGreen,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(31f, 31f),
        size = Size(24f, 23f),
        style = Stroke(5f)
    )
    drawLine(SportsPearl.copy(alpha = 0.8f), Offset(17f, 52f), Offset(47f, 52f), 2f)
}

private fun DrawScope.drawGoal() {
    drawRoundRect(
        SportsPearl,
        topLeft = Offset(10f, 13f),
        size = Size(44f, 34f),
        cornerRadius = CornerRadius(2f, 2f),
        style = Stroke(3f)
    )
    for (x in listOf(21f, 32f, 43f)) {
        drawLine(SportsGreen.copy(alpha = 0.85f), Offset(x, 16f), Offset(x, 44f), 1.4f)
    }
    for (y in listOf(24f, 34f)) {
        drawLine(SportsGreen.copy(alpha = 0.85f), Offset(13f, y), Offset(51f, y), 1.4f)
    }
    drawCircle(SportsGold, 7f, Offset(32f, 46f))
    drawPath(
        Path().apply {
            moveTo(32f, 40f)
            lineTo(36f, 44f)
            lineTo(34f, 50f)
            lineTo(29f, 50f)
            lineTo(28f, 44f)
            close()
        },
        SportsNavy
    )
}

private fun DrawScope.drawRefresh() {
    // One continuous circular arrow; the arrowhead touches the arc endpoint.
    drawArc(
        color = SportsGreen,
        startAngle = -45f,
        sweepAngle = 292f,
        useCenter = false,
        topLeft = Offset(13f, 13f),
        size = Size(38f, 38f),
        style = Stroke(width = 4f)
    )
    drawPath(
        Path().apply {
            moveTo(45.2f, 16.8f)
            lineTo(51.5f, 14.2f)
            lineTo(50.2f, 21.1f)
            close()
        },
        SportsGold
    )
}

private fun DrawScope.drawNationalTeams() {
    drawCircle(SportsGold, 7f, Offset(32f, 20f))
    drawArc(SportsPearl, 180f, 180f, false, Offset(18f, 25f), Size(28f, 25f), style = Stroke(4f))
    drawCircle(SportsGreen, 5f, Offset(17f, 30f))
    drawCircle(SportsGreen, 5f, Offset(47f, 30f))
    drawArc(SportsGreen, 180f, 180f, false, Offset(7f, 34f), Size(20f, 17f), style = Stroke(3f))
    drawArc(SportsGreen, 180f, 180f, false, Offset(37f, 34f), Size(20f, 17f), style = Stroke(3f))
    drawLine(SportsGold, Offset(22f, 53f), Offset(42f, 53f), 2f)
}

private fun DrawScope.drawLeagueShield() {
    val shield = Path().apply {
        moveTo(16f, 12f); lineTo(48f, 12f); lineTo(46f, 37f)
        quadraticTo(43f, 47f, 32f, 53f); quadraticTo(21f, 47f, 18f, 37f); close()
    }
    drawPath(shield, SportsGreen)
    drawPath(shield, SportsGold, style = Stroke(2.2f))
    drawCircle(SportsPearl, 8f, Offset(32f, 29f))
    drawPath(Path().apply {
        moveTo(32f, 22f); lineTo(34f, 27f); lineTo(40f, 27f)
        lineTo(35f, 31f); lineTo(37f, 37f); lineTo(32f, 33f)
        lineTo(27f, 37f); lineTo(29f, 31f); lineTo(24f, 27f)
        lineTo(30f, 27f); close()
    }, SportsNavy)
}

private fun DrawScope.drawGlobeCup() {
    drawCircle(SportsPearl, 20f, Offset(32f, 30f), style = Stroke(2.8f))
    drawOval(SportsGreen, Offset(24f, 10f), Size(16f, 40f), style = Stroke(2.2f))
    drawLine(SportsGold, Offset(13f, 30f), Offset(51f, 30f), 2.2f)
    drawArc(SportsGreen, 0f, 180f, false, Offset(14f, 20f), Size(36f, 20f), style = Stroke(2f))
    drawArc(SportsGreen, 180f, 180f, false, Offset(14f, 20f), Size(36f, 20f), style = Stroke(2f))
    drawLine(SportsGold, Offset(32f, 50f), Offset(32f, 55f), 2.4f)
    drawLine(SportsGold, Offset(24f, 55f), Offset(40f, 55f), 2.4f)
}

private fun DrawScope.drawFavoriteStar() {
    val star = Path().apply {
        moveTo(32f, 10f); lineTo(38f, 25f); lineTo(54f, 26f)
        lineTo(42f, 37f); lineTo(46f, 53f); lineTo(32f, 44f)
        lineTo(18f, 53f); lineTo(22f, 37f); lineTo(10f, 26f)
        lineTo(26f, 25f); close()
    }
    drawPath(star, SportsGold)
    drawPath(star, SportsPearl, style = Stroke(1.6f))
}

private fun DrawScope.drawStandingsBars() {
    drawRoundRect(SportsPearl, Offset(12f, 12f), Size(40f, 40f), CornerRadius(6f), style = Stroke(2.6f))
    drawLine(SportsGold, Offset(17f, 23f), Offset(47f, 23f), 2f)
    drawLine(SportsGold, Offset(17f, 34f), Offset(47f, 34f), 2f)
    drawLine(SportsGold, Offset(17f, 45f), Offset(47f, 45f), 2f)
    listOf(19f, 30f, 41f).forEachIndexed { i, y ->
        drawCircle(if (i == 1) SportsGreen else SportsGold, 2.5f, Offset(22f, y))
        drawLine(SportsGreen, Offset(29f, y), Offset(44f, y), 2.5f)
    }
}


@Composable
internal fun SportsPitchGlassBackground(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val shortEdge = size.minDimension
        val stroke = (shortEdge * 0.0022f).coerceIn(1.1f, 2.6f)
        val line = Color(0xFFB6FFD5).copy(alpha = 0.22f)
        val glow = Color(0xFF77E9A8).copy(alpha = 0.12f)
        val landscape = size.width >= size.height

        if (landscape) {
            val left = size.width * 0.065f
            val right = size.width * 0.935f
            val top = size.height * 0.09f
            val bottom = size.height * 0.91f
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val fieldWidth = right - left
            val fieldHeight = bottom - top
            drawRoundRect(
                color = glow,
                topLeft = Offset(left, top),
                size = Size(fieldWidth, fieldHeight),
                cornerRadius = CornerRadius(stroke * 5f, stroke * 5f),
                style = Stroke(stroke * 2f)
            )
            drawLine(line, Offset(centerX, top), Offset(centerX, bottom), stroke)
            drawCircle(line, radius = fieldHeight * 0.17f, center = Offset(centerX, centerY), style = Stroke(stroke))
            drawCircle(line, radius = stroke * 1.8f, center = Offset(centerX, centerY))
            val boxWidth = fieldWidth * 0.17f
            val boxHeight = fieldHeight * 0.46f
            val goalWidth = fieldWidth * 0.055f
            val goalHeight = fieldHeight * 0.22f
            drawRect(line, Offset(left, centerY - boxHeight / 2f), Size(boxWidth, boxHeight), style = Stroke(stroke))
            drawRect(line, Offset(right - boxWidth, centerY - boxHeight / 2f), Size(boxWidth, boxHeight), style = Stroke(stroke))
            drawRect(line, Offset(left, centerY - goalHeight / 2f), Size(goalWidth, goalHeight), style = Stroke(stroke))
            drawRect(line, Offset(right - goalWidth, centerY - goalHeight / 2f), Size(goalWidth, goalHeight), style = Stroke(stroke))
            val corner = fieldHeight * 0.045f
            drawArc(line, 0f, 90f, false, Offset(left - corner, top - corner), Size(corner * 2f, corner * 2f), style = Stroke(stroke))
            drawArc(line, 90f, 90f, false, Offset(right - corner, top - corner), Size(corner * 2f, corner * 2f), style = Stroke(stroke))
            drawArc(line, 180f, 90f, false, Offset(right - corner, bottom - corner), Size(corner * 2f, corner * 2f), style = Stroke(stroke))
            drawArc(line, 270f, 90f, false, Offset(left - corner, bottom - corner), Size(corner * 2f, corner * 2f), style = Stroke(stroke))
        } else {
            val left = size.width * 0.085f
            val right = size.width * 0.915f
            val top = size.height * 0.055f
            val bottom = size.height * 0.945f
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val fieldWidth = right - left
            val fieldHeight = bottom - top
            drawRoundRect(
                color = glow,
                topLeft = Offset(left, top),
                size = Size(fieldWidth, fieldHeight),
                cornerRadius = CornerRadius(stroke * 5f, stroke * 5f),
                style = Stroke(stroke * 2f)
            )
            drawLine(line, Offset(left, centerY), Offset(right, centerY), stroke)
            drawCircle(line, radius = fieldWidth * 0.19f, center = Offset(centerX, centerY), style = Stroke(stroke))
            drawCircle(line, radius = stroke * 1.8f, center = Offset(centerX, centerY))
            val boxHeight = fieldHeight * 0.16f
            val boxWidth = fieldWidth * 0.54f
            val goalHeight = fieldHeight * 0.055f
            val goalWidth = fieldWidth * 0.23f
            drawRect(line, Offset(centerX - boxWidth / 2f, top), Size(boxWidth, boxHeight), style = Stroke(stroke))
            drawRect(line, Offset(centerX - boxWidth / 2f, bottom - boxHeight), Size(boxWidth, boxHeight), style = Stroke(stroke))
            drawRect(line, Offset(centerX - goalWidth / 2f, top), Size(goalWidth, goalHeight), style = Stroke(stroke))
            drawRect(line, Offset(centerX - goalWidth / 2f, bottom - goalHeight), Size(goalWidth, goalHeight), style = Stroke(stroke))
        }
    }
}
