package com.muzrc.unscripted.engine

import java.security.SecureRandom
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Penjana nombor rawak pantas (Xorshift64*) tanpa kunci kriptografi setiap tick.
 * Biji benih awal (seed) tetap dijana secara selamat daripada SecureRandom sekali sahaja.
 */
class FastRng(seed: Long = SecureRandom().nextLong()) {
    private var state: Long = if (seed == 0L) 0x5E3779B97F4A7C15L else seed
    private var hasSpareGaussian: Boolean = false
    private var spareGaussian: Double = 0.0

    private fun nextLongRaw(): Long {
        var x = state
        x = x xor (x ushr 12)
        x = x xor (x shl 25)
        x = x xor (x ushr 27)
        state = x
        return x * 0x2545F4914F6CDD1DL
    }

    fun nextInt(bound: Int): Int {
        if (bound <= 1) return 0
        return ((nextLongRaw() ushr 1) % bound.toLong()).toInt()
    }

    fun nextFloat(): Float = ((nextLongRaw() ushr 40).toInt()) * (1f / 16777216f)

    fun nextBoolean(): Boolean = (nextLongRaw() and 1L) != 0L

    fun nextGaussian(): Double {
        if (hasSpareGaussian) {
            hasSpareGaussian = false
            return spareGaussian
        }
        var u1: Double
        do {
            u1 = ((nextLongRaw() ushr 11).toDouble()) / 9007199254740992.0
        } while (u1 <= 1e-12)
        val u2 = ((nextLongRaw() ushr 11).toDouble()) / 9007199254740992.0
        val mag = sqrt(-2.0 * ln(u1))
        val angle = 6.283185307179586 * u2
        spareGaussian = mag * kotlin.math.sin(angle)
        hasSpareGaussian = true
        return mag * cos(angle)
    }
}

data class RustWorldSummary(
    val currentYear: Int,
    val currentDay: Int,
    val currentSeasonOrdinal: Int,
    val currentWeatherOrdinal: Int,
    val temperatureC: Int,
    val civStageOrdinal: Int,
    val dynastyNumber: Int,
    val settlerCount: Int,
    val resourceCount: Int,
    val structureCount: Int,
    val wildlifeCount: Int,
    val villageCount: Int,
    val wildfireCount: Int,
    val activeEventOrdinal: Int,
    val queuedEventsCount: Int,
    val gridCols: Int,
    val timeOfDay: Float,
    val activeEventRemainingSec: Float,
    val activeEventX: Float,
    val activeEventY: Float
)

data class RustSimEvent(
    val year: Int,
    val day: Int,
    val code: Int,
    val importance: Int,
    val actorId: Int,
    val targetId: Int,
    val extra1: Int,
    val extra2: Int,
    val x: Float,
    val y: Float
)

object RustEventCode {
    const val NEW_YEAR = 1
    const val WILDFIRE_STARTED = 2
    const val WILDFIRE_EXTINGUISHED = 3
    const val WORLD_EVENT_STARTED = 4
    const val WORLD_EVENT_ENDED = 5
    const val SEASON_DROUGHT_ENDED = 6
    const val CRAFT_DISCOVERED = 7
    const val STRUCT_BUILT = 8
    const val SETTLER_BORN = 9
    const val SETTLER_DIED = 10
    const val STAGE_CHANGED = 11
    const val STRUCT_UPGRADED = 12
    const val STRUCT_COLLAPSED = 13
    const val SAPLING_MATURED = 14
    const val BRIDGE_COMPLETED = 15
    const val RESOURCE_HARVESTED = 16
    const val MYSTERY_SPOTTED = 17
    const val MYSTERY_DISCOVERED = 18
    const val DEN_SPOTTED = 19
    const val DEN_DESTROYED = 20
    const val PREDATOR_SLAIN = 21
    const val PREDATOR_REPELLED = 22
    const val PREY_HUNTED = 23
    const val SETTLER_HEALED = 24
    const val SNAKE_BITE = 25
    const val CROP_HARVESTED = 26
    const val CRAFT_LEARNED = 27
    const val MARRIAGE = 28
    const val CROSS_VILLAGE_MARRIAGE = 29
    const val CHIEF_ELECTED = 30
    const val BARTER = 31
    const val MIGRATION_STARTED = 32
    const val CARAVAN_STARTED = 33
    const val CARAVAN_ARRIVED = 34
    const val INHERITANCE = 35
    const val CONTAGION = 36
    const val RAID_STARTED = 37
    const val RAID_BATTLE = 38
    const val RAID_STOLEN = 39
    const val KINGDOM_FOUNDED = 40
    const val KINGDOM_JOINED = 41
    const val CAPITAL_SHIFTED = 42
    const val FESTIVAL_STARTED = 43
    const val DYNASTY_CHANGED = 44
    const val STAGE_COLLAPSED = 45
}

data class RustPullCounts(
    val settlers: Int,
    val resources: Int,
    val structures: Int,
    val wildlife: Int,
    val villages: Int,
    val wildfires: Int,
    val sites: Int,
    val dens: Int,
    val kingdoms: Int,
    val footpathNonZero: Int,
    val bridgeIds: Int,
    val relations: Int
)

