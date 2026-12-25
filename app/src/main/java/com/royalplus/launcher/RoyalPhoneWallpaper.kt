package com.royalplus.launcher

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.UUID

/**
 * A photo or video the person sent from their phone through the QR page.
 * The file is stored in the app's private storage and used for the home screen and the smart screensaver.
 */
internal object RoyalPhoneWallpaper {
    private const val PREFS = "royal_phone_wallpaper"
    private val _uri = MutableStateFlow("")
    val uri: StateFlow<String> = _uri.asStateFlow()
    private val _isVideo = MutableStateFlow(false)
    val isVideo: StateFlow<Boolean> = _isVideo.asStateFlow()
    private val _receivedCount = MutableStateFlow(0)
    val receivedCount: StateFlow<Int> = _receivedCount.asStateFlow()

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _uri.value = prefs.getString("uri", "") ?: ""
        _isVideo.value = prefs.getBoolean("video", false)
    }

    internal fun save(context: Context, bytes: ByteArray, isVideo: Boolean) {
        val extension = if (isVideo) "mp4" else "jpg"
        val file = File(context.filesDir, "royal_phone_wallpaper_${System.currentTimeMillis()}.$extension")
        file.writeBytes(bytes)
        // Remove older copies so storage does not grow with each upload.
        context.filesDir.listFiles { f -> f.name.startsWith("royal_phone_wallpaper_") && f != file }?.forEach { it.delete() }
        val uriString = Uri.fromFile(file).toString()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("uri", uriString)
            .putBoolean("video", isVideo)
            .apply()
        _uri.value = uriString
        _isVideo.value = isVideo
        _receivedCount.value = _receivedCount.value + 1
    }
}

