package com.royalplus.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Visual system taken from the approved economy dashboard design.
private val EconBgTop = Color(0xFF082A31)
private val EconBgBottom = Color(0xFF0B3A43)
private val EconCardFill = Color(0x14FFFFFF)
private val EconCardBorder = Color(0x29FFFFFF)
private val EconText = Color(0xFFF2F7F7)
private val EconMuted = Color(0xFF9DB9BD)
private val EconCyan = Color(0xFF3EE6D2)
private val EconGreen = Color(0xFF3DDC84)
private val EconRed = Color(0xFFFF5C7A)
private val EconGold = Color(0xFFE2B45A)
private val EconAmber = Color(0xFFF2C94C)

/**
 * Economy and markets dashboard.
 *
 * All numbers come from [EconomySampleData] and are placeholders. They must be
 * replaced by a licensed data source before the screen is shipped to users.
 */
@Composable
internal fun RoyalEconomyScreen(language: String) {
    val context = LocalContext.current
    var liveData by remember { mutableStateOf<EconomyLiveSnapshot?>(null) }
    LaunchedEffect(Unit) {
        liveData = withContext(Dispatchers.IO) { EconomyLiveRepository.load(context) }
    }
    val live = liveData
    fun t(ar: String, en: String, tr: String): String = when (language) {
        "en" -> en
        "tr" -> tr
        else -> ar
    }
    val clock = remember { SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(EconBgTop, EconBgBottom)))
            .padding(horizontal = 28.dp, vertical = 22.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxSize()) {
            EconomyTopBar(
                clock = clock,
                title = t("لوحة الاقتصاد والأسواق", "Economy & Markets", "Ekonomi ve Piyasalar"),
                pill = t("مؤشرات البورصة والأسواق", "Stock & market indices", "Borsa ve piyasa endeksleri")
            )
            Text(
                text = t("الأسواق العالمية", "Global markets", "Küresel piyasalar"),
                color = EconText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.End
            )
            EconomyStatusPanel(
                message = if (live == null) t("جارٍ جلب الأسعار الحقيقية…", "Loading live prices…", "Canlı fiyatlar yükleniyor…")
                    else t("مؤشرات الأسهم العالمية: لا يوجد حالياً مصدر مجاني موثوق متصل", "Global equity indices: no verified free feed connected", "Küresel hisse endeksleri: doğrulanmış ücretsiz kaynak bağlı değil"),
                warning = live?.stale == true
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                CommodityPanel(
                    title = t("السلع والعملات الرقمية", "Commodities & crypto", "Emtialar ve kripto"),
                    quotes = live?.commodities.orEmpty(),
                    modifier = Modifier.weight(1f)
                )
                ChartPanel(
                    title = t("منحنى 5 أيام", "5-day curve", "5 günlük eğri"),
                    high = "—",
                    low = "—",
                    points = emptyList(),
                    modifier = Modifier.weight(1.15f)
                )
                ForexPanel(
                    title = t("أسعار العملات (Forex)", "Forex rates", "Döviz kurları"),
                    quotes = (live?.syria.orEmpty() + live?.forex.orEmpty()),
                    modifier = Modifier.weight(0.95f)
                )
            }
            CalendarPanel(
                title = t("التقويم الاقتصادي", "Economic calendar", "Ekonomik takvim"),
                events = emptyList(),
                language = language
            )
            live?.status?.takeIf { it.isNotBlank() }?.let { EconomyStatusPanel(it, warning = live.stale) }
            EconomyFooter(
                updated = live?.updated ?: "—",
                live = if (live?.stale == true) t("بيانات محفوظة", "Cached", "Önbellek") else if (live == null) t("جارٍ التحديث", "Updating", "Güncelleniyor") else t("مصادر متصلة", "Sources checked", "Kaynaklar kontrol edildi"),
                source = live?.sourceLabel ?: t("لم تصل بيانات بعد", "No data received yet", "Henüz veri alınmadı"),
                updatedLabel = t("آخر تحديث", "Last update", "Son güncelleme")
            )
        }
    }
}


@Composable
private fun EconomyStatusPanel(message: String, warning: Boolean) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (warning) EconAmber.copy(alpha = 0.10f) else EconCardFill)
            .border(1.dp, if (warning) EconAmber.copy(alpha = 0.45f) else EconCardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(message, color = if (warning) EconAmber else EconMuted, fontSize = 13.sp)
    }
}

