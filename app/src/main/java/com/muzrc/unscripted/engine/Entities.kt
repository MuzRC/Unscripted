package com.muzrc.unscripted.engine

import com.muzrc.unscripted.i18n.formatWorldYearLoc
import com.muzrc.unscripted.i18n.tr
import com.muzrc.unscripted.i18n.trBg
import org.json.JSONArray
import org.json.JSONObject

enum class MapOverlayMode(
    private val enLabel: String,
    private val msLabel: String,
    private val enShortLabel: String,
    private val msShortLabel: String
) {
    NORMAL("Standard Map", "Peta Biasa", "Normal", "Biasa"),
    KESUBURAN("Fertility Map", "Peta Kesuburan", "Fertile", "Subur"),
    DENAI("Paths & Trails Map", "Peta Denai & Laluan", "Trails", "Denai"),
    HUBUNGAN("Village Relations Map", "Peta Hubungan Kampung", "Relations", "Hubungan"),
    WILAYAH("Realms & Territory Map", "Peta Wilayah & Kerajaan", "Realms", "Wilayah");

    val label: String get() = tr(enLabel, msLabel)
    val shortLabel: String get() = tr(enShortLabel, msShortLabel)
}

enum class Gender(private val enSymbol: String, private val msSymbol: String) {
    LELAKI("M", "L"),
    PEREMPUAN("F", "P");

    val symbol: String get() = tr(enSymbol, msSymbol)
}

enum class Trait(private val enLabel: String, private val msLabel: String) {
    RAJIN("Diligent", "Rajin"),
    PEMURAH("Generous", "Pemurah"),
    PENYAYANG("Caring", "Penyayang"),
    BERANI("Brave", "Berani"),
    PEMALAS("Lazy", "Pemalas"),
    TAMAK("Greedy", "Tamak"),
    PENAKUT("Timid", "Penakut"),
    AGRESIF("Aggressive", "Agresif"),
    INGIN_TAHU("Explorer", "Peneroka");

    val label: String get() = tr(enLabel, msLabel)
}

enum class AilmentType(
    private val enLabel: String,
    private val msLabel: String,
    val icon: String
) {
    NONE("Healthy", "Sihat", ""),
    LUKA_BERDARAH("Bleeding Wound", "Luka Berdarah", "🩸"),
    JANGKITAN("Fever Infection", "Jangkitan Demam", "🦠"),
    BISA_ULAR("Snake Venom", "Bisa Ular", "🐍");

    val label: String get() = tr(enLabel, msLabel)
}

enum class Season(private val enLabel: String, private val msLabel: String) {
    SUBUR("Lush Season", "Musim Subur"),
    KEMARAU("Dry Season", "Musim Kemarau"),
    MONSUN("Monsoon Season", "Musim Monsun"),
    DINGIN("Cold Season", "Musim Dingin");

    val label: String get() = tr(enLabel, msLabel)
}

enum class WeatherType(private val enLabel: String, private val msLabel: String) {
    CERAH("Clear", "Cerah"),
    BERANGIN("Windy", "Berangin"),
    HUJAN("Heavy Rain", "Hujan Lebat"),
    KEMARAU_TERIK("Scorching Drought", "Kemarau Terik"),
    MALAM_DINGIN("Freezing Night", "Malam Dingin");

    val label: String get() = tr(enLabel, msLabel)
}

enum class BiomeType(
    val code: Byte,
    private val enLabel: String,
    private val msLabel: String
) {
    LEMBAH_SUBUR(0, "Fertile Valley", "Lembah Subur"),
    BUKIT_BERBATU(1, "Rocky Hills", "Bukit Berbatu"),
    HUTAN_RIMBA(2, "Deep Forest", "Hutan Rimba"),
    PADANG_BURUAN(3, "Hunting Plains", "Padang Buruan");

    val label: String get() = tr(enLabel, msLabel)

    companion object {
        fun fromCode(c: Byte): BiomeType = entries.firstOrNull { it.code == c } ?: LEMBAH_SUBUR
    }
}

enum class CivStage(
    val stageNumber: Int,
    private val enLabel: String,
    private val msLabel: String
) {
    NOMAD(1, "Nomadic Band", "Kelompok Nomad"),
    KAMPUNG(2, "Palisade Village", "Kampung Berpagar"),
    TUKANG(3, "Artisan Society", "Masyarakat Tukang"),
    PEKAN(4, "Prosperous Town", "Pekan Makmur"),
    PERSEKUTUAN(5, "Settlement Federation", "Persekutuan Penempatan"),
    ZAMAN_GANGSA(6, "Bronze Age", "Zaman Gangsa"),
    KERAJAAN_BERDAULAT(7, "Sovereign Kingdom", "Kerajaan Berdaulat"),
    ZAMAN_BESI(8, "Iron & Seafaring Age", "Zaman Besi & Pelayaran"),
    EMPAYAR_NUSANTARA(9, "Archipelago Empire", "Empayar Nusantara"),
    ERA_DINASTI(10, "Great Dynasty Era", "Era Dinasti Agung");

    val label: String get() = tr(enLabel, msLabel)
}

