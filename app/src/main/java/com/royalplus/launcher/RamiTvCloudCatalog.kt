package com.royalplus.launcher

import com.rami.client.remote.RoyalRemoteServerEndpoint

import com.sinjartv.rstv.RSTVChannel
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

internal data class RamiTvCloudVideo(
    val url: String,
    val durationSeconds: Double,
    val type: String,
    val title: String
)

internal data class RamiTvCloudPlayback(
    val channelId: String,
    val videos: List<RamiTvCloudVideo>,
    val itemIndex: Int,
    val offsetSeconds: Double
)

/** Shared RAMI TV catalog client used by ROYAL+; media itself is never proxied. */
internal object RamiTvCloudCatalog {
    private const val DEFAULT_WORKER_BASE = "https://ramitv.taimd359.workers.dev"
    private val workerBase: String
        get() = RoyalRemoteServerEndpoint.catalogWorkerUrl
            .takeIf { it.startsWith("https://", ignoreCase = true) }
            ?.trimEnd('/')
            ?: DEFAULT_WORKER_BASE
    private const val MAX_RESPONSE_CHARS = 1_000_000

    fun loadChannels(): List<RSTVChannel> {
        val root = requestJson("$workerBase/api/channels")
        require(root.optBoolean("success")) { "RAMI TV catalog request failed" }
        val channels = root.optJSONObject("channels") ?: JSONObject()

        return channels.keys().asSequence()
            .mapNotNull { id ->
                val item = channels.optJSONObject(id) ?: return@mapNotNull null
                if (item.optInt("videoCount", 0) <= 0) return@mapNotNull null
                val numericId = id.toIntOrNull() ?: return@mapNotNull null
                RSTVChannel(
                    name = "RAMİ TV $numericId",
                    tvgId = "rami-cloud-$numericId",
                    group = "RAMİ TV",
                    logoUrl = null,
                    streamUrl = "$workerBase/api/channel/$numericId",
                    sourceIds = setOf("rami-cloud-tv"),
                    sourceNames = setOf("RAMİ TV"),
                    sourceProviders = setOf("RAMİ TV")
                )
            }
            .sortedBy { it.tvgId?.removePrefix("rami-cloud-")?.toIntOrNull() ?: Int.MAX_VALUE }
            .toList()
    }

    fun loadPlayback(channelId: String): RamiTvCloudPlayback {
        require(channelId.matches(Regex("\\d{1,6}"))) { "Invalid RAMI TV channel ID" }
        val startedAtMs = System.currentTimeMillis()
        val root = requestJson("$workerBase/api/channel/$channelId")
        val receivedAtMs = System.currentTimeMillis()
        require(root.optBoolean("success")) { root.optString("error", "RAMI TV playback unavailable") }

        val array = root.optJSONArray("videos")
            ?: throw IllegalStateException("RAMI TV playlist is missing")
        require(array.length() in 1..500) { "RAMI TV playlist size is invalid" }

        val videos = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val mediaUrl = item.optString("url").trim()
                val duration = item.optDouble("duration", Double.NaN)
                val type = item.optString("type", "mp4").lowercase()
                val uri = runCatching { URI(mediaUrl) }.getOrNull()
                    ?: throw IllegalArgumentException("Invalid RAMI TV media URL")
                val host = uri.host?.lowercase().orEmpty()
                require(uri.scheme.equals("https", true) &&
                    (host == "archive.org" || host.endsWith(".archive.org")) &&
                    uri.userInfo == null) { "Unsupported RAMI TV media host" }
                require(duration.isFinite() && duration > 0.0) { "Invalid RAMI TV video duration" }
                require(type == "mp4" || type == "hls") { "Unsupported RAMI TV media type" }
                add(RamiTvCloudVideo(mediaUrl, duration, type, item.optString("title")))
            }
        }
        require(videos.isNotEmpty()) { "RAMI TV playlist is empty" }

        val index = root.optInt("itemIndex", -1)
        require(index in videos.indices) { "RAMI TV current item is invalid" }

        val networkDelaySeconds = ((receivedAtMs - startedAtMs).coerceAtLeast(0L) / 2.0) / 1000.0
        var adjustedIndex = index
        var adjustedOffset = root.optDouble("offsetSeconds", 0.0) + networkDelaySeconds
        var guard = 0
        while (adjustedOffset >= videos[adjustedIndex].durationSeconds && guard < videos.size) {
            adjustedOffset -= videos[adjustedIndex].durationSeconds
            adjustedIndex = (adjustedIndex + 1) % videos.size
            guard++
        }

        return RamiTvCloudPlayback(
            channelId = channelId,
            videos = videos,
            itemIndex = adjustedIndex,
            offsetSeconds = adjustedOffset.coerceAtLeast(0.0)
        )
    }

    private fun requestJson(address: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 12_000
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            require(body.length <= MAX_RESPONSE_CHARS) { "RAMI TV response is too large" }
            require(status in 200..299) { "RAMI TV Worker HTTP $status: $body" }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }
}
