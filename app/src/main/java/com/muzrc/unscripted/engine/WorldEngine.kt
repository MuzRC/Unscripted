package com.muzrc.unscripted.engine

import com.muzrc.unscripted.audio.SoundEngine
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class HudStats(
    val year: Int = 1,
    val day: Int = 1,
    val timeOfDay: Float = 0.25f, // 0..1 (0.25=pagi, 0.75=malam)
    val season: Season = Season.SUBUR,
    val weather: WeatherType = WeatherType.CERAH,
    val temperatureC: Int = 29,
    val population: Int = 0,
    val maxGeneration: Int = 1,
    val totalFood: Int = 0,
    val structureCount: Int = 0,
    val civStage: CivStage = CivStage.NOMAD,
    val fps: Int = 60,
    val autoThrottled: Boolean = false
)

class WorldEngine(
    var config: WorldConfig = WorldConfig(),
    private val soundEngine: SoundEngine? = null
) {
    val gridSize: Int get() = config.mapSize.gridSize

    // Lightweight terrain arrays: 0=rumput, 1=air sungai, 2=pasir/tebing, 3=batu
    lateinit var terrain: ByteArray
    // Footpath wear (0..100)
    lateinit var footpaths: ByteArray

    val settlers = mutableListOf<Settler>()
    val resources = mutableListOf<ResourceNode>()
    val structures = mutableListOf<Structure>()
    val wildlife = mutableListOf<Wildlife>()
    val chronicle = ChronicleEngine()

    private val cryptoRng = SecureRandom()
    private val brain = SettlerBrain(cryptoRng)

    // Simulation Clock (1 day = 60 sim seconds)
    var totalSimSeconds: Double = 15.0 // Mula pukul 6 pagi
    var currentYear: Int = 1
    var currentDay: Int = 1
    var timeOfDay: Float = 0.25f
    var currentSeason: Season = Season.SUBUR
    var currentWeather: WeatherType = WeatherType.CERAH
    var temperatureC: Int = 29
    var civStage: CivStage = CivStage.NOMAD

    // Runtime controls
    var speedMultiplier: Int = 1 // 0=pause, 1, 3, 10, 20
    var autoThrottled: Boolean = false
    var currentFps: Int = 60
    var lastAutoSaveYear: Int = 1
    var needsAutoSave: Boolean = false

    private var nextEntityId: Int = 1
    private var brainCursor: Int = 0
    private var recentDeathsThisDecade: Int = 0
    private var weatherCheckDay: Int = 0
    private var rainTickSoundAccum: Float = 0f

    // Name banks
    private val borneoMale = listOf("Awang", "Lajim", "Kinsung", "Matusin", "Anding", "Bansuang", "Majimbun", "Tinus", "Gundohing", "Jaimon", "Raimin", "Saiman", "Daud", "Haris")
    private val borneoFemale = listOf("Dayang", "Sitti", "Dundun", "Rumina", "Sendi", "Kintan", "Liah", "Maimun", "Rosni", "Salmah", "Jamilah", "Nadia", "Kalsum", "Mina")
    private val nusantaraMale = listOf("Arya", "Damar", "Tirta", "Bima", "Jaya", "Wira", "Tuah", "Megat", "Raden", "Bayu", "Surya", "Putra")
    private val nusantaraFemale = listOf("Kirana", "Sekar", "Ratna", "Mayang", "Melur", "Cempaka", "Lestari", "Sari", "Indah", "Dewi", "Mawar")
    private val universalMale = listOf("Kael", "Torin", "Bran", "Oren", "Dax", "Riven", "Sol", "Vane", "Draven", "Cyrus", "Milo")
    private val universalFemale = listOf("Lyra", "Mira", "Senna", "Aria", "Vera", "Talia", "Kara", "Nyla", "Rhea", "Elara")

    init {
        generateNewWorld(config)
    }

    @Synchronized
    fun generateNewWorld(newConfig: WorldConfig) {
        config = newConfig
        val n = gridSize
        terrain = ByteArray(n * n)
        footpaths = ByteArray(n * n)
        settlers.clear()
        resources.clear()
        structures.clear()
        wildlife.clear()
        chronicle.liveTicker.clear()
        chronicle.permanentBook.clear()
        chronicle.tombstones.clear()
        chronicle.firstDiscoveries.clear()
        chronicle.currentEraTitle = "Bab I: Zaman Perintis"

        totalSimSeconds = 15.0
        currentYear = 1
        currentDay = 1
        timeOfDay = 0.25f
        currentSeason = Season.SUBUR
        currentWeather = WeatherType.CERAH
        temperatureC = 29
        civStage = CivStage.NOMAD
        nextEntityId = 1
        brainCursor = 0
        recentDeathsThisDecade = 0
        weatherCheckDay = 1
        lastAutoSaveYear = 1
        needsAutoSave = false

        val mapRng = Random(config.seedToLong())

        // 1. Lukis aliran sungai melengkung prosedural merentas peta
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
                    dist <= riverHalfWidth -> 1.toByte() // Air sungai
                    dist <= riverHalfWidth + 2.2f -> 2.toByte() // Tebing pasir / tanah liat
                    config.terrainPreset == TerrainPreset.DATARAN_BERBATU && mapRng.nextFloat() < 0.08f -> 3.toByte()
                    else -> 0.toByte()
                }
            }
        }

        // 2. Tabur sumber alam ikut preset muka bumi
        val treeDensity = when (config.terrainPreset) {
            TerrainPreset.LEMBAH_SUBUR -> (n * 1.4f).toInt()
            TerrainPreset.DATARAN_BERBATU -> (n * 0.55f).toInt()
            else -> (n * 0.95f).toInt()
        }
        val berryCount = (n * 0.55f).toInt()
        val flintCount = if (config.terrainPreset == TerrainPreset.DATARAN_BERBATU) (n * 0.7f).toInt() else (n * 0.35f).toInt()
        val rotanCount = (n * 0.45f).toInt()
        val rantingCount = (n * 0.5f).toInt()
        val clayCount = (n * 0.3f).toInt()
        val herbCount = (n * 0.22f).toInt()

        spawnNodes(ResourceType.POKOK_BALAK, treeDensity, 5, mapRng, preferBank = false)
        spawnNodes(ResourceType.SEMAK_BUAH, berryCount, 4, mapRng, preferBank = false)
        spawnNodes(ResourceType.BATU_TAJAM, flintCount, 4, mapRng, preferBank = false)
        spawnNodes(ResourceType.BATU_BULAT, (flintCount * 0.6f).toInt(), 4, mapRng, preferBank = true)
        spawnNodes(ResourceType.ROTAN, rotanCount, 4, mapRng, preferBank = false)
        spawnNodes(ResourceType.RANTING, rantingCount, 5, mapRng, preferBank = false)
        spawnNodes(ResourceType.TANAH_LIAT, clayCount, 5, mapRng, preferBank = true)
        spawnNodes(ResourceType.HERBA, herbCount, 3, mapRng, preferBank = false)
        spawnNodes(ResourceType.RUMPUT_KERING, (n * 0.35f).toInt(), 4, mapRng, preferBank = false)

        // 3. Cari zon mendarat perintis yang selesa dekat tebing sungai di tengah peta
        val centerX = n / 2f
        var spawnY = n / 2f
        for (dy in -n / 3..n / 3) {
            val ty = (n / 2 + dy).coerceIn(10, n - 10)
            if (terrain[ty * n + (n / 2)] == 2.toByte()) {
                spawnY = (ty + 5).coerceIn(10, n - 10).toFloat()
                break
            }
        }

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
            val sx = (centerX + (cryptoRng.nextFloat() - 0.5f) * 10f).coerceIn(6f, n - 7f)
            val sy = (spawnY + (cryptoRng.nextFloat() - 0.5f) * 10f).coerceIn(6f, n - 7f)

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
            // Agihkan bekalan awal jika dipilih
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

        // 5. Tabur haiwan liar di sekitar peta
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
        return pool[(idx + cryptoRng.nextInt(pool.size)) % pool.size]
    }

    private fun rollIq(dist: IqDistribution): Int = when (dist) {
        IqDistribution.BELL_CURVE -> {
            val g = (cryptoRng.nextGaussian() * 14.0 + 58.0).toInt()
            g.coerceIn(20, 98)
        }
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

        // Smart Night Skip: jika waktu malam, semua tidur & tiada pemangsa dekat kem -> lajukan malam
        var effectiveSpeed = speedMultiplier.toFloat()
        if (isNight() && settlers.isNotEmpty() && settlers.all { it.currentAction == ActionType.TIDUR }) {
            effectiveSpeed = max(effectiveSpeed, 8f)
        }

        // Sub-stepping supaya kelajuan 20x tetap stabil & tidak lompat jauh
        val simDelta = (realDeltaSec.coerceAtMost(0.1f)) * effectiveSpeed
        val subSteps = if (simDelta > 0.25f) 4 else 1
        val dt = simDelta / subSteps

        repeat(subSteps) {
            updateClockAndWeather(dt)
            updateStructures(dt)
            updateSettlers(dt)
            updateWildlife(dt)
            updateResources(dt)
        }

        // Auto-Throttle anti-crash: jika satu frame kiraan terlalu lambat (>28ms), turunkan kelajuan
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        if (elapsedMs > 28.0 && speedMultiplier > 3) {
            speedMultiplier = if (speedMultiplier >= 20) 10 else 3
            autoThrottled = true
        } else if (elapsedMs < 10.0) {
            autoThrottled = false
        }

        // Bunyi hujan / unggun ambien lembut
        rainTickSoundAccum += realDeltaSec
        if (rainTickSoundAccum >= 1.2f) {
            rainTickSoundAccum = 0f
            soundEngine?.updateAmbience(
                isRaining = currentWeather == WeatherType.HUJAN,
                hasCampfire = structures.any { it.type == StructureType.UNGGUN_API && it.fuel > 5f }
            )
        }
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
            // Kitaran 4 musim tepat (6 hari setiap musim untuk nisbah 1:24)
            val seasonLen = max(1, config.daysPerYear / 4)
            currentSeason = when ((currentDay - 1) / seasonLen) {
                0 -> Season.SUBUR
                1 -> Season.KEMARAU
                2 -> Season.MONSUN
                else -> Season.DINGIN
            }
            rollDailyWeather()
        }
    }

    private fun onNewYear() {
        updateCivilizationStageAndNames()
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
                "Ringkasan Dekad Tahun $currentYear: Tamadun kini di tahap ${civStage.label} dengan ${settlers.size} jiwa hidup.",
                gridSize / 2f, gridSize / 2f, 7
            )
            recentDeathsThisDecade = 0
        }
        if (currentYear - lastAutoSaveYear >= 3) {
            lastAutoSaveYear = currentYear
            needsAutoSave = true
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

        if (currentWeather == WeatherType.HUJAN && cryptoRng.nextInt(100) < 35) {
            chronicle.recordLive(currentYear, currentDay, "Hujan lebat melanda kawasan penempatan.", gridSize / 2f, gridSize / 2f, 4)
        } else if (currentWeather == WeatherType.KEMARAU_TERIK && cryptoRng.nextInt(100) < 30) {
            chronicle.recordLive(currentYear, currentDay, "Bahang kemarau membakar padang rumput.", gridSize / 2f, gridSize / 2f, 4)
        }
    }

    private fun updateStructures(dt: Float) {
        val iterator = structures.iterator()
        while (iterator.hasNext()) {
            val st = iterator.next()
            if (st.type == StructureType.UNGGUN_API) {
                val rainDrain = if (currentWeather == WeatherType.HUJAN) 4.2f else 0.55f
                st.fuel = (st.fuel - rainDrain * dt).coerceAtLeast(0f)
                if (st.fuel <= 0f) {
                    st.durability -= 2f * dt
                }
            } else if (st.type == StructureType.PONDOK_DAUN) {
                val stormDrain = if (currentWeather == WeatherType.HUJAN) 0.55f else 0.08f
                st.durability -= stormDrain * dt
            }
            if (st.durability <= 0f && st.type != StructureType.BATU_NISAN) {
                iterator.remove()
            }
        }
    }

    private fun updateSettlers(dt: Float) {
        if (settlers.isEmpty()) return

        // Staggered Thinking: cuma 12 otak settler difikirkan pada setiap tick
        val thinkBudget = min(12, settlers.size)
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

        for (s in settlers) {
            if (!s.isAlive) continue

            s.ageYears += yearDelta
            if (s.decisionCooldown > 0f) s.decisionCooldown = (s.decisionCooldown - dt).coerceAtLeast(0f)

            // 1. Kemaskini 7 meter badan
            val thirstRate = if (currentWeather == WeatherType.KEMARAU_TERIK) 1.05f else 0.62f
            val hungerRate = if (s.currentAction == ActionType.TIDUR) 0.22f else 0.45f
            s.thirst = (s.thirst + thirstRate * dt).coerceIn(0f, 100f)
            s.hunger = (s.hunger + hungerRate * dt).coerceIn(0f, 100f)

            if (s.currentAction == ActionType.TIDUR) {
                val nearShelter = findNearestStructure(s.x, s.y, listOf(StructureType.PONDOK_KEKAL, StructureType.PONDOK_DAUN), 5f) != null
                s.energy = (s.energy + (if (nearShelter) 4.2f else 2.6f) * dt).coerceAtMost(100f)
            } else {
                s.energy = (s.energy - 0.35f * dt).coerceAtLeast(0f)
            }

            // Suhu badan
            val nearFire = findNearestStructure(s.x, s.y, listOf(StructureType.UNGGUN_API), 8f)?.let { it.fuel > 5f } == true
            val hasCoat = s.countItem(ItemType.PAKAIAN_KULIT) > 0
            val targetTemp = when {
                nearFire -> 56f
                currentWeather == WeatherType.MALAM_DINGIN && !hasCoat -> 18f
                currentWeather == WeatherType.HUJAN && !hasCoat -> 26f
                currentWeather == WeatherType.KEMARAU_TERIK -> 74f
                else -> 50f
            }
            s.bodyTemp += (targetTemp - s.bodyTemp) * 0.08f * dt

            // Kesihatan susut jika meter kritikal
            var healthDrain = 0f
            if (s.thirst >= 98f) { healthDrain += 2.6f; s.causeOfDeath = "dahaga melampau" }
            if (s.hunger >= 98f) { healthDrain += 1.8f; s.causeOfDeath = "kebuluran" }
            if (s.bodyTemp < 16f) { healthDrain += 1.4f; s.causeOfDeath = "hipotermia sejuk" }
            if (s.ageYears > 68f && cryptoRng.nextFloat() < 0.0005f * dt) {
                healthDrain += 100f
                s.causeOfDeath = "uzur usia tua"
            }

            if (healthDrain > 0f) {
                s.health = (s.health - healthDrain * dt).coerceAtLeast(0f)
            } else if (s.thirst < 50f && s.hunger < 50f && s.bodyTemp in 32f..70f) {
                s.health = (s.health + 0.45f * dt).coerceAtMost(100f)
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
                deadList.add(s)
                continue
            }

            // 2. Pergerakan 360 darjah & ukir denai tanah (footpaths)
            val dx = s.targetX - s.x
            val dy = s.targetY - s.y
            val dist = hypot(dx, dy)
            val moveSpeed = when {
                s.currentAction == ActionType.LARI -> 6.8f
                currentWeather == WeatherType.HUJAN -> 2.8f
                else -> 4.0f
            }

            if (dist > 0.6f && s.currentAction != ActionType.TIDUR) {
                val stepDist = min(dist, moveSpeed * dt)
                s.x = (s.x + (dx / dist) * stepDist).coerceIn(2f, gridSize - 3f)
                s.y = (s.y + (dy / dist) * stepDist).coerceIn(2f, gridSize - 3f)
                s.animPhase += dt * 7f

                // Tinggalkan kesan denai tanah halus
                val gx = s.x.toInt().coerceIn(0, gridSize - 1)
                val gy = s.y.toInt().coerceIn(0, gridSize - 1)
                val idx = gy * gridSize + gx
                if (terrain[idx] == 0.toByte() && footpaths[idx] < 95) {
                    if (cryptoRng.nextInt(6) == 0) {
                        footpaths[idx] = (footpaths[idx] + 1).toByte()
                    }
                }
            } else {
                // Sampai ke destinasi -> laksanakan tindakan
                executeArrivalAction(s, dt)
            }
        }

        // Pruning kematian segera dari RAM (hanya simpan batu nisan)
        for (dead in deadList) {
            settlers.remove(dead)
            recentDeathsThisDecade++
            chronicle.recordDeath(dead, currentYear, currentDay, currentWeather)
            structures.add(
                Structure(
                    id = nextEntityId++,
                    type = StructureType.BATU_NISAN,
                    x = dead.x,
                    y = dead.y,
                    inscription = "${dead.fullNameWithTitle()} (T${(currentYear - dead.ageYears.toInt()).coerceAtLeast(1)}-T$currentYear)"
                )
            )
        }
    }

    private fun executeArrivalAction(s: Settler, dt: Float) {
        when (s.currentAction) {
            ActionType.CARI_AIR -> {
                s.thirst = (s.thirst - 35f * dt).coerceAtLeast(0f)
                if (s.thirst <= 10f) {
                    s.decisionCooldown = 0f
                    s.currentAction = ActionType.IDLE
                }
            }
            ActionType.CARI_MAKAN -> {
                val rack = s.targetStructureId?.let { id -> structures.firstOrNull { it.id == id } }
                if (rack != null && rack.storedFood > 0) {
                    rack.storedFood--
                    s.hunger = (s.hunger - 50f).coerceAtLeast(0f)
                    s.decisionCooldown = 0f
                    s.currentAction = ActionType.IDLE
                    return
                }
                val node = s.targetNodeId?.let { id -> resources.firstOrNull { it.id == id } }
                if (node != null && node.amount > 0) {
                    node.amount--
                    s.addItem(ItemType.BUAH, 1)
                    if (s.hunger > 45f) {
                        s.removeItem(ItemType.BUAH, 1)
                        s.hunger = (s.hunger - 35f).coerceAtLeast(0f)
                    }
                    s.decisionCooldown = 0f
                    s.currentAction = ActionType.IDLE
                } else {
                    s.decisionCooldown = 0f
                }
            }
            ActionType.TEBANG_KAYU, ActionType.KUTIP_SUMBER, ActionType.RAWAT_DIRI -> {
                val node = s.targetNodeId?.let { id -> resources.firstOrNull { it.id == id } }
                if (node != null && node.amount > 0) {
                    val hasAxe = s.countItem(ItemType.KAPAK_BATU) > 0
                    val chance = if (node.type == ResourceType.POKOK_BALAK && !hasAxe) 35 else 85
                    if (cryptoRng.nextInt(100) < chance) {
                        node.amount--
                        val gained = when (node.type) {
                            ResourceType.POKOK_BALAK -> {
                                s.addItem(ItemType.DEDAUN, 1)
                                soundEngine?.playGatherTap()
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
                        }
                        s.addItem(gained, 1)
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
                        val successRate = if (s.countItem(ItemType.LEMBING) > 0) 75 else 35
                        if (cryptoRng.nextInt(100) < successRate) {
                            wildlife.remove(prey)
                            s.addItem(ItemType.DAGING_MENTAH, 2)
                            s.addItem(ItemType.KULIT, 1)
                            s.huntsCompleted++
                            if (s.huntsCompleted == 10 && s.title.isBlank()) {
                                s.title = "Pemburu Ulung"
                            }
                            chronicle.recordLive(currentYear, currentDay, "${s.displayName} berjaya memburu ${prey.kind.label}.", s.x, s.y, 5)
                            soundEngine?.playDiscoveryChime()
                        } else {
                            s.health = (s.health - 8f).coerceAtLeast(5f)
                            s.thoughtText = "Buruan terlepas!"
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
            ActionType.BERSOSIAL, ActionType.PANAS_BADAN -> {
                // Tambah kayu api jika ada ranting & api hampir padam
                val fire = s.targetStructureId?.let { id -> structures.firstOrNull { it.id == id } }
                if (fire != null && fire.type == StructureType.UNGGUN_API && fire.fuel < 60f && s.removeItem(ItemType.RANTING, 1)) {
                    fire.fuel = (fire.fuel + 45f).coerceAtMost(100f)
                    s.thoughtText = "Menambah ranting kayu ke dalam unggun api."
                }
                // Peniruan ilmu secara sosial dari rakan berdekatan
                for (other in settlers) {
                    if (other.id != s.id && hypot(other.x - s.x, other.y - s.y) < 5f) {
                        if (other.knownCrafts.isNotEmpty() && cryptoRng.nextInt(100) < 12) {
                            val learned = other.knownCrafts.firstOrNull { it !in s.knownCrafts }
                            if (learned != null) {
                                s.knownCrafts.add(learned)
                                s.addDiary("T$currentYear: Belajar cara buat ${learned.label} daripada ${other.displayName}.")
                            }
                        }
                        // Simpan lebihan makanan ke rak salai berdekatan jika pemurah
                        val rack = findNearestStructure(s.x, s.y, listOf(StructureType.RAK_SALAI), 10f)
                        if (rack != null && s.countItem(ItemType.DAGING_MENTAH) > 1) {
                            s.removeItem(ItemType.DAGING_MENTAH, 1)
                            rack.storedFood += 2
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
        for (w in wildlife) {
            w.aiTimer -= dt
            if (w.aiTimer <= 0f) {
                w.aiTimer = 2f + cryptoRng.nextFloat() * 4f
                // Pemangsa aktif waktu malam & takut unggun api
                if (w.kind.isPredator && isNight()) {
                    val loneSettler = settlers.firstOrNull { s ->
                        hypot(s.x - w.x, s.y - w.y) < 20f &&
                            findNearestStructure(s.x, s.y, listOf(StructureType.UNGGUN_API), 10f) == null
                    }
                    if (loneSettler != null) {
                        w.targetX = loneSettler.x
                        w.targetY = loneSettler.y
                    } else {
                        w.targetX = (w.x + (cryptoRng.nextFloat() - 0.5f) * 20f).coerceIn(4f, gridSize - 5f)
                        w.targetY = (w.y + (cryptoRng.nextFloat() - 0.5f) * 20f).coerceIn(4f, gridSize - 5f)
                    }
                } else {
                    // Mangsa lari jika settler terlalu dekat
                    val nearHuman = settlers.firstOrNull { hypot(it.x - w.x, it.y - w.y) < 7f }
                    if (nearHuman != null && !w.kind.isPredator) {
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
            val dx = w.targetX - w.x
            val dy = w.targetY - w.y
            val dist = hypot(dx, dy)
            val spd = if (w.kind.isPredator) 3.8f else 2.6f
            if (dist > 0.5f) {
                val step = min(dist, spd * dt)
                val nx = (w.x + (dx / dist) * step).coerceIn(2f, gridSize - 3f)
                val ny = (w.y + (dy / dist) * step).coerceIn(2f, gridSize - 3f)
                if (terrain[ny.toInt() * gridSize + nx.toInt()] != 1.toByte()) {
                    w.x = nx
                    w.y = ny
                }
            }
            // Serangan pemangsa jika menyentuh settler bersendirian waktu malam
            if (w.kind.isPredator && isNight()) {
                val victim = settlers.firstOrNull { hypot(it.x - w.x, it.y - w.y) < 1.6f }
                if (victim != null) {
                    victim.health = (victim.health - 15f * dt).coerceAtLeast(0f)
                    victim.causeOfDeath = "serangan ${w.kind.label}"
                }
            }
        }
    }

    private fun updateResources(dt: Float) {
        val regrowRate = if (currentSeason == Season.KEMARAU) 0.008f else 0.03f
        for (node in resources) {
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
        soundEngine?.playDiscoveryChime()
        val key = "CRAFT_${law.output.name}"
        if (chronicle.firstDiscoveries.add(key)) {
            if (settler.title.isBlank()) {
                settler.title = when (law.output) {
                    ItemType.KAPAK_BATU -> "Pengukir Batu Pertama"
                    ItemType.PERIUK_TANAH -> "Bapa Pertukangan"
                    else -> "Perintis Cipta"
                }
            }
            val msg = "Penemuan Bersejarah! ${settler.displayName} ${law.discoveryNote}."
            settler.addDiary("T$currentYear: Mencipta ${law.output.label} pertama.")
            chronicle.recordHistoric(currentYear, currentDay, msg, settler.x, settler.y, 8)
        } else {
            chronicle.recordLive(currentYear, currentDay, "${settler.displayName} menghasilkan ${law.output.label}.", settler.x, settler.y, 4)
        }
    }

    fun spawnStructure(type: StructureType, x: Float, y: Float, builder: Settler) {
        structures.add(Structure(nextEntityId++, type, x, y, ownerId = builder.id, villageId = builder.villageId))
        soundEngine?.playDiscoveryChime()
        val key = "STRUCT_${type.name}"
        if (chronicle.firstDiscoveries.add(key)) {
            if (type == StructureType.UNGGUN_API && builder.title.isBlank()) {
                builder.title = "Si Pemula Api"
            }
            val law = CraftRules.structureLaws.firstOrNull { it.output == type }
            val desc = law?.discoveryNote ?: "membina ${type.label}"
            builder.addDiary("T$currentYear: Membina ${type.label} pertama.")
            chronicle.recordHistoric(currentYear, currentDay, "${builder.displayName} $desc!", x, y, 9)
        } else {
            chronicle.recordLive(currentYear, currentDay, "${builder.displayName} menyiapkan ${type.label}.", x, y, 5)
        }
    }

    private fun updateCivilizationStageAndNames() {
        val pop = settlers.size
        val hasPermanentHut = structures.any { it.type == StructureType.PONDOK_KEKAL }
        val maxGen = settlers.maxOfOrNull { it.generation } ?: 1
        val nextStage = when {
            pop >= 80 -> CivStage.PERSEKUTUAN
            pop >= 40 && maxGen >= 3 -> CivStage.PEKAN
            pop >= 25 && chronicle.firstDiscoveries.size >= 4 -> CivStage.TUKANG
            pop >= 15 || hasPermanentHut -> CivStage.KAMPUNG
            else -> CivStage.NOMAD
        }
        if (nextStage != civStage) {
            civStage = nextStage
            chronicle.recordHistoric(
                currentYear, currentDay,
                "Tamadun melangkah ke tahap baharu: ${civStage.label}!",
                gridSize / 2f, gridSize / 2f, 9
            )
            // Evolusi format nama mengikut tahap tamadun
            for (s in settlers) {
                s.displayName = formatEvolvedName(s, civStage)
            }
        }
    }

    private fun formatEvolvedName(s: Settler, stage: CivStage): String = when (stage) {
        CivStage.NOMAD -> s.baseName
        CivStage.KAMPUNG -> {
            if (s.fatherName != null) {
                val link = if (s.gender == Gender.LELAKI) "bin" else "binti"
                "${s.baseName} $link ${s.fatherName}"
            } else s.baseName
        }
        CivStage.TUKANG, CivStage.PEKAN -> "${s.baseName} (Klan ${s.clanName})"
        CivStage.PERSEKUTUAN -> {
            val origin = if (s.villageId == 1) "Tebing Sungai" else "Bukit Timur"
            "${s.baseName} dari $origin"
        }
    }

    // Spatial helpers
    fun findNearestWaterTile(x: Float, y: Float): Pair<Float, Float> {
        val n = gridSize
        val sx = x.toInt().coerceIn(0, n - 1)
        val sy = y.toInt().coerceIn(0, n - 1)
        var bestX = sx.toFloat()
        var bestY = sy.toFloat()
        var bestD = Float.MAX_VALUE
        val step = 2
        val radius = 50
        for (ry in max(0, sy - radius)..min(n - 1, sy + radius) step step) {
            for (rx in max(0, sx - radius)..min(n - 1, sx + radius) step step) {
                if (terrain[ry * n + rx] == 1.toByte()) {
                    val d = hypot((rx - x), (ry - y))
                    if (d < bestD) {
                        bestD = d
                        bestX = rx.toFloat()
                        bestY = ry.toFloat()
                    }
                }
            }
        }
        return bestX to bestY
    }

    fun findNearestResource(x: Float, y: Float, types: List<ResourceType>, maxDist: Float): ResourceNode? {
        var best: ResourceNode? = null
        var bestD = maxDist
        for (r in resources) {
            if (r.amount <= 0 || r.type !in types) continue
            val d = hypot(r.x - x, r.y - y)
            if (d < bestD) {
                bestD = d
                best = r
            }
        }
        return best
    }

    fun findNearestStructure(x: Float, y: Float, types: List<StructureType>, maxDist: Float): Structure? {
        var best: Structure? = null
        var bestD = maxDist
        for (st in structures) {
            if (st.type !in types) continue
            val d = hypot(st.x - x, st.y - y)
            if (d < bestD) {
                bestD = d
                best = st
            }
        }
        return best
    }

    fun countStructuresNear(x: Float, y: Float, type: StructureType, radius: Float): Int =
        structures.count { it.type == type && hypot(it.x - x, it.y - y) <= radius }

    fun findNearestPrey(x: Float, y: Float, maxDist: Float): Wildlife? =
        wildlife.filter { !it.kind.isPredator }.minByOrNull { hypot(it.x - x, it.y - y) }
            ?.takeIf { hypot(it.x - x, it.y - y) <= maxDist }

    fun findNearestPredator(x: Float, y: Float, maxDist: Float): Wildlife? =
        wildlife.filter { it.kind.isPredator }.minByOrNull { hypot(it.x - x, it.y - y) }
            ?.takeIf { hypot(it.x - x, it.y - y) <= maxDist }

    @Synchronized
    fun getHudStats(): HudStats {
        val food = settlers.sumOf { it.totalFoodInBag() } + structures.sumOf { it.storedFood }
        return HudStats(
            year = currentYear,
            day = currentDay,
            timeOfDay = timeOfDay,
            season = currentSeason,
            weather = currentWeather,
            temperatureC = temperatureC,
            population = settlers.size,
            maxGeneration = settlers.maxOfOrNull { it.generation } ?: 1,
            totalFood = food,
            structureCount = structures.size,
            civStage = civStage,
            fps = currentFps,
            autoThrottled = autoThrottled
        )
    }

    @Synchronized
    fun exportStateJson(): JSONObject = JSONObject().apply {
        put("formatVersion", 1)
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
        put("nextEntityId", nextEntityId)
        put("settlers", JSONArray(settlers.map { it.toJson() }))
        put("resources", JSONArray(resources.map { it.toJson() }))
        put("structures", JSONArray(structures.map { it.toJson() }))
        put("wildlife", JSONArray(wildlife.map { it.toJson() }))
        put("chronicle", chronicle.toJson())
        // Simpan koordinat denai tanah yang aktif saja supaya fail sangat kecil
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

        totalSimSeconds = root.optDouble("totalSimSeconds", 15.0)
        currentYear = root.optInt("currentYear", 1)
        currentDay = root.optInt("currentDay", 1)
        timeOfDay = root.optDouble("timeOfDay", 0.25).toFloat()
        currentSeason = runCatching { Season.valueOf(root.optString("currentSeason")) }.getOrDefault(Season.SUBUR)
        currentWeather = runCatching { WeatherType.valueOf(root.optString("currentWeather")) }.getOrDefault(WeatherType.CERAH)
        temperatureC = root.optInt("temperatureC", 29)
        civStage = runCatching { CivStage.valueOf(root.optString("civStage")) }.getOrDefault(CivStage.NOMAD)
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
        root.optJSONObject("chronicle")?.let { chronicle.loadFromJson(it) }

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
    }
}