enum class ResourceType(private val enLabel: String, private val msLabel: String) {
    POKOK_BALAK("Timber Tree", "Pokok Balak"),
    RANTING("Dry Twigs", "Ranting Kering"),
    SEMAK_BUAH("Wild Berries", "Buah Liar"),
    BATU_TAJAM("Flint Stone", "Batu Tajam"),
    BATU_BULAT("Cobblestone", "Batu Bulat"),
    TANAH_LIAT("Clay Deposit", "Tanah Liat"),
    ROTAN("Rattan & Vines", "Rotan & Akar"),
    HERBA("Forest Herbs", "Herba Hutan"),
    RUMPUT_KERING("Dry Grass", "Rumput Kering"),
    BIJIH_LOGAM("Metal Ore", "Bijih Logam");

    val label: String get() = tr(enLabel, msLabel)
}

enum class ItemType(private val enLabel: String, private val msLabel: String) {
    KAYU("Wood", "Kayu"),
    RANTING("Twigs", "Ranting"),
    DEDAUN("Leaves", "Dedaun"),
    ROTAN("Rattan", "Rotan"),
    RUMPUT_KERING("Dry Grass", "Rumput Kering"),
    BUAH("Wild Fruit", "Buah Liar"),
    DAGING_MENTAH("Raw Meat", "Daging Mentah"),
    DAGING_SALAI("Smoked Meat", "Daging Salai"),
    HERBA("Herbs", "Herba"),
    BATU_TAJAM("Sharp Stone", "Batu Tajam"),
    BATU_BULAT("Round Stone", "Batu Bulat"),
    TANAH_LIAT("Clay", "Tanah Liat"),
    KULIT("Animal Hide", "Kulit Haiwan"),
    TULANG("Bone", "Tulang"),
    BENIH("Wild Seeds", "Benih Liar"),
    ANAK_POKOK("Tree Sapling", "Anak Pokok Balak"),
    KAPAK_BATU("Stone Axe", "Kapak Batu"),
    LEMBING("Spear", "Lembing"),
    PISAU_BATU("Stone Knife", "Pisau Batu"),
    TUKUL_BATU("Stone Hammer", "Tukul Batu"),
    OBOR_API("Fire Torch", "Obor Api"),
    PERIUK_TANAH("Clay Pot", "Periuk Tanah"),
    KENDI_AIR("Water Flask", "Kendi Air"),
    PAKAIAN_KULIT("Hide Coat", "Pakaian Kulit"),
    CANGKUL("Primitive Hoe", "Cangkul Primitif"),
    BIJIH_LOGAM("Metal Ore", "Bijih Logam"),
    ALAT_GANGSA("Bronze Tool", "Alat Gangsa"),
    PERAHU_KAYU("Wooden Boat", "Perahu Kayu"),
    SENJATA_BESI("Iron Weapon", "Senjata Besi");

    val label: String get() = tr(enLabel, msLabel)
}

enum class StructureType(private val enLabel: String, private val msLabel: String) {
    UNGGUN_API("Campfire", "Unggun Api"),
    PONDOK_DAUN("Leaf Hut", "Pondok Daun"),
    PONDOK_KEKAL("Family Cabin", "Pondok Keluarga"),
    RAK_SALAI("Smokehouse & Rack", "Rak Salai & Stor"),
    PERIGI("Stone Well", "Takungan Perigi"),
    PETAK_TANAMAN("Crop Plot", "Petak Tanaman"),
    SEMAIAN_POKOK("Tree Sapling", "Semaian Pokok"),
    PAGAR_KAYU("Wooden Palisade", "Pagar Pancang"),
    JAMBATAN_KAYU("Wooden Bridge", "Jambatan Kayu"),
    BENGKEL_TUKANG("Artisan Workshop", "Bengkel Tukang"),
    BATU_NISAN("Gravestone", "Pusara"),
    // Bangunan Era Pekan Makmur (Tahap 4+)
    RUMAH_BATU("Stone House", "Rumah Batu"),
    RUMAH_AGAM("Noble Manor", "Rumah Bangsawan"),
    JELAPANG("Grand Granary", "Jelapang Besar"),
    RUMAH_UBAT("Healer's Clinic", "Rumah Tabib"),
    PASAR_BARTER("Barter Market", "Pasar Pekan"),
    // Bangunan Era Persekutuan Penempatan (Tahap 5)
    MENARA_KAWAL("Watchtower", "Menara Kawalan"),
    BALAI_AGUNG("Grand Hall", "Balai Persekutuan"),
    JETI_KAYU("River Jetty", "Jeti Sungai"),
    PONDOK_SINGGAH("Waystation", "Pondok Singgah"),
    // Bangunan Era Baharu (Tahap 6..10+)
    RELAU_GANGSA("Bronze Smelter", "Relau Gangsa"),
    ISTANA_DIRAJA("Royal Palace", "Istana Diraja"),
    KOTA_KUBU("Stone Fortress", "Kota Kubu Batu"),
    MENARA_ILMU("Tower of Knowledge", "Menara Ilmu & Pustaka"),
    MONUMEN_DINASTI("Dynasty Monument", "Monumen Dinasti");

    val label: String get() = tr(enLabel, msLabel)
}

