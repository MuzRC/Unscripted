package com.muzrc.unscripted.engine

import org.json.JSONArray
import org.json.JSONObject

enum class MapOverlayMode(val label: String, val shortLabel: String) {
    NORMAL("Peta Biasa", "Biasa"),
    KESUBURAN("Peta Kesuburan", "Subur"),
    DENAI("Peta Denai & Laluan", "Denai"),
    HUBUNGAN("Peta Hubungan Kampung", "Hubungan"),
    WILAYAH("Peta Wilayah & Kerajaan", "Wilayah")
}

enum class Gender(val symbol: String) {
    LELAKI("L"),
    PEREMPUAN("P")
}

enum class Trait(val label: String) {
    RAJIN("Rajin"),
    PEMURAH("Pemurah"),
    PENYAYANG("Penyayang"),
    BERANI("Berani"),
    PEMALAS("Pemalas"),
    TAMAK("Tamak"),
    PENAKUT("Penakut"),
    AGRESIF("Agresif"),
    INGIN_TAHU("Peneroka")
}

enum class AilmentType(val label: String, val icon: String) {
    NONE("Sihat", ""),
    LUKA_BERDARAH("Luka Berdarah", "🩸"),
    JANGKITAN("Jangkitan Demam", "🦠"),
    BISA_ULAR("Bisa Ular", "🐍")
}

enum class Season(val label: String) {
    SUBUR("Musim Subur"),
    KEMARAU("Musim Kemarau"),
    MONSUN("Musim Monsun"),
    DINGIN("Musim Dingin")
}

enum class WeatherType(val label: String) {
    CERAH("Cerah"),
    BERANGIN("Berangin"),
    HUJAN("Hujan Lebat"),
    KEMARAU_TERIK("Kemarau Terik"),
    MALAM_DINGIN("Malam Dingin")
}
enum class BiomeType(val code: Byte, val label: String) {
    LEMBAH_SUBUR(0, "Lembah Subur"),
    BUKIT_BERBATU(1, "Bukit Berbatu"),
    HUTAN_RIMBA(2, "Hutan Rimba"),
    PADANG_BURUAN(3, "Padang Buruan");

    companion object {
        fun fromCode(c: Byte): BiomeType = entries.firstOrNull { it.code == c } ?: LEMBAH_SUBUR
    }
}


enum class CivStage(val stageNumber: Int, val label: String) {
    NOMAD(1, "Kelompok Nomad"),
    KAMPUNG(2, "Kampung Berpagar"),
    TUKANG(3, "Masyarakat Tukang"),
    PEKAN(4, "Pekan Makmur"),
    PERSEKUTUAN(5, "Persekutuan Penempatan"),
    ZAMAN_GANGSA(6, "Zaman Gangsa"),
    KERAJAAN_BERDAULAT(7, "Kerajaan Berdaulat"),
    ZAMAN_BESI(8, "Zaman Besi & Pelayaran"),
    EMPAYAR_NUSANTARA(9, "Empayar Nusantara"),
    ERA_DINASTI(10, "Era Dinasti Agung")
}

enum class ResourceType(val label: String) {
    POKOK_BALAK("Pokok Balak"),
    RANTING("Ranting Kering"),
    SEMAK_BUAH("Buah Liar"),
    BATU_TAJAM("Batu Tajam"),
    BATU_BULAT("Batu Bulat"),
    TANAH_LIAT("Tanah Liat"),
    ROTAN("Rotan & Akar"),
    HERBA("Herba Hutan"),
    RUMPUT_KERING("Rumput Kering"),
    BIJIH_LOGAM("Bijih Logam")
}