data class RustWorldMeta(
    val currentYear: Int,
    val currentDay: Int,
    val currentSeasonOrdinal: Int,
    val currentWeatherOrdinal: Int,
    val temperatureC: Int,
    val civStageOrdinal: Int,
    val dynastyNumber: Int,
    val dynastyClanId: Int,
    val dynastyStartYear: Int,
    val eventCooldownDays: Int,
    val nextEntityId: Int,
    val totalBirths: Int,
    val totalDeaths: Int,
    val recentDeathsDecade: Int,
    val firstCraftsMask: Int,
    val firstStructsMask: Int,
    val stageDeclineYears: Int,
    val lastEvaluatedYear: Int,
    val activeEventOrdinal: Int,
    val queuedEventsCount: Int,
    val headlessMode: Boolean,
    val totalSimSeconds: Double,
    val timeOfDay: Float,
    val activeEventRemainingSec: Float,
    val activeEventMaxDurationSec: Float,
    val activeEventX: Float,
    val activeEventY: Float
)

data class RustSocialStats(
    val livingPopulation: Int,
    val totalBirths: Int,
    val totalDeaths: Int,
    val villageCount: Int,
    val kingdomCount: Int,
    val civStageOrdinal: Int,
    val dynastyNumber: Int,
    val activeFestivals: Int,
    val marriedCount: Int,
    val pregnantCount: Int
)

data class RustBrainStats(
    val livingSettlers: Int,
    val totalDeaths: Int,
    val spottedMysterySites: Int,
    val discoveredMysterySites: Int,
    val spottedPredatorDens: Int,
    val activePredatorDens: Int
)

/**
 * Jambatan JNI ke teras natif Rust (libunscripted_native.so).
 * Jika pustaka .so belum dibina secara tempatan, enjin jatuh balik secara automatik ke Kotlin tanpa crash.
 */
object NativeSimBridge {
    private const val ITEM_COUNT = 29
    const val SETTLER_INT_STRIDE = 26
    const val SETTLER_FLOAT_STRIDE = 19
    private const val EVENT_INT_STRIDE = 8
    private const val EVENT_FLOAT_STRIDE = 2

    // Fasa R8: Penimbal boleh kitar semula (elak alokasi array pada setiap frame 60fps)
    private var drainIntsBuf = IntArray(256 * EVENT_INT_STRIDE)
    private var drainFloatsBuf = FloatArray(256 * EVENT_FLOAT_STRIDE)
    private val pullCountsBuf = IntArray(12)
    private val pullMetaIntsBuf = IntArray(21)
    private val pullMetaDoublesBuf = DoubleArray(1)
    private val pullMetaFloatsBuf = FloatArray(5)

    @Volatile
    var isAvailable: Boolean = false
        private set

    @Volatile
    var rustEngineVersion: Int = 0
        private set

    init {
        isAvailable = try {
            System.loadLibrary("unscripted_native")
            val ok = nativePing() == 1
            if (ok) {
                rustEngineVersion = runCatching { nativeEngineVersion() }.getOrDefault(0)
            }
            ok
        } catch (_: Throwable) {
            false
        }
    }

    // --- Fungsi JNI sedia ada (Fasa terdahulu — kekal 100% serasi) ---

    @JvmStatic
    external fun nativePing(): Int

    @JvmStatic
    external fun nativeSetTerrain(gridSize: Int, terrain: ByteArray): Boolean

    @JvmStatic
    external fun nativeComputeSettlerAuras(
        settlerCount: Int,
        sx: FloatArray,
        sy: FloatArray,
        structCount: Int,
        stX: FloatArray,
        stY: FloatArray,
        stType: IntArray,
        stFuel: FloatArray,
        outFlags: IntArray
    ): Boolean

    @JvmStatic
    external fun nativeStepSettlersMove(
        count: Int,
        dt: Float,
        gridSize: Int,
        bridgeCount: Int,
        brX: FloatArray,
        brY: FloatArray,
        crossingCount: Int,
        crX: FloatArray,
        crNy: FloatArray,
        crSy: FloatArray,
        sx: FloatArray,
        sy: FloatArray,
        tx: FloatArray,
        ty: FloatArray,
        speed: FloatArray,
        arrive: FloatArray,
        flags: IntArray,
        anim: FloatArray,
        outStatus: ByteArray
    ): Boolean

    @JvmStatic
    external fun nativeStepWildlife(
        count: Int,
        dt: Float,
        gridSize: Int,
        wx: FloatArray,
        wy: FloatArray,
        wtx: FloatArray,
        wty: FloatArray,
        wPred: ByteArray,
        defCount: Int,
        defX: FloatArray,
        defY: FloatArray,
        defR2: FloatArray
    ): Boolean

    // --- Fungsi JNI baharu (Fasa R1: Asas Memori Padat & WorldState Rust) ---

    @JvmStatic
    external fun nativeEngineVersion(): Int

    @JvmStatic
    external fun nativeInitWorldState(
        headerInts: IntArray,
        seed: Long,
        totalSimSeconds: Double,
        terrain: ByteArray,
        biomes: ByteArray,
        footpaths: ByteArray
    ): Boolean

