package com.royalplus.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private const val TICKER_PASS_MS = 60_000
private const val TICKER_SEPARATOR = "     •     "

/**
 * Shared, single-channel ticker. Each destination receives only its own category stream.
 * Motion remains right-to-left, with one full pass taking 60 seconds.
 */
@Composable
internal fun RoyalNewsTicker(
    items: List<NewsItem>,
    channel: NewsTickerChannel,
    label: String,
    emptyText: String
) {
    val message = remember(items, channel, label, emptyText) {
        val routedItems = items.forTicker(channel)
        if (routedItems.isEmpty()) {
            emptyText
        } else {
            "$label     " + routedItems.joinToString(TICKER_SEPARATOR) {
                "${it.sourceName}: ${it.title}"
            }
        }
    }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(message) {
        progress.snapTo(0f)
        while (true) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = TICKER_PASS_MS, easing = LinearEasing)
            )
            progress.snapTo(0f)
        }
    }

    Box(modifier = Modifier.fillMaxWidth().height(64.dp).clipToBounds()) {
        Image(
            painter = painterResource(R.drawable.royal_news_strip_bar),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
        var boxPx = 0
        var textPx = 0
        androidx.compose.runtime.key(message) {
            TickerText(
                text = message,
                progress = progress.value,
                onBoxWidth = { boxPx = it },
                onTextWidth = { textPx = it },
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)
            )
        }
    }
}

@Composable
private fun TickerText(
    text: String,
    progress: Float,
    onBoxWidth: (Int) -> Unit,
    onTextWidth: (Int) -> Unit,
    modifier: Modifier
) {
    var boxPx by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableIntStateOf(0) }
    var textPx by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.SideEffect {
        onBoxWidth(boxPx)
        onTextWidth(textPx)
    }
    Box(
        modifier = modifier.clipToBounds().onSizeChanged { boxPx = it.width },
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .onSizeChanged { textPx = it.width }
                .offset { IntOffset((boxPx - progress * (boxPx + textPx)).roundToInt(), 0) }
        )
    }
}
