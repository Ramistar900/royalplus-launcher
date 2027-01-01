package com.rami.client.remote

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object RoyalRemoteServerEndpoint {
    @Volatile
    var overrideBaseUrl: String = ""
        private set
    @Volatile var backupStreamUrl: String = ""
        private set
    @Volatile var catalogWorkerUrl: String = ""
        private set

    fun update(url: String) {
        overrideBaseUrl = url.takeIf { it.startsWith("https://", ignoreCase = true) }.orEmpty()
    }

    fun updateSharedEndpoints(config: RoyalSharedAppConfig) {
        backupStreamUrl = config.backupStreamUrl
        catalogWorkerUrl = config.catalogWorkerUrl
    }
}

data class RemoteControlState(
    val isLoading: Boolean = true,
    val isMaintenance: Boolean = false,
    val maintenanceMessage: String = "",
    val isForceUpdateRequired: Boolean = false,
    val latestVersion: String = "1.0.0",
    val primaryServerUrl: String = "",
    val downloadApkUrl: String = "",
    val dualUpdateInfo: DualUpdateInfo? = null
)

object RoyalClientRemoteGuard {
    private const val SUPABASE_URL = "https://duvxxskgdmgrtaleedqu.supabase.co"
    // Public publishable key only. Never ship service_role / secret keys in an Android client.
    private const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_L-BfALjb0TkdTlyLTWbFIg_aez3fjQd"

    suspend fun checkAppStatus(appId: String, currentAppVersion: String): RemoteControlState =
        withContext(Dispatchers.IO) {
            try {
                val encodedAppId = URLEncoder.encode(appId, "UTF-8")
                val endpoint = URL(
                    "$SUPABASE_URL/rest/v1/app_remote_config" +
                        "?app_id=eq.$encodedAppId" +
                        "&select=maintenance_mode,maintenance_message,force_update," +
                        "min_required_version,latest_version,primary_server_url,download_url,enabled," +
                        "update_mode,ota_bundle_url,update_notes"
                )
                val connection = endpoint.openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "GET"
                    connection.setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
                    connection.setRequestProperty("Authorization", "Bearer $SUPABASE_PUBLISHABLE_KEY")
                    connection.setRequestProperty("Accept", "application/json")
                    connection.connectTimeout = 5_000
                    connection.readTimeout = 5_000
                    connection.useCaches = false

                    if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                        return@withContext RemoteControlState(isLoading = false)
                    }

                    val rows = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                    if (rows.length() == 0) return@withContext RemoteControlState(isLoading = false)

                    val row = rows.getJSONObject(0)
                    val enabled = row.optBoolean("enabled", true)
                    val maintenance = row.optBoolean("maintenance_mode", false) || !enabled
                    val message = row.optString("maintenance_message").takeIf { it.isNotBlank() }
                        ?: if (!enabled) "تم إيقاف الخدمة مؤقتاً من لوحة المطور."
                        else "نعمل حالياً على تحسين الخدمة، سنعود قريباً."
                    val requiredVersion = row.optString("min_required_version", "1.0.0")
                    val latestVersion = row.optString("latest_version", requiredVersion)
                    val downloadUrl = row.optString("download_url", "")
                    val otaUrl = row.optString("ota_bundle_url", "")
                    val requestedMode = row.optString("update_mode", "BOTH").uppercase()
                    val isBelowMinimum = isVersionOlder(currentAppVersion, requiredVersion)
                    val mandatory = row.optBoolean("force_update", false) && isBelowMinimum
                    val versionAvailable = isVersionOlder(currentAppVersion, latestVersion)
                    val hasApk = downloadUrl.startsWith("https://", ignoreCase = true)
                    val hasOta = otaUrl.isNotBlank() && otaUrl.startsWith("https://", ignoreCase = true)
                    val effectiveMode = when (requestedMode) {
                        "OTA" -> if (hasOta) "OTA" else ""
                        "APK_DOWNLOAD" -> if (hasApk) "APK_DOWNLOAD" else ""
                        "BOTH" -> when {
                            hasApk && hasOta -> "BOTH"
                            hasApk -> "APK_DOWNLOAD"
                            hasOta -> "OTA"
                            else -> ""
                        }
                        else -> ""
                    }
                    val updateInfo = if ((versionAvailable || mandatory) && effectiveMode.isNotBlank()) {
                        DualUpdateInfo(
                            hasUpdate = true,
                            updateMode = effectiveMode,
                            version = latestVersion,
                            notes = row.optString("update_notes", "يتوفر تحديث جديد للتطبيق."),
                            apkUrl = downloadUrl.takeIf { hasApk }.orEmpty(),
                            otaUrl = otaUrl.takeIf { hasOta }.orEmpty(),
                            isMandatory = mandatory
                        )
                    } else null

                    return@withContext RemoteControlState(
                        isLoading = false,
                        isMaintenance = maintenance,
                        maintenanceMessage = message,
                        isForceUpdateRequired = mandatory && updateInfo != null,
                        latestVersion = latestVersion,
                        primaryServerUrl = row.optString("primary_server_url", "")
                            .takeIf { it.startsWith("https://", ignoreCase = true) }.orEmpty(),
                        downloadApkUrl = downloadUrl.takeIf { hasApk }.orEmpty(),
                        dualUpdateInfo = updateInfo
                    )
                } finally {
                    connection.disconnect()
                }
            } catch (_: Exception) {
                // A temporary network/API outage must not lock every installed client out.
                RemoteControlState(isLoading = false)
            }
        }

    private fun isVersionOlder(current: String, required: String): Boolean {
        val currentParts = Regex("\\d+").findAll(current).mapNotNull { it.value.toIntOrNull() }.toList()
        val requiredParts = Regex("\\d+").findAll(required).mapNotNull { it.value.toIntOrNull() }.toList()
        if (currentParts.isEmpty() || requiredParts.isEmpty()) return false
        val length = maxOf(currentParts.size, requiredParts.size)
        for (index in 0 until length) {
            val installed = currentParts.getOrElse(index) { 0 }
            val minimum = requiredParts.getOrElse(index) { 0 }
            if (installed < minimum) return true
            if (installed > minimum) return false
        }
        return false
    }
}