enum class ActionType(
    private val enLabel: String,
    private val msLabel: String,
    val icon: String
) {
    IDLE("Observing surroundings", "Memerhati sekitar", "..."),
    CARI_AIR("Seeking river water", "Mencari air sungai", "💧"),
    CARI_MAKAN("Foraging for food", "Mencari makanan", "🍎"),
    TEBANG_KAYU("Chopping timber", "Mengumpul kayu", "🪓"),
    KUTIP_SUMBER("Gathering materials", "Mengutip bahan alam", "🪨"),
    MEMBURU("Hunting wildlife", "Memburu haiwan", "🏹"),
    CIPTA_ALAT("Crafting tools", "Bereksperimen alat", "💡"),
    BINA("Building structure", "Membina kemudahan", "⛺"),
    TIDUR("Resting / Sleeping", "Berehat / Tidur", "💤"),
    PANAS_BADAN("Warming up", "Memanaskan badan", "🔥"),
    RAWAT_DIRI("Treating injury/illness", "Merawat luka/sakit", "🌿"),
    RAWAT_RAKAN("Healing settler", "Merawat penduduk", "🩺"),
    TANAM_TUAI("Tending crops", "Menjaga kebun", "🌱"),
    BARTER("Bartering goods", "Bertukar barang", "🤝"),
    KARAVAN("Trade caravan", "Karavan dagang", "🎒"),
    BERPESTA("Celebrating at fire", "Berpesta di unggun", "🎉"),
    ZIARAH("Visiting grave", "Menziarahi pusara", "🕯️"),
    HIJRAH("Founding new village", "Membuka kampung baharu", "🏕️"),
    SERBU("Raiding supplies!", "Rampasan sumber!", "⚔️"),
    BERSOSIAL("Socializing at fire", "Berbual di unggun", "💬"),
    MERANTAU("Exploring area", "Meneroka kawasan", "🧭"),
    JAGA_ANAK("Caring for child", "Menjaga & menyuap anak", "🍼"),
    LINDUNG("Defending from predator!", "Melindungi dari pemangsa!", "🛡️"),
    LARI("Fleeing danger!", "Melarikan diri!", "⚠️"),
    EKSPEDISI("Explorer expedition", "Ekspedisi Peneroka", "🗺️"),
    SERANG_SARANG("Clearing predator den!", "Bersihkan Sarang Pemangsa!", "🔥");

    val label: String get() = tr(enLabel, msLabel)
}

enum class WildlifeKind(
    private val enLabel: String,
    private val msLabel: String,
    val isPredator: Boolean
) {
    ARNAB("Forest Rabbit", "Arnab Hutan", false),
    RUSA("Deer", "Rusa", false),
    BABI_HUTAN("Wild Boar", "Babi Hutan", false),
    PEMANGSA_MALAM("Clouded Leopard", "Harimau Dahan", true);

    val label: String get() = tr(enLabel, msLabel)
}

enum class ParticleType {
    SMOKE,
    WOODCHIP
}

data class WorldParticle(
    val type: ParticleType,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float
)

data class FloatingIcon(
    val icon: String,
    var x: Float,
    var y: Float,
    var life: Float = 2.6f,
    val maxLife: Float = 2.6f
)

data class YearlySnapshot(
    val year: Int,
    val population: Int,
    val totalFood: Int,
    val avgIq: Int
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("year", year)
        put("population", population)
        put("totalFood", totalFood)
        put("avgIq", avgIq)
    }

    companion object {
        fun fromJson(obj: JSONObject): YearlySnapshot = YearlySnapshot(
            year = obj.optInt("year", 1),
            population = obj.optInt("population", 0),
            totalFood = obj.optInt("totalFood", 0),
            avgIq = obj.optInt("avgIq", 50)
        )
    }
}

data class VillageInfo(
    val id: Int,
    val name: String,
    var centerX: Float,
    var centerY: Float,
    val founderName: String,
    val foundedYear: Int,
    var chiefId: Int? = null,
    var festivalTimer: Float = 0f,
    var festivalReason: String = "",
    var kingdomId: Int? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("centerX", centerX.toDouble())
        put("centerY", centerY.toDouble())
        put("founderName", founderName)
        put("foundedYear", foundedYear)
        if (chiefId != null) put("chiefId", chiefId)
        put("festivalTimer", festivalTimer.toDouble())
        put("festivalReason", festivalReason)
        if (kingdomId != null) put("kingdomId", kingdomId)
    }

    companion object {
        fun fromJson(obj: JSONObject): VillageInfo = VillageInfo(
            id = obj.getInt("id"),
            name = obj.optString("name", trBg("Riverbank", "Tebing Sungai")),
            centerX = obj.optDouble("centerX", 125.0).toFloat(),
            centerY = obj.optDouble("centerY", 125.0).toFloat(),
            founderName = obj.optString("founderName", trBg("Pioneers", "Perintis")),
            foundedYear = obj.optInt("foundedYear", 1),
            chiefId = if (obj.has("chiefId")) obj.getInt("chiefId") else null,
            festivalTimer = obj.optDouble("festivalTimer", 0.0).toFloat(),
            festivalReason = obj.optString("festivalReason", ""),
            kingdomId = if (obj.has("kingdomId")) obj.getInt("kingdomId") else null
        )
    }
}

enum class MysterySiteType(
    private val enLabel: String,
    private val msLabel: String,
    val icon: String,
    private val enLoreNote: String,
    private val msLoreNote: String
) {
    GUA_PURBA(
        "Ancient Cave",
        "Gua Purba",
        "🕳️",
        "discovered cave murals and ancient craft secrets inside the Ancient Cave",
        "menemui lukisan dinding & rahsia ilmu kuno di Gua Purba"
    ),
    MATA_AIR_PANAS(
        "Hot Springs",
        "Mata Air Panas",
        "♨️",
        "discovered healing mineral waters at the Hot Springs",
        "menemui kolam Mata Air Panas berkhasiat penyembuh"
    ),
    BATU_MONOLIT(
        "Stone Monolith",
        "Batu Monolit",
        "🗿",
        "deciphered star carvings on the towering Stone Monolith",
        "mentafsir ukiran bintang pada Batu Monolit gergasi"
    ),
    LOMBONG_LAMA(
        "Old Mine",
        "Lombong Lama",
        "⛏️",
        "uncovered a rich vein of metal ore inside the Old Mine",
        "menjumpai urat bijih logam berharga di Lombong Lama"
    );

    val label: String get() = tr(enLabel, msLabel)
    val loreNote: String get() = tr(enLoreNote, msLoreNote)
}

