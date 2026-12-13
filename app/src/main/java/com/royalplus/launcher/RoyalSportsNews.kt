package com.royalplus.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Xml
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class RoyalSportsNewsItem(
    val title: String,
    val source: String,
    val url: String,
    val publishedAt: Long,
    val region: String
)

internal object RoyalSportsNewsRepository {
    private const val PREFS = "royalplus_sports_news"
    private const val CACHE_KEY = "rss_items"
    private const val CACHE_TIME_KEY = "rss_cached_at"
    private const val CACHE_TTL = 30 * 60 * 1000L

    suspend fun load(context: Context, forceRefresh: Boolean = false): List<RoyalSportsNewsItem> =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val cached = decodeCache(prefs.getString(CACHE_KEY, null).orEmpty())
            val cachedAt = prefs.getLong(CACHE_TIME_KEY, 0L)
            if (!forceRefresh && cached.isNotEmpty() && System.currentTimeMillis() - cachedAt < CACHE_TTL) {
                return@withContext cached
            }

            val feeds = listOf(
                Triple("كرة القدم السورية OR الدوري السوري OR منتخب سوريا", "SY", "سوريا"),
                Triple("كرة القدم العربية OR دوري روشن OR منتخب عربي", "SA", "العربية"),
                Triple("football OR soccer OR UEFA OR FIFA", "US", "دولية")
            )
            val fetched = ArrayList<RoyalSportsNewsItem>()
            for ((query, country, region) in feeds) {
                runCatching {
                    fetched += fetchFeed(query, country, region)
                }
            }
            val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
            val fresh = fetched
                .filter { it.title.isNotBlank() && it.url.startsWith("https://") && it.publishedAt >= cutoff }
                .distinctBy { it.url }
                .sortedWith(compareBy<RoyalSportsNewsItem> { when (it.region) { "سوريا" -> 0; "العربية" -> 1; else -> 2 } }.thenByDescending { it.publishedAt })
                .take(12)
            if (fresh.isNotEmpty()) {
                prefs.edit()
                    .putString(CACHE_KEY, encodeCache(fresh))
                    .putLong(CACHE_TIME_KEY, System.currentTimeMillis())
                    .apply()
                fresh
            } else {
                cached
            }
        }

    private fun fetchFeed(query: String, country: String, region: String): List<RoyalSportsNewsItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val endpoint = "https://news.google.com/rss/search?q=$encoded&hl=ar&gl=$country&ceid=$country:ar"
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 7000
            connection.readTimeout = 9000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; ROYALPlusSports/1.0)")
            connection.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return emptyList()

            val parser = Xml.newPullParser()
            parser.setInput(connection.inputStream, "UTF-8")
            val results = ArrayList<RoyalSportsNewsItem>()
            var event = parser.eventType
            var inItem = false
            var title = ""
            var link = ""
            var source = ""
            var pubDate = ""
            while (event != XmlPullParser.END_DOCUMENT && results.size < 20) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name.lowercase(Locale.ROOT)) {
                        "item" -> {
                            inItem = true
                            title = ""
                            link = ""
                            source = ""
                            pubDate = ""
                        }
                        "title" -> if (inItem) title = parser.nextText().trim()
                        "link" -> if (inItem) link = parser.nextText().trim()
                        "source" -> if (inItem) source = parser.nextText().trim()
                        "pubdate" -> if (inItem) pubDate = parser.nextText().trim()
                    }
                    XmlPullParser.END_TAG -> if (parser.name.equals("item", true) && inItem) {
                        val timestamp = parsePublishedAt(pubDate)
                        val safeLink = link.substringBefore("&amp;")
                        if (title.isNotBlank() && safeLink.startsWith("https://") && timestamp > 0L) {
                            val resolvedSource = source.ifBlank {
                                title.substringAfterLast(" - ", "").ifBlank { "Google News" }
                            }
                            results += RoyalSportsNewsItem(
                                title = title.substringBeforeLast(" - ").ifBlank { title },
                                source = resolvedSource,
                                url = safeLink,
                                publishedAt = timestamp,
                                region = region
                            )
                        }
                        inItem = false
                    }
                }
                event = parser.next()
            }
            return results
        } finally {
            connection.disconnect()
        }
    }

    private fun parsePublishedAt(value: String): Long = runCatching {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).parse(value)?.time ?: 0L
    }.getOrDefault(0L)

    private fun encodeCache(items: List<RoyalSportsNewsItem>): String =
        items.joinToString("\n") {
            listOf(it.title, it.source, it.url, it.publishedAt.toString(), it.region)
                .joinToString("\t") { field -> android.util.Base64.encodeToString(field.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP) }
        }

    private fun decodeCache(raw: String): List<RoyalSportsNewsItem> = raw.lineSequence().mapNotNull { line ->
        runCatching {
            val fields = line.split("\t").map {
                String(android.util.Base64.decode(it, android.util.Base64.NO_WRAP), Charsets.UTF_8)
            }
            if (fields.size != 5) return@runCatching null
            RoyalSportsNewsItem(fields[0], fields[1], fields[2], fields[3].toLong(), fields[4])
        }.getOrNull()
    }.toList()
}

