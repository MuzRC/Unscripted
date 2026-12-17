package com.muzrc.unscripted.data

import android.content.Context
import com.muzrc.unscripted.i18n.AppLanguage
import com.muzrc.unscripted.i18n.AppLocale

data class UserSettings(
    val isMuted: Boolean = false,
    val volumeScale: Float = 0.85f,
    val keepScreenOn: Boolean = true,
    val showMinimap: Boolean = true,
    val showVillageLabels: Boolean = true,
    val autoSaveIntervalYears: Int = 3,
    val offlineCatchUp: Boolean = true,
    val maxOfflineHours: Int = 48,
    val language: AppLanguage = AppLanguage.EN
)

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("unscripted_prefs", Context.MODE_PRIVATE)

    fun load(): UserSettings {
        val migrated48 = prefs.getBoolean("migrated_offline_48h_default", false)
        val loadedMaxHours = if (!migrated48) {
            prefs.edit()
                .putInt("maxOfflineHours", 48)
                .putBoolean("migrated_offline_48h_default", true)
                .apply()
            48
        } else {
            prefs.getInt("maxOfflineHours", 48).let {
                if (it in listOf(2, 6, 12, 24, 48)) it else 48
            }
        }

        val loadedLang = AppLanguage.fromCode(prefs.getString("appLanguage", AppLanguage.EN.code))
        AppLocale.setLanguage(loadedLang)

        return UserSettings(
            isMuted = prefs.getBoolean("isMuted", false),
            volumeScale = prefs.getFloat("volumeScale", 0.85f).coerceIn(0f, 1f),
            keepScreenOn = prefs.getBoolean("keepScreenOn", true),
            showMinimap = prefs.getBoolean("showMinimap", true),
            showVillageLabels = prefs.getBoolean("showVillageLabels", true),
            autoSaveIntervalYears = prefs.getInt("autoSaveIntervalYears", 3).let {
                if (it in listOf(1, 3, 5)) it else 3
            },
            offlineCatchUp = prefs.getBoolean("offlineCatchUp", true),
            maxOfflineHours = loadedMaxHours,
            language = loadedLang
        )
    }

    fun save(settings: UserSettings) {
        AppLocale.setLanguage(settings.language)
        prefs.edit()
            .putBoolean("isMuted", settings.isMuted)
            .putFloat("volumeScale", settings.volumeScale.coerceIn(0f, 1f))
            .putBoolean("keepScreenOn", settings.keepScreenOn)
            .putBoolean("showMinimap", settings.showMinimap)
            .putBoolean("showVillageLabels", settings.showVillageLabels)
            .putInt("autoSaveIntervalYears", settings.autoSaveIntervalYears)
            .putBoolean("offlineCatchUp", settings.offlineCatchUp)
            .putInt("maxOfflineHours", settings.maxOfflineHours)
            .putString("appLanguage", settings.language.code)
            .putBoolean("migrated_offline_48h_default", true)
            .apply()
    }

    fun wasInSimulation(): Boolean = prefs.getBoolean("wasInSimulation", false)

    fun setWasInSimulation(active: Boolean) {
        prefs.edit().putBoolean("wasInSimulation", active).apply()
    }

    /**
     * Pembersihan sekali sahaja bagi fail simpanan lama untuk kemaskini sistem Tahun 0000.
     * Kemaskini akan datang tidak akan memadam fail pengguna lagi.
     */
    fun consumeOneTimeLegacySaveWipe(): Boolean {
        val migrationKey = "migrated_wipe_legacy_saves_year0000_v1"
        if (prefs.getBoolean(migrationKey, false)) return false
        prefs.edit()
            .putBoolean(migrationKey, true)
            .putBoolean("wasInSimulation", false)
            .commit()
        return true
    }
}
