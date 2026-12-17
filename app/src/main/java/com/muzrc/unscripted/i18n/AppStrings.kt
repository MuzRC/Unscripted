package com.muzrc.unscripted.i18n

import androidx.compose.runtime.mutableStateOf
import com.muzrc.unscripted.engine.*

enum class AppLanguage(
    val code: String,
    val displayLabel: String,
    val shortLabel: String
) {
    EN("en", "English", "EN"),
    MS("ms", "Bahasa Melayu", "BM");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

object AppLocale {
    private val _composeLang = mutableStateOf(AppLanguage.EN)

    @Volatile
    var activeLanguage: AppLanguage = AppLanguage.EN
        private set

    val current: AppLanguage
        get() = _composeLang.value

    val isMalay: Boolean
        get() = activeLanguage == AppLanguage.MS

    fun setLanguage(lang: AppLanguage) {
        activeLanguage = lang
        if (_composeLang.value != lang) {
            _composeLang.value = lang
        }
    }
}

/**
 * Terjemahan reaktif untuk Composable (membaca Compose state supaya UI bertukar serta-merta tanpa restart).
 */
fun tr(en: String, ms: String): String =
    if (AppLocale.current == AppLanguage.MS) ms else en

/**
 * Terjemahan selamat-thread untuk servis latar belakang, BroadcastReceiver & IO tanpa menyentuh snapshot Compose.
 */
fun trBg(en: String, ms: String): String =
    if (AppLocale.activeLanguage == AppLanguage.MS) ms else en

fun formatWorldYearLoc(simYear: Int, useComposeState: Boolean = true): String {
    val yearIndex = (simYear - 1).coerceAtLeast(0)
    val padded = yearIndex.toString().padStart(4, '0')
    val prefix = if (useComposeState) tr("Year", "Tahun") else trBg("Year", "Tahun")
    return "$prefix $padded"
}

fun formatDurationLoc(seconds: Long, useComposeState: Boolean = true): String {
    val s = seconds.coerceAtLeast(0L)
    val hrs = s / 3600L
    val mins = (s % 3600L) / 60L
    val remSec = s % 60L
    val isMs = if (useComposeState) AppLocale.current == AppLanguage.MS else AppLocale.isMalay
    return if (isMs) {
        when {
            hrs > 0L && mins > 0L -> "$hrs jam $mins min"
            hrs > 0L -> "$hrs jam"
            mins > 0L -> "$mins minit"
            else -> "$remSec saat"
        }
    } else {
        when {
            hrs > 0L && mins > 0L -> "${hrs}h ${mins}m"
            hrs > 0L -> "${hrs}h"
            mins > 0L -> "${mins}m"
            else -> "${remSec}s"
        }
    }
}

// --- Label dwibahasa untuk konfigurasi & enum utama (Fasa B1 -> disatukan penuh dalam B2) ---

fun MapSizePreset.localizedLabel(): String = when (this) {
    MapSizePreset.SEDERHANA -> tr("Medium (150x150)", "Sederhana (150x150)")
    MapSizePreset.LUAS -> tr("Large (250x250)", "Luas (250x250)")
    MapSizePreset.RAKSASA -> tr("Giant (400x400)", "Raksasa (400x400)")
    MapSizePreset.BENUA -> tr("Continent (500x500)", "Benua (500x500)")
}

fun TerrainPreset.localizedLabel(): String = when (this) {
    TerrainPreset.PADANG_RUMPUT -> tr("Open Grasslands", "Padang Rumput Lapang")
    TerrainPreset.LEMBAH_SUBUR -> tr("Fertile Valley", "Lembah Subur")
    TerrainPreset.DATARAN_BERBATU -> tr("Rocky Plains", "Dataran Berbatu")
}

fun IqDistribution.localizedLabel(): String = when (this) {
    IqDistribution.BELL_CURVE -> tr("Realistic Curve", "Lengkung Realistik")
    IqDistribution.RENDAH -> tr("Uniform Low", "Seragam Rendah")
    IqDistribution.SEDERHANA -> tr("Uniform Medium", "Seragam Sederhana")
    IqDistribution.TINGGI -> tr("Uniform High", "Seragam Tinggi")
    IqDistribution.RAWAK -> tr("Full Random (1-100)", "Rawak Penuh (1-100)")
}

fun TraitBias.localizedLabel(): String = when (this) {
    TraitBias.SEIMBANG -> tr("Balanced", "Seimbang")
    TraitBias.KOPERASI -> tr("High Cooperation", "Koperasi Tinggi")
    TraitBias.INDIVIDUALISTIK -> tr("Individualistic", "Individualistik")
}

fun NamingTheme.localizedLabel(): String = when (this) {
    NamingTheme.BORNEO -> tr("Borneo / Sabah", "Borneo / Sabah")
    NamingTheme.NUSANTARA -> tr("Classic Nusantara", "Nusantara Klasik")
    NamingTheme.UNIVERSAL -> tr("Universal", "Universal")
}

fun StartingTool.localizedLabel(): String = when (this) {
    StartingTool.KAPAK_BATU -> tr("Stone Axe", "Kapak Batu")
    StartingTool.PISAU_BATU -> tr("Stone Knife", "Pisau Batu")
    StartingTool.LEMBING -> tr("Spear", "Lembing")
    StartingTool.BATU_API -> tr("Flint Stone", "Batu Api")
    StartingTool.PERIUK -> tr("Clay Pot", "Periuk Masak")
    StartingTool.MAKANAN_KERING -> tr("Smoked Food", "Makanan Kering")
    StartingTool.BENIH_LIAR -> tr("Wild Seeds", "Benih Liar")
}

fun WeatherPreset.localizedLabel(): String = when (this) {
    WeatherPreset.TROPIKA_STABIL -> tr("Stable Tropics", "Tropika Stabil")
    WeatherPreset.BERMUSIM -> tr("Seasonal (4 Seasons)", "Bermusim (4 Musim)")
    WeatherPreset.EKSTREM -> tr("Extreme & Harsh", "Ekstrem & Keras")
}

fun WildlifePreset.localizedLabel(): String = when (this) {
    WildlifePreset.JINAK -> tr("Prey Only", "Jinak Sahaja")
    WildlifePreset.SEIMBANG -> tr("Balanced", "Seimbang")
    WildlifePreset.GANAS -> tr("Fierce Predators", "Pemangsa Ganas")
}

fun CivStage.localizedLabel(): String = when (this) {
    CivStage.NOMAD -> tr("Nomadic Band", "Kelompok Nomad")
    CivStage.KAMPUNG -> tr("Palisade Village", "Kampung Berpagar")
    CivStage.TUKANG -> tr("Artisan Society", "Masyarakat Tukang")
    CivStage.PEKAN -> tr("Prosperous Town", "Pekan Makmur")
    CivStage.PERSEKUTUAN -> tr("Settlement Federation", "Persekutuan Penempatan")
    CivStage.ZAMAN_GANGSA -> tr("Bronze Age", "Zaman Gangsa")
    CivStage.KERAJAAN_BERDAULAT -> tr("Sovereign Kingdom", "Kerajaan Berdaulat")
    CivStage.ZAMAN_BESI -> tr("Iron & Seafaring Age", "Zaman Besi & Pelayaran")
    CivStage.EMPAYAR_NUSANTARA -> tr("Archipelago Empire", "Empayar Nusantara")
    CivStage.ERA_DINASTI -> tr("Great Dynasty Era", "Era Dinasti Agung")
}

fun localizedStageFromCode(raw: String): String {
    val parsed = runCatching { CivStage.valueOf(raw) }.getOrNull()
    return parsed?.localizedLabel() ?: raw
}
