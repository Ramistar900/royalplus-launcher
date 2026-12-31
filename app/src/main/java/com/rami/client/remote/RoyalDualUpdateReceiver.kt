package com.rami.client.remote

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class DualUpdateInfo(
    val hasUpdate: Boolean = false,
    val updateMode: String = "BOTH",
    val version: String = "",
    val notes: String = "",
    val apkUrl: String = "",
    val otaUrl: String = "",
    val isMandatory: Boolean = false
)

object RoyalDualUpdateReceiver {
    private const val SUPABASE_URL = "https://duvxxskgdmgrtaleedqu.supabase.co"
    private const val SUPABASE_ANON_KEY = "sb_publishable_L-BfALjb0TkdTlyLTWbFIg_aez3fjQd"

    suspend fun checkForDualUpdate(appId: String, currentVersion: String): DualUpdateInfo =
        withContext(Dispatchers.IO) {
            try {
                val encodedId = java.net.URLEncoder.encode(appId, "UTF-8")
                val url = URL("$SUPABASE_URL/rest/v1/app_remote_config?app_id=eq.$encodedId&select=*")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("apikey", SUPABASE_ANON_KEY)
                    setRequestProperty("Authorization", "Bearer $SUPABASE_ANON_KEY")
                    connectTimeout = 6000
                    readTimeout = 6000
                }
                if (conn.responseCode == 200) {
                    val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                    if (arr.length() > 0) {
                        val obj = arr.getJSONObject(0)
                        val latestVersion = obj.optString("latest_version", currentVersion)
                        val minimumVersion = obj.optString("min_required_version", latestVersion)
                        val mode = obj.optString("update_mode", "BOTH").uppercase()
                        val apkUrl = obj.optString("download_url", "")
                        val otaUrl = obj.optString("ota_bundle_url", "")
                        val mandatory = obj.optBoolean("force_update", false) &&
                            isVersionNewer(currentVersion, minimumVersion)
                        val updateAvailable = isVersionNewer(currentVersion, latestVersion) || mandatory
                        val hasApk = apkUrl.startsWith("https://")
                        val hasOta = otaUrl.isBlank() || otaUrl.startsWith("https://")
                        val effectiveMode = when (mode) {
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
                        if (updateAvailable && effectiveMode.isNotBlank()) {
                            return@withContext DualUpdateInfo(
                                hasUpdate = true,
                                updateMode = effectiveMode,
                                version = latestVersion,
                                notes = obj.optString("update_notes", "يتوفر تحديث جديد للتطبيق."),
                                apkUrl = apkUrl,
                                otaUrl = otaUrl,
                                isMandatory = mandatory
                            )
                        }
                    }
                }
            } catch (_: Exception) {
            }
            DualUpdateInfo(hasUpdate = false)
        }