/** Small HTTP server on the local network that serves the upload page and accepts one file per request. */
internal class RoyalPhoneWallpaperServer(
    private val context: Context,
    val token: String
) {
    private var serverSocket: ServerSocket? = null
    @Volatile private var running = false
    var port: Int = 0
        private set

    fun start(): Boolean {
        return try {
            val socket = ServerSocket(0)
            serverSocket = socket
            port = socket.localPort
            running = true
            Thread {
                while (running) {
                    try {
                        val client = socket.accept()
                        client.soTimeout = 15000
                        client.use { handle(it) }
                    } catch (_: Exception) {
                        // Socket closed or a bad request: keep serving until stopped.
                    }
                }
            }.apply { isDaemon = true; start() }
            true
        } catch (e: Exception) {
            Log.w("RoyalPhoneWallpaper", "Server failed to start", e)
            false
        }
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun handle(client: Socket) {
        val input = BufferedInputStream(client.getInputStream())
        val output = client.getOutputStream()
        val headerBytes = readUntil(input, "\r\n\r\n".toByteArray(), MAX_HEADER_BYTES) ?: return
        val headerText = String(headerBytes, Charsets.ISO_8859_1)
        val lines = headerText.split("\r\n")
        val requestLine = lines.firstOrNull()?.split(" ") ?: return
        if (requestLine.size < 2) return
        val method = requestLine[0]
        val target = requestLine[1]
        val path = target.substringBefore("?")
        val query = target.substringAfter("?", "")
        val queryToken = query.split("&").firstOrNull { it.startsWith("t=") }?.removePrefix("t=")

        if (queryToken != token) {
            respond(output, 403, "text/plain; charset=utf-8", "Forbidden".toByteArray())
            return
        }

        when {
            method == "GET" && path == "/" -> respond(output, 200, "text/html; charset=utf-8", pageHtml().toByteArray(Charsets.UTF_8))
            method == "POST" && path == "/upload" -> {
                val contentLength = lines.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim()?.toIntOrNull() ?: 0
                val contentType = lines.firstOrNull { it.startsWith("Content-Type:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim().orEmpty()
                val boundary = contentType.substringAfter("boundary=", "").trim('"')
                if (contentLength <= 0 || contentLength > MAX_UPLOAD_BYTES || boundary.isBlank()) {
                    respond(output, 413, "text/plain; charset=utf-8", "Too large or invalid".toByteArray())
                    return
                }
                val body = readFully(input, contentLength) ?: run {
                    respond(output, 400, "text/plain; charset=utf-8", "Incomplete".toByteArray())
                    return
                }
                val part = parseFirstPart(body, boundary)
                if (part == null) {
                    respond(output, 400, "text/plain; charset=utf-8", "No file".toByteArray())
                    return
                }
                val (partType, fileBytes) = part
                val isImage = partType.startsWith("image/")
                val isVideo = partType.startsWith("video/")
                if (!(isImage || isVideo) || fileBytes.isEmpty()) {
                    respond(output, 415, "text/plain; charset=utf-8", "Unsupported".toByteArray())
                    return
                }
                RoyalPhoneWallpaper.save(context, fileBytes, isVideo)
                respond(output, 200, "text/html; charset=utf-8", "<html><body dir='rtl' style='font-family:sans-serif;text-align:center;padding:40px'><h2>تم الإرسال</h2><p>انظر إلى التلفاز.</p></body></html>".toByteArray(Charsets.UTF_8))
            }
            else -> respond(output, 404, "text/plain; charset=utf-8", "Not found".toByteArray())
        }
    }

    private fun pageHtml(): String = """
        <!doctype html><html dir="rtl"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <title>خلفية من الموبايل</title></head>
        <body style="font-family:sans-serif;background:#0d1a2b;color:#fff;margin:0;padding:24px;text-align:center">
        <h2 style="color:#d5b878">خلفية من موبايلك</h2>
        <p>اختر صورة أو فيديو، وسيظهر على التلفاز خلال ثوانٍ.</p>
        <form method="post" enctype="multipart/form-data" action="/upload?t=$token">
          <input type="file" name="file" accept="image/*,video/*" required
                 style="margin:16px 0;color:#fff;width:100%">
          <button type="submit" style="background:#d5b878;color:#0d1a2b;border:0;border-radius:10px;padding:14px 24px;font-size:16px;width:100%">إرسال إلى التلفاز</button>
        </form>
        </body></html>
    """.trimIndent()

    private fun respond(output: OutputStream, status: Int, contentType: String, body: ByteArray) {
        val reason = when (status) { 200 -> "OK"; 400 -> "Bad Request"; 403 -> "Forbidden"; 404 -> "Not Found"; 413 -> "Payload Too Large"; 415 -> "Unsupported Media Type"; else -> "Error" }
        val header = "HTTP/1.1 $status $reason\r\nContent-Type: $contentType\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.ISO_8859_1))
        output.write(body)
        output.flush()
    }

    private fun readUntil(input: InputStream, marker: ByteArray, limit: Int): ByteArray? {
        val buffer = ByteArrayOutputStream()
        var tail = ByteArray(0)
        while (buffer.size() < limit) {
            val b = input.read()
            if (b < 0) return null
            buffer.write(b)
            // Keep only the last marker-sized window so the check stays cheap.
            tail = (tail + b.toByte()).let { if (it.size > marker.size) it.copyOfRange(it.size - marker.size, it.size) else it }
            if (tail.contentEquals(marker)) return buffer.toByteArray()
        }
        return null
    }

    private fun readFully(input: InputStream, length: Int): ByteArray? {
        val data = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(data, read, length - read)
            if (n < 0) return null
            read += n
        }
        return data
    }

    private fun parseFirstPart(body: ByteArray, boundary: String): Pair<String, ByteArray>? {
        val delimiter = "--$boundary".toByteArray(Charsets.ISO_8859_1)
        val start = indexOf(body, delimiter, 0)
        if (start < 0) return null
        val headerStart = start + delimiter.size + 2
        val headerEnd = indexOf(body, "\r\n\r\n".toByteArray(), headerStart)
        if (headerEnd < 0) return null
        val headers = String(body, headerStart, headerEnd - headerStart, Charsets.ISO_8859_1)
        val partType = Regex("Content-Type:\\s*([^\\r\\n]+)", RegexOption.IGNORE_CASE)
            .find(headers)?.groupValues?.get(1)?.trim().orEmpty()
        val dataStart = headerEnd + 4
        val end = indexOf(body, "\r\n--$boundary".toByteArray(Charsets.ISO_8859_1), dataStart)
        if (end < 0) return null
        return partType to body.copyOfRange(dataStart, end)
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray, from: Int): Int {
        if (needle.isEmpty()) return -1
        var i = from
        while (i <= haystack.size - needle.size) {
            var match = true
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) { match = false; break }
            }
            if (match) return i
            i++
        }
        return -1
    }

    companion object {
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_UPLOAD_BYTES = 30 * 1024 * 1024
    }
}