@Composable
internal fun RoyalSportsNewsPanel(
    items: List<RoyalSportsNewsItem>,
    loading: Boolean,
    arabic: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier.fillMaxWidth()
            .clip(shape)
            .background(Color(0xAA12634B))
            .border(1.dp, Color(0x668BFFD0), shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (arabic) "أهم الأخبار الرياضية" else "TOP SPORTS NEWS",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (loading) (if (arabic) "جارٍ التحديث…" else "Updating…")
                else (if (arabic) "تحديث الأخبار" else "Refresh news"),
                color = Color(0xFFD6FFF0),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onRefresh)
                    .focusable()
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            )
        }
        if (items.isEmpty()) {
            Text(
                if (arabic) "لا تتوفر أخبار حديثة حالياً؛ ستظهر الأخبار عند عودة المصدر." else "No recent stories are available right now.",
                color = Color(0xFFE4FFF3),
                fontSize = 11.sp
            )
        } else {
            val featuredItems = listOf("سوريا", "العربية", "دولية")
                .mapNotNull { region -> items.firstOrNull { it.region == region } }
                .distinctBy { it.url }
                .ifEmpty { items.take(3) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                featuredItems.take(3).forEach { item ->
                    Column(
                        modifier = Modifier.weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x77307860))
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                                }
                            }
                            .focusable()
                            .padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            item.region,
                            color = Color(0xFFFFE28A),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            item.title,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            item.source + " • " + SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(item.publishedAt)),
                            color = Color(0xFFD0F5E5),
                            fontSize = 8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}


