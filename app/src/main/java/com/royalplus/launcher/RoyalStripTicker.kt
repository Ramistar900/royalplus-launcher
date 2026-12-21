package com.royalplus.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

// Shared RAMI-style ticker and logo, used by the news and economy screens.
internal const val TICKER_SEPARATOR = "     •     "
private const val TICKER_PASS_MS = 24_000 // one full pass of a ticker segment (RAMI TV timing)

internal data class TickerSegment(val label: String, val text: String)

/** Logo height rule shared by every RAMI strip. */
internal fun royalBrandLogoHeight(screenHeightDp: Int): Dp = (screenHeightDp * 0.11f).coerceIn(36f, 96f).dp

/**
 * RAMI TV-style logo in the bottom-right corner, directly above the ticker.
 * Its height follows the screen height. "Start" is the right edge in RTL, so the alignment is picked per direction.
 */
@Composable
internal fun RoyalBrandLogo(drawableRes: Int) {
    val logoHeight = royalBrandLogoHeight(LocalConfiguration.current.screenHeightDp)
    val rightEdge = if (LocalLayoutDirection.current == LayoutDirection.Rtl) Alignment.CenterStart else Alignment.CenterEnd
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = rightEdge) {
        Image(
            painter = painterResource(drawableRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(logoHeight)
        )
    }
}

/**
 * Bottom strip: local clock on one side, a gold LIVE tab on the other, and the scrolling text between them.
 * [passMs] sets how long one segment takes to cross the bar; a smaller value is faster.
 */
@Composable
internal fun RoyalStripTicker(
    segments: List<TickerSegment>,
    emptyText: String,
    liveLabel: String = "مباشر",
    passMs: Int = TICKER_PASS_MS
) {
    val latest by rememberUpdatedState(segments)
    val currentPassMs by rememberUpdatedState(passMs)
    var segment by remember { mutableStateOf(0) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        var index = 0
        while (true) {
            if (latest.isEmpty()) {
                delay(1_000)
                continue
            }
            index %= latest.size
            progress.snapTo(0f)
            segment = index
            progress.animateTo(1f, tween(durationMillis = currentPassMs, easing = LinearEasing))
            index = (index + 1) % latest.size.coerceAtLeast(1)
        }
    }

    val current = if (segments.isEmpty()) {
        emptyText
    } else {
        segments[segment % segments.size].let { "${it.label}     ${it.text}" }
    }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Physically left is "End" in RTL and "Start" in LTR; physically right is the opposite.
    val leftEdge = if (rtl) Alignment.BottomEnd else Alignment.BottomStart
    val rightEdge = if (rtl) Alignment.BottomStart else Alignment.BottomEnd

    Box(modifier = Modifier.fillMaxWidth().height(64.dp)) {
        Image(
            painter = painterResource(R.drawable.royal_news_strip_bar),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
        // Text area sits between the clock (left) and the LIVE tab (right); padding is per physical side.
        ScrollingTicker(
            text = current,
            progress = progress.value,
            fontSize = 22.sp,
            modifier = Modifier.fillMaxSize()
                .padding(start = if (rtl) LIVE_TAB_WIDTH else CLOCK_WIDTH, end = if (rtl) CLOCK_WIDTH else LIVE_TAB_WIDTH)
                .padding(horizontal = 12.dp)
        )
        RoyalClockPanel(modifier = Modifier.align(leftEdge))
        Box(
            modifier = Modifier.align(rightEdge)
                .width(LIVE_TAB_WIDTH)
                .height(40.dp)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFF0CD7A), Color(0xFFC89B3C)))),
            contentAlignment = Alignment.Center
        ) {
            Text(liveLabel, color = Color(0xFF1B2433), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private val CLOCK_WIDTH = 170.dp
private val LIVE_TAB_WIDTH = 124.dp

/**
 * Clock block. The time shows the device's own zone for 10 seconds, then GMT for 10 seconds.
 * The colon pulses once per second.
 */
@Composable
private fun RoyalClockPanel(modifier: Modifier) {
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            nowMs = System.currentTimeMillis()
        }
    }
    val seconds = nowMs / 1_000
    val showGmt = (seconds / 10) % 2 == 1L
    val zone = if (showGmt) TimeZone.getTimeZone("GMT") else TimeZone.getDefault()
    val calendar = Calendar.getInstance(zone).apply { timeInMillis = nowMs }
    val hour = calendar.get(Calendar.HOUR_OF_DAY)
    val minute = calendar.get(Calendar.MINUTE)
    val zoneLabel = if (showGmt) "GMT" else TimeZone.getDefault().id.substringAfterLast('/').replace('_', ' ')
    val colorAlpha by animateFloatAsState(
        targetValue = if (seconds % 2 == 0L) 1f else 0.25f,
        animationSpec = tween(durationMillis = 400),
        label = "clockColon"
    )
    Column(
        modifier = modifier
            .width(CLOCK_WIDTH)
            .height(76.dp)
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF243352), Color(0xFF0D1626))))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(String.format(Locale.US, "%02d", hour), color = Color(0xFFF4E3B2), fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(":", color = Color(0xFFF4E3B2).copy(alpha = colorAlpha), fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(String.format(Locale.US, "%02d", minute), color = Color(0xFFF4E3B2), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        Text(zoneLabel, color = Color(0xFFD9C48F), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Text that travels from the left edge of the bar to the right edge (same formula as RAMI TV). */
@Composable
private fun ScrollingTicker(text: String, progress: Float, fontSize: TextUnit, modifier: Modifier) {
    var boxPx by remember { mutableStateOf(0) }
    var textPx by remember { mutableStateOf(0) }
    Box(
        modifier = modifier.clipToBounds().onSizeChanged { boxPx = it.width },
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .onSizeChanged { textPx = it.width }
                .offset { IntOffset((-textPx + progress * (boxPx + textPx)).roundToInt(), 0) }
        )
    }
}


/**
 * RAMI logo whose word is written in and out. The word is revealed from its right end over
 * 2.5 seconds, stays for 10 seconds, then is written again. The word fractions are measured
 * from the artwork (left and right edge of the word as a share of the logo width).
 */
@Composable
internal fun RoyalWriteLogo(baseRes: Int, wordRes: Int, wordLeft: Float, wordRight: Float) {
    // Base artwork stays still while a soft gold sheen passes over it; the word turns in 3D.
    // Both run once per cycle, then rest for 15 seconds. wordLeft and wordRight are kept for call sites.
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 1_600, easing = FastOutSlowInEasing))
            delay(15_000)
        }
    }
    val logoHeight = royalBrandLogoHeight(LocalConfiguration.current.screenHeightDp)
    val rightEdge = if (LocalLayoutDirection.current == LayoutDirection.Rtl) Alignment.CenterStart else Alignment.CenterEnd
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = rightEdge) {
        // Same aspect ratio as the artwork, so both layers stay aligned.
        Box(modifier = Modifier.height(logoHeight).aspectRatio(1280f / 624f)) {
            Image(
                painter = painterResource(baseRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        // Soft gold sheen; SrcAtop keeps it on the logo's own pixels only.
                        val x = size.width * (-0.6f + 2.2f * progress.value)
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, Color(0xCCFFE08A), Color.Transparent),
                                start = Offset(x - size.width * 0.25f, 0f),
                                end = Offset(x + size.width * 0.25f, size.height)
                            ),
                            blendMode = BlendMode.SrcAtop
                        )
                    }
            )
            Image(
                painter = painterResource(wordRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    rotationY = progress.value * 360f
                    cameraDistance = 16f * density
                }
            )
        }
    }
}
