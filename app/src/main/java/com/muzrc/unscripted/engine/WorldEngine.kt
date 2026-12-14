package com.muzrc.unscripted.engine

import com.muzrc.unscripted.audio.SoundEngine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class HudStats(
    val year: Int = 1,
    val day: Int = 1,
    val timeOfDay: Float = 0.25f,
    val season: Season = Season.SUBUR,
    val weather: WeatherType = WeatherType.CERAH,
    val temperatureC: Int = 29,
    val population: Int = 0,
    val npcCount: Int = 0,
    val maxGeneration: Int = 1,
    val totalFood: Int = 0,
    val totalWood: Int = 0,
    val totalStone: Int = 0,
    val totalClay: Int = 0,
    val totalHerbs: Int = 0,
    val totalMetal: Int = 0,
    val totalTools: Int = 0,
    val totalBronze: Int = 0,
    val totalBoats: Int = 0,
    val structureCount: Int = 0,
    val villageCount: Int = 1,
    val activeFires: Int = 0,
    val activeFestivals: Int = 0,
    val chiefName: String = "",
    val civStage: CivStage = CivStage.NOMAD,
    val stageLabel: String = CivStage.NOMAD.label,
    val dynastyNumber: Int = 0,
    val fps: Int = 60,
    val autoThrottled: Boolean = false,
    val activeEventLabel: String = "",
    val activeEventIcon: String = "",
    val activeEventIsDisaster: Boolean = false,
    val activeEventX: Float = -1f,
    val activeEventY: Float = -1f
)

data class OfflineCatchUpReport(
    val recordedAtMs: Long,
    val leftAtMs: Long,
    val elapsedRealSec: Long,
    val simulatedSec: Long,
    val ticksExecuted: Int,
    val dtStepSec: Float,
    val cpuDurationMs: Long,
    val wasCapped: Boolean,
    val startYear: Int,
    val startDay: Int,
    val endYear: Int,
    val endDay: Int,
    val startPop: Int,
    val endPop: Int,
    val births: Int,
    val deaths: Int,
    val startStage: CivStage,
    val endStage: CivStage,
    val startVillages: Int,
    val endVillages: Int,
    val newBuildingsByType: Map<String, Int>,
    val newDiscoveriesCount: Int,
    val highlights: List<ChronicleEntry>,
    val macroDaysExecuted: Int = 0,
    val microTicksExecuted: Int = 0
)

