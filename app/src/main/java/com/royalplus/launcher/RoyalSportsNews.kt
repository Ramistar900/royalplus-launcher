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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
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
                .sortedByDescending { it.publishedAt }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.take(3).forEach { item ->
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
