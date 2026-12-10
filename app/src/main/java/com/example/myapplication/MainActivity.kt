package com.example.myapplication

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.regex.Pattern

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KeeprrApp()
        }
    }
}

private data class DownloadOutcome(
    val savedCount: Int,
    val message: String
)

private fun openHttpConnection(rawUrl: String, acceptHeader: String = "*/*"): HttpURLConnection {
    var currentUrl = rawUrl.trim()
    var redirects = 0

    while (redirects < 8) {
        val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 20_000
            requestMethod = "GET"
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
            )
            setRequestProperty("Accept", acceptHeader)
        }
        val code = conn.responseCode
        if (code in 301..308) {
            val location = conn.getHeaderField("Location")
            conn.disconnect()
            if (location.isNullOrBlank()) break
            currentUrl = URL(URL(currentUrl), location).toString()
            redirects++
        } else {
            return conn
        }
    }

    return (URL(currentUrl).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = 15_000
        readTimeout = 20_000
        setRequestProperty(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        )
    }
}

private fun extractVideoUrlsFromHtml(html: String, baseUrl: String): List<String> {
    val unescaped = html
        .replace("\\u002F", "/")
        .replace("&amp;", "&")

    val found = LinkedHashSet<String>()

    val patterns = listOf(
        // og:video or twitter:player:stream
        """(?:property|name)=["'](?:og:video(?::secure_url)?|twitter:player:stream)["'][^>]*content=["']([^"']+)["']""",
        // <source src="..."> or <video src="...">
        """<(?:video|source)[^>]+src=["']([^"']+)["']""",
        // Direct .mp4 / .webm / .m3u8 URLs inside page scripts/JSON
        """https?://[^\s"'<>\\)]+\.(?:mp4|webm|mov)(?:\?[^\s"'<>\\)]*)?"""
    )

    for (regex in patterns) {
        val matcher = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(unescaped)
        while (matcher.find()) {
            val rawMatch = if (matcher.groupCount() >= 1 && matcher.group(1) != null) {
                matcher.group(1)!!
            } else {
                matcher.group()
            }
            val cleaned = runCatching { URLDecoder.decode(rawMatch, "UTF-8") }.getOrDefault(rawMatch)
            val resolved = runCatching { URL(URL(baseUrl), cleaned).toString() }.getOrNull()
            if (!resolved.isNullOrBlank() && (resolved.startsWith("http://") || resolved.startsWith("https://"))) {
                found.add(resolved)
            }
        }
    }

    return found.toList()
}

private fun saveStreamToDownloads(
    context: Context,
    input: InputStream,
    fileName: String,
    mimeType: String
): Boolean {
    val safeName = fileName.replace(Regex("""[^\w.\-]"""), "_")
    val finalName = if (safeName.contains('.')) safeName else "$safeName.mp4"

    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, finalName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Keeprr")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false

        try {
            resolver.openOutputStream(uri)?.use { out: OutputStream ->
                copyStream(input, out)
            } ?: return false

            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Keeprr")
        if (!dir.exists()) dir.mkdirs()
        val outFile = File(dir, finalName)
        FileOutputStream(outFile).use { out ->
            copyStream(input, out)
        }
        true
    }
}

private fun copyStream(input: InputStream, output: OutputStream) {
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val read = input.read(buffer)
        if (read == -1) break
        output.write(buffer, 0, read)
    }
    output.flush()
}

private suspend fun fetchAndSaveVideos(context: Context, rawUrl: String): DownloadOutcome =
    withContext(Dispatchers.IO) {
        val conn = openHttpConnection(rawUrl)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext DownloadOutcome(0, "HTTP $code from server.")
            }

            val finalUrl = conn.url.toString()
            val contentType = (conn.contentType ?: "").lowercase()
            val looksLikeDirectVideo = contentType.startsWith("video/") ||
                    finalUrl.substringBefore("?").endsWith(".mp4", true) ||
                    finalUrl.substringBefore("?").endsWith(".webm", true) ||
                    finalUrl.substringBefore("?").endsWith(".mov", true)

            if (looksLikeDirectVideo) {
                val baseName = URL(finalUrl).path.substringAfterLast('/').ifBlank { "keeprr_video.mp4" }
                val mime = if (contentType.startsWith("video/")) contentType.substringBefore(";") else "video/mp4"
                val saved = conn.inputStream.use { stream ->
                    saveStreamToDownloads(context, stream, baseName, mime)
                }
                return@withContext if (saved) {
                    DownloadOutcome(1, "Saved video to Downloads/Keeprr/$baseName")
                } else {
                    DownloadOutcome(0, "Failed to write video file to storage.")
                }
            }

            // Otherwise read HTML/text and look for embedded video links
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            val videoUrls = extractVideoUrlsFromHtml(html, finalUrl)

            if (videoUrls.isEmpty()) {
                return@withContext DownloadOutcome(
                    0,
                    "No direct video stream found on page (sites like Pinterest may require login or load videos dynamically via JS)."
                )
            }

            var savedCount = 0
            for ((index, vidUrl) in videoUrls.take(5).withIndex()) {
                val vidConn = openHttpConnection(vidUrl, acceptHeader = "video/*,*/*")
                try {
                    if (vidConn.responseCode in 200..299) {
                        val vType = (vidConn.contentType ?: "").lowercase()
                        val rawName = URL(vidConn.url.toString()).path.substringAfterLast('/')
                        val fileName = if (rawName.isNotBlank() && rawName.contains('.')) {
                            "keeprr_${index + 1}_$rawName"
                        } else {
                            "keeprr_video_${index + 1}.mp4"
                        }
                        val mime = if (vType.startsWith("video/")) vType.substringBefore(";") else "video/mp4"
                        val ok = vidConn.inputStream.use { s ->
                            saveStreamToDownloads(context, s, fileName, mime)
                        }
                        if (ok) savedCount++
                    }
                } catch (_: Exception) {
                    // Try next candidate URL
                } finally {
                    vidConn.disconnect()
                }
            }

            if (savedCount > 0) {
                DownloadOutcome(savedCount, "Saved $savedCount video(s) to Downloads/Keeprr.")
            } else {
                DownloadOutcome(0, "Found ${videoUrls.size} video candidate(s), but couldn't download the stream.")
            }
        } catch (e: Exception) {
            DownloadOutcome(0, "Error: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            conn.disconnect()
        }
    }

@Composable
fun KeeprrApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var url by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ready") }
    var isBusy by remember { mutableStateOf(false) }

    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "keeprr",
                    style = MaterialTheme.typography.headlineLarge
                )

                Spacer(modifier = Modifier.height(32.dp))

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Paste media or page URL") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isBusy,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val trimmed = url.trim()
                        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
                            status = "Please enter a valid HTTP or HTTPS URL."
                            return@Button
                        }

                        isBusy = true
                        status = "Fetching video..."
                        scope.launch {
                            val result = fetchAndSaveVideos(context, trimmed)
                            status = result.message
                            isBusy = false
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isBusy) "Working..." else "Download")
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(text = status)
            }
        }
    }
}