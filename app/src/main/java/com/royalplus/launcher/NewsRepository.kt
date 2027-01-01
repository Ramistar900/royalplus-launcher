package com.royalplus.launcher

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray

internal fun normalizeNewsLanguage(language: String): String = when (language.trim().lowercase(Locale.ROOT)) {
    "en", "en-us", "en-gb" -> "en"
    "tr", "tr-tr" -> "tr"
    else -> "ar"
}

internal enum class NewsCategory(val key: String) {
    NEWS("news"),
    ECONOMY("economy"),
    SPORTS("sports"),
    LIFESTYLE("lifestyle");

    companion object {
        fun fromKey(key: String): NewsCategory? = when (key.trim().lowercase(Locale.ROOT)) {
            "news", "world", "local", "general", "politics" -> NEWS
            "economy", "business", "markets" -> ECONOMY
            "sports", "sport" -> SPORTS
            "lifestyle", "culture", "entertainment", "society" -> LIFESTYLE
            else -> null
        }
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
    val publisherName: String,
    val sourceUrl: String,
    val category: NewsCategory,
    val priority: NewsPriority,
    val imageUrl: String?,
    val imageCredit: String,
    val imageAllowed: Boolean,
    val countryCode: String?,
    val publishedAtMillis: Long,
    val expiresAtMillis: Long,
    /** Source-required copyright/republication notice, separate from the publisher name. */
    val attributionText: String = ""
)

internal data class NewsFeed(val items: List<NewsItem>, val isSample: Boolean)

/**
 * Reads the normalized, rights-filtered news records from the existing Supabase schema.
 * This client uses only the public publishable key and can read published, approved,
 * unexpired records through the database's RLS policies. It deliberately returns an empty feed
 * on a successful empty response; the UI must never substitute invented sample headlines.
 */
internal object NewsRepository {
    private const val SUPABASE_URL = "https://ymujjcdsdclptbpgckll.supabase.co"
    private const val PUBLISHABLE_KEY = "sb_publishable_rltTQCQ_SlGkj_eRecMVaQ_gu-Sw_bW"
    private const val TABLE = "royalplus_news_items"
    private const val SELECT =
        "title,summary,provider_name,attribution_text,canonical_url,category,priority,image_url," +
            "image_attribution,image_rights_status,image_reuse_allowed,country_code,published_at,expires_at"

    fun loadFeed(nowMillis: Long, language: String, limit: Int = 60): NewsFeed {
        refreshSources()
        val rows = loadRemote(nowMillis, limit, language = language)
        return NewsFeed(rows.filter { it.expiresAtMillis > nowMillis }, isSample = false)
    }

    /** Category and language are both enforced by PostgREST before rows reach the UI. */
    fun loadCategoryFeed(
        nowMillis: Long,
        category: NewsCategory,
        language: String,
        limit: Int = 60
    ): NewsFeed {
        refreshSources()
        val rows = loadRemote(nowMillis, limit, category, language)
        return NewsFeed(
            rows.filter { it.category == category && it.expiresAtMillis > nowMillis },
            isSample = false
        )
    }

    private fun refreshSources() {
        runCatching {
            val endpoint = "$SUPABASE_URL/functions/v1/royalplus-news-ingest-ajel"
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5_000
                readTimeout = 12_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("apikey", PUBLISHABLE_KEY)
            }
            try {
                connection.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun loadRemote(nowMillis: Long, limit: Int, category: NewsCategory? = null, language: String): List<NewsItem> {
        val order = URLEncoder.encode("published_at.desc", "UTF-8")
        val isoNow = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ENGLISH).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(nowMillis))
        val expiry = URLEncoder.encode(isoNow, "UTF-8")
        val endpoint = "$SUPABASE_URL/rest/v1/$TABLE?select=$SELECT" +
            "&status=eq.published" +
            "&rights_status=in.(approved,public_domain)" +
            "&expires_at=gt.$expiry" +
            "&language_code=eq." + URLEncoder.encode(normalizeNewsLanguage(language), "UTF-8") +
            (category?.let { "&category=eq." + URLEncoder.encode(it.key, "UTF-8") } ?: "") +
            "&order=$order&limit=$limit"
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

    /** Downloads only HTTPS image URLs whose item-level reuse permission was approved. */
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
            val sourceUrl = row.optString("canonical_url")
            val title = row.optString("title").trim()
            val publisherName = row.optString("provider_name").trim()
            val attributionText = row.optString("attribution_text").trim()
            val category = NewsCategory.fromKey(row.optString("category")) ?: continue
            val publishedAt = parseTimestamp(row.optString("published_at"))
            val expiresAt = parseTimestamp(row.optString("expires_at"))
            if (!sourceUrl.startsWith("https://") || title.isEmpty() || publisherName.isEmpty()) continue
            if (publishedAt <= 0L || expiresAt <= 0L) continue

            val imageRights = row.optString("image_rights_status")
            val imageAllowed = row.optBoolean("image_reuse_allowed", false) &&
                imageRights in setOf("approved", "public_domain")
            val imageUrl = row.optString("image_url")
                .takeIf { imageAllowed && it.startsWith("https://") }

            items += NewsItem(
                title = title,
                summary = row.optString("summary").trim(),
                sourceName = publisherName,
                publisherName = publisherName,
                sourceUrl = sourceUrl,
                category = category,
                priority = NewsPriority.fromKey(row.optString("priority")),
                imageUrl = imageUrl,
                imageCredit = row.optString("image_attribution").trim(),
                imageAllowed = imageUrl != null,
                countryCode = row.optString("country_code").trim().takeIf { it.isNotEmpty() && it != "null" },
                publishedAtMillis = publishedAt,
                expiresAtMillis = expiresAt,
                attributionText = attributionText
            )
        }
        return items
    }