class WorldEngine(
    var config: WorldConfig = WorldConfig(),
    private val soundEngine: SoundEngine? = null
) {
    val gridSize: Int get() = config.mapSize.gridSize

    // Lightweight terrain arrays: 0=rumput, 1=air sungai, 2=pasir/tebing, 3=batu
    lateinit var terrain: ByteArray
    lateinit var biomes: ByteArray
    lateinit var footpaths: ByteArray
    private var riverMinY: IntArray = IntArray(1)
    private var riverMaxY: IntArray = IntArray(1)
    val completedBridgeSegmentIds = hashSetOf<Int>()
    val completedBridgeCrossings = mutableListOf<Triple<Float, Float, Float>>()

    // Kolam NPC Warga Kampung Ultra-Ringan (Primitive Arrays / Zero-GC, sehingga 180 NPC tanpa panaskan telefon)
    companion object {
        const val MAX_AMBIENT_NPCS = 10000
        const val MAX_SETTLERS = 1000
        private const val OFFLINE_MACRO_THRESHOLD_SEC = 900L
        private const val OFFLINE_MICRO_TAIL_SEC = 300L
        private val STORAGE_TYPES = listOf(StructureType.JELAPANG, StructureType.RAK_SALAI)
        private val HOUSE_TYPES = listOf(
            StructureType.PONDOK_DAUN, StructureType.PONDOK_KEKAL,
            StructureType.RUMAH_BATU, StructureType.RUMAH_AGAM
        )
        private val UPGRADE_TO_KEKAL = listOf(StructureType.PONDOK_DAUN)
        private val UPGRADE_TO_BATU = listOf(StructureType.PONDOK_KEKAL, StructureType.PONDOK_DAUN)
        private val UPGRADE_TO_AGAM = listOf(StructureType.RUMAH_BATU, StructureType.PONDOK_KEKAL)
    }
    var npcCount: Int = 0
    val npcX = FloatArray(MAX_AMBIENT_NPCS)
    val npcY = FloatArray(MAX_AMBIENT_NPCS)
    val npcTx = FloatArray(MAX_AMBIENT_NPCS)
    val npcTy = FloatArray(MAX_AMBIENT_NPCS)
    val npcHomeX = FloatArray(MAX_AMBIENT_NPCS)
    val npcHomeY = FloatArray(MAX_AMBIENT_NPCS)
    val npcVillageId = IntArray(MAX_AMBIENT_NPCS)
    val npcState = ByteArray(MAX_AMBIENT_NPCS)      // 0=JALAN/AKTIF, 1=TIDUR_DALAM_RUMAH, 2=BANTU, 3=LARI
    val npcTimer = FloatArray(MAX_AMBIENT_NPCS)
    val npcPhase = FloatArray(MAX_AMBIENT_NPCS)
    val npcColorIdx = ByteArray(MAX_AMBIENT_NPCS)
    val npcRole = ByteArray(MAX_AMBIENT_NPCS)       // 0=warga, 1=ladang/stor, 2=baiki
    private var npcAiCursor: Int = 0
    private var npcSyncAccum: Float = 0f
    private val cachedVillageHubs = hashMapOf<Int, List<Structure>>()
    private val cachedVillageFarms = hashMapOf<Int, List<Structure>>()
    private val cachedVillageStorages = hashMapOf<Int, List<Structure>>()
    private val cachedVillageDamaged = hashMapOf<Int, List<Structure>>()

    val settlers = mutableListOf<Settler>()
    val resources = mutableListOf<ResourceNode>()
    val structures = mutableListOf<Structure>()
    val wildlife = mutableListOf<Wildlife>()
    val villages = mutableListOf<VillageInfo>()
    val kingdoms = mutableListOf<KingdomInfo>()
    val mysterySites = mutableListOf<MysterySite>()
    val predatorDens = mutableListOf<PredatorDen>()
    val wildfires = mutableListOf<FireSpot>()
    val floatingIcons = mutableListOf<FloatingIcon>()
    val particles = mutableListOf<WorldParticle>()
    val divinePulses = mutableListOf<DivinePulse>()
    val chronicle = ChronicleEngine()

    private val cryptoRng = FastRng()
    private val brain = SettlerBrain(cryptoRng)
    private val socialGenetics = SocialGenetics(cryptoRng)

    // Penimbal memori praperuntukan untuk jambatan Rust JNI (sifar alokasi GC setiap tick)
    private var auraSxBuf = FloatArray(1024)
    private var auraSyBuf = FloatArray(1024)
    private var auraFlagsBuf = IntArray(1024)
    private var auraStXBuf = FloatArray(256)
    private var auraStYBuf = FloatArray(256)
    private var auraStTypeBuf = IntArray(256)
    private var auraStFuelBuf = FloatArray(256)
    private var bridgeXBuf = FloatArray(64)
    private var bridgeYBuf = FloatArray(64)
    private var cachedBridgeCount: Int = 0
    private val npcHelpedIdxBuf = IntArray(MAX_AMBIENT_NPCS)
    private var movTxBuf = FloatArray(1024)
    private var movTyBuf = FloatArray(1024)
    private var movSpdBuf = FloatArray(1024)
    private var movArrBuf = FloatArray(1024)
    private var movFlagsBuf = IntArray(1024)
    private var movAnimBuf = FloatArray(1024)
    private var movStatusBuf = ByteArray(1024)
    private var crXBuf = FloatArray(16)
    private var crNyBuf = FloatArray(16)
    private var crSyBuf = FloatArray(16)
    private var wlXBuf = FloatArray(128)
    private var wlYBuf = FloatArray(128)
    private var wlTxBuf = FloatArray(128)
    private var wlTyBuf = FloatArray(128)
    private var wlPredBuf = ByteArray(128)
    private var defXBuf = FloatArray(512)
    private var defYBuf = FloatArray(512)
    private var defR2Buf = FloatArray(512)

    // Simulation Clock (1 day = 60 sim seconds)
    var totalSimSeconds: Double = 15.0
    var currentYear: Int = 1
    var currentDay: Int = 1
    var timeOfDay: Float = 0.25f
    var currentSeason: Season = Season.SUBUR
    var currentWeather: WeatherType = WeatherType.CERAH
    var temperatureC: Int = 29
    var civStage: CivStage = CivStage.NOMAD
    var dynastyNumber: Int = 0
    var dynastyName: String = ""
    var dynastyStartYear: Int = 0
    var activeEvent: ActiveWorldEvent? = null
    private var eventCooldownDays: Int = 5
    private var eventPulseAccum: Float = 0f

    // Runtime controls
    var speedMultiplier: Int = 1 // 0=pause, 1, 3, 10
    var autoThrottled: Boolean = false
    var currentFps: Int = 60
    var autoSaveIntervalYears: Int = 3
    var lastAutoSaveYear: Int = 1
    var needsAutoSave: Boolean = false
    var lastSavedAtMs: Long = 0L
    @Volatile
    private var isOfflineHeadless: Boolean = false
    internal val isHeadlessMode: Boolean get() = isOfflineHeadless

    // Cache indeks pantas O(1) untuk laluan panas (live FPS & offline catch-up)
    private val settlerById = hashMapOf<Int, Settler>()
    private var structCacheDirty: Boolean = true
    private val villageStructCounts = hashMapOf<Int, IntArray>()
    private val villageHouseCounts = hashMapOf<Int, Int>()
    private val villageGoodHouseSet = hashSetOf<Int>()
    private val villageAnyHouseSet = hashSetOf<Int>()
    private var hasAnyJettyCached: Boolean = false
    private var incompleteBridgeCountCached: Int = 0
    private val perimeterFenceSlotCache = hashMapOf<Int, List<Pair<Float, Float>>>()
    private val villageFenceOpenCache = hashMapOf<Int, Boolean>()

    private var nextEntityId: Int = 1
    private var brainCursor: Int = 0
    private var recentDeathsThisDecade: Int = 0
    private var socialPulseAccum: Float = 0f
    private var rainTickSoundAccum: Float = 0f
    private var smokeEmitAccum: Float = 0f

    // Name banks
    private val borneoMale = listOf("Awang", "Lajim", "Kinsung", "Matusin", "Anding", "Bansuang", "Majimbun", "Tinus", "Gundohing", "Jaimon", "Raimin", "Saiman", "Daud", "Haris", "Rizal", "Jali", "Salim", "Bakar", "Yusof", "Latif", "Nordin", "Kadir", "Hamid", "Sabri", "Azlan", "Fauzi", "Razak", "Hassan")
    private val borneoFemale = listOf("Dayang", "Sitti", "Dundun", "Rumina", "Sendi", "Kintan", "Liah", "Maimun", "Rosni", "Salmah", "Jamilah", "Nadia", "Kalsum", "Mina", "Aini", "Masnah", "Rahmah", "Zainab", "Hajar", "Laila", "Noraini", "Faridah", "Halimah", "Suraya", "Ramlah", "Aishah", "Nora", "Zura")
    private val nusantaraMale = listOf("Arya", "Damar", "Tirta", "Bima", "Jaya", "Wira", "Tuah", "Megat", "Raden", "Bayu", "Surya", "Putra", "Jebat", "Kasturi", "Lekir", "Lekiu", "Satria", "Panji", "Gajah", "Indra", "Candra", "Mahendra", "Baskara", "Nusa")
    private val nusantaraFemale = listOf("Kirana", "Sekar", "Ratna", "Mayang", "Melur", "Cempaka", "Lestari", "Sari", "Indah", "Dewi", "Mawar", "Kartika", "Nirmala", "Puspa", "Bunga", "Kencana", "Seroja", "Dahlia", "Anggun", "Mentari", "Cahaya", "Puspita", "Widya", "Intan")
    private val universalMale = listOf("Kael", "Torin", "Bran", "Oren", "Dax", "Riven", "Sol", "Vane", "Draven", "Cyrus", "Milo", "Rowan", "Silas", "Gideon", "Tarek", "Nolan", "Alaric", "Dorian", "Ezra", "Jorah")
    private val universalFemale = listOf("Lyra", "Mira", "Senna", "Aria", "Vera", "Talia", "Kara", "Nyla", "Rhea", "Elara", "Freya", "Iris", "Nora", "Sora", "Elena", "Cora", "Zara", "Lina", "Yara", "Maya")

    init {
        generateNewWorld(config)
    }

    fun allocateId(): Int = nextEntityId++

    internal fun logLive(year: Int, day: Int, text: String, x: Float, y: Float, importance: Int = 3) {
        if (!isOfflineHeadless) {
            chronicle.recordLive(year, day, text, x, y, importance)
        }
    }

    internal fun markStructuresDirty(fenceAffected: Boolean = false) {
        structCacheDirty = true
        if (fenceAffected) {
            villageFenceOpenCache.clear()
        }
    }

    internal fun rebuildSettlerIndex() {
        settlerById.clear()
        for (s in settlers) {
            if (s.isAlive) settlerById[s.id] = s
        }
    }

    internal fun registerNewSettlers(list: List<Settler>) {
        for (s in list) {
            if (s.isAlive) settlerById[s.id] = s
        }
    }

    fun findSettlerById(id: Int): Settler? {
        if (settlerById.isEmpty() && settlers.isNotEmpty()) {
            rebuildSettlerIndex()
        }
        return settlerById[id]?.takeIf { it.isAlive }
    }

    private fun ensureStructCache() {
        if (!structCacheDirty) return
        villageStructCounts.clear()
        villageHouseCounts.clear()
        villageGoodHouseSet.clear()
        villageAnyHouseSet.clear()
        hasAnyJettyCached = false
        incompleteBridgeCountCached = 0
        val typeCount = StructureType.entries.size
        for (st in structures) {
            val vid = st.villageId
            val arr = villageStructCounts.getOrPut(vid) { IntArray(typeCount) }
            arr[st.type.ordinal]++
            when (st.type) {
                StructureType.RUMAH_AGAM, StructureType.RUMAH_BATU -> {
                    villageHouseCounts[vid] = (villageHouseCounts[vid] ?: 0) + 1
                    villageGoodHouseSet.add(vid)
                    villageAnyHouseSet.add(vid)
                }
                StructureType.PONDOK_KEKAL, StructureType.PONDOK_DAUN -> {
                    villageHouseCounts[vid] = (villageHouseCounts[vid] ?: 0) + 1
                    villageAnyHouseSet.add(vid)
                }
                StructureType.JETI_KAYU -> hasAnyJettyCached = true
                StructureType.JAMBATAN_KAYU -> {
                    if (st.id !in completedBridgeSegmentIds) incompleteBridgeCountCached++
                }
                else -> {}
            }
        }
        structCacheDirty = false
    }

    internal fun hasGoodHouseInVillage(villageId: Int): Boolean {
        ensureStructCache()
        return villageId in villageGoodHouseSet
    }

    internal fun hasAnyHouseInVillage(villageId: Int): Boolean {
        ensureStructCache()
        return villageId in villageAnyHouseSet
    }

    private fun playDiscoverySound() {
        if (!isOfflineHeadless) soundEngine?.playDiscoveryChime()
    }

    private fun playGatherSound() {
        if (!isOfflineHeadless) soundEngine?.playGatherTap()
    }

    fun spawnFloatingIcon(icon: String, x: Float, y: Float) {
        if (isOfflineHeadless) return
        if (floatingIcons.size >= 40) floatingIcons.removeAt(0)
        floatingIcons.add(FloatingIcon(icon = icon, x = x, y = y))
    }

    fun spawnParticles(type: ParticleType, x: Float, y: Float, count: Int) {
        if (isOfflineHeadless) return
        repeat(count) {
            if (particles.size >= 90) particles.removeAt(0)
            val vx = when (type) {
                ParticleType.SMOKE -> (cryptoRng.nextFloat() - 0.5f) * 0.45f
                ParticleType.WOODCHIP -> (cryptoRng.nextFloat() - 0.5f) * 2.2f
            }
            val vy = when (type) {
                ParticleType.SMOKE -> -(0.55f + cryptoRng.nextFloat() * 0.65f)
                ParticleType.WOODCHIP -> (cryptoRng.nextFloat() - 0.5f) * 2.2f
            }
            val life = if (type == ParticleType.SMOKE) 2.2f else 0.7f
            particles.add(WorldParticle(type, x, y, vx, vy, life, life))
        }
    }

    fun generateNextPersonName(gender: Gender): String = pickName(gender, nextEntityId)

    fun getVillageName(villageId: Int): String =
        villages.firstOrNull { it.id == villageId }?.name ?: "Tebing Sungai"

    fun broadcastRespect(targetSettlerId: Int, villageId: Int, delta: Float) {
        val total = settlers.size
        if (total == 0) return
        val step = max(1, total / 48)
        val start = cryptoRng.nextInt(step)
        var updated = 0
        var i = start
        while (i < total && updated < 24) {
            val m = settlers[i]
            if (m.isAlive && m.villageId == villageId && m.id != targetSettlerId) {
                m.adjustRespect(targetSettlerId, delta)
                updated++
            }
            i += step
        }
    }

    @Synchronized
    fun generateNewWorld(newConfig: WorldConfig) {
        config = newConfig
        val n = gridSize
        terrain = ByteArray(n * n)
        biomes = ByteArray(n * n)
        footpaths = ByteArray(n * n)
        settlers.clear()
        resources.clear()
        structures.clear()
        wildlife.clear()
        villages.clear()
        kingdoms.clear()
        mysterySites.clear()
        predatorDens.clear()
        wildfires.clear()
        floatingIcons.clear()
        particles.clear()
        divinePulses.clear()
        chronicle.reset()

        totalSimSeconds = 15.0
        currentYear = 1
        currentDay = 1
        timeOfDay = 0.25f
        currentSeason = Season.SUBUR
        currentWeather = WeatherType.CERAH
        temperatureC = 29
        civStage = CivStage.NOMAD
        dynastyNumber = 0
        dynastyName = ""
        dynastyStartYear = 0
        activeEvent = null
        eventCooldownDays = 5
        eventPulseAccum = 0f
        nextEntityId = 1
        brainCursor = 0
        recentDeathsThisDecade = 0
        socialPulseAccum = 0f
        lastAutoSaveYear = 1
        lastSavedAtMs = 0L
        needsAutoSave = false

        val mapRng = Random(config.seedToLong())

        // 1. Lukis aliran sungai melengkung prosedural
        val riverStartY = n * (0.28f + mapRng.nextFloat() * 0.44f)
        val amp1 = n * (0.08f + mapRng.nextFloat() * 0.08f)
        val amp2 = n * 0.04f
        val freq1 = (2.0 * PI) / n
        val phase1 = mapRng.nextFloat() * 6.28f
        val riverHalfWidth = when (config.terrainPreset) {
            TerrainPreset.LEMBAH_SUBUR -> 3.8f
            TerrainPreset.DATARAN_BERBATU -> 2.1f
            else -> 2.9f
        }

        for (x in 0 until n) {
            val centerY = riverStartY + sin(x * freq1 + phase1).toFloat() * amp1 + cos(x * freq1 * 2.1 + phase1).toFloat() * amp2
            for (y in 0 until n) {
                val dist = abs(y - centerY)
                val idx = y * n + x
                terrain[idx] = when {
                    dist <= riverHalfWidth -> 1.toByte()
                    dist <= riverHalfWidth + 2.2f -> 2.toByte()
                    config.terrainPreset == TerrainPreset.DATARAN_BERBATU && mapRng.nextFloat() < 0.08f -> 3.toByte()
                    else -> 0.toByte()
                }
            }
        }

        computeRiverBounds()
        generateBiomesGrid(n)
        NativeSimBridge.setTerrain(n, terrain)
        completedBridgeSegmentIds.clear()
        completedBridgeCrossings.clear()
        cachedBridgeCount = 0
        perimeterFenceSlotCache.clear()
        markStructuresDirty(fenceAffected = true)
        settlerById.clear()
        npcCount = 0
        npcAiCursor = 0
        npcSyncAccum = 0f

        // 2. Tabur sumber alam
        val treeDensity = when (config.terrainPreset) {
            TerrainPreset.LEMBAH_SUBUR -> (n * 1.4f).toInt().coerceAtMost(560)
            TerrainPreset.DATARAN_BERBATU -> (n * 0.55f).toInt().coerceAtMost(240)
            else -> (n * 0.95f).toInt().coerceAtMost(420)
        }
        val berryCount = (n * 0.55f).toInt().coerceAtMost(220)
        val flintCount = (if (config.terrainPreset == TerrainPreset.DATARAN_BERBATU) (n * 0.7f).toInt() else (n * 0.35f).toInt()).coerceAtMost(200)
        val rotanCount = (n * 0.45f).toInt().coerceAtMost(180)
        val rantingCount = (n * 0.5f).toInt().coerceAtMost(200)
        val clayCount = (n * 0.3f).toInt().coerceAtMost(140)
        val herbCount = (n * 0.25f).toInt().coerceAtMost(115)

        spawnNodes(ResourceType.POKOK_BALAK, treeDensity, 5, mapRng, preferBank = false)
        spawnNodes(ResourceType.SEMAK_BUAH, berryCount, 5, mapRng, preferBank = false)
        spawnNodes(ResourceType.BATU_TAJAM, flintCount, 4, mapRng, preferBank = false)
        spawnNodes(ResourceType.BATU_BULAT, (flintCount * 0.6f).toInt(), 4, mapRng, preferBank = true)
        spawnNodes(ResourceType.ROTAN, rotanCount, 4, mapRng, preferBank = false)
        spawnNodes(ResourceType.RANTING, rantingCount, 5, mapRng, preferBank = false)
        spawnNodes(ResourceType.TANAH_LIAT, clayCount, 5, mapRng, preferBank = true)
        spawnNodes(ResourceType.HERBA, herbCount, 3, mapRng, preferBank = false)
        spawnNodes(ResourceType.RUMPUT_KERING, (n * 0.35f).toInt(), 4, mapRng, preferBank = false)
        spawnBiomeNodes(ResourceType.BIJIH_LOGAM, BiomeType.BUKIT_BERBATU, (n * 0.16f).toInt().coerceIn(14, 52), 5, mapRng)
        spawnBiomeNodes(ResourceType.HERBA, BiomeType.HUTAN_RIMBA, (n * 0.14f).toInt().coerceIn(10, 36), 4, mapRng)

        // 3. Zon mendarat dekat tebing sungai
        val centerX = n / 2f
        var spawnY = n / 2f
        for (dy in -n / 3..n / 3) {
            val ty = (n / 2 + dy).coerceIn(10, n - 10)
            if (terrain[ty * n + (n / 2)] == 2.toByte()) {
                spawnY = (ty + 5).coerceIn(10, n - 10).toFloat()
                break
            }
        }

        // Daftar Kampung Pertama
        villages.add(
            VillageInfo(
                id = 1,
                name = "Tebing Sungai",
                centerX = centerX,
                centerY = spawnY,
                founderName = "Kumpulan Perintis",
                foundedYear = 1
            )
        )

        // 4. Lahirkan kumpulan perintis awal
        val clothesPalette = listOf(0xFF4A7C59, 0xFF6B705C, 0xFF8D6E63, 0xFF5C6B73, 0xFFB07D62, 0xFF52796F, 0xFF7F5539, 0xFF6D597A)
        val skinPalette = listOf(0xFFD9A679, 0xFFC68E62, 0xFFE3B78F, 0xFFB57C52)

        for (i in 0 until config.pioneerCount) {
            val gender = when (config.genderMode) {
                GenderMode.SEIMBANG -> if (i % 2 == 0) Gender.LELAKI else Gender.PEREMPUAN
                GenderMode.RAWAK -> if (cryptoRng.nextBoolean()) Gender.LELAKI else Gender.PEREMPUAN
            }
            val customName = config.customPioneerNames.getOrNull(i)?.trim().orEmpty()
            val baseName = if (customName.isNotEmpty()) customName else pickName(gender, i)
            val age = when (config.ageMode) {
                AgeMode.DEWASA_MUDA -> (config.adultAge + cryptoRng.nextInt(9)).toFloat()
                AgeMode.CAMPURAN -> (config.adultAge + cryptoRng.nextInt(32)).toFloat()
            }
            val iq = rollIq(config.iqDistribution)
            val traits = rollTraits(config.traitBias)
            val rawSx = (centerX + (cryptoRng.nextFloat() - 0.5f) * 10f).coerceIn(6f, n - 7f)
            val rawSy = (spawnY + (cryptoRng.nextFloat() - 0.5f) * 10f).coerceIn(6f, n - 7f)
            val (sx, sy) = findNearestDryBuildSpot(rawSx, rawSy)

            val s = Settler(
                id = nextEntityId++,
                baseName = baseName,
                displayName = baseName,
                clanName = baseName,
                gender = gender,
                generation = 1,
                ageYears = age,
                iq = iq,
                traits = traits,
                skinColorHex = skinPalette[i % skinPalette.size],
                clothesColorHex = clothesPalette[i % clothesPalette.size],
                x = sx,
                y = sy,
                curiosity = (config.curiosityLevel.baseValue + (cryptoRng.nextFloat() - 0.5f) * 20f).coerceIn(10f, 95f)
            )
            if (i == 0 || i == 1) {
                config.startingTools.forEach { tool ->
                    when (tool) {
                        StartingTool.KAPAK_BATU -> { s.addItem(ItemType.KAPAK_BATU, 1); s.knownCrafts.add(ItemType.KAPAK_BATU) }
                        StartingTool.PISAU_BATU -> { s.addItem(ItemType.PISAU_BATU, 1); s.knownCrafts.add(ItemType.PISAU_BATU) }
                        StartingTool.LEMBING -> { s.addItem(ItemType.LEMBING, 1); s.knownCrafts.add(ItemType.LEMBING) }
                        StartingTool.BATU_API -> s.addItem(ItemType.BATU_TAJAM, 2)
                        StartingTool.PERIUK -> { s.addItem(ItemType.PERIUK_TANAH, 1); s.knownCrafts.add(ItemType.PERIUK_TANAH) }
                        StartingTool.MAKANAN_KERING -> s.addItem(ItemType.DAGING_SALAI, 3)
                        StartingTool.BENIH_LIAR -> s.addItem(ItemType.BENIH, 3)
                    }
                }
            }
            s.addDiary("Tahun 1: Tiba di tanah baharu bersama kumpulan perintis.")
            settlers.add(s)
        }

        // 5. Tabur haiwan liar
        val preyTotal = (n / 8).coerceIn(14, 45)
        val predatorTotal = when (config.wildlifePreset) {
            WildlifePreset.JINAK -> 0
            WildlifePreset.SEIMBANG -> (n / 55).coerceIn(2, 7)
            WildlifePreset.GANAS -> (n / 30).coerceIn(5, 14)
        }
        repeat(preyTotal) {
            val kind = when (mapRng.nextInt(10)) {
                in 0..4 -> WildlifeKind.ARNAB
                in 5..8 -> WildlifeKind.RUSA
                else -> WildlifeKind.BABI_HUTAN
            }
            spawnWildlife(kind, mapRng, centerX, spawnY)
        }
        repeat(predatorTotal) {
            spawnWildlife(WildlifeKind.PEMANGSA_MALAM, mapRng, centerX, spawnY)
        }

        val toolDesc = if (config.startingTools.isEmpty()) "tanpa sebarang alatan" else "dengan ${config.startingTools.size} jenis bekalan awal"
        chronicle.recordHistoric(
            1, 1,
            "${config.pioneerCount} perintis melangkah ke ${config.terrainPreset.label} $toolDesc. Kisah tamadun bermula.",
            centerX, spawnY, 9
        )
        spawnMysterySites(mapRng, centerX, spawnY)
        spawnPredatorDens(mapRng, centerX, spawnY)
        rebuildSettlerIndex()
        markStructuresDirty()
        recordCurrentYearMetrics()
        syncAmbientNpcs()
    }

    private fun spawnNodes(type: ResourceType, count: Int, maxAmt: Int, rng: Random, preferBank: Boolean) {
        val n = gridSize
        var placed = 0
        var tries = 0
        while (placed < count && tries < count * 8) {
            tries++
            val x = 4 + rng.nextInt(n - 8)
            val y = 4 + rng.nextInt(n - 8)
            val tile = terrain[y * n + x]
            if (tile == 1.toByte()) continue
            if (preferBank && tile != 2.toByte() && tries < count * 5) continue
            resources.add(
                ResourceNode(
                    id = nextEntityId++,
                    type = type,
                    x = x + rng.nextFloat(),
                    y = y + rng.nextFloat(),
                    amount = maxAmt,
                    maxAmount = maxAmt
                )
            )
            placed++
        }
    }

    private fun spawnWildlife(kind: WildlifeKind, rng: Random, avoidX: Float, avoidY: Float) {
        val n = gridSize
        for (attempt in 0..20) {
            val x = 6f + rng.nextFloat() * (n - 12)
            val y = 6f + rng.nextFloat() * (n - 12)
            if (terrain[y.toInt() * n + x.toInt()] == 1.toByte()) continue
            if (kind.isPredator && hypot(x - avoidX, y - avoidY) < 35f) continue
            wildlife.add(Wildlife(nextEntityId++, kind, x, y, x, y))
            return
        }
    }

    private fun pickName(gender: Gender, idx: Int): String {
        val pool = when (config.namingTheme) {
            NamingTheme.BORNEO -> if (gender == Gender.LELAKI) borneoMale else borneoFemale
            NamingTheme.NUSANTARA -> if (gender == Gender.LELAKI) nusantaraMale else nusantaraFemale
            NamingTheme.UNIVERSAL -> if (gender == Gender.LELAKI) universalMale else universalFemale
        }
        if (settlers.size >= pool.size * 2) {
            return pool[(idx + cryptoRng.nextInt(pool.size)) % pool.size]
        }
        val used = hashSetOf<String>()
        for (s in settlers) {
            if (s.isAlive) used.add(s.baseName)
        }
        val unused = pool.filter { it !in used }
        return if (unused.isNotEmpty()) {
            unused[(idx + cryptoRng.nextInt(unused.size)) % unused.size]
        } else {
            pool[(idx + cryptoRng.nextInt(pool.size)) % pool.size]
        }
    }

    private fun rollIq(dist: IqDistribution): Int = when (dist) {
        IqDistribution.BELL_CURVE -> (cryptoRng.nextGaussian() * 14.0 + 58.0).toInt().coerceIn(20, 98)
        IqDistribution.RENDAH -> (25 + cryptoRng.nextInt(20))
        IqDistribution.SEDERHANA -> (50 + cryptoRng.nextInt(20))
        IqDistribution.TINGGI -> (75 + cryptoRng.nextInt(22))
        IqDistribution.RAWAK -> (10 + cryptoRng.nextInt(90))
    }

    private fun rollTraits(bias: TraitBias): MutableSet<Trait> {
        val set = mutableSetOf<Trait>()
        val pool = when (bias) {
            TraitBias.KOPERASI -> listOf(Trait.RAJIN, Trait.PEMURAH, Trait.PENYAYANG, Trait.INGIN_TAHU, Trait.BERANI)
            TraitBias.INDIVIDUALISTIK -> listOf(Trait.TAMAK, Trait.AGRESIF, Trait.BERANI, Trait.PEMALAS, Trait.INGIN_TAHU)
            TraitBias.SEIMBANG -> Trait.entries
        }
        set.add(pool[cryptoRng.nextInt(pool.size)])
        val second = pool[cryptoRng.nextInt(pool.size)]
        if (second != set.first()) set.add(second)
        return set
    }

    fun isNight(): Boolean = timeOfDay >= 0.72f || timeOfDay < 0.20f

    @Synchronized
    fun step(realDeltaSec: Float) {
        if (speedMultiplier <= 0) return

        val startNs = System.nanoTime()

        var effectiveSpeed = speedMultiplier.toFloat()
        if (isNight() && settlers.isNotEmpty() && settlers.all { it.currentAction == ActionType.TIDUR }) {
            effectiveSpeed = max(effectiveSpeed, 8f)
        }

        val clampedReal = realDeltaSec.coerceAtMost(0.06f)
        val simDelta = (clampedReal * effectiveSpeed).coerceAtMost(1.2f)
        val subSteps = if (simDelta > 0.55f) 2 else 1
        val dt = simDelta / subSteps

        // Segerakkan bilangan NPC ikut masa sebenar (bukan setiap sub-step speed-up)
        npcSyncAccum += clampedReal
        if (npcSyncAccum >= 2.5f) {
            npcSyncAccum = 0f
            syncAmbientNpcs()
        }

        repeat(subSteps) {
            updateClockAndWeather(dt)
            updateActiveWorldEvent(dt)
            updateWildfires(dt)
            updateStructures(dt)
            updateSettlers(dt)
            socialGenetics.updateAll(this, dt)
            updateWildlife(dt)
            updatePredatorDens(dt)
            updateResources(dt)
            updateAmbientNpcs(dt)

            socialPulseAccum += dt
            if (socialPulseAccum >= 8f) {
                socialPulseAccum = 0f
                socialGenetics.runPeriodicSocialPulse(this)
            }
        }

        updateVisualEffects(realDeltaSec.coerceAtMost(0.1f))

        val instantFps = if (realDeltaSec > 0.001f) (1f / realDeltaSec).toInt().coerceIn(5, 60) else 60
        currentFps = ((currentFps * 4 + instantFps) / 5).coerceIn(5, 60)

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        if (elapsedMs > 28.0 && speedMultiplier > 3) {
            speedMultiplier = 3
            autoThrottled = true
        } else if (elapsedMs < 11.0) {
            autoThrottled = false
        }

        rainTickSoundAccum += realDeltaSec
        if (rainTickSoundAccum >= 1.2f) {
            rainTickSoundAccum = 0f
            soundEngine?.updateAmbience(
                isRaining = currentWeather == WeatherType.HUJAN,
                hasCampfire = structures.any { it.type == StructureType.UNGGUN_API && it.fuel > 5f } || wildfires.isNotEmpty()
            )
        }
    }

    @Synchronized
    fun runOfflineCatchUp(
        elapsedRealSec: Long,
        maxHours: Int = 48,
        onProgress: (Float) -> Unit = {}
    ): OfflineCatchUpReport {
        val maxSec = maxHours.coerceIn(1, 48) * 3600L
        val targetSimSec = min(elapsedRealSec.coerceAtLeast(0L), maxSec)
        var wasCapped = elapsedRealSec > maxSec
        var hitCpuBudget = false

        val startYear = currentYear
        val startDay = currentDay
        val startPop = settlers.size
        val startBirths = chronicle.totalBirths
        val startDeaths = chronicle.totalDeaths
        val startStage = civStage
        val startVillages = villages.size
        val startStructIds = structures.map { it.id }.toHashSet()
        val startDiscoveries = chronicle.firstDiscoveries.size
        val previousHead = chronicle.permanentBook.firstOrNull()

        val wallStartNs = System.nanoTime()
        val wallStartMs = System.currentTimeMillis()
        var macroDaysDone = 0
        var microTicksDone = 0
        var simulatedSecAccum = 0.0
        var microDt = 0.5f

        isOfflineHeadless = true
        try {
            rebuildSettlerIndex()
            markStructuresDirty()

            // FASA 1: Simulasi Makro Harian (1 langkah = 60 saat simulasi = 1 hari dunia)
            // Untuk tempoh > 15 minit, kira sebahagian besar tempoh secara makro dan simpan 5 minit terakhir untuk ekor mikro.
            if (targetSimSec > OFFLINE_MACRO_THRESHOLD_SEC && settlers.isNotEmpty()) {
                val macroDaysTarget = ((targetSimSec - OFFLINE_MICRO_TAIL_SEC) / 60L).toInt().coerceAtLeast(0)
                while (macroDaysDone < macroDaysTarget && settlers.isNotEmpty()) {
                    stepMacroDay(macroDaysDone)
                    macroDaysDone++
                    simulatedSecAccum += 60.0

                    if (macroDaysDone % 5 == 0 || macroDaysDone == macroDaysTarget) {
                        val frac = (macroDaysDone.toFloat() / max(1, macroDaysTarget).toFloat()) * 0.72f
                        onProgress(frac.coerceIn(0f, 0.72f))
                        if (System.currentTimeMillis() - wallStartMs >= 8500L) {
                            hitCpuBudget = true
                            wasCapped = true
                            break
                        }
                    }
                }

                // Sediakan semula keadaan settler untuk peralihan lancar ke Ekor Mikro
                for (s in settlers) {
                    if (!s.isAlive) continue
                    s.decisionCooldown = 0f
                    if (isWater(s.x, s.y) && !isOnCompletedBridge(s.x, s.y)) {
                        val (dx, dy) = findNearestDryBuildSpot(s.x, s.y, maxRadius = 12)
                        s.x = dx
                        s.y = dy
                        s.targetX = dx
                        s.targetY = dy
                    }
                }
                rebuildSettlerIndex()
                markStructuresDirty()
            }

            // FASA 2: Ekor Mikro (tick penuh enjin untuk baki 5 minit terakhir, atau penuh jika offline <= 15 minit)
            if (!hitCpuBudget) {
                val microStartMs = System.currentTimeMillis()
                var remainingMicroSec = (targetSimSec.toDouble() - simulatedSecAccum).coerceAtLeast(0.0)
                val initialMicroSec = max(1.0, remainingMicroSec)
                val progressBase = if (macroDaysDone > 0) 0.72f else 0.0f
                val progressSpan = 1f - progressBase

                while (remainingMicroSec > 0.01 && settlers.isNotEmpty()) {
                    val stepDt = min(microDt.toDouble(), remainingMicroSec).toFloat().coerceAtLeast(0.05f)
                    updateClockAndWeather(stepDt)
                    updateActiveWorldEvent(stepDt)
                    updateWildfires(stepDt)
                    updateStructures(stepDt)
                    updateSettlers(stepDt)
                    socialGenetics.updateAll(this, stepDt)
                    updateWildlife(stepDt)
                    updatePredatorDens(stepDt)
                    updateResources(stepDt)

                    for (v in villages) {
                        if (v.festivalTimer > 0f) {
                            v.festivalTimer = (v.festivalTimer - stepDt).coerceAtLeast(0f)
                        }
                    }

                    socialPulseAccum += stepDt
                    if (socialPulseAccum >= 8f) {
                        socialPulseAccum = 0f
                        socialGenetics.runPeriodicSocialPulse(this)
                    }

                    remainingMicroSec -= stepDt.toDouble()
                    simulatedSecAccum += stepDt.toDouble()
                    microTicksDone++

                    if (microTicksDone % 120 == 0) {
                        val microFrac = ((initialMicroSec - remainingMicroSec) / initialMicroSec).toFloat().coerceIn(0f, 1f)
                        onProgress((progressBase + microFrac * progressSpan).coerceIn(0f, 1f))
                        val microElapsed = System.currentTimeMillis() - microStartMs
                        if (microElapsed >= 2500L && microDt < 1.5f) {
                            microDt = 1.5f
                        }
                        if (System.currentTimeMillis() - wallStartMs >= 12000L) {
                            hitCpuBudget = true
                            wasCapped = true
                            break
                        }
                    }
                }
            }

            // Jangan cetus auto-save berganda di tengah gelung; MainActivity akan simpan sekali selepas ini
            needsAutoSave = false
            lastAutoSaveYear = currentYear
            floatingIcons.clear()
            particles.clear()
            syncAmbientNpcs()
        } finally {
            isOfflineHeadless = false
            onProgress(1f)
        }

        val newBuildings = linkedMapOf<String, Int>()
        for (st in structures) {
            if (st.id !in startStructIds && st.type != StructureType.BATU_NISAN) {
                newBuildings[st.type.label] = (newBuildings[st.type.label] ?: 0) + 1
            }
        }

        val cpuDurationMs = ((System.nanoTime() - wallStartNs) / 1_000_000L).coerceAtLeast(1L)
        val recordedAtMs = System.currentTimeMillis()
        val leftAtMs = (recordedAtMs - elapsedRealSec.coerceAtLeast(0L) * 1000L).coerceAtLeast(0L)
        val simulatedSec = simulatedSecAccum.toLong().coerceIn(0L, targetSimSec)
        val totalExecutedSteps = macroDaysDone + microTicksDone
        val birthsCount = (chronicle.totalBirths - startBirths).coerceAtLeast(0)
        val deathsCount = (chronicle.totalDeaths - startDeaths).coerceAtLeast(0)
        val newDiscCount = (chronicle.firstDiscoveries.size - startDiscoveries).coerceAtLeast(0)

        val newEntries = chronicle.permanentBook.takeWhile { it !== previousHead }
        val highlights = newEntries
            .sortedWith(compareByDescending<ChronicleEntry> { it.importance }.thenByDescending { it.year * 100 + it.day })
            .take(8)

        val buildingsTotalCount = newBuildings.values.sum()
        val buildingsSummary = if (newBuildings.isEmpty()) {
            ""
        } else {
            newBuildings.entries
                .sortedByDescending { it.value }
                .take(5)
                .joinToString(", ") { "${it.key}×${it.value}" }
        }

        chronicle.recordOfflineSession(
            OfflineSessionRecord(
                recordedAtMs = recordedAtMs,
                leftAtMs = leftAtMs,
                elapsedRealSec = elapsedRealSec,
                simulatedSec = simulatedSec,
                ticksExecuted = totalExecutedSteps,
                dtStepSec = microDt,
                cpuDurationMs = cpuDurationMs,
                wasCapped = wasCapped,
                startYear = startYear,
                startDay = startDay,
                endYear = currentYear,
                endDay = currentDay,
                startPop = startPop,
                endPop = settlers.size,
                births = birthsCount,
                deaths = deathsCount,
                startStageLabel = startStage.label,
                endStageLabel = civStage.label,
                startVillages = startVillages,
                endVillages = villages.size,
                newBuildingsCount = buildingsTotalCount,
                newBuildingsSummary = buildingsSummary,
                newDiscoveriesCount = newDiscCount,
                highlightTexts = highlights.take(5).map { "${formatWorldYear(it.year)} H${it.day}: ${it.narrative}" },
                macroDaysExecuted = macroDaysDone,
                microTicksExecuted = microTicksDone
            )
        )

        return OfflineCatchUpReport(
            recordedAtMs = recordedAtMs,
            leftAtMs = leftAtMs,
            elapsedRealSec = elapsedRealSec,
            simulatedSec = simulatedSec,
            ticksExecuted = totalExecutedSteps,
            dtStepSec = microDt,
            cpuDurationMs = cpuDurationMs,
            wasCapped = wasCapped,
            startYear = startYear,
            startDay = startDay,
            endYear = currentYear,
            endDay = currentDay,
            startPop = startPop,
            endPop = settlers.size,
            births = birthsCount,
            deaths = deathsCount,
            startStage = startStage,
            endStage = civStage,
            startVillages = startVillages,
            endVillages = villages.size,
            newBuildingsByType = newBuildings,
            newDiscoveriesCount = newDiscCount,
            highlights = highlights,
            macroDaysExecuted = macroDaysDone,
            microTicksExecuted = microTicksDone
        )
    }

    /**
     * Satu langkah Simulasi Makro Harian (bersamaan 1 hari simulasi = 60 saat).
     * Mematuhi peraturan penuaan, genetik, kadar kematian, hasil kebun, pemulihan sumber,
     * binaan mengikut had CraftRules & SettlerBrain, dan evolusi era/dinasti.
     */
    private fun stepMacroDay(dayIndex: Int) {
        val dayDt = 60f

        // 1. Jam dunia, pertukaran hari/musim/tahun, cuaca & peristiwa organik
        updateClockAndWeather(dayDt)

        activeEvent?.let { ev ->
            ev.remainingSec -= dayDt
            when (ev.type) {
                WorldEventType.SERANGAN_BELALANG -> {
                    for (st in structures) {
                        if (st.type == StructureType.PETAK_TANAMAN) {
                            st.cropProgress = (st.cropProgress - 20f).coerceAtLeast(0f)
                        }
                    }
                }
                WorldEventType.HUJAN_PENAWAR -> {
                    for (s in settlers) {
                        if (s.isAlive) {
                            s.health = (s.health + 15f).coerceAtMost(100f)
                            if (s.ailment != AilmentType.NONE) {
                                s.ailment = AilmentType.NONE
                                s.ailmentSeverity = 0f
                            }
                        }
                    }
                }
                WorldEventType.MUSIM_BUAH -> {
                    for (st in structures) {
                        if (st.type == StructureType.PETAK_TANAMAN) {
                            st.cropProgress = (st.cropProgress + 30f).coerceAtMost(100f)
                        } else if (st.type == StructureType.SEMAIAN_POKOK) {
                            st.cropProgress = (st.cropProgress + 8f).coerceAtMost(100f)
                        }
                    }
                }
                else -> {}
            }
            if (ev.remainingSec <= 0f) {
                activeEvent = null
            }
        }

        for (v in villages) {
            if (v.festivalTimer > 0f) {
                v.festivalTimer = (v.festivalTimer - dayDt).coerceAtLeast(0f)
            }
        }

        if (wildfires.isNotEmpty()) {
            val wfIt = wildfires.iterator()
            while (wfIt.hasNext()) {
                val wf = wfIt.next()
                wf.lifeSec -= if (currentWeather == WeatherType.HUJAN) dayDt * 4f else dayDt
                if (wf.lifeSec <= 0f) wfIt.remove()
            }
        }

        // 2. Selesaikan misi perjalanan jauh yang sedang aktif (dalam 60s settler boleh rentas seluruh peta)
        for (s in settlers) {
            if (!s.isAlive) continue
            when (s.currentAction) {
                ActionType.HIJRAH -> {
                    if (s.migrationTargetX >= 0f && s.migrationTargetY >= 0f) {
                        s.x = s.migrationTargetX
                        s.y = s.migrationTargetY
                        executeArrivalAction(s, 1f)
                    }
                }
                ActionType.EKSPEDISI -> {
                    val site = s.expeditionSiteId?.let { sid -> mysterySites.firstOrNull { it.id == sid && !it.discovered } }
                    if (site != null) {
                        s.x = site.x
                        s.y = site.y
                        executeArrivalAction(s, 1f)
                    } else {
                        s.expeditionSiteId = null
                        s.currentAction = ActionType.IDLE
                    }
                }
                ActionType.KARAVAN -> {
                    val tv = s.caravanTargetVillageId?.let { vid -> villages.firstOrNull { it.id == vid } }
                    if (tv != null) {
                        s.x = tv.centerX
                        s.y = tv.centerY
                        socialGenetics.handleCaravanArrival(s, this)
                    } else {
                        s.caravanTargetVillageId = null
                        s.currentAction = ActionType.IDLE
                    }
                }
                ActionType.SERANG_SARANG -> {
                    val den = s.targetDenId?.let { did -> predatorDens.firstOrNull { it.id == did } }
                    if (den != null) {
                        s.x = den.x
                        s.y = den.y
                        executeArrivalAction(s, 1f)
                        if (s.targetDenId != null && predatorDens.any { it.id == den.id }) {
                            executeArrivalAction(s, 1f)
                        }
                    } else {
                        s.targetDenId = null
                        s.currentAction = ActionType.IDLE
                    }
                }
                else -> {}
            }
        }

        // 3. Kumpul bilangan penduduk & dewasa aktif per kampung
        val livingByVillage = hashMapOf<Int, MutableList<Settler>>()
        for (s in settlers) {
            if (s.isAlive) {
                livingByVillage.getOrPut(s.villageId) { mutableListOf() }.add(s)
            }
        }

        // 4. Kemaskini struktur (kebun, semaian pokok, selenggara unggun & pondok) + hasil tuaian harian
        val villageFoodHarvest = hashMapOf<Int, Int>()
        val villageStorages = hashMapOf<Int, MutableList<Structure>>()
        val maturedTrees = mutableListOf<Pair<Float, Float>>()
        var structRemoved = false
        var fenceRemoved = false
        var bridgeChanged = false

        val growthRate = when (currentSeason) {
            Season.SUBUR -> 1.8f
            Season.MONSUN -> 1.4f
            Season.KEMARAU -> 0.35f
            Season.DINGIN -> 0.7f
        }
        val saplingRate = when (currentSeason) {
            Season.MONSUN -> 0.115f
            Season.SUBUR -> 0.095f
            Season.DINGIN -> 0.050f
            Season.KEMARAU -> 0.025f
        }

        val stIt = structures.iterator()
        while (stIt.hasNext()) {
            val st = stIt.next()
            val hasWorkers = livingByVillage[st.villageId]?.any { it.ageYears >= config.adultAge } == true
            when (st.type) {
                StructureType.UNGGUN_API -> {
                    if (hasWorkers) {
                        st.fuel = if (currentWeather == WeatherType.HUJAN) 55f else 85f
                        st.durability = (st.durability + 5f).coerceAtMost(100f)
                    } else {
                        st.fuel = (st.fuel - 35f).coerceAtLeast(0f)
                        if (st.fuel <= 0f) st.durability -= 20f
                    }
                }
                StructureType.PONDOK_DAUN -> {
                    val stormDrain = if (currentWeather == WeatherType.HUJAN) 10f else 3f
                    st.durability = if (hasWorkers) {
                        (st.durability - stormDrain + 8f).coerceIn(35f, 100f)
                    } else {
                        st.durability - stormDrain
                    }
                }
                StructureType.PETAK_TANAMAN -> {
                    val biomeBoost = if (getBiomeAt(st.x, st.y) == BiomeType.LEMBAH_SUBUR) 1.4f else 1.0f
                    st.cropProgress = (st.cropProgress + growthRate * biomeBoost * dayDt).coerceAtMost(100f)
                    if (st.cropProgress >= 95f && hasWorkers) {
                        st.cropProgress = 10f
                        villageFoodHarvest[st.villageId] = (villageFoodHarvest[st.villageId] ?: 0) + 3
                    }
                }
                StructureType.SEMAIAN_POKOK -> {
                    st.cropProgress = (st.cropProgress + saplingRate * dayDt).coerceAtMost(100f)
                    if (st.cropProgress >= 100f) {
                        maturedTrees.add(st.x to st.y)
                        stIt.remove()
                        structRemoved = true
                        continue
                    }
                }
                StructureType.JELAPANG, StructureType.RAK_SALAI -> {
                    villageStorages.getOrPut(st.villageId) { mutableListOf() }.add(st)
                }
                else -> {
                    if (hasWorkers && st.durability < 100f) {
                        st.durability = (st.durability + 4f).coerceAtMost(100f)
                    }
                }
            }
            if (st.durability <= 0f && st.type != StructureType.BATU_NISAN) {
                if (st.type == StructureType.JAMBATAN_KAYU) bridgeChanged = true
                if (st.type == StructureType.PAGAR_KAYU) fenceRemoved = true
                stIt.remove()
                structRemoved = true
            }
        }
        if (maturedTrees.isNotEmpty()) {
            for ((tx, ty) in maturedTrees) {
                resources.add(ResourceNode(nextEntityId++, ResourceType.POKOK_BALAK, tx, ty, 5, 5))
            }
        }
        if (structRemoved) markStructuresDirty(fenceAffected = fenceRemoved)
        if (bridgeChanged) rebuildBridgeConnectivity()

        // 5. Pemulihan sumber boleh diperbaharui & keseimbangan ekosistem harian
        val regrowRate = if (currentSeason == Season.KEMARAU) 0.011f else 0.038f
        val resIt = resources.iterator()
        var berryCount = 0
        while (resIt.hasNext()) {
            val node = resIt.next()
            if (node.type == ResourceType.POKOK_BALAK || node.type == ResourceType.SEMAK_BUAH) {
                if (node.amount <= 0) {
                    resIt.remove()
                } else if (node.type == ResourceType.SEMAK_BUAH) {
                    berryCount++
                }
                continue
            }
            if (node.amount < node.maxAmount) {
                node.regrowTimer += regrowRate * dayDt
                val add = node.regrowTimer.toInt()
                if (add > 0) {
                    node.regrowTimer -= add
                    node.amount = min(node.maxAmount, node.amount + add)
                }
            }
        }
        if ((currentSeason == Season.SUBUR || currentSeason == Season.MONSUN) && berryCount < (gridSize / 5).coerceIn(28, 95) && cryptoRng.nextInt(100) < 28) {
            val rx = 6f + cryptoRng.nextFloat() * (gridSize - 12f)
            val ry = 6f + cryptoRng.nextFloat() * (gridSize - 12f)
            if (!isWater(rx, ry)) {
                resources.add(ResourceNode(nextEntityId++, ResourceType.SEMAK_BUAH, rx, ry, 4, 4))
            }
        }
        if (dayIndex % 4 == 0) {
            val preyCount = wildlife.count { !it.kind.isPredator }
            val preyFloor = (gridSize / 14).coerceIn(10, 26)
            if (preyCount < preyFloor) {
                val rx = 6f + cryptoRng.nextFloat() * (gridSize - 12f)
                val ry = 6f + cryptoRng.nextFloat() * (gridSize - 12f)
                if (!isWater(rx, ry)) {
                    val kind = if (cryptoRng.nextInt(10) < 6) WildlifeKind.ARNAB else WildlifeKind.RUSA
                    wildlife.add(Wildlife(nextEntityId++, kind, rx, ry, rx, ry))
                }
            }
        }

        // 6. Ekonomi makanan kampung, penuaan, pemulihan/penyakit & kematian uzur
        val yearDelta = 1f / config.daysPerYear.coerceAtLeast(1)
        val oldAgePaceScale = (12f / config.daysPerYear.coerceAtLeast(1)).coerceIn(1f, 2f)
        val severeDrought = currentWeather == WeatherType.KEMARAU_TERIK || activeEvent?.type == WorldEventType.SERANGAN_BELALANG
        val deadList = mutableListOf<Settler>()

        for ((vid, members) in livingByVillage) {
            val pop = members.size
            var workers = 0
            var hunters = 0
            for (m in members) {
                if (m.ageYears >= config.adultAge) {
                    if (m.health > 40f) workers++
                    if (m.countItem(ItemType.SENJATA_BESI) > 0 || m.countItem(ItemType.ALAT_GANGSA) > 0 || m.countItem(ItemType.LEMBING) > 0) {
                        hunters++
                    }
                }
            }
            val harvested = villageFoodHarvest[vid] ?: 0
            val forageMult = if (severeDrought) 0.70f else 1.25f
            val dailyProduced = harvested + (workers * forageMult + hunters * 0.45f).toInt()
            val dailyNeed = (pop * 0.72f).toInt().coerceAtLeast(1)
            val stores = villageStorages[vid].orEmpty()
            var storedTotal = stores.sumOf { it.storedFood }

            val netFood = dailyProduced - dailyNeed
            if (netFood > 0 && stores.isNotEmpty()) {
                var toStore = min(netFood, 6)
                for (st in stores) {
                    if (toStore <= 0) break
                    val cap = if (st.type == StructureType.JELAPANG) 65 else 28
                    val space = (cap - st.storedFood).coerceAtLeast(0)
                    val put = min(space, toStore)
                    st.storedFood += put
                    toStore -= put
                }
            } else if (netFood < 0 && storedTotal > 0) {
                var deficit = -netFood
                for (st in stores) {
                    if (deficit <= 0) break
                    val take = min(st.storedFood, deficit)
                    st.storedFood -= take
                    storedTotal -= take
                    deficit -= take
                }
            }

            val villageStarving = severeDrought && netFood < 0 && storedTotal <= 0 && berryCount < 10
            val hasClinic = countStructuresInVillage(vid, StructureType.RUMAH_UBAT) > 0
            val hasHouse = hasAnyHouseInVillage(vid)
            val hasHall = countStructuresInVillage(vid, StructureType.BALAI_AGUNG) > 0 || countStructuresInVillage(vid, StructureType.ISTANA_DIRAJA) > 0

            for (s in members) {
                s.ageYears += yearDelta

                if (!villageStarving) {
                    s.hunger = (s.hunger * 0.6f + (18f + cryptoRng.nextFloat() * 18f) * 0.4f).coerceIn(8f, 55f)
                    s.thirst = (s.thirst * 0.6f + (14f + cryptoRng.nextFloat() * 16f) * 0.4f).coerceIn(8f, 50f)
                    s.energy = (72f + cryptoRng.nextFloat() * 22f).coerceIn(55f, 100f)
                    s.bodyTemp = if (hasHouse) 50f else if (currentWeather == WeatherType.MALAM_DINGIN) 36f else 50f
                    s.morale = (s.morale + (if (hasHall) 3.5f else 1.8f)).coerceAtMost(95f)
                    s.curiosity = (s.curiosity + 1.5f).coerceAtMost(92f)
                    if (s.ailment == AilmentType.NONE) {
                        s.health = (s.health + 10f).coerceAtMost(100f)
                    }
                } else {
                    s.hunger = (s.hunger + 16f).coerceAtMost(100f)
                    s.thirst = (s.thirst + 10f).coerceAtMost(100f)
                    s.morale = (s.morale - 6f).coerceAtLeast(10f)
                    if (s.hunger >= 95f) {
                        s.health = (s.health - 22f).coerceAtLeast(0f)
                        s.causeOfDeath = "kebuluran"
                    }
                }

                // Penyakit / kecederaan harian
                if (s.ailment != AilmentType.NONE) {
                    val healChance = when {
                        hasClinic -> 75
                        s.removeItem(ItemType.HERBA, 1) -> 100
                        else -> 36
                    }
                    if (cryptoRng.nextInt(100) < healChance) {
                        s.ailment = AilmentType.NONE
                        s.ailmentSeverity = 0f
                        s.health = (s.health + 20f).coerceAtMost(100f)
                    } else {
                        val dmg = when (s.ailment) {
                            AilmentType.BISA_ULAR -> 18f
                            AilmentType.LUKA_BERDARAH -> 14f
                            else -> 10f
                        }
                        s.health = (s.health - dmg).coerceAtLeast(0f)
                        s.causeOfDeath = s.ailment.label.lowercase()
                    }
                }

                // Kematian uzur usia tua (padan matematik tepat dengan kadar per saat enjin mikro)
                if (s.health > 0f && s.ageYears > 68f) {
                    val ratePerSec = when {
                        s.ageYears > 84f -> 0.0032f
                        s.ageYears > 76f -> 0.0012f
                        else -> 0.0005f
                    }
                    val dailyDeathProb = 1f - exp((-ratePerSec * oldAgePaceScale * dayDt).toDouble()).toFloat()
                    if (cryptoRng.nextFloat() < dailyDeathProb) {
                        s.health = 0f
                        s.causeOfDeath = "uzur usia tua"
                    }
                }

                if (s.health <= 0f) {
                    s.isAlive = false
                    deadList.add(s)
                }
            }
        }

        if (deadList.isNotEmpty()) {
            for (dead in deadList) {
                processSettlerDeath(dead)
            }
        }

        // 7. Genetik, kehamilan, kelahiran, tumbesaran kanak-kanak & denyut sosial makro
        socialGenetics.updateAll(this, dayDt)
        socialGenetics.runMacroSocialDay(this, dayIndex)

        // 8. Kemajuan bahan, kraf, binaan & ekspedisi makro (mematuhi 100% had CraftRules & SettlerBrain)
        runMacroVillageDevelopment(dayIndex, livingByVillage)
    }

    private fun runMacroVillageDevelopment(dayIndex: Int, livingByVillage: Map<Int, MutableList<Settler>>) {
        for (v in villages) {
            // Gilirkan pembangunan kampung setiap 2 hari makro supaya kos imbasan struktur separuh lebih rendah
            if ((dayIndex + v.id) % 2 != 0) continue
            val allMembers = livingByVillage[v.id] ?: continue
            val members = ArrayList<Settler>(min(allMembers.size, 32))
            for (m in allMembers) {
                if (m.isAlive && m.ageYears >= config.adultAge && m.health > 50f) {
                    members.add(m)
                    if (members.size >= 32) break
                }
            }
            if (members.isEmpty()) continue

            // A. Kumpul bahan & cuba cipta alat baharu (1-2 pekerja/hari)
            val crafter = members[cryptoRng.nextInt(members.size)]
            if (crafter.countItem(ItemType.KAYU) < 6) crafter.addItem(ItemType.KAYU, 2)
            if (crafter.countItem(ItemType.RANTING) < 4) crafter.addItem(ItemType.RANTING, 1)
            if (crafter.countItem(ItemType.ROTAN) < 4) crafter.addItem(ItemType.ROTAN, 1)
            if (crafter.countItem(ItemType.DEDAUN) < 4) crafter.addItem(ItemType.DEDAUN, 1)
            if (crafter.countItem(ItemType.BATU_TAJAM) < 3) crafter.addItem(ItemType.BATU_TAJAM, 1)
            if (crafter.iq >= 46 && crafter.countItem(ItemType.BATU_BULAT) < 6) crafter.addItem(ItemType.BATU_BULAT, 1)
            if (crafter.iq >= 48 && crafter.countItem(ItemType.TANAH_LIAT) < 5) crafter.addItem(ItemType.TANAH_LIAT, 1)
            if (crafter.iq >= 56 && civStage.stageNumber >= CivStage.TUKANG.stageNumber && crafter.countItem(ItemType.BIJIH_LOGAM) < 4) {
                if (cryptoRng.nextInt(100) < 45) crafter.addItem(ItemType.BIJIH_LOGAM, 1)
            }
            if (crafter.countItem(ItemType.HERBA) < 3 && cryptoRng.nextInt(100) < 40) crafter.addItem(ItemType.HERBA, 1)
            if (crafter.countItem(ItemType.BENIH) < 2 && cryptoRng.nextInt(100) < 35) crafter.addItem(ItemType.BENIH, 1)
            if (crafter.countItem(ItemType.ANAK_POKOK) < 2 && cryptoRng.nextInt(100) < 30) crafter.addItem(ItemType.ANAK_POKOK, 1)

            val nearWorkshop = countStructuresInVillage(v.id, StructureType.BENGKEL_TUKANG) > 0 ||
                countStructuresInVillage(v.id, StructureType.RELAU_GANGSA) > 0
            val craftable = CraftRules.craftLaws.filter { CraftRules.canCraft(crafter, it, nearWorkshop) && crafter.countItem(it.output) == 0 }
            if (craftable.isNotEmpty() && cryptoRng.nextInt(100) < 55) {
                val chosen = craftable[cryptoRng.nextInt(craftable.size)]
                CraftRules.consumeForCraft(crafter, chosen)
                onCraftDiscovered(crafter, chosen)
            }

            // B. Bina / naik taraf 1 struktur mengikut had ketat kampung (peluang berkadar dengan bilangan dewasa)
            val buildChance = (28 + members.size * 3).coerceAtMost(82)
            if (cryptoRng.nextInt(100) < buildChance) {
                val builder = members.maxByOrNull { it.iq + cryptoRng.nextInt(25) } ?: crafter
                val villageHouses = countAllHousesInVillage(v.id)
                val hasAdvancedDiscovery = "STRUCT_RUMAH_BATU" in chronicle.firstDiscoveries || "STRUCT_PASAR_BARTER" in chronicle.firstDiscoveries
                val refX = v.centerX
                val refY = v.centerY

                val eligibleLaws = CraftRules.structureLaws.filter { law ->
                    if (civStage.stageNumber < law.minStage.stageNumber) return@filter false
                    if (builder.iq < law.minIq && !builder.knownStructures.contains(law.output)) return@filter false
                    when (law.output) {
                        StructureType.JAMBATAN_KAYU -> needsBridgeSegmentNear(refX, refY, v.id)
                        StructureType.PAGAR_KAYU -> needsPerimeterFenceNear(refX, refY, v.id)
                        StructureType.JETI_KAYU -> countStructuresInVillage(v.id, StructureType.JETI_KAYU) < 1 && findNearestJettySpot(v.id) != null
                        StructureType.PONDOK_SINGGAH -> countStructuresInVillage(v.id, StructureType.PONDOK_SINGGAH) < 1 && findWaystationSpot(v.id) != null
                        StructureType.SEMAIAN_POKOK -> dayIndex % 3 == 0 && countStructuresInVillage(v.id, StructureType.SEMAIAN_POKOK) < 5
                        StructureType.PONDOK_DAUN -> villageHouses < 5 && civStage.stageNumber < CivStage.PEKAN.stageNumber
                        StructureType.PONDOK_KEKAL -> findUpgradeableHouse(refX, refY, StructureType.PONDOK_KEKAL, 32f) != null || villageHouses < 7
                        StructureType.RUMAH_BATU -> findUpgradeableHouse(refX, refY, StructureType.RUMAH_BATU, 34f) != null || villageHouses < 9
                        StructureType.RUMAH_AGAM -> hasAdvancedDiscovery &&
                            countStructuresInVillage(v.id, StructureType.RUMAH_AGAM) < 3 &&
                            findUpgradeableHouse(refX, refY, StructureType.RUMAH_AGAM, 34f) != null
                        else -> countStructuresInVillage(v.id, law.output) < when (law.output) {
                            StructureType.UNGGUN_API -> 1
                            StructureType.RAK_SALAI -> 2
                            StructureType.PERIGI -> 1
                            StructureType.BENGKEL_TUKANG -> 1
                            StructureType.JELAPANG -> 1
                            StructureType.RUMAH_UBAT -> 1
                            StructureType.PASAR_BARTER -> 1
                            StructureType.BALAI_AGUNG -> 1
                            StructureType.MENARA_KAWAL -> 2
                            StructureType.RELAU_GANGSA -> 1
                            StructureType.ISTANA_DIRAJA -> 1
                            StructureType.KOTA_KUBU -> 2
                            StructureType.MENARA_ILMU -> 1
                            StructureType.MONUMEN_DINASTI -> dynastyNumber.coerceIn(1, 3)
                            StructureType.PETAK_TANAMAN -> 4
                            else -> 4
                        }
                    }
                }

                if (eligibleLaws.isNotEmpty()) {
                    val priorityLaws = eligibleLaws.filter {
                        it.output != StructureType.PAGAR_KAYU && it.output != StructureType.SEMAIAN_POKOK
                    }
                    val chosen = if (priorityLaws.isNotEmpty() && cryptoRng.nextInt(100) < 72) {
                        priorityLaws[cryptoRng.nextInt(priorityLaws.size)]
                    } else {
                        eligibleLaws[cryptoRng.nextInt(eligibleLaws.size)]
                    }
                    builder.knownStructures.add(chosen.output)
                    when (chosen.output) {
                        StructureType.JAMBATAN_KAYU -> {
                            findNextBridgeSegmentSpot(refX, refY, v.id)?.let { (segPos, _) ->
                                spawnStructure(StructureType.JAMBATAN_KAYU, segPos.first, segPos.second, builder)
                            }
                        }
                        StructureType.PAGAR_KAYU -> {
                            findNextPerimeterFenceSpot(refX, refY, v.id)?.let { (fx, fy) ->
                                spawnStructure(StructureType.PAGAR_KAYU, fx, fy, builder)
                            }
                        }
                        StructureType.JETI_KAYU -> {
                            findNearestJettySpot(v.id)?.let { (jx, jy) ->
                                spawnStructure(StructureType.JETI_KAYU, jx, jy, builder)
                            }
                        }
                        StructureType.PONDOK_SINGGAH -> {
                            findWaystationSpot(v.id)?.let { (wx, wy) ->
                                spawnStructure(StructureType.PONDOK_SINGGAH, wx, wy, builder)
                            }
                        }
                        StructureType.PONDOK_KEKAL, StructureType.RUMAH_BATU, StructureType.RUMAH_AGAM -> {
                            val upg = findUpgradeableHouse(refX, refY, chosen.output, 34f)
                            if (upg != null) {
                                upgradeStructure(upg, chosen.output, builder)
                            } else if (chosen.output != StructureType.RUMAH_AGAM) {
                                val (px, py) = findOrganizedBuildSpot(chosen.output, v.id, builder.iq, refX, refY)
                                spawnStructure(chosen.output, px, py, builder)
                            }
                        }
                        else -> {
                            val (px, py) = findOrganizedBuildSpot(chosen.output, v.id, builder.iq, refX, refY)
                            spawnStructure(chosen.output, px, py, builder)
                        }
                    }
                }
            }

            // C. Ekspedisi organik ke Tapak Misteri (peluang kecil harian jika boleh dicapai)
            if (dayIndex % 4 == 0 && cryptoRng.nextInt(100) < 14) {
                val explorer = members.firstOrNull { !it.isChief && it.pregnancyTimer < 0f && (it.traits.contains(Trait.INGIN_TAHU) || it.traits.contains(Trait.BERANI) || it.iq >= 64) }
                if (explorer != null) {
                    val hasBoat = hasRiverTransport(explorer)
                    val site = mysterySites.firstOrNull { !it.discovered && canReach(v.centerX, v.centerY, it.x, it.y, hasBoat) }
                    if (site != null) {
                        explorer.expeditionSiteId = site.id
                        explorer.currentAction = ActionType.EKSPEDISI
                        explorer.x = site.x
                        explorer.y = site.y
                        executeArrivalAction(explorer, 1f)
                        explorer.x = v.centerX
                        explorer.y = v.centerY
                        explorer.targetX = v.centerX
                        explorer.targetY = v.centerY
                        explorer.currentAction = ActionType.IDLE
                    }
                }
            }
        }
    }

    private fun processSettlerDeath(dead: Settler) {
        settlers.remove(dead)
        settlerById.remove(dead.id)
        socialGenetics.handleInheritance(dead, this)
        recentDeathsThisDecade++
        if (dead.isChief) {
            for (m in settlers) {
                if (m.villageId == dead.villageId) {
                    m.morale = (m.morale - 20f).coerceAtLeast(10f)
                }
            }
            villages.firstOrNull { it.chiefId == dead.id }?.chiefId = null
        }
        dead.spouseId?.let { sid ->
            findSettlerById(sid)?.let { sp ->
                sp.spouseId = null
                sp.morale = (sp.morale - 25f).coerceAtLeast(5f)
            }
        }
        chronicle.recordDeath(dead, currentYear, currentDay, currentWeather)
        val (tombX, tombY) = findNearestDryBuildSpot(dead.x, dead.y)
        structures.add(
            Structure(
                id = nextEntityId++,
                type = StructureType.BATU_NISAN,
                x = tombX,
                y = tombY,
                villageId = dead.villageId,
                inscription = "${dead.fullNameWithTitle()} (${formatWorldYear((currentYear - dead.ageYears.toInt()).coerceAtLeast(1))} – ${formatWorldYear(currentYear)})",
                clanName = dead.clanName
            )
        )
        markStructuresDirty()
    }

    private fun updateClockAndWeather(dt: Float) {
        totalSimSeconds += dt
        val totalDays = (totalSimSeconds / 60.0).toInt()
        timeOfDay = ((totalSimSeconds % 60.0) / 60.0).toFloat()

        val newYear = (totalDays / config.daysPerYear) + 1
        val newDay = (totalDays % config.daysPerYear) + 1

        if (newDay != currentDay || newYear != currentYear) {
            currentDay = newDay
            if (newYear != currentYear) {
                currentYear = newYear
                onNewYear()
            }
            val prevSeason = currentSeason
            val seasonLen = max(1, config.daysPerYear / 4)
            currentSeason = when ((currentDay - 1) / seasonLen) {
                0 -> Season.SUBUR
                1 -> Season.KEMARAU
                2 -> Season.MONSUN
                else -> Season.DINGIN
            }
            // Tradisi Organik: Pesta kecil apabila kemarau panjang berakhir!
            if (prevSeason == Season.KEMARAU && currentSeason != Season.KEMARAU) {
                for (v in villages) {
                    if (settlers.count { it.isAlive && it.villageId == v.id } >= 5) {
                        socialGenetics.startVillageFestival(v, "tamatnya Musim Kemarau", 38f, this)
                    }
                }
            }
            rollDailyWeather()
        }
    }

    private fun onNewYear() {
        updateCivilizationStageAndNames()
        recordCurrentYearMetrics()
        chronicle.evaluateEraName(
            year = currentYear,
            population = settlers.size,
            deathsRecent = recentDeathsThisDecade,
            totalDiscoveries = chronicle.firstDiscoveries.size,
            civStage = civStage
        )
        if (currentYear % 10 == 0) {
            chronicle.recordHistoric(
                currentYear, 1,
                "Ringkasan Dekad (${formatWorldYear(currentYear)}): Tamadun berada di tahap ${currentStageLabel()} dengan ${settlers.size} jiwa merentas ${villages.size} penempatan.",
                gridSize / 2f, gridSize / 2f, 7
            )
            recentDeathsThisDecade = 0
        }
        if (currentYear - lastAutoSaveYear >= autoSaveIntervalYears.coerceAtLeast(1)) {
            lastAutoSaveYear = currentYear
            needsAutoSave = true
        }
    }

    private fun recordCurrentYearMetrics() {
        val food = settlers.sumOf { it.totalFoodInBag() } + structures.sumOf { it.storedFood }
        val avgIq = if (settlers.isEmpty()) 0 else settlers.map { it.iq }.average().toInt()
        chronicle.recordYearSnapshot(currentYear, settlers.size, food, avgIq)
    }

    private fun updateVisualEffects(realDt: Float) {
        // Kemaskini tempoh pesta kampung
        for (v in villages) {
            if (v.festivalTimer > 0f) {
                v.festivalTimer = (v.festivalTimer - realDt).coerceAtLeast(0f)
                if (cryptoRng.nextFloat() < 0.25f * realDt) {
                    val icon = if (cryptoRng.nextBoolean()) "🎉" else "🎵"
                    spawnFloatingIcon(icon, v.centerX + (cryptoRng.nextFloat() - 0.5f) * 5f, v.centerY + (cryptoRng.nextFloat() - 0.5f) * 5f)
                }
            }
        }

        // Kemaskini buih aksi terapung
        val iconIt = floatingIcons.iterator()
        while (iconIt.hasNext()) {
            val fi = iconIt.next()
            fi.life -= realDt
            fi.y -= 0.45f * realDt
            if (fi.life <= 0f) iconIt.remove()
        }

        // Kemaskini zarah asap & habuk kayu
        val pIt = particles.iterator()
        while (pIt.hasNext()) {
            val p = pIt.next()
            p.life -= realDt
            p.x += p.vx * realDt
            p.y += p.vy * realDt
            if (p.life <= 0f) pIt.remove()
        }

        // Kemaskini gelang gelombang kuasa langit (Blessing / Curse)
        val dpIt = divinePulses.iterator()
        while (dpIt.hasNext()) {
            val dp = dpIt.next()
            dp.life -= realDt
            if (dp.life <= 0f) dpIt.remove()
        }

        // Jana asap halus daripada unggun api yang menyala & kebakaran padang
        smokeEmitAccum += realDt
        if (smokeEmitAccum >= 0.45f) {
            smokeEmitAccum = 0f
            for (st in structures) {
                if (st.type == StructureType.UNGGUN_API && st.fuel > 5f) {
                    spawnParticles(ParticleType.SMOKE, st.x, st.y - 0.25f, 1)
                }
            }
            for (wf in wildfires) {
                spawnParticles(ParticleType.SMOKE, wf.x, wf.y - 0.3f, 1)
            }
        }
    }

    private fun rollDailyWeather() {
        val roll = cryptoRng.nextInt(100)
        currentWeather = when (config.weatherPreset) {
            WeatherPreset.TROPIKA_STABIL -> if (roll < 20) WeatherType.HUJAN else WeatherType.CERAH
            WeatherPreset.BERMUSIM -> when (currentSeason) {
                Season.SUBUR -> if (roll < 25) WeatherType.HUJAN else WeatherType.CERAH
                Season.KEMARAU -> if (roll < 65) WeatherType.KEMARAU_TERIK else WeatherType.BERANGIN
                Season.MONSUN -> if (roll < 70) WeatherType.HUJAN else WeatherType.BERANGIN
                Season.DINGIN -> if (roll < 55) WeatherType.MALAM_DINGIN else WeatherType.BERANGIN
            }
            WeatherPreset.EKSTREM -> when (currentSeason) {
                Season.KEMARAU -> WeatherType.KEMARAU_TERIK
                Season.MONSUN -> WeatherType.HUJAN
                Season.DINGIN -> WeatherType.MALAM_DINGIN
                else -> if (roll < 40) WeatherType.HUJAN else WeatherType.BERANGIN
            }
        }

        val baseTemp = when (currentWeather) {
            WeatherType.KEMARAU_TERIK -> 38
            WeatherType.HUJAN -> 22
            WeatherType.MALAM_DINGIN -> 15
            WeatherType.BERANGIN -> 25
            WeatherType.CERAH -> 30
        }
        temperatureC = if (isNight()) baseTemp - 6 else baseTemp

        // Risiko Kebakaran Padang (Wildfire) masa Kemarau Terik (aktif bermula Tahun 3)
        if (currentYear >= 3 && currentWeather == WeatherType.KEMARAU_TERIK && wildfires.size < 4 && cryptoRng.nextInt(100) < 13) {
            val drySpot = resources.filter { it.type == ResourceType.RUMPUT_KERING || it.type == ResourceType.POKOK_BALAK }.randomOrNull()
            if (drySpot != null) {
                wildfires.add(FireSpot(nextEntityId++, drySpot.x, drySpot.y, 100f, 34f))
                chronicle.recordHistoric(
                    currentYear, currentDay,
                    "Bahang kemarau menyalakan kebakaran padang! Api mula marak di kawasan kering.",
                    drySpot.x, drySpot.y, 7
                )
            }
        } else if (currentWeather == WeatherType.HUJAN && wildfires.isNotEmpty()) {
            wildfires.clear()
            logLive(currentYear, currentDay, "Hujan lebat memadamkan kebakaran padang.", gridSize / 2f, gridSize / 2f, 5)
        }

        // Semakan organik harian untuk Bencana atau Rahmat rawak tanpa skrip
        if (activeEvent == null) {
            if (eventCooldownDays > 0) {
                eventCooldownDays--
            } else {
                tryTriggerOrganicWorldEvent()
            }
        }
    }

    private fun tryTriggerOrganicWorldEvent() {
        val baseChance = when (config.weatherPreset) {
            WeatherPreset.EKSTREM -> 15
            WeatherPreset.BERMUSIM -> 10
            WeatherPreset.TROPIKA_STABIL -> 8
        }
        if (cryptoRng.nextInt(100) >= baseChance) return

        val pool = mutableListOf<Pair<WorldEventType, Int>>()

        // --- CALON RAHMAT (Sentiasa berpeluang muncul ikut keadaan dunia) ---
        if (currentSeason == Season.SUBUR || currentSeason == Season.MONSUN) {
            pool.add(WorldEventType.MUSIM_BUAH to 24)
        }
        pool.add(WorldEventType.HUJAN_METEOR to 18)

        val maxPopCap = MAX_SETTLERS
        if (villages.isNotEmpty() && settlers.size < maxPopCap - 2) {
            val wanderWeight = if (settlers.size < 16) 24 else 14
            pool.add(WorldEventType.PENGEMBARA_BIJAK to wanderWeight)
        }

        val sickCount = settlers.count { it.isAlive && (it.ailment != AilmentType.NONE || it.health < 70f) }
        val healWeight = if (sickCount >= 2 || currentSeason == Season.KEMARAU) 26 else 12
        pool.add(WorldEventType.HUJAN_PENAWAR to healWeight)
        if (villages.isNotEmpty() && currentYear >= 2) {
            pool.add(WorldEventType.NOMAD_ASING to 16)
        }

        // --- CALON BENCANA (Hanya bermula Tahun 2+, dan tidak melampau bila populasi kecil) ---
        val allowDisasters = currentYear >= 2 && settlers.size >= 6
        if (allowDisasters) {
            val disasterMult = if (config.weatherPreset == WeatherPreset.EKSTREM) 2 else 1
            if (currentWeather == WeatherType.HUJAN || currentSeason == Season.MONSUN) {
                pool.add(WorldEventType.BANJIR_KILAT to (16 * disasterMult))
            }
            if (currentWeather == WeatherType.BERANGIN || currentWeather == WeatherType.HUJAN) {
                pool.add(WorldEventType.RIBUT_TAUFAN to (15 * disasterMult))
            }
            if (currentYear >= 3) {
                pool.add(WorldEventType.GEMPA_BUMI to (9 * disasterMult))
            }
            if (currentSeason == Season.KEMARAU || currentWeather == WeatherType.KEMARAU_TERIK) {
                pool.add(WorldEventType.SERANGAN_BELALANG to (16 * disasterMult))
            }
        }

        if (pool.isEmpty()) return
        val totalW = pool.sumOf { it.second }
        var roll = cryptoRng.nextInt(max(1, totalW))
        var chosen = pool.first().first
        for ((evType, w) in pool) {
            roll -= w
            if (roll < 0) {
                chosen = evType
                break
            }
        }
        triggerWorldEvent(chosen)
    }

    private fun triggerWorldEvent(type: WorldEventType) {
        val anchorVillage = villages.randomOrNull()
        val ex = anchorVillage?.centerX ?: (gridSize / 2f)
        val ey = anchorVillage?.centerY ?: (gridSize / 2f)

        val durationSec = when (type) {
            WorldEventType.GEMPA_BUMI -> 18f
            WorldEventType.PENGEMBARA_BIJAK -> 20f
            WorldEventType.HUJAN_PENAWAR -> 30f
            WorldEventType.HUJAN_METEOR -> 42f
            WorldEventType.BANJIR_KILAT -> 48f
            WorldEventType.RIBUT_TAUFAN -> 45f
            WorldEventType.SERANGAN_BELALANG -> 45f
            WorldEventType.MUSIM_BUAH -> 55f
            WorldEventType.NOMAD_ASING -> 26f
        }

        var headline = ""
        when (type) {
            WorldEventType.BANJIR_KILAT -> {
                currentWeather = WeatherType.HUJAN
                wildfires.clear()
                headline = "Banjir Kilat melanda tebing sungai! Pondok daun dan petak tanaman rendah terancam, manakala binaan batu kekal utuh."
                for (st in structures) {
                    if (st.type == StructureType.PETAK_TANAMAN) {
                        st.cropProgress = (st.cropProgress * 0.72f).coerceAtLeast(0f)
                    } else if (st.type == StructureType.PONDOK_DAUN) {
                        val gx = st.x.toInt().coerceIn(0, gridSize - 1)
                        val gy = st.y.toInt().coerceIn(0, gridSize - 1)
                        if (terrain[gy * gridSize + gx] == 2.toByte()) {
                            st.durability -= 26f
                        }
                    }
                }
                spawnFloatingIcon("🌊", ex, ey)
            }
            WorldEventType.RIBUT_TAUFAN -> {
                currentWeather = WeatherType.BERANGIN
                headline = "Ribut Taufan kencang membadai kawasan! Unggun api cepat malap dan pagar serta pondok daun diuji angin kencang."
                for (st in structures) {
                    when (st.type) {
                        StructureType.UNGGUN_API -> st.fuel = (st.fuel - 35f).coerceAtLeast(5f)
                        StructureType.PONDOK_DAUN -> st.durability -= 22f
                        StructureType.PAGAR_KAYU -> st.durability -= 16f
                        else -> {}
                    }
                }
                spawnFloatingIcon("🌪️", ex, ey)
            }
            WorldEventType.GEMPA_BUMI -> {
                val qx = (ex + (cryptoRng.nextFloat() - 0.5f) * 24f).coerceIn(8f, gridSize - 9f)
                val qy = (ey + (cryptoRng.nextFloat() - 0.5f) * 24f).coerceIn(8f, gridSize - 9f)
                headline = "Gempa Bumi menggegar bumi! Beberapa struktur bergegar kuat, namun rekahan tanah mendedahkan longgokan batu baharu."
                for (st in structures) {
                    if (hypot(st.x - qx, st.y - qy) <= 28f) {
                        when (st.type) {
                            StructureType.BATU_NISAN, StructureType.PERIGI, StructureType.UNGGUN_API -> {}
                            StructureType.RUMAH_BATU, StructureType.RUMAH_AGAM, StructureType.BALAI_AGUNG, StructureType.MENARA_KAWAL, StructureType.RELAU_GANGSA, StructureType.ISTANA_DIRAJA, StructureType.KOTA_KUBU, StructureType.MENARA_ILMU, StructureType.MONUMEN_DINASTI -> st.durability -= 6f
                            else -> st.durability -= 26f
                        }
                    }
                }
                // Mendedahkan 3 sumber batu baharu daripada rekahan bumi
                repeat(3) {
                    val rx = (qx + (cryptoRng.nextFloat() - 0.5f) * 14f).coerceIn(4f, gridSize - 5f)
                    val ry = (qy + (cryptoRng.nextFloat() - 0.5f) * 14f).coerceIn(4f, gridSize - 5f)
                    if (terrain[ry.toInt() * gridSize + rx.toInt()] != 1.toByte()) {
                        val rType = if (cryptoRng.nextBoolean()) ResourceType.BATU_BULAT else ResourceType.BATU_TAJAM
                        resources.add(ResourceNode(nextEntityId++, rType, rx, ry, 5, 5))
                    }
                }
                activeEvent = ActiveWorldEvent(type, durationSec, durationSec, qx, qy, headline)
                eventCooldownDays = 10 + cryptoRng.nextInt(8)
                spawnFloatingIcon("🌋", qx, qy)
                chronicle.recordHistoric(currentYear, currentDay, headline, qx, qy, 8)
                return
            }
            WorldEventType.SERANGAN_BELALANG -> {
                headline = "Kawanan Belalang menyerang padang dan kebun! Hasil tanaman dan buah liar susut mendadak."
                for (st in structures) {
                    if (st.type == StructureType.PETAK_TANAMAN) {
                        st.cropProgress = (st.cropProgress * 0.55f).coerceAtLeast(0f)
                    }
                }
                for (node in resources) {
                    if (node.type == ResourceType.SEMAK_BUAH && node.amount > 1 && cryptoRng.nextInt(100) < 45) {
                        node.amount = (node.amount - 2).coerceAtLeast(1)
                    }
                }
                spawnFloatingIcon("🦗", ex, ey)
            }
            WorldEventType.MUSIM_BUAH -> {
                headline = "Rahmat Musim Buah Melimpah! Semak liar bertunas baharu, herba subur dan pertumbuhan kebun serta anak pokok berganda."
                for (node in resources) {
                    if (node.type == ResourceType.SEMAK_BUAH || node.type == ResourceType.HERBA) {
                        node.amount = node.maxAmount
                    }
                }
                // Peluang kecil tunas semak buah liar baharu tumbuh di tanah kering (bukan balak)
                repeat(3) {
                    val bx = (ex + (cryptoRng.nextFloat() - 0.5f) * 28f).coerceIn(5f, gridSize - 6f)
                    val by = (ey + (cryptoRng.nextFloat() - 0.5f) * 28f).coerceIn(5f, gridSize - 6f)
                    if (!isWater(bx, by)) {
                        val rType = if (it < 2) ResourceType.SEMAK_BUAH else ResourceType.HERBA
                        resources.add(ResourceNode(nextEntityId++, rType, bx, by, 4, 4))
                    }
                }
                for (s in settlers) {
                    if (s.isAlive) s.morale = (s.morale + 12f).coerceAtMost(100f)
                }
                playDiscoverySound()
                spawnFloatingIcon("🌸", ex, ey)
            }
            WorldEventType.HUJAN_METEOR -> {
                headline = "Hujan Meteor Bertuah menerangi langit! Semangat penduduk melonjak dan batu bintang ditemui di pinggir padang."
                for (s in settlers) {
                    if (s.isAlive) {
                        s.morale = (s.morale + 18f).coerceAtMost(100f)
                        s.curiosity = (s.curiosity + 16f).coerceAtMost(100f)
                    }
                }
                repeat(3) {
                    val mx = (ex + (cryptoRng.nextFloat() - 0.5f) * 24f).coerceIn(5f, gridSize - 6f)
                    val my = (ey + (cryptoRng.nextFloat() - 0.5f) * 24f).coerceIn(5f, gridSize - 6f)
                    if (terrain[my.toInt() * gridSize + mx.toInt()] != 1.toByte()) {
                        val rType = if (it == 0) ResourceType.BATU_TAJAM else ResourceType.BATU_BULAT
                        resources.add(ResourceNode(nextEntityId++, rType, mx, my, 6, 6))
                    }
                }
                playDiscoverySound()
                spawnFloatingIcon("🌠", ex, ey)
            }
            WorldEventType.PENGEMBARA_BIJAK -> {
                val targetV = anchorVillage
                val vid = targetV?.id ?: 1
                val vName = targetV?.name ?: "Tebing Sungai"
                val gender = if (cryptoRng.nextBoolean()) Gender.LELAKI else Gender.PEREMPUAN
                val name = generateNextPersonName(gender)
                val sx = (ex + (cryptoRng.nextFloat() - 0.5f) * 8f).coerceIn(5f, gridSize - 6f)
                val sy = (ey + (cryptoRng.nextFloat() - 0.5f) * 8f).coerceIn(5f, gridSize - 6f)
                val iq = 74 + cryptoRng.nextInt(18)
                val clothesPalette = listOf(0xFF3E6B5C, 0xFF7B5EA7, 0xFF2F6F8F, 0xFFB07D42)
                val skinPalette = listOf(0xFFD9A679, 0xFFC68E62, 0xFFE3B78F, 0xFFB57C52)
                val traveler = Settler(
                    id = allocateId(),
                    baseName = name,
                    displayName = name,
                    clanName = name,
                    gender = gender,
                    generation = (settlers.maxOfOrNull { it.generation } ?: 1),
                    ageYears = (22 + cryptoRng.nextInt(14)).toFloat(),
                    iq = iq,
                    traits = mutableSetOf(Trait.INGIN_TAHU, Trait.PEMURAH),
                    skinColorHex = skinPalette[cryptoRng.nextInt(skinPalette.size)],
                    clothesColorHex = clothesPalette[cryptoRng.nextInt(clothesPalette.size)],
                    x = sx,
                    y = sy,
                    villageId = vid,
                    title = "Pengembara Bijak",
                    curiosity = 88f
                )
                traveler.displayName = formatEvolvedName(traveler, civStage)
                traveler.addItem(ItemType.HERBA, 2)
                traveler.addItem(ItemType.DAGING_SALAI, 2)
                val craftPool = listOf(ItemType.KAPAK_BATU, ItemType.LEMBING, ItemType.CANGKUL, ItemType.PERIUK_TANAH, ItemType.KENDI_AIR)
                craftPool.shuffled().take(2).forEach {
                    traveler.knownCrafts.add(it)
                    if (traveler.equippedTool == null) traveler.addItem(it, 1)
                }
                traveler.addDiary("T$currentYear: Tiba sebagai pengembara bijaksana di $vName.")
                settlers.add(traveler)
                headline = "Pengembara Bijaksana bernama ${traveler.displayName} (IQ $iq) tiba di $vName membawa ilmu pertukangan baharu!"
                playDiscoverySound()
                spawnFloatingIcon("🧭", sx, sy)
                spawnFloatingIcon("💡", sx, sy - 0.5f)
                activeEvent = ActiveWorldEvent(type, durationSec, durationSec, sx, sy, headline)
                eventCooldownDays = 10 + cryptoRng.nextInt(8)
                chronicle.recordHistoric(currentYear, currentDay, headline, sx, sy, 8)
                return
            }
            WorldEventType.HUJAN_PENAWAR -> {
                headline = "Rahmat Embun Penawar turun menyelimuti lembah! Luka sembuh, demam surut dan semangat penduduk pulih."
                for (s in settlers) {
                    if (!s.isAlive) continue
                    s.health = (s.health + 28f).coerceAtMost(100f)
                    s.thirst = (s.thirst - 35f).coerceAtLeast(0f)
                    s.morale = (s.morale + 16f).coerceAtMost(100f)
                    if (s.ailment != AilmentType.NONE) {
                        s.ailment = AilmentType.NONE
                        s.ailmentSeverity = 0f
                    }
                }
                playDiscoverySound()
                spawnFloatingIcon("🌈", ex, ey)
            }
            WorldEventType.NOMAD_ASING -> {
                val targetV = anchorVillage
                val vName = targetV?.name ?: "Tebing Sungai"
                val isFriendly = cryptoRng.nextInt(100) < 68
                if (isFriendly) {
                    headline = "Kumpulan Nomad Asing singgah berdagang di $vName! Mereka menghadiahkan bijih logam & herba langka."
                    val recipient = settlers.firstOrNull { it.isAlive && it.villageId == (targetV?.id ?: 1) }
                    recipient?.addItem(ItemType.BIJIH_LOGAM, 2)
                    recipient?.addItem(ItemType.HERBA, 2)
                    recipient?.addItem(ItemType.DAGING_SALAI, 2)
                    for (s in settlers) {
                        if (s.isAlive && s.villageId == (targetV?.id ?: 1)) {
                            s.morale = (s.morale + 10f).coerceAtMost(100f)
                        }
                    }
                    playDiscoverySound()
                    spawnFloatingIcon("🐪", ex, ey)
                } else {
                    val hasDefense = structures.any {
                        (it.type == StructureType.KOTA_KUBU || it.type == StructureType.MENARA_KAWAL || it.type == StructureType.PAGAR_KAYU) &&
                            hypot(it.x - ex, it.y - ey) <= 22f
                    }
                    if (hasDefense) {
                        headline = "Kumpulan Nomad penceroboh cuba menghampiri $vName, namun berundur melihat kawalan pagar & menara!"
                    } else {
                        val store = structures.firstOrNull {
                            (it.type == StructureType.JELAPANG || it.type == StructureType.RAK_SALAI) &&
                                it.villageId == (targetV?.id ?: 1) && it.storedFood > 0
                        }
                        if (store != null) {
                            store.storedFood = (store.storedFood - 4).coerceAtLeast(0)
                        }
                        headline = "Kumpulan Nomad Asing menceroboh pinggir $vName dan melarikan sedikit bekalan stor!"
                    }
                    spawnFloatingIcon("⚔️", ex, ey)
                }
            }
        }

        activeEvent = ActiveWorldEvent(type, durationSec, durationSec, ex, ey, headline)
        eventCooldownDays = 9 + cryptoRng.nextInt(8)
        chronicle.recordHistoric(currentYear, currentDay, headline, ex, ey, 8)
    }

    @Synchronized
    fun castDivinePower(power: DivinePower, rawX: Float, rawY: Float) {
        val x = rawX.coerceIn(4f, gridSize - 5f)
        val y = rawY.coerceIn(4f, gridSize - 5f)
        val pulseCol = if (power.isBlessing) 0xFF69F0AEL else 0xFFFF5252L
        if (divinePulses.size >= 16) divinePulses.removeAt(0)
        divinePulses.add(DivinePulse(x = x, y = y, colorHex = pulseCol))
        spawnFloatingIcon(power.icon, x, y)
        playDiscoverySound()

        val nearVillage = villages.minByOrNull { hypot(it.centerX - x, it.centerY - y) }
        val areaName = nearVillage?.name ?: "Lembah"

        when (power) {
            DivinePower.MUSIM_BUAH -> {
                for (node in resources) {
                    if (node.type == ResourceType.SEMAK_BUAH || node.type == ResourceType.HERBA) {
                        node.amount = node.maxAmount
                    }
                }
                repeat(5) { idx ->
                    val bx = (x + (cryptoRng.nextFloat() - 0.5f) * 18f).coerceIn(5f, gridSize - 6f)
                    val by = (y + (cryptoRng.nextFloat() - 0.5f) * 18f).coerceIn(5f, gridSize - 6f)
                    if (!isWater(bx, by)) {
                        val rType = if (idx < 3) ResourceType.SEMAK_BUAH else ResourceType.HERBA
                        resources.add(ResourceNode(nextEntityId++, rType, bx, by, 5, 5))
                    }
                }
                for (st in structures) {
                    if (st.type == StructureType.PETAK_TANAMAN && hypot(st.x - x, st.y - y) <= 32f) {
                        st.cropProgress = (st.cropProgress + 45f).coerceAtMost(100f)
                    }
                }
                for (s in settlers) {
                    if (s.isAlive && hypot(s.x - x, s.y - y) <= 32f) {
                        s.morale = (s.morale + 16f).coerceAtMost(100f)
                    }
                }
                val msg = "🌸 Kuasa Rahmat: Musim Buah Melimpah turun di sekitar $areaName! Semak buah & herba tumbuh subur."
                activeEvent = ActiveWorldEvent(WorldEventType.MUSIM_BUAH, 45f, 45f, x, y, msg)
                chronicle.recordHistoric(currentYear, currentDay, msg, x, y, 8)
            }

            DivinePower.EMBUN_PENAWAR -> {
                var cured = 0
                for (s in settlers) {
                    if (!s.isAlive) continue
                    val near = hypot(s.x - x, s.y - y) <= 36f
                    if (near) {
                        s.health = 100f
                        s.thirst = (s.thirst - 50f).coerceAtLeast(0f)
                        s.morale = (s.morale + 20f).coerceAtMost(100f)
                        if (s.ailment != AilmentType.NONE) {
                            s.ailment = AilmentType.NONE
                            s.ailmentSeverity = 0f
                            cured++
                        }
                    } else {
                        s.health = (s.health + 18f).coerceAtMost(100f)
                    }
                }
                val extra = if (cured > 0) " ($cured pesakit sembuh serta-merta)" else ""
                val msg = "🌈 Kuasa Rahmat: Embun Penawar turun di $areaName$extra, menyegarkan tubuh & jiwa penduduk."
                activeEvent = ActiveWorldEvent(WorldEventType.HUJAN_PENAWAR, 30f, 30f, x, y, msg)
                chronicle.recordHistoric(currentYear, currentDay, msg, x, y, 8)
            }

            DivinePower.HUJAN_METEOR -> {
                repeat(4) { idx ->
                    val mx = (x + (cryptoRng.nextFloat() - 0.5f) * 14f).coerceIn(5f, gridSize - 6f)
                    val my = (y + (cryptoRng.nextFloat() - 0.5f) * 14f).coerceIn(5f, gridSize - 6f)
                    if (!isWater(mx, my)) {
                        val rType = if (idx < 2) ResourceType.BIJIH_LOGAM else ResourceType.BATU_TAJAM
                        resources.add(ResourceNode(nextEntityId++, rType, mx, my, 6, 6))
                    }
                }
                for (s in settlers) {
                    if (s.isAlive && hypot(s.x - x, s.y - y) <= 32f) {
                        s.morale = (s.morale + 20f).coerceAtMost(100f)
                        s.curiosity = (s.curiosity + 18f).coerceAtMost(100f)
                        s.iq = (s.iq + 2).coerceAtMost(99)
                    }
                }
                val msg = "🌠 Kuasa Rahmat: Hujan Meteor Bertuah gugur di $areaName! Bijih logam & batu bintang ditemui, ilham penduduk melonjak."
                activeEvent = ActiveWorldEvent(WorldEventType.HUJAN_METEOR, 35f, 35f, x, y, msg)
                chronicle.recordHistoric(currentYear, currentDay, msg, x, y, 8)
            }

            DivinePower.TUNAS_SUBUR -> {
                var grown = 0
                repeat(10) { idx ->
                    val tx = (x + (cryptoRng.nextFloat() - 0.5f) * 20f).coerceIn(5f, gridSize - 6f)
                    val ty = (y + (cryptoRng.nextFloat() - 0.5f) * 20f).coerceIn(5f, gridSize - 6f)
                    if (!isWater(tx, ty)) {
                        val rType = if (idx < 7) ResourceType.POKOK_BALAK else ResourceType.SEMAK_BUAH
                        resources.add(ResourceNode(nextEntityId++, rType, tx, ty, 5, 5))
                        grown++
                    }
                }
                for (st in structures) {
                    if ((st.type == StructureType.PETAK_TANAMAN || st.type == StructureType.SEMAIAN_POKOK) &&
                        hypot(st.x - x, st.y - y) <= 28f
                    ) {
                        st.cropProgress = (st.cropProgress + 60f).coerceAtMost(100f)
                    }
                }
                val msg = "🌳 Kuasa Rahmat: Tunas Subur menghidupkan $grown pokok & semak baharu serta menyuburkan tanaman di $areaName."
                chronicle.recordHistoric(currentYear, currentDay, msg, x, y, 7)
            }

            DivinePower.PESTA_KAMPUNG -> {
                if (nearVillage != null) {
                    nearVillage.festivalTimer = 55f
                    nearVillage.festivalReason = "Rahmat Langit"
                    spawnFloatingIcon("🎉", nearVillage.centerX, nearVillage.centerY)
                }
                for (s in settlers) {
                    if (s.isAlive && (hypot(s.x - x, s.y - y) <= 34f || (nearVillage != null && s.villageId == nearVillage.id))) {
                        s.morale = 100f
                        s.energy = (s.energy + 30f).coerceAtMost(100f)
                    }
                }
                val msg = "🎉 Kuasa Rahmat: Pesta Agung bergema di $areaName! Semangat & kemesraan warga melonjak penuh."
                chronicle.recordHistoric(currentYear, currentDay, msg, nearVillage?.centerX ?: x, nearVillage?.centerY ?: y, 8)
            }

            DivinePower.SERU_PENGEMBARA -> {
                val (sx, sy) = findNearestDryBuildSpot(x, y)
                val vid = nearVillage?.id ?: 1
                if (settlers.size < MAX_SETTLERS) {
                    val gender = if (cryptoRng.nextBoolean()) Gender.LELAKI else Gender.PEREMPUAN
                    val name = generateNextPersonName(gender)
                    val iq = 78 + cryptoRng.nextInt(19)
                    val clothesPalette = listOf(0xFF3E6B5C, 0xFF7B5EA7, 0xFF2F6F8F, 0xFFB07D42)
                    val skinPalette = listOf(0xFFD9A679, 0xFFC68E62, 0xFFE3B78F, 0xFFB57C52)
                    val traveler = Settler(
                        id = allocateId(),
                        baseName = name,
                        displayName = name,
                        clanName = name,
                        gender = gender,
                        generation = (settlers.maxOfOrNull { it.generation } ?: 1),
                        ageYears = (20 + cryptoRng.nextInt(14)).toFloat(),
                        iq = iq,
                        traits = mutableSetOf(Trait.INGIN_TAHU, Trait.PEMURAH, Trait.RAJIN),
                        skinColorHex = skinPalette[cryptoRng.nextInt(skinPalette.size)],
                        clothesColorHex = clothesPalette[cryptoRng.nextInt(clothesPalette.size)],
                        x = sx,
                        y = sy,
                        villageId = vid,
                        title = "Pengembara Bijak",
                        curiosity = 92f
                    )
                    traveler.displayName = formatEvolvedName(traveler, civStage)
                    traveler.addItem(ItemType.HERBA, 3)
                    traveler.addItem(ItemType.DAGING_SALAI, 3)
                    traveler.addItem(ItemType.BIJIH_LOGAM, 2)
                    val craftPool = listOf(
                        ItemType.KAPAK_BATU, ItemType.LEMBING, ItemType.CANGKUL,
                        ItemType.PERIUK_TANAH, ItemType.KENDI_AIR, ItemType.ALAT_GANGSA, ItemType.PERAHU_KAYU
                    )
                    craftPool.shuffled().take(3).forEach {
                        traveler.knownCrafts.add(it)
                        if (traveler.equippedTool == null) traveler.addItem(it, 1)
                    }
                    traveler.addDiary("${formatWorldYear(currentYear)}: Tiba di $areaName membawa ilmu baharu.")
                    settlers.add(traveler)
                    spawnFloatingIcon("💡", sx, sy - 0.5f)
                    val msg = "🧭 Kuasa Rahmat: Pengembara Bijak ${traveler.displayName} (IQ $iq) muncul di $areaName membawa ilmu kraf!"
                    activeEvent = ActiveWorldEvent(WorldEventType.PENGEMBARA_BIJAK, 22f, 22f, sx, sy, msg)
                    chronicle.recordHistoric(currentYear, currentDay, msg, sx, sy, 8)
                } else {
                    val msg = "🧭 Populasi sudah mencapai had maksimum ($MAX_SETTLERS jiwa) — Pengembara Bijak tidak dapat masuk."
                    logLive(currentYear, currentDay, msg, sx, sy, 5)
                }
            }

            DivinePower.BANJIR_KILAT -> {
                currentWeather = WeatherType.HUJAN
                wildfires.clear()
                for (st in structures) {
                    val near = hypot(st.x - x, st.y - y) <= 34f
                    if (st.type == StructureType.PETAK_TANAMAN) {
                        st.cropProgress = (st.cropProgress * (if (near) 0.45f else 0.78f)).coerceAtLeast(0f)
                    } else if (st.type == StructureType.PONDOK_DAUN && near) {
                        st.durability -= 28f
                    }
                }
                val msg = "🌊 Sumpahan Langit: Banjir Kilat melanda sekitar $areaName! Kebun & pondok daun diuji arus deras."
                activeEvent = ActiveWorldEvent(WorldEventType.BANJIR_KILAT, 42f, 42f, x, y, msg)
                chronicle.recordHistoric(currentYear, currentDay, msg, x, y, 8)
            }

            DivinePower.RIBUT_TAUFAN -> {
                currentWeather = WeatherType.BERANGIN
                for (st in structures) {
                    val near = hypot(st.x - x, st.y - y) <= 34f
                    val dmgMult = if (near) 1.4f else 0.6f
                    when (st.type) {
                        StructureType.UNGGUN_API -> st.fuel = (st.fuel - 38f * dmgMult).coerceAtLeast(0f)
                        StructureType.PONDOK_DAUN -> st.durability -= 24f * dmgMult
                        StructureType.PAGAR_KAYU -> st.durability -= 18f * dmgMult
                        else -> {}
                    }
                }
                val msg = "🌪️ Sumpahan Langit: Ribut Taufan mengganas di $areaName! Unggun api malap & binaan ringan digoncang."
                activeEvent = ActiveWorldEvent(WorldEventType.RIBUT_TAUFAN, 40f, 40f, x, y, msg)
                chronicle.recordHistoric(currentYear, currentDay, msg, x, y, 8)
            }

            DivinePower.GEMPA_BUMI -> {
                for (st in structures) {
                    if (hypot(st.x - x, st.y - y) <= 28f) {
                        when (st.type) {
                            StructureType.BATU_NISAN, StructureType.PERIGI, StructureType.UNGGUN_API -> {}
                            StructureType.RUMAH_BATU, StructureType.RUMAH_AGAM, StructureType.BALAI_AGUNG,
                            StructureType.MENARA_KAWAL, StructureType.RELAU_GANGSA, StructureType.ISTANA_DIRAJA,
                            StructureType.KOTA_KUBU, StructureType.MENARA_ILMU, StructureType.MONUMEN_DINASTI -> st.durability -= 8f
                            else -> st.durability -= 30f
                        }
                    }
                }
                repeat(3) {
                    val rx = (x + (cryptoRng.nextFloat() - 0.5f) * 14f).coerceIn(4f, gridSize - 5f)
                    val ry = (y + (cryptoRng.nextFloat() - 0.5f) * 14f).coerceIn(4f, gridSize - 5f)
                    if (!isWater(rx, ry)) {
                        val rType = if (cryptoRng.nextBoolean()) ResourceType.BATU_BULAT else ResourceType.BATU_TAJAM
                        resources.add(ResourceNode(nextEntityId++, rType, rx, ry, 5, 5))
                    }
                }
                val msg = "🌋 Sumpahan Langit: Gempa Bumi menggegar tepat di $areaName! Binaan lemah retak & batu baharu terdedah."
                activeEvent = ActiveWorldEvent(WorldEventType.GEMPA_BUMI, 20f, 20f, x, y, msg)
                chronicle.recordHistoric(currentYear, currentDay, msg, x, y, 8)
            }

            DivinePower.SERANGAN_BELALANG -> {
                for (st in structures) {
                    if (st.type == StructureType.PETAK_TANAMAN && hypot(st.x - x, st.y - y) <= 36f) {
                        st.cropProgress = (st.cropProgress * 0.35f).coerceAtLeast(0f)
                    }
                }
                for (node in resources) {
                    if (node.type == ResourceType.SEMAK_BUAH && node.amount > 1 && hypot(node.x - x, node.y - y) <= 36f) {
                        node.amount = (node.amount - 3).coerceAtLeast(1)
                    }
                }
                val msg = "🦗 Sumpahan Langit: Kawanan Belalang menyerbu $areaName, meratah kebun & buah liar!"
                activeEvent = ActiveWorldEvent(WorldEventType.SERANGAN_BELALANG, 40f, 40f, x, y, msg)
                chronicle.recordHistoric(currentYear, currentDay, msg, x, y, 8)
            }

            DivinePower.API_LANGIT -> {
                var lit = 0
                repeat(3) { idx ->
                    val fx = if (idx == 0) x else (x + (cryptoRng.nextFloat() - 0.5f) * 8f).coerceIn(4f, gridSize - 5f)
                    val fy = if (idx == 0) y else (y + (cryptoRng.nextFloat() - 0.5f) * 8f).coerceIn(4f, gridSize - 5f)
                    if (!isWater(fx, fy) && wildfires.size < 16) {
                        wildfires.add(FireSpot(nextEntityId++, fx, fy, 100f, 32f))
                        spawnParticles(ParticleType.SMOKE, fx, fy, 4)
                        lit++
                    }
                }
                val msg = if (lit > 0) {
                    "🔥 Sumpahan Langit: Api Langit menyambar kawasan $areaName dan menyalakan kebakaran padang!"
                } else {
                    "🔥 Api Langit jatuh ke dalam sungai dan padam serta-merta."
                }
                chronicle.recordHistoric(currentYear, currentDay, msg, x, y, 8)
            }

            DivinePower.WABAK_DEMAM -> {
                val targets = settlers
                    .filter { it.isAlive && it.ailment == AilmentType.NONE && hypot(it.x - x, it.y - y) <= 28f }
                    .sortedBy { hypot(it.x - x, it.y - y) }
                    .take(5)
                for (t in targets) {
                    t.ailment = AilmentType.JANGKITAN
                    t.ailmentSeverity = 58f
                    t.thoughtText = "Badan panas menggigil akibat wabak misteri!"
                    spawnFloatingIcon("🤒", t.x, t.y)
                }
                val msg = if (targets.isNotEmpty()) {
                    "☠️ Sumpahan Langit: Wabak Demam melanda $areaName (${targets.size} penduduk terjangkit)!"
                } else {
                    "☠️ Kabus Wabak turun di kawasan sunyi tanpa mangsa."
                }
                chronicle.recordHistoric(currentYear, currentDay, msg, x, y, 8)
            }
        }
    }

    private fun updateActiveWorldEvent(dt: Float) {
        val ev = activeEvent ?: return
        ev.remainingSec -= dt
        eventPulseAccum += dt
        if (eventPulseAccum >= 3.5f) {
            eventPulseAccum = 0f
            when (ev.type) {
                WorldEventType.RIBUT_TAUFAN -> {
                    for (st in structures) {
                        if (st.type == StructureType.UNGGUN_API) st.fuel = (st.fuel - 5f).coerceAtLeast(0f)
                        if (st.type == StructureType.PONDOK_DAUN) st.durability -= 2.5f
                    }
                }
                WorldEventType.SERANGAN_BELALANG -> {
                    for (st in structures) {
                        if (st.type == StructureType.PETAK_TANAMAN) {
                            st.cropProgress = (st.cropProgress - 6f).coerceAtLeast(0f)
                        }
                    }
                }
                WorldEventType.HUJAN_PENAWAR -> {
                    for (s in settlers) {
                        if (s.isAlive) s.health = (s.health + 3f).coerceAtMost(100f)
                    }
                }
                WorldEventType.MUSIM_BUAH -> {
                    for (st in structures) {
                        if (st.type == StructureType.PETAK_TANAMAN) {
                            st.cropProgress = (st.cropProgress + 8f).coerceAtMost(100f)
                        } else if (st.type == StructureType.SEMAIAN_POKOK) {
                            st.cropProgress = (st.cropProgress + 2.5f).coerceAtMost(100f)
                        }
                    }
                }
                else -> {}
            }
        }
        if (ev.remainingSec <= 0f) {
            logLive(
                currentYear, currentDay,
                "${ev.type.icon} ${ev.type.label} telah berakhir.",
                ev.epicentreX, ev.epicentreY, 4
            )
            activeEvent = null
        }
    }

    private fun updateWildfires(dt: Float) {
        if (wildfires.isEmpty()) return
        val newSparks = mutableListOf<FireSpot>()
        val it = wildfires.iterator()
        while (it.hasNext()) {
            val fire = it.next()
            fire.lifeSec -= dt * (if (currentWeather == WeatherType.HUJAN) 8f else 1f)
            if (fire.lifeSec <= 0f) {
                it.remove()
                continue
            }
            // Merebak perlahan ke pokok / rumput berdekatan jika kemarau
            if (currentWeather == WeatherType.KEMARAU_TERIK && wildfires.size + newSparks.size < 10 && cryptoRng.nextFloat() < 0.015f * dt) {
                val nx = (fire.x + (cryptoRng.nextFloat() - 0.5f) * 8f).coerceIn(4f, gridSize - 5f)
                val ny = (fire.y + (cryptoRng.nextFloat() - 0.5f) * 8f).coerceIn(4f, gridSize - 5f)
                if (terrain[ny.toInt() * gridSize + nx.toInt()] != 1.toByte()) {
                    newSparks.add(FireSpot(nextEntityId++, nx, ny, 85f, 22f))
                }
            }
            // Rosakkan pondok/struktur berdekatan
            for (st in structures) {
                if (st.type !in listOf(StructureType.UNGGUN_API, StructureType.PERIGI, StructureType.BATU_NISAN, StructureType.RUMAH_BATU, StructureType.RUMAH_AGAM, StructureType.MENARA_KAWAL, StructureType.BALAI_AGUNG, StructureType.RELAU_GANGSA, StructureType.ISTANA_DIRAJA, StructureType.KOTA_KUBU, StructureType.MENARA_ILMU, StructureType.MONUMEN_DINASTI)) {
                    if (hypot(st.x - fire.x, st.y - fire.y) < 3.5f) {
                        st.durability -= 12f * dt
                    }
                }
            }
            // Cederakan settler yang terlalu dekat dengan api liar
            for (s in settlers) {
                if (s.isAlive && hypot(s.x - fire.x, s.y - fire.y) < 2.2f) {
                    s.health = (s.health - 10f * dt).coerceAtLeast(0f)
                    s.causeOfDeath = "kebakaran padang"
                }
            }
        }
        wildfires.addAll(newSparks)
    }

    private fun updateStructures(dt: Float) {
        val iterator = structures.iterator()
        var bridgeChanged = false
        var structureRemoved = false
        var fenceRemoved = false
        val maturedTrees = mutableListOf<Pair<Float, Float>>()
        while (iterator.hasNext()) {
            val st = iterator.next()
            when (st.type) {
                StructureType.UNGGUN_API -> {
                    val rainDrain = if (currentWeather == WeatherType.HUJAN) 4.2f else 0.55f
                    st.fuel = (st.fuel - rainDrain * dt).coerceAtLeast(0f)
                    if (st.fuel <= 0f) st.durability -= 2f * dt
                }
                StructureType.PONDOK_DAUN -> {
                    val stormDrain = if (currentWeather == WeatherType.HUJAN) 0.55f else 0.08f
                    st.durability -= stormDrain * dt
                }
                StructureType.PETAK_TANAMAN -> {
                    val growthRate = when (currentSeason) {
                        Season.SUBUR -> 1.8f
                        Season.MONSUN -> 1.4f
                        Season.KEMARAU -> 0.35f
                        Season.DINGIN -> 0.7f
                    }
                    val biomeBoost = if (getBiomeAt(st.x, st.y) == BiomeType.LEMBAH_SUBUR) 1.4f else 1.0f
                    st.cropProgress = (st.cropProgress + growthRate * biomeBoost * dt).coerceAtMost(100f)
                }
                StructureType.SEMAIAN_POKOK -> {
                    // Membesar perlahan dari tunas -> pokok muda -> pokok matang (~1 hingga 2 tahun simulasi)
                    val saplingRate = when (currentSeason) {
                        Season.MONSUN -> 0.115f
                        Season.SUBUR -> 0.095f
                        Season.DINGIN -> 0.050f
                        Season.KEMARAU -> 0.025f
                    }
                    st.cropProgress = (st.cropProgress + saplingRate * dt).coerceAtMost(100f)
                    if (st.cropProgress >= 100f) {
                        maturedTrees.add(st.x to st.y)
                        iterator.remove()
                        structureRemoved = true
                        continue
                    }
                }
                else -> {}
            }
            if (st.durability <= 0f && st.type != StructureType.BATU_NISAN) {
                if (st.type == StructureType.JAMBATAN_KAYU) bridgeChanged = true
                if (st.type == StructureType.PAGAR_KAYU) fenceRemoved = true
                iterator.remove()
                structureRemoved = true
            }
        }
        for ((tx, ty) in maturedTrees) {
            resources.add(ResourceNode(nextEntityId++, ResourceType.POKOK_BALAK, tx, ty, 5, 5))
            spawnFloatingIcon("🌳", tx, ty)
            logLive(currentYear, currentDay, "🌳 Anak pokok semaian telah membesar menjadi Pokok Balak matang!", tx, ty, 4)
        }
        if (structureRemoved) {
            markStructuresDirty(fenceAffected = fenceRemoved)
        }
        if (bridgeChanged) {
            rebuildBridgeConnectivity()
        }
    }

    private fun updateSettlers(dt: Float) {
        if (settlers.isEmpty()) return
        rebuildSettlerIndex()

        val thinkBudget = min(when { settlers.size > 450 -> 30; settlers.size > 200 -> 22; settlers.size > 90 -> 16; else -> 12 }, settlers.size)
        for (k in 0 until thinkBudget) {
            if (brainCursor >= settlers.size) brainCursor = 0
            val s = settlers[brainCursor]
            brainCursor++
            if (s.isAlive && s.decisionCooldown <= 0f) {
                brain.think(s, this)
            }
        }

        val deadList = mutableListOf<Settler>()
        val yearDelta = dt / (60f * config.daysPerYear)
        // Pre-compute lokasi Tetua & aura bangunan melalui teras natif Rust (sifar alokasi & tanpa sqrt)
        val chiefs = settlers.filter { it.isAlive && it.isChief }
        val settlerCount = settlers.size
        if (settlerCount > auraSxBuf.size) {
            val newCap = max(settlerCount + 32, auraSxBuf.size * 2)
            auraSxBuf = FloatArray(newCap)
            auraSyBuf = FloatArray(newCap)
            auraFlagsBuf = IntArray(newCap)
            movTxBuf = FloatArray(newCap)
            movTyBuf = FloatArray(newCap)
            movSpdBuf = FloatArray(newCap)
            movArrBuf = FloatArray(newCap)
            movFlagsBuf = IntArray(newCap)
            movAnimBuf = FloatArray(newCap)
            movStatusBuf = ByteArray(newCap)
        }
        for (idx in 0 until settlerCount) {
            val s0 = settlers[idx]
            auraSxBuf[idx] = s0.x
            auraSyBuf[idx] = s0.y
        }

        var stCount = 0
        for (st in structures) {
            val code = when (st.type) {
                StructureType.RUMAH_AGAM -> 1
                StructureType.RUMAH_BATU -> 2
                StructureType.PONDOK_KEKAL, StructureType.PONDOK_DAUN, StructureType.PONDOK_SINGGAH -> 3
                StructureType.UNGGUN_API -> 4
                StructureType.BALAI_AGUNG, StructureType.ISTANA_DIRAJA, StructureType.MENARA_ILMU, StructureType.MONUMEN_DINASTI -> 5
                StructureType.RUMAH_UBAT -> 6
                else -> 0
            }
            if (code != 0) {
                if (stCount >= auraStXBuf.size) {
                    val newCap = auraStXBuf.size * 2
                    auraStXBuf = auraStXBuf.copyOf(newCap)
                    auraStYBuf = auraStYBuf.copyOf(newCap)
                    auraStTypeBuf = auraStTypeBuf.copyOf(newCap)
                    auraStFuelBuf = auraStFuelBuf.copyOf(newCap)
                }
                auraStXBuf[stCount] = st.x
                auraStYBuf[stCount] = st.y
                auraStTypeBuf[stCount] = code
                auraStFuelBuf[stCount] = st.fuel
                stCount++
            }
        }

        val usedRustAuras = NativeSimBridge.computeSettlerAuras(
            settlerCount, auraSxBuf, auraSyBuf,
            stCount, auraStXBuf, auraStYBuf, auraStTypeBuf, auraStFuelBuf,
            auraFlagsBuf
        )
        if (!usedRustAuras) {
            // Fallback Kotlin pantas (kuasa dua jarak, sifar alokasi)
            for (i in 0 until settlerCount) {
                val x = auraSxBuf[i]
                val y = auraSyBuf[i]
                var f = 0
                for (j in 0 until stCount) {
                    val dx = auraStXBuf[j] - x
                    val dy = auraStYBuf[j] - y
                    val d2 = dx * dx + dy * dy
                    if (d2 > 576f) continue
                    when (auraStTypeBuf[j]) {
                        1 -> if (d2 <= 42.25f) f = f or 7
                        2 -> if (d2 <= 30.25f) f = f or 6
                        3 -> if (d2 <= 25.0f) f = f or 4
                        4 -> if (auraStFuelBuf[j] > 5f && d2 <= 64.0f) f = f or 8
                        5 -> f = f or 16
                        6 -> if (d2 <= 30.25f) f = f or 32
                    }
                }
                auraFlagsBuf[i] = f
            }
        }

        for (sIdx in 0 until settlerCount) {
            val s = settlers[sIdx]
            if (!s.isAlive) { movFlagsBuf[sIdx] = 0; continue }
            val auraFlags = auraFlagsBuf[sIdx]

            s.ageYears += yearDelta
            if (s.decisionCooldown > 0f) s.decisionCooldown = (s.decisionCooldown - dt).coerceAtLeast(0f)

            // 1. Kemaskini 7 meter badan (talaan imbangan + metabolisme bayi lebih realistik)
            val childScale = when {
                s.ageYears < 4f -> 0.48f
                s.ageYears < 10f -> 0.68f
                else -> 1.0f
            }
            val thirstRate = (if (currentWeather == WeatherType.KEMARAU_TERIK) 0.90f else 0.54f) * childScale
            val hungerRate = (if (s.currentAction == ActionType.TIDUR) 0.20f else 0.40f) * childScale
            s.thirst = (s.thirst + thirstRate * dt).coerceIn(0f, 100f)
            s.hunger = (s.hunger + hungerRate * dt).coerceIn(0f, 100f)

            // Penjagaan pasif ibu bapa (susuan bayi < 3 thn & kehangatan pelukan bila dekat ibu bapa)
            val nearbyParent = if (s.ageYears < 8f && s.parentIds.isNotEmpty()) {
                var foundP: Settler? = null
                for (pid in s.parentIds) {
                    val p = findSettlerById(pid) ?: continue
                    val pdx = p.x - s.x
                    val pdy = p.y - s.y
                    if (pdx * pdx + pdy * pdy <= 42.25f) {
                        foundP = p
                        break
                    }
                }
                foundP
            } else null
            if (nearbyParent != null && s.ageYears < 3f && nearbyParent.hunger < 84f && nearbyParent.thirst < 84f) {
                if (s.thirst > 22f) {
                    s.thirst = (s.thirst - 9.5f * dt).coerceAtLeast(10f)
                    nearbyParent.thirst = (nearbyParent.thirst + 0.14f * dt).coerceAtMost(96f)
                }
                if (s.hunger > 22f) {
                    s.hunger = (s.hunger - 8.5f * dt).coerceAtLeast(10f)
                    nearbyParent.hunger = (nearbyParent.hunger + 0.12f * dt).coerceAtMost(96f)
                }
            }

            val nearLuxuryHouse = (auraFlags and 1) != 0
            val nearStoneHouse = (auraFlags and 2) != 0
            if (nearLuxuryHouse) {
                s.morale = (s.morale + 0.35f * dt).coerceAtMost(100f)
            }
            if (s.currentAction == ActionType.TIDUR) {
                val nearShelter = (auraFlags and 4) != 0
                val restGain = when {
                    nearLuxuryHouse -> 6.5f
                    nearStoneHouse -> 5.5f
                    nearShelter -> 4.2f
                    else -> 2.6f
                }
                s.energy = (s.energy + restGain * dt).coerceAtMost(100f)
            } else {
                s.energy = (s.energy - 0.35f * dt).coerceAtLeast(0f)
            }

            // Suhu badan (Rumah Batu & Rumah Bangsawan melindungi daripada kesejukan malam & hujan)
            val nearFire = (auraFlags and 8) != 0
            val hasCoat = s.countItem(ItemType.PAKAIAN_KULIT) > 0
            val targetTemp = when {
                nearFire -> 56f
                nearLuxuryHouse -> 54f
                nearStoneHouse -> 52f
                nearbyParent != null && nearbyParent.bodyTemp >= 34f -> 48f
                currentWeather == WeatherType.MALAM_DINGIN && !hasCoat -> 18f
                currentWeather == WeatherType.HUJAN && !hasCoat -> 26f
                currentWeather == WeatherType.KEMARAU_TERIK -> 74f
                else -> 50f
            }
            s.bodyTemp += (targetTemp - s.bodyTemp) * 0.08f * dt

            // Aura Penenang Tetua & Balai Persekutuan (O(V) + bitmask natif Rust)
            val chiefNearby = chiefs.any { c ->
                c.villageId == s.villageId && c.id != s.id &&
                    ((c.x - s.x) * (c.x - s.x) + (c.y - s.y) * (c.y - s.y)) <= 196f
            }
            if (chiefNearby) {
                s.morale = (s.morale + 0.45f * dt).coerceAtMost(100f)
            }
            if ((auraFlags and 16) != 0) {
                s.morale = (s.morale + 0.55f * dt).coerceAtMost(100f)
            }
            val inClinic = (auraFlags and 32) != 0
            if (inClinic && (s.ailment != AilmentType.NONE || s.health < 95f)) {
                s.health = (s.health + 2.4f * dt).coerceAtMost(100f)
                if (s.ailment != AilmentType.NONE) {
                    s.ailmentSeverity -= 6.5f * dt
                    if (s.ailmentSeverity <= 0f) {
                        val curedLabel = s.ailment.label
                        s.ailment = AilmentType.NONE
                        s.ailmentSeverity = 0f
                        spawnFloatingIcon("🩺", s.x, s.y)
                        logLive(currentYear, currentDay, "${s.displayName} sembuh daripada $curedLabel di Rumah Tabib.", s.x, s.y, 4)
                    }
                }
            }

            // Kesan Penyakit / Kecederaan (Ailments)
            var healthDrain = 0f
            if (s.ailment != AilmentType.NONE) {
                val drain = when (s.ailment) {
                    AilmentType.LUKA_BERDARAH -> 0.85f
                    AilmentType.JANGKITAN -> 0.65f
                    AilmentType.BISA_ULAR -> 1.25f
                    AilmentType.NONE -> 0f
                }
                healthDrain += drain
                s.causeOfDeath = s.ailment.label.lowercase()
                // Luka berdarah berisiko jadi jangkitan jika tidak dirawat
                if (s.ailment == AilmentType.LUKA_BERDARAH && cryptoRng.nextFloat() < 0.004f * dt) {
                    s.ailment = AilmentType.JANGKITAN
                }
                // Pemulihan imun perlahan jika kenyang & berehat
                if (s.hunger < 45f && s.thirst < 45f && s.currentAction == ActionType.TIDUR) {
                    s.ailmentSeverity -= 1.5f * dt
                    if (s.ailmentSeverity <= 0f) {
                        s.ailment = AilmentType.NONE
                        s.ailmentSeverity = 0f
                    }
                }
            }

            if (s.thirst >= 98f) { healthDrain += 2.6f; s.causeOfDeath = "dahaga melampau" }
            if (s.hunger >= 98f) { healthDrain += 1.8f; s.causeOfDeath = "kebuluran" }
            if (s.bodyTemp < 16f) { healthDrain += 1.4f; s.causeOfDeath = "hipotermia sejuk" }
            val oldAgePaceScale = (12f / config.daysPerYear.coerceAtLeast(1)).coerceIn(1f, 2f)
            if (s.ageYears > 68f && cryptoRng.nextFloat() < 0.0005f * oldAgePaceScale * dt) {
                healthDrain += 100f
                s.causeOfDeath = "uzur usia tua"
            }

            if (healthDrain > 0f) {
                s.health = (s.health - healthDrain * dt).coerceAtLeast(0f)
            } else if (s.thirst < 55f && s.hunger < 55f && s.bodyTemp in 30f..72f) {
                s.health = (s.health + 0.58f * dt).coerceAtMost(100f)
            }

            // Morale & Curiosity
            if (s.hunger < 45f && s.thirst < 45f && s.health > 75f) {
                s.morale = (s.morale + 0.3f * dt).coerceAtMost(100f)
                s.curiosity = (s.curiosity + 0.25f * dt).coerceAtMost(100f)
            } else if (s.hunger > 75f || s.thirst > 75f) {
                s.morale = (s.morale - 0.5f * dt).coerceAtLeast(0f)
            }

            if (s.health <= 0f) {
                s.isAlive = false
                movFlagsBuf[sIdx] = 0
                deadList.add(s)
                continue
            }

            // 2. Pergerakan & kejar sasaran dinamik (jaga anak, rawat rakan, halau pemangsa)
            if (s.currentAction == ActionType.JAGA_ANAK || s.currentAction == ActionType.RAWAT_RAKAN) {
                s.targetSettlerId?.let { tid ->
                    findSettlerById(tid)?.let { tgt ->
                        s.targetX = tgt.x
                        s.targetY = tgt.y
                    }
                }
            } else if (s.currentAction == ActionType.LINDUNG) {
                s.targetWildlifeId?.let { wid ->
                    wildlife.firstOrNull { it.id == wid }?.let { pred ->
                        s.targetX = pred.x
                        s.targetY = pred.y
                    }
                }
            }

            // Bekalan perjalanan automatik semasa ekspedisi Hijrah supaya perintis selamat sampai
            if (s.currentAction == ActionType.HIJRAH || s.currentAction == ActionType.EKSPEDISI || s.currentAction == ActionType.SERANG_SARANG || s.currentAction == ActionType.KARAVAN) {
                if (s.hunger >= 68f) {
                    when {
                        s.removeItem(ItemType.DAGING_SALAI, 1) -> s.hunger = (s.hunger - 52f).coerceAtLeast(10f)
                        s.removeItem(ItemType.BUAH, 1) -> {
                            s.hunger = (s.hunger - 35f).coerceAtLeast(10f)
                            s.thirst = (s.thirst - 12f).coerceAtLeast(10f)
                        }
                    }
                }
                if (s.thirst >= 76f) {
                    s.thirst = (s.thirst - 30f).coerceAtLeast(15f)
                }
            }

            // Halakan laluan melalui Jambatan Kayu bersambung penuh jika sasaran di seberang sungai
            // Singgah pantas di Pondok Singgah semasa perantauan jauh untuk pulihkan tenaga
            if ((s.currentAction == ActionType.EKSPEDISI || s.currentAction == ActionType.KARAVAN || s.currentAction == ActionType.HIJRAH) && (s.energy < 70f || s.hunger > 55f)) {
                val nearWaystation = structures.any { it.type == StructureType.PONDOK_SINGGAH && abs(it.x - s.x) < 4.5f && abs(it.y - s.y) < 4.5f }
                if (nearWaystation) {
                    s.energy = (s.energy + 12f * dt).coerceAtMost(100f)
                    s.hunger = (s.hunger - 8f * dt).coerceAtLeast(15f)
                    s.thirst = (s.thirst - 10f * dt).coerceAtLeast(10f)
                }
            }

            val hasBoat = hasRiverTransport(s)
            val moveSpeed = when {
                s.currentAction == ActionType.LARI -> 6.8f
                s.currentAction == ActionType.LINDUNG -> 5.9f
                s.currentAction == ActionType.EKSPEDISI -> 5.2f
                s.currentAction == ActionType.SERANG_SARANG -> 5.4f
                s.currentAction == ActionType.HIJRAH -> 4.9f
                s.currentAction == ActionType.JAGA_ANAK -> 4.8f
                s.ailment != AilmentType.NONE -> 2.4f
                s.pregnancyTimer >= 0f -> 2.9f
                currentWeather == WeatherType.HUJAN -> 2.8f
                else -> 4.0f
            }
            val arrivalThreshold = when (s.currentAction) {
                ActionType.LINDUNG, ActionType.SERANG_SARANG -> 2.6f
                ActionType.EKSPEDISI -> 2.2f
                ActionType.JAGA_ANAK, ActionType.RAWAT_RAKAN -> 2.4f
                else -> 0.7f
            }
            auraSxBuf[sIdx] = s.x
            auraSyBuf[sIdx] = s.y
            movTxBuf[sIdx] = s.targetX
            movTyBuf[sIdx] = s.targetY
            movSpdBuf[sIdx] = moveSpeed
            movArrBuf[sIdx] = arrivalThreshold
            movAnimBuf[sIdx] = s.animPhase
            var mFlags = 8
            if (hasBoat) mFlags = mFlags or 1
            if (s.currentAction == ActionType.TIDUR) mFlags = mFlags or 2
            if (s.currentAction == ActionType.CARI_AIR) mFlags = mFlags or 4
            movFlagsBuf[sIdx] = mFlags
        }

        // 2B. Pergerakan Pukal Settler melalui Teras Rust (1 panggilan JNI untuk semua settler!)
        val cc = completedBridgeCrossings.size
        if (cc > crXBuf.size) {
            crXBuf = FloatArray(cc + 4)
            crNyBuf = FloatArray(cc + 4)
            crSyBuf = FloatArray(cc + 4)
        }
        for (k in 0 until cc) {
            val c = completedBridgeCrossings[k]
            crXBuf[k] = c.first
            crNyBuf[k] = c.second
            crSyBuf[k] = c.third
        }
        val usedRustSettlerMove = NativeSimBridge.stepSettlersMove(
            settlerCount, dt, gridSize,
            cachedBridgeCount, bridgeXBuf, bridgeYBuf,
            cc, crXBuf, crNyBuf, crSyBuf,
            auraSxBuf, auraSyBuf, movTxBuf, movTyBuf,
            movSpdBuf, movArrBuf, movFlagsBuf, movAnimBuf, movStatusBuf
        )
        if (usedRustSettlerMove) {
            val nGrid = gridSize
            for (sIdx in 0 until settlerCount) {
                val s = settlers[sIdx]
                if (!s.isAlive) continue
                when (movStatusBuf[sIdx].toInt()) {
                    4 -> {
                        s.x = auraSxBuf[sIdx]
                        s.y = auraSyBuf[sIdx]
                        s.animPhase = movAnimBuf[sIdx]
                        val gx = s.x.toInt().coerceIn(0, nGrid - 1)
                        val gy = s.y.toInt().coerceIn(0, nGrid - 1)
                        val idx = gy * nGrid + gx
                        if (footpaths[idx] < 95 && cryptoRng.nextInt(6) == 0) {
                            footpaths[idx] = (footpaths[idx] + 1).toByte()
                        }
                    }
                    0 -> {
                        s.x = auraSxBuf[sIdx]
                        s.y = auraSyBuf[sIdx]
                        s.animPhase = movAnimBuf[sIdx]
                    }
                    1 -> {
                        s.x = auraSxBuf[sIdx]
                        s.y = auraSyBuf[sIdx]
                        s.animPhase = movAnimBuf[sIdx]
                        executeArrivalAction(s, dt)
                    }
                    2 -> {
                        s.targetNodeId = null
                        s.targetStructureId = null
                        s.targetWildlifeId = null
                        s.targetSettlerId = null
                        if (s.currentAction == ActionType.HIJRAH) {
                            s.migrationTargetX = -1f
                            s.migrationTargetY = -1f
                        }
                        s.targetX = s.x
                        s.targetY = s.y
                        s.currentAction = ActionType.IDLE
                        s.thoughtText = "Sungai menghalang laluan! Perlukan Jambatan Kayu bersambung penuh."
                        s.decisionCooldown = 0.6f
                    }
                    3 -> {
                        s.targetX = s.x
                        s.targetY = s.y
                        s.currentAction = ActionType.IDLE
                        s.thoughtText = "Tersekat di tebing sungai — perlukan Jambatan Kayu bersambung penuh."
                        s.decisionCooldown = 0.6f
                    }
                }
            }
        } else {
            for (sIdx in 0 until settlerCount) {
                val s = settlers[sIdx]
                if (!s.isAlive) continue
            val hasBoat = hasRiverTransport(s)
            val mySide = getRiverSide(s.x, s.y)
            val tgtSide = getRiverSide(s.targetX, s.targetY)
            var navX = s.targetX
            var navY = s.targetY
            var blockedByRiver = false
            if (mySide != 0 && tgtSide != 0 && mySide != tgtSide) {
                val bridge = completedBridgeCrossings.minByOrNull { abs(it.first - s.x) + abs(it.first - s.targetX) }
                if (hasBoat) {
                    navX = s.targetX
                    navY = s.targetY
                } else if (bridge != null) {
                    val (bx, northY, southY) = bridge
                    val entryY = if (mySide < 0) northY else southY
                    val exitY = if (mySide < 0) southY else northY
                    if (abs(s.x - bx) > 1.8f) {
                        navX = bx
                        navY = entryY
                    } else {
                        navX = bx
                        navY = exitY
                    }
                } else {
                    blockedByRiver = true
                }
            }

            if (blockedByRiver) {
                s.targetNodeId = null
                s.targetStructureId = null
                s.targetWildlifeId = null
                s.targetSettlerId = null
                if (s.currentAction == ActionType.HIJRAH) {
                    s.migrationTargetX = -1f
                    s.migrationTargetY = -1f
                }
                s.targetX = s.x
                s.targetY = s.y
                s.currentAction = ActionType.IDLE
                s.thoughtText = "Sungai menghalang laluan! Perlukan Jambatan Kayu bersambung penuh."
                s.decisionCooldown = 0.6f
                continue
            }

            val dx = navX - s.x
            val dy = navY - s.y
            val navDist = hypot(dx, dy)
            val finalDist = hypot(s.targetX - s.x, s.targetY - s.y)
            val onWater = isWater(s.x, s.y)
            val onBridge = onWater && isOnCompletedBridge(s.x, s.y)
            val moveSpeed = when {
                onWater && !onBridge && hasBoat -> 6.4f
                onBridge -> 4.6f
                onWater -> 1.8f
                s.currentAction == ActionType.LARI -> 6.8f
                s.currentAction == ActionType.LINDUNG -> 5.9f
                s.currentAction == ActionType.EKSPEDISI -> 5.2f
                s.currentAction == ActionType.SERANG_SARANG -> 5.4f
                s.currentAction == ActionType.HIJRAH -> 4.9f
                s.currentAction == ActionType.JAGA_ANAK -> 4.8f
                s.ailment != AilmentType.NONE -> 2.4f
                s.pregnancyTimer >= 0f -> 2.9f
                currentWeather == WeatherType.HUJAN -> 2.8f
                else -> 4.0f
            }

            val arrivalThreshold = when (s.currentAction) {
                ActionType.LINDUNG, ActionType.SERANG_SARANG -> 2.6f
                ActionType.EKSPEDISI -> 2.2f
                ActionType.JAGA_ANAK, ActionType.RAWAT_RAKAN -> 2.4f
                else -> 0.7f
            }
            if (finalDist > arrivalThreshold && navDist > 0.25f && s.currentAction != ActionType.TIDUR) {
                val stepDist = min(navDist, moveSpeed * dt)
                val nx = (s.x + (dx / navDist) * stepDist).coerceIn(2f, gridSize - 3f)
                val ny = (s.y + (dy / navDist) * stepDist).coerceIn(2f, gridSize - 3f)
                val canStep = !isWater(nx, ny) || isOnCompletedBridge(nx, ny) || hasBoat
                if (canStep) {
                    s.x = nx
                    s.y = ny
                    s.animPhase += dt * 7f

                    val gx = s.x.toInt().coerceIn(0, gridSize - 1)
                    val gy = s.y.toInt().coerceIn(0, gridSize - 1)
                    val idx = gy * gridSize + gx
                    if (terrain[idx] == 0.toByte() && footpaths[idx] < 95) {
                        if (cryptoRng.nextInt(6) == 0) {
                            footpaths[idx] = (footpaths[idx] + 1).toByte()
                        }
                    }
                } else {
                    // Cuba gelongsor sepanjang tebing kering atau hentikan jika tiada jambatan lengkap
                    if (!isWater(nx, s.y)) {
                        s.x = nx
                        s.animPhase += dt * 5f
                    } else if (!isWater(s.x, ny)) {
                        s.y = ny
                        s.animPhase += dt * 5f
                    } else if (s.currentAction == ActionType.CARI_AIR) {
                        executeArrivalAction(s, dt)
                    } else {
                        s.targetX = s.x
                        s.targetY = s.y
                        s.currentAction = ActionType.IDLE
                        s.thoughtText = "Tersekat di tebing sungai — perlukan Jambatan Kayu bersambung penuh."
                        s.decisionCooldown = 0.6f
                    }
                }
            } else {
                executeArrivalAction(s, dt)
            }
            }
        }

        // Pruning kematian segera + kekosongan kuasa jika Tetua meninggal
        for (dead in deadList) {
            processSettlerDeath(dead)
        }
    }

    private fun executeArrivalAction(s: Settler, dt: Float) {
        when (s.currentAction) {
            ActionType.EKSPEDISI -> {
                val site = s.expeditionSiteId?.let { sid -> mysterySites.firstOrNull { it.id == sid } }
                if (site != null && !site.discovered) {
                    site.discovered = true
                    site.discoveredBy = s.displayName
                    site.discoveredYear = currentYear
                    val rewardText = when (site.type) {
                        MysterySiteType.GUA_PURBA -> {
                            s.iq = (s.iq + 10).coerceAtMost(99)
                            s.knownCrafts.add(ItemType.ALAT_GANGSA)
                            s.knownCrafts.add(ItemType.PERAHU_KAYU)
                            if (s.title.isBlank()) s.title = "Peneroka Purba"
                            "IQ +10 & membuka rahsia Perahu Kayu serta Alat Gangsa"
                        }
                        MysterySiteType.MATA_AIR_PANAS -> {
                            s.health = 100f
                            s.ailment = AilmentType.NONE
                            s.ailmentSeverity = 0f
                            s.addItem(ItemType.HERBA, 3)
                            if (s.title.isBlank()) s.title = "Pencari Penawar"
                            "kesihatan pulih penuh & membawa pulang 3 Herba langka"
                        }
                        MysterySiteType.BATU_MONOLIT -> {
                            s.iq = (s.iq + 12).coerceAtMost(99)
                            s.curiosity = 100f
                            if (s.title.isBlank()) s.title = "Ahli Bintang"
                            "IQ +12 & inspirasi ilmu bintang"
                        }
                        MysterySiteType.LOMBONG_LAMA -> {
                            s.addItem(ItemType.BIJIH_LOGAM, 4)
                            resources.add(ResourceNode(nextEntityId++, ResourceType.BIJIH_LOGAM, (site.x + 2f).coerceIn(4f, gridSize - 5f), (site.y + 1.5f).coerceIn(4f, gridSize - 5f), 8, 8))
                            if (s.title.isBlank()) s.title = "Peneroka Lombong"
                            "membawa pulang 4 Bijih Logam & membuka urat lombong"
                        }
                    }
                    s.morale = 100f
                    broadcastRespect(s.id, s.villageId, 16f)
                    playDiscoverySound()
                    spawnFloatingIcon(site.type.icon, site.x, site.y)
                    s.addDiary("T$currentYear: Menemui ${site.type.label} ($rewardText).")
                    chronicle.recordHistoric(
                        currentYear, currentDay,
                        "${site.type.icon} Penemuan Agung! ${s.displayName} ${site.type.loreNote} ($rewardText)!",
                        site.x, site.y, 9
                    )
                    s.thoughtText = "Berjaya menemui ${site.type.label}! Pulang membawa berita agung!"
                }
                s.expeditionSiteId = null
                val homeV = villages.firstOrNull { it.id == s.villageId }
                s.targetX = homeV?.centerX ?: s.x
                s.targetY = homeV?.centerY ?: s.y
                s.currentAction = ActionType.MERANTAU
                s.decisionCooldown = 2.5f
            }
            ActionType.SERANG_SARANG -> {
                val den = s.targetDenId?.let { did -> predatorDens.firstOrNull { it.id == did } }
                if (den != null && hypot(den.x - s.x, den.y - s.y) <= 3.2f) {
                    val dmg = when {
                        s.countItem(ItemType.SENJATA_BESI) > 0 -> 88f
                        s.countItem(ItemType.ALAT_GANGSA) > 0 -> 65f
                        s.countItem(ItemType.LEMBING) > 0 -> 45f
                        else -> 32f
                    }
                    den.hp -= dmg
                    spawnFloatingIcon("🔥", den.x, den.y)
                    playGatherSound()
                    if (cryptoRng.nextInt(100) < 30) {
                        s.health = (s.health - 8f).coerceAtLeast(15f)
                    }
                    if (den.hp <= 0f) {
                        predatorDens.remove(den)
                        s.addItem(ItemType.DAGING_MENTAH, 2)
                        s.addItem(ItemType.KULIT, 2)
                        s.huntsCompleted++
                        broadcastRespect(s.id, s.villageId, 14f)
                        if (s.title.isBlank()) s.title = "Pemusnah Sarang"
                        s.addDiary("T$currentYear: Memusnahkan Sarang Pemangsa di hutan liar.")
                        chronicle.recordHistoric(
                            currentYear, currentDay,
                            "🔥 ${s.displayName} berjaya memusnahkan Sarang Pemangsa di hutan liar demi keselamatan kampung!",
                            den.x, den.y, 8
                        )
                        playDiscoverySound()
                        s.targetDenId = null
                        s.currentAction = ActionType.IDLE
                        s.decisionCooldown = 1.5f
                    }
                } else {
                    s.targetDenId = null
                    s.currentAction = ActionType.IDLE
                    s.decisionCooldown = 0f
                }
            }
            ActionType.HIJRAH -> {
                s.migrationTargetX = -1f
                s.migrationTargetY = -1f
                val v = villages.firstOrNull { it.id == s.villageId }
                val anchorX = v?.centerX ?: s.x
                val anchorY = v?.centerY ?: s.y
                if (countStructuresInVillage(s.villageId, StructureType.UNGGUN_API) == 0) {
                    val (fx, fy) = findOrganizedBuildSpot(StructureType.UNGGUN_API, s.villageId, s.iq, anchorX, anchorY)
                    spawnStructure(StructureType.UNGGUN_API, fx, fy, s)
                    val (hx, hy) = findOrganizedBuildSpot(StructureType.PONDOK_DAUN, s.villageId, s.iq, anchorX, anchorY)
                    spawnStructure(StructureType.PONDOK_DAUN, hx, hy, s)
                    syncAmbientNpcs()
                }
                s.morale = (s.morale + 15f).coerceAtMost(100f)
                s.thoughtText = "Tiba di ${getVillageName(s.villageId)}! Menyalakan unggun penempatan baharu."
                s.currentAction = ActionType.IDLE
                s.decisionCooldown = 0f
            }
            ActionType.BERPESTA -> {
                s.morale = (s.morale + 3.2f * dt).coerceAtMost(100f)
                s.animPhase += dt * 9f
                for (other in settlers) {
                    if (other.id != s.id && other.villageId == s.villageId && hypot(other.x - s.x, other.y - s.y) < 6f) {
                        s.adjustAffinity(other.id, 1.2f * dt)
                        break
                    }
                }
                val v = villages.firstOrNull { it.id == s.villageId }
                if (v == null || v.festivalTimer <= 0f) {
                    s.currentAction = ActionType.IDLE
                    s.decisionCooldown = 0f
                }
            }
            ActionType.ZIARAH -> {
                s.morale = (s.morale + 14f).coerceAtMost(100f)
                spawnFloatingIcon("🕯️", s.x, s.y)
                val grave = s.targetStructureId?.let { id -> structures.firstOrNull { it.id == id } }
                if (grave != null && grave.inscription.isNotBlank()) {
                    s.addDiary("T$currentYear: Menziarahi pusara ${grave.inscription}.")
                }
                s.currentAction = ActionType.IDLE
                s.decisionCooldown = 2.0f
            }
            ActionType.KARAVAN -> {
                socialGenetics.handleCaravanArrival(s, this)
            }
            ActionType.SERBU -> {
                val rack = s.targetStructureId?.let { id -> structures.firstOrNull { it.id == id } }
                if (rack != null) {
                    socialGenetics.handleRaidArrival(s, rack, this)
                } else {
                    s.currentAction = ActionType.IDLE
                    s.decisionCooldown = 0f
                }
            }
            ActionType.JAGA_ANAK -> {
                val child = s.targetSettlerId?.let { id -> findSettlerById(id) }
                if (child != null && hypot(child.x - s.x, child.y - s.y) <= 3.2f) {
                    var cared = false
                    if (child.thirst >= 32f) {
                        child.thirst = (child.thirst - 68f).coerceAtLeast(0f)
                        spawnFloatingIcon("💧", child.x, child.y)
                        cared = true
                    }
                    if (child.hunger >= 32f) {
                        val fed = when {
                            s.removeItem(ItemType.DAGING_SALAI, 1) -> {
                                child.hunger = (child.hunger - 68f).coerceAtLeast(0f); true
                            }
                            s.removeItem(ItemType.BUAH, 1) -> {
                                child.hunger = (child.hunger - 52f).coerceAtLeast(0f)
                                child.thirst = (child.thirst - 14f).coerceAtLeast(0f); true
                            }
                            s.removeItem(ItemType.DAGING_MENTAH, 1) -> {
                                child.hunger = (child.hunger - 48f).coerceAtLeast(0f); true
                            }
                            s.gender == Gender.PEREMPUAN && child.ageYears < 3f -> {
                                child.hunger = (child.hunger - 55f).coerceAtLeast(0f)
                                s.hunger = (s.hunger + 7f).coerceAtMost(95f); true
                            }
                            else -> false
                        }
                        if (fed) {
                            spawnFloatingIcon("🍼", child.x, child.y)
                            cared = true
                        }
                    }
                    if ((child.ailment != AilmentType.NONE || child.health < 75f) && s.removeItem(ItemType.HERBA, 1)) {
                        child.health = (child.health + 42f).coerceAtMost(100f)
                        child.ailment = AilmentType.NONE
                        child.ailmentSeverity = 0f
                        s.healsGiven++
                        spawnFloatingIcon("🩺", child.x, child.y)
                        cared = true
                    }
                    if (child.bodyTemp < 36f) {
                        child.bodyTemp = 48f
                        cared = true
                    }
                    if (cared) {
                        child.morale = (child.morale + 10f).coerceAtMost(100f)
                        child.adjustAffinity(s.id, 8f)
                        child.thoughtText = "Dijaga & diberi makan minum oleh ${s.displayName}."
                        s.thoughtText = "Selesai menjaga & menyuap anak (${child.baseName})."
                    }
                    s.currentAction = ActionType.IDLE
                    s.decisionCooldown = 1.2f
                } else if (child != null) {
                    s.targetX = child.x
                    s.targetY = child.y
                } else {
                    s.currentAction = ActionType.IDLE
                    s.decisionCooldown = 0f
                }
            }
            ActionType.LINDUNG -> {
                val pred = s.targetWildlifeId?.let { id -> wildlife.firstOrNull { it.id == id } }
                if (pred != null) {
                    val dPred = hypot(pred.x - s.x, pred.y - s.y)
                    if (dPred <= 3.0f) {
                        val weaponDmg = when {
                            s.countItem(ItemType.SENJATA_BESI) > 0 -> 105f
                            s.countItem(ItemType.ALAT_GANGSA) > 0 -> 82f
                            s.countItem(ItemType.LEMBING) > 0 -> 58f
                            s.countItem(ItemType.KAPAK_BATU) > 0 -> 48f
                            s.countItem(ItemType.OBOR_API) > 0 -> 46f
                            s.countItem(ItemType.PISAU_BATU) > 0 || s.countItem(ItemType.TUKUL_BATU) > 0 -> 36f
                            else -> 24f
                        }
                        val braveBonus = if (s.traits.contains(Trait.BERANI)) 12f else 0f
                        pred.health -= (weaponDmg + braveBonus)

                        // Halau pemangsa jauh dari anak & kampung
                        val pdx = pred.x - s.x
                        val pdy = pred.y - s.y
                        val pd = max(0.5f, hypot(pdx, pdy))
                        pred.targetX = (pred.x + (pdx / pd) * 24f).coerceIn(4f, gridSize - 5f)
                        pred.targetY = (pred.y + (pdy / pd) * 24f).coerceIn(4f, gridSize - 5f)
                        pred.aiTimer = 5.0f

                        // Risiko kecil tercalar masa menghalau pemangsa
                        val counterChance = if (s.countItem(ItemType.LEMBING) > 0 || s.countItem(ItemType.OBOR_API) > 0) 22 else 45
                        if (cryptoRng.nextInt(100) < counterChance) {
                            s.health = (s.health - 9f).coerceAtLeast(10f)
                        }

                        spawnFloatingIcon("🛡️", pred.x, pred.y)
                        playGatherSound()

                        if (pred.health <= 0f) {
                            wildlife.remove(pred)
                            s.addItem(ItemType.DAGING_MENTAH, 2)
                            s.addItem(ItemType.KULIT, 2)
                            s.huntsCompleted++
                            broadcastRespect(s.id, s.villageId, 12f)
                            if (s.title.isBlank()) s.title = "Pelindung Kampung"
                            s.addDiary("T$currentYear: Menumpaskan ${pred.kind.label} demi melindungi keluarga & kampung.")
                            chronicle.recordHistoric(
                                currentYear, currentDay,
                                "Keberanian! ${s.displayName} menumpaskan ${pred.kind.label} yang mengancam penduduk!",
                                s.x, s.y, 7
                            )
                            playDiscoverySound()
                        } else {
                            broadcastRespect(s.id, s.villageId, 5f)
                            logLive(
                                currentYear, currentDay,
                                "${s.displayName} menghalau ${pred.kind.label} daripada menghampiri penduduk!",
                                s.x, s.y, 6
                            )
                        }
                        s.currentAction = ActionType.IDLE
                        s.decisionCooldown = 1.2f
                    } else {
                        s.targetX = pred.x
                        s.targetY = pred.y
                    }
                } else {
                    s.currentAction = ActionType.IDLE
                    s.decisionCooldown = 0f
                }
            }
            ActionType.RAWAT_RAKAN -> {
                val patient = s.targetSettlerId?.let { id -> findSettlerById(id) }
                if (patient != null && hypot(patient.x - s.x, patient.y - s.y) <= 3.0f) {
                    if (s.removeItem(ItemType.HERBA, 1)) {
                        patient.health = (patient.health + 40f).coerceAtMost(100f)
                        patient.ailment = AilmentType.NONE
                        patient.ailmentSeverity = 0f
                        // Jika yang dirawat ialah anak kecil yang juga dahaga, segarkan sekali
                        if (patient.ageYears < 8f && patient.thirst > 45f) {
                            patient.thirst = (patient.thirst - 45f).coerceAtLeast(0f)
                        }
                        patient.adjustRespect(s.id, 14f)
                        patient.adjustAffinity(s.id, 15f)
                        s.healsGiven++
                        spawnFloatingIcon("🩺", patient.x, patient.y)
                        broadcastRespect(s.id, s.villageId, 4f)
                        logLive(currentYear, currentDay, "${s.displayName} merawat ${patient.displayName} dengan Herba Hutan.", s.x, s.y, 5)
                    }
                    s.currentAction = ActionType.IDLE
                    s.decisionCooldown = 0f
                } else if (patient != null) {
                    s.targetX = patient.x
                    s.targetY = patient.y
                } else {
                    s.currentAction = ActionType.IDLE
                    s.decisionCooldown = 0f
                }
            }
            ActionType.TANAM_TUAI -> {
                val farm = s.targetStructureId?.let { id -> structures.firstOrNull { it.id == id } }
                if (farm != null && farm.type == StructureType.PETAK_TANAMAN) {
                    if (farm.cropProgress >= 95f) {
                        farm.cropProgress = 10f
                        val yieldQty = if (s.countItem(ItemType.CANGKUL) > 0) 4 else 2
                        s.addItem(ItemType.BUAH, yieldQty)
                        s.addItem(ItemType.BENIH, 1)
                        broadcastRespect(s.id, s.villageId, 3f)
                        playGatherSound()
                        logLive(currentYear, currentDay, "${s.displayName} menuai $yieldQty hasil tanaman di kebun.", farm.x, farm.y, 4)
                    } else {
                        farm.cropProgress = (farm.cropProgress + 18f).coerceAtMost(100f)
                    }
                }
                s.currentAction = ActionType.IDLE
                s.decisionCooldown = 0f
            }
            ActionType.CARI_AIR -> {
                s.thirst = (s.thirst - 35f * dt).coerceAtLeast(0f)
                if (s.childrenIds.isNotEmpty()) {
                    for (kid in settlers) {
                        if (kid.isAlive && kid.id in s.childrenIds && kid.ageYears < 8f && hypot(kid.x - s.x, kid.y - s.y) <= 8.5f) {
                            kid.thirst = (kid.thirst - 35f * dt).coerceAtLeast(0f)
                        }
                    }
                }
                if (s.thirst <= 10f) {
                    s.decisionCooldown = 0f
                    s.currentAction = ActionType.IDLE
                }
            }
            ActionType.CARI_MAKAN -> {
                val rack = s.targetStructureId?.let { id -> structures.firstOrNull { it.id == id } }
                if (rack != null && rack.storedFood > 0) {
                    rack.storedFood--
                    if (s.hunger < 45f && s.childrenIds.isNotEmpty()) {
                        s.addItem(ItemType.DAGING_SALAI, 1)
                    } else {
                        s.hunger = (s.hunger - 50f).coerceAtLeast(0f)
                    }
                    s.decisionCooldown = 0f
                    s.currentAction = ActionType.IDLE
                    return
                }
                val node = s.targetNodeId?.let { id -> resources.firstOrNull { it.id == id } }
                if (node != null && node.amount > 0) {
                    node.amount--
                    if (node.amount <= 0 && node.type == ResourceType.SEMAK_BUAH) {
                        resources.remove(node)
                    }
                    s.addItem(ItemType.BUAH, 1)
                    if (s.hunger > 45f) {
                        s.removeItem(ItemType.BUAH, 1)
                        s.hunger = (s.hunger - 35f).coerceAtLeast(0f)
                    }
                    // Risiko kecil patukan ular masa meredah semak liar
                    if (s.ailment == AilmentType.NONE && cryptoRng.nextInt(1000) < 4) {
                        s.ailment = AilmentType.BISA_ULAR
                        s.ailmentSeverity = 60f
                        logLive(currentYear, currentDay, "${s.displayName} dipatuk ular semak ketika mencari buah!", s.x, s.y, 6)
                    }
                    s.decisionCooldown = 0f
                    s.currentAction = ActionType.IDLE
                } else {
                    s.decisionCooldown = 0f
                }
            }
            ActionType.TEBANG_KAYU, ActionType.KUTIP_SUMBER, ActionType.RAWAT_DIRI -> {
                val targetStruct = s.targetStructureId?.let { id -> structures.firstOrNull { it.id == id } }
                if (s.currentAction == ActionType.RAWAT_DIRI && targetStruct != null && targetStruct.type == StructureType.RUMAH_UBAT) {
                    if (s.ailment == AilmentType.NONE && s.health >= 90f) {
                        s.thoughtText = "Badan kembali segar selepas dirawat di Rumah Tabib."
                        s.decisionCooldown = 0f
                        s.currentAction = ActionType.IDLE
                    }
                    return
                }
                val node = s.targetNodeId?.let { id -> resources.firstOrNull { it.id == id } }
                if (node != null && node.amount > 0) {
                    val hasAxe = s.countItem(ItemType.SENJATA_BESI) > 0 || s.countItem(ItemType.ALAT_GANGSA) > 0 || s.countItem(ItemType.KAPAK_BATU) > 0
                    val chance = if (node.type == ResourceType.POKOK_BALAK && !hasAxe) 35 else 85
                    if (cryptoRng.nextInt(100) < chance) {
                        node.amount--
                        val gained = when (node.type) {
                            ResourceType.POKOK_BALAK -> {
                                s.addItem(ItemType.DEDAUN, 1)
                                val saplingChance = if (s.iq >= 50) 48 else 24
                                if (s.countItem(ItemType.ANAK_POKOK) < 4 && cryptoRng.nextInt(100) < saplingChance) {
                                    s.addItem(ItemType.ANAK_POKOK, 1)
                                }
                                playGatherSound()
                                spawnParticles(ParticleType.WOODCHIP, node.x, node.y, 4)
                                ItemType.KAYU
                            }
                            ResourceType.RANTING -> ItemType.RANTING
                            ResourceType.SEMAK_BUAH -> ItemType.BUAH
                            ResourceType.BATU_TAJAM -> ItemType.BATU_TAJAM
                            ResourceType.BATU_BULAT -> ItemType.BATU_BULAT
                            ResourceType.TANAH_LIAT -> ItemType.TANAH_LIAT
                            ResourceType.ROTAN -> ItemType.ROTAN
                            ResourceType.HERBA -> ItemType.HERBA
                            ResourceType.RUMPUT_KERING -> ItemType.RUMPUT_KERING
                            ResourceType.BIJIH_LOGAM -> {
                                playGatherSound()
                                ItemType.BIJIH_LOGAM
                            }
                        }
                        s.addItem(gained, 1)
                        if (node.amount <= 0 && (node.type == ResourceType.POKOK_BALAK || node.type == ResourceType.SEMAK_BUAH)) {
                            resources.remove(node)
                        }
                        s.failCounter = 0
                    } else {
                        s.failCounter++
                        s.thoughtText = "Susah tebang pokok guna tangan kosong, perlukan batu tajam..."
                        if (s.failCounter >= 5) {
                            s.failCounter = 0
                            s.decisionCooldown = 0f
                            s.currentAction = ActionType.IDLE
                            return
                        }
                    }
                    s.decisionCooldown = 0f
                    s.currentAction = ActionType.IDLE
                } else {
                    s.decisionCooldown = 0f
                    s.currentAction = ActionType.IDLE
                }
            }
            ActionType.MEMBURU -> {
                val prey = s.targetWildlifeId?.let { id -> wildlife.firstOrNull { it.id == id } }
                if (prey != null) {
                    val dist = hypot(prey.x - s.x, prey.y - s.y)
                    if (dist < 2.2f) {
                        val successRate = when { s.countItem(ItemType.SENJATA_BESI) > 0 -> 96; s.countItem(ItemType.ALAT_GANGSA) > 0 -> 90; s.countItem(ItemType.LEMBING) > 0 -> 75; else -> 35 }
                        if (cryptoRng.nextInt(100) < successRate) {
                            wildlife.remove(prey)
                            s.addItem(ItemType.DAGING_MENTAH, 2)
                            s.addItem(ItemType.KULIT, 1)
                            s.huntsCompleted++
                            broadcastRespect(s.id, s.villageId, 5f)
                            if (s.huntsCompleted == 10 && s.title.isBlank()) {
                                s.title = "Pemburu Ulung"
                            }
                            logLive(currentYear, currentDay, "${s.displayName} berjaya memburu ${prey.kind.label}.", s.x, s.y, 5)
                            playDiscoverySound()
                        } else {
                            s.health = (s.health - 10f).coerceAtLeast(5f)
                            if (prey.kind == WildlifeKind.BABI_HUTAN && cryptoRng.nextInt(100) < 40) {
                                s.ailment = AilmentType.LUKA_BERDARAH
                                s.ailmentSeverity = 50f
                            }
                            s.thoughtText = "Buruan melawan & terlepas!"
                        }
                        s.decisionCooldown = 0f
                        s.currentAction = ActionType.IDLE
                    } else {
                        s.targetX = prey.x
                        s.targetY = prey.y
                    }
                } else {
                    s.decisionCooldown = 0f
                    s.currentAction = ActionType.IDLE
                }
            }
            ActionType.BERSOSIAL, ActionType.PANAS_BADAN, ActionType.BARTER -> {
                val fire = s.targetStructureId?.let { id -> structures.firstOrNull { it.id == id } }
                if (fire != null && fire.type == StructureType.UNGGUN_API && fire.fuel < 60f && s.removeItem(ItemType.RANTING, 1)) {
                    fire.fuel = (fire.fuel + 45f).coerceAtMost(100f)
                    s.thoughtText = "Menambah ranting kayu ke dalam unggun api."
                }
                for (other in settlers) {
                    if (other.id != s.id && hypot(other.x - s.x, other.y - s.y) < 5.5f) {
                        // 1. Cuba Barter barang keperluan/lebihan
                        socialGenetics.tryBarter(s, other, this)
                        // 2. Peniruan ilmu secara sosial (2x lebih pantas di Balai Persekutuan)
                        val learnChance = when (fire?.type) { StructureType.MENARA_ILMU -> 42; StructureType.BALAI_AGUNG, StructureType.ISTANA_DIRAJA -> 28; else -> 12 }
                        if (other.knownCrafts.isNotEmpty() && cryptoRng.nextInt(100) < learnChance) {
                            val learned = other.knownCrafts.firstOrNull { it !in s.knownCrafts }
                            if (learned != null) {
                                s.knownCrafts.add(learned)
                                s.adjustRespect(other.id, 6f)
                                s.addDiary("T$currentYear: Belajar cara buat ${learned.label} daripada ${other.displayName}.")
                            }
                        }
                        // 3. Simpan lebihan daging/buah ke Jelapang Besar atau Rak Salai
                        val storage = findNearestStructure(s.x, s.y, STORAGE_TYPES, 16f)
                        if (storage != null && s.countItem(ItemType.DAGING_MENTAH) > 1) {
                            s.removeItem(ItemType.DAGING_MENTAH, 1)
                            storage.storedFood += if (storage.type == StructureType.JELAPANG) 3 else 2
                            broadcastRespect(s.id, s.villageId, 3f)
                        } else if (storage != null && s.countItem(ItemType.BUAH) > 3) {
                            s.removeItem(ItemType.BUAH, 2)
                            storage.storedFood += if (storage.type == StructureType.JELAPANG) 3 else 2
                        }
                        break
                    }
                }
                s.morale = (s.morale + 1.5f * dt).coerceAtMost(100f)
            }
            else -> {
                if (s.decisionCooldown <= 0f) s.currentAction = ActionType.IDLE
            }
        }
    }

    private fun updateWildlife(dt: Float) {
        val wCount = wildlife.size
        if (wCount == 0) return
        if (wCount > wlXBuf.size) {
            val nc = max(wCount + 16, wlXBuf.size * 2)
            wlXBuf = FloatArray(nc)
            wlYBuf = FloatArray(nc)
            wlTxBuf = FloatArray(nc)
            wlTyBuf = FloatArray(nc)
            wlPredBuf = ByteArray(nc)
        }

        // Bina penimbal pertahanan sekali sahaja (diguna untuk AI pemangsa malam + Rust JNI + fallback)
        var dc = 0
        for (st in structures) {
            val r2 = when (st.type) {
                StructureType.PAGAR_KAYU -> 10.24f
                StructureType.MENARA_KAWAL -> 36.0f
                StructureType.KOTA_KUBU -> 144.0f
                else -> 0f
            }
            if (r2 > 0f) {
                if (dc >= defXBuf.size) {
                    val ndc = defXBuf.size * 2
                    defXBuf = defXBuf.copyOf(ndc)
                    defYBuf = defYBuf.copyOf(ndc)
                    defR2Buf = defR2Buf.copyOf(ndc)
                }
                defXBuf[dc] = st.x
                defYBuf[dc] = st.y
                defR2Buf[dc] = r2
                dc++
            }
        }

        val nightNow = isNight()
        for (w in wildlife) {
            w.aiTimer -= dt
            if (w.aiTimer <= 0f) {
                w.aiTimer = 2f + cryptoRng.nextFloat() * 4f
                if (w.kind.isPredator && w.health < 55f) {
                    var threat: Settler? = null
                    var bestD2 = Float.MAX_VALUE
                    for (s in settlers) {
                        val dx = s.x - w.x
                        val dy = s.y - w.y
                        val d2 = dx * dx + dy * dy
                        if (d2 < bestD2) {
                            bestD2 = d2
                            threat = s
                        }
                    }
                    if (threat != null) {
                        val dxF = w.x - threat.x
                        val dyF = w.y - threat.y
                        val dF = max(0.5f, hypot(dxF, dyF))
                        w.targetX = (w.x + (dxF / dF) * 20f).coerceIn(4f, gridSize - 5f)
                        w.targetY = (w.y + (dyF / dF) * 20f).coerceIn(4f, gridSize - 5f)
                    }
                } else if (w.kind.isPredator && nightNow) {
                    // Pemangsa takut unggun api (auraFlags bit 8), pagar pancang & menara kawalan (sifar alokasi)
                    var loneSettler: Settler? = null
                    val sCount = settlers.size
                    for (si in 0 until sCount) {
                        val s = settlers[si]
                        val sdx = s.x - w.x
                        val sdy = s.y - w.y
                        if (sdx * sdx + sdy * sdy >= 400f) continue
                        if (si < auraFlagsBuf.size && (auraFlagsBuf[si] and 8) != 0) continue
                        var protected = false
                        for (j in 0 until dc) {
                            val ddx = defXBuf[j] - s.x
                            val ddy = defYBuf[j] - s.y
                            val guardR2 = if (defR2Buf[j] >= 36f) 484f else 100f
                            if (ddx * ddx + ddy * ddy <= guardR2) {
                                protected = true
                                break
                            }
                        }
                        if (!protected) {
                            loneSettler = s
                            break
                        }
                    }
                    if (loneSettler != null) {
                        w.targetX = loneSettler.x
                        w.targetY = loneSettler.y
                    } else {
                        w.targetX = (w.x + (cryptoRng.nextFloat() - 0.5f) * 20f).coerceIn(4f, gridSize - 5f)
                        w.targetY = (w.y + (cryptoRng.nextFloat() - 0.5f) * 20f).coerceIn(4f, gridSize - 5f)
                    }
                } else {
                    var nearHuman: Settler? = null
                    if (!w.kind.isPredator) {
                        for (s in settlers) {
                            val dx = s.x - w.x
                            val dy = s.y - w.y
                            if (dx * dx + dy * dy < 49f) {
                                nearHuman = s
                                break
                            }
                        }
                    }
                    if (nearHuman != null) {
                        val dx = w.x - nearHuman.x
                        val dy = w.y - nearHuman.y
                        val d = max(0.5f, hypot(dx, dy))
                        w.targetX = (w.x + (dx / d) * 14f).coerceIn(4f, gridSize - 5f)
                        w.targetY = (w.y + (dy / d) * 14f).coerceIn(4f, gridSize - 5f)
                    } else {
                        w.targetX = (w.x + (cryptoRng.nextFloat() - 0.5f) * 16f).coerceIn(4f, gridSize - 5f)
                        w.targetY = (w.y + (cryptoRng.nextFloat() - 0.5f) * 16f).coerceIn(4f, gridSize - 5f)
                    }
                }
            }
        }

        // Gerakkan semua Haiwan Liar dalam 1 panggilan natif Rust + Spatial Grid pertahanan
        for (i in 0 until wCount) {
            val w = wildlife[i]
            wlXBuf[i] = w.x
            wlYBuf[i] = w.y
            wlTxBuf[i] = w.targetX
            wlTyBuf[i] = w.targetY
            wlPredBuf[i] = if (w.kind.isPredator) 1.toByte() else 0.toByte()
        }
        val usedRustWildlife = NativeSimBridge.stepWildlife(
            wCount, dt, gridSize,
            wlXBuf, wlYBuf, wlTxBuf, wlTyBuf, wlPredBuf,
            dc, defXBuf, defYBuf, defR2Buf
        )
        if (usedRustWildlife) {
            for (i in 0 until wCount) {
                val w = wildlife[i]
                w.x = wlXBuf[i]
                w.y = wlYBuf[i]
            }
        } else {
            for (w in wildlife) {
                val dx = w.targetX - w.x
                val dy = w.targetY - w.y
                val dist = hypot(dx, dy)
                val spd = if (w.kind.isPredator) 3.8f else 2.6f
                if (dist > 0.5f) {
                    val step = min(dist, spd * dt)
                    val nx = (w.x + (dx / dist) * step).coerceIn(2f, gridSize - 3f)
                    val ny = (w.y + (dy / dist) * step).coerceIn(2f, gridSize - 3f)
                    var blockedByFence = false
                    if (w.kind.isPredator) {
                        for (j in 0 until dc) {
                            val ddx = defXBuf[j] - nx
                            val ddy = defYBuf[j] - ny
                            if (ddx * ddx + ddy * ddy <= defR2Buf[j]) {
                                blockedByFence = true
                                break
                            }
                        }
                    }
                    if (terrain[ny.toInt() * gridSize + nx.toInt()] != 1.toByte() && !blockedByFence) {
                        w.x = nx
                        w.y = ny
                    }
                }
            }
        }

        if (nightNow) {
            for (w in wildlife) {
                if (!w.kind.isPredator) continue
                var victim: Settler? = null
                for (s in settlers) {
                    val dx = s.x - w.x
                    val dy = s.y - w.y
                    if (dx * dx + dy * dy < 2.56f) {
                        victim = s
                        break
                    }
                }
                if (victim != null) {
                    victim.health = (victim.health - 15f * dt).coerceAtLeast(0f)
                    if (victim.ailment == AilmentType.NONE) {
                        victim.ailment = AilmentType.LUKA_BERDARAH
                        victim.ailmentSeverity = 65f
                    }
                    victim.causeOfDeath = "serangan ${w.kind.label}"
                    for (ally in settlers) {
                        if (ally.isAlive && ally.id != victim.id && ally.ageYears >= config.adultAge &&
                            (victim.id in ally.childrenIds || ally.villageId == victim.villageId)
                        ) {
                            val adx = ally.x - victim.x
                            val ady = ally.y - victim.y
                            if (adx * adx + ady * ady <= 324f) {
                                ally.decisionCooldown = 0f
                            }
                        }
                    }
                }
            }
        }
    }

    private fun updateResources(dt: Float) {
        val regrowRate = if (currentSeason == Season.KEMARAU) 0.011f else 0.038f
        val iterator = resources.iterator()
        while (iterator.hasNext()) {
            val node = iterator.next()
            // Sumber makanan (Semak Buah) & kayu (Pokok Balak) mempunyai had tetap & hilang selepas habis
            if (node.type == ResourceType.POKOK_BALAK || node.type == ResourceType.SEMAK_BUAH) {
                if (node.amount <= 0) {
                    iterator.remove()
                }
                continue
            }
            if (node.amount < node.maxAmount) {
                node.regrowTimer += regrowRate * dt
                if (node.regrowTimer >= 1f) {
                    node.regrowTimer = 0f
                    node.amount++
                }
            }
        }
    }

    fun onCraftDiscovered(settler: Settler, law: CraftLaw) {
        playDiscoverySound()
        spawnFloatingIcon("💡", settler.x, settler.y)
        broadcastRespect(settler.id, settler.villageId, 7f)
        val key = "CRAFT_${law.output.name}"
        if (chronicle.firstDiscoveries.add(key)) {
            if (settler.title.isBlank()) {
                settler.title = when (law.output) {
                    ItemType.KAPAK_BATU -> "Pengukir Batu Pertama"
                    ItemType.PERIUK_TANAH -> "Bapa Pertukangan"
                    ItemType.CANGKUL -> "Perintis Tani"
                    ItemType.SENJATA_BESI -> "Panglima Besi"
                    ItemType.ALAT_GANGSA -> "Tuan Pandai Gangsa"
                    ItemType.PERAHU_KAYU -> "Nakhoda Pertama"
                    else -> "Perintis Cipta"
                }
            }
            val msg = "Penemuan Bersejarah! ${settler.displayName} ${law.discoveryNote}."
            settler.addDiary("T$currentYear: Mencipta ${law.output.label} pertama.")
            chronicle.recordHistoric(currentYear, currentDay, msg, settler.x, settler.y, 8)
        } else {
            logLive(currentYear, currentDay, "${settler.displayName} menghasilkan ${law.output.label}.", settler.x, settler.y, 4)
        }
    }

    fun spawnStructure(type: StructureType, x: Float, y: Float, builder: Settler) {
        val (placeX, placeY) = if (type == StructureType.JAMBATAN_KAYU) {
            x.coerceIn(3f, gridSize - 4f) to y.coerceIn(3f, gridSize - 4f)
        } else {
            findNearestDryBuildSpot(x, y)
        }
        val prevCompleteBridges = if (type == StructureType.JAMBATAN_KAYU) completedBridgeCrossings.size else 0
        val stNote = if (type == StructureType.MONUMEN_DINASTI) "Dinasti ${toRoman(max(1, dynastyNumber))} • ${dynastyName.ifBlank { builder.clanName }} (${formatWorldYear(currentYear)})" else ""
        structures.add(Structure(nextEntityId++, type, placeX, placeY, ownerId = builder.id, villageId = builder.villageId, inscription = stNote, clanName = builder.clanName))
        markStructuresDirty(fenceAffected = (type == StructureType.PAGAR_KAYU))
        if (type == StructureType.JAMBATAN_KAYU) {
            rebuildBridgeConnectivity()
        }
        playDiscoverySound()
        val floatEmoji = when (type) {
            StructureType.SEMAIAN_POKOK -> "🌱"
            StructureType.JAMBATAN_KAYU -> "🌉"
            StructureType.JETI_KAYU -> "⚓"
            StructureType.PONDOK_SINGGAH -> "🏕️"
            StructureType.RELAU_GANGSA -> "🔥"
            StructureType.ISTANA_DIRAJA -> "🏰"
            StructureType.KOTA_KUBU -> "🛡️"
            StructureType.MENARA_ILMU -> "📚"
            StructureType.MONUMEN_DINASTI -> "🏛️"
            else -> "💡"
        }
        spawnFloatingIcon(floatEmoji, placeX, placeY)
        broadcastRespect(builder.id, builder.villageId, 5f)
        val key = "STRUCT_${type.name}"
        if (chronicle.firstDiscoveries.add(key)) {
            if (builder.title.isBlank()) {
                builder.title = when (type) {
                    StructureType.UNGGUN_API -> "Si Pemula Api"
                    StructureType.SEMAIAN_POKOK -> "Penjaga Hutan"
                    StructureType.JAMBATAN_KAYU -> "Pembina Jambatan"
                    StructureType.RUMAH_BATU -> "Tukang Batu Ulung"
                    StructureType.RUMAH_AGAM -> "Arkitek Bangsawan"
                    StructureType.RUMAH_UBAT -> "Tabib Agung"
                    StructureType.PASAR_BARTER -> "Saudagar Perintis"
                    StructureType.MENARA_KAWAL -> "Benteng Sempadan"
                    StructureType.BALAI_AGUNG -> "Arkitek Persekutuan"
                    StructureType.JETI_KAYU -> "Pembina Pelabuhan"
                    StructureType.PONDOK_SINGGAH -> "Penjaga Laluan"
                    StructureType.RELAU_GANGSA -> "Tuan Pandai Gangsa"
                    StructureType.ISTANA_DIRAJA -> "Pembesar Diraja"
                    StructureType.KOTA_KUBU -> "Panglima Kubu"
                    StructureType.MENARA_ILMU -> "Mahaguru Empayar"
                    StructureType.MONUMEN_DINASTI -> "Pengukir Dinasti"
                    else -> ""
                }
            }
            val law = CraftRules.structureLaws.firstOrNull { it.output == type }
            val desc = law?.discoveryNote ?: "membina ${type.label}"
            builder.addDiary("T$currentYear: Membina ${type.label} pertama.")
            chronicle.recordHistoric(currentYear, currentDay, "${builder.displayName} $desc!", placeX, placeY, 9)
        } else if (type == StructureType.JAMBATAN_KAYU && completedBridgeCrossings.size > prevCompleteBridges) {
            if (builder.title.isBlank()) builder.title = "Pembina Jambatan"
            broadcastRespect(builder.id, builder.villageId, 10f)
            builder.addDiary("T$currentYear: Menyambungkan Jambatan Kayu sepenuhnya merentas sungai!")
            chronicle.recordHistoric(
                currentYear, currentDay,
                "🌉 Jambatan Kayu merentas sungai kini bersambung penuh hasil usaha ${builder.displayName}! Penduduk dapat menyeberang ke tebing seberang.",
                placeX, placeY, 9
            )
        } else if (type == StructureType.SEMAIAN_POKOK) {
            logLive(currentYear, currentDay, "🌱 ${builder.displayName} menanam anak pokok balak baharu.", placeX, placeY, 4)
        } else {
            logLive(currentYear, currentDay, "${builder.displayName} menyiapkan ${type.label}.", placeX, placeY, 5)
        }
    }

    fun upgradeStructure(target: Structure, newType: StructureType, builder: Settler) {
        val idx = structures.indexOfFirst { it.id == target.id }
        if (idx < 0) {
            spawnStructure(newType, target.x, target.y, builder)
            return
        }
        val oldLabel = target.type.label
        structures[idx] = target.copy(
            type = newType,
            durability = 100f,
            ownerId = builder.id
        )
        markStructuresDirty()
        playDiscoverySound()
        val emoji = if (newType == StructureType.RUMAH_AGAM) "🏰" else "🏡"
        spawnFloatingIcon(emoji, target.x, target.y)
        broadcastRespect(builder.id, builder.villageId, if (newType == StructureType.RUMAH_AGAM) 10f else 6f)
        builder.morale = (builder.morale + 10f).coerceAtMost(100f)

        val key = "STRUCT_${newType.name}"
        if (chronicle.firstDiscoveries.add(key)) {
            if (builder.title.isBlank()) {
                builder.title = when (newType) {
                    StructureType.RUMAH_AGAM -> "Arkitek Bangsawan"
                    StructureType.RUMAH_BATU -> "Tukang Batu Ulung"
                    else -> "Tukang Bina"
                }
            }
            val law = CraftRules.structureLaws.firstOrNull { it.output == newType }
            val desc = law?.discoveryNote ?: "menaik taraf $oldLabel menjadi ${newType.label}"
            builder.addDiary("T$currentYear: Menaik taraf $oldLabel menjadi ${newType.label} pertama.")
            chronicle.recordHistoric(currentYear, currentDay, "$emoji ${builder.displayName} $desc!", target.x, target.y, 9)
        } else {
            logLive(
                currentYear, currentDay,
                "$emoji ${builder.displayName} menaik taraf $oldLabel menjadi ${newType.label}.",
                target.x, target.y, if (newType == StructureType.RUMAH_AGAM) 7 else 5
            )
        }
    }

    fun findUpgradeableHouse(fromX: Float, fromY: Float, targetType: StructureType, maxDist: Float = 34f): Structure? {
        val eligibleFrom = when (targetType) {
            StructureType.PONDOK_KEKAL -> UPGRADE_TO_KEKAL
            StructureType.RUMAH_BATU -> UPGRADE_TO_BATU
            StructureType.RUMAH_AGAM -> UPGRADE_TO_AGAM
            else -> return null
        }
        val firstPreferred = eligibleFrom[0]
        val maxD2 = maxDist * maxDist
        var best: Structure? = null
        var bestScore = Float.MAX_VALUE
        for (st in structures) {
            if (st.type !in eligibleFrom) continue
            val dx = st.x - fromX
            val dy = st.y - fromY
            val d2 = dx * dx + dy * dy
            if (d2 > maxD2) continue
            if (!canReach(fromX, fromY, st.x, st.y)) continue
            val tierBias = if (st.type == firstPreferred) 0f else 18f
            val score = tierBias + hypot(dx, dy)
            if (score < bestScore) {
                bestScore = score
                best = st
            }
        }
        return best
    }

    fun countAllHousesNear(x: Float, y: Float, radius: Float): Int {
        val r2 = radius * radius
        var c = 0
        for (st in structures) {
            if (st.type !in HOUSE_TYPES) continue
            val dx = st.x - x
            val dy = st.y - y
            if (dx * dx + dy * dy <= r2) c++
        }
        return c
    }

    fun countStructuresInVillage(villageId: Int, type: StructureType): Int {
        ensureStructCache()
        return villageStructCounts[villageId]?.get(type.ordinal) ?: 0
    }

    fun countAllHousesInVillage(villageId: Int): Int {
        ensureStructCache()
        return villageHouseCounts[villageId] ?: 0
    }

    /**
     * Perancangan Zon Kampung berasaskan IQ & Tahap Tamadun:
     * - Semua zon mengembang MENJAUHI sungai (ke daratan kering) — tidak sesekali menembak ke dalam air.
     * - Zon Teras (Unggun, Balai, Pasar, Perigi) di pusat kampung.
     * - Zon Perumahan berderet kemas di kawasan kediaman (Baris 1 & 2).
     * - Zon Kemudahan & Kebun di sayap Barat & Timur pada sebelah darat yang sama.
     * - Spiral carian anti-tindih memastikan TIADA bangunan bertindih atas satu sama lain.
     */
    fun findOrganizedBuildSpot(
        type: StructureType,
        villageId: Int,
        builderIq: Int,
        fallbackX: Float,
        fallbackY: Float,
        occupiedList: List<Structure> = structures
    ): Pair<Float, Float> {
        val v = villages.firstOrNull { it.id == villageId } ?: return findNearestDryBuildSpot(fallbackX, fallbackY)
        val cx = v.centerX
        val cy = v.centerY
        val villageSide = getRiverSide(cx, cy)
        val n = gridSize
        // Arah menjauhi sungai (-1 = ke Utara jika kampung di Utara sungai, +1 = ke Selatan jika di Selatan sungai)
        val dirAway = if (villageSide < 0) -1f else 1f

        fun isValidPlot(px: Float, py: Float, minSpacing: Float): Boolean {
            if (px < 4f || px > n - 5f || py < 4f || py > n - 5f) return false
            if (isWater(px, py)) return false
            val gx = px.toInt().coerceIn(1, n - 2)
            val gy = py.toInt().coerceIn(1, n - 2)
            val touchesWater = terrain[(gy - 1) * n + gx] == 1.toByte() ||
                terrain[(gy + 1) * n + gx] == 1.toByte() ||
                terrain[gy * n + (gx - 1)] == 1.toByte() ||
                terrain[gy * n + (gx + 1)] == 1.toByte()
            if (touchesWater) return false
            val side = getRiverSide(px, py)
            if (villageSide != 0 && side != 0 && side != villageSide) return false
            val minSpacing2 = minSpacing * minSpacing
            for (st in occupiedList) {
                if (st.type == StructureType.BATU_NISAN) continue
                val dx = st.x - px
                val dy = st.y - py
                if (dx * dx + dy * dy < minSpacing2) return false
            }
            return true
        }

        // 1. Zon Hutan Semula (Luar Pagar Kampung, radius 15..25 di sebelah darat yang sama)
        if (type == StructureType.SEMAIAN_POKOK) {
            for (attempt in 0..14) {
                val ang = cryptoRng.nextFloat() * 6.283f
                val dist = 15.5f + cryptoRng.nextFloat() * 10f
                val px = (cx + cos(ang.toDouble()).toFloat() * dist).coerceIn(5f, n - 6f)
                val py = (cy + sin(ang.toDouble()).toFloat() * dist).coerceIn(5f, n - 6f)
                if (isValidPlot(px, py, 2.4f)) return px to py
            }
        }

        // 2. Zon Perumahan Terancang (Berderet kemas menjauhi sungai dengan lorong kampung)
        val isHouse = type in listOf(StructureType.PONDOK_DAUN, StructureType.PONDOK_KEKAL, StructureType.RUMAH_BATU, StructureType.RUMAH_AGAM)
        if (isHouse) {
            val isOrganized = builderIq >= 48 || civStage.stageNumber >= CivStage.KAMPUNG.stageNumber
            if (isOrganized) {
                val residentialPlots = listOf(
                    // Baris 1 (kawasan utama kediaman)
                    -6.4f to (dirAway * 3.8f),
                    -3.2f to (dirAway * 3.8f),
                    0.0f to (dirAway * 3.8f),
                    3.2f to (dirAway * 3.8f),
                    6.4f to (dirAway * 3.8f),
                    // Baris 2 (seberang lorong kampung)
                    -6.4f to (dirAway * 7.4f),
                    -3.2f to (dirAway * 7.4f),
                    0.0f to (dirAway * 7.4f),
                    3.2f to (dirAway * 7.4f),
                    6.4f to (dirAway * 7.4f),
                    // Baris 3 (tambahan dalam pagar)
                    -4.8f to (dirAway * 10.4f),
                    -1.6f to (dirAway * 10.4f),
                    1.6f to (dirAway * 10.4f),
                    4.8f to (dirAway * 10.4f)
                )
                for ((ox, oy) in residentialPlots) {
                    val px = cx + ox
                    val py = cy + oy
                    if (isValidPlot(px, py, 2.55f)) return px to py
                }
            } else {
                for (attempt in 0..24) {
                    val ang = cryptoRng.nextFloat() * 6.283f
                    val dist = 3.5f + cryptoRng.nextFloat() * 5.8f
                    val px = cx + cos(ang.toDouble()).toFloat() * dist
                    val py = cy + sin(ang.toDouble()).toFloat() * dist
                    if (isValidPlot(px, py, 2.55f)) return px to py
                }
            }
        }

        // 3. Zon Teras Kampung (Pusat: Unggun, Balai, Pasar, Perigi)
        val isCore = type in listOf(StructureType.UNGGUN_API, StructureType.BALAI_AGUNG, StructureType.PASAR_BARTER, StructureType.PERIGI)
        if (isCore) {
            val coreSlots = listOf(
                0f to (dirAway * 0.4f),
                3.2f to (dirAway * 0.6f),
                -3.2f to (dirAway * 0.6f),
                0f to (dirAway * 2.6f),
                6.2f to (dirAway * 0.8f),
                -6.2f to (dirAway * 0.8f)
            )
            for ((ox, oy) in coreSlots) {
                val px = cx + ox
                val py = cy + oy
                if (isValidPlot(px, py, 2.5f)) return px to py
            }
        }

        // 4. Zon Kemudahan & Pertanian (Sayap Barat & Timur di daratan kering — sentiasa menjauhi sungai!)
        val utilitySlots = listOf(
            // Sayap Barat (Kebun & Bengkel)
            -9.6f to (dirAway * 2.2f),
            -9.6f to (dirAway * 5.4f),
            -9.6f to (dirAway * 8.6f),
            -6.4f to (dirAway * 1.0f),
            // Sayap Timur (Stor, Jelapang & Klinik)
            9.6f to (dirAway * 2.2f),
            9.6f to (dirAway * 5.4f),
            9.6f to (dirAway * 8.6f),
            6.4f to (dirAway * 1.0f),
            // Barisan belakang dalam pagar
            -8.2f to (dirAway * 10.6f),
            8.2f to (dirAway * 10.6f),
            -3.0f to (dirAway * 1.2f),
            3.0f to (dirAway * 1.2f)
        )
        for ((ox, oy) in utilitySlots) {
            val px = cx + ox
            val py = cy + oy
            if (isValidPlot(px, py, 2.45f)) return px to py
        }

        // 5. Sandaran Spiral Anti-Tindih (Cari petak darat kosong berjarak >= 2.4 petak supaya TIADA bangunan bertindih!)
        for (radiusStep in 3..12) {
            val r = radiusStep.toFloat() * 1.35f
            val points = max(8, radiusStep * 4)
            for (k in 0 until points) {
                val ang = (2.0 * PI * k) / points
                val px = (cx + cos(ang).toFloat() * r).coerceIn(4f, n - 5f)
                val py = (cy + sin(ang).toFloat() * r).coerceIn(4f, n - 5f)
                if (isValidPlot(px, py, 2.4f)) return px to py
            }
        }
        return findNearestDryBuildSpot(cx, cy + dirAway * 5f)
    }

    /**
     * Untuk save lama:
     * 1) Pangkas binaan berlebihan hasil sistem lama (kekalkan yang terbaik & pindahkan stok makanan stor supaya tidak hilang).
     * 2) Urai binaan yang bertindih di pusat kampung, tersesat jauh, atau berada di seberang sungai ke lot zon kampung yang bersih.
     */
    private fun reorganizeStrayBuildings() {
        val avgIq = if (settlers.isEmpty()) 55 else settlers.map { it.iq }.average().toInt()
        val houseTypes = setOf(StructureType.PONDOK_DAUN, StructureType.PONDOK_KEKAL, StructureType.RUMAH_BATU, StructureType.RUMAH_AGAM)
        val staticTypes = setOf(StructureType.JAMBATAN_KAYU, StructureType.PAGAR_KAYU, StructureType.BATU_NISAN, StructureType.SEMAIAN_POKOK, StructureType.JETI_KAYU, StructureType.PONDOK_SINGGAH)

        // Fasa 1: Pangkas binaan berlebihan per kampung daripada save lama (selamatkan stok makanan!)
        val keptAll = mutableListOf<Structure>()
        val villageIds = structures.map { it.villageId }.distinct()

        for (vid in villageIds) {
            val vStructs = structures.filter { it.villageId == vid }
            // Kekalkan jambatan, pagar, pusara & semaian (had 10 semaian)
            keptAll.addAll(vStructs.filter { it.type in setOf(StructureType.JAMBATAN_KAYU, StructureType.PAGAR_KAYU, StructureType.BATU_NISAN, StructureType.JETI_KAYU, StructureType.PONDOK_SINGGAH) })
            keptAll.addAll(vStructs.filter { it.type == StructureType.SEMAIAN_POKOK }.take(10))

            // Kekalkan sehingga 10 rumah terbaik per kampung (utamakan taraf paling tinggi)
            val housesSorted = vStructs
                .filter { it.type in houseTypes }
                .sortedByDescending {
                    when (it.type) {
                        StructureType.RUMAH_AGAM -> 4
                        StructureType.RUMAH_BATU -> 3
                        StructureType.PONDOK_KEKAL -> 2
                        else -> 1
                    }
                }
            keptAll.addAll(housesSorted.take(10))

            // Kumpul semua stok makanan dari stor sebelum pangkas stor berlebihan
            val extraFoodPool = vStructs.filter { it.type == StructureType.RAK_SALAI || it.type == StructureType.JELAPANG }
            val keptJelapang = extraFoodPool.filter { it.type == StructureType.JELAPANG }.sortedByDescending { it.storedFood }.take(1)
            val keptRak = extraFoodPool.filter { it.type == StructureType.RAK_SALAI }.sortedByDescending { it.storedFood }.take(2)
            val keptStores = keptJelapang + keptRak
            val prunedFood = extraFoodPool.filter { it !in keptStores }.sumOf { it.storedFood }
            if (prunedFood > 0 && keptStores.isNotEmpty()) {
                keptStores.first().storedFood += prunedFood
            }
            keptAll.addAll(keptStores)

            // Hadkan binaan fungsi lain mengikut had per kampung
            val perTypeCaps = mapOf(
                StructureType.UNGGUN_API to 1,
                StructureType.PERIGI to 1,
                StructureType.BENGKEL_TUKANG to 1,
                StructureType.RUMAH_UBAT to 1,
                StructureType.PASAR_BARTER to 1,
                StructureType.BALAI_AGUNG to 1,
                StructureType.MENARA_KAWAL to 2,
                StructureType.PETAK_TANAMAN to 4,
                StructureType.RELAU_GANGSA to 1,
                StructureType.ISTANA_DIRAJA to 1,
                StructureType.KOTA_KUBU to 2,
                StructureType.MENARA_ILMU to 1,
                StructureType.MONUMEN_DINASTI to 3
            )
            for ((t, cap) in perTypeCaps) {
                val list = vStructs.filter { it.type == t }
                    .sortedByDescending { if (t == StructureType.UNGGUN_API) it.fuel else if (t == StructureType.PETAK_TANAMAN) it.cropProgress else it.durability }
                keptAll.addAll(list.take(cap))
            }
        }

        // Fasa 2: Urai mana-mana bangunan yang bertindih, terlalu jauh, atau di seberang sungai ke lot terancang
        val placed = mutableListOf<Structure>()
        // Masukkan jambatan, pagar, pusara & semaian dahulu
        placed.addAll(keptAll.filter { it.type in staticTypes })

        val toPlace = keptAll.filter { it.type !in staticTypes }
        for (st in toPlace) {
            val v = villages.firstOrNull { it.id == st.villageId } ?: villages.firstOrNull()
            if (v == null) {
                placed.add(st)
                continue
            }
            val villageSide = getRiverSide(v.centerX, v.centerY)
            val stSide = getRiverSide(st.x, st.y)
            val wrongSide = villageSide != 0 && stSide != 0 && stSide != villageSide
            val dCenter = hypot(st.x - v.centerX, st.y - v.centerY)
            val maxAllowed = if (st.type in houseTypes) 11.5f else 12.5f
            val overlapsExisting = placed.any { o ->
                o.type != StructureType.BATU_NISAN && hypot(o.x - st.x, o.y - st.y) < 2.25f
            }

            if (wrongSide || dCenter > maxAllowed || overlapsExisting) {
                val (nx, ny) = findOrganizedBuildSpot(st.type, v.id, max(avgIq, 55), v.centerX, v.centerY, occupiedList = placed)
                placed.add(st.copy(x = nx, y = ny))
            } else {
                placed.add(st)
            }
        }

        structures.clear()
        structures.addAll(placed)
    }

    // --- SISTEM PAGAR PERIMETER KAMPUNG (SEGI EMPAT & OKTAGON + 2 PINTU GERBANG) ---
    fun generateVillageFenceSlots(v: VillageInfo): List<Pair<Float, Float>> {
        val n = gridSize
        val cx = v.centerX
        val cy = v.centerY
        val villageSide = getRiverSide(cx, cy)
        val rawPts = mutableListOf<Pair<Float, Float>>()

        if (v.id % 2 == 1) {
            // Bentuk 1: Kubu Segi Empat Berkubu di sekeliling kampung (2 pintu gerbang di Timur & Barat)
            val hw = 14.0f
            val hh = 12.5f
            val step = 1.9f
            var x = cx - hw
            while (x <= cx + hw + 0.1f) {
                rawPts.add(x to (cy - hh))
                rawPts.add(x to (cy + hh))
                x += step
            }
            var y = cy - hh + step
            while (y <= cy + hh - step + 0.1f) {
                // Ruang pintu gerbang Timur & Barat (lebar ~3.4 petak)
                if (abs(y - cy) > 1.75f) {
                    rawPts.add((cx - hw) to y)
                    rawPts.add((cx + hw) to y)
                }
                y += step
            }
        } else {
            // Bentuk 2: Kubu Oktagon / Bulatan (2 pintu gerbang di Utara/Selatan atau Timur/Barat)
            val radius = 13.5f
            val totalSlots = 40
            for (i in 0 until totalSlots) {
                val angle = (2.0 * PI * i) / totalSlots
                val px = cx + cos(angle).toFloat() * radius
                val py = cy + sin(angle).toFloat() * radius
                // Tinggalkan 2 pintu gerbang bertentangan (Timur & Barat)
                if (abs(py - cy) <= 1.75f) continue
                rawPts.add(px to py)
            }
        }

        // Tapis keluar titik di luar peta, dalam air, terlalu dekat gigi sungai, atau di seberang sungai
        return rawPts.filter { (px, py) ->
            if (px < 4f || px > n - 5f || py < 4f || py > n - 5f) return@filter false
            if (isWater(px, py)) return@filter false
            val gx = px.toInt().coerceIn(1, n - 2)
            val gy = py.toInt().coerceIn(1, n - 2)
            val touchesWater = terrain[(gy - 1) * n + gx] == 1.toByte() ||
                terrain[(gy + 1) * n + gx] == 1.toByte() ||
                terrain[gy * n + (gx - 1)] == 1.toByte() ||
                terrain[gy * n + (gx + 1)] == 1.toByte()
            if (touchesWater) return@filter false
            val side = getRiverSide(px, py)
            villageSide == 0 || side == 0 || side == villageSide
        }
    }

    fun findNextPerimeterFenceSpot(fromX: Float, fromY: Float, villageId: Int): Pair<Float, Float>? {
        val v = villages.firstOrNull { it.id == villageId } ?: villages.firstOrNull() ?: return null
        val slots = perimeterFenceSlotCache.getOrPut(v.id) { generateVillageFenceSlots(v) }
        if (slots.isEmpty()) return null
        var bestSlot: Pair<Float, Float>? = null
        var bestD2 = Float.MAX_VALUE
        for (slot in slots) {
            val sx = slot.first
            val sy = slot.second
            var occupied = false
            for (st in structures) {
                if (st.type != StructureType.PAGAR_KAYU) continue
                val fdx = st.x - sx
                val fdy = st.y - sy
                if (fdx * fdx + fdy * fdy < 1.8225f) {
                    occupied = true
                    break
                }
            }
            if (!occupied) {
                val dx = sx - fromX
                val dy = sy - fromY
                val d2 = dx * dx + dy * dy
                if (d2 < bestD2) {
                    bestD2 = d2
                    bestSlot = slot
                }
            }
        }
        return bestSlot
    }

    fun needsPerimeterFenceNear(fromX: Float, fromY: Float, villageId: Int): Boolean {
        ensureStructCache()
        villageFenceOpenCache[villageId]?.let { return it }
        val open = findNextPerimeterFenceSpot(fromX, fromY, villageId) != null
        villageFenceOpenCache[villageId] = open
        return open
    }

    private fun reorganizeScatteredFences() {
        val nonFences = structures.filter { it.type != StructureType.PAGAR_KAYU }.toMutableList()
        val oldFences = structures.filter { it.type == StructureType.PAGAR_KAYU }
        if (oldFences.isEmpty()) return

        val rebuiltFences = mutableListOf<Structure>()
        for (v in villages) {
            val vFences = oldFences.filter { it.villageId == v.id }
            if (vFences.isEmpty()) continue
            val slots = generateVillageFenceSlots(v)
            if (slots.isEmpty()) continue
            val usedSlotIdx = hashSetOf<Int>()

            // Kekalkan pagar yang sudah berada tepat di garisan perimeter
            val stray = mutableListOf<Structure>()
            for (f in vFences) {
                val matchIdx = slots.indexOfFirst { (sx, sy) -> hypot(f.x - sx, f.y - sy) < 1.35f }
                if (matchIdx >= 0 && usedSlotIdx.add(matchIdx)) {
                    rebuiltFences.add(f.copy(x = slots[matchIdx].first, y = slots[matchIdx].second))
                } else {
                    stray.add(f)
                }
            }
            // Susun semula pagar lama yang bertompok ke slot perimeter kosong
            var slotPtr = 0
            for (f in stray) {
                while (slotPtr < slots.size && slotPtr in usedSlotIdx) slotPtr++
                if (slotPtr >= slots.size) break
                usedSlotIdx.add(slotPtr)
                rebuiltFences.add(f.copy(x = slots[slotPtr].first, y = slots[slotPtr].second))
                slotPtr++
            }
        }
        structures.clear()
        structures.addAll(nonFences)
        structures.addAll(rebuiltFences)
    }

    // --- SISTEM NPC WARGA KAMPUNG ULTRA-RINGAN (DATA-ORIENTED / ZERO-GC) ---
    fun countNpcsInVillage(villageId: Int): Int {
        var c = 0
        for (i in 0 until npcCount) {
            if (npcVillageId[i] == villageId) c++
        }
        return c
    }

    private fun refreshVillagePoiCaches() {
        cachedVillageHubs.clear()
        cachedVillageFarms.clear()
        cachedVillageStorages.clear()
        cachedVillageDamaged.clear()
        for (st in structures) {
            val vid = st.villageId
            when (st.type) {
                StructureType.PASAR_BARTER, StructureType.BALAI_AGUNG, StructureType.ISTANA_DIRAJA,
                StructureType.MENARA_ILMU, StructureType.UNGGUN_API, StructureType.BENGKEL_TUKANG,
                StructureType.RELAU_GANGSA -> {
                    cachedVillageHubs.getOrPut(vid) { ArrayList() }.let { (it as MutableList).add(st) }
                }
                StructureType.PETAK_TANAMAN -> {
                    cachedVillageFarms.getOrPut(vid) { ArrayList() }.let { (it as MutableList).add(st) }
                }
                StructureType.JELAPANG, StructureType.RAK_SALAI -> {
                    cachedVillageStorages.getOrPut(vid) { ArrayList() }.let { (it as MutableList).add(st) }
                }
                StructureType.PONDOK_DAUN, StructureType.PONDOK_KEKAL, StructureType.RUMAH_BATU,
                StructureType.RUMAH_AGAM, StructureType.PAGAR_KAYU -> {
                    if (st.durability < 96f) {
                        cachedVillageDamaged.getOrPut(vid) { ArrayList() }.let { (it as MutableList).add(st) }
                    }
                }
                else -> {}
            }
        }
    }

    fun syncAmbientNpcs() {
        refreshVillagePoiCaches()
        val maxCap = MAX_AMBIENT_NPCS

        val desiredPerVillage = linkedMapOf<Int, Int>()
        val homesPerVillage = hashMapOf<Int, MutableList<Structure>>()
        val villageBonusMap = hashMapOf<Int, Int>()
        val villageHasFireSet = hashSetOf<Int>()

        for (st in structures) {
            val vid = st.villageId
            when (st.type) {
                StructureType.PONDOK_DAUN, StructureType.PONDOK_KEKAL,
                StructureType.RUMAH_BATU, StructureType.RUMAH_AGAM -> {
                    homesPerVillage.getOrPut(vid) { ArrayList() }.add(st)
                }
                StructureType.BALAI_AGUNG -> {
                    villageBonusMap[vid] = (villageBonusMap[vid] ?: 0) + 12
                }
                StructureType.ISTANA_DIRAJA -> {
                    villageBonusMap[vid] = (villageBonusMap[vid] ?: 0) + 24
                }
                StructureType.UNGGUN_API -> {
                    villageHasFireSet.add(vid)
                }
                else -> {}
            }
        }

        val eraMult = when (civStage) {
            CivStage.NOMAD, CivStage.KAMPUNG -> 1.0f
            CivStage.TUKANG -> 1.5f
            CivStage.PEKAN -> 2.2f
            CivStage.PERSEKUTUAN -> 3.2f
            CivStage.ZAMAN_GANGSA -> 4.5f
            CivStage.KERAJAAN_BERDAULAT -> 6.5f
            CivStage.ZAMAN_BESI -> 8.5f
            CivStage.EMPAYAR_NUSANTARA -> 11.5f
            CivStage.ERA_DINASTI -> 14.0f + (dynastyNumber.coerceIn(1, 10) * 1.5f)
        }

        var totalDesired = 0
        for (v in villages) {
            val houses = homesPerVillage[v.id].orEmpty()
            var rawTarget = villageBonusMap[v.id] ?: 0
            for (h in houses) {
                rawTarget += when (h.type) {
                    StructureType.PONDOK_DAUN -> 2
                    StructureType.PONDOK_KEKAL -> 3
                    StructureType.RUMAH_BATU -> 5
                    StructureType.RUMAH_AGAM -> 8
                    else -> 0
                }
            }
            var target = (rawTarget * eraMult).toInt()
            if (target == 0 && v.id in villageHasFireSet) {
                target = 2
            }
            desiredPerVillage[v.id] = target
            totalDesired += target
        }

        val scale = if (totalDesired > maxCap && totalDesired > 0) maxCap.toFloat() / totalDesired.toFloat() else 1f

        // 1. Kemas kini / buang NPC bagi kampung yang tiada lagi atau terlebih bilangan
        var writeIdx = 0
        val currentCounts = hashMapOf<Int, Int>()
        for (i in 0 until npcCount) {
            val vid = npcVillageId[i]
            val limit = ((desiredPerVillage[vid] ?: 0) * scale).toInt()
            val cur = currentCounts[vid] ?: 0
            if (cur < limit) {
                if (writeIdx != i) {
                    npcX[writeIdx] = npcX[i]
                    npcY[writeIdx] = npcY[i]
                    npcTx[writeIdx] = npcTx[i]
                    npcTy[writeIdx] = npcTy[i]
                    npcHomeX[writeIdx] = npcHomeX[i]
                    npcHomeY[writeIdx] = npcHomeY[i]
                    npcVillageId[writeIdx] = npcVillageId[i]
                    npcState[writeIdx] = npcState[i]
                    npcTimer[writeIdx] = npcTimer[i]
                    npcPhase[writeIdx] = npcPhase[i]
                    npcColorIdx[writeIdx] = npcColorIdx[i]
                    npcRole[writeIdx] = npcRole[i]
                }
                currentCounts[vid] = cur + 1
                writeIdx++
            }
        }
        npcCount = writeIdx

        // 2. Tambah NPC baharu mengikut pertambahan rumah di setiap kampung
        for ((vid, rawTarget) in desiredPerVillage) {
            val target = (rawTarget * scale).toInt()
            var cur = currentCounts[vid] ?: 0
            val v = villages.firstOrNull { it.id == vid } ?: continue
            val houses = homesPerVillage[vid].orEmpty()
            while (cur < target && npcCount < maxCap) {
                val idx = npcCount
                val home = if (houses.isNotEmpty()) houses[cur % houses.size] else null
                val hx = home?.x ?: v.centerX
                val hy = home?.y ?: v.centerY
                val (sx, sy) = findNearestDryBuildSpot(
                    (hx + (cryptoRng.nextFloat() - 0.5f) * 3.2f).coerceIn(4f, gridSize - 5f),
                    (hy + (cryptoRng.nextFloat() - 0.5f) * 3.2f).coerceIn(4f, gridSize - 5f),
                    maxRadius = 8
                )
                npcX[idx] = sx
                npcY[idx] = sy
                npcTx[idx] = sx
                npcTy[idx] = sy
                npcHomeX[idx] = hx
                npcHomeY[idx] = hy
                npcVillageId[idx] = vid
                npcState[idx] = if (isNight()) 1.toByte() else 0.toByte()
                npcTimer[idx] = 1f + cryptoRng.nextFloat() * 4f
                npcPhase[idx] = cryptoRng.nextFloat() * 6.28f
                npcColorIdx[idx] = cryptoRng.nextInt(8).toByte()
                npcRole[idx] = (idx % 3).toByte()
                npcCount++
                cur++
            }
        }
    }

    private fun updateAmbientNpcs(dt: Float) {
        if (isOfflineHeadless || npcCount <= 0) return

        val night = isNight()
        val hasThreat = wildfires.isNotEmpty() || (night && wildlife.any { it.kind.isPredator })
        val aiBudget = if (autoThrottled) 14 else 32

        // 1. Time-sliced AI (hanya 10-22 NPC fikir setiap tick -> hampir 0% CPU)
        val thinkCount = min(aiBudget, npcCount)
        for (k in 0 until thinkCount) {
            if (npcAiCursor >= npcCount) npcAiCursor = 0
            val i = npcAiCursor++
            if (npcTimer[i] > 0f) continue

            val vid = npcVillageId[i]
            // Waktu malam -> pulang masuk rumah & tidur (tidak dilukis, jimat GPU & bateri)
            if (night) {
                val dHome = abs(npcHomeX[i] - npcX[i]) + abs(npcHomeY[i] - npcY[i])
                if (dHome <= 1.8f) {
                    npcState[i] = 1.toByte()
                    npcTimer[i] = 4f
                } else {
                    npcState[i] = 0.toByte()
                    npcTx[i] = npcHomeX[i]
                    npcTy[i] = npcHomeY[i]
                    npcTimer[i] = 3f
                }
                continue
            }

            // Siang hari -> bangun & aktif semula
            if (npcState[i] == 1.toByte()) {
                npcState[i] = 0.toByte()
            }

            // Semak bahaya api/pemangsa jika ada sahaja
            if (hasThreat) {
                val fire = wildfires.firstOrNull { abs(it.x - npcX[i]) < 7f && abs(it.y - npcY[i]) < 7f }
                if (fire != null) {
                    val awayX = (npcX[i] + (npcX[i] - fire.x) * 1.8f).coerceIn(4f, gridSize - 5f)
                    val awayY = (npcY[i] + (npcY[i] - fire.y) * 1.8f).coerceIn(4f, gridSize - 5f)
                    if (!isWater(awayX, awayY)) {
                        npcTx[i] = awayX
                        npcTy[i] = awayY
                        npcState[i] = 3.toByte()
                        npcTimer[i] = 3f
                        continue
                    }
                }
            }

            // Pilih destinasi kampung ikut peranan (Mod B: Ambient + Bantu Ekonomi Ringan)
            val roll = cryptoRng.nextInt(100)
            val farms = cachedVillageFarms[vid].orEmpty()
            val storages = cachedVillageStorages[vid].orEmpty()
            val damaged = cachedVillageDamaged[vid].orEmpty()
            val hubs = cachedVillageHubs[vid].orEmpty()

            var chosenStruct: Structure? = null
            var isHelping = false
            when {
                npcRole[i] == 2.toByte() && damaged.isNotEmpty() && roll < 45 -> {
                    chosenStruct = damaged[cryptoRng.nextInt(damaged.size)]
                    isHelping = true
                }
                npcRole[i] == 1.toByte() && farms.isNotEmpty() && roll < 45 -> {
                    chosenStruct = farms[cryptoRng.nextInt(farms.size)]
                    isHelping = true
                }
                storages.isNotEmpty() && roll in 45..62 -> {
                    chosenStruct = storages[cryptoRng.nextInt(storages.size)]
                    isHelping = true
                }
                hubs.isNotEmpty() && roll < 82 -> {
                    chosenStruct = hubs[cryptoRng.nextInt(hubs.size)]
                }
            }

            if (chosenStruct != null && canReach(npcX[i], npcY[i], chosenStruct.x, chosenStruct.y)) {
                val tx = (chosenStruct.x + (cryptoRng.nextFloat() - 0.5f) * 2.4f).coerceIn(4f, gridSize - 5f)
                val ty = (chosenStruct.y + (cryptoRng.nextFloat() - 0.5f) * 2.4f).coerceIn(4f, gridSize - 5f)
                if (!isWater(tx, ty)) {
                    npcTx[i] = tx
                    npcTy[i] = ty
                    npcState[i] = if (isHelping) 2.toByte() else 0.toByte()
                    npcTimer[i] = 4f + cryptoRng.nextFloat() * 5f
                    continue
                }
            }

            // Jalan santai sekitar kampung dalam sempadan kering
            val v = villages.firstOrNull { it.id == vid }
            val anchorX = v?.centerX ?: npcHomeX[i]
            val anchorY = v?.centerY ?: npcHomeY[i]
            val wx = (anchorX + (cryptoRng.nextFloat() - 0.5f) * 18f).coerceIn(4f, gridSize - 5f)
            val wy = (anchorY + (cryptoRng.nextFloat() - 0.5f) * 18f).coerceIn(4f, gridSize - 5f)
            if (!isWater(wx, wy) && canReach(npcX[i], npcY[i], wx, wy)) {
                npcTx[i] = wx
                npcTy[i] = wy
            } else {
                npcTx[i] = npcHomeX[i]
                npcTy[i] = npcHomeY[i]
            }
            npcState[i] = 0.toByte()
            npcTimer[i] = 3.5f + cryptoRng.nextFloat() * 5.5f
        }

        // 2. Pergerakan & Fizik NPC melalui teras natif Rust (fallback automatik ke Kotlin jika .so tiada)
        val rustHelpedCount = NativeSimBridge.stepAmbientNpcs(
            npcCount, dt, gridSize, night,
            cachedBridgeCount, bridgeXBuf, bridgeYBuf,
            npcX, npcY, npcTx, npcTy, npcHomeX, npcHomeY,
            npcState, npcTimer, npcPhase, npcHelpedIdxBuf
        )
        if (rustHelpedCount >= 0) {
            for (h in 0 until rustHelpedCount) {
                applyAmbientNpcHelp(npcHelpedIdxBuf[h])
            }
        } else {
            val stepMove = 2.6f * dt
            val fleeMove = 4.4f * dt
            for (i in 0 until npcCount) {
                if (npcTimer[i] > 0f) npcTimer[i] -= dt
                if (npcState[i] == 1.toByte()) continue

                val dx = npcTx[i] - npcX[i]
                val dy = npcTy[i] - npcY[i]
                val distApprox = abs(dx) + abs(dy)
                if (distApprox > 0.7f) {
                    val spd = if (npcState[i] == 3.toByte()) fleeMove else stepMove
                    val inv = min(1f, spd / distApprox)
                    val nx = (npcX[i] + dx * inv).coerceIn(3f, gridSize - 4f)
                    val ny = (npcY[i] + dy * inv).coerceIn(3f, gridSize - 4f)
                    if (!isWater(nx, ny) || isOnCompletedBridge(nx, ny)) {
                        npcX[i] = nx
                        npcY[i] = ny
                        npcPhase[i] += dt * 6.5f
                    } else {
                        npcTx[i] = npcHomeX[i]
                        npcTy[i] = npcHomeY[i]
                    }
                } else if (night) {
                    val dHome = abs(npcHomeX[i] - npcX[i]) + abs(npcHomeY[i] - npcY[i])
                    if (dHome <= 2.2f) {
                        npcState[i] = 1.toByte()
                        npcTimer[i] = 5f
                    }
                } else if (npcState[i] == 2.toByte()) {
                    npcState[i] = 0.toByte()
                    applyAmbientNpcHelp(i)
                }
            }
        }
    }

    private fun applyAmbientNpcHelp(i: Int) {
        val vid = npcVillageId[i]
        val nx = npcX[i]
        val ny = npcY[i]
        // 1) Bantu suburkan kebun
        val nearFarm = cachedVillageFarms[vid]?.firstOrNull { abs(it.x - nx) < 3f && abs(it.y - ny) < 3f }
        if (nearFarm != null && nearFarm.cropProgress < 100f) {
            nearFarm.cropProgress = (nearFarm.cropProgress + 2.5f).coerceAtMost(100f)
        }
        // 2) Bantu tambah sedikit bekalan stor (peluang kecil 14%, had terkawal)
        val nearStore = cachedVillageStorages[vid]?.firstOrNull { abs(it.x - nx) < 3f && abs(it.y - ny) < 3f }
        if (nearStore != null && cryptoRng.nextInt(100) < 14) {
            val cap = if (nearStore.type == StructureType.JELAPANG) 65 else 28
            if (nearStore.storedFood < cap) nearStore.storedFood++
        }
        // 3) Bantu baiki sedikit ketahanan rumah/pagar rosak
        val nearDamaged = cachedVillageDamaged[vid]?.firstOrNull { abs(it.x - nx) < 3.2f && abs(it.y - ny) < 3.2f }
        if (nearDamaged != null && nearDamaged.durability < 100f) {
            nearDamaged.durability = (nearDamaged.durability + 5f).coerceAtMost(100f)
        }
    }

    fun toRoman(num: Int): String {
        if (num <= 0) return "I"
        var n = num
        val pairs = listOf(
            1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
            100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
            10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"
        )
        val sb = StringBuilder()
        for ((v, sym) in pairs) {
            while (n >= v) {
                sb.append(sym)
                n -= v
            }
        }
        return sb.toString()
    }

    fun currentStageLabel(): String =
        if (civStage == CivStage.ERA_DINASTI && dynastyNumber > 0) {
            val dSuffix = if (dynastyName.isNotBlank()) " ($dynastyName)" else ""
            "Era Dinasti ${toRoman(dynastyNumber)}$dSuffix"
        } else {
            civStage.label
        }

    private fun pickDynastyName(): String {
        val capVillageId = kingdoms.firstOrNull()?.capitalVillageId ?: villages.firstOrNull()?.id ?: 1
        val capChief = settlers.firstOrNull { it.isAlive && it.isChief && it.villageId == capVillageId }
            ?: settlers.firstOrNull { it.isAlive && it.isChief }
        if (capChief != null) return "Wangsa ${capChief.clanName}"
        val dominantClan = settlers.filter { it.isAlive }.groupingBy { it.clanName }.eachCount().maxByOrNull { it.value }?.key
        return if (!dominantClan.isNullOrBlank()) "Wangsa $dominantClan" else "Wangsa Nusantara"
    }

    private fun updateCivilizationStageAndNames() {
        val pop = settlers.size
        val hasPermanentHut = structures.any { it.type == StructureType.PONDOK_KEKAL }
        val maxGen = settlers.maxOfOrNull { it.generation } ?: 1
        val discoveredSites = mysterySites.count { it.discovered }
        val hasBronze = "CRAFT_ALAT_GANGSA" in chronicle.firstDiscoveries ||
            settlers.any { it.countItem(ItemType.ALAT_GANGSA) > 0 || it.countItem(ItemType.BIJIH_LOGAM) > 0 }

        val candidateStage = when {
            (pop >= 460 && maxGen >= 10) || (currentYear >= 80 && pop >= 340 && civStage.stageNumber >= CivStage.EMPAYAR_NUSANTARA.stageNumber) -> CivStage.ERA_DINASTI
            (pop >= 320 && villages.size >= 5 && maxGen >= 7) || (kingdoms.size >= 2 && pop >= 260) -> CivStage.EMPAYAR_NUSANTARA
            (pop >= 210 && villages.size >= 4) || (maxGen >= 5 && discoveredSites >= 2 && pop >= 140) -> CivStage.ZAMAN_BESI
            (kingdoms.isNotEmpty() && pop >= 130) || (villages.size >= 3 && maxGen >= 4 && pop >= 110) -> CivStage.KERAJAAN_BERDAULAT
            pop >= 85 || (hasBronze && villages.size >= 2 && maxGen >= 3) -> CivStage.ZAMAN_GANGSA
            villages.size >= 2 || pop >= 70 -> CivStage.PERSEKUTUAN
            (pop >= 28 && maxGen >= 2) || (pop >= 22 && structures.size >= 10) -> CivStage.PEKAN
            pop >= 16 && chronicle.firstDiscoveries.size >= 4 -> CivStage.TUKANG
            pop >= 11 || hasPermanentHut -> CivStage.KAMPUNG
            else -> CivStage.NOMAD
        }

        // Tahap tamadun hanya melangkah maju (tidak mengundur bila populasi turun sementara)
        if (candidateStage.stageNumber > civStage.stageNumber) {
            civStage = candidateStage
            if (civStage == CivStage.ERA_DINASTI && dynastyNumber <= 0) {
                dynastyNumber = 1
                dynastyName = pickDynastyName()
                dynastyStartYear = currentYear
            }
            playDiscoverySound()
            chronicle.recordHistoric(
                currentYear, currentDay,
                "🏛️ Tamadun melangkah ke zaman baharu: ${currentStageLabel()}!",
                gridSize / 2f, gridSize / 2f, 10
            )
            villages.firstOrNull()?.let { v ->
                socialGenetics.startVillageFestival(v, "Kebangkitan ${currentStageLabel()}", 48f, this)
            }
            for (s in settlers) {
                s.displayName = formatEvolvedName(s, civStage)
            }
        } else if (civStage == CivStage.ERA_DINASTI) {
            // Sistem Era Dinasti Terbuka Tanpa Had (Dinasti I -> II -> III -> ... ∞)
            if (dynastyNumber <= 0) {
                dynastyNumber = 1
                dynastyName = pickDynastyName()
                dynastyStartYear = currentYear
            } else {
                val yearsInDynasty = currentYear - dynastyStartYear
                val currentLeaderWangsa = pickDynastyName()
                val clanChanged = yearsInDynasty >= 15 && currentLeaderWangsa != dynastyName
                if (yearsInDynasty >= 25 || clanChanged) {
                    dynastyNumber += 1
                    dynastyName = currentLeaderWangsa
                    dynastyStartYear = currentYear
                    playDiscoverySound()
                    chronicle.recordHistoric(
                        currentYear, currentDay,
                        "👑 Zaman baharu bermula! ${currentStageLabel()} menaiki takhta tamadun!",
                        gridSize / 2f, gridSize / 2f, 10
                    )
                    villages.firstOrNull()?.let { v ->
                        socialGenetics.startVillageFestival(v, "Pertabalan ${currentStageLabel()}", 50f, this)
                    }
                    for (s in settlers) {
                        s.displayName = formatEvolvedName(s, civStage)
                    }
                }
            }
        }
    }

    fun formatEvolvedName(s: Settler, stage: CivStage): String = when (stage) {
        CivStage.NOMAD -> s.baseName
        CivStage.KAMPUNG -> {
            if (s.fatherName != null) {
                val link = if (s.gender == Gender.LELAKI) "bin" else "binti"
                "${s.baseName} $link ${s.fatherName}"
            } else s.baseName
        }
        CivStage.TUKANG, CivStage.PEKAN -> "${s.baseName} (Klan ${s.clanName})"
        CivStage.PERSEKUTUAN, CivStage.ZAMAN_GANGSA -> "${s.baseName} dari ${getVillageName(s.villageId)}"
        CivStage.KERAJAAN_BERDAULAT, CivStage.ZAMAN_BESI -> {
            val v = villages.firstOrNull { it.id == s.villageId }
            val k = v?.kingdomId?.let { kid -> kingdoms.firstOrNull { it.id == kid } }
            val realm = k?.name ?: getVillageName(s.villageId)
            "${s.baseName} ($realm)"
        }
        CivStage.EMPAYAR_NUSANTARA -> "${s.baseName} • Wangsa ${s.clanName}"
        CivStage.ERA_DINASTI -> "${s.baseName} • Dinasti ${toRoman(max(1, dynastyNumber))}"
    }

    fun computeVillageRelation(v1Id: Int, v2Id: Int): Float =
        socialGenetics.computeInterVillageRelation(v1Id, v2Id, this)

    private fun computeRiverBounds() {
        val n = gridSize
        riverMinY = IntArray(n) { n / 2 }
        riverMaxY = IntArray(n) { n / 2 }
        for (gx in 0 until n) {
            var minY = n
            var maxY = -1
            for (gy in 0 until n) {
                if (terrain[gy * n + gx] == 1.toByte()) {
                    if (gy < minY) minY = gy
                    if (gy > maxY) maxY = gy
                }
            }
            if (maxY >= minY) {
                riverMinY[gx] = minY
                riverMaxY[gx] = maxY
            }
        }
    }

    fun isWater(x: Float, y: Float): Boolean {
        val n = gridSize
        val gx = x.toInt().coerceIn(0, n - 1)
        val gy = y.toInt().coerceIn(0, n - 1)
        return terrain[gy * n + gx] == 1.toByte()
    }

    fun isDryLand(x: Float, y: Float): Boolean = !isWater(x, y)

    fun getRiverSide(x: Float, y: Float): Int {
        val n = gridSize
        val gx = x.toInt().coerceIn(0, n - 1)
        if (gx >= riverMinY.size) return 0
        if (isWater(x, y)) return 0
        return when {
            y < riverMinY[gx].toFloat() -> -1
            y > riverMaxY[gx].toFloat() -> 1
            else -> 0
        }
    }

    fun isOnCompletedBridge(x: Float, y: Float): Boolean {
        val bc = cachedBridgeCount
        if (bc <= 0) return false
        for (i in 0 until bc) {
            val dx = bridgeXBuf[i] - x
            val dy = bridgeYBuf[i] - y
            if (dx * dx + dy * dy <= 4.6225f) return true
        }
        return false
    }

    fun hasAnyJetty(): Boolean {
        ensureStructCache()
        return hasAnyJettyCached
    }

    fun hasRiverTransport(s: Settler): Boolean =
        s.countItem(ItemType.PERAHU_KAYU) > 0 || hasAnyJetty()

    fun canReach(fromX: Float, fromY: Float, toX: Float, toY: Float, hasBoat: Boolean = false): Boolean {
        val s1 = getRiverSide(fromX, fromY)
        val s2 = getRiverSide(toX, toY)
        if (s1 == 0 || s2 == 0 || s1 == s2) return true
        return completedBridgeCrossings.isNotEmpty() || hasBoat || hasAnyJetty()
    }

    fun rebuildBridgeConnectivity() {
        completedBridgeSegmentIds.clear()
        completedBridgeCrossings.clear()
        cachedBridgeCount = 0
        val bridges = structures.filter { it.type == StructureType.JAMBATAN_KAYU }
        if (bridges.isEmpty()) return

        val visited = hashSetOf<Int>()
        for (start in bridges) {
            if (start.id in visited) continue
            val comp = mutableListOf<Structure>()
            val queue = ArrayDeque<Structure>()
            queue.add(start)
            visited.add(start.id)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                comp.add(cur)
                for (other in bridges) {
                    if (other.id !in visited && hypot(other.x - cur.x, other.y - cur.y) <= 1.85f) {
                        visited.add(other.id)
                        queue.add(other)
                    }
                }
            }
            val touchesNorth = comp.any { seg ->
                val gx = seg.x.toInt().coerceIn(0, gridSize - 1)
                seg.y <= riverMinY[gx] + 1.35f ||
                    (isDryLand(seg.x, (seg.y - 1.6f).coerceIn(1f, gridSize - 2f)) && getRiverSide(seg.x, (seg.y - 1.6f).coerceIn(1f, gridSize - 2f)) < 0)
            }
            val touchesSouth = comp.any { seg ->
                val gx = seg.x.toInt().coerceIn(0, gridSize - 1)
                seg.y >= riverMaxY[gx] - 0.85f ||
                    (isDryLand(seg.x, (seg.y + 1.6f).coerceIn(1f, gridSize - 2f)) && getRiverSide(seg.x, (seg.y + 1.6f).coerceIn(1f, gridSize - 2f)) > 0)
            }
            if (touchesNorth && touchesSouth) {
                comp.forEach { completedBridgeSegmentIds.add(it.id) }
                val avgX = comp.map { it.x }.average().toFloat().coerceIn(4f, gridSize - 5f)
                val gx = avgX.toInt().coerceIn(0, gridSize - 1)
                val northBankY = (riverMinY[gx] - 1.4f).coerceIn(3f, gridSize - 4f)
                val southBankY = (riverMaxY[gx] + 2.0f).coerceIn(3f, gridSize - 4f)
                completedBridgeCrossings.add(Triple(avgX, northBankY, southBankY))
            }
        }

        // Kemaskini penimbal koordinat jambatan siap untuk semakan pantas Kotlin & Rust JNI
        var bi = 0
        for (st in bridges) {
            if (st.id in completedBridgeSegmentIds) {
                if (bi >= bridgeXBuf.size) {
                    bridgeXBuf = bridgeXBuf.copyOf(bridgeXBuf.size * 2)
                    bridgeYBuf = bridgeYBuf.copyOf(bridgeYBuf.size * 2)
                }
                bridgeXBuf[bi] = st.x
                bridgeYBuf[bi] = st.y
                bi++
            }
        }
        cachedBridgeCount = bi
        markStructuresDirty()
    }

    /**
     * Had ketat: Maksimum 1 jambatan per kampung (maksimum 2-3 seluruh peta), dan hanya 1 projek jambatan
     * separa siap dibenarkan pada satu masa supaya tidak pernah bertabur sepanjang sungai.
     */
    fun findNextBridgeSegmentSpot(fromX: Float, fromY: Float, villageId: Int = 1): Pair<Pair<Float, Float>, Pair<Float, Float>>? {
        ensureStructCache()
        val maxGlobalBridgesFast = min(villages.size, when (config.mapSize) {
            MapSizePreset.SEDERHANA -> 2
            MapSizePreset.LUAS -> 4
            MapSizePreset.RAKSASA -> 5
            MapSizePreset.BENUA -> 6
        })
        if (incompleteBridgeCountCached == 0 && completedBridgeCrossings.size >= maxGlobalBridgesFast) return null
        val side = getRiverSide(fromX, fromY)
        val effectiveSide = if (side == 0) 1 else side
        val n = gridSize
        val homeV = villages.firstOrNull { it.id == villageId } ?: villages.firstOrNull()
        val anchorRefX = (homeV?.centerX ?: fromX).coerceIn(12f, n - 13f)

        // 1. Jika sudah ada jambatan separa siap di mana-mana sekitar kampung (atau seluruh peta jika sudah capai had), WAJIB siapkan yang itu dahulu!
        val incompleteAll = structures.filter {
            it.type == StructureType.JAMBATAN_KAYU && it.id !in completedBridgeSegmentIds
        }
        if (incompleteAll.isNotEmpty()) {
            // Pilih jambatan separa siap yang paling dekat dengan kampung
            val anchor = incompleteAll.minByOrNull { abs(it.x - anchorRefX) }!!
            val bx = anchor.x.toInt().coerceIn(10, n - 11) + 0.5f
            val gx = bx.toInt().coerceIn(0, n - 1)
            val minY = riverMinY[gx].toFloat()
            val maxY = riverMaxY[gx].toFloat()
            val bankY = if (effectiveSide < 0) (minY - 1.3f).coerceIn(3f, n - 4f) else (maxY + 1.9f).coerceIn(3f, n - 4f)

            val yPositions = mutableListOf<Float>()
            var y = if (effectiveSide < 0) (minY + 0.5f) else (maxY + 0.5f)
            val step = if (effectiveSide < 0) 1.25f else -1.25f
            var guards = 0
            while (guards < 20 && y >= minY - 0.1f && y <= maxY + 0.9f) {
                guards++
                yPositions.add(y)
                y += step
            }
            // Pastikan kedua-dua hujung sungai (Utara & Selatan) sentiasa termasuk supaya pasti bersambung penuh
            val farEnd = if (effectiveSide < 0) (maxY + 0.45f) else (minY + 0.55f)
            if (yPositions.none { abs(it - farEnd) < 0.7f }) yPositions.add(farEnd)

            for (py in yPositions) {
                if (isWater(bx, py)) {
                    val occupied = structures.any {
                        it.type == StructureType.JAMBATAN_KAYU && abs(it.x - bx) < 1.5f && abs(it.y - py) < 0.95f
                    }
                    if (!occupied) {
                        return (bx to py) to (bx to bankY)
                    }
                }
            }
            // Semua petak air di lajur ini sudah penuh -> semak semula kesambungan dan JANGAN buka jambatan rawak baharu!
            rebuildBridgeConnectivity()
            return null
        }

        // 2. Had ketat jambatan siap: Maksimum 1 jambatan per kampung (jarak minimum 65 petak antara jambatan, maksimum 2 di peta biasa / 3 di peta besar)
        val maxGlobalBridges = min(villages.size, when (config.mapSize) {
            MapSizePreset.SEDERHANA -> 2
            MapSizePreset.LUAS -> 4
            MapSizePreset.RAKSASA -> 5
            MapSizePreset.BENUA -> 6
        })
        if (completedBridgeCrossings.size >= maxGlobalBridges) return null
        if (completedBridgeCrossings.any { abs(it.first - anchorRefX) <= 52f }) return null

        // 3. Pilih 1 tapak lintasan terbaik & paling sempit berhampiran pusat kampung
        var bestGx = anchorRefX.toInt().coerceIn(12, n - 13)
        var bestScore = Float.MAX_VALUE
        for (tx in max(12, bestGx - 16)..min(n - 13, bestGx + 16)) {
            if (completedBridgeCrossings.any { abs(it.first - tx) < 55f }) continue
            val width = (riverMaxY[tx] - riverMinY[tx] + 1).toFloat()
            val distFromVillage = abs(tx - anchorRefX)
            val score = width * 2.2f + distFromVillage * 0.35f
            if (score < bestScore) {
                bestScore = score
                bestGx = tx
            }
        }

        val bx = bestGx + 0.5f
        val minY = riverMinY[bestGx].toFloat()
        val maxY = riverMaxY[bestGx].toFloat()
        val firstSegY = if (effectiveSide < 0) (minY + 0.5f) else (maxY + 0.5f)
        val bankY = if (effectiveSide < 0) (minY - 1.3f).coerceIn(3f, n - 4f) else (maxY + 1.9f).coerceIn(3f, n - 4f)
        return (bx to firstSegY.coerceIn(3f, n - 4f)) to (bx to bankY)
    }

    fun needsBridgeSegmentNear(x: Float, y: Float, villageId: Int = 1): Boolean =
        findNextBridgeSegmentSpot(x, y, villageId) != null

    /**
     * Bersihkan jambatan bertabur / tergantung daripada save lama — kekalkan hanya 1 jambatan bersih setiap kampung.
     */
    private fun cleanupScatteredBridges() {
        val allBridges = structures.filter { it.type == StructureType.JAMBATAN_KAYU }
        if (allBridges.isEmpty()) return

        rebuildBridgeConnectivity()

        val visited = hashSetOf<Int>()
        val completedComps = mutableListOf<List<Structure>>()
        val incompleteComps = mutableListOf<List<Structure>>()

        for (start in allBridges) {
            if (start.id in visited) continue
            val comp = mutableListOf<Structure>()
            val q = ArrayDeque<Structure>()
            q.add(start)
            visited.add(start.id)
            while (q.isNotEmpty()) {
                val cur = q.removeFirst()
                comp.add(cur)
                for (other in allBridges) {
                    if (other.id !in visited && hypot(other.x - cur.x, other.y - cur.y) <= 2.35f) {
                        visited.add(other.id)
                        q.add(other)
                    }
                }
            }
            if (comp.any { it.id in completedBridgeSegmentIds }) {
                completedComps.add(comp)
            } else {
                incompleteComps.add(comp)
            }
        }

        val keepIds = hashSetOf<Int>()
        val keptXs = mutableListOf<Float>()
        val maxKeep = min(max(1, villages.size), 3)

        // 1. Kekalkan jambatan lengkap terbaik (paling hampir pusat kampung, jarak >= 60 petak antara satu sama lain)
        val v1x = villages.firstOrNull()?.centerX ?: (gridSize / 2f)
        for (comp in completedComps.sortedBy { c -> abs(c.map { it.x }.average().toFloat() - v1x) }) {
            if (keptXs.size >= maxKeep) break
            val avgX = comp.map { it.x }.average().toFloat()
            if (keptXs.none { abs(it - avgX) < 60f }) {
                keptXs.add(avgX)
                comp.forEach { keepIds.add(it.id) }
            }
        }

        // 2. Jika tiada jambatan lengkap langsung, kekalkan hanya 1 projek jambatan separa siap paling panjang berhampiran kampung
        if (keptXs.isEmpty() && incompleteComps.isNotEmpty()) {
            val bestIncomplete = incompleteComps
                .filter { it.size >= 2 }
                .maxByOrNull { c -> c.size * 10f - abs(c.map { it.x }.average().toFloat() - v1x) * 0.25f }
            bestIncomplete?.forEach { keepIds.add(it.id) }
        }

        structures.removeAll { it.type == StructureType.JAMBATAN_KAYU && it.id !in keepIds }
        rebuildBridgeConnectivity()
    }

    fun findNearestDryBuildSpot(x: Float, y: Float, maxRadius: Int = 22): Pair<Float, Float> {
        val n = gridSize
        val cx = x.coerceIn(3f, n - 4f)
        val cy = y.coerceIn(3f, n - 4f)
        val preferredSide = getRiverSide(cx, cy)

        fun isCleanDryTile(tx: Int, ty: Int, requireMargin: Boolean): Boolean {
            if (tx !in 3..(n - 4) || ty !in 3..(n - 4)) return false
            if (terrain[ty * n + tx] == 1.toByte()) return false
            if (!requireMargin) return true
            return terrain[(ty - 1) * n + tx] != 1.toByte() &&
                terrain[(ty + 1) * n + tx] != 1.toByte() &&
                terrain[ty * n + (tx - 1)] != 1.toByte() &&
                terrain[ty * n + (tx + 1)] != 1.toByte()
        }

        val ix = cx.toInt()
        val iy = cy.toInt()
        if (isCleanDryTile(ix, iy, requireMargin = true)) return cx to cy

        var bestX = cx
        var bestY = cy
        var bestD = Float.MAX_VALUE
        for (requireMargin in listOf(true, false)) {
            for (r in 1..maxRadius) {
                for (dy in -r..r) {
                    for (dx in -r..r) {
                        if (abs(dx) != r && abs(dy) != r) continue
                        val tx = ix + dx
                        val ty = iy + dy
                        if (!isCleanDryTile(tx, ty, requireMargin)) continue
                        val side = getRiverSide(tx.toFloat(), ty.toFloat())
                        if (preferredSide != 0 && side != 0 && side != preferredSide && r < maxRadius - 4) continue
                        val d = hypot(dx.toFloat(), dy.toFloat())
                        if (d < bestD) {
                            bestD = d
                            bestX = tx + 0.5f
                            bestY = ty + 0.5f
                        }
                    }
                }
                if (bestD < Float.MAX_VALUE) return bestX.coerceIn(3f, n - 4f) to bestY.coerceIn(3f, n - 4f)
            }
        }
        return bestX.coerceIn(3f, n - 4f) to bestY.coerceIn(3f, n - 4f)
    }

    private fun sanitizeStructuresAndSettlersOutOfWater() {
        // 1. Alihkan sebarang binaan bukan jambatan yang termasuk dalam sungai ke tebing kering terdekat
        for (i in structures.indices) {
            val st = structures[i]
            if (st.type == StructureType.JAMBATAN_KAYU) continue
            val gx = st.x.toInt().coerceIn(1, gridSize - 2)
            val gy = st.y.toInt().coerceIn(1, gridSize - 2)
            val touchingWater = isWater(st.x, st.y) ||
                terrain[(gy - 1) * gridSize + gx] == 1.toByte() ||
                terrain[(gy + 1) * gridSize + gx] == 1.toByte()
            if (touchingWater) {
                val (dryX, dryY) = findNearestDryBuildSpot(st.x, st.y)
                structures[i] = st.copy(x = dryX, y = dryY)
            }
        }
        // 2. Pastikan pusat kampung di atas tanah kering
        for (v in villages) {
            if (isWater(v.centerX, v.centerY)) {
                val (dryX, dryY) = findNearestDryBuildSpot(v.centerX, v.centerY)
                v.centerX = dryX
                v.centerY = dryY
            }
        }
        // 3. Pastikan tiada penduduk terkandas dalam air tanpa jambatan siap
        for (s in settlers) {
            if (isWater(s.x, s.y) && !isOnCompletedBridge(s.x, s.y)) {
                val (dryX, dryY) = findNearestDryBuildSpot(s.x, s.y)
                s.x = dryX
                s.y = dryY
                s.targetX = dryX
                s.targetY = dryY
            }
        }
    }

    fun findFertileMigrationSpotAwayFromAll(minDistance: Float, fromX: Float = -1f, fromY: Float = -1f): Pair<Float, Float>? {
        val n = gridSize
        val fromSide = if (fromX >= 0f && fromY >= 0f) getRiverSide(fromX, fromY) else 0
        val hasBridge = completedBridgeCrossings.isNotEmpty()
        val minDist2 = minDistance * minDistance
        val preMargin = max(0f, minDistance - 6f)
        val preMinDist2 = preMargin * preMargin
        var bestSpot: Pair<Float, Float>? = null
        var bestScore = Float.NEGATIVE_INFINITY

        // Fasa 1: Imbas 48 titik calon pintar di sepanjang tebing sungai & padang pedalaman
        for (attempt in 0..47) {
            val rx: Int
            val ry: Int
            if (attempt < 28) {
                rx = 18 + cryptoRng.nextInt(max(1, n - 36))
                val pickNorth = if (hasBridge) cryptoRng.nextBoolean() else (fromSide < 0)
                val baseY = if (pickNorth) riverMinY[rx] - (6 + cryptoRng.nextInt(14)) else riverMaxY[rx] + (6 + cryptoRng.nextInt(14))
                ry = baseY.coerceIn(16, n - 17)
            } else {
                rx = 18 + cryptoRng.nextInt(max(1, n - 36))
                ry = 18 + cryptoRng.nextInt(max(1, n - 36))
            }
            if (terrain[ry * n + rx] == 1.toByte()) continue
            val rxf = rx.toFloat()
            val ryf = ry.toFloat()
            if (fromX >= 0f && fromY >= 0f && !canReach(fromX, fromY, rxf, ryf)) continue

            // Semak pantas jarak kampung sedia ada sebelum carian petak kering
            var tooClose = false
            for (v in villages) {
                val vdx = rxf - v.centerX
                val vdy = ryf - v.centerY
                if (vdx * vdx + vdy * vdy < preMinDist2) {
                    tooClose = true
                    break
                }
            }
            if (tooClose) continue

            val (dryX, dryY) = findNearestDryBuildSpot(rxf, ryf, maxRadius = 10)
            if (dryX < 15f || dryX > n - 16f || dryY < 15f || dryY > n - 16f) continue
            if (fromX >= 0f && fromY >= 0f && !canReach(fromX, fromY, dryX, dryY)) continue

            var farEnough = true
            for (v in villages) {
                val vdx = dryX - v.centerX
                val vdy = dryY - v.centerY
                if (vdx * vdx + vdy * vdy < minDist2) {
                    farEnough = false
                    break
                }
            }
            if (!farEnough) continue

            val gx = dryX.toInt().coerceIn(0, n - 1)
            val distToRiver = min(abs(dryY - riverMinY[gx]), abs(dryY - riverMaxY[gx]))
            if (distToRiver < 5.5f) continue

            var score = 0f
            val spotSide = getRiverSide(dryX, dryY)
            if (hasBridge && fromSide != 0 && spotSide != 0 && spotSide != fromSide) score += 32f
            if (distToRiver in 6f..20f) score += 24f

            // Satu laluan tunggal (single pass) dengan jarak kuasa dua untuk sumber sekitar
            var nearTrees = 0
            var nearFood = 0
            var nearMetal = 0
            for (r in resources) {
                if (r.amount <= 0) continue
                val dx = r.x - dryX
                val dy = r.y - dryY
                val d2 = dx * dx + dy * dy
                if (d2 > 676f) continue
                when (r.type) {
                    ResourceType.POKOK_BALAK -> if (d2 <= 576f && nearTrees < 8) nearTrees++
                    ResourceType.SEMAK_BUAH -> if (d2 <= 576f && nearFood < 6) nearFood++
                    ResourceType.BIJIH_LOGAM -> if (nearMetal < 4) nearMetal++
                    else -> {}
                }
            }
            var nearDiscoveredSite = false
            for (ms in mysterySites) {
                if (ms.discovered) {
                    val dx = ms.x - dryX
                    val dy = ms.y - dryY
                    if (dx * dx + dy * dy <= 784f) {
                        nearDiscoveredSite = true
                        break
                    }
                }
            }
            score += nearTrees * 3f + nearFood * 4f + nearMetal * 7f + (if (nearDiscoveredSite) 28f else 0f)
            if (fromX >= 0f && fromY >= 0f) {
                val marchDist = hypot(dryX - fromX, dryY - fromY)
                if (marchDist in minDistance..(minDistance * 1.9f)) score += 14f
            }

            if (score > bestScore) {
                bestScore = score
                bestSpot = dryX to dryY
            }
        }
        return bestSpot
    }

    fun findFertileMigrationSpot(avoidX: Float, avoidY: Float, minDistance: Float): Pair<Float, Float>? {
        val n = gridSize
        for (attempt in 0..80) {
            val rx = 14 + cryptoRng.nextInt(max(1, n - 28))
            val ry = 14 + cryptoRng.nextInt(max(1, n - 28))
            if (terrain[ry * n + rx] != 2.toByte()) continue
            val (dryX, dryY) = findNearestDryBuildSpot(rx.toFloat(), ry.toFloat())
            if (hypot(dryX - avoidX, dryY - avoidY) >= minDistance) {
                return dryX to dryY
            }
        }
        return null
    }

    /**
     * Pulangkan titik tebing kering paling hampir dengan gigi air di sebelah sungai yang sama (untuk minum tanpa masuk air).
     */
    fun findNearestWaterTile(x: Float, y: Float): Pair<Float, Float> {
        val n = gridSize
        val sx = x.toInt().coerceIn(2, n - 3)
        val mySide = getRiverSide(x, y)
        var bestX = x
        var bestY = y
        var bestD = Float.MAX_VALUE
        val radius = 55
        for (rx in max(3, sx - radius)..min(n - 4, sx + radius) step 2) {
            val edgeY = if (mySide < 0) (riverMinY[rx] - 1).coerceIn(2, n - 3) else (riverMaxY[rx] + 1).coerceIn(2, n - 3)
            if (terrain[edgeY * n + rx] != 1.toByte()) {
                val d = hypot(rx - x, edgeY - y)
                if (d < bestD) {
                    bestD = d
                    bestX = rx + 0.5f
                    bestY = edgeY + 0.5f
                }
            }
        }
        return bestX to bestY
    }

    fun findNearestResource(x: Float, y: Float, types: List<ResourceType>, maxDist: Float, hasBoat: Boolean = false): ResourceNode? {
        var best: ResourceNode? = null
        var bestD2 = maxDist * maxDist
        for (r in resources) {
            if (r.amount <= 0 || r.type !in types) continue
            val dx = r.x - x
            val dy = r.y - y
            val d2 = dx * dx + dy * dy
            if (d2 >= bestD2) continue
            if (!canReach(x, y, r.x, r.y, hasBoat)) continue
            bestD2 = d2
            best = r
        }
        return best
    }

    fun findNearestStructure(x: Float, y: Float, types: List<StructureType>, maxDist: Float): Structure? {
        var best: Structure? = null
        var bestD2 = maxDist * maxDist
        for (st in structures) {
            if (st.type !in types) continue
            val dx = st.x - x
            val dy = st.y - y
            val d2 = dx * dx + dy * dy
            if (d2 >= bestD2) continue
            if (st.type != StructureType.JAMBATAN_KAYU && !canReach(x, y, st.x, st.y)) continue
            bestD2 = d2
            best = st
        }
        return best
    }

    fun countStructuresNear(x: Float, y: Float, type: StructureType, radius: Float): Int {
        val r2 = radius * radius
        var c = 0
        for (st in structures) {
            if (st.type != type) continue
            val dx = st.x - x
            val dy = st.y - y
            if (dx * dx + dy * dy <= r2) c++
        }
        return c
    }

    fun countResourcesNear(x: Float, y: Float, type: ResourceType, radius: Float): Int {
        val r2 = radius * radius
        var c = 0
        for (r in resources) {
            if (r.type != type || r.amount <= 0) continue
            val dx = r.x - x
            val dy = r.y - y
            if (dx * dx + dy * dy <= r2 && canReach(x, y, r.x, r.y)) c++
        }
        return c
    }

    fun findNearestPrey(x: Float, y: Float, maxDist: Float): Wildlife? {
        var best: Wildlife? = null
        var bestD2 = maxDist * maxDist
        for (w in wildlife) {
            if (w.kind.isPredator) continue
            val dx = w.x - x
            val dy = w.y - y
            val d2 = dx * dx + dy * dy
            if (d2 >= bestD2) continue
            if (!canReach(x, y, w.x, w.y)) continue
            bestD2 = d2
            best = w
        }
        return best
    }

    fun findNearestPredator(x: Float, y: Float, maxDist: Float): Wildlife? {
        var best: Wildlife? = null
        var bestD2 = maxDist * maxDist
        for (w in wildlife) {
            if (!w.kind.isPredator) continue
            val dx = w.x - x
            val dy = w.y - y
            val d2 = dx * dx + dy * dy
            if (d2 < bestD2) {
                bestD2 = d2
                best = w
            }
        }
        return best
    }

    @Synchronized
    fun getHudStats(): HudStats {
        var food = structures.sumOf { it.storedFood }
        var wood = 0
        var stone = 0
        var clay = 0
        var herbs = 0
        var metal = 0
        var tools = 0
        var bronze = 0
        var boats = 0
        var maxGen = 1
        var mainChief = ""

        for (s in settlers) {
            if (s.generation > maxGen) maxGen = s.generation
            if (mainChief.isEmpty() && s.isChief && s.villageId == 1) mainChief = s.displayName
            for ((item, qty) in s.inventory) {
                if (qty <= 0) continue
                when (item) {
                    ItemType.BUAH, ItemType.DAGING_MENTAH, ItemType.DAGING_SALAI -> food += qty
                    ItemType.KAYU, ItemType.RANTING -> wood += qty
                    ItemType.BATU_TAJAM, ItemType.BATU_BULAT -> stone += qty
                    ItemType.TANAH_LIAT -> clay += qty
                    ItemType.HERBA -> herbs += qty
                    ItemType.BIJIH_LOGAM -> metal += qty
                    ItemType.SENJATA_BESI, ItemType.ALAT_GANGSA -> {
                        bronze += qty
                        tools += qty
                    }
                    ItemType.PERAHU_KAYU -> {
                        boats += qty
                        tools += qty
                    }
                    ItemType.KAPAK_BATU, ItemType.LEMBING, ItemType.PISAU_BATU,
                    ItemType.TUKUL_BATU, ItemType.OBOR_API, ItemType.PERIUK_TANAH,
                    ItemType.KENDI_AIR, ItemType.PAKAIAN_KULIT, ItemType.CANGKUL -> tools += qty
                    else -> {}
                }
            }
        }

        return HudStats(
            year = currentYear,
            day = currentDay,
            timeOfDay = timeOfDay,
            season = currentSeason,
            weather = currentWeather,
            temperatureC = temperatureC,
            population = settlers.size,
            npcCount = npcCount,
            maxGeneration = maxGen,
            totalFood = food,
            totalWood = wood,
            totalStone = stone,
            totalClay = clay,
            totalHerbs = herbs,
            totalMetal = metal,
            totalTools = tools,
            totalBronze = bronze,
            totalBoats = boats,
            structureCount = structures.size,
            villageCount = villages.size,
            activeFires = wildfires.size,
            activeFestivals = villages.count { it.festivalTimer > 0f },
            chiefName = mainChief,
            civStage = civStage,
            stageLabel = currentStageLabel(),
            dynastyNumber = dynastyNumber,
            fps = currentFps,
            autoThrottled = autoThrottled,
            activeEventLabel = activeEvent?.type?.label ?: "",
            activeEventIcon = activeEvent?.type?.icon ?: "",
            activeEventIsDisaster = activeEvent?.type?.isDisaster ?: false,
            activeEventX = activeEvent?.epicentreX ?: -1f,
            activeEventY = activeEvent?.epicentreY ?: -1f
        )
    }


    fun getBiomeAt(x: Float, y: Float): BiomeType {
        if (!::biomes.isInitialized || biomes.isEmpty()) return BiomeType.LEMBAH_SUBUR
        val n = gridSize
        val gx = x.toInt().coerceIn(0, n - 1)
        val gy = y.toInt().coerceIn(0, n - 1)
        return BiomeType.fromCode(biomes[gy * n + gx])
    }

    private fun generateBiomesGrid(n: Int) {
        biomes = ByteArray(n * n)
        val seed = config.seedToLong()
        val phaseA = ((seed and 0xFFL).toFloat() / 255f) * 6.28f
        val phaseB = (((seed ushr 8) and 0xFFL).toFloat() / 255f) * 6.28f
        val scale = (2.0 * PI) / max(40, n)
        for (gy in 0 until n) {
            for (gx in 0 until n) {
                val distRiver = min(abs(gy - riverMinY[gx]), abs(gy - riverMaxY[gx]))
                val bCode: Byte = if (distRiver <= 14) {
                    BiomeType.LEMBAH_SUBUR.code
                } else {
                    val v1 = sin(gx * scale * 1.4 + phaseA) * cos(gy * scale * 1.3 + phaseB)
                    val v2 = sin((gx + gy) * scale * 0.9 + phaseB)
                    val nVal = (v1 + v2 * 0.6).toFloat()
                    when {
                        nVal > 0.36f -> BiomeType.BUKIT_BERBATU.code
                        nVal < -0.28f -> BiomeType.HUTAN_RIMBA.code
                        else -> BiomeType.PADANG_BURUAN.code
                    }
                }
                biomes[gy * n + gx] = bCode
            }
        }
    }

    private fun spawnBiomeNodes(type: ResourceType, targetBiome: BiomeType, count: Int, maxAmt: Int, rng: Random) {
        val n = gridSize
        var placed = 0
        var tries = 0
        while (placed < count && tries < count * 20) {
            tries++
            val x = 6 + rng.nextInt(max(1, n - 12))
            val y = 6 + rng.nextInt(max(1, n - 12))
            val idx = y * n + x
            if (terrain[idx] == 1.toByte()) continue
            if (biomes[idx] != targetBiome.code && tries < count * 14) continue
            resources.add(
                ResourceNode(
                    id = nextEntityId++,
                    type = type,
                    x = x + rng.nextFloat(),
                    y = y + rng.nextFloat(),
                    amount = maxAmt,
                    maxAmount = maxAmt
                )
            )
            placed++
        }
    }

    private fun spawnMysterySites(rng: Random, avoidX: Float, avoidY: Float) {
        val n = gridSize
        val targetCount = when (config.mapSize) {
            MapSizePreset.SEDERHANA -> 4
            MapSizePreset.LUAS -> 5
            MapSizePreset.RAKSASA -> 6
            MapSizePreset.BENUA -> 8
        }
        val minDistFromStart = n * 0.28f
        val types = MysterySiteType.entries
        for (i in 0 until targetCount) {
            val sType = types[i % types.size]
            for (attempt in 0..80) {
                val rx = 12f + rng.nextFloat() * (n - 24f)
                val ry = 12f + rng.nextFloat() * (n - 24f)
                if (isWater(rx, ry)) continue
                val (dx, dy) = findNearestDryBuildSpot(rx, ry)
                if (hypot(dx - avoidX, dy - avoidY) < minDistFromStart) continue
                if (mysterySites.any { hypot(it.x - dx, it.y - dy) < n * 0.22f }) continue
                mysterySites.add(MysterySite(nextEntityId++, sType, dx, dy))
                break
            }
        }
    }

    private fun spawnPredatorDens(rng: Random, avoidX: Float, avoidY: Float) {
        if (config.wildlifePreset == WildlifePreset.JINAK) return
        val n = gridSize
        val targetDens = when (config.mapSize) {
            MapSizePreset.SEDERHANA -> 2
            MapSizePreset.LUAS -> 3
            MapSizePreset.RAKSASA -> 4
            MapSizePreset.BENUA -> 6
        }
        val minDist = n * 0.30f
        for (i in 0 until targetDens) {
            for (attempt in 0..80) {
                val rx = 10f + rng.nextFloat() * (n - 20f)
                val ry = 10f + rng.nextFloat() * (n - 20f)
                if (isWater(rx, ry)) continue
                val (dx, dy) = findNearestDryBuildSpot(rx, ry)
                if (hypot(dx - avoidX, dy - avoidY) < minDist) continue
                if (villages.any { hypot(it.centerX - dx, it.centerY - dy) < 35f }) continue
                if (predatorDens.any { hypot(it.x - dx, it.y - dy) < 40f }) continue
                predatorDens.add(PredatorDen(nextEntityId++, dx, dy, hp = 100f, spawnCooldown = 45f + rng.nextFloat() * 40f))
                break
            }
        }
    }

    private fun updatePredatorDens(dt: Float) {
        if (predatorDens.isEmpty() || config.wildlifePreset == WildlifePreset.JINAK) return
        val maxPredators = when (config.wildlifePreset) {
            WildlifePreset.GANAS -> 14
            WildlifePreset.SEIMBANG -> 7
            WildlifePreset.JINAK -> 0
        }
        val curPreds = wildlife.count { it.kind.isPredator }
        for (den in predatorDens) {
            den.spawnCooldown -= dt
            if (den.spawnCooldown <= 0f) {
                den.spawnCooldown = 95f + cryptoRng.nextFloat() * 65f
                if (curPreds < maxPredators) {
                    wildlife.add(Wildlife(nextEntityId++, WildlifeKind.PEMANGSA_MALAM, den.x, den.y, den.x, den.y))
                }
            }
        }
    }

    fun findNearestJettySpot(villageId: Int): Pair<Float, Float>? {
        val v = villages.firstOrNull { it.id == villageId } ?: return null
        val n = gridSize
        val vSide = getRiverSide(v.centerX, v.centerY)
        val cx = v.centerX.toInt().coerceIn(8, n - 9)
        var bestSpot: Pair<Float, Float>? = null
        var bestDist2 = 42f * 42f
        for (tx in max(6, cx - 24)..min(n - 7, cx + 24) step 2) {
            val edgeY = if (vSide < 0) (riverMinY[tx] - 1).coerceIn(3, n - 4) else (riverMaxY[tx] + 1).coerceIn(3, n - 4)
            if (terrain[edgeY * n + tx] == 1.toByte()) continue
            val fx = tx + 0.5f
            val fy = edgeY + 0.5f
            var tooCloseStruct = false
            for (st in structures) {
                val sdx = st.x - fx
                val sdy = st.y - fy
                if (sdx * sdx + sdy * sdy < 12.25f) {
                    tooCloseStruct = true
                    break
                }
            }
            if (tooCloseStruct) continue
            val dx = fx - v.centerX
            val dy = fy - v.centerY
            val d2 = dx * dx + dy * dy
            if (d2 < bestDist2) {
                bestDist2 = d2
                bestSpot = fx to fy
            }
        }
        return bestSpot
    }

    fun findWaystationSpot(villageId: Int): Pair<Float, Float>? {
        val v = villages.firstOrNull { it.id == villageId } ?: return null
        var otherV: VillageInfo? = null
        var bestOtherD2 = Float.MAX_VALUE
        for (ov in villages) {
            if (ov.id == villageId) continue
            val dx = ov.centerX - v.centerX
            val dy = ov.centerY - v.centerY
            val d2 = dx * dx + dy * dy
            if (d2 < bestOtherD2) {
                bestOtherD2 = d2
                otherV = ov
            }
        }
        val targetX: Float
        val targetY: Float
        if (otherV != null && bestOtherD2 >= 34f * 34f) {
            targetX = (v.centerX + otherV.centerX) / 2f
            targetY = (v.centerY + otherV.centerY) / 2f
        } else {
            var bestSite: MysterySite? = null
            var bestSiteD2 = Float.MAX_VALUE
            for (ms in mysterySites) {
                val dx = ms.x - v.centerX
                val dy = ms.y - v.centerY
                val d2 = dx * dx + dy * dy
                if (d2 < bestSiteD2) {
                    bestSiteD2 = d2
                    bestSite = ms
                }
            }
            val site = bestSite ?: return null
            targetX = (v.centerX + site.x) / 2f
            targetY = (v.centerY + site.y) / 2f
        }
        val (dx, dy) = findNearestDryBuildSpot(targetX, targetY)
        for (st in structures) {
            if (st.type == StructureType.PONDOK_SINGGAH) {
                val sdx = st.x - dx
                val sdy = st.y - dy
                if (sdx * sdx + sdy * sdy < 576f) return null
            }
        }
        for (ov in villages) {
            val vdx = ov.centerX - dx
            val vdy = ov.centerY - dy
            if (vdx * vdx + vdy * vdy < 256f) return null
        }
        return dx to dy
    }

    @Synchronized
    fun exportStateJson(): JSONObject = JSONObject().apply {
        put("formatVersion", 2)
        put("savedAtMs", System.currentTimeMillis())
        put("config", config.toJson())
        put("totalSimSeconds", totalSimSeconds)
        put("currentYear", currentYear)
        put("currentDay", currentDay)
        put("timeOfDay", timeOfDay.toDouble())
        put("currentSeason", currentSeason.name)
        put("currentWeather", currentWeather.name)
        put("temperatureC", temperatureC)
        put("civStage", civStage.name)
        put("dynastyNumber", dynastyNumber)
        put("dynastyName", dynastyName)
        put("dynastyStartYear", dynastyStartYear)
        put("nextEntityId", nextEntityId)
        put("settlers", JSONArray(settlers.map { it.toJson() }))
        put("resources", JSONArray(resources.map { it.toJson() }))
        put("structures", JSONArray(structures.map { it.toJson() }))
        put("wildlife", JSONArray(wildlife.map { it.toJson() }))
        put("villages", JSONArray(villages.map { it.toJson() }))
        put("kingdoms", JSONArray(kingdoms.map { it.toJson() }))
        put("mysterySites", JSONArray(mysterySites.map { it.toJson() }))
        put("predatorDens", JSONArray(predatorDens.map { it.toJson() }))
        put("wildfires", JSONArray(wildfires.map { it.toJson() }))
        put("chronicle", chronicle.toJson())
        activeEvent?.let { put("activeEvent", it.toJson()) }
        put("eventCooldownDays", eventCooldownDays)
        val pathArr = JSONArray()
        for (i in footpaths.indices) {
            if (footpaths[i] > 1) {
                pathArr.put(i)
                pathArr.put(footpaths[i].toInt())
            }
        }
        put("footpathsSparse", pathArr)
    }

    @Synchronized
    fun importStateJson(root: JSONObject) {
        val loadedCfg = WorldConfig.fromJson(root.getJSONObject("config"))
        generateNewWorld(loadedCfg)

        lastSavedAtMs = root.optLong("savedAtMs", 0L)
        totalSimSeconds = root.optDouble("totalSimSeconds", 15.0)
        currentYear = root.optInt("currentYear", 1)
        currentDay = root.optInt("currentDay", 1)
        timeOfDay = root.optDouble("timeOfDay", 0.25).toFloat()
        currentSeason = runCatching { Season.valueOf(root.optString("currentSeason")) }.getOrDefault(Season.SUBUR)
        currentWeather = runCatching { WeatherType.valueOf(root.optString("currentWeather")) }.getOrDefault(WeatherType.CERAH)
        temperatureC = root.optInt("temperatureC", 29)
        civStage = runCatching { CivStage.valueOf(root.optString("civStage")) }.getOrDefault(CivStage.NOMAD)
        dynastyNumber = root.optInt("dynastyNumber", 0)
        dynastyName = root.optString("dynastyName", "")
        dynastyStartYear = root.optInt("dynastyStartYear", currentYear)
        nextEntityId = root.optInt("nextEntityId", 100)
        lastAutoSaveYear = currentYear

        settlers.clear()
        root.optJSONArray("settlers")?.let { arr ->
            for (i in 0 until arr.length()) settlers.add(Settler.fromJson(arr.getJSONObject(i)))
        }
        resources.clear()
        root.optJSONArray("resources")?.let { arr ->
            for (i in 0 until arr.length()) resources.add(ResourceNode.fromJson(arr.getJSONObject(i)))
        }
        structures.clear()
        root.optJSONArray("structures")?.let { arr ->
            for (i in 0 until arr.length()) structures.add(Structure.fromJson(arr.getJSONObject(i)))
        }
        wildlife.clear()
        root.optJSONArray("wildlife")?.let { arr ->
            for (i in 0 until arr.length()) wildlife.add(Wildlife.fromJson(arr.getJSONObject(i)))
        }
        root.optJSONArray("villages")?.let { arr ->
            if (arr.length() > 0) {
                villages.clear()
                for (i in 0 until arr.length()) villages.add(VillageInfo.fromJson(arr.getJSONObject(i)))
            }
        }
        wildfires.clear()
        floatingIcons.clear()
        particles.clear()
        root.optJSONArray("wildfires")?.let { arr ->
            for (i in 0 until arr.length()) wildfires.add(FireSpot.fromJson(arr.getJSONObject(i)))
        }
        root.optJSONObject("chronicle")?.let { chronicle.loadFromJson(it) }
        activeEvent = root.optJSONObject("activeEvent")?.let { ActiveWorldEvent.fromJson(it) }
        eventCooldownDays = root.optInt("eventCooldownDays", 5)
        if (chronicle.yearlyHistory.isEmpty()) recordCurrentYearMetrics()

        footpaths.fill(0)
        root.optJSONArray("footpathsSparse")?.let { arr ->
            var i = 0
            while (i + 1 < arr.length()) {
                val idx = arr.getInt(i)
                val v = arr.getInt(i + 1)
                if (idx in footpaths.indices) footpaths[idx] = v.toByte()
                i += 2
            }
        }

        kingdoms.clear()
        root.optJSONArray("kingdoms")?.let { arr ->
            for (i in 0 until arr.length()) kingdoms.add(KingdomInfo.fromJson(arr.getJSONObject(i)))
        }
        val loadedSites = root.optJSONArray("mysterySites")
        if (loadedSites != null && loadedSites.length() > 0) {
            mysterySites.clear()
            for (i in 0 until loadedSites.length()) mysterySites.add(MysterySite.fromJson(loadedSites.getJSONObject(i)))
        }
        val loadedDens = root.optJSONArray("predatorDens")
        if (loadedDens != null) {
            predatorDens.clear()
            for (i in 0 until loadedDens.length()) predatorDens.add(PredatorDen.fromJson(loadedDens.getJSONObject(i)))
        }

        // Bina semula sempadan sungai, bioma, tapak misteri (jika save lama) & alihkan binaan save lama keluar dari sungai
        computeRiverBounds()
        generateBiomesGrid(gridSize)
        val upgradeRng = Random(config.seedToLong() xor 0x5A3CL)
        if (resources.none { it.type == ResourceType.BIJIH_LOGAM }) {
            spawnBiomeNodes(ResourceType.BIJIH_LOGAM, BiomeType.BUKIT_BERBATU, (gridSize * 0.14f).toInt().coerceIn(12, 42), 5, upgradeRng)
        }
        if (mysterySites.isEmpty()) {
            val v1 = villages.firstOrNull()
            spawnMysterySites(upgradeRng, v1?.centerX ?: (gridSize / 2f), v1?.centerY ?: (gridSize / 2f))
        }
        if (loadedDens == null && predatorDens.isEmpty()) {
            val v1 = villages.firstOrNull()
            spawnPredatorDens(upgradeRng, v1?.centerX ?: (gridSize / 2f), v1?.centerY ?: (gridSize / 2f))
        }
        NativeSimBridge.setTerrain(gridSize, terrain)
        cleanupScatteredBridges()
        sanitizeStructuresAndSettlersOutOfWater()
        reorganizeStrayBuildings()
        reorganizeScatteredFences()
        perimeterFenceSlotCache.clear()
        rebuildSettlerIndex()
        markStructuresDirty(fenceAffected = true)
        npcCount = 0
        npcAiCursor = 0
        syncAmbientNpcs()
    }
}