@Composable
internal fun RoyalSportsDashboard(
    fixtures: List<RoyalSportsFixture>,
    favoriteTeamIds: Set<Int>,
    arabic: Boolean,
    language: String,
    refreshSequence: Int,
    loading: Boolean,
    error: String?,
    onOpenFixture: (RoyalSportsFixture) -> Unit,
    onOpenRankings: () -> Unit
) {
    val live = fixtures.filter { it.status.uppercase(Locale.ROOT) in setOf("1H", "2H", "ET", "LIVE", "HT", "BT", "P", "SUSP", "INT") }
    val scheduled = fixtures.filter { it.status.uppercase(Locale.ROOT) !in setOf("FT", "AET", "PEN", "AWD", "WO", "CANC", "ABD", "1H", "2H", "ET", "LIVE", "HT", "BT", "P", "SUSP", "INT") }
    val finished = fixtures.filter { it.status.uppercase(Locale.ROOT) in setOf("FT", "AET", "PEN", "AWD", "WO") }
    val favoriteMatches = remember(fixtures, favoriteTeamIds) {
        fixtures.filter { it.homeTeamId in favoriteTeamIds || it.awayTeamId in favoriteTeamIds }
            .sortedWith(
                compareByDescending<RoyalSportsFixture> {
                    when (it.status.uppercase(Locale.ROOT)) {
                        "1H", "2H", "ET", "LIVE", "HT", "BT", "P", "SUSP", "INT" -> 3
                        "NS", "TBD", "PST" -> 2
                        "FT", "AET", "PEN", "AWD", "WO" -> 1
                        else -> 0
                    }
                }.thenBy { it.date }
            )
    }
    var favoriteFeaturedIndex by remember(favoriteMatches) { mutableStateOf(0) }
    LaunchedEffect(favoriteMatches) {
        favoriteFeaturedIndex = 0
        while (favoriteMatches.size > 1) {
            delay(30_000L)
            favoriteFeaturedIndex = (favoriteFeaturedIndex + 1) % favoriteMatches.size
        }
    }
    val featured = favoriteMatches.getOrNull(favoriteFeaturedIndex)
        ?: live.firstOrNull()
        ?: scheduled.firstOrNull()
        ?: finished.firstOrNull()
    val panelShape = RoundedCornerShape(17.dp)
    val panelFill = Color(0xB51A806A)
    val panelBorder = Color(0x887BFFD9)

    @Composable
    fun Panel(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
        Column(
            modifier = modifier.clip(panelShape)
                .background(panelFill)
                .border(1.dp, panelBorder, panelShape)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            content(this)
        }
    }

    @Composable
    fun MatchLine(fixture: RoyalSportsFixture) {
        val score = if (fixture.homeGoals != null && fixture.awayGoals != null) "${fixture.homeGoals} : ${fixture.awayGoals}" else "—"
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(Color(0x6646A98D))
                .clickable { onOpenFixture(fixture) }
                .focusable()
                .padding(horizontal = 7.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            RoyalSportsProviderImage(fixture.homeLogo, Modifier.size(22.dp), RoyalSportsGlyph.TEAMS, fixture.homeTeam)
            Text(fixture.homeTeam, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(score, color = Color(0xFFFFE28A), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            Text(fixture.awayTeam, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            RoyalSportsProviderImage(fixture.awayLogo, Modifier.size(22.dp), RoyalSportsGlyph.TEAMS, fixture.awayTeam)
        }
    }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tvLayout = maxWidth >= 1000.dp
        val tabletLayout = maxWidth >= 600.dp
        if (tvLayout) {
            Row(Modifier.fillMaxWidth().height(318.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Column(Modifier.weight(1.12f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Panel(if (arabic) "المباراة الأبرز" else "FEATURED MATCH", Modifier.weight(1.9f)) {
                        FeaturedMatchCard(featured, arabic, loading, error, onOpenFixture)
                    }
                    Panel(if (arabic) "قائمة الهدافين" else "TOP SCORERS", Modifier.weight(1f)) {
                        Text(if (arabic) "بيانات الهدافين غير متاحة من مصدر موثوق حالياً" else "Verified scorer data is currently unavailable", color = Color(0xFFDDF8EC), fontSize = 10.sp, maxLines = 2)
                    }
                }
                Panel(if (arabic) "مباريات اليوم" else "TODAY'S MATCHES", Modifier.weight(1.08f).fillMaxHeight()) {
                    val rows = (live + scheduled + finished).distinctBy { it.id }.take(7)
                    if (rows.isEmpty()) Text(error ?: if (loading) "…" else if (arabic) "لا توجد مباريات" else "No matches", color = Color.White, fontSize = 11.sp)
                    rows.forEach { MatchLine(it) }
                }
                Panel(if (arabic) "جدول الترتيب" else "LEAGUE STANDINGS", Modifier.weight(0.94f).fillMaxHeight()) {
                    RoyalSportsStandingsPreview(language, refreshSequence, onOpenRankings)
                }
            }
        } else if (tabletLayout) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Panel(if (arabic) "المباراة الأبرز" else "FEATURED MATCH", Modifier.fillMaxWidth()) {
                        FeaturedMatchCard(featured, arabic, loading, error, onOpenFixture)
                    }
                    Panel(if (arabic) "مباريات اليوم" else "TODAY'S MATCHES", Modifier.fillMaxWidth()) {
                        val rows = (live + scheduled + finished).distinctBy { it.id }.take(8)
                        if (rows.isEmpty()) Text(error ?: if (loading) "…" else if (arabic) "لا توجد مباريات" else "No matches", color = Color.White, fontSize = 11.sp)
                        rows.forEach { MatchLine(it) }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Panel(if (arabic) "جدول الترتيب" else "LEAGUE STANDINGS", Modifier.fillMaxWidth()) {
                        RoyalSportsStandingsPreview(language, refreshSequence, onOpenRankings)
                    }
                    Panel(if (arabic) "قائمة الهدافين" else "TOP SCORERS", Modifier.fillMaxWidth()) {
                        Text(if (arabic) "بيانات الهدافين غير متاحة من مصدر موثوق حالياً" else "Verified scorer data is currently unavailable", color = Color(0xFFDDF8EC), fontSize = 10.sp)
                    }
                }
            }
        } else {
            // Phone-specific vertical layout: never scale down the TV dashboard.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Panel(if (arabic) "المباراة الأبرز" else "FEATURED MATCH", Modifier.fillMaxWidth()) {
                    FeaturedMatchCard(featured, arabic, loading, error, onOpenFixture)
                }
                Panel(if (arabic) "مباريات اليوم" else "TODAY'S MATCHES", Modifier.fillMaxWidth()) {
                    val rows = (live + scheduled + finished).distinctBy { it.id }.take(8)
                    if (rows.isEmpty()) Text(error ?: if (loading) "…" else if (arabic) "لا توجد مباريات" else "No matches", color = Color.White, fontSize = 11.sp)
                    rows.forEach { MatchLine(it) }
                }
                Panel(if (arabic) "جدول الترتيب" else "LEAGUE STANDINGS", Modifier.fillMaxWidth()) {
                    RoyalSportsStandingsPreview(language, refreshSequence, onOpenRankings)
                }
                Panel(if (arabic) "قائمة الهدافين" else "TOP SCORERS", Modifier.fillMaxWidth()) {
                    Text(if (arabic) "بيانات الهدافين غير متاحة من مصدر موثوق حالياً" else "Verified scorer data is currently unavailable", color = Color(0xFFDDF8EC), fontSize = 10.sp)
                }
            }
        }
    }
}