data class MysterySite(
    val id: Int,
    val type: MysterySiteType,
    val x: Float,
    val y: Float,
    var discovered: Boolean = false,
    var discoveredBy: String = "",
    var discoveredYear: Int = 0,
    var knownByVillagesMask: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("discovered", discovered)
        put("discoveredBy", discoveredBy)
        put("discoveredYear", discoveredYear)
        put("knownByVillagesMask", knownByVillagesMask)
    }

    companion object {
        fun fromJson(obj: JSONObject): MysterySite {
            val isDisc = obj.optBoolean("discovered", false)
            val mask = if (obj.has("knownByVillagesMask")) {
                obj.optInt("knownByVillagesMask", 0)
            } else if (isDisc) {
                -1
            } else {
                0
            }
            return MysterySite(
                id = obj.getInt("id"),
                type = runCatching { MysterySiteType.valueOf(obj.getString("type")) }.getOrDefault(MysterySiteType.GUA_PURBA),
                x = obj.getDouble("x").toFloat(),
                y = obj.getDouble("y").toFloat(),
                discovered = isDisc,
                discoveredBy = obj.optString("discoveredBy", ""),
                discoveredYear = obj.optInt("discoveredYear", 0),
                knownByVillagesMask = mask
            )
        }
    }
}

data class PredatorDen(
    val id: Int,
    val x: Float,
    val y: Float,
    var hp: Float = 100f,
    var spawnCooldown: Float = 35f,
    var discoveredMask: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("hp", hp.toDouble())
        put("spawnCooldown", spawnCooldown.toDouble())
        put("discoveredMask", discoveredMask)
    }

    companion object {
        fun fromJson(obj: JSONObject): PredatorDen = PredatorDen(
            id = obj.getInt("id"),
            x = obj.getDouble("x").toFloat(),
            y = obj.getDouble("y").toFloat(),
            hp = obj.optDouble("hp", 100.0).toFloat(),
            spawnCooldown = obj.optDouble("spawnCooldown", 35.0).toFloat(),
            discoveredMask = obj.optInt("discoveredMask", 0)
        )
    }
}

data class KingdomInfo(
    val id: Int,
    var name: String,
    var colorHex: Long,
    var capitalVillageId: Int,
    val foundedYear: Int
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("colorHex", colorHex)
        put("capitalVillageId", capitalVillageId)
        put("foundedYear", foundedYear)
    }

    companion object {
        fun fromJson(obj: JSONObject): KingdomInfo = KingdomInfo(
            id = obj.getInt("id"),
            name = obj.optString("name", trBg("Valley Kingdom", "Kerajaan Lembah")),
            colorHex = obj.optLong("colorHex", 0xFFFFD166),
            capitalVillageId = obj.optInt("capitalVillageId", 1),
            foundedYear = obj.optInt("foundedYear", 1)
        )
    }
}

enum class WorldEventType(
    private val enLabel: String,
    private val msLabel: String,
    val icon: String,
    val isDisaster: Boolean
) {
    // 4 Bencana Organik
    BANJIR_KILAT("Flash Flood", "Banjir Kilat", "🌊", true),
    RIBUT_TAUFAN("Cyclone Storm", "Ribut Taufan", "🌪️", true),
    GEMPA_BUMI("Earthquake", "Gempa Bumi", "🌋", true),
    SERANGAN_BELALANG("Locust Swarm", "Serangan Belalang", "🦗", true),
    // 4 Rahmat Organik + Nomad
    MUSIM_BUAH("Bountiful Harvest", "Musim Buah Melimpah", "🌸", false),
    HUJAN_METEOR("Lucky Meteor Shower", "Hujan Meteor Bertuah", "🌠", false),
    PENGEMBARA_BIJAK("Wise Wanderer", "Pengembara Bijaksana", "🧭", false),
    HUJAN_PENAWAR("Healing Dew", "Embun Penawar", "🌈", false),
    NOMAD_ASING("Foreign Nomads", "Kumpulan Nomad Asing", "🐪", false);

    val label: String get() = tr(enLabel, msLabel)
}

data class ActiveWorldEvent(
    val type: WorldEventType,
    var remainingSec: Float,
    val maxDurationSec: Float,
    val epicentreX: Float,
    val epicentreY: Float,
    val summary: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("type", type.name)
        put("remainingSec", remainingSec.toDouble())
        put("maxDurationSec", maxDurationSec.toDouble())
        put("epicentreX", epicentreX.toDouble())
        put("epicentreY", epicentreY.toDouble())
        put("summary", summary)
    }

    companion object {
        fun fromJson(obj: JSONObject): ActiveWorldEvent? = runCatching {
            ActiveWorldEvent(
                type = WorldEventType.valueOf(obj.getString("type")),
                remainingSec = obj.optDouble("remainingSec", 30.0).toFloat(),
                maxDurationSec = obj.optDouble("maxDurationSec", 30.0).toFloat(),
                epicentreX = obj.optDouble("epicentreX", 125.0).toFloat(),
                epicentreY = obj.optDouble("epicentreY", 125.0).toFloat(),
                summary = obj.optString("summary", "")
            )
        }.getOrNull()
    }
}

