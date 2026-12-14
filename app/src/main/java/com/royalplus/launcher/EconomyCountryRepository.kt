package com.royalplus.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal data class EconomyCountryOption(
    val code: String,
    val arabic: String,
    val english: String,
    val turkish: String
)

internal data class EconomyCountryIndicator(
    val code: String,
    val arabic: String,
    val english: String,
    val turkish: String,
    val unitArabic: String,
    val unitEnglish: String,
    val unitTurkish: String,
    val relativeTrend: Boolean = false
)

internal data class EconomyCountryPoint(val year: Int, val value: Double)

internal data class EconomyCountrySeries(
    val countryCode: String,
    val countryName: String,
    val points: List<EconomyCountryPoint>
) {
    val latest: EconomyCountryPoint? get() = points.maxByOrNull { it.year }
}

internal data class EconomyCountrySnapshot(
    val indicatorName: String,
    val sourceUpdated: String,
    val series: List<EconomyCountrySeries>
)

internal object EconomyCountryRepository {
    const val START_YEAR = 2015
    const val END_YEAR = 2025

    val countries = listOf(
        EconomyCountryOption("SYR", "سوريا", "Syria", "Suriye"),
        EconomyCountryOption("TUR", "تركيا", "Türkiye", "Türkiye"),
        EconomyCountryOption("SAU", "السعودية", "Saudi Arabia", "Suudi Arabistan"),
        EconomyCountryOption("EGY", "مصر", "Egypt", "Mısır"),
        EconomyCountryOption("ARE", "الإمارات", "UAE", "BAE"),
        EconomyCountryOption("JOR", "الأردن", "Jordan", "Ürdün"),
        EconomyCountryOption("IRQ", "العراق", "Iraq", "Irak"),
        EconomyCountryOption("DEU", "ألمانيا", "Germany", "Almanya"),
        EconomyCountryOption("USA", "الولايات المتحدة", "United States", "ABD"),
        EconomyCountryOption("GBR", "بريطانيا", "United Kingdom", "Birleşik Krallık"),
        EconomyCountryOption("FRA", "فرنسا", "France", "Fransa"),
        EconomyCountryOption("CHN", "الصين", "China", "Çin"),
        EconomyCountryOption("IND", "الهند", "India", "Hindistan"),
        EconomyCountryOption("JPN", "اليابان", "Japan", "Japonya"),
        EconomyCountryOption("BRA", "البرازيل", "Brazil", "Brezilya"),
        EconomyCountryOption("CAN", "كندا", "Canada", "Kanada"),
        EconomyCountryOption("RUS", "روسيا", "Russia", "Rusya"),
        EconomyCountryOption("AUS", "أستراليا", "Australia", "Avustralya"),
        EconomyCountryOption("ESP", "إسبانيا", "Spain", "İspanya"),
        EconomyCountryOption("ITA", "إيطاليا", "Italy", "İtalya")
    )

    val indicators = listOf(
        EconomyCountryIndicator("NY.GDP.MKTP.KD.ZG", "النمو الاقتصادي", "GDP growth", "Ekonomik büyüme", "% سنوياً", "% annual", "% yıllık"),
        EconomyCountryIndicator("FP.CPI.TOTL.ZG", "التضخم", "Inflation", "Enflasyon", "% سنوياً", "% annual", "% yıllık"),
        EconomyCountryIndicator("SL.UEM.TOTL.ZS", "البطالة", "Unemployment", "İşsizlik", "% من القوى العاملة", "% of labor force", "İşgücünün %'si"),
        EconomyCountryIndicator("NY.GDP.MKTP.CD", "الناتج المحلي الإجمالي", "GDP (current US$)", "GSYH (cari ABD doları)", "دولار أمريكي", "US dollars", "ABD doları", relativeTrend = true),
        EconomyCountryIndicator("GC.DOD.TOTL.GD.ZS", "الدين الحكومي", "Government debt", "Kamu borcu", "% من الناتج المحلي", "% of GDP", "GSYH'nin %'si"),
        EconomyCountryIndicator("SP.POP.TOTL", "عدد السكان", "Population", "Nüfus", "نسمة", "people", "kişi", relativeTrend = true)
    )

    fun load(countryCodes: List<String>, indicator: EconomyCountryIndicator): EconomyCountrySnapshot {
        require(countryCodes.size in 1..2 && countryCodes.distinct().size == countryCodes.size)
        require(countryCodes.all { code -> countries.any { it.code == code } })
        val countriesPath = countryCodes.joinToString(";")
        val url = URL(
            "https://api.worldbank.org/v2/country/$countriesPath/indicator/${indicator.code}" +
                "?format=json&date=$START_YEAR:$END_YEAR&per_page=1000&source=2"
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ROYALPlus-Economy/1.0")
        }
        try {
            check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                "World Bank HTTP ${connection.responseCode}"
            }
            val payload = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val envelope = JSONArray(payload)
            check(envelope.length() >= 2) { "World Bank response envelope is incomplete" }
            val metadata = envelope.optJSONObject(0) ?: JSONObject()
            val rows = envelope.optJSONArray(1) ?: JSONArray()
            val pointsByCountry = countryCodes.associateWith { mutableListOf<EconomyCountryPoint>() }
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val country = row.optJSONObject("country") ?: continue
                val code = row.optString("countryiso3code").takeIf { it.isNotBlank() } ?: continue
                val year = row.optString("date").toIntOrNull() ?: continue
                val value = row.optDouble("value", Double.NaN)
                if (code !in pointsByCountry || !value.isFinite() || year !in START_YEAR..END_YEAR) continue
                pointsByCountry.getValue(code).add(EconomyCountryPoint(year, value))
            }
            val series = countryCodes.mapNotNull { code ->
                val points = pointsByCountry.getValue(code).distinctBy { it.year }.sortedBy { it.year }
                if (points.isEmpty()) null else EconomyCountrySeries(
                    code,
                    countries.first { it.code == code }.let { option ->
                        when {
                            option.code == "SYR" -> option.arabic
                            else -> option.arabic
                        }
                    },
                    points
                )
            }
            check(series.isNotEmpty()) { "World Bank returned no numeric observations for this selection" }
            return EconomyCountrySnapshot(
                indicatorName = indicator.code,
                sourceUpdated = metadata.optString("lastupdated").ifBlank { "—" },
                series = series
            )
        } finally {
            connection.disconnect()
        }
    }
}
