package com.royalplus.launcher

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray

internal enum class NewsCategory(val key: String) {
    NEWS("news"),
    ECONOMY("economy"),
    SPORTS("sports"),
    LIFESTYLE("lifestyle");

    companion object {
        fun fromKey(key: String): NewsCategory? = values().firstOrNull { it.key == key }
    }
}

internal enum class NewsPriority(val key: String) {
    URGENT("urgent"),
    NOW("now"),
    NORMAL("normal");

    companion object {
        fun fromKey(key: String): NewsPriority = values().firstOrNull { it.key == key } ?: NORMAL
    }
}

internal data class NewsItem(
    val title: String,
    val summary: String,
    val sourceName: String,
    val sourceUrl: String,
    val category: NewsCategory,
    val priority: NewsPriority,
    /** Authorized image link, or a `sample://` placeholder in sample data. Null when there is no image. */
    val imageUrl: String?,
    val imageCredit: String,
    val imageAllowed: Boolean,
    val publishedAtMillis: Long,
    val expiresAtMillis: Long
)

internal data class NewsFeed(val items: List<NewsItem>, val isSample: Boolean)

/**
 * Reads editor-curated news items from Supabase. The app holds only the public
 * publishable key; row-level security allows reads of active, unexpired items and nothing else.
 */
internal object NewsRepository {
    /**
     * Shows built-in sample items when the server returns none. Keep true for the
     * sample-data build; set to false before any public release.
     */
    internal const val SHOW_SAMPLE_NEWS = true

    private const val SUPABASE_URL = "https://ymujjcdsdclptbpgckll.supabase.co"
    private const val PUBLISHABLE_KEY = "sb_publishable_rltTQCQ_SlGkj_eRecMVaQ_gu-Sw_bW"
    private const val TABLE = "royalplus_news_items"
    private const val SELECT =
        "title,summary,source_name,source_url,category,priority,image_url,image_credit,image_allowed,published_at,expires_at"

    fun loadFeed(nowMillis: Long, limit: Int = 60): NewsFeed {
        val live = runCatching { loadRemote(limit) }.getOrDefault(emptyList())
            .filter { it.expiresAtMillis > nowMillis }
        if (live.isNotEmpty() || !SHOW_SAMPLE_NEWS) return NewsFeed(live, isSample = false)
        return NewsFeed(NewsSampleData.items(nowMillis), isSample = true)
    }

    private fun loadRemote(limit: Int): List<NewsItem> {
        val order = URLEncoder.encode("published_at.desc", "UTF-8")
        val endpoint = "$SUPABASE_URL/rest/v1/$TABLE?select=$SELECT&is_active=eq.true&order=$order&limit=$limit"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("apikey", PUBLISHABLE_KEY)
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("News server HTTP $status")
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parse(JSONArray(text))
        } finally {
            connection.disconnect()
        }
    }

    /** Downloads one authorized image. Only HTTPS links are accepted. */
    fun loadBitmap(url: String): ImageBitmap? {
        if (!url.startsWith("https://")) return null
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
        }
        try {
            if (connection.responseCode !in 200..299) return null
            return connection.inputStream.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
        } finally {
            connection.disconnect()
        }
    }

    internal fun parse(array: JSONArray): List<NewsItem> {
        val items = ArrayList<NewsItem>(array.length())
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            val sourceUrl = row.optString("source_url")
            if (!sourceUrl.startsWith("https://")) continue
            val category = NewsCategory.fromKey(row.optString("category")) ?: continue
            val imageUrl = row.optString("image_url").takeIf { it.startsWith("https://") }
            items += NewsItem(
                title = row.optString("title").trim(),
                summary = row.optString("summary").trim(),
                sourceName = row.optString("source_name").trim(),
                sourceUrl = sourceUrl,
                category = category,
                priority = NewsPriority.fromKey(row.optString("priority")),
                imageUrl = imageUrl,
                imageCredit = row.optString("image_credit").trim(),
                imageAllowed = row.optBoolean("image_allowed", false),
                publishedAtMillis = parseTimestamp(row.optString("published_at")),
                expiresAtMillis = parseTimestamp(row.optString("expires_at"))
            )
        }
        return items.filter { it.sourceName.isNotEmpty() && it.title.isNotEmpty() }
    }

    /** Parses PostgREST timestamps such as 2026-12-14T06:00:00+00:00 without java.time (minSdk 24). */
    private fun parseTimestamp(value: String): Long {
        val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX")
        for (pattern in patterns) {
            try {
                val format = SimpleDateFormat(pattern, Locale.ENGLISH).apply { timeZone = TimeZone.getTimeZone("UTC") }
                return format.parse(value)?.time ?: continue
            } catch (_: Exception) {
                // Try the next pattern.
            }
        }
        return 0L
    }
}

/** Neutral sample items for layout testing. No real headlines, outlets, logos or photos. */
internal object NewsSampleData {
    private const val MINUTE = 60_000L

    fun items(now: Long): List<NewsItem> {
        val expires = now + 12 * 60 * MINUTE

        fun item(
            n: Int,
            title: String,
            category: NewsCategory,
            priority: NewsPriority,
            minutesAgo: Long,
            source: Int,
            hasImage: Boolean = true,
            imageAllowed: Boolean = true,
            expiresAt: Long = expires
        ) = NewsItem(
            title = title,
            summary = "نص تجريبي لاختبار شكل الواجهة فقط.",
            sourceName = "مصدر تجريبي $source",
            sourceUrl = "https://example.com/sample/$n",
            category = category,
            priority = priority,
            imageUrl = if (hasImage) "sample://slide-$n" else null,
            imageCredit = "صورة تجريبية",
            imageAllowed = imageAllowed,
            publishedAtMillis = now - minutesAgo * MINUTE,
            expiresAtMillis = expiresAt
        )

        return listOf(
            item(1, "تجريبي: خبر عاجل لاختبار أولوية الشاشة", NewsCategory.NEWS, NewsPriority.URGENT, 4, 1),
            item(2, "تجريبي: خبر مهم لاختبار تصنيف «الآن»", NewsCategory.NEWS, NewsPriority.NOW, 20, 2),
            item(3, "تجريبي: تحديث سياسي عادي في دورة الشريط", NewsCategory.NEWS, NewsPriority.NORMAL, 45, 3),
            item(4, "تجريبي: مؤشر اقتصادي يتحرك خلال الجلسة", NewsCategory.ECONOMY, NewsPriority.NORMAL, 25, 1),
            item(5, "تجريبي: تحديث اقتصادي آخر للاختبار", NewsCategory.ECONOMY, NewsPriority.NORMAL, 55, 2),
            item(6, "تجريبي: نتيجة مباراة وهمية في قسم الرياضة", NewsCategory.SPORTS, NewsPriority.NORMAL, 35, 3),
            item(7, "تجريبي: موضوع منوعات للاختبار", NewsCategory.LIFESTYLE, NewsPriority.NORMAL, 70, 1),
            item(8, "تجريبي: تقرير تقني بلا صورة", NewsCategory.NEWS, NewsPriority.NORMAL, 90, 2, hasImage = false),
            item(9, "تجريبي: صورة غير مصرح بها لا تظهر", NewsCategory.NEWS, NewsPriority.NORMAL, 100, 3, imageAllowed = false),
            item(10, "تجريبي: خبر منتهي الصلاحية لا يظهر", NewsCategory.NEWS, NewsPriority.NORMAL, 120, 1, expiresAt = now - MINUTE)
        )
    }
}