data class FireSpot(
    val id: Int,
    val x: Float,
    val y: Float,
    var intensity: Float = 100f,
    var lifeSec: Float = 28f
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("intensity", intensity.toDouble())
        put("lifeSec", lifeSec.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject): FireSpot = FireSpot(
            id = obj.getInt("id"),
            x = obj.getDouble("x").toFloat(),
            y = obj.getDouble("y").toFloat(),
            intensity = obj.optDouble("intensity", 100.0).toFloat(),
            lifeSec = obj.optDouble("lifeSec", 20.0).toFloat()
        )
    }
}

data class ResourceNode(
    val id: Int,
    val type: ResourceType,
    var x: Float,
    var y: Float,
    var amount: Int,
    val maxAmount: Int,
    var regrowTimer: Float = 0f
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("amount", amount)
        put("maxAmount", maxAmount)
        put("regrowTimer", regrowTimer.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject): ResourceNode = ResourceNode(
            id = obj.getInt("id"),
            type = ResourceType.valueOf(obj.getString("type")),
            x = obj.getDouble("x").toFloat(),
            y = obj.getDouble("y").toFloat(),
            amount = obj.getInt("amount"),
            maxAmount = obj.getInt("maxAmount"),
            regrowTimer = obj.optDouble("regrowTimer", 0.0).toFloat()
        )
    }
}

data class Structure(
    val id: Int,
    val type: StructureType,
    val x: Float,
    val y: Float,
    var durability: Float = 100f,
    var fuel: Float = 100f,
    var storedFood: Int = 0,
    var cropProgress: Float = 0f,
    val ownerId: Int? = null,
    val villageId: Int = 1,
    val inscription: String = "",
    val clanName: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("durability", durability.toDouble())
        put("fuel", fuel.toDouble())
        put("storedFood", storedFood)
        put("cropProgress", cropProgress.toDouble())
        if (ownerId != null) put("ownerId", ownerId)
        put("villageId", villageId)
        put("inscription", inscription)
        put("clanName", clanName)
    }

    companion object {
        fun fromJson(obj: JSONObject): Structure = Structure(
            id = obj.getInt("id"),
            type = StructureType.valueOf(obj.getString("type")),
            x = obj.getDouble("x").toFloat(),
            y = obj.getDouble("y").toFloat(),
            durability = obj.optDouble("durability", 100.0).toFloat(),
            fuel = obj.optDouble("fuel", 100.0).toFloat(),
            storedFood = obj.optInt("storedFood", 0),
            cropProgress = obj.optDouble("cropProgress", 0.0).toFloat(),
            ownerId = if (obj.has("ownerId")) obj.getInt("ownerId") else null,
            villageId = obj.optInt("villageId", 1),
            inscription = obj.optString("inscription", ""),
            clanName = obj.optString("clanName", "")
        )
    }
}

data class Wildlife(
    val id: Int,
    val kind: WildlifeKind,
    var x: Float,
    var y: Float,
    var targetX: Float,
    var targetY: Float,
    var health: Float = 100f,
    var hunger: Float = 20f,
    var aiTimer: Float = 0f
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("kind", kind.name)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("targetX", targetX.toDouble())
        put("targetY", targetY.toDouble())
        put("health", health.toDouble())
        put("hunger", hunger.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject): Wildlife = Wildlife(
            id = obj.getInt("id"),
            kind = WildlifeKind.valueOf(obj.getString("kind")),
            x = obj.getDouble("x").toFloat(),
            y = obj.getDouble("y").toFloat(),
            targetX = obj.optDouble("targetX", 0.0).toFloat(),
            targetY = obj.optDouble("targetY", 0.0).toFloat(),
            health = obj.optDouble("health", 100.0).toFloat(),
            hunger = obj.optDouble("hunger", 20.0).toFloat()
        )
    }
}

