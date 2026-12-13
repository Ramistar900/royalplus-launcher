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
    val status: String
)

internal object EconomyLiveRepository {
    private const val PREFS = "royal_economy_live"
    private const val CACHE = "snapshot"
    private const val CACHE_TIME = "saved_at"
    private const val MAX_CACHE_AGE_MS = 7L * 24L * 60L * 60L * 1000L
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

        runCatching { getJson("https://lirascope.syria-cloud.sy/api/v1/rates/latest?lang=ar") }
            .onSuccess { root ->
                appendSyrianRates(root.optJSONArray("cbsRates"), "المركزي", quotesSyria, timestamps)
                appendSyrianRates(root.optJSONArray("marketRates"), "السوق", quotesSyria, timestamps)
                if (quotesSyria.isEmpty()) failures += "LiraScope: لم تُفهم بنية أسعار الصرف"
                else connectedSources += "LiraScope"
            }.onFailure { failures += "LiraScope FX: ${it.message.orEmpty()}" }

        runCatching {
            getJsonArray("https://api.frankfurter.dev/v2/rates?base=USD&quotes=EUR,GBP,SAR,TRY,EGP,AED,JPY,CHF")
        }.onSuccess { rows ->
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val quote = row.optString("quote").takeIf { it.isNotBlank() } ?: continue
                val rate = row.optDouble("rate", Double.NaN)
                if (!rate.isFinite() || rate <= 0.0) continue
                quotesForex += EconQuote("USD/$quote", format(rate), "مرجعي", true, emptyList())
                row.optString("date").takeIf { it.isNotBlank() }?.let(timestamps::add)
            }
            if (quotesForex.isEmpty()) failures += "Frankfurter: لا توجد أسعار مفهومة"
            else connectedSources += "Frankfurter"
        }.onFailure { failures += "Frankfurter: ${it.message.orEmpty()}" }

        // Frankfurter includes precious metals as XAU/XAG units; request USD per troy ounce.
        for ((symbol, label) in listOf("XAU" to "الذهب (أونصة)", "XAG" to "الفضة (أونصة)")) {
            runCatching { getJson("https://api.frankfurter.dev/v2/rate/$symbol/USD") }
                .onSuccess { row ->
                    val price = row.optDouble("rate", Double.NaN)
                    if (price.isFinite() && price > 0.0) {
                        quotesCommodities += EconQuote(label, "$" + format(price), "مرجعي", true, emptyList())
                        connectedSources += "Frankfurter"
                        row.optString("date").takeIf { it.isNotBlank() }?.let(timestamps::add)
                    }
                }.onFailure { failures += "$symbol: ${it.message.orEmpty()}" }
        }

        runCatching { getJson("https://ukoilwatch.com/api/v1/brent") }
            .onSuccess { row ->
                val price = row.optDouble("priceUsd", Double.NaN)
                if (price.isFinite() && price > 0.0) {
                    val staleReason = row.optString("staleReason")
                    val quoteType = row.optString("quoteType")
                    val label = if (quoteType == "settled" || staleReason.isNotBlank()) "برنت (آخر إغلاق)" else "برنت"
                    val change = row.optDouble("changePct", Double.NaN)
                    val changeLabel = if (change.isFinite()) String.format(Locale.US, "%+.2f%%", change) else "—"
                    quotesCommodities += EconQuote(label, "$" + format(price), changeLabel, !change.isFinite() || change >= 0, emptyList())
                    connectedSources += "UKOilWatch"
                    row.optString("observedAt").takeIf { it.isNotBlank() }?.let(timestamps::add)
                    if (staleReason.isNotBlank()) failures += "برنت: السعر آخر إغلاق وليس سعراً لحظياً"
                } else failures += "برنت: لم يصل سعر صالح"
            }.onFailure { failures += "برنت: ${it.message.orEmpty()}" }

        // Crypto endpoint is intentionally parsed only when it returns recognizable price fields.
        runCatching { getJson("https://lirascope.syria-cloud.sy/api/v1/crypto/latest?lang=ar") }
            .onSuccess { root ->
                val crypto = findPriceRows(root)
                crypto.forEach { item ->
                    val symbol = firstText(item, "symbol", "ticker", "code", "currency", "name") ?: return@forEach
                    val price = firstNumber(item, "priceUsd", "price", "usd", "currentPrice", "value") ?: return@forEach
                    if (price > 0.0) {
                        val change = firstNumber(item, "change24h", "changePct", "changePercent", "priceChangePercent")
                        quotesCommodities += EconQuote(symbol, "$" + format(price), change?.let { String.format(Locale.US, "%+.2f%%", it) } ?: "—", change == null || change >= 0, emptyList())
                        connectedSources += "LiraScope"
                    }
                }
                if (crypto.isEmpty()) failures += "LiraScope Crypto: لم تُعرف بنية الأسعار؛ لم تُعرض بيانات تخمينية"
            }.onFailure { failures += "LiraScope Crypto: ${it.message.orEmpty()}" }

        val updated = timestamps.maxOrNull() ?: "—"
        val result = EconomyLiveSnapshot(
            syria = quotesSyria,
            forex = quotesForex,
            commodities = quotesCommodities,
            updated = updated,
            sourceLabel = connectedSources.joinToString(" · ").ifBlank { "لا توجد مصادر متاحة" },
            stale = false,
            status = if (failures.isEmpty()) "تم تحديث المصادر المتاحة" else failures.joinToString(" • ")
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
        timestamps: MutableList<String>
    ) {
        if (rows == null) return
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val currency = row.optString("currency").takeIf { it.isNotBlank() } ?: continue
            val buy = row.optDouble("buy", Double.NaN)
            val sell = row.optDouble("sell", Double.NaN)
            if (!buy.isFinite() || !sell.isFinite() || buy <= 0 || sell <= 0) continue
            val oldBuy = buy * 100.0
            val oldSell = sell * 100.0
            output += EconQuote(
                "$source · $currency/SYP (جديدة)",
                "شراء ${format(buy)} | مبيع ${format(sell)}",
                "قديمة: ${format(oldBuy)} / ${format(oldSell)}",
                true,
                emptyList()
            )
            row.optString("timestampUtc").takeIf { it.isNotBlank() }?.let(timestamps::add)
        }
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
            .toString()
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
        EconomyLiveSnapshot(quotes("syria"), quotes("forex"), quotes("commodities"),
            root.optString("updated"), root.optString("source"), true, root.optString("status"))
    }.getOrNull()

    private fun emptySnapshot(failures: List<String>) = EconomyLiveSnapshot(
        emptyList(), emptyList(), emptyList(), "—", "لا توجد بيانات مؤكدة",
        false, failures.joinToString(" • ").ifBlank { "لا تتوفر بيانات حالياً" }
    )
}