    @JvmStatic
    external fun nativeSyncSettlers(
        count: Int,
        ints: IntArray,
        floats: FloatArray,
        inventories: IntArray
    ): Boolean

    @JvmStatic
    external fun nativeSyncWorldEntities(
        resCount: Int,
        resInts: IntArray,
        resFloats: FloatArray,
        stCount: Int,
        stInts: IntArray,
        stFloats: FloatArray,
        wlCount: Int,
        wlInts: IntArray,
        wlFloats: FloatArray,
        vilCount: Int,
        vilInts: IntArray,
        vilFloats: FloatArray,
        fireCount: Int,
        fireInts: IntArray,
        fireFloats: FloatArray
    ): Boolean

    @JvmStatic
    external fun nativeStepEnvironment(dt: Float, steps: Int): Boolean

    @JvmStatic
    external fun nativeGetWorldSummary(outInts: IntArray, outFloats: FloatArray): Boolean

    @JvmStatic
    external fun nativeDrainEvents(
        maxEvents: Int,
        outInts: IntArray,
        outFloats: FloatArray
    ): Int

    // --- Fungsi JNI baharu (Fasa R2: Ekonomi Alam, Kraf MaterialTag & Binaan Organik) ---

    @JvmStatic
    external fun nativeStepEconomy(dt: Float, steps: Int): Boolean

    @JvmStatic
    external fun nativeCanCraftByTags(settlerIdx: Int, itemOrdinal: Int, nearWorkshop: Boolean): Boolean

    @JvmStatic
    external fun nativeTryCraftItem(settlerIdx: Int, itemOrdinal: Int, nearWorkshop: Boolean): Boolean

    @JvmStatic
    external fun nativeTryBuildStructure(settlerIdx: Int, structOrdinal: Int): Boolean

    @JvmStatic
    external fun nativeGetBridgeCrossingCount(): Int

    // --- Fungsi JNI baharu (Fasa R3: Otak Penduduk, 7 Meter, Pertempuran & Penerokaan Tanpa GPS) ---

    @JvmStatic
    external fun nativeSyncSitesAndKingdoms(
        siteCount: Int,
        siteInts: IntArray,
        siteMasks: IntArray,
        siteFloats: FloatArray,
        denCount: Int,
        denInts: IntArray,
        denFloats: FloatArray,
        kingCount: Int,
        kingInts: IntArray
    ): Boolean

    @JvmStatic
    external fun nativeStepBrain(dt: Float, steps: Int): Boolean

    @JvmStatic
    external fun nativeGetBrainStats(outInts: IntArray): Boolean

    // --- Fungsi JNI baharu (Fasa R4: Sosial, Genetik, Politik, CivStage Dua Hala & Tick Penuh Pure Micro) ---

    @JvmStatic
    external fun nativeStepSocial(dt: Float, steps: Int): Boolean

    @JvmStatic
    external fun nativeStepFullTick(dt: Float, steps: Int): Boolean

    @JvmStatic
    external fun nativeGetSocialStats(outInts: IntArray): Boolean

    // --- Fungsi JNI baharu (Fasa R5: Penyelarasan Penuh Dua Hala Rust <-> Kotlin) ---

    @JvmStatic
    external fun nativeSyncWorldMeta(metaInts: IntArray, metaFloats: FloatArray): Boolean

    @JvmStatic
    external fun nativeSetHeadlessMode(enabled: Boolean): Boolean

    @JvmStatic
    external fun nativeSyncRelations(
        count: Int,
        ownerIds: IntArray,
        targetIds: IntArray,
        values: FloatArray,
        kinds: ByteArray
    ): Boolean

    @JvmStatic
    external fun nativeGetPullCounts(outInts: IntArray): Boolean

    @JvmStatic
    external fun nativePullWorldMeta(
        outInts: IntArray,
        outDoubles: DoubleArray,
        outFloats: FloatArray
    ): Boolean

    @JvmStatic
    external fun nativePullSettlers(
        outInts: IntArray,
        outFloats: FloatArray,
        outInv: IntArray
    ): Int

    @JvmStatic
    external fun nativePullRelations(
        outOwners: IntArray,
        outTargets: IntArray,
        outValues: FloatArray,
        outKinds: ByteArray
    ): Int

    @JvmStatic
    external fun nativePullWorldEntities(
        resInts: IntArray,
        resFloats: FloatArray,
        stInts: IntArray,
        stFloats: FloatArray,
        wlInts: IntArray,
        wlFloats: FloatArray,
        vilInts: IntArray,
        vilFloats: FloatArray,
        fireInts: IntArray,
        fireFloats: FloatArray,
        siteInts: IntArray,
        siteMasks: IntArray,
        siteFloats: FloatArray,
        denInts: IntArray,
        denFloats: FloatArray,
        kingInts: IntArray
    ): Boolean

    @JvmStatic
    external fun nativePullBridgeAndFootpaths(
        outBridgeIds: IntArray,
        outFpIdx: IntArray,
        outFpVal: ByteArray
    ): Boolean

