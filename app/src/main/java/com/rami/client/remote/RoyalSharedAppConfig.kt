package com.rami.client.remote

import android.content.Context
import android.graphics.Color as AndroidColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RoyalSharedAppConfig(
    val otaVersion: String = "",
    val releaseDate: String = "",
    val announcementEnabled: Boolean = false,
    val announcementText: String = "",
    val announcementAccent: String = "#E5B94C",
    val primaryApiUrl: String = "",
    val backupStreamUrl: String = "",
    val catalogWorkerUrl: String = "",
    val featureFlags: Map<String, Boolean> = emptyMap(),
    val primaryGold: String = "#E5B94C",
    val backgroundDark: String = "#0A0C10"
)

object RoyalSharedAppConfigStore {
    private const val SUPABASE_URL = "https://duvxxskgdmgrtaleedqu.supabase.co"
    private const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_L-BfALjb0TkdTlyLTWbFIg_aez3fjQd"
    private const val PREFS = "royal_shared_app_config"
    private const val CONFIG_KEY = "global_json"

    private val mutableConfig = MutableStateFlow(RoyalSharedAppConfig())
    val config = mutableConfig.asStateFlow()

    fun loadSaved(context: Context) {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(CONFIG_KEY, null) ?: return
        runCatching { parse(JSONObject(raw)) }.onSuccess { mutableConfig.value = it }
    }

    suspend fun refresh(context: Context): Boolean = withContext(Dispatchers.IO) {
        val endpoint = URL("$SUPABASE_URL/rest/v1/app_shared_config?config_key=eq.global&select=config")
        val connection = endpoint.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer $SUPABASE_PUBLISHABLE_KEY")
            connection.setRequestProperty("Accept", "application/json")
            connection.connectTimeout = 7_000
            connection.readTimeout = 7_000
            connection.useCaches = false
            if (connection.responseCode !in 200..299) return@withContext false
            val rows = org.json.JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
            if (rows.length() == 0) return@withContext false
            val json = rows.getJSONObject(0).optJSONObject("config") ?: return@withContext false
            val parsed = parse(json)
            mutableConfig.value = parsed
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(CONFIG_KEY, json.toString()).apply()
            true
        } catch (_: Exception) {
            false
        } finally {
            connection.disconnect()
        }
    }

    fun applyPayload(context: Context, rawJson: String): Boolean {
        return try {
            val json = JSONObject(rawJson)
            val parsed = parse(json)
            mutableConfig.value = parsed
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(CONFIG_KEY, json.toString()).apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isFeatureEnabled(feature: String): Boolean =
        mutableConfig.value.featureFlags[feature] ?: true

    private fun parse(json: JSONObject): RoyalSharedAppConfig {
        val banner = json.optJSONObject("announcement_banner") ?: JSONObject()
        val servers = json.optJSONObject("servers") ?: JSONObject()
        val flags = json.optJSONObject("feature_flags")
            ?: json.optJSONObject("features_flags")
            ?: JSONObject()
        val theme = json.optJSONObject("dynamic_theme") ?: JSONObject()
        val parsedFlags = buildMap {
            val keys = flags.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (!flags.isNull(key)) put(key, flags.optBoolean(key, true))
            }
        }
        fun safeUrl(value: String): String =
            value.takeIf { it.startsWith("https://", ignoreCase = true) && !it.contains("yourdomain", true) }.orEmpty()
        fun safeColor(value: String, fallback: String): String =
            value.takeIf { candidate ->
                candidate.matches(Regex("#[0-9A-Fa-f]{6}")) &&
                    runCatching { AndroidColor.parseColor(candidate) }.isSuccess
            } ?: fallback

        return RoyalSharedAppConfig(
            otaVersion = json.optString("ota_version", ""),
            releaseDate = json.optString("release_date", ""),
            announcementEnabled = banner.optBoolean("enabled", false),
            announcementText = banner.optString("text", "").take(500),
            announcementAccent = safeColor(banner.optString("accent_color", "#E5B94C"), "#E5B94C"),
            primaryApiUrl = safeUrl(servers.optString("primary_api_url", "")),
            backupStreamUrl = safeUrl(servers.optString("backup_stream_url", "")),
            catalogWorkerUrl = safeUrl(servers.optString("catalog_worker_url", "")),
            featureFlags = parsedFlags,
            primaryGold = safeColor(theme.optString("primary_gold", "#E5B94C"), "#E5B94C"),
            backgroundDark = safeColor(theme.optString("background_dark", "#0A0C10"), "#0A0C10")
        )
    }
}
