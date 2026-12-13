package com.royalplus.launcher

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private data class EconomyQuote(
    val symbol: String,
    val label: String,
    val value: Double,
    val unit: String,
    val source: String,
    val updatedAt: String
)

private data class EconomySnapshot(
    val syrianMarket: List<EconomyQuote> = emptyList(),
    val syrianOfficial: List<EconomyQuote> = emptyList(),
    val globalFx: List<EconomyQuote> = emptyList(),
    val gold: List<EconomyQuote> = emptyList(),
    val crypto: List<EconomyQuote> = emptyList(),
    val fetchedAt: String = "",
    val warnings: List<String> = emptyList()
)

private object EconomyRepository {
    private const val LIRA_BASE = "https://lirascope.syria-cloud.sy/api/v1"
    private const val FRANKFURTER_BASE = "https://api.frankfurter.dev/v2"
    private const val CACHE_NAME = "royal_economy_cache"
    private const val CACHE_KEY = "snapshot_json"
    private const val CACHE_TIME = "snapshot_time"
    private const val CACHE_TTL_MS = 15 * 60 * 1000L

    suspend fun load(context: Context, force: Boolean): EconomySnapshot = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(CACHE_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(CACHE_TIME, 0L) < CACHE_TTL_MS) {
            prefs.getString(CACHE_KEY, null)?.let { cached ->
                runCatching { decode(JSONObject(cached)) }.getOrNull()?.let { return@withContext it }
            }
        }

        val warnings = mutableListOf<String>()
        val market = mutableListOf<EconomyQuote>()
        val official = mutableListOf<EconomyQuote>()
        val fx = mutableListOf<EconomyQuote>()
        val gold = mutableListOf<EconomyQuote>()
        val crypto = mutableListOf<EconomyQuote>()

        runCatching {
            val root = getJson("$LIRA_BASE/rates/latest?currencies=USD,EUR,GBP,TRY,SAR,AED,EGP,KWD,JOD,IQD,QAR,CHF,JPY,CNY&lang=ar")
            appendSyrianRates(root.optJSONArray("marketRates"), "السوق السورية", market)
            appendSyrianRates(root.optJSONArray("cbsRates"), "مصرف سوريا المركزي", official)
            if (market.isEmpty()) warnings += "لم تصل أسعار السوق السورية من المصدر."
            if (official.isEmpty()) warnings += "لم تصل الأسعار الرسمية السورية من المصدر."
        }.onFailure { warnings += "تعذر جلب أسعار الليرة السورية: ${it.message ?: "خطأ اتصال"}" }