@Composable
fun RoyalAppGatekeeper(
    appId: String,
    currentVersion: String,
    onServerUrlUpdated: (String) -> Unit = { RoyalRemoteServerEndpoint.update(it) },
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sharedConfig by RoyalSharedAppConfigStore.config.collectAsState()
    var state by remember(appId) { mutableStateOf(RemoteControlState()) }

    LaunchedEffect(appId, currentVersion) {
        RoyalSharedAppConfigStore.loadSaved(context)
        val sharedRefresh = launch { RoyalSharedAppConfigStore.refresh(context) }
        val result = RoyalClientRemoteGuard.checkAppStatus(appId, currentVersion)
        sharedRefresh.join()
        state = result
        RoyalRemoteServerEndpoint.updateSharedEndpoints(RoyalSharedAppConfigStore.config.value)
        if (result.primaryServerUrl.isNotBlank()) {
            onServerUrlUpdated(result.primaryServerUrl)
        } else {
            val sharedPrimary = RoyalSharedAppConfigStore.config.value.primaryApiUrl
            onServerUrlUpdated(sharedPrimary)
        }

        while (true) {
            delay(15 * 60 * 1000L)
            RoyalSharedAppConfigStore.refresh(context)
            RoyalRemoteServerEndpoint.updateSharedEndpoints(RoyalSharedAppConfigStore.config.value)
            val refreshedState = RoyalClientRemoteGuard.checkAppStatus(appId, currentVersion)
            state = refreshedState
            if (refreshedState.primaryServerUrl.isNotBlank()) {
                onServerUrlUpdated(refreshedState.primaryServerUrl)
            } else {
                val sharedPrimary = RoyalSharedAppConfigStore.config.value.primaryApiUrl
                onServerUrlUpdated(sharedPrimary)
            }
        }
    }

    val accent = remember(sharedConfig.primaryGold) {
        runCatching { Color(android.graphics.Color.parseColor(sharedConfig.primaryGold)) }
            .getOrDefault(Color(0xFFE5B94C))
    }
    val background = remember(sharedConfig.backgroundDark) {
        runCatching { Color(android.graphics.Color.parseColor(sharedConfig.backgroundDark)) }
            .getOrDefault(Color(0xFF0A0C10))
    }
    LaunchedEffect(sharedConfig, state.primaryServerUrl) {
        RoyalRemoteServerEndpoint.updateSharedEndpoints(sharedConfig)
        if (state.primaryServerUrl.isBlank()) {
            onServerUrlUpdated(sharedConfig.primaryApiUrl)
        }
    }

    val bannerAccent = remember(sharedConfig.announcementAccent) {
        runCatching { Color(android.graphics.Color.parseColor(sharedConfig.announcementAccent)) }
            .getOrDefault(accent)
    }

    when {
        state.isLoading -> Box(
            modifier = Modifier.fillMaxSize().background(background),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = accent)
                Spacer(Modifier.height(14.dp))
                Text("جارٍ التحقق من حالة التطبيق...", color = accent, fontSize = 13.sp)
            }
        }
        state.isMaintenance -> RoyalBlockingOverlayScreen(
            isMaintenance = true,
            title = "الخدمة متوقفة مؤقتاً",
            message = state.maintenanceMessage,
            actionText = null,
            actionUrl = ""
        )
        appId == "royaltv" && !sharedConfig.featureFlags.getOrDefault("enable_live_tv", true) ->
            RoyalBlockingOverlayScreen(
                isMaintenance = true,
                title = "البث المباشر متوقف",
                message = "تم إيقاف ميزة البث المباشر مركزياً من لوحة المطور.",
                actionText = null,
                actionUrl = ""
            )
        else -> MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.copy(
                primary = accent,
                background = background,
                surface = background
            )
        ) {
            Box(modifier = Modifier.fillMaxSize().background(background)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (sharedConfig.announcementEnabled && sharedConfig.announcementText.isNotBlank()) {
                        Surface(
                            color = bannerAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, bannerAccent.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = sharedConfig.announcementText,
                                color = bannerAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                    content()
                }
                state.dualUpdateInfo?.let { updateInfo ->
                    RoyalDualUpdateDialog(
                        updateInfo = updateInfo,
                        onDismiss = { state = state.copy(dualUpdateInfo = null, isForceUpdateRequired = false) },
                        onOtaAppliedSuccess = {
                            state = state.copy(dualUpdateInfo = null, isForceUpdateRequired = false)
                            scope.launch { RoyalSharedAppConfigStore.refresh(context) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RoyalBlockingOverlayScreen(
    isMaintenance: Boolean,
    title: String,
    message: String,
    actionText: String?,
    actionUrl: String
) {
    val context = LocalContext.current
    val gold = Color(0xFFE5B94C)
    val darkBg = Color(0xFF0A0C10)
    val cardBg = Color(0xFF131720)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().background(darkBg).padding(24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = cardBg,
                border = BorderStroke(1.dp, gold.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(64.dp).clip(CircleShape)
                            .background(gold.copy(alpha = 0.15f))
                    ) {
                        Icon(
                            imageVector = if (isMaintenance) Icons.Rounded.Build else Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = gold,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(title, color = gold, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(message, color = Color(0xFFCBD5E1), fontSize = 14.sp,
                        lineHeight = 22.sp, textAlign = TextAlign.Center)
                    if (actionText != null && actionUrl.startsWith("https://", ignoreCase = true)) {
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(actionUrl))) }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = gold),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(actionText, color = darkBg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}