data class Settler(
    val id: Int,
    var baseName: String,
    var displayName: String,
    val clanName: String,
    val fatherName: String? = null,
    val gender: Gender,
    val generation: Int = 1,
    var ageYears: Float = 18f,
    var iq: Int = 60,
    val traits: MutableSet<Trait> = mutableSetOf(),
    val skinColorHex: Long = 0xFFD9A679,
    val clothesColorHex: Long = 0xFF4A7C59,
    val hairColorHex: Long = 0xFF2B211A,

    // Position & movement
    var x: Float,
    var y: Float,
    var targetX: Float = x,
    var targetY: Float = y,
    var animPhase: Float = 0f,

    // 7 Internal Meters (0..100)
    var thirst: Float = 15f,
    var hunger: Float = 15f,
    var energy: Float = 95f,
    var bodyTemp: Float = 50f,
    var health: Float = 100f,
    var morale: Float = 75f,
    var curiosity: Float = 50f,

    // Phase 2: Medical, Genetics & Leadership
    var ailment: AilmentType = AilmentType.NONE,
    var ailmentSeverity: Float = 0f,
    var pregnancyTimer: Float = -1f,
    var traitsLocked: Boolean = true,
    var childhoodUpbringingScore: Float = 0f,
    var isChief: Boolean = false,
    var migrationTargetX: Float = -1f,
    var migrationTargetY: Float = -1f,
    var caravanTargetVillageId: Int? = null,
    var expeditionSiteId: Int? = null,
    var targetDenId: Int? = null,

    // State & Brain Guards
    var currentAction: ActionType = ActionType.IDLE,
    var thoughtText: String = trBg("Surveying new surroundings...", "Meninjau kawasan baru..."),
    var decisionCooldown: Float = 0f,
    var failCounter: Int = 0,
    var targetNodeId: Int? = null,
    var targetStructureId: Int? = null,
    var targetWildlifeId: Int? = null,
    var targetSettlerId: Int? = null,
    var villageId: Int = 1,
    var isAlive: Boolean = true,
    var causeOfDeath: String = "",
    var title: String = "",

    // Inventory & Knowledge
    val inventory: MutableMap<ItemType, Int> = mutableMapOf(),
    val knownCrafts: MutableSet<ItemType> = mutableSetOf(),
    val knownStructures: MutableSet<StructureType> = mutableSetOf(),
    var equippedTool: ItemType? = null,

    // Social & Stats
    var spouseId: Int? = null,
    val parentIds: MutableList<Int> = mutableListOf(),
    val childrenIds: MutableList<Int> = mutableListOf(),
    val respectMap: MutableMap<Int, Float> = mutableMapOf(),
    val affinityMap: MutableMap<Int, Float> = mutableMapOf(),
    var huntsCompleted: Int = 0,
    var craftsCreated: Int = 0,
    var healsGiven: Int = 0,
    var flaskWater: Int = 0,
    val personalDiary: MutableList<String> = mutableListOf()
) {
    fun addItem(item: ItemType, qty: Int = 1) {
        inventory[item] = (inventory[item] ?: 0) + qty
        if (item == ItemType.SENJATA_BESI) {
            equippedTool = item
        } else if (item == ItemType.ALAT_GANGSA && equippedTool != ItemType.SENJATA_BESI) {
            equippedTool = item
        } else if (equippedTool == null && item in listOf(
                ItemType.KAPAK_BATU, ItemType.LEMBING, ItemType.PISAU_BATU, ItemType.OBOR_API, ItemType.TUKUL_BATU, ItemType.CANGKUL
            )
        ) {
            equippedTool = item
        }
    }

    fun removeItem(item: ItemType, qty: Int = 1): Boolean {
        val current = inventory[item] ?: 0
        if (current < qty) return false
        val left = current - qty
        if (left <= 0) {
            inventory.remove(item)
            if (equippedTool == item) equippedTool = null
            if (item == ItemType.KENDI_AIR) flaskWater = 0
        } else {
            inventory[item] = left
        }
        return true
    }

    fun drinkFromFlask(): Boolean {
        if (countItem(ItemType.KENDI_AIR) > 0 && flaskWater > 0) {
            flaskWater--
            return true
        }
        return false
    }

    fun refillFlask() {
        if (countItem(ItemType.KENDI_AIR) > 0) {
            flaskWater = MAX_FLASK_WATER
        }
    }

    fun countItem(item: ItemType): Int = inventory[item] ?: 0

    fun totalFoodInBag(): Int =
        countItem(ItemType.BUAH) + countItem(ItemType.DAGING_MENTAH) + countItem(ItemType.DAGING_SALAI)

    fun adjustRespect(otherId: Int, delta: Float) {
        val cur = respectMap[otherId] ?: 20f
        respectMap[otherId] = (cur + delta).coerceIn(0f, 100f)
    }

    fun adjustAffinity(otherId: Int, delta: Float) {
        val cur = affinityMap[otherId] ?: 10f
        affinityMap[otherId] = (cur + delta).coerceIn(-100f, 100f)
    }

    fun addDiary(entry: String) {
        personalDiary.add(0, entry)
        if (personalDiary.size > 15) {
            personalDiary.removeAt(personalDiary.lastIndex)
        }
    }

    fun fullNameWithTitle(): String = if (title.isBlank()) displayName else "$displayName $title"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("baseName", baseName)
        put("displayName", displayName)
        put("clanName", clanName)
        if (fatherName != null) put("fatherName", fatherName)
        put("gender", gender.name)
        put("generation", generation)
        put("ageYears", ageYears.toDouble())
        put("iq", iq)
        put("traits", JSONArray(traits.map { it.name }))
        put("skinColorHex", skinColorHex)
        put("clothesColorHex", clothesColorHex)
        put("hairColorHex", hairColorHex)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("targetX", targetX.toDouble())
        put("targetY", targetY.toDouble())
        put("thirst", thirst.toDouble())
        put("hunger", hunger.toDouble())
        put("energy", energy.toDouble())
        put("bodyTemp", bodyTemp.toDouble())
        put("health", health.toDouble())
        put("morale", morale.toDouble())
        put("curiosity", curiosity.toDouble())
        put("ailment", ailment.name)
        put("ailmentSeverity", ailmentSeverity.toDouble())
        put("pregnancyTimer", pregnancyTimer.toDouble())
        put("traitsLocked", traitsLocked)
        put("childhoodUpbringingScore", childhoodUpbringingScore.toDouble())
        put("isChief", isChief)
        put("currentAction", currentAction.name)
        put("thoughtText", thoughtText)
        put("villageId", villageId)
        put("title", title)
        val invObj = JSONObject()
        inventory.forEach { (k, v) -> invObj.put(k.name, v) }
        put("inventory", invObj)
        put("knownCrafts", JSONArray(knownCrafts.map { it.name }))
        put("knownStructures", JSONArray(knownStructures.map { it.name }))
        if (equippedTool != null) put("equippedTool", equippedTool!!.name)
        if (expeditionSiteId != null) put("expeditionSiteId", expeditionSiteId)
        if (spouseId != null) put("spouseId", spouseId)
        put("parentIds", JSONArray(parentIds))
        put("childrenIds", JSONArray(childrenIds))
        val respObj = JSONObject()
        respectMap.forEach { (k, v) -> respObj.put(k.toString(), v.toDouble()) }
        put("respectMap", respObj)
        val affObj = JSONObject()
        affinityMap.forEach { (k, v) -> affObj.put(k.toString(), v.toDouble()) }
        put("affinityMap", affObj)
        put("huntsCompleted", huntsCompleted)
        put("craftsCreated", craftsCreated)
        put("healsGiven", healsGiven)
        put("flaskWater", flaskWater.coerceIn(0, MAX_FLASK_WATER))
        put("personalDiary", JSONArray(personalDiary))
    }

    companion object {
        const val MAX_FLASK_WATER = 3

        fun fromJson(obj: JSONObject): Settler {
            val traitsSet = mutableSetOf<Trait>()
            obj.optJSONArray("traits")?.let { arr ->
                for (i in 0 until arr.length()) {
                    runCatching { Trait.valueOf(arr.getString(i)) }.getOrNull()?.let { traitsSet.add(it) }
                }
            }
            val invMap = mutableMapOf<ItemType, Int>()
            obj.optJSONObject("inventory")?.let { inv ->
                inv.keys().forEach { key ->
                    runCatching { ItemType.valueOf(key) }.getOrNull()?.let { invMap[it] = inv.getInt(key) }
                }
            }
            val kc = mutableSetOf<ItemType>()
            obj.optJSONArray("knownCrafts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    runCatching { ItemType.valueOf(arr.getString(i)) }.getOrNull()?.let { kc.add(it) }
                }
            }
            val ks = mutableSetOf<StructureType>()
            obj.optJSONArray("knownStructures")?.let { arr ->
                for (i in 0 until arr.length()) {
                    runCatching { StructureType.valueOf(arr.getString(i)) }.getOrNull()?.let { ks.add(it) }
                }
            }
            val pIds = mutableListOf<Int>()
            obj.optJSONArray("parentIds")?.let { arr ->
                for (i in 0 until arr.length()) pIds.add(arr.getInt(i))
            }
            val cIds = mutableListOf<Int>()
            obj.optJSONArray("childrenIds")?.let { arr ->
                for (i in 0 until arr.length()) cIds.add(arr.getInt(i))
            }
            val rMap = mutableMapOf<Int, Float>()
            obj.optJSONObject("respectMap")?.let { rm ->
                rm.keys().forEach { k -> k.toIntOrNull()?.let { rMap[it] = rm.optDouble(k, 20.0).toFloat() } }
            }
            val aMap = mutableMapOf<Int, Float>()
            obj.optJSONObject("affinityMap")?.let { am ->
                am.keys().forEach { k -> k.toIntOrNull()?.let { aMap[it] = am.optDouble(k, 10.0).toFloat() } }
            }
            val diary = mutableListOf<String>()
            obj.optJSONArray("personalDiary")?.let { arr ->
                for (i in 0 until arr.length()) diary.add(arr.getString(i))
            }
            return Settler(
                id = obj.getInt("id"),
                baseName = obj.getString("baseName"),
                displayName = obj.getString("displayName"),
                clanName = obj.optString("clanName", obj.getString("baseName")),
                fatherName = if (obj.has("fatherName")) obj.getString("fatherName") else null,
                gender = Gender.valueOf(obj.getString("gender")),
                generation = obj.optInt("generation", 1),
                ageYears = obj.optDouble("ageYears", 18.0).toFloat(),
                iq = obj.optInt("iq", 60),
                traits = traitsSet,
                skinColorHex = obj.optLong("skinColorHex", 0xFFD9A679),
                clothesColorHex = obj.optLong("clothesColorHex", 0xFF4A7C59),
                hairColorHex = obj.optLong("hairColorHex", 0xFF2B211A),
                x = obj.getDouble("x").toFloat(),
                y = obj.getDouble("y").toFloat(),
                targetX = obj.optDouble("targetX", obj.getDouble("x")).toFloat(),
                targetY = obj.optDouble("targetY", obj.getDouble("y")).toFloat(),
                thirst = obj.optDouble("thirst", 15.0).toFloat(),
                hunger = obj.optDouble("hunger", 15.0).toFloat(),
                energy = obj.optDouble("energy", 90.0).toFloat(),
                bodyTemp = obj.optDouble("bodyTemp", 50.0).toFloat(),
                health = obj.optDouble("health", 100.0).toFloat(),
                morale = obj.optDouble("morale", 75.0).toFloat(),
                curiosity = obj.optDouble("curiosity", 50.0).toFloat(),
                ailment = runCatching { AilmentType.valueOf(obj.optString("ailment", "NONE")) }.getOrDefault(AilmentType.NONE),
                ailmentSeverity = obj.optDouble("ailmentSeverity", 0.0).toFloat(),
                pregnancyTimer = obj.optDouble("pregnancyTimer", -1.0).toFloat(),
                traitsLocked = obj.optBoolean("traitsLocked", true),
                childhoodUpbringingScore = obj.optDouble("childhoodUpbringingScore", 0.0).toFloat(),
                isChief = obj.optBoolean("isChief", false),
                currentAction = runCatching { ActionType.valueOf(obj.optString("currentAction")) }.getOrDefault(ActionType.IDLE),
                thoughtText = obj.optString("thoughtText", trBg("Surveying surroundings...", "Meninjau kawasan...")),
                villageId = obj.optInt("villageId", 1),
                title = obj.optString("title", ""),
                expeditionSiteId = if (obj.has("expeditionSiteId")) obj.getInt("expeditionSiteId") else null,
                inventory = invMap,
                knownCrafts = kc,
                knownStructures = ks,
                equippedTool = if (obj.has("equippedTool")) runCatching { ItemType.valueOf(obj.getString("equippedTool")) }.getOrNull() else null,
                spouseId = if (obj.has("spouseId")) obj.getInt("spouseId") else null,
                parentIds = pIds,
                childrenIds = cIds,
                respectMap = rMap,
                affinityMap = aMap,
                huntsCompleted = obj.optInt("huntsCompleted", 0),
                craftsCreated = obj.optInt("craftsCreated", 0),
                healsGiven = obj.optInt("healsGiven", 0),
                flaskWater = if ((invMap[ItemType.KENDI_AIR] ?: 0) > 0) {
                    obj.optInt("flaskWater", 0).coerceIn(0, MAX_FLASK_WATER)
                } else {
                    0
                },
                personalDiary = diary
            )
        }
    }
}

