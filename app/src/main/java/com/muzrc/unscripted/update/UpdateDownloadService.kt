package com.muzrc.unscripted.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.muzrc.unscripted.MainActivity
import com.muzrc.unscripted.i18n.trBg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class UpdateDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var activeConn: HttpURLConnection? = null

    @Volatile
    private var isCancelledByUser = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_DOWNLOAD -> {
                isCancelledByUser = true
                runCatching { activeConn?.disconnect() }
                downloadJob?.cancel()
                releaseWakeLock()
                UpdateDownloadStateHolder.setState(UpdateDownloadState.Idle)
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START_DOWNLOAD -> {
                val apkUrl = intent.getStringExtra(EXTRA_APK_URL).orEmpty()
                val versionName = intent.getStringExtra(EXTRA_VERSION_NAME).orEmpty()
                val versionCode = intent.getIntExtra(EXTRA_VERSION_CODE, 0)
                val sizeBytes = intent.getLongExtra(EXTRA_SIZE_BYTES, -1L)

                if (apkUrl.isBlank() || versionName.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                if (downloadJob?.isActive == true) {
                    return START_NOT_STICKY
                }

                isCancelledByUser = false
                val connectingTxt = trBg("Connecting to GitHub Releases...", "Menghubungi GitHub Releases...")
                startForegroundWithNotification(
                    buildProgressNotification(
                        title = trBg("Downloading Unscripted v$versionName", "Memuat turun Unscripted v$versionName"),
                        text = connectingTxt,
                        progressPercent = 0,
                        indeterminate = true
                    )
                )

                UpdateDownloadStateHolder.setState(
                    UpdateDownloadState.Downloading(
                        versionName = versionName,
                        versionCode = versionCode,
                        progress = 0f,
                        detailText = connectingTxt,
                        isIndeterminate = true
                    )
                )

                acquireWakeLock()
                downloadJob = serviceScope.launch {
                    executeDownload(
                        apkUrl = apkUrl,
                        versionName = versionName,
                        versionCode = versionCode,
                        expectedSizeHint = sizeBytes
                    )
                }
                return START_NOT_STICKY
            }

            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        isCancelledByUser = true
        runCatching { activeConn?.disconnect() }
        downloadJob?.cancel()
        releaseWakeLock()
        UpdateDownloadStateHolder.setState(
            UpdateDownloadState.Error(
                trBg(
                    "Background download timed out. Please try again.",
                    "Had masa muat turun latar belakang tamat. Sila cuba semula."
                )
            )
        )
        stopForegroundCompat()
        stopSelf(startId)
    }

    override fun onDestroy() {
        runCatching { activeConn?.disconnect() }
        downloadJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun executeDownload(
        apkUrl: String,
        versionName: String,
        versionCode: Int,
        expectedSizeHint: Long
    ) {
        val updatesDir = UpdateChecker.updatesDirectory(applicationContext)
        val safeName = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val partFile = File(updatesDir, "Unscripted-v$safeName.apk.part")
        val verifyFile = File(updatesDir, "Unscripted-v$safeName.verify.apk")
        val finalFile = File(updatesDir, "Unscripted-v$safeName.apk")

        try {
            if (partFile.exists()) partFile.delete()
            if (verifyFile.exists()) verifyFile.delete()

            val conn = openRedirectSafeConnection(apkUrl)
            activeConn = conn

            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException(
                    trBg("Server returned HTTP $code.", "Pelayan memulangkan kod HTTP $code.")
                )
            }

            val contentLength = conn.contentLengthLong
            val totalBytes = when {
                contentLength > 0L -> contentLength
                expectedSizeHint > 0L -> expectedSizeHint
                else -> -1L
            }

            var downloaded = 0L
            var lastUiEmitMs = 0L
            var lastNotifEmitMs = 0L

            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        if (isCancelledByUser) {
                            throw CancellationException("Download cancelled.")
                        }
                        output.write(buffer, 0, read)
                        downloaded += read

                        val nowMs = SystemClock.elapsedRealtime()
                        if (nowMs - lastUiEmitMs >= 200L) {
                            lastUiEmitMs = nowMs
                            val indeterminate = totalBytes <= 0L
                            val fraction = if (indeterminate) 0f else (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            val detail = formatTransferProgress(downloaded, totalBytes)

                            UpdateDownloadStateHolder.setState(
                                UpdateDownloadState.Downloading(
                                    versionName = versionName,
                                    versionCode = versionCode,
                                    progress = fraction,
                                    detailText = detail,
                                    isIndeterminate = indeterminate
                                )
                            )

                            if (nowMs - lastNotifEmitMs >= 500L) {
                                lastNotifEmitMs = nowMs
                                notifyProgress(
                                    title = trBg("Downloading Unscripted v$versionName", "Memuat turun Unscripted v$versionName"),
                                    text = detail,
                                    progressPercent = (fraction * 100f).toInt().coerceIn(0, 100),
                                    indeterminate = indeterminate
                                )
                            }
                        }
                    }
                    output.flush()
                    output.fd.sync()
                }
            }
            conn.disconnect()
            activeConn = null

            if (isCancelledByUser) {
                throw CancellationException("Download cancelled.")
            }

            if (contentLength > 0L && downloaded != contentLength) {
                throw IllegalStateException(
                    trBg(
                        "Incomplete download ($downloaded / $contentLength bytes).",
                        "Fail muat turun tidak lengkap ($downloaded / $contentLength bait)."
                    )
                )
            }

            UpdateDownloadStateHolder.setState(
                UpdateDownloadState.Verifying(
                    versionName = versionName,
                    versionCode = versionCode
                )
            )
            notifyProgress(
                title = trBg("Verifying Unscripted v$versionName", "Mengesahkan Unscripted v$versionName"),
                text = trBg("Checking APK package integrity...", "Menyemak integriti fail APK..."),
                progressPercent = 100,
                indeterminate = true
            )

            // Android 11+ PackageManager.getPackageArchiveInfo memerlukan akhiran .apk (bukan .part)
            if (!partFile.renameTo(verifyFile)) {
                partFile.copyTo(verifyFile, overwrite = true)
                partFile.delete()
            }

            if (!UpdateChecker.verifyApkFile(applicationContext, verifyFile)) {
                throw IllegalStateException(
                    trBg(
                        "APK file is corrupted or not a valid Unscripted package.",
                        "Fail APK rosak atau bukan pakej Unscripted yang sah."
                    )
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!verifyFile.renameTo(finalFile)) {
                verifyFile.copyTo(finalFile, overwrite = true)
                verifyFile.delete()
            }

            updatesDir.listFiles()?.forEach { f ->
                if (f.absolutePath != finalFile.absolutePath) {
                    runCatching { f.delete() }
                }
            }

            val isInteractiveNow =
                UpdateDownloadStateHolder.isAppInForeground &&
                    UpdateChecker.isScreenInteractive(applicationContext)

            UpdatePrefs.savePendingUpdate(
                context = applicationContext,
                apkPath = finalFile.absolutePath,
                versionCode = versionCode,
                versionName = versionName,
                autoTriggerOnResume = !isInteractiveNow
            )

            UpdateDownloadStateHolder.setState(
                UpdateDownloadState.ReadyToInstall(
                    versionName = versionName,
                    versionCode = versionCode,
                    apkPath = finalFile.absolutePath,
                    autoLaunchRequested = true
                )
            )

            if (!isInteractiveNow) {
                showReadyToInstallNotification(
                    context = applicationContext,
                    versionName = versionName
                )
            }
        } catch (_: CancellationException) {
            runCatching { partFile.delete() }
            runCatching { verifyFile.delete() }
            if (isCancelledByUser) {
                UpdateDownloadStateHolder.setState(UpdateDownloadState.Idle)
            }
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            runCatching { verifyFile.delete() }
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: trBg(
                    "Download interrupted or failed to connect.",
                    "Muat turun terputus atau gagal disambungkan."
                )
            UpdateDownloadStateHolder.setState(
                UpdateDownloadState.Error(
                    trBg("Download failed: $msg", "Muat turun gagal: $msg")
                )
            )
            showErrorNotification(
                context = applicationContext,
                title = trBg("Unscripted download failed", "Muat turun Unscripted gagal"),
                message = msg
            )
        } finally {
            runCatching { activeConn?.disconnect() }
            activeConn = null
            releaseWakeLock()
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun openRedirectSafeConnection(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects <= MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                useCaches = false
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Unscripted-Updater")
                setRequestProperty("Accept", "application/octet-stream, */*")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException(
                        trBg("Invalid GitHub redirect URL.", "Pautan lencongan GitHub tidak sah.")
                    )
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                redirects++
            } else {
                return conn
            }
        }
        throw IllegalStateException(
            trBg("Too many server redirects.", "Terlalu banyak lencongan pelayan.")
        )
    }

    private fun formatTransferProgress(downloaded: Long, total: Long): String {
        val mbDone = String.format(Locale.US, "%.2f", downloaded / (1024.0 * 1024.0))
        return if (total > 0L) {
            val mbTotal = String.format(Locale.US, "%.2f", total / (1024.0 * 1024.0))
            val pct = ((downloaded * 100L) / total).coerceIn(0L, 100L)
            "$mbDone / $mbTotal MB ($pct%)"
        } else {
            trBg("$mbDone MB downloaded...", "$mbDone MB dimuat turun...")
        }
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Unscripted:UpdateDownloadLock").apply {
                setReferenceCounted(false)
                acquire(20 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun startForegroundWithNotification(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID_PROGRESS, notification)
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    private fun notifyProgress(
        title: String,
        text: String,
        progressPercent: Int,
        indeterminate: Boolean
    ) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(
            NOTIFICATION_ID_PROGRESS,
            buildProgressNotification(title, text, progressPercent, indeterminate)
        )
    }

    private fun buildProgressNotification(
        title: String,
        text: String,
        progressPercent: Int,
        indeterminate: Boolean
    ): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, UpdateDownloadService::class.java).apply {
            action = ACTION_CANCEL_DOWNLOAD
        }
        val cancelPending = PendingIntent.getService(
            this,
            REQ_CANCEL_DOWNLOAD,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_DOWNLOAD_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, progressPercent, indeterminate)
            .setContentIntent(openPending)
            .addAction(0, trBg("Cancel", "Batal"), cancelPending)
            .build()
    }

    companion object {
        const val CHANNEL_DOWNLOAD_PROGRESS = "unscripted_update_progress"
        const val CHANNEL_UPDATE_ALERTS = "unscripted_update_alerts"
        const val NOTIFICATION_ID_PROGRESS = 4401
        const val NOTIFICATION_ID_READY = 4402
        const val NOTIFICATION_ID_ERROR = 4403

        const val ACTION_START_DOWNLOAD = "com.muzrc.unscripted.action.START_UPDATE_DOWNLOAD"
        const val ACTION_CANCEL_DOWNLOAD = "com.muzrc.unscripted.action.CANCEL_UPDATE_DOWNLOAD"

        const val EXTRA_APK_URL = "extra_apk_url"
        const val EXTRA_VERSION_NAME = "extra_version_name"
        const val EXTRA_VERSION_CODE = "extra_version_code"
        const val EXTRA_SIZE_BYTES = "extra_size_bytes"
        const val EXTRA_TRIGGER_INSTALL = "extra_trigger_install"

        private const val MAX_REDIRECTS = 6
        private const val REQ_OPEN_APP = 4410
        private const val REQ_CANCEL_DOWNLOAD = 4411
        private const val REQ_READY_INSTALL = 4412

        fun startDownload(context: Context, info: UpdateInfo) {
            ensureNotificationChannels(context)
            val intent = Intent(context, UpdateDownloadService::class.java).apply {
                action = ACTION_START_DOWNLOAD
                putExtra(EXTRA_APK_URL, info.apkUrl)
                putExtra(EXTRA_VERSION_NAME, info.versionName)
                putExtra(EXTRA_VERSION_CODE, info.versionCode)
                putExtra(EXTRA_SIZE_BYTES, info.sizeBytes)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                UpdateDownloadStateHolder.setState(
                    UpdateDownloadState.Error(
                        trBg(
                            "Could not start download service ($detail).",
                            "Tidak dapat memulakan servis muat turun ($detail)."
                        )
                    )
                )
            }
        }

        fun cancelDownload(context: Context) {
            val intent = Intent(context, UpdateDownloadService::class.java).apply {
                action = ACTION_CANCEL_DOWNLOAD
            }
            runCatching { context.startService(intent) }
        }

        fun clearReadyNotification(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.cancel(NOTIFICATION_ID_READY)
        }

        fun ensureNotificationChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val progressChannel = NotificationChannel(
                CHANNEL_DOWNLOAD_PROGRESS,
                trBg("Update Downloads", "Muat Turun Kemas Kini"),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = trBg(
                    "Shows APK download progress in the background.",
                    "Memaparkan kemajuan muat turun APK di latar belakang."
                )
                setShowBadge(false)
            }
            nm.createNotificationChannel(progressChannel)

            val alertChannel = NotificationChannel(
                CHANNEL_UPDATE_ALERTS,
                trBg("Update Ready to Install", "Kemas Kini Sedia Dipasang"),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = trBg(
                    "Notifies when an update file is ready to install.",
                    "Makluman apabila fail kemas kini siap dipasang."
                )
            }
            nm.createNotificationChannel(alertChannel)
        }

        fun showReadyToInstallNotification(context: Context, versionName: String) {
            ensureNotificationChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val openInstallIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TRIGGER_INSTALL, true)
            }
            val pending = PendingIntent.getActivity(
                context,
                REQ_READY_INSTALL,
                openInstallIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_UPDATE_ALERTS)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(
                    trBg("Unscripted v$versionName is ready to install", "Unscripted v$versionName sedia dipasang")
                )
                .setContentText(
                    trBg("Tap here to install the update automatically.", "Ketik di sini untuk memasang kemas kini secara automatik.")
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()
            nm.notify(NOTIFICATION_ID_READY, notification)
        }

        fun showErrorNotification(context: Context, title: String, message: String) {
            ensureNotificationChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = PendingIntent.getActivity(
                context,
                REQ_OPEN_APP,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_UPDATE_ALERTS)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()
            nm.notify(NOTIFICATION_ID_ERROR, notification)
        }
    }
}