        runCatching {
            val rows = getJsonArray("$FRANKFURTER_BASE/rates?base=USD&quotes=EUR,GBP,TRY,SAR,AED,EGP,CHF,JPY,CNY")
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val code = row.optString("quote")
                val value = row.optDouble("rate", Double.NaN)
                if (code.isNotBlank() && value.isFinite() && value > 0) {
                    fx += EconomyQuote(code, currencyName(code), value, code + " لكل USD", "Frankfurter – سعر مرجعي", row.optString("date", ""))
                }
            }
            if (fx.isEmpty()) warnings += "لم تصل أسعار العملات العالمية المرجعية."
        }.onFailure { warnings += "تعذر جلب أسعار العملات العالمية: ${it.message ?: "خطأ اتصال"}" }

        runCatching {
            val root = getJson("$LIRA_BASE/gold/latest?lang=ar")
            val rows = root.optJSONArray("data")
            if (rows != null) {
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val type = row.optString("type")
                    val price = row.optDouble("priceUSD", Double.NaN)
                    if (type.isNotBlank() && price.isFinite() && price > 0) {
                        gold += EconomyQuote(type, "ذهب $type", price, "دولار/غرام", "LiraScope", row.optString("timestamp"))
                    }
                }
            }
            root.optJSONObject("ounce")?.let { ounce ->
                val price = ounce.optDouble("priceUSD", Double.NaN)
                if (price.isFinite() && price > 0) gold += EconomyQuote("XAU", "أونصة الذهب", price, "دولار/أونصة", "LiraScope", ounce.optString("timestamp"))
            }
            if (gold.isEmpty()) warnings += "أسعار الذهب غير متاحة حالياً."
            val usdSypNew = market.firstOrNull { it.symbol == "USD" }?.value
            if (usdSypNew != null) {
                val localGold = gold.toList().map { quote ->
                    EconomyQuote(
                        quote.symbol + "_SYP_NEW", quote.label + " بالليرة الجديدة",
                        quote.value * usdSypNew, "ل.س جديدة", "حساب من سعر الذهب USD × سعر سوق USD/SYP", quote.updatedAt
                    )
                }
                gold += localGold
                gold += localGold.map { quote ->
                    quote.copy(
                        symbol = quote.symbol + "_OLD",
                        label = quote.label.replace("بالليرة الجديدة", "بالليرة القديمة"),
                        value = quote.value * 100.0,
                        unit = "ل.س قديمة"
                    )
                }
            } else {
                warnings += "تعذر حساب الذهب بالليرة السورية لعدم توفر سعر سوق الدولار."
            }
        }.onFailure { warnings += "تعذر جلب الذهب: ${it.message ?: "خطأ اتصال"}" }

        runCatching {
            val root = getJson("$LIRA_BASE/crypto/latest?lang=ar")
            val rows = root.optJSONObject("data")?.optJSONArray("data") ?: root.optJSONArray("data")
            if (rows != null) {
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val symbol = row.optString("symbol")
                    val price = row.optDouble("priceUSD", Double.NaN)
                    if (symbol.isNotBlank() && price.isFinite() && price > 0) {
                        crypto += EconomyQuote(symbol, row.optString("name", symbol), price, "USD", "LiraScope", row.optString("timestamp"))
                    }
                }
            }
            if (crypto.isEmpty()) warnings += "أسعار العملات الرقمية غير متاحة حالياً."
        }.onFailure { warnings += "تعذر جلب العملات الرقمية: ${it.message ?: "خطأ اتصال"}" }

        val hasFreshData = market.isNotEmpty() || official.isNotEmpty() || fx.isNotEmpty() || gold.isNotEmpty() || crypto.isNotEmpty()
        if (!hasFreshData) {
            val stale = prefs.getString(CACHE_KEY, null)?.let { cached ->
                runCatching { decode(JSONObject(cached)) }.getOrNull()
            }
            if (stale != null) {
                return@withContext stale.copy(warnings = stale.warnings + warnings + "تعذر التحديث؛ المعروض آخر بيانات محفوظة وقد تكون قديمة.")
            }
        }
        val snapshot = EconomySnapshot(market, official, fx, gold, crypto, utcNow(), warnings)
        if (hasFreshData) {
            prefs.edit().putString(CACHE_KEY, encode(snapshot).toString()).putLong(CACHE_TIME, now).apply()
        }
        snapshot
    }

    private fun getJsonArray(address: String): org.json.JSONArray {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ROYALPlus-Economy/1.0 (Android)")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (status !in 200..299) error("HTTP $status")
            return org.json.JSONArray(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun getJson(address: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ROYALPlus-Economy/1.0 (Android)")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (status !in 200..299) error("HTTP $status")
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun appendSyrianRates(rows: org.json.JSONArray?, source: String, output: MutableList<EconomyQuote>) {
        if (rows == null) return
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val code = row.optString("currency")
            val sell = row.optDouble("sell", Double.NaN)
            if (code.isNotBlank() && sell.isFinite() && sell > 0) {
                val timestamp = row.optString("timestampUtc")
                output += EconomyQuote(code, currencyName(code), sell, "ل.س جديدة لكل وحدة", source, timestamp)
                output += EconomyQuote(code + "_OLD", currencyName(code) + " (الليرة القديمة)", sell * 100.0, "ل.س قديمة لكل وحدة", source, timestamp)
            }
        }
    }

    private fun encode(snapshot: EconomySnapshot) = JSONObject().apply {
        put("fetchedAt", snapshot.fetchedAt)
        put("market", quotesJson(snapshot.syrianMarket))
        put("official", quotesJson(snapshot.syrianOfficial))
        put("fx", quotesJson(snapshot.globalFx))
        put("gold", quotesJson(snapshot.gold))
        put("crypto", quotesJson(snapshot.crypto))
        put("warnings", org.json.JSONArray(snapshot.warnings))
    }

    private fun quotesJson(quotes: List<EconomyQuote>) = org.json.JSONArray().apply {
        quotes.forEach { q -> put(JSONObject().apply {
            put("symbol", q.symbol); put("label", q.label); put("value", q.value)
            put("unit", q.unit); put("source", q.source); put("updatedAt", q.updatedAt)
        }) }
    }

    private fun decode(root: JSONObject) = EconomySnapshot(
        quotesFrom(root.optJSONArray("market")), quotesFrom(root.optJSONArray("official")),
        quotesFrom(root.optJSONArray("fx")), quotesFrom(root.optJSONArray("gold")),
        quotesFrom(root.optJSONArray("crypto")), root.optString("fetchedAt"),
        root.optJSONArray("warnings")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
    )

    private fun quotesFrom(array: org.json.JSONArray?) = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val value = o.optDouble("value", Double.NaN)
            if (value.isFinite()) add(EconomyQuote(o.optString("symbol"), o.optString("label"), value,
                o.optString("unit"), o.optString("source"), o.optString("updatedAt")))
        }
    }

    private fun currencyName(code: String) = when (code) {
        "USD" -> "الدولار الأمريكي"; "EUR" -> "اليورو"; "GBP" -> "الجنيه الإسترليني"
        "TRY" -> "الليرة التركية"; "SAR" -> "الريال السعودي"; "AED" -> "الدرهم الإماراتي"
        "EGP" -> "الجنيه المصري"; "KWD" -> "الدينار الكويتي"; "JOD" -> "الدينار الأردني"
        "IQD" -> "الدينار العراقي"; "QAR" -> "الريال القطري"; "CHF" -> "الفرنك السويسري"
        "JPY" -> "الين الياباني"; "CNY" -> "اليوان الصيني"; else -> code
    }

    private fun utcNow() = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date())
}

