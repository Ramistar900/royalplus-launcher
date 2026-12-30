package com.royalplus.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Public, keyless market feeds. Network calls are made only by the caller on Dispatchers.IO.
 * Values are never fabricated: missing or unrecognized provider fields produce no quote.
 */
internal data class EconomyLiveSnapshot(
    val syria: List<EconQuote>,
    val forex: List<EconQuote>,
    val commodities: List<EconQuote>,
    val updated: String,
    val sourceLabel: String,
    val stale: Boolean,
    val status: String,
    val history: List<Float>,
    val historyHigh: String,
    val historyLow: String,
    val calendar: List<EconEvent>
)

internal object EconomyLiveRepository {
    private const val PREFS = "royal_economy_live"
    private const val CACHE = "snapshot"
    private const val CACHE_TIME = "saved_at"
    // Source-specific age limits; refreshing the app does not make an old provider quote live.
    private const val MAX_CACHE_AGE_MS = 24L * 60L * 60L * 1000L
    private const val SYRIA_FX_MAX_AGE_HOURS = 72
    private const val GLOBAL_FX_MAX_AGE_HOURS = 120
    private const val GOLD_MAX_AGE_HOURS = 48
    private const val CRYPTO_MAX_AGE_HOURS = 6
    private const val GOLD_HISTORY_MAX_AGE_HOURS = 7 * 24
    private const val CALENDAR_MAX_AGE_HOURS = 3
    private const val BRENT_CURRENT_MAX_AGE_HOURS = 12
    private const val BRENT_DELAYED_MAX_AGE_HOURS = 36
    private const val BRENT_CLOSE_MAX_AGE_HOURS = 120
    private const val TIMEOUT_MS = 9_000

    fun load(context: Context): EconomyLiveSnapshot {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val failures = mutableListOf<String>()
        val quotesSyria = mutableListOf<EconQuote>()
        val quotesForex = mutableListOf<EconQuote>()
        val quotesCommodities = mutableListOf<EconQuote>()
        val timestamps = mutableListOf<String>()
        val connectedSources = linkedSetOf<String>()
        var usdMarketSell: Double? = null
        var history = emptyList<Float>()
        var historyHigh = "—"
        var historyLow = "—"
        var calendar = emptyList<EconEvent>()

        runCatching { getJson("https://lirascope.syria-cloud.sy/api/v1/rates/latest?lang=ar") }
            .mapCatching { root ->
                val marketRows = root.optJSONArray("marketRates")
                val rootTimestamp = root.optString("timestampUtc")
                appendSyrianRates(root.optJSONArray("cbsRates"), "المركزي", quotesSyria, timestamps, failures, rootTimestamp)
                appendSyrianRates(marketRows, "السوق", quotesSyria, timestamps, failures, rootTimestamp)
                usdMarketSell = marketRows?.let { rows ->
                    (0 until rows.length()).asSequence().mapNotNull { rows.optJSONObject(it) }
                        .firstOrNull {
                            it.optString("currency") == "USD" &&
                                isFreshTimestamp(it.optString("timestampUtc").ifBlank { rootTimestamp }, SYRIA_FX_MAX_AGE_HOURS)
                        }
                        ?.optDouble("sell", Double.NaN)?.takeIf { it.isFinite() && it > 0.0 }
                }
                if (quotesSyria.isEmpty()) failures += "LiraScope: لم تُفهم بنية أسعار الصرف"
                else connectedSources += "LiraScope"
            }.onFailure { failures += "LiraScope FX: ${it.message.orEmpty()}" }

        runCatching {
            getJsonArray("https://api.frankfurter.dev/v2/rates?base=USD&quotes=EUR,GBP,SAR,TRY,EGP,AED,JPY,CHF")
        }.mapCatching { rows ->
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val quote = row.optString("quote").takeIf { it.isNotBlank() } ?: continue
                val rate = row.optDouble("rate", Double.NaN)
                val date = row.optString("date")
                if (!rate.isFinite() || rate <= 0.0 || !isFreshTimestamp(date, GLOBAL_FX_MAX_AGE_HOURS)) continue
                quotesForex += EconQuote("USD/$quote", format(rate), "مرجعي", true, emptyList())
                timestamps += date
            }
            if (quotesForex.isEmpty()) failures += "Frankfurter: لا توجد أسعار مفهومة"
            else connectedSources += "Frankfurter"
        }.onFailure { failures += "Frankfurter: ${it.message.orEmpty()}" }