    @JvmStatic
    external fun nativePullDynamicEntities(
        wlInts: IntArray,
        wlFloats: FloatArray,
        fireInts: IntArray,
        fireFloats: FloatArray
    ): Boolean

    // --- Pembungkus selamat sedia ada ---

    fun setTerrain(gridSize: Int, terrain: ByteArray) {
        if (!isAvailable) return
        try {
            nativeSetTerrain(gridSize, terrain)
        } catch (_: Throwable) {
            isAvailable = false
        }
    }

    fun computeSettlerAuras(
        settlerCount: Int,
        sx: FloatArray,
        sy: FloatArray,
        structCount: Int,
        stX: FloatArray,
        stY: FloatArray,
        stType: IntArray,
        stFuel: FloatArray,
        outFlags: IntArray
    ): Boolean {
        if (!isAvailable) return false
        return try {
            nativeComputeSettlerAuras(settlerCount, sx, sy, structCount, stX, stY, stType, stFuel, outFlags)
        } catch (_: Throwable) {
            isAvailable = false
            false
        }
    }

    fun stepSettlersMove(
        count: Int,
        dt: Float,
        gridSize: Int,
        bridgeCount: Int,
        brX: FloatArray,
        brY: FloatArray,
        crossingCount: Int,
        crX: FloatArray,
        crNy: FloatArray,
        crSy: FloatArray,
        sx: FloatArray,
        sy: FloatArray,
        tx: FloatArray,
        ty: FloatArray,
        speed: FloatArray,
        arrive: FloatArray,
        flags: IntArray,
        anim: FloatArray,
        outStatus: ByteArray
    ): Boolean {
        if (!isAvailable) return false
        return try {
            nativeStepSettlersMove(
                count, dt, gridSize,
                bridgeCount, brX, brY,
                crossingCount, crX, crNy, crSy,
                sx, sy, tx, ty, speed, arrive, flags, anim, outStatus
            )
        } catch (_: Throwable) {
            isAvailable = false
            false
        }
    }

    fun stepWildlife(
        count: Int,
        dt: Float,
        gridSize: Int,
        wx: FloatArray,
        wy: FloatArray,
        wtx: FloatArray,
        wty: FloatArray,
        wPred: ByteArray,
        defCount: Int,
        defX: FloatArray,
        defY: FloatArray,
        defR2: FloatArray
    ): Boolean {
        if (!isAvailable) return false
        return try {
            nativeStepWildlife(
                count, dt, gridSize,
                wx, wy, wtx, wty, wPred,
                defCount, defX, defY, defR2
            )
        } catch (_: Throwable) {
            isAvailable = false
            false
        }
    }

    // --- Pembungkus Fasa R1 (Segerak Penuh Dunia -> Memori Padat Rust) ---