enum class ItemType(val label: String) {
    KAYU("Kayu"),
    RANTING("Ranting"),
    DEDAUN("Dedaun"),
    ROTAN("Rotan"),
    RUMPUT_KERING("Rumput Kering"),
    BUAH("Buah Liar"),
    DAGING_MENTAH("Daging Mentah"),
    DAGING_SALAI("Daging Salai"),
    HERBA("Herba"),
    BATU_TAJAM("Batu Tajam"),
    BATU_BULAT("Batu Bulat"),
    TANAH_LIAT("Tanah Liat"),
    KULIT("Kulit Haiwan"),
    TULANG("Tulang"),
    BENIH("Benih Liar"),
    ANAK_POKOK("Anak Pokok Balak"),
    KAPAK_BATU("Kapak Batu"),
    LEMBING("Lembing"),
    PISAU_BATU("Pisau Batu"),
    TUKUL_BATU("Tukul Batu"),
    OBOR_API("Obor Api"),
    PERIUK_TANAH("Periuk Tanah"),
    KENDI_AIR("Kendi Air"),
    PAKAIAN_KULIT("Pakaian Kulit"),
    CANGKUL("Cangkul Primitif"),
    BIJIH_LOGAM("Bijih Logam"),
    ALAT_GANGSA("Alat Gangsa"),
    PERAHU_KAYU("Perahu Kayu"),
    SENJATA_BESI("Senjata Besi")
}

enum class StructureType(val label: String) {
    UNGGUN_API("Unggun Api"),
    PONDOK_DAUN("Pondok Daun"),
    PONDOK_KEKAL("Pondok Keluarga"),
    RAK_SALAI("Rak Salai & Stor"),
    PERIGI("Takungan Perigi"),
    PETAK_TANAMAN("Petak Tanaman"),
    SEMAIAN_POKOK("Semaian Pokok"),
    PAGAR_KAYU("Pagar Pancang"),
    JAMBATAN_KAYU("Jambatan Kayu"),
    BENGKEL_TUKANG("Bengkel Tukang"),
    BATU_NISAN("Pusara"),
    // Bangunan Era Pekan Makmur (Tahap 4+)
    RUMAH_BATU("Rumah Batu"),
    RUMAH_AGAM("Rumah Bangsawan"),
    JELAPANG("Jelapang Besar"),
    RUMAH_UBAT("Rumah Tabib"),
    PASAR_BARTER("Pasar Pekan"),
    // Bangunan Era Persekutuan Penempatan (Tahap 5)
    MENARA_KAWAL("Menara Kawalan"),
    BALAI_AGUNG("Balai Persekutuan"),
    JETI_KAYU("Jeti Sungai"),
    PONDOK_SINGGAH("Pondok Singgah"),
    // Bangunan Era Baharu (Tahap 6..10+)
    RELAU_GANGSA("Relau Gangsa"),
    ISTANA_DIRAJA("Istana Diraja"),
    KOTA_KUBU("Kota Kubu Batu"),
    MENARA_ILMU("Menara Ilmu & Pustaka"),
    MONUMEN_DINASTI("Monumen Dinasti")
}

enum class ActionType(val label: String, val icon: String) {
    IDLE("Memerhati sekitar", "..."),
    CARI_AIR("Mencari air sungai", "💧"),
    CARI_MAKAN("Mencari makanan", "🍎"),
    TEBANG_KAYU("Mengumpul kayu", "🪓"),
    KUTIP_SUMBER("Mengutip bahan alam", "🪨"),
    MEMBURU("Memburu haiwan", "🏹"),
    CIPTA_ALAT("Bereksperimen alat", "💡"),
    BINA("Membina kemudahan", "⛺"),
    TIDUR("Berehat / Tidur", "💤"),
    PANAS_BADAN("Memanaskan badan", "🔥"),
    RAWAT_DIRI("Merawat luka/sakit", "🌿"),
    RAWAT_RAKAN("Merawat penduduk", "🩺"),
    TANAM_TUAI("Menjaga kebun", "🌱"),
    BARTER("Bertukar barang", "🤝"),
    KARAVAN("Karavan dagang", "🎒"),
    BERPESTA("Berpesta di unggun", "🎉"),
    ZIARAH("Menziarahi pusara", "🕯️"),
    HIJRAH("Membuka kampung baharu", "🏕️"),
    SERBU("Rampasan sumber!", "⚔️"),
    BERSOSIAL("Berbual di unggun", "💬"),
    MERANTAU("Meneroka kawasan", "🧭"),
    JAGA_ANAK("Menjaga & menyuap anak", "🍼"),
    LINDUNG("Melindungi dari pemangsa!", "🛡️"),
    LARI("Melarikan diri!", "⚠️"),
    EKSPEDISI("Ekspedisi Peneroka", "🗺️"),
    SERANG_SARANG("Bersihkan Sarang Pemangsa!", "🔥")
}

