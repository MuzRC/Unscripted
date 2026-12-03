package com.muzrc.unscripted.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.muzrc.unscripted.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val releaseNotes: String,
    val updatedAt: String
)

object UpdateChecker {
    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/MuzRC/Unscripted/main/version.json"

    suspend fun checkForUpdate(): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(VERSION_JSON_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            if (conn.responseCode != 200) return@runCatching null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()

            val obj = JSONObject(body)
            val remoteCode = obj.optInt("versionCode", 0)
            val remoteName = obj.optString("versionName", "")
            val apkUrl = obj.optString("apkUrl", obj.optString("downloadUrl", ""))
            if (remoteCode > BuildConfig.VERSION_CODE && apkUrl.isNotBlank()) {
                UpdateInfo(
                    versionCode = remoteCode,
                    versionName = remoteName,
                    apkUrl = apkUrl,
                    sizeBytes = obj.optLong("size", -1L),
                    releaseNotes = obj.optString("releaseNotes", "Kemaskini baharu Unscripted tersedia."),
                    updatedAt = obj.optString("updatedAt", "")
                )
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun downloadAndInstallForeground(
        context: Context,
        info: UpdateInfo,
        onProgress: (Float, String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "Unscripted-v${info.versionName}.apk")
            if (apkFile.exists()) apkFile.delete()

            val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                instanceFollowRedirects = true
            }
            conn.connect()
            val total = if (conn.contentLengthLong > 0) conn.contentLengthLong else info.sizeBytes
            var downloaded = 0L

            conn.inputStream.use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buffer = ByteArray(8192)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        val progress = if (total > 0) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0.5f
                        val mbDone = String.format(Locale.US, "%.1f", downloaded / (1024.0 * 1024.0))
                        val mbTotal = if (total > 0) String.format(Locale.US, "%.1f MB", total / (1024.0 * 1024.0)) else "?"
                        withContext(Dispatchers.Main) {
                            onProgress(progress, "$mbDone / $mbTotal")
                        }
                    }
                }
            }
            conn.disconnect()

            withContext(Dispatchers.Main) {
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(installIntent)
            }
            true
        }.getOrDefault(false)
    }
}
