package com.royalplus.launcher

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal object RemoteAppIconSync {
    private const val PROJECT_ID = "royalplus"
    private const val APP_LABEL = "ROYAL+ LAUNCHER"
    private const val SHORTCUT_ID = "royalplus-remote-home-icon"
    private const val BASE_URL = "https://ymujjcdsdclptbpgckll.supabase.co"
    private const val PUBLISHABLE_KEY = "sb_publishable_rltTQCQ_SlGkj_eRecMVaQ_gu-Sw_bW"
    private const val PREFS = "remote_app_icon_sync"
    private const val VERSION_KEY = "applied_version"
    private const val LAST_PIN_REQUEST_KEY = "last_pin_request_ms"
    private const val PIN_REQUEST_RETRY_MS = 24 * 60 * 60 * 1000L
    private const val MAX_IMAGE_BYTES = 2_000_000
    @Volatile private var foregroundCheckRunning = false

    fun initialize(application: Application) {
        schedule(application)
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                if (activity.packageName == application.packageName) onForeground(activity)
            }
            override fun onActivityCreated(activity: Activity, state: android.os.Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: android.os.Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    private fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val periodic = PeriodicWorkRequestBuilder<RemoteAppIconSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "royalplus-remote-icon-periodic",
            ExistingPeriodicWorkPolicy.KEEP,
            periodic
        )
        val once = OneTimeWorkRequestBuilder<RemoteAppIconSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "royalplus-remote-icon-launch-check",
            ExistingWorkPolicy.KEEP,
            once
        )
    }

    private fun onForeground(context: Context) {
        synchronized(this) {
            if (foregroundCheckRunning) return
            foregroundCheckRunning = true
        }
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            try {
                val pinned = runCatching {
                    ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED).any { it.id == SHORTCUT_ID }
                }.getOrDefault(false)
                if (pinned) {
                    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putLong(LAST_PIN_REQUEST_KEY, System.currentTimeMillis()).apply()
                    syncIfPinned(context)
                    return@launch
                }
                val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                if (System.currentTimeMillis() - preferences.getLong(LAST_PIN_REQUEST_KEY, 0L) < PIN_REQUEST_RETRY_MS) return@launch
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return@launch
                if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return@launch

                val downloaded = runCatching { downloadLatestIcon() }.getOrNull() ?: return@launch
                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return@launch
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
                    .setShortLabel(APP_LABEL)
                    .setLongLabel(APP_LABEL)
                    .setIcon(IconCompat.createWithBitmap(downloaded.second))
                    .setIntent(launchIntent)
                    .build()
                val accepted = ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
                if (accepted) {
                    preferences.edit()
                        .putLong(LAST_PIN_REQUEST_KEY, System.currentTimeMillis())
                        .putString(VERSION_KEY, downloaded.first)
                        .apply()
                }
            } finally {
                synchronized(this@RemoteAppIconSync) { foregroundCheckRunning = false }
            }
        }
    }

    suspend fun syncIfPinned(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!runCatching {
            ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED).any { it.id == SHORTCUT_ID }
        }.getOrDefault(false)) return@withContext true

        val downloaded = runCatching { downloadLatestIcon() }.getOrElse { return@withContext false }
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (preferences.getString(VERSION_KEY, null) == downloaded.first) return@withContext true

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return@withContext false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
            .setShortLabel(APP_LABEL)
            .setLongLabel(APP_LABEL)
            .setIcon(IconCompat.createWithBitmap(downloaded.second))
            .setIntent(launchIntent)
            .build()
        val updated = runCatching {
            ShortcutManagerCompat.updateShortcuts(context, listOf(shortcut))
        }.getOrDefault(false)
        if (updated) preferences.edit().putString(VERSION_KEY, downloaded.first).apply()
        updated
    }

    private suspend fun downloadLatestIcon(): Pair<String, Bitmap> = withContext(Dispatchers.IO) {
        val feedUrl = URL(BASE_URL + "/functions/v1/rami-icon-feed?project_id=" + PROJECT_ID)
        val feed = (feedUrl.openConnection() as HttpURLConnection).run {
            try {
                connectTimeout = 10000
                readTimeout = 15000
                requestMethod = "GET"
                setRequestProperty("apikey", PUBLISHABLE_KEY)
                setRequestProperty("Accept", "application/json")
                val status = responseCode
                val body = (if (status in 200..299) inputStream else errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val reason = runCatching { JSONObject(body).optString("error") }.getOrNull()
                    throw IllegalStateException(reason?.takeIf { it.isNotBlank() } ?: "Icon feed HTTP $status")
                }
                JSONObject(body)
            } finally {
                disconnect()
            }
        }
        val version = feed.optString("version").takeIf { it.isNotBlank() && it != "null" }
            ?: throw IllegalStateException("Icon version is missing.")
        val expectedHash = feed.optString("sha256").lowercase()
        val imageUrl = feed.optString("image_url")
        val uri = Uri.parse(imageUrl)
        if (uri.scheme != "https" || uri.host != "ymujjcdsdclptbpgckll.supabase.co") {
            throw IllegalStateException("Untrusted icon URL.")
        }
        val bytes = (URL(imageUrl).openConnection() as HttpURLConnection).run {
            try {
                connectTimeout = 10000
                readTimeout = 20000
                requestMethod = "GET"
                val status = responseCode
                if (status !in 200..299) throw IllegalStateException("Icon download HTTP $status")
                inputStream.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_IMAGE_BYTES) throw IllegalStateException("Icon image is too large.")
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            } finally {
                disconnect()
            }
        }
        val actualHash = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        if (!actualHash.equals(expectedHash, ignoreCase = true)) {
            throw IllegalStateException("Icon integrity check failed.")
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("Invalid icon image.")
        version to bitmap
    }
}

class RemoteAppIconSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        return if (RemoteAppIconSync.syncIfPinned(applicationContext)) Result.success() else Result.retry()
    }
}