enum class WildlifeKind(val label: String, val isPredator: Boolean) {
    ARNAB("Arnab Hutan", false),
    RUSA("Rusa", false),
    BABI_HUTAN("Babi Hutan", false),
    PEMANGSA_MALAM("Harimau Dahan", true)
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
            name = obj.optString("name", "Tebing Sungai"),
            centerX = obj.optDouble("centerX", 125.0).toFloat(),
            centerY = obj.optDouble("centerY", 125.0).toFloat(),
            founderName = obj.optString("founderName", "Perintis"),
            foundedYear = obj.optInt("foundedYear", 1),
            chiefId = if (obj.has("chiefId")) obj.getInt("chiefId") else null,
            festivalTimer = obj.optDouble("festivalTimer", 0.0).toFloat(),
            festivalReason = obj.optString("festivalReason", ""),
            kingdomId = if (obj.has("kingdomId")) obj.getInt("kingdomId") else null
        )
    }
}

enum class MysterySiteType(val label: String, val icon: String, val loreNote: String) {
    GUA_PURBA("Gua Purba", "🕳️", "menemui lukisan dinding & rahsia ilmu kuno di Gua Purba"),
    MATA_AIR_PANAS("Mata Air Panas", "♨️", "menemui kolam Mata Air Panas berkhasiat penyembuh"),
    BATU_MONOLIT("Batu Monolit", "🗿", "mentafsir ukiran bintang pada Batu Monolit gergasi"),
    LOMBONG_LAMA("Lombong Lama", "⛏️", "menjumpai urat bijih logam berharga di Lombong Lama")
}

data class MysterySite(
    val id: Int,
    val type: MysterySiteType,
    val x: Float,
    val y: Float,
    var discovered: Boolean = false,
    var discoveredBy: String = "",
    var discoveredYear: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("discovered", discovered)
        put("discoveredBy", discoveredBy)
        put("discoveredYear", discoveredYear)
    }

    companion object {
        fun fromJson(obj: JSONObject): MysterySite = MysterySite(
            id = obj.getInt("id"),
            type = runCatching { MysterySiteType.valueOf(obj.getString("type")) }.getOrDefault(MysterySiteType.GUA_PURBA),
            x = obj.getDouble("x").toFloat(),
            y = obj.getDouble("y").toFloat(),
            discovered = obj.optBoolean("discovered", false),
            discoveredBy = obj.optString("discoveredBy", ""),
            discoveredYear = obj.optInt("discoveredYear", 0)
        )
    }
}

data class PredatorDen(
    val id: Int,
    val x: Float,
    val y: Float,
    var hp: Float = 100f,
    var spawnCooldown: Float = 35f
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("hp", hp.toDouble())
        put("spawnCooldown", spawnCooldown.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject): PredatorDen = PredatorDen(
            id = obj.getInt("id"),
            x = obj.getDouble("x").toFloat(),
            y = obj.getDouble("y").toFloat(),
            hp = obj.optDouble("hp", 100.0).toFloat(),
            spawnCooldown = obj.optDouble("spawnCooldown", 35.0).toFloat()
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
            name = obj.optString("name", "Kerajaan Lembah"),
            colorHex = obj.optLong("colorHex", 0xFFFFD166),
            capitalVillageId = obj.optInt("capitalVillageId", 1),
            foundedYear = obj.optInt("foundedYear", 1)
        )
    }
}