        // LiraScope supplies actual Syrian gold prices by karat and global ounce.
        runCatching { getJson("https://lirascope.syria-cloud.sy/api/v1/gold/latest?lang=ar") }
            .mapCatching { root ->
                check(root.optBoolean("ok")) { "LiraScope gold response not ok" }
                val rows = root.optJSONArray("data") ?: JSONArray()
                var accepted = 0
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val karat = row.optString("type").takeIf { it.matches(Regex("\\d{2}K")) } ?: continue
                    val price = row.optDouble("priceUSD", Double.NaN)
                    val stamp = row.optString("timestamp")
                    if (row.optString("unit") != "gram" || !price.isFinite() || price <= 0.0 || !isFreshTimestamp(stamp, GOLD_MAX_AGE_HOURS)) continue
                    val change = signedNumber(row, "change24h")
                    val local = usdMarketSell?.let { " | ${format(price * it)} ل.س جديدة" }.orEmpty()
                    quotesCommodities += EconQuote("ذهب $karat · غرام", "$" + format(price) + local,
                        change?.let { String.format(Locale.US, "%+.2f%%", it) } ?: "—",
                        change == null || change >= 0.0, emptyList())
                    timestamps += stamp
                    accepted++
                }
                val ounce = root.optJSONObject("ounce")
                if (ounce != null) {
                    val price = ounce.optDouble("priceUSD", Double.NaN)
                    val stamp = ounce.optString("timestamp")
                    if (price.isFinite() && price > 0.0 && isFreshTimestamp(stamp, GOLD_MAX_AGE_HOURS)) {
                        val change = signedNumber(ounce, "change24h")
                        quotesCommodities += EconQuote("ذهب عالمي · أونصة", "$" + format(price),
                            change?.let { String.format(Locale.US, "%+.2f%%", it) } ?: "—",
                            change == null || change >= 0.0, emptyList())
                        timestamps += stamp
                        accepted++
                    }
                }
                check(accepted > 0) { "LiraScope gold returned no valid quotes" }
                connectedSources += "LiraScope Gold"
            }.onFailure { failures += "LiraScope Gold: ${it.message.orEmpty()}" }

        // Five-day 21K per-gram history powers the graph.
        runCatching { getJson("https://lirascope.syria-cloud.sy/api/v1/gold/history?type=21K&days=5&maxPoints=30") }
            .mapCatching { root ->
                check(root.optBoolean("ok") && root.optString("type") == "21K") { "Unexpected gold history response" }
                val rows = root.optJSONArray("rates") ?: JSONArray()
                val dated = mutableListOf<Pair<String, Float>>()
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val stamp = row.optString("timestampUtc")
                    val price = row.optDouble("priceUSD", Double.NaN)
                    if (row.optString("unit") == "gram" && price.isFinite() && price > 0.0 && isFreshTimestamp(stamp, GOLD_HISTORY_MAX_AGE_HOURS)) {
                        dated += stamp to price.toFloat()
                    }
                }
                val sorted = dated.sortedBy { it.first }.distinctBy { it.first }
                if (sorted.size >= 2) {
                    history = sorted.map { it.second }
                    historyHigh = format(history.maxOrNull()?.toDouble() ?: 0.0)
                    historyLow = format(history.minOrNull()?.toDouble() ?: 0.0)
                    timestamps += sorted.last().first
                    connectedSources += "LiraScope Gold History"
                } else failures += "Gold history: fewer than two valid dated observations"
            }.onFailure { failures += "Gold history: ${it.message.orEmpty()}" }

        // Free weekly economic calendar. Stale or undated events are rejected.
        runCatching { getJson("https://pipatlas.com/api/calendar") }
            .mapCatching { root ->
                val updatedAt = root.optString("updated")
                check(!root.optBoolean("stale") && isFreshTimestamp(updatedAt, CALENDAR_MAX_AGE_HOURS)) { "Calendar feed is stale or timestamp invalid" }
                val rows = root.optJSONArray("events") ?: JSONArray()
                val now = System.currentTimeMillis()
                val end = now + 7L * 24L * 60L * 60L * 1000L
                val parsed = mutableListOf<Pair<Long, EconEvent>>()
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val date = parseIsoTimestamp(row.optString("date")) ?: continue
                    if (date.time !in now..end) continue
                    val name = row.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val impact = when (row.optString("impact").lowercase(Locale.ROOT)) {
                        "high" -> listOf(2, 2, 2)
                        "medium" -> listOf(1, 1)
                        else -> listOf(0)
                    }
                    parsed += date.time to EconEvent(
                        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(date),
                        row.optString("currency").ifBlank { "—" }, name, impact,
                        row.optString("previous").ifBlank { "—" },
                        row.optString("forecast").ifBlank { "—" })
                }
                calendar = parsed.sortedBy { it.first }.take(8).map { it.second }
                check(calendar.isNotEmpty()) { "Calendar contains no upcoming dated events" }
                timestamps += updatedAt
                connectedSources += "PipAtlas Calendar"
            }.onFailure { failures += "Economic calendar: ${it.message.orEmpty()}" }

        runCatching { getJson("https://ukoilwatch.com/api/v1/brent") }
            .mapCatching { row ->
                val price = row.optDouble("priceUsd", Double.NaN)
                val staleReason = row.optString("staleReason")
                val quoteType = row.optString("quoteType")
                val quoteStatus = row.optString("quoteStatus")
                val sessionDate = row.optString("sessionDate")
                val observedAt = row.optString("observedAt").ifBlank { sessionDate }
                val previousClose = quoteStatus == "last-available-close" || quoteType == "settled" || staleReason.isNotBlank()
                val maxAge = when {
                    previousClose -> BRENT_CLOSE_MAX_AGE_HOURS
                    quoteType == "delayed" -> BRENT_DELAYED_MAX_AGE_HOURS
                    else -> BRENT_CURRENT_MAX_AGE_HOURS
                }
                check(price.isFinite() && price > 0.0) { "برنت: لم يصل سعر صالح" }
                check(quoteStatus in setOf("current", "last-available-close")) { "برنت: حالة السعر غير معروفة" }
                check(quoteType in setOf("live", "intraday", "settled", "delayed")) { "برنت: نوع السعر غير معروف" }
                check(isFreshTimestamp(observedAt, maxAge)) { "برنت: وقت الرصد قديم أو غير صالح؛ تم رفض السعر" }
                val label = if (previousClose) "برنت · آخر إغلاق $sessionDate" else "برنت"
                val change = row.optDouble("changePct", Double.NaN)
                val changeLabel = if (change.isFinite()) String.format(Locale.US, "%+.2f%%", change) else "—"
                quotesCommodities += EconQuote(label, "$" + format(price), changeLabel, !change.isFinite() || change >= 0, emptyList())
                connectedSources += "UKOilWatch"
                timestamps += observedAt
                if (previousClose) failures += "برنت: المعروض آخر إغلاق جلسة $sessionDate وليس سعراً لحظياً"
            }.onFailure { failures += "برنت: ${it.message.orEmpty()}" }

        // Exact provider schema; signed change24h includes valid negative losses.
        runCatching { getJson("https://lirascope.syria-cloud.sy/api/v1/crypto/latest?lang=ar") }
            .mapCatching { root ->
                check(root.optBoolean("ok")) { "LiraScope crypto response not ok" }
                val rows = root.optJSONArray("data") ?: JSONArray()
                var accepted = 0
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val symbol = row.optString("symbol").takeIf { it.isNotBlank() } ?: continue
                    val price = row.optDouble("priceUSD", Double.NaN)
                    val stamp = row.optString("timestamp")
                    if (!price.isFinite() || price <= 0.0 || !isFreshTimestamp(stamp, CRYPTO_MAX_AGE_HOURS)) continue
                    val change = signedNumber(row, "change24h")
                    quotesCommodities += EconQuote(symbol, "$" + format(price),
                        change?.let { String.format(Locale.US, "%+.2f%%", it) } ?: "—",
                        change == null || change >= 0.0, emptyList())
                    timestamps += stamp
                    accepted++
                }
                check(accepted > 0) { "No valid timestamped crypto quotes in data[]" }
                connectedSources += "LiraScope Crypto"
            }.onFailure { failures += "LiraScope Crypto: ${it.message.orEmpty()}" }

        val updated = timestamps.maxOrNull() ?: "—"
        val result = EconomyLiveSnapshot(
            syria = quotesSyria,
            forex = quotesForex,
            commodities = quotesCommodities,
            updated = updated,
            sourceLabel = connectedSources.joinToString(" · ").ifBlank { "لا توجد مصادر متاحة" },
            stale = false,
            status = if (failures.isEmpty()) "تم تحديث المصادر المتاحة" else failures.joinToString(" • "),
            history = history, historyHigh = historyHigh, historyLow = historyLow, calendar = calendar
        )
        if (quotesSyria.isNotEmpty() || quotesForex.isNotEmpty() || quotesCommodities.isNotEmpty()) {
            prefs.edit().putString(CACHE, encode(result)).putLong(CACHE_TIME, System.currentTimeMillis()).apply()
            return result
        }

        val cached = prefs.getString(CACHE, null)
        val age = System.currentTimeMillis() - prefs.getLong(CACHE_TIME, 0L)
        if (!cached.isNullOrBlank() && age in 1..MAX_CACHE_AGE_MS) {
            return decode(cached)?.copy(
                stale = true,
                status = "تعذر الاتصال بالمصادر؛ هذه آخر بيانات محفوظة. " + failures.joinToString(" • ")
            ) ?: emptySnapshot(failures)
        }
        return emptySnapshot(failures)
    }

    private fun appendSyrianRates(
        rows: JSONArray?,
        source: String,
        output: MutableList<EconQuote>,
        timestamps: MutableList<String>,
        failures: MutableList<String>,
        fallbackTimestamp: String
    ) {
        if (rows == null) return
        var accepted = 0
        var rejectedAsStale = 0
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val currency = row.optString("currency").takeIf { it.isNotBlank() } ?: continue
            val buy = row.optDouble("buy", Double.NaN)
            val sell = row.optDouble("sell", Double.NaN)
            val stamp = row.optString("timestampUtc").ifBlank { fallbackTimestamp }
            if (!buy.isFinite() || !sell.isFinite() || buy <= 0 || sell <= 0) continue
            if (!isFreshTimestamp(stamp, SYRIA_FX_MAX_AGE_HOURS)) {
                rejectedAsStale++
                continue
            }
            val oldBuy = buy * 100.0
            val oldSell = sell * 100.0
            output += EconQuote(
                "$source · $currency/SYP (جديدة)",
                "شراء ${format(buy)} | مبيع ${format(sell)}",
                "قديمة: ${format(oldBuy)} / ${format(oldSell)}",
                true,
                emptyList()
            )
            timestamps += stamp
            accepted++
        }
        if (rejectedAsStale > 0) failures += "$source: تم تجاهل $rejectedAsStale سعراً قديماً أو بلا توقيت موثوق"
        if (rows.length() > 0 && accepted == 0 && rejectedAsStale == 0) failures += "$source: لم توجد أسعار صالحة"
    }

    private fun getJsonArray(address: String): JSONArray {
        val body = getBody(address)
        return JSONArray(body)
    }

    private fun getJson(address: String): JSONObject = JSONObject(getBody(address))

    private fun getBody(address: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ROYALPlus-Economy/1.0")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            check(code in 200..299) { "HTTP $code" }
            return body
        } finally {
            connection.disconnect()
        }
    }

    private fun findPriceRows(root: JSONObject): List<JSONObject> {
        val found = mutableListOf<JSONObject>()
        fun walk(value: Any?) {
            when (value) {
                is JSONObject -> {
                    if (firstText(value, "symbol", "ticker", "code") != null &&
                        firstNumber(value, "priceUsd", "price", "usd", "currentPrice", "value") != null
                    ) found += value
                    val keys = value.keys()
                    while (keys.hasNext()) walk(value.opt(keys.next()))
                }
                is JSONArray -> for (i in 0 until value.length()) walk(value.opt(i))
            }
        }
        walk(root)
        return found.distinct()
    }

    private fun firstText(item: JSONObject, vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key ->
            item.optString(key).takeIf { it.isNotBlank() && it != "null" }
        }

    private fun firstNumber(item: JSONObject, vararg keys: String): Double? =
        keys.firstNotNullOfOrNull { key ->
            val value = item.optDouble(key, Double.NaN)
            value.takeIf { it.isFinite() && it > 0.0 }
        }

    private fun signedNumber(item: JSONObject, key: String): Double? {
        if (!item.has(key) || item.isNull(key)) return null
        return item.optDouble(key, Double.NaN).takeIf { it.isFinite() }
    }

    private fun parseIsoTimestamp(value: String): Date? {
        if (value.isBlank()) return null
        // SimpleDateFormat counts fractional digits as milliseconds; discard precision beyond ms.
        val normalized = value.replace(Regex("""(?<=\.\d{3})\d+(?=(?:Z|[+-]\d{2}:\d{2})$)"""), "")
        for (pattern in listOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd")) {
            val parsed = runCatching { SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(normalized) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun isFreshTimestamp(value: String, maxAgeHours: Int): Boolean {
        val date = parseIsoTimestamp(value) ?: return false
        val age = System.currentTimeMillis() - date.time
        return age >= -60L * 60L * 1000L && age <= maxAgeHours * 60L * 60L * 1000L
    }

    private fun format(value: Double): String = String.format(Locale.US, "%,.4f", value)

    private fun encode(data: EconomyLiveSnapshot): String {
        fun quotes(list: List<EconQuote>) = JSONArray().apply {
            list.forEach { q -> put(JSONObject().put("name", q.name).put("value", q.value).put("change", q.change).put("up", q.up)) }
        }
        return JSONObject()
            .put("syria", quotes(data.syria))
            .put("forex", quotes(data.forex))
            .put("commodities", quotes(data.commodities))
            .put("updated", data.updated)
            .put("source", data.sourceLabel)
            .put("status", data.status)
            .put("history", JSONArray(data.history))
            .put("historyHigh", data.historyHigh).put("historyLow", data.historyLow)
            // Never replay expired calendar events from the market-price cache.
            .put("calendar", JSONArray()).toString()
    }

    private fun decode(raw: String): EconomyLiveSnapshot? = runCatching {
        val root = JSONObject(raw)
        fun quotes(key: String): List<EconQuote> {
            val array = root.optJSONArray(key) ?: JSONArray()
            return (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                EconQuote(item.optString("name"), item.optString("value"), item.optString("change"), item.optBoolean("up"), emptyList())
            }
        }
        val h = root.optJSONArray("history") ?: JSONArray()
        val history = (0 until h.length()).mapNotNull { i -> h.optDouble(i, Double.NaN).takeIf { it.isFinite() && it > 0 }?.toFloat() }
        val c = root.optJSONArray("calendar") ?: JSONArray()
        val calendar = (0 until c.length()).mapNotNull { i ->
            val e = c.optJSONObject(i) ?: return@mapNotNull null
            val impact = e.optJSONArray("impact") ?: JSONArray()
            EconEvent(e.optString("time"), e.optString("region"), e.optString("title"),
                (0 until impact.length()).map { impact.optInt(it) }, e.optString("previous"), e.optString("forecast"))
        }
        EconomyLiveSnapshot(quotes("syria"), quotes("forex"), quotes("commodities"),
            root.optString("updated"), root.optString("source"), true, root.optString("status"),
            history, root.optString("historyHigh", "—"), root.optString("historyLow", "—"), calendar)
    }.getOrNull()

    private fun emptySnapshot(failures: List<String>) = EconomyLiveSnapshot(
        emptyList(), emptyList(), emptyList(), "—", "لا توجد بيانات مؤكدة",
        false, failures.joinToString(" • ").ifBlank { "لا تتوفر بيانات حالياً" },
        emptyList(), "—", "—", emptyList()
    )
}
