package com.royalplus.launcher

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sinjartv.rstv.LocalLibraryStore
import com.sinjartv.rstv.M3uPlaylistParser
import com.sinjartv.rstv.RemotePlaylistDownloader
import com.sinjartv.rstv.RemoteSourceSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Serializes foreground and background playlist refreshes in the same app process. */
internal object SinjarIptvSyncCoordinator {
    val mutex = Mutex()
}

/**
 * Refreshes every enabled autoSync source in the shared Sinjar catalog.
 * Valid snapshots are saved locally; the screen reads them without an APK update.
 */
internal class SinjarAutomaticIptvSyncWorker(
    context: Context,
    parameters: WorkerParameters
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = SinjarIptvSyncCoordinator.mutex.withLock {
        try {
            val context = applicationContext
            val catalog = withContext(Dispatchers.IO) {
                SinjarRemoteCatalog.loadOrCached(context)
            }
            val sources = catalog.sources.filter { it.autoSync }
            if (sources.isEmpty()) return@withLock Result.retry()

            val preferences = context.getSharedPreferences(
                "sinjar_remote_iptv_sync",
                Context.MODE_PRIVATE
            )
            var failures = 0
            var refreshed = 0

            for (definition in sources) {
                val source = definition.source
                val now = System.currentTimeMillis()
                val lastRefresh = preferences.getLong("last_refresh_${source.id}", 0L)
                if (now - lastRefresh < definition.refreshIntervalMinutes * 60_000L) {
                    continue
                }

                val succeeded = runCatching {
                    val content = withContext(Dispatchers.IO) {
                        RemotePlaylistDownloader.download(source)
                    }
                    val parsed = withContext(Dispatchers.Default) {
                        M3uPlaylistParser.parse(content)
                    }
                    require(parsed.isValidPlaylist && parsed.channels.isNotEmpty()) {
                        "Remote source returned an invalid or empty M3U playlist"
                    }
                    val snapshot = RemoteSourceSnapshot(
                        id = source.id,
                        name = source.name,
                        provider = source.provider,
                        attribution = source.attribution,
                        content = content
                    )
                    withContext(Dispatchers.IO) {
                        LocalLibraryStore.saveRemoteSource(context, snapshot)
                    }
                    preferences.edit()
                        .putLong("last_refresh_${source.id}", System.currentTimeMillis())
                        .apply()
                }.isSuccess

                if (succeeded) refreshed++ else failures++
            }

            if (failures > 0) Result.retry() else Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

internal object SinjarAutomaticIptvSyncScheduler {
    private const val PERIODIC_WORK = "sinjar-automatic-iptv-sync-6h"
    private const val INITIAL_WORK = "sinjar-automatic-iptv-sync-initial"

    fun schedule(context: Context) {
        val appContext = context.applicationContext
        val manager = WorkManager.getInstance(appContext)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodic = PeriodicWorkRequestBuilder<SinjarAutomaticIptvSyncWorker>(
            6, TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        manager.enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            periodic
        )

        val initial = OneTimeWorkRequestBuilder<SinjarAutomaticIptvSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        manager.enqueueUniqueWork(
            INITIAL_WORK,
            ExistingWorkPolicy.KEEP,
            initial
        )
    }
}
