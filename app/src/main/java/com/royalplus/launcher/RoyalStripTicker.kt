package com.royalplus.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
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
 * Bottom strip, same as the RAMI TV broadcast bar. Each segment travels once across the bar,
 * then the next segment starts: news, economy, sports and lifestyle, then news again.
 */
@Composable
internal fun RoyalStripTicker(segments: List<TickerSegment>, emptyText: String) {
    val latest by rememberUpdatedState(segments)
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
            progress.animateTo(1f, tween(durationMillis = TICKER_PASS_MS, easing = LinearEasing))
            index = (index + 1) % latest.size.coerceAtLeast(1)
        }
    }

    val current = if (segments.isEmpty()) {
        emptyText
    } else {
        segments[segment % segments.size].let { "${it.label}     ${it.text}" }
    }

    Box(modifier = Modifier.fillMaxWidth().height(64.dp).clipToBounds()) {
        Image(
            painter = painterResource(R.drawable.royal_news_strip_bar),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
        ScrollingTicker(
            text = current,
            progress = progress.value,
            fontSize = 22.sp,
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)
        )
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
