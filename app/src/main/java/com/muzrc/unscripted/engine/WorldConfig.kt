package com.muzrc.unscripted.engine

import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

enum class GenderMode(val label: String) {
    SEIMBANG("Seimbang 50:50"),
    RAWAK("Rawak Penuh")
}

enum class AgeMode(val label: String) {
    DEWASA_MUDA("Dewasa Muda (16-24)"),
    CAMPURAN("Campuran Generasi")
}

enum class IqDistribution(val label: String) {
    BELL_CURVE("Lengkung Realistik"),
    RENDAH("Seragam Rendah"),
    SEDERHANA("Seragam Sederhana"),
    TINGGI("Seragam Tinggi"),
    RAWAK("Rawak Penuh (1-100)")
}

enum class TraitBias(val label: String) {
    SEIMBANG("Seimbang"),
    KOPERASI("Koperasi Tinggi"),
    INDIVIDUALISTIK("Individualistik")
}

enum class CuriosityLevel(val label: String, val baseValue: Float) {
    RENDAH("Rendah", 25f),
    SEDERHANA("Sederhana", 50f),
    TINGGI("Tinggi", 78f)
}

enum class TerrainPreset(val label: String) {
    PADANG_RUMPUT("Padang Rumput Lapang"),
    LEMBAH_SUBUR("Lembah Subur"),
    DATARAN_BERBATU("Dataran Berbatu")
}

enum class WeatherPreset(val label: String) {
    TROPIKA_STABIL("Tropika Stabil"),
    BERMUSIM("Bermusim (4 Musim)"),
    EKSTREM("Ekstrem & Keras")
}

enum class WildlifePreset(val label: String) {
    JINAK("Jinak Sahaja"),
    SEIMBANG("Seimbang"),
    GANAS("Pemangsa Ganas")
}

enum class MapSizePreset(val label: String, val gridSize: Int, val maxSettlers: Int) {
    SEDERHANA("Sederhana (150x150)", 150, 200),
    LUAS("Luas (250x250)", 250, 350),
    RAKSASA("Raksasa (400x400)", 400, 480),
    BENUA("Benua (500x500)", 500, 600)
}

enum class NamingTheme(val label: String) {
    BORNEO("Borneo / Sabah"),
    NUSANTARA("Nusantara Klasik"),
    UNIVERSAL("Universal")
}

enum class StartingTool(val label: String) {
    KAPAK_BATU("Kapak Batu"),
    PISAU_BATU("Pisau Batu"),
    LEMBING("Lembing"),
    BATU_API("Batu Api"),
    PERIUK("Periuk Masak"),
    MAKANAN_KERING("Makanan Kering"),
    BENIH_LIAR("Benih Liar")
}

data class WorldConfig(
    val worldName: String = "Tamadun Perintis",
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
                worldName = obj.optString("worldName", "Tamadun Perintis"),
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