enum class WorldEventType(val label: String, val icon: String, val isDisaster: Boolean) {
    // 4 Bencana Organik
    BANJIR_KILAT("Banjir Kilat", "🌊", true),
    RIBUT_TAUFAN("Ribut Taufan", "🌪️", true),
    GEMPA_BUMI("Gempa Bumi", "🌋", true),
    SERANGAN_BELALANG("Serangan Belalang", "🦗", true),
    // 4 Rahmat Organik
    MUSIM_BUAH("Musim Buah Melimpah", "🌸", false),
    HUJAN_METEOR("Hujan Meteor Bertuah", "🌠", false),
    PENGEMBARA_BIJAK("Pengembara Bijaksana", "🧭", false),
    HUJAN_PENAWAR("Embun Penawar", "🌈", false),
    NOMAD_ASING("Kumpulan Nomad Asing", "🐪", false)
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
    var thirst: Float = 15f,      // tinggi = dahaga
    var hunger: Float = 15f,      // tinggi = lapar
    var energy: Float = 95f,      // rendah = letih
    var bodyTemp: Float = 50f,    // 50 = ideal, <25 sejuk, >80 panas
    var health: Float = 100f,     // 0 = mati
    var morale: Float = 75f,      // 0..100
    var curiosity: Float = 50f,   // 0..100

    // Phase 2: Medical, Genetics & Leadership
    var ailment: AilmentType = AilmentType.NONE,
    var ailmentSeverity: Float = 0f,
    var pregnancyTimer: Float = -1f, // >= 0 sedang mengandung (saat simulasi)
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
    var thoughtText: String = "Meninjau kawasan baru...",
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
        } else {
            inventory[item] = left
        }
        return true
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
        put("personalDiary", JSONArray(personalDiary))
    }

    companion object {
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
                thoughtText = obj.optString("thoughtText", "Meninjau kawasan..."),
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
                personalDiary = diary
            )
        }
    }
}

/**
 * Tukar nombor tahun dalaman simulasi (bermula 1) kepada tahun kalendar sejarah (500 BC -> 1 BC -> 1 AD -> ...).
 * Tiada Tahun 0 dalam kalendar sebenar; 100% serasi dengan fail simpanan lama.
 */
fun formatWorldYear(simYear: Int): String {
    val y = simYear.coerceAtLeast(1)
    return if (y <= 500) "${501 - y} BC" else "${y - 500} AD"
}

enum class DivinePower(
    val label: String,
    val icon: String,
    val isBlessing: Boolean,
    val description: String
) {
    // 6 Rahmat (Blessings)
    MUSIM_BUAH("Musim Buah", "🌸", true, "Penuhkan buah & herba, tumbuh semak baharu serta percepat kebun."),
    EMBUN_PENAWAR("Embun Penawar", "🌈", true, "Sembuhkan penyakit, luka & pulihkan kesihatan penduduk."),
    HUJAN_METEOR("Hujan Meteor", "🌠", true, "Jatuhkan bijih logam & batu di lokasi + lonjak IQ & semangat."),
    TUNAS_SUBUR("Tunas Subur", "🌳", true, "Tumbuhkan pokok balak & buah baharu serta suburkan tanaman."),
    PESTA_KAMPUNG("Pesta Kampung", "🎉", true, "Cetus Pesta Agung di kampung terdekat & naikkan moral."),
    SERU_PENGEMBARA("Pengembara Bijak", "🧭", true, "Seru pengembara bijaksana (IQ tinggi + ilmu kraf) ke lokasi."),

    // 6 Sumpahan (Curses)
    BANJIR_KILAT("Banjir Kilat", "🌊", false, "Hujan lebat & banjir kilat melanda tebing sungai & kebun."),
    RIBUT_TAUFAN("Ribut Taufan", "🌪️", false, "Angin kencang memalapkan unggun api & menguji pondok."),
    GEMPA_BUMI("Gempa Bumi", "🌋", false, "Gegaran kuat tepat di titik ketik — goncang binaan & bongkar batu."),
    SERANGAN_BELALANG("Serangan Belalang", "🦗", false, "Kawanan belalang memusnahkan tanaman & buah liar sekitar."),
    API_LANGIT("Api Langit", "🔥", false, "Turunkan api langit & cetus kebakaran padang di titik sasaran."),
    WABAK_DEMAM("Wabak Demam", "☠️", false, "Sebarkan wabak demam kepada penduduk berdekatan titik ketik.")
}

data class DivinePulse(
    val x: Float,
    val y: Float,
    val colorHex: Long,
    var life: Float = 1.6f,
    val maxLife: Float = 1.6f
)
