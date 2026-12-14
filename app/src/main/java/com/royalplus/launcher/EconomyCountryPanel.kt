package com.royalplus.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Locale

private val CountryPanelText = Color(0xFFF2F7F7)
private val CountryPanelMuted = Color(0xFF9DB9BD)
private val CountryPanelCyan = Color(0xFF3EE6D2)
private val CountryPanelGold = Color(0xFFE2B45A)
private val CountryPanelBorder = Color(0x29FFFFFF)

@Composable
internal fun CountryEconomyPanel(language: String) {
    val isEnglish = language == "en"
    val isTurkish = language == "tr"
    fun label(ar: String, en: String, tr: String) = when {
        isEnglish -> en
        isTurkish -> tr
        else -> ar
    }
    fun countryName(option: EconomyCountryOption) = when {
        isEnglish -> option.english
        isTurkish -> option.turkish
        else -> option.arabic
    }
    fun indicatorName(item: EconomyCountryIndicator) = when {
        isEnglish -> item.english
        isTurkish -> item.turkish
        else -> item.arabic
    }
    fun indicatorUnit(item: EconomyCountryIndicator) = when {
        isEnglish -> item.unitEnglish
        isTurkish -> item.unitTurkish
        else -> item.unitArabic
    }

    var primaryCode by remember { mutableStateOf("SYR") }
    var compareCode by remember { mutableStateOf("TUR") }
    var selectedIndicator by remember { mutableStateOf(EconomyCountryRepository.indicators.first()) }
    var snapshot by remember { mutableStateOf<EconomyCountrySnapshot?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(primaryCode, compareCode, selectedIndicator.code) {
        loading = true
        error = null
        snapshot = null
        val selectedCodes = listOf(primaryCode, compareCode).distinct()
        val result = withContext(Dispatchers.IO) {
            runCatching { EconomyCountryRepository.load(selectedCodes, selectedIndicator) }
        }
        result.onSuccess { snapshot = it }
            .onFailure { error = it.message ?: "World Bank data unavailable" }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0x14FFFFFF), RoundedCornerShape(16.dp))
            .border(1.dp, CountryPanelBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                label("اقتصاد الدول", "Country economy", "Ülke ekonomisi"),
                color = CountryPanelText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = when {
                    loading -> label("جارٍ جلب البيانات…", "Loading data…", "Veriler yükleniyor…")
                    snapshot != null -> label("البنك الدولي · تحديث المصدر", "World Bank · source update", "Dünya Bankası · kaynak güncellemesi") + " ${snapshot?.sourceUpdated}"
                    else -> label("البيانات غير متاحة حالياً", "Data currently unavailable", "Veriler şu anda kullanılamıyor")
                },
                color = if (error != null) CountryPanelGold else CountryPanelMuted,
                fontSize = 10.sp
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label("الدولة", "Country", "Ülke"), color = CountryPanelMuted, fontSize = 11.sp)
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                EconomyCountryRepository.countries.forEach { option ->
                    CountryChoice(
                        text = countryName(option),
                        selected = primaryCode == option.code,
                        onClick = { primaryCode = option.code }
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label("مقارنة", "Compare", "Karşılaştır"), color = CountryPanelMuted, fontSize = 11.sp)
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                EconomyCountryRepository.countries.filter { it.code != primaryCode }.forEach { option ->
                    CountryChoice(
                        text = countryName(option),
                        selected = compareCode == option.code,
                        onClick = { compareCode = option.code }
                    )
                }
            }
        }

        Row(Modifier.horizontalScroll(rememberScrollState())) {
            EconomyCountryRepository.indicators.forEach { item ->
                CountryChoice(
                    text = indicatorName(item),
                    selected = selectedIndicator.code == item.code,
                    onClick = { selectedIndicator = item }
                )
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().height(96.dp)
                .background(Color(0x12000000), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            val current = snapshot
            if (current == null) {
                Text(
                    text = error ?: label("جارٍ تحميل السلسلة التاريخية…", "Loading historical series…", "Geçmiş veri serisi yükleniyor…"),
                    color = if (error != null) CountryPanelGold else CountryPanelMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                CountryHistoryChart(
                    series = current.series,
                    relativeTrend = selectedIndicator.relativeTrend,
                    modifier = Modifier.fillMaxWidth().height(86.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            snapshot?.series?.forEachIndexed { index, series ->
                val color = if (index == 0) CountryPanelCyan else CountryPanelGold
                val latest = series.latest
                val shownValue = latest?.value?.let { value ->
                    NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = 2 }.format(value)
                } ?: "—"
                Text(
                    text = "${countryName(EconomyCountryRepository.countries.first { it.code == series.countryCode })}: $shownValue ${indicatorUnit(selectedIndicator)} · ${latest?.year ?: "—"}",
                    color = color,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Text(
                text = if (selectedIndicator.relativeTrend)
                    label("الاتجاه النسبي · البداية = 100", "Indexed trend · start = 100", "Göreli eğilim · başlangıç = 100")
                else "${EconomyCountryRepository.START_YEAR}–${EconomyCountryRepository.END_YEAR}",
                color = CountryPanelMuted,
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun CountryChoice(text: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (selected) CountryPanelCyan else CountryPanelMuted
        ),
        modifier = Modifier.padding(horizontal = 1.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun CountryHistoryChart(
    series: List<EconomyCountrySeries>,
    relativeTrend: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val left = 8.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val top = 7.dp.toPx()
        val bottom = size.height - 7.dp.toPx()
        val grid = Color.White.copy(alpha = 0.10f)
        for (index in 0..3) {
            val y = top + (bottom - top) * index / 3f
            drawLine(grid, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
        }
        val prepared = series.map { item ->
            val raw = item.points.sortedBy { it.year }
            val values = if (relativeTrend && raw.isNotEmpty() && raw.first().value != 0.0) {
                val base = raw.first().value
                raw.map { it.year to (it.value / base * 100.0) }
            } else raw.map { it.year to it.value }
            values
        }.filter { it.size >= 2 }
        val allValues = prepared.flatten().map { it.second }
        if (allValues.isEmpty()) return@Canvas
        var minValue = allValues.minOrNull() ?: 0.0
        var maxValue = allValues.maxOrNull() ?: 1.0
        if (maxValue - minValue < 0.000001) {
            minValue -= 1.0
            maxValue += 1.0
        }
        val minYear = prepared.flatten().minOf { it.first }
        val maxYear = prepared.flatten().maxOf { it.first }.coerceAtLeast(minYear + 1)
        val colors = listOf(CountryPanelCyan, CountryPanelGold)
        prepared.forEachIndexed { index, values ->
            val path = Path()
            values.forEachIndexed { pointIndex, point ->
                val x = left + (right - left) * (point.first - minYear).toFloat() / (maxYear - minYear).toFloat()
                val y = bottom - (bottom - top) * ((point.second - minValue) / (maxValue - minValue)).toFloat()
                if (pointIndex == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, colors[index % colors.size], style = Stroke(width = 2.5.dp.toPx()))
        }
    }
}
