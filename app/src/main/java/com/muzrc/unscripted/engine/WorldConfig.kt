package com.muzrc.unscripted.engine

import com.muzrc.unscripted.i18n.tr
import com.muzrc.unscripted.i18n.trBg
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

enum class GenderMode(private val enLabel: String, private val msLabel: String) {
    SEIMBANG("Balanced 50:50", "Seimbang 50:50"),
    RAWAK("Full Random", "Rawak Penuh");

    val label: String get() = tr(enLabel, msLabel)
}

enum class AgeMode(private val enLabel: String, private val msLabel: String) {
    DEWASA_MUDA("Young Adults (16-24)", "Dewasa Muda (16-24)"),
    CAMPURAN("Mixed Generations", "Campuran Generasi");

    val label: String get() = tr(enLabel, msLabel)
}

enum class IqDistribution(private val enLabel: String, private val msLabel: String) {
    BELL_CURVE("Realistic Curve", "Lengkung Realistik"),
    RENDAH("Uniform Low", "Seragam Rendah"),
    SEDERHANA("Uniform Medium", "Seragam Sederhana"),
    TINGGI("Uniform High", "Seragam Tinggi"),
    RAWAK("Full Random (1-100)", "Rawak Penuh (1-100)");

    val label: String get() = tr(enLabel, msLabel)
}

enum class TraitBias(private val enLabel: String, private val msLabel: String) {
    SEIMBANG("Balanced", "Seimbang"),
    KOPERASI("High Cooperation", "Koperasi Tinggi"),
    INDIVIDUALISTIK("Individualistic", "Individualistik");

    val label: String get() = tr(enLabel, msLabel)
}

enum class CuriosityLevel(
    private val enLabel: String,
    private val msLabel: String,
    val baseValue: Float
) {
    RENDAH("Low", "Rendah", 25f),
    SEDERHANA("Medium", "Sederhana", 50f),
    TINGGI("High", "Tinggi", 78f);

    val label: String get() = tr(enLabel, msLabel)
}

enum class TerrainPreset(private val enLabel: String, private val msLabel: String) {
    PADANG_RUMPUT("Open Grasslands", "Padang Rumput Lapang"),
    LEMBAH_SUBUR("Fertile Valley", "Lembah Subur"),
    DATARAN_BERBATU("Rocky Plains", "Dataran Berbatu");

    val label: String get() = tr(enLabel, msLabel)
}

enum class WeatherPreset(private val enLabel: String, private val msLabel: String) {
    TROPIKA_STABIL("Stable Tropics", "Tropika Stabil"),
    BERMUSIM("Seasonal (4 Seasons)", "Bermusim (4 Musim)"),
    EKSTREM("Extreme & Harsh", "Ekstrem & Keras");

    val label: String get() = tr(enLabel, msLabel)
}

enum class WildlifePreset(private val enLabel: String, private val msLabel: String) {
    JINAK("Prey Only", "Jinak Sahaja"),
    SEIMBANG("Balanced", "Seimbang"),
    GANAS("Fierce Predators", "Pemangsa Ganas");

    val label: String get() = tr(enLabel, msLabel)
}

enum class MapSizePreset(
    private val enLabel: String,
    private val msLabel: String,
    val gridSize: Int,
    val maxSettlers: Int
) {
    SEDERHANA("Medium (150x150)", "Sederhana (150x150)", 150, 200),
    LUAS("Large (250x250)", "Luas (250x250)", 250, 350),
    RAKSASA("Giant (400x400)", "Raksasa (400x400)", 400, 480),
    BENUA("Continent (500x500)", "Benua (500x500)", 500, 600);

    val label: String get() = tr(enLabel, msLabel)
}

enum class NamingTheme(private val enLabel: String, private val msLabel: String) {
    BORNEO("Borneo / Sabah", "Borneo / Sabah"),
    NUSANTARA("Classic Nusantara", "Nusantara Klasik"),
    UNIVERSAL("Universal", "Universal");

    val label: String get() = tr(enLabel, msLabel)
}

enum class StartingTool(private val enLabel: String, private val msLabel: String) {
    KAPAK_BATU("Stone Axe", "Kapak Batu"),
    PISAU_BATU("Stone Knife", "Pisau Batu"),
    LEMBING("Spear", "Lembing"),
    BATU_API("Flint Stone", "Batu Api"),
    PERIUK("Clay Pot", "Periuk Masak"),
    MAKANAN_KERING("Smoked Food", "Makanan Kering"),
    BENIH_LIAR("Wild Seeds", "Benih Liar");

    val label: String get() = tr(enLabel, msLabel)
}