@Composable
private fun FeaturedMatchCard(
    fixture: RoyalSportsFixture?,
    arabic: Boolean,
    loading: Boolean,
    error: String?,
    onOpenFixture: (RoyalSportsFixture) -> Unit
) {
    if (fixture == null) {
        Text(error ?: if (loading) "…" else if (arabic) "لا توجد مباراة متاحة حالياً" else "No featured match available", color = Color.White, fontSize = 12.sp)
        return
    }
    Text(fixture.league, color = Color(0xFFFFE28A), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            RoyalSportsProviderImage(fixture.homeLogo, Modifier.size(42.dp), RoyalSportsGlyph.TEAMS, fixture.homeTeam)
            Text(fixture.homeTeam, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (fixture.homeGoals != null && fixture.awayGoals != null) "${fixture.homeGoals} - ${fixture.awayGoals}" else "VS", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                when (fixture.status.uppercase(Locale.ROOT)) {
                    "FT", "AET", "PEN" -> if (arabic) "انتهت" else "FULL TIME"
                    "1H", "2H", "ET", "LIVE", "P", "SUSP", "INT" -> if (arabic) "جارية الآن" else "LIVE"
                    "HT" -> if (arabic) "استراحة" else "HALF TIME"
                    else -> if (arabic) "لم تبدأ" else "UPCOMING"
                },
                color = Color(0xFFB8FFD8), fontSize = 10.sp, fontWeight = FontWeight.Bold
            )
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            RoyalSportsProviderImage(fixture.awayLogo, Modifier.size(42.dp), RoyalSportsGlyph.TEAMS, fixture.awayTeam)
            Text(fixture.awayTeam, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    Text(formatFixtureTime(fixture.date, arabic, false), color = Color(0xFFD7F5E8), fontSize = 10.sp)
    TextButtonLike(if (arabic) "تفاصيل المباراة" else "MATCH DETAILS") { onOpenFixture(fixture) }
}

@Composable
private fun SummaryLine(label: String, count: Int, tint: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(count.toString(), color = tint, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun TextButtonLike(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color(0xFFFFE28A),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(9.dp))
            .background(Color(0x664A9C7A))
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 10.dp, vertical = 7.dp)
    )
}