    suspend fun applyOtaUpdateNow(context: Context, otaUrl: String, newVersion: String): Boolean =
        withContext(Dispatchers.IO) {
            if (otaUrl.isBlank()) {
                return@withContext RoyalSharedAppConfigStore.refresh(context)
            }
            if (!otaUrl.startsWith("https://", ignoreCase = true)) return@withContext false
            try {
                val conn = (URL(otaUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    useCaches = false
                }
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext false
                    val content = conn.inputStream.bufferedReader().use { it.readText() }
                    if (content.length > 1_000_000) return@withContext false
                    if (!RoyalSharedAppConfigStore.applyPayload(context, content)) return@withContext false
                    context.getSharedPreferences("royal_ota_store", Context.MODE_PRIVATE).edit()
                        .putString("ota_payload_json", content)
                        .putString("applied_ota_version", newVersion)
                        .apply()
                    true
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                false
            }
        }

    fun getSavedOtaPayload(context: Context): String? =
        context.getSharedPreferences("royal_ota_store", Context.MODE_PRIVATE)
            .getString("ota_payload_json", null)

    fun downloadAndInstallApk(context: Context, apkUrl: String, version: String) {
        if (!apkUrl.startsWith("https://", ignoreCase = true)) return
        val parsedUri = runCatching { Uri.parse(apkUrl) }.getOrNull() ?: return
        if (parsedUri.host.isNullOrBlank()) return

        val safeVersion = version.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40)
        val fileName = "update-$safeVersion.apk"
        val downloadDirectory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return
        val destination = File(downloadDirectory, fileName)
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(parsedUri).apply {
            setTitle("تحميل التحديث $version")
            setDescription("يتم تنزيل تحديث التطبيق بأمان")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            setAllowedOverMetered(true)
            setAllowedOverRoaming(false)
        }

        var downloadId = -1L
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != downloadId) return
                runCatching { context.unregisterReceiver(this) }
                val query = DownloadManager.Query().setFilterById(downloadId)
                val downloadSucceeded = manager.query(query)?.use { cursor ->
                    if (!cursor.moveToFirst()) {
                        false
                    } else {
                        val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                        statusIndex >= 0 && cursor.getInt(statusIndex) == DownloadManager.STATUS_SUCCESSFUL
                    }
                } ?: false
                if (!downloadSucceeded || !destination.isFile || destination.length() <= 0L) return
                val contentUri = runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destination)
                }.getOrNull() ?: return
                val install = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(install) }
            }
        }

        try {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            downloadId = manager.enqueue(request)
        } catch (_: Exception) {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    private fun isVersionNewer(current: String, remote: String): Boolean {
        val cParts = current.replace("v", "", true).split(".").mapNotNull { it.toIntOrNull() }
        val rParts = remote.replace("v", "", true).split(".").mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(cParts.size, rParts.size)) {
            val c = cParts.getOrElse(i) { 0 }
            val r = rParts.getOrElse(i) { 0 }
            if (c < r) return true
            if (c > r) return false
        }
        return false
    }
}

@Composable
fun RoyalDualUpdateDialog(
    updateInfo: DualUpdateInfo,
    onDismiss: () -> Unit,
    onOtaAppliedSuccess: () -> Unit
) {
    if (!updateInfo.hasUpdate) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isOtaLoading by remember { mutableStateOf(false) }
    val gold = Color(0xFFE5B94C)
    val neonCyan = Color(0xFF00E5FF)
    val cardBg = Color(0xFF131720)
    val darkBg = Color(0xFF0A0C10)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Dialog(
            onDismissRequest = { if (!updateInfo.isMandatory) onDismiss() },
            properties = DialogProperties(
                dismissOnBackPress = !updateInfo.isMandatory,
                dismissOnClickOutside = !updateInfo.isMandatory
            )
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cardBg,
                border = BorderStroke(1.dp, gold.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "يتوفر تحديث جديد (${updateInfo.version})",
                        color = gold, fontSize = 18.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = updateInfo.notes, color = Color(0xFFCBD5E1),
                        fontSize = 13.sp, lineHeight = 20.sp
                    )
                    if (updateInfo.updateMode == "OTA" || updateInfo.updateMode == "BOTH") {
                        Button(
                            onClick = {
                                isOtaLoading = true
                                scope.launch {
                                    val ok = RoyalDualUpdateReceiver.applyOtaUpdateNow(
                                        context, updateInfo.otaUrl, updateInfo.version
                                    )
                                    isOtaLoading = false
                                    if (ok) {
                                        onOtaAppliedSuccess()
                                        onDismiss()
                                    }
                                }
                            },
                            enabled = !isOtaLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = neonCyan),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, tint = darkBg)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isOtaLoading) "جاري التحديث الهوائي..." else "تحديث هوائي فوري (بدون إعادة تثبيت)",
                                color = darkBg, fontWeight = FontWeight.Bold, fontSize = 13.sp
                            )
                        }
                    }
                    if (updateInfo.updateMode == "APK_DOWNLOAD" || updateInfo.updateMode == "BOTH") {
                        Button(
                            onClick = {
                                RoyalDualUpdateReceiver.downloadAndInstallApk(
                                    context, updateInfo.apkUrl, updateInfo.version
                                )
                                if (!updateInfo.isMandatory) onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = gold),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null, tint = darkBg)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "تحميل وتثبيت التحديث الكامل (APK)",
                                color = darkBg, fontWeight = FontWeight.Bold, fontSize = 13.sp
                            )
                        }
                    }
                    if (!updateInfo.isMandatory) {
                        TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                            Text("تذكيري لاحقاً", color = Color(0xFF94A3B8))
                        }
                    }
                }
            }
        }
    }
}