@Composable
private fun EconomyTopBar(clock: String, title: String, pill: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(text = clock, color = EconText, fontSize = 38.sp, fontWeight = FontWeight.Bold)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(EconGreen.copy(alpha = 0.15f))
                    .border(1.dp, EconGreen.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(text = "● LIVE", color = EconGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(EconGold.copy(alpha = 0.16f))
                    .border(1.dp, EconGold.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(text = pill, color = EconAmber, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            Icon(Icons.Rounded.Public, contentDescription = null, tint = EconCyan, modifier = Modifier.size(34.dp))
            Text(text = title, color = EconText, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = EconText, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun IndexCard(quote: EconQuote, modifier: Modifier = Modifier) {
    val tone = if (quote.up) EconGreen else EconRed
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(EconCardFill)
            .border(1.dp, EconCardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = quote.name, color = EconText, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            ChangeLabel(quote.change, tone, quote.up, 15.sp)
        }
        Text(
            text = quote.value,
            color = EconText,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 6.dp)
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            ChangeLabel(quote.change, tone, quote.up, 15.sp)
            Sparkline(values = quote.spark, color = tone, modifier = Modifier.width(130.dp).height(44.dp))
        }
    }
}

@Composable
private fun ChangeLabel(change: String, tone: Color, up: Boolean, size: androidx.compose.ui.unit.TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = change, color = tone, fontSize = size, fontWeight = FontWeight.Bold)
        Icon(
            imageVector = if (up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
            contentDescription = null,
            tint = tone,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun PanelShell(title: String, modifier: Modifier, trailing: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(18.dp))
            .background(EconCardFill)
            .border(1.dp, EconCardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, color = EconText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            trailing?.invoke()
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun CommodityPanel(title: String, quotes: List<EconQuote>, modifier: Modifier = Modifier) {
    PanelShell(title = title, modifier = modifier) {
        quotes.forEach { quote ->
            val tone = if (quote.up) EconGreen else EconRed
            Row(
                modifier = Modifier.fillMaxWidth().height(50.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = quote.name, color = EconText, fontSize = 15.sp, modifier = Modifier.width(120.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = quote.value, color = EconText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Text(text = "(${quote.change})", color = tone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Sparkline(values = quote.spark, color = tone, modifier = Modifier.width(70.dp).height(28.dp))
            }
        }
    }
}

@Composable
private fun ChartPanel(title: String, high: String, low: String, points: List<Float>, modifier: Modifier = Modifier) {
    PanelShell(
        title = title,
        modifier = modifier,
        trailing = {
            Text(
                text = "$high | $low",
                color = EconCyan,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(EconCyan.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gridColor = Color.White.copy(alpha = 0.08f)
            for (i in 1..4) {
                val y = size.height * i / 5f
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            val pts = normalizedPoints(points, size.width, size.height, padding = 10.dp.toPx())
            if (pts.size >= 2) {
                val line = smoothPath(pts, closeBottomAt = null)
                val fill = smoothPath(pts, closeBottomAt = size.height)
                drawPath(fill, Brush.verticalGradient(listOf(EconCyan.copy(alpha = 0.35f), Color.Transparent)))
                drawPath(line, EconCyan, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(EconCyan, radius = 6.dp.toPx(), center = pts.first())
                drawCircle(EconCyan, radius = 6.dp.toPx(), center = pts.last())
            }
        }
    }
}

@Composable
private fun ForexPanel(title: String, quotes: List<EconQuote>, modifier: Modifier = Modifier) {
    PanelShell(title = title, modifier = modifier) {
        quotes.forEach { quote ->
            val tone = if (quote.up) EconGreen else EconRed
            val flat = quote.change.startsWith("0.00")
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = quote.name, color = EconText, fontSize = 16.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = quote.value, color = EconText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "(${quote.change})",
                        color = if (flat) EconMuted else tone,
                        fontSize = 14.sp
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
        }
    }
}

@Composable
private fun CalendarPanel(title: String, events: List<EconEvent>, language: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(EconCardFill)
            .border(1.dp, EconCardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(text = title, color = EconText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (events.isEmpty()) {
            Text(
                text = if (language == "en") "No verified free economic-calendar feed is connected. Events are hidden rather than fabricated."
                    else if (language == "tr") "Doğrulanmış ücretsiz ekonomik takvim kaynağı bağlı değil. Uydurma etkinlikler gösterilmez."
                    else "لا يوجد مصدر مجاني موثوق للتقويم الاقتصادي متصل حالياً؛ لذلك لا نعرض أحداثاً تجريبية.",
                color = EconMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 10.dp)
            )
        }
        events.forEach { event ->
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = event.time, color = EconText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(text = event.region, color = EconMuted, fontSize = 13.sp)
                    }
                    Text(
                        text = event.title,
                        color = EconText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp).height(40.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        event.impact.forEach { level ->
                            Box(
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (level == 0) EconAmber else EconRed)
                            )
                        }
                    }
                    Text(
                        text = "${if (language == "en") "Prev" else if (language == "tr") "Önceki" else "السابق"}: ${event.previous}  ·  " +
                            "${if (language == "en") "Fcst" else if (language == "tr") "Tahmin" else "المتوقع"}: ${event.forecast}",
                        color = EconMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EconomyFooter(updated: String, live: String, source: String, updatedLabel: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = source, color = EconMuted, fontSize = 13.sp)
        Text(text = "● $live", color = EconGreen, fontSize = 13.sp)
        Text(text = "$updatedLabel: $updated", color = EconMuted, fontSize = 13.sp)
    }
}

@Composable
private fun Sparkline(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val pts = normalizedPoints(values, size.width, size.height, padding = 2.dp.toPx())
        if (pts.size >= 2) {
            drawPath(smoothPath(pts, closeBottomAt = null), color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/** Maps raw values into canvas coordinates, with y growing downward. */
private fun normalizedPoints(values: List<Float>, width: Float, height: Float, padding: Float): List<Offset> {
    if (values.size < 2) return emptyList()
    val min = values.minOrNull() ?: 0f
    val max = values.maxOrNull() ?: 1f
    val range = (max - min).takeIf { it > 0f } ?: 1f
    val usableH = (height - padding * 2).coerceAtLeast(1f)
    val stepX = width / (values.size - 1)
    return values.mapIndexed { i, v ->
        Offset(i * stepX, padding + usableH - ((v - min) / range) * usableH)
    }
}

/** Smooth curve through points; optionally closes the shape down to [closeBottomAt] for a fill. */
private fun smoothPath(points: List<Offset>, closeBottomAt: Float?): Path = Path().apply {
    moveTo(points.first().x, points.first().y)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val cur = points[i]
        val midX = (prev.x + cur.x) / 2f
        cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
    }
    if (closeBottomAt != null) {
        lineTo(points.last().x, closeBottomAt)
        lineTo(points.first().x, closeBottomAt)
        close()
    }
}

internal data class EconQuote(
    val name: String,
    val value: String,
    val change: String,
    val up: Boolean,
    val spark: List<Float>
)

internal data class EconEvent(
    val time: String,
    val region: String,
    val title: String,
    val impact: List<Int>,
    val previous: String,
    val forecast: String
)

/** Placeholder values copied from the approved design. Replace with licensed feeds. */
internal object EconomySampleData {
    val indices = listOf(
        EconQuote("DXY مؤشر الدولار", "104.32", "-0.15%", false, listOf(0.7f, 0.65f, 0.7f, 0.6f, 0.55f, 0.5f, 0.45f, 0.4f)),
        EconQuote("Dow Jones داو جونز", "44,210.55", "-0.21%", false, listOf(0.75f, 0.7f, 0.68f, 0.6f, 0.62f, 0.5f, 0.45f, 0.42f)),
        EconQuote("Nasdaq ناسداك", "19,840.10", "+1.05%", true, listOf(0.3f, 0.35f, 0.3f, 0.45f, 0.42f, 0.55f, 0.6f, 0.7f)),
        EconQuote("S&P 500", "6,012.45", "+0.82%", true, listOf(0.25f, 0.4f, 0.35f, 0.5f, 0.45f, 0.6f, 0.55f, 0.8f))
    )

    val commodities = listOf(
        EconQuote("Gold الذهب", "2,688.40", "+0.4%", true, listOf(0.4f, 0.45f, 0.42f, 0.5f, 0.48f, 0.6f, 0.62f, 0.7f)),
        EconQuote("نفط برنت", "72.50", "-1.1%", false, listOf(0.7f, 0.66f, 0.68f, 0.6f, 0.58f, 0.55f, 0.5f, 0.45f)),
        EconQuote("BTC بتكوين", "96,450", "+2.4%", true, listOf(0.3f, 0.35f, 0.4f, 0.38f, 0.5f, 0.55f, 0.6f, 0.66f)),
        EconQuote("ETH إيثيريوم", "3,420", "+1.8%", true, listOf(0.35f, 0.38f, 0.36f, 0.45f, 0.5f, 0.52f, 0.58f, 0.62f))
    )

    val curve = listOf(0.2f, 0.45f, 0.5f, 0.55f, 0.6f, 0.75f, 0.9f, 0.7f, 0.6f, 0.85f, 0.95f)

    val forex = listOf(
        EconQuote("USD/SAR", "3.7500", "0.00%", true, emptyList()),
        EconQuote("USD/EGP", "48.7500", "-0.15%", false, emptyList()),
        EconQuote("USD/AED", "3.6400", "0.00%", true, emptyList()),
        EconQuote("EUR/USD", "1.0850", "+0.22%", true, emptyList())
    )

    val calendar = listOf(
        EconEvent("19:30", "US", "معدل البطالة الأمريكي", listOf(0, 1, 2), "5.6%", "5.7%"),
        EconEvent("18:00", "EU", "الناتج المحلي الإجمالي", listOf(0), "0.6%", "0.5%"),
        EconEvent("17:30", "US", "الوظائف غير الزراعية (NFP)", listOf(0, 1, 2), "70%", "75%"),
        EconEvent("16:00", "US", "قرار الفائدة الفيدرالي", listOf(0, 1, 2), "4.25%", "4.00%"),
        EconEvent("15:30", "US", "مؤشر أسعار المستهلكين (CPI)", listOf(0, 1, 2), "2.3%", "2.4%")
    )
}