internal fun royalLocalIpv4Address(): String? = runCatching {
    Collections.list(NetworkInterface.getNetworkInterfaces())
        .flatMap { Collections.list(it.inetAddresses) }
        .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
        ?.hostAddress
}.getOrNull()

/** Dialog that shows the QR code, waits for one upload, then reports the saved file. */
@Composable
internal fun RoyalPhoneWallpaperDialog(
    language: String,
    gold: Color,
    onDismiss: () -> Unit,
    onReceived: (uri: String, isVideo: Boolean) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val token = remember { UUID.randomUUID().toString().take(8) }
    var server by remember { mutableStateOf<RoyalPhoneWallpaperServer?>(null) }
    var url by remember { mutableStateOf<String?>(null) }
    val ip = remember { royalLocalIpv4Address() }

    LaunchedEffect(Unit) {
        if (ip != null) {
            val created = RoyalPhoneWallpaperServer(context.applicationContext, token)
            if (created.start()) {
                server = created
                url = "http://$ip:${created.port}/?t=$token"
            }
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { server?.stop() }
    }

    val qr by produceState<android.graphics.Bitmap?>(initialValue = null, url) {
        val target = url ?: return@produceState
        value = withContext(Dispatchers.Default) {
            runCatching { BarcodeEncoder().encodeBitmap(target, BarcodeFormat.QR_CODE, 520, 520) }.getOrNull()
        }
    }

    val received by RoyalPhoneWallpaper.receivedCount.collectAsState()
    var handledCount by remember { mutableStateOf(0) }
    LaunchedEffect(received) {
        if (received > handledCount) {
            handledCount = received
            onReceived(RoyalPhoneWallpaper.uri.value, RoyalPhoneWallpaper.isVideo.value)
        }
    }

    fun t(ar: String, en: String) = if (language == "en") en else ar

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .background(Color(0xFF0D1A2B), RoundedCornerShape(16.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(t("خلفية من موبايلك", "Wallpaper from your phone"), color = gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            when {
                ip == null -> Text(t("اتصل التلفاز بشبكة Wi-Fi أولاً.", "Connect the TV to Wi-Fi first."), color = Color.White, fontSize = 13.sp)
                qr == null -> Text(t("جارٍ تجهيز الرمز...", "Preparing the code..."), color = Color.White, fontSize = 13.sp)
                else -> {
                    Box(
                        modifier = Modifier.size(220.dp).background(Color.White, RoundedCornerShape(8.dp)).padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(bitmap = qr!!.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(204.dp))
                    }
                    Text(
                        t("1. تأكد أن الموبايل على شبكة Wi-Fi نفسها.\n2. امسح الرمز بكاميرا الموبايل.\n3. اختر صورة أو فيديو.\n4. تظهر الخلفية هنا خلال ثوانٍ.",
                          "1. Make sure your phone is on the same Wi-Fi.\n2. Scan the code with your phone camera.\n3. Choose a photo or video.\n4. It appears here within seconds."),
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 12.sp
                    )
                    Text(t("بانتظار الصورة...", "Waiting for the photo..."), color = gold, fontSize = 12.sp)
                }
            }
            Box(
                modifier = Modifier.fillMaxWidth()
                    .background(Color(0xFF1B2130), RoundedCornerShape(10.dp))
                    .clickable { onDismiss() }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(t("إغلاق", "Close"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
