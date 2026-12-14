package com.royalplus.launcher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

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

/**
 * News center layout.
 *
 * Headlines, sources, images and the ticker are neutral placeholders. Real news
 * content, channel names and logos must only be added after a licensed feed and
 * the owner's permission for each brand.
 */
@Composable
internal fun RoyalNewsScreen(language: String) {
    fun t(ar: String, en: String, tr: String): String = when (language) {
        "en" -> en
        "tr" -> tr
        else -> ar
    }
    val clock = remember { SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date()) }
    var selected by remember { mutableStateOf(0) }
    val categories = listOf(
        t("أهم الأخبار", "Top stories", "Öne çıkanlar"),
        t("سياسة", "Politics", "Siyaset"),
        t("اقتصاد", "Economy", "Ekonomi"),
        t("تكنولوجيا", "Technology", "Teknoloji"),
        t("حول العالم", "World", "Dünya")
    )
    val categoryIcons = listOf(
        Icons.Rounded.Article,
        Icons.Rounded.Groups,
        Icons.Rounded.BarChart,
        Icons.Rounded.Memory,
        Icons.Rounded.Public
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NewsBgTop, NewsBgBottom)))
            .padding(horizontal = 28.dp, vertical = 20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxSize()) {
            NewsTopBar(
                clock = clock,
                title = t("مركز الأخبار", "News center", "Haber merkezi"),
                sourceStrip = t("مصدر تجريبي 1 • مصدر تجريبي 2 • مصدر تجريبي 3", "Sample source 1 • Sample source 2 • Sample source 3", "Örnek kaynak 1 • Örnek kaynak 2 • Örnek kaynak 3"),
                liveLabel = t("مباشر", "Live", "Canlı"),
                urgentLabel = t("عاجل الآن", "Breaking now", "Son dakika")
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                LeadStoryCard(
                    sectionLabel = categories[selected],
                    meta = t("تجريبي • منذ 5 دقائق", "Sample • 5 min ago", "Örnek • 5 dk önce"),
                    headline = t("عنوان خبر تجريبي للمعاينة فقط", "Sample headline for preview only", "Yalnızca önizleme için örnek başlık"),
                    summary = t(
                        "نص وصفي تجريبي يوضح شكل الخبر الرئيسي وطول المقدمة، ولا يمثل محتوى إخبارياً حقيقياً.",
                        "Sample summary that shows the layout and length of the lead story. It is not real news content.",
                        "Ana haberin düzenini ve uzunluğunu gösteren örnek özet. Gerçek haber içeriği değildir."
                    ),
                    liveLabel = t("مباشر", "Live", "Canlı"),
                    modifier = Modifier.weight(1.9f)
                )
                CategoryPanel(
                    title = t("الأقسام", "Sections", "Bölümler"),
                    categories = categories,
                    icons = categoryIcons,
                    selected = selected,
                    onSelect = { selected = it },
                    modifier = Modifier.weight(1f)
                )
            }
            NewsTicker(
                text = listOf(
                    t("عنوان تجريبي عاجل رقم 1 للمعاينة", "Sample breaking headline 1 for preview", "Önizleme için örnek son dakika başlığı 1"),
                    t("عنوان تجريبي عاجل رقم 2 للمعاينة", "Sample breaking headline 2 for preview", "Önizleme için örnek son dakika başlığı 2"),
                    t("عنوان تجريبي عاجل رقم 3 للمعاينة", "Sample breaking headline 3 for preview", "Önizleme için örnek son dakika başlığı 3")
                ).joinToString("     •     ")
            )
        }
    }
}

@Composable
private fun NewsTopBar(clock: String, title: String, sourceStrip: String, liveLabel: String, urgentLabel: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(text = clock, color = NewsText, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Pill(text = "24°C", color = NewsText, background = NewsCardFill, border = NewsCardBorder)
            Pill(
                text = "◉ $urgentLabel",
                color = Color.White,
                background = NewsRed.copy(alpha = 0.9f),
                border = NewsRed
            )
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
            Icon(Icons.Rounded.Public, contentDescription = null, tint = NewsBlue, modifier = Modifier.size(34.dp))
            Text(text = title, color = NewsText, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = NewsText, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun Pill(text: String, color: Color, background: Color, border: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(1.dp, border.copy(alpha = 0.7f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun LeadStoryCard(
    sectionLabel: String,
    meta: String,
    headline: String,
    summary: String,
    liveLabel: String,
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
            // Placeholder media: neutral gradient blocks instead of any real photo or broadcast frame.
            Box(
                modifier = Modifier
                    .weight(2f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF2A3A63), Color(0xFF3B2A55))))
            ) {
                Pill(text = "● $liveLabel", color = Color.White, background = NewsRed, border = NewsRed)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF243C4F), Color(0xFF1C2A3A))))
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = sectionLabel, color = NewsGold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(text = meta, color = NewsMuted, fontSize = 14.sp)
        }
        Text(
            text = headline,
            color = NewsText,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            text = summary,
            color = NewsMuted,
            fontSize = 15.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun CategoryPanel(
    title: String,
    categories: List<String>,
    icons: List<androidx.compose.ui.graphics.vector.ImageVector>,
    selected: Int,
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
        categories.forEachIndexed { index, label ->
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
                        text = "•",
                        color = NewsGold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Same strip and scrolling behavior as the RAMI TV broadcast bar. */
@Composable
private fun NewsTicker(text: String) {
    Box(modifier = Modifier.fillMaxWidth().height(64.dp).clipToBounds()) {
        Image(
            painter = painterResource(R.drawable.royal_news_strip_bar),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
        ScrollingTicker(text = text, fontSize = 22.sp, modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp))
    }
}

/** Text that travels from the left edge of the bar to the right edge and starts again. */
@Composable
private fun ScrollingTicker(text: String, fontSize: TextUnit, modifier: Modifier) {
    var boxPx by remember { mutableStateOf(0) }
    var textPx by remember { mutableStateOf(0) }
    val transition = rememberInfiniteTransition(label = "ticker")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 24_000, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "ticker-progress"
    )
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
