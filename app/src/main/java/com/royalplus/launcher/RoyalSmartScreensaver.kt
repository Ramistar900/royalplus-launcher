package com.royalplus.launcher

import com.royal.adaptive.LocalRoyalAdaptiveProfile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun RoyalSmartScreensaver(
    timeText: String,
    dateText: String,
    weather: WeatherUiState,
    language: String,
    selectedWallpaper: String,
    onDismiss: () -> Unit,
    motionEnabled: Boolean = true,
    oceanAnimationEnabled: Boolean = true,
    syriaFlagAnimationEnabled: Boolean = true,
    fireAnimationEnabled: Boolean = true,
    fireCrackleSoundEnabled: Boolean = true,
    clockStyle: String = "digital",
    digitStyle: String = "western",
    clockPosition: String = "center",
    customText: String = "",
    nextAlarmText: String = "",
    deviceMediaUri: String = "",
    deviceMediaIsVideo: Boolean = false,
    notifications: List<RoyalScreensaverNotification> = emptyList(),
    timerEndMs: Long = 0L
) {
    val adaptiveProfile = LocalRoyalAdaptiveProfile.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timerEndMs) {
        while (timerEndMs > 0L) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val screensaverArtworkSize = (minOf(adaptiveProfile.windowWidthDp, adaptiveProfile.windowHeightDp) * 0.56f).coerceIn(220.dp, 420.dp)
    val isEnglish = language == "en"
    val isTurkish = language == "tr"
    val headline = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ"
    val localizedWeatherDescription = when (weather.weatherCode) {
        0 -> if (isEnglish) "Clear sky" else if (isTurkish) "Açık hava" else "سماء صافية"
        1 -> if (isEnglish) "Mainly clear" else if (isTurkish) "Az bulutlu" else "صحو غالباً"
        2 -> if (isEnglish) "Partly cloudy" else if (isTurkish) "Parçalı bulutlu" else "غائم جزئياً"
        3 -> if (isEnglish) "Overcast" else if (isTurkish) "Kapalı" else "غائم كلياً"
        45, 48 -> if (isEnglish) "Fog" else if (isTurkish) "Sis" else "ضباب"
        in 51..57 -> if (isEnglish) "Drizzle" else if (isTurkish) "Çisenti" else "رذاذ"
        in 61..67, in 80..82 -> if (isEnglish) "Rain" else if (isTurkish) "Yağmur" else "مطر"
        in 71..77, 85, 86 -> if (isEnglish) "Snow" else if (isTurkish) "Kar" else "ثلج"
        in 95..99 -> if (isEnglish) "Thunderstorm" else if (isTurkish) "Gök gürültülü fırtına" else "عاصفة رعدية"
        else -> weather.description
    }
    val hint = when {
        isEnglish -> "Press any button to return"
        isTurkish -> "Dönmek için herhangi bir tuşa basın"
        else -> "اضغط أي زر للعودة"
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF030509))
            .clickable(onClick = onDismiss)
            .onPreviewKeyEvent { onDismiss(); true }
            .focusable()
            .focusTarget(),
        contentAlignment = when (clockPosition) {
            "top" -> Alignment.TopCenter
            "bottom" -> Alignment.BottomCenter
            else -> Alignment.Center
        }
    ) {
        if (selectedWallpaper == "device" && deviceMediaUri.isNotBlank()) {
            RoyalDeviceBackground(uriString = deviceMediaUri, isVideo = deviceMediaIsVideo, modifier = Modifier.fillMaxSize())
        } else if (selectedWallpaper == "fire" && fireAnimationEnabled) {
            RoyalFireplaceBackground(modifier = Modifier.fillMaxSize())
        } else {
            RoyalMotionImage(
                image = rememberRoyalBitmapPainter(when (selectedWallpaper) {
                    "fire" -> R.drawable.royal_live_fire_4k
                    "forest" -> R.drawable.royal_wallpaper_forest_04
                    "green" -> R.drawable.royal_wallpaper_grreen_07
                    "lake" -> R.drawable.royal_wallpaper_lake_03
                    "mountains" -> R.drawable.royal_wallpaper_mountains_02
                    "nature" -> R.drawable.royal_wallpaper_nature_01
                    "sunset" -> R.drawable.royal_wallpaper_sunset_05
                    "waterfall" -> R.drawable.royal_wallpaper_waterfall_06
                    "city_night" -> R.drawable.royal_city_night
                    "space" -> R.drawable.royal_space
                    "rami_golden_nature" -> R.drawable.royal_rami_golden_nature
                    "mountain_nature" -> R.drawable.royal_mountain_nature
                    "blue_gold_magic" -> R.drawable.royal_blue_gold_magic
                    "ocean" -> R.drawable.royal_ocean_4k
                    "syria" -> R.drawable.royal_syria_flag_4k
                    else -> R.drawable.royal_smart_screensaver
                }, maxEdgePx = 4096),
                modifier = Modifier.fillMaxSize(),
                motionEnabled = motionEnabled && selectedWallpaper != "fire"
            )
        }
        if (selectedWallpaper == "ocean" && oceanAnimationEnabled) {
            RoyalOceanOverlay(modifier = Modifier.fillMaxSize())
        }
        if (selectedWallpaper == "syria" && syriaFlagAnimationEnabled) {
            RoyalFlagOverlay(modifier = Modifier.fillMaxSize())
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x44030509), Color(0x2210131B), Color(0x6605070B))))
        )
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(screensaverArtworkSize)
                .clip(RoundedCornerShape(50))
                .border(1.dp, RoyalColors.Gold.copy(alpha = 0.10f), RoundedCornerShape(50))
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(
                horizontal = adaptiveProfile.pageHorizontalPadding,
                vertical = if (clockPosition == "center") 0.dp else 56.dp
            )
        ) {
            Box(
                modifier = Modifier
                    .size(width = 78.dp, height = 3.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, RoyalColors.Gold, Color.Transparent)))
            )
            Spacer(Modifier.height(22.dp))
            Text(
                "ROYAL+",
                color = RoyalColors.Gold,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 7.sp
            )
            Spacer(Modifier.height(18.dp))
            val shownTime = if (digitStyle == "arabic") toArabicIndicDigits(timeText) else timeText
            when (clockStyle) {
                "analog" -> {
                    RoyalAnalogClock(timeText = timeText, size = screensaverArtworkSize * 0.45f)
                    Spacer(Modifier.height(14.dp))
                    Text(dateText, color = Color(0xFFD5B878), fontSize = 19.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1)
                }
                "date" -> {
                    Text(dateText, color = Color(0xFFFFF5DE), fontSize = if (adaptiveProfile.isPhone) 34.sp else 44.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2)
                    Spacer(Modifier.height(6.dp))
                    Text(shownTime, color = Color(0xFFD5B878), fontSize = 26.sp, fontWeight = FontWeight.Light, letterSpacing = 2.sp, textAlign = TextAlign.Center, maxLines = 1)
                }
                else -> {
                    Text(
                        shownTime,
                        color = Color(0xFFFFF5DE),
                        fontSize = if (adaptiveProfile.isPhone) 58.sp else if (adaptiveProfile.isTelevision) 96.sp else 76.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = 2.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        dateText,
                        color = Color(0xFFD5B878),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
            if (customText.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(customText, color = Color(0xFFFFE8B0), fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2)
            }
            if (nextAlarmText.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color(0xFFD5B878), modifier = Modifier.size(royalAdaptiveIconSize(15.dp)))
                    Text(nextAlarmText, color = Color(0xFFD5B878), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
            if (timerEndMs > 0L) {
                val remainingMs = timerEndMs - nowMs
                val timerLabel = if (remainingMs <= 0L) {
                    when (language) { "en" -> "Time's up"; "tr" -> "Süre doldu"; else -> "انتهى الوقت" }
                } else {
                    royalFormatCountdown(remainingMs, digitStyle)
                }
                Spacer(Modifier.height(10.dp))
                Text(timerLabel, color = Color(0xFFFFE8B0), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            if (notifications.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF111720).copy(alpha = 0.85f))
                        .border(1.dp, RoyalColors.Gold.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    notifications.forEach { item ->
                        Text(item.appLabel, color = RoyalColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(item.title, color = Color(0xFFFFF5DE), fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            Box(
                modifier = Modifier
                    .size(width = 180.dp, height = 1.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, RoyalColors.Gold.copy(alpha = 0.6f), Color.Transparent)))
            )
            Spacer(Modifier.height(24.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF111720).copy(alpha = 0.92f))
                    .border(1.dp, RoyalColors.Gold.copy(alpha = 0.24f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 22.dp, vertical = 13.dp)
            ) {
                RoyalClassicWeatherIcon(
                    weatherCode = weather.weatherCode,
                    description = weather.description,
                    apparentTemperatureC = weather.apparentTemperatureC,
                    windSpeedKmh = weather.windSpeedKmh,
                    hour = timeText.substringBefore(":").toIntOrNull(),
                    modifier = Modifier.size(royalAdaptiveIconSize(27.dp)),
                    contentDescription = localizedWeatherDescription
                )
                Spacer(Modifier.size(12.dp))
                Column {
                    Text(
                        weather.city.ifBlank { if (isEnglish) "Weather" else if (isTurkish) "Hava durumu" else "الطقس" },
                        color = Color(0xFFFFE8B0),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        localizedWeatherDescription.ifBlank { if (isEnglish) "Weather unavailable" else if (isTurkish) "Hava durumu kullanılamıyor" else "الطقس غير متاح" },
                        color = Color(0xFFD6D9E0),
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(34.dp))
            Text(
                headline,
                color = RoyalColors.Gold,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                lineHeight = 34.sp,
                maxLines = 2
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(royalAdaptiveIconSize(15.dp)))
                Text(hint, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
            }
        }
    }
}

internal fun toArabicIndicDigits(value: String): String = buildString(value.length) {
    value.forEach { ch -> append(if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch) }
}

@Composable
private fun RoyalAnalogClock(timeText: String, size: Dp) {
    val numbers = Regex("\\d+").findAll(timeText).map { it.value.toInt() }.toList()
    val hour = (numbers.getOrNull(0) ?: 0) % 12
    val minute = numbers.getOrNull(1) ?: 0
    Canvas(modifier = Modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val radius = this.size.minDimension / 2f
        drawCircle(color = Color(0xFFD5B878).copy(alpha = 0.55f), radius = radius, center = center, style = Stroke(width = 2.dp.toPx()))
        val hourAngle = Math.toRadians((hour + minute / 60.0) * 30.0 - 90.0)
        val minuteAngle = Math.toRadians(minute * 6.0 - 90.0)
        drawLine(
            color = Color(0xFFFFF5DE), start = center, strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round,
            end = Offset(center.x + (cos(hourAngle) * radius * 0.5).toFloat(), center.y + (sin(hourAngle) * radius * 0.5).toFloat())
        )
        drawLine(
            color = Color(0xFFD5B878), start = center, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round,
            end = Offset(center.x + (cos(minuteAngle) * radius * 0.8).toFloat(), center.y + (sin(minuteAngle) * radius * 0.8).toFloat())
        )
    }
}

@Composable
internal fun RoyalScreensaverChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) RoyalColors.Gold.copy(alpha = 0.2f) else RoyalColors.Surface)
            .border(1.dp, if (selected) RoyalColors.Gold else RoyalColors.Gold.copy(alpha = 0.25f), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) RoyalColors.Gold else RoyalColors.Pearl, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

internal fun royalNextAlarmText(context: android.content.Context, language: String, digitStyle: String): String {
    val alarm = context.getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock ?: return ""
    val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH).format(java.util.Date(alarm.triggerTime))
    val shown = if (digitStyle == "arabic") toArabicIndicDigits(time) else time
    return when (language) {
        "en" -> "Next alarm $shown"
        "tr" -> "Sonraki alarm $shown"
        else -> "المنبه القادم $shown"
    }
}

internal fun royalNotificationListenerEnabled(context: android.content.Context): Boolean {
    val enabled = android.provider.Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    return enabled.split(":").any { it.substringBefore("/") == context.packageName }
}

internal fun royalFormatCountdown(remainingMs: Long, digitStyle: String): String {
    val totalSeconds = (remainingMs + 999L) / 1000L
    val text = "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
    return if (digitStyle == "arabic") toArabicIndicDigits(text) else text
}