    fun syncFullWorldToRust(engine: WorldEngine): Boolean {
        if (!isAvailable || rustEngineVersion < 7) return false
        return try {
            val headerInts = intArrayOf(
                engine.gridSize,
                engine.maxSettlerCap,
                engine.config.terrainPreset.ordinal,
                engine.config.weatherPreset.ordinal,
                engine.config.wildlifePreset.ordinal,
                engine.config.daysPerYear,
                engine.config.adultAge,
                engine.currentYear,
                engine.currentDay,
                engine.currentSeason.ordinal,
                engine.currentWeather.ordinal,
                engine.temperatureC,
                engine.civStage.ordinal,
                engine.dynastyNumber,
                engine.dynastyStartYear,
                engine.eventCooldownDaysPublic,
                engine.peekNextEntityId()
            )
            val initOk = nativeInitWorldState(
                headerInts = headerInts,
                seed = engine.config.seedToLong(),
                totalSimSeconds = engine.totalSimSeconds,
                terrain = engine.terrain,
                biomes = engine.biomes,
                footpaths = engine.footpaths
            )
            if (!initOk) return false

            val settlers = engine.settlers
            val sCount = settlers.size
            val sInts = IntArray(sCount * SETTLER_INT_STRIDE)
            val sFloats = FloatArray(sCount * SETTLER_FLOAT_STRIDE)
            val sInvs = IntArray(sCount * ITEM_COUNT)

            for (i in 0 until sCount) {
                val s = settlers[i]
                val io = i * SETTLER_INT_STRIDE
                val fo = i * SETTLER_FLOAT_STRIDE
                val vo = i * ITEM_COUNT

                var traitsMask = 0
                for (t in s.traits) traitsMask = traitsMask or (1 shl t.ordinal)
                var craftsMask = 0
                for (c in s.knownCrafts) if (c.ordinal < 32) craftsMask = craftsMask or (1 shl c.ordinal)
                var structsMask = 0
                for (st in s.knownStructures) if (st.ordinal < 32) structsMask = structsMask or (1 shl st.ordinal)

                var flags = 0
                if (s.isAlive) flags = flags or 1
                if (s.traitsLocked) flags = flags or 2
                if (s.isChief) flags = flags or 4

                val packedStats = (s.huntsCompleted.coerceIn(0, 1023)) or
                    (s.craftsCreated.coerceIn(0, 1023) shl 10) or
                    (s.healsGiven.coerceIn(0, 1023) shl 20)

                sInts[io] = s.id
                sInts[io + 1] = s.gender.ordinal
                sInts[io + 2] = s.generation
                sInts[io + 3] = s.iq
                sInts[io + 4] = traitsMask
                sInts[io + 5] = craftsMask
                sInts[io + 6] = structsMask
                sInts[io + 7] = s.equippedTool?.ordinal ?: -1
                sInts[io + 8] = s.ailment.ordinal
                sInts[io + 9] = flags
                sInts[io + 10] = s.currentAction.ordinal
                sInts[io + 11] = s.villageId
                sInts[io + 12] = s.spouseId ?: -1
                sInts[io + 13] = s.parentIds.getOrNull(0) ?: -1
                sInts[io + 14] = s.parentIds.getOrNull(1) ?: -1
                sInts[io + 15] = s.targetNodeId ?: -1
                sInts[io + 16] = s.targetStructureId ?: -1
                sInts[io + 17] = s.targetWildlifeId ?: -1
                sInts[io + 18] = s.targetSettlerId ?: -1
                sInts[io + 19] = packedStats
                sInts[io + 20] = s.clanName.hashCode().let { if (it == 0) s.id else it }
                sInts[io + 21] = engine.causeCodeFromString(s.causeOfDeath)
                sInts[io + 22] = s.caravanTargetVillageId ?: -1
                sInts[io + 23] = s.expeditionSiteId ?: -1
                sInts[io + 24] = s.targetDenId ?: -1
                sInts[io + 25] = if (s.countItem(ItemType.KENDI_AIR) > 0) {
                    s.flaskWater.coerceIn(0, Settler.MAX_FLASK_WATER)
                } else {
                    0
                }

                sFloats[fo] = s.ageYears
                sFloats[fo + 1] = s.x
                sFloats[fo + 2] = s.y
                sFloats[fo + 3] = s.targetX
                sFloats[fo + 4] = s.targetY
                sFloats[fo + 5] = s.animPhase
                sFloats[fo + 6] = s.thirst
                sFloats[fo + 7] = s.hunger
                sFloats[fo + 8] = s.energy
                sFloats[fo + 9] = s.bodyTemp
                sFloats[fo + 10] = s.health
                sFloats[fo + 11] = s.morale
                sFloats[fo + 12] = s.curiosity
                sFloats[fo + 13] = s.ailmentSeverity
                sFloats[fo + 14] = s.pregnancyTimer
                sFloats[fo + 15] = s.childhoodUpbringingScore
                sFloats[fo + 16] = s.decisionCooldown
                sFloats[fo + 17] = s.migrationTargetX
                sFloats[fo + 18] = s.migrationTargetY

                for ((item, qty) in s.inventory) {
                    val idx = item.ordinal
                    if (idx in 0 until ITEM_COUNT && qty > 0) {
                        sInvs[vo + idx] = qty
                    }
                }
            }

            if (!nativeSyncSettlers(sCount, sInts, sFloats, sInvs)) return false

            val res = engine.resources
            val rInts = IntArray(res.size * 4)
            val rFloats = FloatArray(res.size * 3)
            for (i in res.indices) {
                val r = res[i]
                rInts[i * 4] = r.id
                rInts[i * 4 + 1] = r.type.ordinal
                rInts[i * 4 + 2] = r.amount
                rInts[i * 4 + 3] = r.maxAmount
                rFloats[i * 3] = r.x
                rFloats[i * 3 + 1] = r.y
                rFloats[i * 3 + 2] = r.regrowTimer
            }

            val structs = engine.structures
            val stInts = IntArray(structs.size * 5)
            val stFloats = FloatArray(structs.size * 5)
            for (i in structs.indices) {
                val st = structs[i]
                stInts[i * 5] = st.id
                stInts[i * 5 + 1] = st.type.ordinal
                stInts[i * 5 + 2] = st.storedFood
                stInts[i * 5 + 3] = st.ownerId ?: -1
                stInts[i * 5 + 4] = st.villageId
                stFloats[i * 5] = st.x
                stFloats[i * 5 + 1] = st.y
                stFloats[i * 5 + 2] = st.durability
                stFloats[i * 5 + 3] = st.fuel
                stFloats[i * 5 + 4] = st.cropProgress
            }

            val wl = engine.wildlife
            val wInts = IntArray(wl.size * 2)
            val wFloats = FloatArray(wl.size * 7)
            for (i in wl.indices) {
                val w = wl[i]
                wInts[i * 2] = w.id
                wInts[i * 2 + 1] = w.kind.ordinal
                wFloats[i * 7] = w.x
                wFloats[i * 7 + 1] = w.y
                wFloats[i * 7 + 2] = w.targetX
                wFloats[i * 7 + 3] = w.targetY
                wFloats[i * 7 + 4] = w.health
                wFloats[i * 7 + 5] = w.hunger
                wFloats[i * 7 + 6] = w.aiTimer
            }

            val vils = engine.villages
            val vInts = IntArray(vils.size * 4)
            val vFloats = FloatArray(vils.size * 3)
            for (i in vils.indices) {
                val v = vils[i]
                vInts[i * 4] = v.id
                vInts[i * 4 + 1] = v.foundedYear
                vInts[i * 4 + 2] = v.chiefId ?: -1
                vInts[i * 4 + 3] = v.kingdomId ?: -1
                vFloats[i * 3] = v.centerX
                vFloats[i * 3 + 1] = v.centerY
                vFloats[i * 3 + 2] = v.festivalTimer
            }

            val fires = engine.wildfires
            val fInts = IntArray(fires.size)
            val fFloats = FloatArray(fires.size * 4)
            for (i in fires.indices) {
                val f = fires[i]
                fInts[i] = f.id
                fFloats[i * 4] = f.x
                fFloats[i * 4 + 1] = f.y
                fFloats[i * 4 + 2] = f.intensity
                fFloats[i * 4 + 3] = f.lifeSec
            }

            val entOk = nativeSyncWorldEntities(
                res.size, rInts, rFloats,
                structs.size, stInts, stFloats,
                wl.size, wInts, wFloats,
                vils.size, vInts, vFloats,
                fires.size, fInts, fFloats
            )
            if (!entOk) return false
            if (rustEngineVersion >= 3 && !syncSitesAndKingdomsToRust(engine)) {
                return false
            }
            if (rustEngineVersion >= 5) {
                if (!syncWorldMetaToRust(engine)) return false
                if (!syncRelationsToRust(engine)) return false
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun stepRustEnvironment(dt: Float, steps: Int = 1): Boolean {
        if (!isAvailable || rustEngineVersion < 1) return false
        return try {
            nativeStepEnvironment(dt, steps)
        } catch (_: Throwable) {
            false
        }
    }

    fun getRustWorldSummary(): RustWorldSummary? {
        if (!isAvailable || rustEngineVersion < 1) return null
        return try {
            val ints = IntArray(16)
            val floats = FloatArray(4)
            if (!nativeGetWorldSummary(ints, floats)) return null
            RustWorldSummary(
                currentYear = ints[0],
                currentDay = ints[1],
                currentSeasonOrdinal = ints[2],
                currentWeatherOrdinal = ints[3],
                temperatureC = ints[4],
                civStageOrdinal = ints[5],
                dynastyNumber = ints[6],
                settlerCount = ints[7],
                resourceCount = ints[8],
                structureCount = ints[9],
                wildlifeCount = ints[10],
                villageCount = ints[11],
                wildfireCount = ints[12],
                activeEventOrdinal = ints[13],
                queuedEventsCount = ints[14],
                gridCols = ints[15],
                timeOfDay = floats[0],
                activeEventRemainingSec = floats[1],
                activeEventX = floats[2],
                activeEventY = floats[3]
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun drainRustEvents(maxEvents: Int = 256): List<RustSimEvent> {
        if (!isAvailable || rustEngineVersion < 1 || maxEvents <= 0) return emptyList()
        return try {
            val needInts = maxEvents * EVENT_INT_STRIDE
            if (drainIntsBuf.size < needInts) {
                drainIntsBuf = IntArray(needInts)
                drainFloatsBuf = FloatArray(maxEvents * EVENT_FLOAT_STRIDE)
            }
            val ints = drainIntsBuf
            val floats = drainFloatsBuf
            val count = nativeDrainEvents(maxEvents, ints, floats)
            if (count <= 0) return emptyList()
            val out = ArrayList<RustSimEvent>(count)
            for (i in 0 until count) {
                val io = i * EVENT_INT_STRIDE
                val fo = i * EVENT_FLOAT_STRIDE
                out.add(
                    RustSimEvent(
                        year = ints[io],
                        day = ints[io + 1],
                        code = ints[io + 2],
                        importance = ints[io + 3],
                        actorId = ints[io + 4],
                        targetId = ints[io + 5],
                        extra1 = ints[io + 6],
                        extra2 = ints[io + 7],
                        x = floats[fo],
                        y = floats[fo + 1]
                    )
                )
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    // --- Pembungkus Fasa R2 (Ekonomi Alam, Kraf MaterialTag & Binaan Organik dalam Rust) ---

    fun stepRustEconomy(dt: Float, steps: Int = 1): Boolean {
        if (!isAvailable || rustEngineVersion < 2) return false
        return try {
            nativeStepEconomy(dt, steps)
        } catch (_: Throwable) {
            false
        }
    }

    fun canRustCraftByTags(settlerIdx: Int, item: ItemType, nearWorkshop: Boolean = false): Boolean {
        if (!isAvailable || rustEngineVersion < 2) return false
        return try {
            nativeCanCraftByTags(settlerIdx, item.ordinal, nearWorkshop)
        } catch (_: Throwable) {
            false
        }
    }

    fun tryRustCraftItem(settlerIdx: Int, item: ItemType, nearWorkshop: Boolean = false): Boolean {
        if (!isAvailable || rustEngineVersion < 2) return false
        return try {
            nativeTryCraftItem(settlerIdx, item.ordinal, nearWorkshop)
        } catch (_: Throwable) {
            false
        }
    }

    fun tryRustBuildStructure(settlerIdx: Int, type: StructureType): Boolean {
        if (!isAvailable || rustEngineVersion < 2) return false
        return try {
            nativeTryBuildStructure(settlerIdx, type.ordinal)
        } catch (_: Throwable) {
            false
        }
    }

    fun getRustBridgeCrossingCount(): Int {
        if (!isAvailable || rustEngineVersion < 2) return 0
        return try {
            nativeGetBridgeCrossingCount()
        } catch (_: Throwable) {
            0
        }
    }

    // --- Pembungkus Fasa R3 (Otak Penduduk, Pertempuran & Penerokaan Tanpa GPS dalam Rust) ---

    fun syncSitesAndKingdomsToRust(engine: WorldEngine): Boolean {
        if (!isAvailable || rustEngineVersion < 3) return false
        return try {
            val sites = engine.mysterySites
            val siteInts = IntArray(sites.size * 4)
            val siteMasks = IntArray(sites.size)
            val siteFloats = FloatArray(sites.size * 2)
            for (i in sites.indices) {
                val ms = sites[i]
                siteInts[i * 4] = ms.id
                siteInts[i * 4 + 1] = ms.type.ordinal
                siteInts[i * 4 + 2] = if (ms.discovered) 1 else 0
                siteInts[i * 4 + 3] = ms.discoveredYear
                siteMasks[i] = if (ms.discovered) -1 else ms.knownByVillagesMask
                siteFloats[i * 2] = ms.x
                siteFloats[i * 2 + 1] = ms.y
            }

            val dens = engine.predatorDens
            val denInts = IntArray(dens.size * 2)
            val denFloats = FloatArray(dens.size * 4)
            for (i in dens.indices) {
                val d = dens[i]
                denInts[i * 2] = d.id
                denInts[i * 2 + 1] = d.discoveredMask
                denFloats[i * 4] = d.x
                denFloats[i * 4 + 1] = d.y
                denFloats[i * 4 + 2] = d.hp
                denFloats[i * 4 + 3] = d.spawnCooldown
            }

            val kings = engine.kingdoms
            val kingInts = IntArray(kings.size * 3)
            for (i in kings.indices) {
                val k = kings[i]
                kingInts[i * 3] = k.id
                kingInts[i * 3 + 1] = k.capitalVillageId
                kingInts[i * 3 + 2] = k.foundedYear
            }

            nativeSyncSitesAndKingdoms(
                sites.size, siteInts, siteMasks, siteFloats,
                dens.size, denInts, denFloats,
                kings.size, kingInts
            )
        } catch (_: Throwable) {
            false
        }
    }

    fun stepRustBrain(dt: Float, steps: Int = 1): Boolean {
        if (!isAvailable || rustEngineVersion < 3) return false
        return try {
            nativeStepBrain(dt, steps)
        } catch (_: Throwable) {
            false
        }
    }

    fun getRustBrainStats(): RustBrainStats? {
        if (!isAvailable || rustEngineVersion < 3) return null
        return try {
            val out = IntArray(6)
            if (!nativeGetBrainStats(out)) return null
            RustBrainStats(
                livingSettlers = out[0],
                totalDeaths = out[1],
                spottedMysterySites = out[2],
                discoveredMysterySites = out[3],
                spottedPredatorDens = out[4],
                activePredatorDens = out[5]
            )
        } catch (_: Throwable) {
            null
        }
    }

    // --- Pembungkus Fasa R4 (Sosial, Politik, CivStage Dua Hala & Tick Penuh Pure Micro dalam Rust) ---

    fun stepRustSocial(dt: Float, steps: Int = 1): Boolean {
        if (!isAvailable || rustEngineVersion < 4) return false
        return try {
            nativeStepSocial(dt, steps)
        } catch (_: Throwable) {
            false
        }
    }

    fun stepRustFullTick(dt: Float, steps: Int = 1): Boolean {
        if (!isAvailable || rustEngineVersion < 4) return false
        return try {
            nativeStepFullTick(dt, steps)
        } catch (_: Throwable) {
            false
        }
    }

    fun getRustSocialStats(): RustSocialStats? {
        if (!isAvailable || rustEngineVersion < 4) return null
        return try {
            val out = IntArray(10)
            if (!nativeGetSocialStats(out)) return null
            RustSocialStats(
                livingPopulation = out[0],
                totalBirths = out[1],
                totalDeaths = out[2],
                villageCount = out[3],
                kingdomCount = out[4],
                civStageOrdinal = out[5],
                dynastyNumber = out[6],
                activeFestivals = out[7],
                marriedCount = out[8],
                pregnantCount = out[9]
            )
        } catch (_: Throwable) {
            null
        }
    }

    // --- Pembungkus Fasa R5 (Penyelarasan Penuh Dua Hala Rust <-> Kotlin) ---

    fun syncWorldMetaToRust(engine: WorldEngine): Boolean {
        if (!isAvailable || rustEngineVersion < 5) return false
        return try {
            var craftsMask = 0
            var structsMask = 0
            for (key in engine.chronicle.firstDiscoveries) {
                if (key.startsWith("CRAFT_")) {
                    runCatching { ItemType.valueOf(key.removePrefix("CRAFT_")) }.getOrNull()?.let {
                        if (it.ordinal < 32) craftsMask = craftsMask or (1 shl it.ordinal)
                    }
                } else if (key.startsWith("STRUCT_")) {
                    runCatching { StructureType.valueOf(key.removePrefix("STRUCT_")) }.getOrNull()?.let {
                        if (it.ordinal < 32) structsMask = structsMask or (1 shl it.ordinal)
                    }
                }
            }
            val ev = engine.activeEvent
            val metaInts = intArrayOf(
                engine.chronicle.totalBirths,
                engine.chronicle.totalDeaths,
                engine.recentDeathsDecadePublic,
                craftsMask,
                structsMask,
                engine.dynastyClanIdPublic,
                engine.stageDeclineYearsPublic,
                engine.lastEvaluatedYearPublic,
                ev?.type?.ordinal ?: -1,
                if (engine.isHeadlessMode) 1 else 0
            )
            val metaFloats = floatArrayOf(
                ev?.remainingSec ?: 0f,
                ev?.maxDurationSec ?: 0f,
                ev?.epicentreX ?: -1f,
                ev?.epicentreY ?: -1f
            )
            nativeSyncWorldMeta(metaInts, metaFloats)
        } catch (_: Throwable) {
            false
        }
    }

    fun setRustHeadlessMode(enabled: Boolean): Boolean {
        if (!isAvailable || rustEngineVersion < 5) return false
        return try {
            nativeSetHeadlessMode(enabled)
        } catch (_: Throwable) {
            false
        }
    }

    fun syncRelationsToRust(engine: WorldEngine): Boolean {
        if (!isAvailable || rustEngineVersion < 5) return false
        return try {
            var total = 0
            for (s in engine.settlers) {
                if (!s.isAlive) continue
                total += s.respectMap.size.coerceAtMost(96) + s.affinityMap.size.coerceAtMost(96)
            }
            if (total == 0) {
                return nativeSyncRelations(0, IntArray(0), IntArray(0), FloatArray(0), ByteArray(0))
            }
            val owners = IntArray(total)
            val targets = IntArray(total)
            val values = FloatArray(total)
            val kinds = ByteArray(total)
            var ptr = 0
            for (s in engine.settlers) {
                if (!s.isAlive) continue
                var rCnt = 0
                for ((tid, v) in s.respectMap) {
                    if (rCnt >= 96 || ptr >= total) break
                    owners[ptr] = s.id
                    targets[ptr] = tid
                    values[ptr] = v
                    kinds[ptr] = 0
                    ptr++
                    rCnt++
                }
                var aCnt = 0
                for ((tid, v) in s.affinityMap) {
                    if (aCnt >= 96 || ptr >= total) break
                    owners[ptr] = s.id
                    targets[ptr] = tid
                    values[ptr] = v
                    kinds[ptr] = 1
                    ptr++
                    aCnt++
                }
            }
            nativeSyncRelations(ptr, owners, targets, values, kinds)
        } catch (_: Throwable) {
            false
        }
    }

    fun getRustPullCounts(): RustPullCounts? {
        if (!isAvailable || rustEngineVersion < 5) return null
        return try {
            val c = pullCountsBuf
            if (!nativeGetPullCounts(c)) return null
            RustPullCounts(
                settlers = c[0],
                resources = c[1],
                structures = c[2],
                wildlife = c[3],
                villages = c[4],
                wildfires = c[5],
                sites = c[6],
                dens = c[7],
                kingdoms = c[8],
                footpathNonZero = c[9],
                bridgeIds = c[10],
                relations = c[11]
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun pullRustWorldMeta(): RustWorldMeta? {
        if (!isAvailable || rustEngineVersion < 5) return null
        return try {
            val ints = pullMetaIntsBuf
            val doubles = pullMetaDoublesBuf
            val floats = pullMetaFloatsBuf
            if (!nativePullWorldMeta(ints, doubles, floats)) return null
            RustWorldMeta(
                currentYear = ints[0],
                currentDay = ints[1],
                currentSeasonOrdinal = ints[2],
                currentWeatherOrdinal = ints[3],
                temperatureC = ints[4],
                civStageOrdinal = ints[5],
                dynastyNumber = ints[6],
                dynastyClanId = ints[7],
                dynastyStartYear = ints[8],
                eventCooldownDays = ints[9],
                nextEntityId = ints[10],
                totalBirths = ints[11],
                totalDeaths = ints[12],
                recentDeathsDecade = ints[13],
                firstCraftsMask = ints[14],
                firstStructsMask = ints[15],
                stageDeclineYears = ints[16],
                lastEvaluatedYear = ints[17],
                activeEventOrdinal = ints[18],
                queuedEventsCount = ints[19],
                headlessMode = ints[20] != 0,
                totalSimSeconds = doubles[0],
                timeOfDay = floats[0],
                activeEventRemainingSec = floats[1],
                activeEventMaxDurationSec = floats[2],
                activeEventX = floats[3],
                activeEventY = floats[4]
            )
        } catch (_: Throwable) {
            null
        }
    }
}