@Composable
internal fun RoyalEconomyScreen(language: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf(EconomySnapshot()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh(force: Boolean) {
        if (loading) return
        loading = true
        error = null
        scope.launch {
            try {
                snapshot = EconomyRepository.load(context, force)
                if (snapshot.syrianMarket.isEmpty() && snapshot.globalFx.isEmpty() && snapshot.gold.isEmpty()) {
                    error = "لم نتمكن من تحميل البيانات. تحقق من الإنترنت ثم أعد المحاولة."
                }
            } catch (failure: Exception) {
                error = failure.message ?: "تعذر الاتصال بمصادر البيانات."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { refresh(false) }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF080D12)).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("الاقتصاد والأسواق", color = Color(0xFFD4AF37), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("أسعار مرجعية وسوقية مع توضيح المصدر", color = Color(0xFFB9C3CC), fontSize = 12.sp)
            }
            TextButton(onClick = onBack) { Text("رجوع", color = Color(0xFFD4AF37)) }
            TextButton(onClick = { refresh(true) }, enabled = !loading) { Text("تحديث", color = Color(0xFF50C878)) }
        }
        if (loading && snapshot.fetchedAt.isBlank()) {
            CircularProgressIndicator(color = Color(0xFFD4AF37), modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        if (error != null) Text(error!!, color = Color(0xFFFF8080), fontSize = 13.sp)
        if (snapshot.fetchedAt.isNotBlank()) Text("آخر جلب: ${snapshot.fetchedAt}", color = Color(0xFF9BA8B4), fontSize = 11.sp)

        QuoteSection("الليرة السورية — سعر السوق الموازي", snapshot.syrianMarket)
        QuoteSection("الليرة السورية — السعر الرسمي", snapshot.syrianOfficial)
        QuoteSection("العملات العالمية — سعر مرجعي مقابل الدولار", snapshot.globalFx)
        QuoteSection("الذهب والمعادن المتاحة", snapshot.gold)
        QuoteSection("العملات الرقمية", snapshot.crypto)

        if (snapshot.warnings.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().background(Color(0xFF251F12), RoundedCornerShape(12.dp)).padding(12.dp)) {
                Text("تنبيهات المصادر", color = Color(0xFFD4AF37), fontWeight = FontWeight.Bold)
                snapshot.warnings.forEach { Text("• $it", color = Color(0xFFE8DDBF), fontSize = 11.sp) }
            }
        }
        QuoteSection("النفط والطاقة", emptyList(), emptyMessage = "لم نعتمد بعد مصدراً مجانياً موثوقاً يسمح بعرض الأسعار داخل التطبيق دون مفتاح أو قيود ترخيص. لن نعرض أسعاراً تجريبية أو ثابتة.")
        Text("الليرة السورية المعروضة من LiraScope هي الليرة الجديدة؛ 1 ليرة جديدة = 100 ليرة قديمة. أسعار Frankfurter مرجعية وليست أسعار صرافة لحظية.", color = Color(0xFF9BA8B4), fontSize = 11.sp)
    }
}

@Composable
private fun QuoteSection(title: String, quotes: List<EconomyQuote>, emptyMessage: String = "لا توجد بيانات متاحة حالياً.") {
    Column(
        Modifier.fillMaxWidth().background(Color(0xFF101D24), RoundedCornerShape(14.dp))
            .border(1.dp, Color(0xFFB18A32).copy(alpha = 0.45f), RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = Color(0xFFD4AF37), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (quotes.isEmpty()) Text(emptyMessage, color = Color(0xFFB9C3CC), fontSize = 12.sp)
        quotes.forEach { quote ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${quote.label} (${quote.symbol})", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("${quote.source} • ${quote.updatedAt}", color = Color(0xFF9BA8B4), fontSize = 9.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(String.format(Locale.US, "%,.4f", quote.value), color = Color(0xFF50C878), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(quote.unit, color = Color(0xFFB9C3CC), fontSize = 9.sp)
                }
            }
        }
    }
}
