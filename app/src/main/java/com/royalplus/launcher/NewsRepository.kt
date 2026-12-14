package com.royalplus.launcher

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal data class NewsItem(
    val sourceName: String,
    val title: String,
    val sourceUrl: String,
    val section: String,
    val isBreaking: Boolean,
    val publishedAtMillis: Long
)

/**
 * Reads editor-curated news items from Supabase. The app only holds the public
 * publishable key; row-level security allows reads of active items and nothing else.
 */
internal object NewsRepository {
    private const val SUPABASE_URL = "https://ymujjcdsdclptbpgckll.supabase.co"
    private const val PUBLISHABLE_KEY = "sb_publishable_rltTQCQ_SlGkj_eRecMVaQ_gu-Sw_bW"
    private const val TABLE = "royalplus_news_items"

    fun loadItems(limit: Int = 30): List<NewsItem> {
        val select = "source_name,title,source_url,section,is_breaking,published_at"
        val order = URLEncoder.encode("published_at.desc", "UTF-8")
        val endpoint = "$SUPABASE_URL/rest/v1/$TABLE?select=$select&is_active=eq.true&order=$order&limit=$limit"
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

    internal fun parse(array: JSONArray): List<NewsItem> {
        val items = ArrayList<NewsItem>(array.length())
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            val url = row.optString("source_url")
            if (!url.startsWith("https://")) continue
            items += NewsItem(
                sourceName = row.optString("source_name").trim(),
                title = row.optString("title").trim(),
                sourceUrl = url,
                section = row.optString("section", "top"),
                isBreaking = row.optBoolean("is_breaking", false),
                publishedAtMillis = parseTimestamp(row.optString("published_at"))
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
