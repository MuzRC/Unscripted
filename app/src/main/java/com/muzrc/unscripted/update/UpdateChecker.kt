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

sealed class UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object UpdateChecker {
    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/MuzRC/Unscripted/main/version.json"

    suspend fun checkForUpdate(): UpdateInfo? {
        return when (val res = checkForUpdateDetailed()) {
            is UpdateCheckResult.Available -> res.info
            else -> null
        }
    }

    suspend fun checkForUpdateDetailed(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val urlWithNoCache = "$VERSION_JSON_URL?t=${System.currentTimeMillis()}"
            val conn = (URL(urlWithNoCache).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                useCaches = false
                requestMethod = "GET"
            }
            val code = conn.responseCode
            if (code != 200) {
                conn.disconnect()
                return@withContext UpdateCheckResult.Error("Pelayan GitHub memulangkan kod $code.")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()

            val obj = JSONObject(body)
            val remoteCode = obj.optInt("versionCode", 0)
            val remoteName = obj.optString("versionName", "")
            val apkUrl = obj.optString("apkUrl", obj.optString("downloadUrl", ""))
            if (remoteCode > BuildConfig.VERSION_CODE && apkUrl.isNotBlank()) {
                UpdateCheckResult.Available(
                    UpdateInfo(
                        versionCode = remoteCode,
                        versionName = remoteName,
                        apkUrl = apkUrl,
                        sizeBytes = obj.optLong("size", -1L),
                        releaseNotes = obj.optString("releaseNotes", "Kemaskini baharu Unscripted tersedia."),
                        updatedAt = obj.optString("updatedAt", "")
                    )
                )
            } else {
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error("Tiada sambungan internet atau GitHub tidak dapat dicapai.")
        }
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
