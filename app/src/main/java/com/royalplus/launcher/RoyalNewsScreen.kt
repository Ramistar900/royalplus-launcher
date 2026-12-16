package com.royalplus.launcher

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Visual system taken from the approved news dashboard design.
private val NewsBgTop = Color(0xFF0E1A33)
private val NewsBgBottom = Color(0xFF1B1430)
private val NewsCardFill = Color(0x14FFFFFF)
private val NewsCardBorder = Color(0x26FFFFFF)
private val NewsText = Color(0xFFF4F6FA)
private val NewsMuted = Color(0xFFA9B4C7)
private val NewsRed = Color(0xFFE5484D)
private val NewsGold = Color(0xFFE6B94F)
private val NewsBlue = Color(0xFF4E8CFF)

// Timing rules.
private const val URGENT_WINDOW_MS = 15 * 60_000L   // "عاجل" stays in the lead for 15 minutes
private const val NOW_WINDOW_MS = 30 * 60_000L      // "الآن" stays in the lead for 30 minutes
private const val SLIDE_INTERVAL_MS = 10_000L       // image changes every 10 seconds
private const val TICKER_PASS_MS = 24_000           // one full pass of a ticker segment (RAMI TV timing)
private const val REFRESH_MS = 120_000L             // pull new items from the server every 2 minutes
private const val CLOCK_TICK_MS = 30_000L
private const val FRESHNESS_WINDOW_MS = 60 * 60_000L

private val PlaceholderGradients = listOf(
    listOf(Color(0xFF2A3A63), Color(0xFF3B2A55)),
    listOf(Color(0xFF243C4F), Color(0xFF1C2A3A)),
    listOf(Color(0xFF3A2D4F), Color(0xFF1B2E44)),
    listOf(Color(0xFF26423F), Color(0xFF1E2A44))
)

private data class TickerSegment(val label: String, val text: String)

/**
 * News center layout.
 *
 * Images rotate every 10 seconds, only for items with authorized, unexpired images.
 * The lead story follows priority (urgent, then "now") and then joins the ticker.
 * The ticker cycles: news, economy, sports and lifestyle, then back to news.
 */
@Composable
internal fun RoyalNewsScreen(language: String) {
    fun t(ar: String, en: String, tr: String): String = when (language) {
        "en" -> en
        "tr" -> tr
        else -> ar
    }

    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var feed by remember { mutableStateOf(NewsFeed(emptyList(), isSample = false)) }
    var selected by remember { mutableStateOf(0) }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            nowMillis = now
            feed = withContext(Dispatchers.IO) {
                runCatching { NewsRepository.loadFeed(now) }.getOrElse { NewsFeed(emptyList(), isSample = false) }
            }
            delay(REFRESH_MS)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CLOCK_TICK_MS)
            nowMillis = System.currentTimeMillis()
        }
    }

    val active = remember(feed, nowMillis) { feed.items.filter { it.expiresAtMillis > nowMillis } }
    val lead = remember(active, nowMillis) { priorityLead(active, nowMillis) }

    // Sidebar: "all" followed by the four categories.
    val labels = listOf(
        t("أهم الأخبار", "Top stories", "Öne çıkanlar"),
        t("أخبار", "News", "Haberler"),
        t("اقتصاد", "Economy", "Ekonomi"),
        t("رياضة", "Sports", "Spor"),
        t("منوعات", "Lifestyle", "Magazin")
    )
    val icons: List<ImageVector> = listOf(
        Icons.Rounded.Article,
        Icons.Rounded.Public,
        Icons.Rounded.BarChart,
        Icons.Rounded.SportsSoccer,
        Icons.Rounded.Star
    )
    val sectionCategories: List<NewsCategory?> = listOf(null, NewsCategory.NEWS, NewsCategory.ECONOMY, NewsCategory.SPORTS, NewsCategory.LIFESTYLE)

    val visible = remember(active, selected) {
        val category = sectionCategories[selected]
        active.filter { category == null || it.category == category }
            .sortedByDescending { it.publishedAtMillis }
    }
    val selectedLead = lead ?: visible.firstOrNull()
    val freshestAge = visible.firstOrNull()?.let { nowMillis - it.publishedAtMillis }
    val freshness = freshestAge?.let { (1f - it.toFloat() / FRESHNESS_WINDOW_MS).coerceIn(0f, 1f) } ?: 0f
    val freshnessText = freshestAge?.let { relativeTime(nowMillis - it, nowMillis, language) }.orEmpty()

    val slides = remember(active) {
        active.filter { it.imageAllowed && it.imageUrl != null }.sortedByDescending { it.publishedAtMillis }
    }
    var slideIndex by remember { mutableStateOf(0) }
    LaunchedEffect(slides.size) {
        slideIndex = 0
        if (slides.size > 1) {
            while (true) {
                delay(SLIDE_INTERVAL_MS)
                slideIndex = (slideIndex + 1) % slides.size
            }
        }
    }
    val currentSlide = slides.getOrNull(slideIndex)

    val tickerItems = remember(active, lead) { active.filter { it != lead }.sortedByDescending { it.publishedAtMillis } }
    val segments = remember(tickerItems) {
        listOf(
            TickerSegment(
                label = t("أخبار", "News", "Haberler"),
                text = tickerItems.filter { it.category == NewsCategory.NEWS }.joinToString(TICKER_SEPARATOR) { "${it.sourceName}: ${it.title}" }
            ),
            TickerSegment(
                label = t("اقتصاد", "Economy", "Ekonomi"),
                text = tickerItems.filter { it.category == NewsCategory.ECONOMY }.joinToString(TICKER_SEPARATOR) { "${it.sourceName}: ${it.title}" }
            ),
            TickerSegment(
                label = t("الرياضة والمنوعات", "Sports & lifestyle", "Spor ve magazin"),
                text = tickerItems.filter { it.category == NewsCategory.SPORTS || it.category == NewsCategory.LIFESTYLE }
                    .joinToString(TICKER_SEPARATOR) { "${it.sourceName}: ${it.title}" }
            )
        ).filter { it.text.isNotEmpty() }
    }

    val empty = t("لا توجد أخبار حالياً", "No news right now", "Şu anda haber yok")
    val live = t("مباشر", "Live", "Canlı")
    val sourcesLine = active.map { it.sourceName }.distinct().joinToString(" • ")
        .let { if (feed.isSample && it.isNotEmpty()) "$it • ${t("بيانات تجريبية", "Sample data", "Örnek veri")}" else it }
        .ifEmpty { empty }
    val clock = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(nowMillis))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NewsBgTop, NewsBgBottom)))
            .padding(horizontal = 28.dp, vertical = 20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxSize()) {
            NewsTopBar(
                clock = clock,
                title = t("الأخبار", "News", "Haberler"),
                sourceStrip = sourcesLine,
                liveLabel = live,
                urgentLabel = t("عاجل الآن", "Breaking now", "Son dakika"),
                showUrgent = lead?.priority == NewsPriority.URGENT
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                LeadStoryCard(
                    sectionLabel = labels[selected],
                    lead = selectedLead,
                    slide = currentSlide,
                    liveLabel = live,
                    emptyText = empty,
                    urgentLabel = t("عاجل", "Urgent", "Acil"),
                    nowLabel = t("الآن", "Now", "Şimdi"),
                    relativeText = { item -> relativeTime(item.publishedAtMillis, nowMillis, language) },
                    onOpen = { item -> openUrl(context, item.sourceUrl) },
                    modifier = Modifier.weight(1.9f)
                )
                CategoryPanel(
                    title = t("الأقسام", "Sections", "Bölümler"),
                    labels = labels,
                    icons = icons,
                    selected = selected,
                    selectedMeta = freshnessText,
                    selectedFreshness = freshness,
                    onSelect = { selected = it },
                    modifier = Modifier.weight(1f)
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                NewsBrandLogo()
                NewsTicker(segments = segments, emptyText = empty)
            }
        }
    }
}