data class WorldConfig(
    val worldName: String = trBg("Pioneer Civilization", "Tamadun Perintis"),
    val seed: String = generateRandomSeed(),
    val pioneerCount: Int = 8,
    val genderMode: GenderMode = GenderMode.SEIMBANG,
    val ageMode: AgeMode = AgeMode.DEWASA_MUDA,
    val iqDistribution: IqDistribution = IqDistribution.BELL_CURVE,
    val traitBias: TraitBias = TraitBias.SEIMBANG,
    val curiosityLevel: CuriosityLevel = CuriosityLevel.SEDERHANA,
    val startingTools: Set<StartingTool> = emptySet(),
    val mapSize: MapSizePreset = MapSizePreset.LUAS,
    val terrainPreset: TerrainPreset = TerrainPreset.PADANG_RUMPUT,
    val weatherPreset: WeatherPreset = WeatherPreset.BERMUSIM,
    val wildlifePreset: WildlifePreset = WildlifePreset.SEIMBANG,
    val daysPerYear: Int = 12,
    val adultAge: Int = 16,
    val namingTheme: NamingTheme = NamingTheme.BORNEO,
    val customPioneerNames: List<String> = emptyList()
) {
    fun seedToLong(): Long {
        var h = 1125899906842597L
        for (c in seed) {
            h = 31L * h + c.code.toLong()
        }
        return h
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("worldName", worldName)
        put("seed", seed)
        put("pioneerCount", pioneerCount)
        put("genderMode", genderMode.name)
        put("ageMode", ageMode.name)
        put("iqDistribution", iqDistribution.name)
        put("traitBias", traitBias.name)
        put("curiosityLevel", curiosityLevel.name)
        put("startingTools", JSONArray(startingTools.map { it.name }))
        put("mapSize", mapSize.name)
        put("terrainPreset", terrainPreset.name)
        put("weatherPreset", weatherPreset.name)
        put("wildlifePreset", wildlifePreset.name)
        put("daysPerYear", daysPerYear)
        put("adultAge", adultAge)
        put("namingTheme", namingTheme.name)
        put("customPioneerNames", JSONArray(customPioneerNames))
    }

    companion object {
        fun generateRandomSeed(): String {
            val rng = SecureRandom()
            val prefixes = listOf("BORNEO", "KINABALU", "RIMBA", "SUNGAI", "PERINTIS", "TEBING")
            return "${prefixes[rng.nextInt(prefixes.size)]}-${1000 + rng.nextInt(9000)}"
        }

        fun fromJson(obj: JSONObject): WorldConfig {
            val toolsArr = obj.optJSONArray("startingTools")
            val tools = mutableSetOf<StartingTool>()
            if (toolsArr != null) {
                for (i in 0 until toolsArr.length()) {
                    runCatching { StartingTool.valueOf(toolsArr.getString(i)) }.getOrNull()?.let { tools.add(it) }
                }
            }
            val namesArr = obj.optJSONArray("customPioneerNames")
            val customNames = mutableListOf<String>()
            if (namesArr != null) {
                for (i in 0 until namesArr.length()) {
                    customNames.add(namesArr.getString(i))
                }
            }
            return WorldConfig(
                worldName = obj.optString("worldName", trBg("Pioneer Civilization", "Tamadun Perintis")),
                seed = obj.optString("seed", generateRandomSeed()),
                pioneerCount = obj.optInt("pioneerCount", 8),
                genderMode = runCatching { GenderMode.valueOf(obj.optString("genderMode")) }.getOrDefault(GenderMode.SEIMBANG),
                ageMode = runCatching { AgeMode.valueOf(obj.optString("ageMode")) }.getOrDefault(AgeMode.DEWASA_MUDA),
                iqDistribution = runCatching { IqDistribution.valueOf(obj.optString("iqDistribution")) }.getOrDefault(IqDistribution.BELL_CURVE),
                traitBias = runCatching { TraitBias.valueOf(obj.optString("traitBias")) }.getOrDefault(TraitBias.SEIMBANG),
                curiosityLevel = runCatching { CuriosityLevel.valueOf(obj.optString("curiosityLevel")) }.getOrDefault(CuriosityLevel.SEDERHANA),
                startingTools = tools,
                mapSize = runCatching { MapSizePreset.valueOf(obj.optString("mapSize")) }.getOrDefault(MapSizePreset.LUAS),
                terrainPreset = runCatching { TerrainPreset.valueOf(obj.optString("terrainPreset")) }.getOrDefault(TerrainPreset.PADANG_RUMPUT),
                weatherPreset = runCatching { WeatherPreset.valueOf(obj.optString("weatherPreset")) }.getOrDefault(WeatherPreset.BERMUSIM),
                wildlifePreset = runCatching { WildlifePreset.valueOf(obj.optString("wildlifePreset")) }.getOrDefault(WildlifePreset.SEIMBANG),
                daysPerYear = obj.optInt("daysPerYear", 12),
                adultAge = obj.optInt("adultAge", 16),
                namingTheme = runCatching { NamingTheme.valueOf(obj.optString("namingTheme")) }.getOrDefault(NamingTheme.BORNEO),
                customPioneerNames = customNames
            )
        }
    }
}