/**
 * Tukar nombor tahun dalaman simulasi (bermula 1) kepada paparan tahun dwibahasa (Year 0000 / Tahun 0000).
 */
fun formatWorldYear(simYear: Int): String = formatWorldYearLoc(simYear)

enum class DivinePower(
    private val enLabel: String,
    private val msLabel: String,
    val icon: String,
    val isBlessing: Boolean,
    private val enDesc: String,
    private val msDesc: String
) {
    // 6 Rahmat (Blessings)
    MUSIM_BUAH(
        "Bountiful Harvest", "Musim Buah", "🌸", true,
        "Refill wild berries & herbs, sprout new bushes, and speed up crop growth.",
        "Penuhkan buah & herba, tumbuh semak baharu serta percepat kebun."
    ),
    EMBUN_PENAWAR(
        "Healing Dew", "Embun Penawar", "🌈", true,
        "Cure illnesses and wounds, and restore settler health.",
        "Sembuhkan penyakit, luka & pulihkan kesihatan penduduk."
    ),
    HUJAN_METEOR(
        "Meteor Shower", "Hujan Meteor", "🌠", true,
        "Drop metal ore & flint at the target + boost IQ & morale.",
        "Jatuhkan bijih logam & batu di lokasi + lonjak IQ & semangat."
    ),
    TUNAS_SUBUR(
        "Lush Sprouts", "Tunas Subur", "🌳", true,
        "Grow new timber trees & berry bushes and fertilize nearby crops.",
        "Tumbuhkan pokok balak & buah baharu serta suburkan tanaman."
    ),
    PESTA_KAMPUNG(
        "Village Festival", "Pesta Kampung", "🎉", true,
        "Trigger a Grand Festival in the nearest settlement & boost morale.",
        "Cetus Pesta Agung di kampung terdekat & naikkan moral."
    ),
    SERU_PENGEMBARA(
        "Wise Wanderer", "Pengembara Bijak", "🧭", true,
        "Summon a high-IQ wanderer carrying rare crafting knowledge to the site.",
        "Seru pengembara bijaksana (IQ tinggi + ilmu kraf) ke lokasi."
    ),

    // 6 Sumpahan (Curses)
    BANJIR_KILAT(
        "Flash Flood", "Banjir Kilat", "🌊", false,
        "Heavy rain & flash flooding strike riverbanks and crop plots.",
        "Hujan lebat & banjir kilat melanda tebing sungai & kebun."
    ),
    RIBUT_TAUFAN(
        "Cyclone Storm", "Ribut Taufan", "🌪️", false,
        "Fierce winds extinguish campfires and batter light huts & fences.",
        "Angin kencang memalapkan unggun api & menguji pondok."
    ),
    GEMPA_BUMI(
        "Earthquake", "Gempa Bumi", "🌋", false,
        "Strong tremor at the tap point — shakes structures & exposes fresh stone.",
        "Gegaran kuat tepat di titik ketik — goncang binaan & bongkar batu."
    ),
    SERANGAN_BELALANG(
        "Locust Swarm", "Serangan Belalang", "🦗", false,
        "Swarms of locusts devour nearby crops and wild fruit bushes.",
        "Kawanan belalang memusnahkan tanaman & buah liar sekitar."
    ),
    API_LANGIT(
        "Sky Fire", "Api Langit", "🔥", false,
        "Strike down sky fire and ignite wildfires at the target location.",
        "Turunkan api langit & cetus kebakaran padang di titik sasaran."
    ),
    WABAK_DEMAM(
        "Fever Plague", "Wabak Demam", "☠️", false,
        "Spread a fever outbreak to settlers near the tapped point.",
        "Sebarkan wabak demam kepada penduduk berdekatan titik ketik."
    );

    val label: String get() = tr(enLabel, msLabel)
    val description: String get() = tr(enDesc, msDesc)
}

data class DivinePulse(
    val x: Float,
    val y: Float,
    val colorHex: Long,
    var life: Float = 1.6f,
    val maxLife: Float = 1.6f
)
