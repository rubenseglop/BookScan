package es.rubenseglop.bookscan

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class BookScanUpdate(val version: String, val notes: String, val apkUrl: String)

fun checkBookScanUpdate(currentVersion: String): BookScanUpdate? {
    val json = requestJson("https://api.github.com/repos/rubenseglop/BookScan/releases/latest")
    val version = json.optString("tag_name").removePrefix("v")
    if (version.isBlank() || compareVersions(version, currentVersion) <= 0) return null
    val assets = json.optJSONArray("assets") ?: return null
    var apk = ""
    for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        if (asset.optString("name").lowercase(Locale.ROOT).endsWith(".apk")) {
            apk = asset.optString("browser_download_url")
            break
        }
    }
    if (apk.isBlank()) throw IllegalStateException("La última Release no contiene una APK.")
    return BookScanUpdate(version, json.optString("body"), apk)
}

private fun requestJson(address: String): JSONObject {
    val connection = URL(address).openConnection() as HttpURLConnection
    connection.connectTimeout = 12000
    connection.readTimeout = 15000
    connection.setRequestProperty("User-Agent", "BookScan-Android")
    connection.setRequestProperty("Accept", "application/vnd.github+json")
    return try {
        val code = connection.responseCode
        if (code !in 200..299) throw IllegalStateException("GitHub respondió HTTP " + code)
        JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
    } finally {
        connection.disconnect()
    }
}

private fun compareVersions(a: String, b: String): Int {
    val left = a.split(".").map { it.toIntOrNull() ?: 0 }
    val right = b.split(".").map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(left.size, right.size)) {
        val result = left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 })
        if (result != 0) return result
    }
    return 0
}

suspend fun installBookScanUpdate(context: Context, apkUrl: String, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
    if (!context.packageManager.canRequestPackageInstalls()) {
        val settings = Intent(
            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:" + context.packageName)
        )
        settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(settings)
        throw IllegalStateException("Permite a BookScan instalar aplicaciones y vuelve a pulsar Instalar.")
    }
    val apk = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val folder = File(context.cacheDir, "bookscan/updates").apply { mkdirs() }
        val destination = File(folder, "bookscan-update.apk")
        val connection = URL(apkUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 60000
        connection.setRequestProperty("User-Agent", "BookScan-Android")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Descarga HTTP " + code)
            connection.inputStream.use { input ->
                destination.outputStream().use { output ->
                    val total = connection.contentLengthLong
                    var downloaded = 0L
                    var lastReported = 0L
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        if (downloaded - lastReported >= 256 * 1024L || (total > 0 && downloaded >= total)) {
                            onProgress(downloaded, total)
                            lastReported = downloaded
                        }
                    }
                    output.flush()
                }
            }
        } finally {
            connection.disconnect()
        }
        destination
    }
    val uri = FileProvider.getUriForFile(
        context,
        context.packageName + ".fileprovider",
        apk
    )
    val install = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(install)
}