    /** Parses PostgREST timestamps on Android without requiring java.time desugaring. */
    private fun parseTimestamp(value: String): Long {
        if (value.isBlank() || value == "null") return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            try {
                val format = SimpleDateFormat(pattern, Locale.ENGLISH).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }
                return format.parse(value)?.time ?: continue
            } catch (_: Exception) {
                // Try the next ISO-8601 representation.
            }
        }
        return 0L
    }
}

/**
 * Independent destinations for the shared news ticker component.
 * NEWS intentionally includes lifestyle/entertainment; ECONOMY and SPORTS remain isolated.
 */
internal enum class NewsTickerChannel {
    NEWS,
    ECONOMY,
    SPORTS
}

private fun NewsItem.belongsTo(channel: NewsTickerChannel): Boolean = when (channel) {
    NewsTickerChannel.NEWS -> category == NewsCategory.NEWS || category == NewsCategory.LIFESTYLE
    NewsTickerChannel.ECONOMY -> category == NewsCategory.ECONOMY
    NewsTickerChannel.SPORTS -> category == NewsCategory.SPORTS
}

/** The general-news destination owns only general/lifestyle stories, never economy or sports. */
internal fun List<NewsItem>.forNewsSection(): List<NewsItem> =
    filter { it.category == NewsCategory.NEWS || it.category == NewsCategory.LIFESTYLE }
        .distinctNewsStories()

private fun List<NewsItem>.distinctNewsStories(): List<NewsItem> {
    val seenUrls = HashSet<String>()
    val seenTitles = HashSet<String>()
    return filter { item ->
        val urlKey = item.sourceUrl.trim().lowercase(Locale.ROOT)
        val titleKey = item.title.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)
        if (urlKey in seenUrls || titleKey in seenTitles) {
            false
        } else {
            seenUrls += urlKey
            seenTitles += titleKey
            true
        }
    }
}

internal fun List<NewsItem>.forTicker(channel: NewsTickerChannel): List<NewsItem> {
    val geographicallySorted = filter { item ->
        item.belongsTo(channel) &&
            (channel != NewsTickerChannel.NEWS || item.priority == NewsPriority.NORMAL)
    }.sortedWith(
        compareBy<NewsItem> { tickerCountryPriority(it.countryCode) }
            .thenByDescending { it.publishedAtMillis }
    ).distinctNewsStories()

    // Prevent a high-volume publisher from filling the entire ticker.
    val perPublisherCount = mutableMapOf<String, Int>()
    return geographicallySorted.filter { item ->
        val publisher = item.publisherName.lowercase(Locale.ROOT).ifBlank { "unknown" }
        val count = perPublisherCount[publisher] ?: 0
        if (count >= 4) {
            false
        } else {
            perPublisherCount[publisher] = count + 1
            true
        }
    }
}

/** Publisher names for the directory above each section; never used inside the ticker. */
internal fun List<NewsItem>.sourceNamesFor(channel: NewsTickerChannel): List<String> =
    filter { it.belongsTo(channel) }
        .map { it.publisherName.trim() }.filter { it.isNotEmpty() }.distinct().sorted()

private fun tickerCountryPriority(countryCode: String?): Int = when (countryCode?.uppercase(Locale.ROOT)) {
    "SY" -> 0
    "SA", "AE", "QA", "KW", "BH", "OM", "JO", "LB", "IQ", "PS", "EG",
    "MA", "DZ", "TN", "LY", "SD", "YE", "MR", "SO", "KM", "DJ" -> 1
    else -> 2
}