/**
 * RAMI TV logo in the bottom-right corner, directly above the ticker.
 * Its height follows the screen height. "Start" is the right edge in RTL, so the alignment is picked per direction.
 */
@Composable
private fun NewsBrandLogo() {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val logoHeight = (screenHeightDp * 0.11f).coerceIn(36f, 96f).dp
    val rightEdge = if (LocalLayoutDirection.current == LayoutDirection.Rtl) Alignment.CenterStart else Alignment.CenterEnd
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = rightEdge) {
        Image(
            painter = painterResource(R.drawable.royal_news_brand_logo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(logoHeight)
        )
    }
}

/** Priority items lead first: the newest "عاجل" within 15 minutes, then the newest "الآن" within 30 minutes. */
private fun priorityLead(active: List<NewsItem>, now: Long): NewsItem? {
    val urgent = active
        .filter { it.priority == NewsPriority.URGENT && now - it.publishedAtMillis <= URGENT_WINDOW_MS }
        .maxByOrNull { it.publishedAtMillis }
    if (urgent != null) return urgent
    return active
        .filter { it.priority == NewsPriority.NOW && now - it.publishedAtMillis <= NOW_WINDOW_MS }
        .maxByOrNull { it.publishedAtMillis }
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private const val TICKER_SEPARATOR = "     •     "

@Composable
private fun NewsTopBar(
    clock: String,
    title: String,
    sourceStrip: String,
    liveLabel: String,
    urgentLabel: String,
    showUrgent: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(text = clock, color = NewsText, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            if (showUrgent) {
                Pill(
                    text = "◉ $urgentLabel",
                    color = Color.White,
                    background = NewsRed.copy(alpha = 0.9f),
                    border = NewsRed
                )
            }
            Text(
                text = sourceStrip,
                color = NewsGold,
                fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(NewsCardFill)
                    .border(1.dp, NewsGold.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Pill(text = "● $liveLabel", color = Color.White, background = NewsRed, border = NewsRed)
            SpinningGlobe(modifier = Modifier.size(34.dp), tint = NewsBlue)
            Text(text = title, color = NewsText, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = NewsText, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun Pill(text: String, color: Color, background: Color, border: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = color,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(1.dp, border.copy(alpha = 0.7f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun LeadStoryCard(
    sectionLabel: String,
    lead: NewsItem?,
    slide: NewsItem?,
    liveLabel: String,
    emptyText: String,
    urgentLabel: String,
    nowLabel: String,
    relativeText: (NewsItem) -> String,
    onOpen: (NewsItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(NewsCardFill)
            .border(1.dp, NewsCardBorder, RoundedCornerShape(20.dp))
            .padding(18.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Rotating authorized image. Each image opens its own story.
            Crossfade(
                targetState = slide,
                modifier = Modifier.weight(2f).fillMaxSize(),
                label = "news-slides"
            ) { current ->
                NewsSlide(item = current, liveLabel = liveLabel, onOpen = onOpen)
            }
            // Second frame follows the lead story.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
            ) {
                NewsMedia(
                    url = if (lead != null && lead.imageAllowed) lead.imageUrl else null,
                    seed = lead?.title?.hashCode() ?: 0,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = sectionLabel, color = NewsGold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when (lead?.priority) {
                    NewsPriority.URGENT -> Pill(text = "◉ $urgentLabel", color = Color.White, background = NewsRed, border = NewsRed)
                    NewsPriority.NOW -> Pill(text = nowLabel, color = Color.White, background = NewsBlue, border = NewsBlue)
                    else -> Unit
                }
                if (lead != null) {
                    Text(text = "${lead.sourceName} • ${relativeText(lead)}", color = NewsMuted, fontSize = 14.sp)
                }
            }
        }
        Text(
            text = lead?.title ?: emptyText,
            color = NewsText,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = lead != null) { lead?.let(onOpen) }
        )
        if (!lead?.summary.isNullOrBlank()) {
            Text(
                text = lead?.summary.orEmpty(),
                color = NewsMuted,
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

/** One slide of the rotating image: its own source, title and link are shown on top of the picture. */
@Composable
private fun NewsSlide(item: NewsItem?, liveLabel: String, onOpen: (NewsItem) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = item != null) { item?.let(onOpen) }
    ) {
        NewsMedia(url = item?.imageUrl, seed = item?.title?.hashCode() ?: 0, modifier = Modifier.fillMaxSize())
        Pill(
            text = "● $liveLabel",
            color = Color.White,
            background = NewsRed,
            border = NewsRed,
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
        )
        if (item != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD90E1A33))))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(text = item.sourceName, color = NewsGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(text = item.title, color = NewsText, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                if (item.imageCredit.isNotBlank()) {
                    Text(text = item.imageCredit, color = NewsMuted, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

/** Authorized photo when one is available; otherwise a neutral gradient. Never a real broadcast frame. */
@Composable
private fun NewsMedia(url: String?, seed: Int, modifier: Modifier = Modifier) {
    val colors = PlaceholderGradients[(seed and Int.MAX_VALUE) % PlaceholderGradients.size]
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = if (url == null || url.startsWith("sample://")) {
            null
        } else {
            withContext(Dispatchers.IO) { runCatching { NewsRepository.loadBitmap(url) }.getOrNull() }
        }
    }
    Box(modifier = modifier.background(Brush.linearGradient(colors))) {
        bitmap?.let { loaded ->
            Image(bitmap = loaded, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun CategoryPanel(
    title: String,
    labels: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    selectedMeta: String,
    selectedFreshness: Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(NewsCardFill)
            .border(1.dp, NewsCardBorder, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = title,
            color = NewsMuted,
            fontSize = 15.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            textAlign = TextAlign.End
        )
        labels.forEachIndexed { index, label ->
            val isSelected = index == selected
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSelected) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(icons[index], contentDescription = null, tint = if (isSelected) NewsGold else NewsMuted, modifier = Modifier.size(22.dp))
                    Text(
                        text = label,
                        color = if (isSelected) NewsText else NewsMuted,
                        fontSize = 18.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
                if (isSelected) {
                    Text(
                        text = selectedMeta,
                        color = NewsGold,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        textAlign = TextAlign.End
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(NewsCardBorder)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(selectedFreshness)
                                .fillMaxHeight()
                                .background(NewsGold)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/**
 * Bottom strip, same as the RAMI TV broadcast bar. Each segment travels once across the bar,
 * then the next segment starts: news, economy, sports and lifestyle, then news again.
 */
@Composable
private fun NewsTicker(segments: List<TickerSegment>, emptyText: String) {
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

private fun relativeTime(publishedAtMillis: Long, now: Long, language: String): String {
    if (publishedAtMillis <= 0L) return ""
    val minutes = ((now - publishedAtMillis) / 60_000L).coerceAtLeast(0L)
    return when {
        language == "en" && minutes < 60 -> "$minutes min ago"
        language == "en" -> "${minutes / 60} h ago"
        language == "tr" && minutes < 60 -> "$minutes dk önce"
        language == "tr" -> "${minutes / 60} sa önce"
        minutes < 60 -> "منذ $minutes دقيقة"
        else -> "منذ ${minutes / 60} ساعة"
    }
}
