package com.muzrc.unscripted.update

import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.FileProvider
import com.muzrc.unscripted.BuildConfig
import com.muzrc.unscripted.i18n.trBg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL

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

sealed class UpdateDownloadState {
    data object Idle : UpdateDownloadState()
    data class Downloading(
        val versionName: String,
        val versionCode: Int,
        val progress: Float,
        val detailText: String,
        val isIndeterminate: Boolean = false
    ) : UpdateDownloadState()

    data class Verifying(
        val versionName: String,
        val versionCode: Int
    ) : UpdateDownloadState()

    data class Staging(
        val versionName: String,
        val versionCode: Int,
        val apkPath: String
    ) : UpdateDownloadState()

    data class ReadyToInstall(
        val versionName: String,
        val versionCode: Int,
        val apkPath: String,
        val autoLaunchRequested: Boolean = false
    ) : UpdateDownloadState()

    data class NeedsInstallPermission(
        val versionName: String,
        val versionCode: Int,
        val apkPath: String
    ) : UpdateDownloadState()

    data class Error(
        val message: String,
        val apkPath: String? = null,
        val versionName: String? = null,
        val versionCode: Int = 0
    ) : UpdateDownloadState()

    data object Installed : UpdateDownloadState()
}

data class PendingUpdateRecord(
    val apkPath: String,
    val versionCode: Int,
    val versionName: String,
    val autoTriggerOnResume: Boolean
)

object UpdateDownloadStateHolder {
    private val _state = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val state: StateFlow<UpdateDownloadState> = _state.asStateFlow()

    private val _confirmIntentSignal = MutableStateFlow(0L)
    val confirmIntentSignal: StateFlow<Long> = _confirmIntentSignal.asStateFlow()

    @Volatile
    var isAppInForeground: Boolean = false

    @Volatile
    var pendingConfirmIntent: Intent? = null

    fun setState(next: UpdateDownloadState) {
        _state.value = next
    }

    fun notifyConfirmIntentReady(intent: Intent) {
        pendingConfirmIntent = intent
        _confirmIntentSignal.value = System.nanoTime()
    }

    fun isActiveTransfer(): Boolean {
        return when (_state.value) {
            is UpdateDownloadState.Downloading,
            is UpdateDownloadState.Verifying,
            is UpdateDownloadState.Staging -> true
            else -> false
        }
    }

    fun shouldPauseSimulation(): Boolean {
        return when (_state.value) {
            is UpdateDownloadState.Verifying,
            is UpdateDownloadState.Staging -> true
            else -> false
        }
    }
}

object UpdatePrefs {
    private const val PREFS_NAME = "unscripted_update_prefs"
    private const val KEY_APK_PATH = "pending_apk_path"
    private const val KEY_VERSION_CODE = "pending_version_code"
    private const val KEY_VERSION_NAME = "pending_version_name"
    private const val KEY_AUTO_TRIGGER = "auto_trigger_on_resume"

    fun savePendingUpdate(
        context: Context,
        apkPath: String,
        versionCode: Int,
        versionName: String,
        autoTriggerOnResume: Boolean
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APK_PATH, apkPath)
            .putInt(KEY_VERSION_CODE, versionCode)
            .putString(KEY_VERSION_NAME, versionName)
            .putBoolean(KEY_AUTO_TRIGGER, autoTriggerOnResume)
            .apply()
    }

    fun setAutoTriggerOnResume(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_TRIGGER, enabled)
            .apply()
    }

    fun loadPendingUpdate(context: Context): PendingUpdateRecord? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val path = prefs.getString(KEY_APK_PATH, null) ?: return null
        val code = prefs.getInt(KEY_VERSION_CODE, 0)
        val name = prefs.getString(KEY_VERSION_NAME, "") ?: ""
        val autoTrigger = prefs.getBoolean(KEY_AUTO_TRIGGER, false)
        if (path.isBlank() || code <= 0 || name.isBlank()) return null
        return PendingUpdateRecord(
            apkPath = path,
            versionCode = code,
            versionName = name,
            autoTriggerOnResume = autoTrigger
        )
    }

    fun clearPendingUpdate(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }
}

object UpdateChecker {
    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/MuzRC/Unscripted/main/version.json"

    private val installMutex = Mutex()

