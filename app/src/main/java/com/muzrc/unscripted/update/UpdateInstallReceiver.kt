package com.muzrc.unscripted.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.muzrc.unscripted.i18n.trBg
import java.io.File

class UpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return

        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        val apkPath = intent.getStringExtra(EXTRA_APK_PATH).orEmpty()
        val versionName = intent.getStringExtra(EXTRA_VERSION_NAME).orEmpty()
        val versionCode = intent.getIntExtra(EXTRA_VERSION_CODE, 0)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }

                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val canLaunchNow =
                        UpdateDownloadStateHolder.isAppInForeground &&
                            UpdateChecker.isScreenInteractive(context)

                    if (canLaunchNow) {
                        if (apkPath.isNotBlank() && versionName.isNotBlank()) {
                            UpdateDownloadStateHolder.setState(
                                UpdateDownloadState.ReadyToInstall(
                                    versionName = versionName,
                                    versionCode = versionCode,
                                    apkPath = apkPath,
                                    autoLaunchRequested = false
                                )
                            )
                        }
                        // Serah kepada MainActivity (konteks Activity hadapan) supaya tidak disekat BAL Android 13-15
                        UpdateDownloadStateHolder.notifyConfirmIntentReady(confirmIntent)
                    } else {
                        queueDeferredConfirm(context, confirmIntent, apkPath, versionName, versionCode)
                    }
                } else {
                    UpdateDownloadStateHolder.setState(
                        UpdateDownloadState.Error(
                            message = trBg(
                                "System installer confirmation was empty. Tap below to try the alternative installer.",
                                "Pengesahan pemasang sistem tidak diterima. Tekan di bawah untuk cuba pemasang alternatif."
                            ),
                            apkPath = apkPath.takeIf { it.isNotBlank() && File(it).exists() },
                            versionName = versionName.takeIf { it.isNotBlank() },
                            versionCode = versionCode
                        )
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                UpdateDownloadStateHolder.pendingConfirmIntent = null
                UpdateDownloadService.clearReadyNotification(context)
                UpdatePrefs.clearPendingUpdate(context)
                if (apkPath.isNotBlank()) {
                    runCatching { File(apkPath).delete() }
                }
                UpdateDownloadStateHolder.setState(UpdateDownloadState.Installed)
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                UpdateDownloadStateHolder.pendingConfirmIntent = null
                if (apkPath.isNotBlank() && File(apkPath).exists() && versionName.isNotBlank()) {
                    UpdateDownloadStateHolder.setState(
                        UpdateDownloadState.ReadyToInstall(
                            versionName = versionName,
                            versionCode = versionCode,
                            apkPath = apkPath,
                            autoLaunchRequested = false
                        )
                    )
                } else {
                    UpdateDownloadStateHolder.setState(UpdateDownloadState.Idle)
                }
            }

            else -> {
                UpdateDownloadStateHolder.pendingConfirmIntent = null
                val reason = when (status) {
                    PackageInstaller.STATUS_FAILURE_CONFLICT ->
                        trBg(
                            "APK signature does not match the installed version.",
                            "Tandatangan APK tidak sepadan dengan versi terpasang."
                        )
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                        trBg(
                            "APK is incompatible with this device.",
                            "APK tidak serasi dengan peranti ini."
                        )
                    PackageInstaller.STATUS_FAILURE_INVALID ->
                        trBg(
                            "APK file is corrupted or incomplete.",
                            "Fail APK rosak atau tidak lengkap."
                        )
                    PackageInstaller.STATUS_FAILURE_STORAGE ->
                        trBg(
                            "Insufficient device storage to install the update.",
                            "Ruang storan telefon tidak mencukupi untuk memasang kemas kini."
                        )
                    PackageInstaller.STATUS_FAILURE_BLOCKED ->
                        trBg(
                            "Installation was blocked by device security settings.",
                            "Pemasangan disekat oleh tetapan keselamatan peranti."
                        )
                    else ->
                        if (statusMsg.isNotBlank()) {
                            trBg("Installation failed: $statusMsg", "Pemasangan gagal: $statusMsg")
                        } else {
                            trBg("Installation failed (code $status).", "Pemasangan gagal (kod $status).")
                        }
                }
                UpdateDownloadStateHolder.setState(
                    UpdateDownloadState.Error(
                        message = reason,
                        apkPath = apkPath.takeIf { it.isNotBlank() && File(it).exists() },
                        versionName = versionName.takeIf { it.isNotBlank() },
                        versionCode = versionCode
                    )
                )
            }
        }
    }

    private fun queueDeferredConfirm(
        context: Context,
        confirmIntent: Intent,
        apkPath: String,
        versionName: String,
        versionCode: Int
    ) {
        UpdateDownloadStateHolder.pendingConfirmIntent = confirmIntent
        if (apkPath.isNotBlank() && versionName.isNotBlank()) {
            UpdatePrefs.savePendingUpdate(
                context = context,
                apkPath = apkPath,
                versionCode = versionCode,
                versionName = versionName,
                autoTriggerOnResume = true
            )
            UpdateDownloadStateHolder.setState(
                UpdateDownloadState.ReadyToInstall(
                    versionName = versionName,
                    versionCode = versionCode,
                    apkPath = apkPath,
                    autoLaunchRequested = true
                )
            )
            UpdateDownloadService.showReadyToInstallNotification(context, versionName)
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "com.muzrc.unscripted.action.UPDATE_INSTALL_RESULT"
        const val EXTRA_APK_PATH = "extra_apk_path"
        const val EXTRA_VERSION_NAME = "extra_version_name"
        const val EXTRA_VERSION_CODE = "extra_version_code"
    }
}
