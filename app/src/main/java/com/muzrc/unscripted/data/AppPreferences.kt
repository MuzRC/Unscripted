package com.muzrc.unscripted.data

import android.content.Context

data class UserSettings(
    val isMuted: Boolean = false,
    val volumeScale: Float = 0.85f,
    val keepScreenOn: Boolean = true,
    val showMinimap: Boolean = true,
    val showVillageLabels: Boolean = true,
    val autoSaveIntervalYears: Int = 3,
    val offlineCatchUp: Boolean = true,
    val maxOfflineHours: Int = 6
)

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("unscripted_prefs", Context.MODE_PRIVATE)

    fun load(): UserSettings = UserSettings(
        isMuted = prefs.getBoolean("isMuted", false),
        volumeScale = prefs.getFloat("volumeScale", 0.85f).coerceIn(0f, 1f),
        keepScreenOn = prefs.getBoolean("keepScreenOn", true),
        showMinimap = prefs.getBoolean("showMinimap", true),
        showVillageLabels = prefs.getBoolean("showVillageLabels", true),
        autoSaveIntervalYears = prefs.getInt("autoSaveIntervalYears", 3).let {
            if (it in listOf(1, 3, 5)) it else 3
        },
        offlineCatchUp = prefs.getBoolean("offlineCatchUp", true),
        maxOfflineHours = prefs.getInt("maxOfflineHours", 6).let {
            if (it in listOf(2, 6, 12)) it else 6
        }
    )

    fun save(settings: UserSettings) {
        prefs.edit()
            .putBoolean("isMuted", settings.isMuted)
            .putFloat("volumeScale", settings.volumeScale.coerceIn(0f, 1f))
            .putBoolean("keepScreenOn", settings.keepScreenOn)
            .putBoolean("showMinimap", settings.showMinimap)
            .putBoolean("showVillageLabels", settings.showVillageLabels)
            .putInt("autoSaveIntervalYears", settings.autoSaveIntervalYears)
            .putBoolean("offlineCatchUp", settings.offlineCatchUp)
            .putInt("maxOfflineHours", settings.maxOfflineHours)
            .apply()
    }

    fun wasInSimulation(): Boolean = prefs.getBoolean("wasInSimulation", false)

    fun setWasInSimulation(active: Boolean) {
        prefs.edit().putBoolean("wasInSimulation", active).apply()
    }
}