    fun updatesDirectory(context: Context): File {
        return File(context.filesDir, "updates").apply { mkdirs() }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun buildInstallPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun isScreenInteractive(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isInteractive ?: true
    }

    suspend fun checkForUpdate(): UpdateInfo? {
        return when (val res = checkForUpdateDetailed()) {
            is UpdateCheckResult.Available -> res.info
            else -> null
        }
    }

    suspend fun checkForUpdateDetailed(): UpdateCheckResult = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val urlWithNoCache = "$VERSION_JSON_URL?t=${System.currentTimeMillis()}"
            conn = (URL(urlWithNoCache).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                useCaches = false
                requestMethod = "GET"
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "Unscripted-Updater/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/json, text/plain, */*")
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                return@withContext UpdateCheckResult.Error(
                    trBg("GitHub server returned code $code.", "Pelayan GitHub memulangkan kod $code.")
                )
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }

            val obj = JSONObject(body)
            val remoteCode = obj.optInt("versionCode", 0)
            val remoteName = obj.optString("versionName", "")
            val apkUrl = obj.optString("apkUrl", obj.optString("downloadUrl", ""))
            if (remoteCode > BuildConfig.VERSION_CODE && apkUrl.isNotBlank()) {
                val defaultNote = trBg(
                    "A new Unscripted update is available.",
                    "Kemaskini baharu Unscripted tersedia."
                )
                UpdateCheckResult.Available(
                    UpdateInfo(
                        versionCode = remoteCode,
                        versionName = remoteName,
                        apkUrl = apkUrl,
                        sizeBytes = obj.optLong("size", -1L),
                        releaseNotes = obj.optString("releaseNotes", defaultNote),
                        updatedAt = obj.optString("updatedAt", "")
                    )
                )
            } else {
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
        } catch (e: Exception) {
            val detail = e.localizedMessage?.take(80)?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            UpdateCheckResult.Error(
                trBg(
                    "No internet connection or GitHub is unreachable ($detail).",
                    "Tiada sambungan internet atau GitHub tidak dapat dicapai ($detail)."
                )
            )
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun verifyApkFile(context: Context, apkFile: File, expectedMinBytes: Long = 200_000L): Boolean {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() < expectedMinBytes) {
            return false
        }
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            pkgInfo != null && pkgInfo.packageName == context.packageName
        } catch (_: Exception) {
            false
        }
    }

    fun cleanupAfterStartup(context: Context) {
        val pending = UpdatePrefs.loadPendingUpdate(context)
        if (pending != null) {
            val apkFile = File(pending.apkPath)
            if (pending.versionCode <= BuildConfig.VERSION_CODE || !apkFile.exists()) {
                runCatching { if (apkFile.exists()) apkFile.delete() }
                UpdatePrefs.clearPendingUpdate(context)
                UpdateDownloadStateHolder.pendingConfirmIntent = null
                if (UpdateDownloadStateHolder.state.value !is UpdateDownloadState.Downloading) {
                    UpdateDownloadStateHolder.setState(UpdateDownloadState.Idle)
                }
            } else if (verifyApkFile(context, apkFile)) {
                if (UpdateDownloadStateHolder.state.value is UpdateDownloadState.Idle) {
                    UpdateDownloadStateHolder.setState(
                        UpdateDownloadState.ReadyToInstall(
                            versionName = pending.versionName,
                            versionCode = pending.versionCode,
                            apkPath = pending.apkPath,
                            autoLaunchRequested = pending.autoTriggerOnResume
                        )
                    )
                }
            } else {
                runCatching { apkFile.delete() }
                UpdatePrefs.clearPendingUpdate(context)
            }
        }
        if (!UpdateDownloadStateHolder.isActiveTransfer()) {
            val dir = updatesDirectory(context)
            dir.listFiles()?.forEach { file ->
                if (file.name.endsWith(".part") || file.name.endsWith(".verify.apk")) {
                    runCatching { file.delete() }
                }
            }
            val oldCacheDir = File(context.cacheDir, "updates")
            if (oldCacheDir.exists()) {
                oldCacheDir.listFiles()?.forEach { runCatching { it.delete() } }
            }
        }
    }

    suspend fun installVerifiedApk(
        context: Context,
        apkPath: String,
        versionName: String,
        versionCode: Int,
        forceLegacyFileProvider: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        installMutex.withLock {
            val appContext = context.applicationContext
            val apkFile = File(apkPath)

            if (!verifyApkFile(appContext, apkFile)) {
                UpdatePrefs.clearPendingUpdate(appContext)
                UpdateDownloadStateHolder.setState(
                    UpdateDownloadState.Error(
                        trBg(
                            "Invalid or corrupted APK file. Please download again.",
                            "Fail APK tidak sah atau rosak. Sila muat turun semula."
                        )
                    )
                )
                return@withLock false
            }

            if (!canRequestPackageInstalls(appContext)) {
                UpdatePrefs.savePendingUpdate(
                    context = appContext,
                    apkPath = apkPath,
                    versionCode = versionCode,
                    versionName = versionName,
                    autoTriggerOnResume = true
                )
                UpdateDownloadStateHolder.setState(
                    UpdateDownloadState.NeedsInstallPermission(
                        versionName = versionName,
                        versionCode = versionCode,
                        apkPath = apkPath
                    )
                )
                return@withLock false
            }

            UpdatePrefs.setAutoTriggerOnResume(appContext, false)

            if (forceLegacyFileProvider) {
                return@withLock launchFileProviderInstall(appContext, apkFile, versionName, versionCode)
            }

            UpdateDownloadStateHolder.setState(
                UpdateDownloadState.Staging(
                    versionName = versionName,
                    versionCode = versionCode,
                    apkPath = apkPath
                )
            )

            val stagedOk = stageWithPackageInstaller(appContext, apkFile, versionName, versionCode)
            if (stagedOk) {
                return@withLock true
            }

            launchFileProviderInstall(appContext, apkFile, versionName, versionCode)
        }
    }

    private fun stageWithPackageInstaller(
        context: Context,
        apkFile: File,
        versionName: String,
        versionCode: Int
    ): Boolean {
        val packageInstaller = context.packageManager.packageInstaller
        var session: PackageInstaller.Session? = null
        var sessionId = -1
        return try {
            runCatching {
                packageInstaller.mySessions.forEach { info ->
                    runCatching { packageInstaller.abandonSession(info.sessionId) }
                }
            }

            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL
            ).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }

            sessionId = packageInstaller.createSession(params)
            session = packageInstaller.openSession(sessionId)

            FileInputStream(apkFile).use { input ->
                session.openWrite("unscripted_update.apk", 0L, apkFile.length()).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                    }
                    session.fsync(output)
                }
            }

            val callbackIntent = Intent(context, UpdateInstallReceiver::class.java).apply {
                action = UpdateInstallReceiver.ACTION_INSTALL_RESULT
                setPackage(context.packageName)
                putExtra(UpdateInstallReceiver.EXTRA_APK_PATH, apkFile.absolutePath)
                putExtra(UpdateInstallReceiver.EXTRA_VERSION_NAME, versionName)
                putExtra(UpdateInstallReceiver.EXTRA_VERSION_CODE, versionCode)
            }

            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }

            val statusIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                callbackIntent,
                flags
            )

            session.commit(statusIntent.intentSender)
            session.close()
            session = null
            true
        } catch (_: Exception) {
            runCatching { session?.abandon() }
            runCatching { session?.close() }
            if (sessionId != -1) {
                runCatching { packageInstaller.abandonSession(sessionId) }
            }
            false
        }
    }

    private suspend fun launchFileProviderInstall(
        context: Context,
        apkFile: File,
        versionName: String,
        versionCode: Int
    ): Boolean = withContext(Dispatchers.Main) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("Unscripted Update APK", uri)
            }
            UpdateDownloadStateHolder.setState(
                UpdateDownloadState.ReadyToInstall(
                    versionName = versionName,
                    versionCode = versionCode,
                    apkPath = apkFile.absolutePath,
                    autoLaunchRequested = false
                )
            )
            context.startActivity(installIntent)
            true
        } catch (e: Exception) {
            val unknownErr = trBg("unknown error", "ralat tidak diketahui")
            UpdateDownloadStateHolder.setState(
                UpdateDownloadState.Error(
                    message = trBg(
                        "Failed to open system installer (${e.localizedMessage ?: unknownErr}).",
                        "Gagal membuka pemasang sistem (${e.localizedMessage ?: unknownErr})."
                    ),
                    apkPath = apkFile.absolutePath,
                    versionName = versionName,
                    versionCode = versionCode
                )
            )
            false
        }
    }
}
