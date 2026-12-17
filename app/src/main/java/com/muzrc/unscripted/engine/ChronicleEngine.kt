package com.muzrc.unscripted.engine

import com.muzrc.unscripted.i18n.formatDurationLoc
import com.muzrc.unscripted.i18n.formatWorldYearLoc
import com.muzrc.unscripted.i18n.trBg
import org.json.JSONArray
import org.json.JSONObject

data class LiveEvent(
    val year: Int,
    val day: Int,
    val text: String,
    val x: Float,
    val y: Float,
    val importance: Int = 3
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("year", year)
        put("day", day)
        put("text", text)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("importance", importance)
    }

    companion object {
        fun fromJson(obj: JSONObject): LiveEvent = LiveEvent(
            year = obj.getInt("year"),
            day = obj.getInt("day"),
            text = obj.getString("text"),
            x = obj.optDouble("x", -1.0).toFloat(),
            y = obj.optDouble("y", -1.0).toFloat(),
            importance = obj.optInt("importance", 3)
        )
    }
}

data class ChronicleEntry(
    val year: Int,
    val day: Int,
    val eraTitle: String,
    val narrative: String,
    val importance: Int,
    val x: Float = -1f,
    val y: Float = -1f
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("year", year)
        put("day", day)
        put("eraTitle", eraTitle)
        put("narrative", narrative)
        put("importance", importance)
        put("x", x.toDouble())
        put("y", y.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject): ChronicleEntry = ChronicleEntry(
            year = obj.getInt("year"),
            day = obj.getInt("day"),
            eraTitle = obj.getString("eraTitle"),
            narrative = obj.getString("narrative"),
            importance = obj.optInt("importance", 6),
            x = obj.optDouble("x", -1.0).toFloat(),
            y = obj.optDouble("y", -1.0).toFloat()
        )
    }
}

data class TombstoneRecord(
    val name: String,
    val clanName: String,
    val birthYear: Int,
    val deathYear: Int,
    val legacySummary: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("clanName", clanName)
        put("birthYear", birthYear)
        put("deathYear", deathYear)
        put("legacySummary", legacySummary)
    }

    companion object {
        fun fromJson(obj: JSONObject): TombstoneRecord = TombstoneRecord(
            name = obj.getString("name"),
            clanName = obj.optString("clanName", ""),
            birthYear = obj.optInt("birthYear", 1),
            deathYear = obj.optInt("deathYear", 1),
            legacySummary = obj.optString("legacySummary", "")
        )
    }
}

data class OfflineSessionRecord(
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
    val startStageLabel: String,
    val endStageLabel: String,
    val startVillages: Int,
    val endVillages: Int,
    val newBuildingsCount: Int,
    val newBuildingsSummary: String,
    val newDiscoveriesCount: Int,
    val highlightTexts: List<String> = emptyList(),
    val macroDaysExecuted: Int = 0,
    val microTicksExecuted: Int = 0
) {
    fun formatEngineAudit(): String = if (macroDaysExecuted > 0) {
        trBg(
            "$macroDaysExecuted macro days + $microTicksExecuted micro ticks",
            "$macroDaysExecuted hari makro + $microTicksExecuted tick mikro"
        )
    } else if (microTicksExecuted > 0) {
        trBg(
            "$microTicksExecuted pure micro ticks (dt=${dtStepSec}s)",
            "$microTicksExecuted tick mikro tulen (dt=${dtStepSec}s)"
        )
    } else {
        trBg(
            "$ticksExecuted ticks (dt=${dtStepSec}s)",
            "$ticksExecuted tick (dt=${dtStepSec}s)"
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("recordedAtMs", recordedAtMs)
        put("leftAtMs", leftAtMs)
        put("elapsedRealSec", elapsedRealSec)
        put("simulatedSec", simulatedSec)
        put("ticksExecuted", ticksExecuted)
        put("dtStepSec", dtStepSec.toDouble())
        put("cpuDurationMs", cpuDurationMs)
        put("wasCapped", wasCapped)
        put("startYear", startYear)
        put("startDay", startDay)
        put("endYear", endYear)
        put("endDay", endDay)
        put("startPop", startPop)
        put("endPop", endPop)
        put("births", births)
        put("deaths", deaths)
        put("startStageLabel", startStageLabel)
        put("endStageLabel", endStageLabel)
        put("startVillages", startVillages)
        put("endVillages", endVillages)
        put("newBuildingsCount", newBuildingsCount)
        put("newBuildingsSummary", newBuildingsSummary)
        put("newDiscoveriesCount", newDiscoveriesCount)
        put("highlightTexts", JSONArray(highlightTexts))
        put("macroDaysExecuted", macroDaysExecuted)
        put("microTicksExecuted", microTicksExecuted)
    }

    companion object {
        fun fromJson(obj: JSONObject): OfflineSessionRecord {
            val hArr = obj.optJSONArray("highlightTexts")
            val hList = mutableListOf<String>()
            if (hArr != null) {
                for (i in 0 until hArr.length()) {
                    hList.add(hArr.getString(i))
                }
            }
            return OfflineSessionRecord(
                recordedAtMs = obj.optLong("recordedAtMs", 0L),
                leftAtMs = obj.optLong("leftAtMs", 0L),
                elapsedRealSec = obj.optLong("elapsedRealSec", 0L),
                simulatedSec = obj.optLong("simulatedSec", 0L),
                ticksExecuted = obj.optInt("ticksExecuted", 0),
                dtStepSec = obj.optDouble("dtStepSec", 0.5).toFloat(),
                cpuDurationMs = obj.optLong("cpuDurationMs", 0L),
                wasCapped = obj.optBoolean("wasCapped", false),
                startYear = obj.optInt("startYear", 1),
                startDay = obj.optInt("startDay", 1),
                endYear = obj.optInt("endYear", 1),
                endDay = obj.optInt("endDay", 1),
                startPop = obj.optInt("startPop", 0),
                endPop = obj.optInt("endPop", 0),
                births = obj.optInt("births", 0),
                deaths = obj.optInt("deaths", 0),
                startStageLabel = obj.optString("startStageLabel", "-"),
                endStageLabel = obj.optString("endStageLabel", "-"),
                startVillages = obj.optInt("startVillages", 0),
                endVillages = obj.optInt("endVillages", 0),
                newBuildingsCount = obj.optInt("newBuildingsCount", 0),
                newBuildingsSummary = obj.optString("newBuildingsSummary", ""),
                newDiscoveriesCount = obj.optInt("newDiscoveriesCount", 0),
                highlightTexts = hList,
                macroDaysExecuted = obj.optInt("macroDaysExecuted", 0),
                microTicksExecuted = obj.optInt("microTicksExecuted", 0)
            )
        }
    }
}

class ChronicleEngine {
    val liveTicker = mutableListOf<LiveEvent>()
    val permanentBook = mutableListOf<ChronicleEntry>()
    val tombstones = mutableListOf<TombstoneRecord>()
    val firstDiscoveries = mutableSetOf<String>()
    val yearlyHistory = mutableListOf<YearlySnapshot>()
    val offlineSessions = mutableListOf<OfflineSessionRecord>()
    var currentEraTitle: String = trBg("Chapter I: Age of Pioneers", "Bab I: Zaman Perintis")
    var chapterNumber: Int = 1
    var lastEraThemeKey: String = "PIONEER"
    var peakStageSeen: Int = 1
    var totalBirths: Int = 0
    var totalDeaths: Int = 0

    fun reset() {
        liveTicker.clear()
        permanentBook.clear()
        tombstones.clear()
        firstDiscoveries.clear()
        yearlyHistory.clear()
        offlineSessions.clear()
        currentEraTitle = trBg("Chapter I: Age of Pioneers", "Bab I: Zaman Perintis")
        chapterNumber = 1
        lastEraThemeKey = "PIONEER"
        peakStageSeen = 1
        totalBirths = 0
        totalDeaths = 0
    }

    fun recordOfflineSession(session: OfflineSessionRecord) {
        offlineSessions.add(0, session)
        if (offlineSessions.size > 80) {
            offlineSessions.removeAt(offlineSessions.lastIndex)
        }
        val spanYears = (session.endYear - session.startYear).coerceAtLeast(0)
        val spanText = if (spanYears > 0) {
            trBg("+$spanYears yrs", "+$spanYears tahun")
        } else {
            val dSpan = (session.endDay - session.startDay).coerceAtLeast(0)
            trBg("+$dSpan days", "+$dSpan hari")
        }
        val popDelta = session.endPop - session.startPop
        val popDeltaStr = when {
            popDelta > 0 -> "+$popDelta"
            popDelta < 0 -> "$popDelta"
            else -> "±0"
        }
        val simDur = formatSessionDuration(session.simulatedSec)
        val yStart = formatWorldYearLoc(session.startYear, useComposeState = false)
        val yEnd = formatWorldYearLoc(session.endYear, useComposeState = false)
        val audit = session.formatEngineAudit()
        recordHistoric(
            year = session.endYear,
            day = session.endDay,
            narrative = trBg(
                "Offline Record ($simDur simulated, $audit): $yStart → $yEnd ($spanText), population ${session.startPop} → ${session.endPop} ($popDeltaStr), +${session.births} born, -${session.deaths} died.",
                "Rekod Masa Tiada ($simDur simulasi, $audit): $yStart → $yEnd ($spanText), populasi ${session.startPop} → ${session.endPop} ($popDeltaStr), +${session.births} lahir, -${session.deaths} meninggal."
            ),
            x = -1f,
            y = -1f,
            importance = 7
        )
    }

    private fun formatSessionDuration(seconds: Long): String =
        formatDurationLoc(seconds, useComposeState = false)

    fun recordYearSnapshot(year: Int, population: Int, totalFood: Int, avgIq: Int) {
        if (yearlyHistory.isNotEmpty() && yearlyHistory.last().year == year) {
            yearlyHistory[yearlyHistory.lastIndex] = YearlySnapshot(year, population, totalFood, avgIq)
        } else {
            yearlyHistory.add(YearlySnapshot(year, population, totalFood, avgIq))
            if (yearlyHistory.size > 240) {
                yearlyHistory.removeAt(0)
            }
        }
    }

    fun recordLive(year: Int, day: Int, text: String, x: Float, y: Float, importance: Int = 3) {
        liveTicker.add(0, LiveEvent(year, day, text, x, y, importance))
        if (liveTicker.size > 40) {
            liveTicker.removeAt(liveTicker.lastIndex)
        }
    }

    fun recordHistoric(year: Int, day: Int, narrative: String, x: Float, y: Float, importance: Int = 7) {
        recordLive(year, day, narrative, x, y, importance)
        if (importance >= 6) {
            permanentBook.add(0, ChronicleEntry(year, day, currentEraTitle, narrative, importance, x, y))
            if (permanentBook.size > 500) {
                permanentBook.removeAt(permanentBook.lastIndex)
            }
        }
    }

    private fun toChapterRoman(num: Int): String {
        var n = num.coerceAtLeast(1)
        val pairs = listOf(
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

    /**
     * Bab sejarah organik (TIADA jadual tahun tetap <=3/<=10/<=20/<=35!):
     * Bab baharu hanya dibuka apabila keadaan sebenar tamadun berubah (kemakmuran, zaman baharu, atau kejatuhan Zaman Gelap).
     */
    fun evaluateEraName(year: Int, population: Int, deathsRecent: Int, totalDiscoveries: Int, civStage: CivStage) {
        val collapsedFromPeak = civStage.stageNumber < peakStageSeen
        if (civStage.stageNumber > peakStageSeen) {
            peakStageSeen = civStage.stageNumber
        }

        val (themeKey, subtitle) = when {
            collapsedFromPeak -> "DARK_COLLAPSE" to trBg("Dark Age & Decline", "Zaman Gelap & Kemerosotan")
            deathsRecent >= 4 -> "TRIALS" to trBg("Dark Years & Trials", "Tahun-Tahun Kelam & Ujian")
            civStage.stageNumber >= 9 -> "EMPIRE" to trBg("Age of Empire & Dynasty", "Era Empayar & Dinasti")
            civStage.stageNumber >= 6 -> "METALS_REALMS" to trBg("Age of Metals & Kingdoms", "Era Logam & Kerajaan")
            civStage.stageNumber >= 4 -> "TOWNS" to trBg("Age of Towns & Federation", "Era Pekan & Persekutuan")
            totalDiscoveries >= 5 -> "ARTISANS" to trBg("Rise of Artisans & Fire", "Kebangkitan Tukang & Api")
            population >= 15 -> "PROSPERITY" to trBg("Age of Prosperity & Births", "Era Kemakmuran & Kelahiran")
            else -> "PIONEER" to trBg("Age of Pioneers", "Zaman Perintis")
        }

        if (themeKey != lastEraThemeKey) {
            chapterNumber = (chapterNumber + 1).coerceAtLeast(1)
            lastEraThemeKey = themeKey
            val chapWord = trBg("Chapter", "Bab")
            val nextTitle = "$chapWord ${toChapterRoman(chapterNumber)}: $subtitle"
            currentEraTitle = nextTitle
            permanentBook.add(
                0,
                ChronicleEntry(
                    year = year,
                    day = 1,
                    eraTitle = currentEraTitle,
                    narrative = if (collapsedFromPeak) {
                        trBg(
                            "Civilization entered $currentEraTitle as surviving population fell to $population souls.",
                            "Tamadun memasuki $currentEraTitle apabila populasi yang bertahan merosot kepada $population jiwa."
                        )
                    } else {
                        trBg(
                            "Entered $currentEraTitle with $population surviving souls.",
                            "Memasuki $currentEraTitle dengan $population jiwa yang masih bertahan."
                        )
                    },
                    importance = 8
                )
            )
            if (permanentBook.size > 500) {
                permanentBook.removeAt(permanentBook.lastIndex)
            }
        }
    }

    /**
     * Terjemahkan barisan peristiwa bernombor daripada teras Rust (RustSimEvent) kepada catatan Tawarikh dwibahasa.
     */
    fun recordRustEvent(
        ev: RustSimEvent,
        engine: WorldEngine,
        settlerLookup: ((Int) -> Settler?)? = null
    ) {
        val actorName = settlerLookup?.invoke(ev.actorId)?.displayName
            ?: engine.findSettlerById(ev.actorId)?.displayName
            ?: trBg("A settler", "Seorang penduduk")
        val targetName = settlerLookup?.invoke(ev.targetId)?.displayName
            ?: engine.findSettlerById(ev.targetId)?.displayName
            ?: trBg("another settler", "penduduk lain")
        val text: String? = when (ev.code) {
            RustEventCode.WILDFIRE_STARTED -> trBg(
                "Scorching drought sparked a wildfire across dry terrain!",
                "Bahang kemarau menyalakan kebakaran padang di kawasan kering!"
            )
            RustEventCode.WILDFIRE_EXTINGUISHED -> trBg(
                "Heavy rain extinguished the wildfires.",
                "Hujan lebat memadamkan kebakaran padang."
            )
            RustEventCode.WORLD_EVENT_STARTED -> {
                val et = WorldEventType.entries.getOrNull(ev.extra1)
                if (et != null) trBg("${et.icon} ${et.label} has begun!", "${et.icon} ${et.label} melanda dunia!") else null
            }
            RustEventCode.WORLD_EVENT_ENDED -> {
                val et = WorldEventType.entries.getOrNull(ev.extra1)
                if (et != null) trBg("${et.icon} ${et.label} has ended.", "${et.icon} ${et.label} telah berakhir.") else null
            }
            RustEventCode.CRAFT_DISCOVERED -> {
                val item = ItemType.entries.getOrNull(ev.extra1)
                if (item != null) {
                    if (ev.extra2 != 0) trBg("Historic Discovery! $actorName crafted the first ${item.label}.", "Penemuan Bersejarah! $actorName mencipta ${item.label} pertama.")
                    else trBg("$actorName crafted ${item.label}.", "$actorName menghasilkan ${item.label}.")
                } else null
            }
            RustEventCode.STRUCT_BUILT -> {
                val st = StructureType.entries.getOrNull(ev.extra1)
                if (st != null) {
                    if (ev.extra2 != 0) trBg("$actorName built the first ${st.label}!", "$actorName membina ${st.label} pertama!")
                    else trBg("$actorName completed ${st.label}.", "$actorName menyiapkan ${st.label}.")
                } else null
            }
            RustEventCode.STRUCT_UPGRADED -> {
                val newSt = StructureType.entries.getOrNull(ev.extra1)
                val oldSt = StructureType.entries.getOrNull(ev.extra2)
                if (newSt != null && oldSt != null) trBg("$actorName upgraded ${oldSt.label} into ${newSt.label}.", "$actorName menaik taraf ${oldSt.label} menjadi ${newSt.label}.") else null
            }
            RustEventCode.BRIDGE_COMPLETED -> trBg(
                "🌉 A Wooden Bridge now spans the river thanks to $actorName!",
                "🌉 Jambatan Kayu merentas sungai kini bersambung penuh hasil usaha $actorName!"
            )
            RustEventCode.MYSTERY_SPOTTED -> {
                val ms = MysterySiteType.entries.getOrNull(ev.extra1)
                if (ms != null) trBg("🗺️ $actorName spotted an unexplored ${ms.label} while roaming!", "🗺️ $actorName ternampak ${ms.label} yang belum diteroka ketika merantau!") else null
            }
            RustEventCode.MYSTERY_DISCOVERED -> {
                val ms = MysterySiteType.entries.getOrNull(ev.extra1)
                if (ms != null) trBg("${ms.icon} Great Discovery! $actorName ${ms.loreNote}!", "${ms.icon} Penemuan Agung! $actorName ${ms.loreNote}!") else null
            }
            RustEventCode.DEN_SPOTTED -> trBg(
                "⚠️ $actorName discovered a hidden Predator Den in the forest!",
                "⚠️ $actorName menemui lokasi Sarang Pemangsa tersembunyi di hutan!"
            )
            RustEventCode.DEN_DESTROYED -> trBg(
                "🔥 $actorName destroyed a Predator Den to safeguard the settlement!",
                "🔥 $actorName memusnahkan Sarang Pemangsa demi keselamatan kampung!"
            )
            RustEventCode.PREDATOR_SLAIN -> trBg(
                "🛡️ Bravery! $actorName slayed a predator threatening the settlement!",
                "🛡️ Keberanian! $actorName menumpaskan pemangsa yang mengancam penduduk!"
            )
            RustEventCode.MARRIAGE -> trBg(
                "❤️ $actorName and $targetName bonded as life partners.",
                "❤️ $actorName dan $targetName mengikat kasih sebagai pasangan hidup."
            )
            RustEventCode.CROSS_VILLAGE_MARRIAGE -> trBg(
                "❤️ Cross-village marriage! $actorName and $targetName united two settlements.",
                "❤️ Perkahwinan rentas kampung! $actorName dan $targetName menyatukan dua penempatan."
            )
            RustEventCode.SETTLER_BORN -> when (ev.extra1) {
                3 -> trBg("👶 Triplets born to $actorName!", "👶 Kelahiran Kembar Tiga buat $actorName!")
                2 -> trBg("👶 Twins born to $actorName!", "👶 Kelahiran Kembar Dua buat $actorName!")
                else -> trBg("👶 $actorName welcomed a newborn into the settlement.", "👶 $actorName melahirkan cahaya mata baharu di penempatan.")
            }
            RustEventCode.CHIEF_ELECTED -> trBg(
                "👑 $actorName earned natural respect as Chief Elder of ${engine.getVillageName(ev.targetId)}.",
                "👑 $actorName secara semula jadi dihormati sebagai Tetua Kampung ${engine.getVillageName(ev.targetId)}."
            )
            RustEventCode.BARTER -> {
                val ia = ItemType.entries.getOrNull(ev.extra1)?.label ?: ""
                val ib = ItemType.entries.getOrNull(ev.extra2)?.label ?: ""
                trBg("🤝 $actorName bartered $ia for $ib with $targetName.", "🤝 $actorName berbarter $ia dengan $ib bersama $targetName.")
            }
            RustEventCode.MIGRATION_STARTED -> trBg(
                "🏕️ $actorName led ${ev.extra1} pioneers to found a new settlement!",
                "🏕️ $actorName mengetuai ${ev.extra1} perintis berangkat membuka penempatan baharu!"
            )
            RustEventCode.CONTAGION -> trBg(
                "🦠 Local outbreak! $actorName caught a fever in crowded ${engine.getVillageName(ev.targetId)}.",
                "🦠 Wabak kecil! $actorName terjangkit demam di kawasan sesak ${engine.getVillageName(ev.targetId)}."
            )
            RustEventCode.RAID_STARTED -> trBg(
                "⚔️ Desperate famine drove $actorName to raid supplies in ${engine.getVillageName(ev.targetId)}!",
                "⚔️ Krisis kelaparan memaksa $actorName bergerak merampas bekalan di ${engine.getVillageName(ev.targetId)}!"
            )
            RustEventCode.RAID_BATTLE -> trBg(
                "⚔️ Skirmish erupted in ${engine.getVillageName(ev.extra1)}! $actorName fought off $targetName.",
                "⚔️ Pertempuran meletus di ${engine.getVillageName(ev.extra1)}! $actorName menghalang $targetName."
            )
            RustEventCode.KINGDOM_FOUNDED -> trBg(
                "👑 A new sovereign kingdom rose with ${engine.getVillageName(ev.targetId)} as its Capital!",
                "👑 Sebuah kerajaan berdaulat baharu bangkit dengan ${engine.getVillageName(ev.targetId)} sebagai Ibu Kota!"
            )
            RustEventCode.STAGE_CHANGED -> {
                val st = CivStage.entries.getOrNull(ev.extra1)
                if (st != null) trBg("🏛️ Civilization advanced into a new era: ${st.label}!", "🏛️ Tamadun melangkah ke zaman baharu: ${st.label}!") else null
            }
            RustEventCode.STAGE_COLLAPSED -> {
                val st = CivStage.entries.getOrNull(ev.extra1)
                if (st != null) trBg("🌑 Decline! Civilization fell back into ${st.label}.", "🌑 Kemerosotan! Tamadun merosot kembali ke ${st.label}.") else null
            }
            RustEventCode.DYNASTY_CHANGED -> trBg(
                "👑 A new ruling house ascended to establish Dynasty ${engine.toRoman(ev.extra1)}!",
                "👑 Wangsa penguasa baharu menaiki takhta memulakan Dinasti ${engine.toRoman(ev.extra1)}!"
            )
            RustEventCode.SEASON_DROUGHT_ENDED -> trBg(
                "🌧️ The harsh Dry Season has ended — fresh rains return to the valley.",
                "🌧️ Musim Kemarau panjang telah berakhir — hujan segar kembali membasahi lembah."
            )
            RustEventCode.SAPLING_MATURED -> trBg(
                "🌳 A planted sapling matured into a full Timber Tree!",
                "🌳 Anak pokok semaian membesar menjadi Pokok Balak matang!"
            )
            RustEventCode.STRUCT_COLLAPSED -> {
                val st = StructureType.entries.getOrNull(ev.extra1)?.label ?: trBg("structure", "struktur")
                trBg("🧱 A damaged $st collapsed.", "🧱 Sebuah $st yang uzur telah runtuh.")
            }
            RustEventCode.PREDATOR_REPELLED -> trBg(
                "🛡️ $actorName drove off a prowling predator!",
                "🛡️ $actorName menghalau pemangsa yang menghampiri penduduk!"
            )
            RustEventCode.PREY_HUNTED -> {
                val kind = WildlifeKind.entries.getOrNull(ev.extra1)?.label ?: trBg("wild game", "haiwan buruan")
                trBg("🏹 $actorName successfully hunted a $kind.", "🏹 $actorName berjaya memburu $kind.")
            }
            RustEventCode.SETTLER_HEALED -> {
                val ail = AilmentType.entries.getOrNull(ev.extra1)?.label ?: trBg("illness", "penyakit")
                if (ev.extra2 == 1) trBg("🩺 $actorName recovered from $ail at the Healer's Clinic.", "🩺 $actorName sembuh daripada $ail di Rumah Tabib.")
                else trBg("🩺 $actorName treated $targetName with Forest Herbs.", "🩺 $actorName merawat $targetName dengan Herba Hutan.")
            }
            RustEventCode.SNAKE_BITE -> trBg(
                "🐍 $actorName was bitten by a bush snake while foraging!",
                "🐍 $actorName dipatuk ular semak ketika mencari buah!"
            )
            RustEventCode.CROP_HARVESTED -> trBg(
                "🌱 $actorName harvested ${ev.extra1} crops from the garden.",
                "🌱 $actorName menuai ${ev.extra1} hasil tanaman di kebun."
            )
            RustEventCode.CARAVAN_STARTED -> trBg(
                "🎒 $actorName departed on a trade caravan toward ${engine.getVillageName(ev.targetId)}.",
                "🎒 $actorName memulakan karavan dagang menuju ke ${engine.getVillageName(ev.targetId)}."
            )
            RustEventCode.INHERITANCE -> {
                val itemLbl = ItemType.entries.getOrNull(ev.extra1)?.label ?: trBg("heirlooms", "peninggalan")
                trBg("💡 $actorName inherited $itemLbl from the late $targetName.", "💡 $actorName mewarisi $itemLbl peninggalan arwah $targetName.")
            }
            RustEventCode.RAID_STOLEN -> trBg(
                "⚔️ $actorName slipped away with ${ev.extra1} stolen rations from ${engine.getVillageName(ev.targetId)}.",
                "⚔️ $actorName melarikan ${ev.extra1} bekalan dari ${engine.getVillageName(ev.targetId)}."
            )
            RustEventCode.KINGDOM_JOINED -> trBg(
                "👑 ${engine.getVillageName(ev.actorId)} joined a friendly kingdom banner!",
                "👑 ${engine.getVillageName(ev.actorId)} bersetuju menyertai panji kerajaan bersekutu!"
            )
            RustEventCode.CAPITAL_SHIFTED -> trBg(
                "👑 ${engine.getVillageName(ev.targetId)} flourished into the realm's new Capital!",
                "👑 ${engine.getVillageName(ev.targetId)} berkembang pesat lalu menjadi Ibu Kota baharu kerajaan!"
            )
            RustEventCode.FESTIVAL_STARTED -> {
                val venue = if (ev.targetId != 0) trBg("Grand Hall", "Balai Persekutuan") else trBg("campfire", "unggun api")
                trBg("🎉 ${engine.getVillageName(ev.actorId)} gathered at the $venue for a festival!", "🎉 Penduduk ${engine.getVillageName(ev.actorId)} berkumpul berpesta di $venue!")
            }
            else -> null
        }
        if (text != null) {
            if (ev.importance >= 6) {
                recordHistoric(ev.year, ev.day, text, ev.x, ev.y, ev.importance)
            } else {
                recordLive(ev.year, ev.day, text, ev.x, ev.y, ev.importance)
            }
        }
    }

    fun recordDeath(settler: Settler, year: Int, day: Int, weather: WeatherType) {
        totalDeaths++
        val birthYear = (year - settler.ageYears.toInt()).coerceAtLeast(1)
        val yrStr = formatWorldYearLoc(year, useComposeState = false)
        val fullName = settler.fullNameWithTitle()
        val cause = settler.causeOfDeath
        val isStarve = cause.contains("kebuluran", true) || cause.contains("starvation", true)
        val isThirst = cause.contains("dahaga", true) || cause.contains("dehydration", true) || cause.contains("thirst", true)
        val isCold = cause.contains("sejuk", true) || cause.contains("hypothermia", true) || cause.contains("cold", true)
        val isOldAge = cause.contains("uzur", true) || cause.contains("old age", true)

        val contextText = when {
            isStarve && weather == WeatherType.KEMARAU_TERIK -> trBg(
                "In $yrStr (Day $day), a harsh drought claimed the life of $fullName after failing to find food.",
                "Pada $yrStr (Hari $day), kemarau panjang meragut nyawa $fullName selepas gagal mendapatkan makanan."
            )
            isThirst -> trBg(
                "In $yrStr (Day $day), $fullName collapsed from severe dehydration across the dry plains.",
                "Pada $yrStr (Hari $day), $fullName rebah kehausan di padang yang kering."
            )
            isCold -> trBg(
                "In $yrStr (Day $day), the bitter night chill finally ended the life of $fullName.",
                "Pada $yrStr (Hari $day), kesejukan malam yang menggigit akhirnya menamatkan riwayat $fullName."
            )
            isOldAge -> trBg(
                "In $yrStr (Day $day), $fullName passed away peacefully of old age at ${settler.ageYears.toInt()} years old.",
                "Pada $yrStr (Hari $day), $fullName menghembuskan nafas terakhir pada usia ${settler.ageYears.toInt()} tahun."
            )
            else -> trBg(
                "In $yrStr (Day $day), $fullName perished due to $cause.",
                "Pada $yrStr (Hari $day), $fullName terkorban akibat $cause."
            )
        }

        val legacyParts = mutableListOf<String>()
        if (settler.title.isNotBlank()) legacyParts.add(settler.title)
        if (settler.craftsCreated > 0) {
            legacyParts.add(trBg("Crafted ${settler.craftsCreated} tools", "Mencipta ${settler.craftsCreated} alat"))
        }
        if (settler.huntsCompleted > 0) {
            legacyParts.add(trBg("Hunted ${settler.huntsCompleted} animals", "Memburu ${settler.huntsCompleted} ekor haiwan"))
        }
        if (settler.childrenIds.isNotEmpty()) {
            legacyParts.add(trBg("${settler.childrenIds.size} children", "${settler.childrenIds.size} zuriat"))
        }
        if (legacyParts.isEmpty()) {
            legacyParts.add(trBg("Generation ${settler.generation} Pioneer", "Perintis Generasi ${settler.generation}"))
        }

        tombstones.add(
            0,
            TombstoneRecord(
                name = fullName,
                clanName = settler.clanName,
                birthYear = birthYear,
                deathYear = year,
                legacySummary = legacyParts.joinToString(" • ")
            )
        )
        if (tombstones.size > 300) tombstones.removeAt(tombstones.lastIndex)
        recordHistoric(year, day, contextText, settler.x, settler.y, 8)
    }

    private fun localizedDiscoveryName(key: String): String {
        if (key.startsWith("CRAFT_")) {
            val item = runCatching { ItemType.valueOf(key.removePrefix("CRAFT_")) }.getOrNull()
            if (item != null) return item.label
        } else if (key.startsWith("STRUCT_")) {
            val st = runCatching { StructureType.valueOf(key.removePrefix("STRUCT_")) }.getOrNull()
            if (st != null) return st.label
        }
        return key.removePrefix("CRAFT_").removePrefix("STRUCT_").replace("_", " ")
    }

    fun exportMarkdown(engine: WorldEngine): String {
        val sb = StringBuilder()
        val avgIq = if (engine.settlers.isEmpty()) 0 else engine.settlers.map { it.iq }.average().toInt()
        val maxGen = engine.settlers.maxOfOrNull { it.generation } ?: 1
        val yrNow = formatWorldYearLoc(engine.currentYear, useComposeState = false)
        val yrStart = formatWorldYearLoc(1, useComposeState = false)
        val dayShort = trBg("D", "H")
        val dayWord = trBg("Day", "Hari")
        val soulsWord = trBg("souls", "jiwa")

        sb.appendLine(trBg("# Civilization Chronicle: ${engine.config.worldName}", "# Buku Tawarikh Tamadun: ${engine.config.worldName}"))
        sb.appendLine()
        sb.appendLine(trBg("> **Current Era:** $currentEraTitle", "> **Era Semasa:** $currentEraTitle"))
        sb.appendLine(
            trBg(
                "> **Civilization Stage:** ${engine.currentStageLabel()} • **$yrNow, $dayWord ${engine.currentDay}** (${engine.currentSeason.label})",
                "> **Tahap Tamadun:** ${engine.currentStageLabel()} • **$yrNow, $dayWord ${engine.currentDay}** (${engine.currentSeason.label})"
            )
        )
        sb.appendLine(
            trBg(
                "> **Map Seed Code:** `${engine.config.seed}` (${engine.config.mapSize.label}, ${engine.config.terrainPreset.label})",
                "> **Kod Seed Peta:** `${engine.config.seed}` (${engine.config.mapSize.label}, ${engine.config.terrainPreset.label})"
            )
        )
        sb.appendLine()
        sb.appendLine(trBg("## Statistical Summary", "## Ringkasan Statistik"))
        sb.appendLine(
            trBg(
                "- **Living Population:** ${engine.settlers.size} $soulsWord (Highest generation: Gen $maxGen)",
                "- **Populasi Hidup:** ${engine.settlers.size} $soulsWord (Generasi tertinggi: Gen $maxGen)"
            )
        )
        sb.appendLine(trBg("- **Generational Average IQ:** $avgIq", "- **Purata IQ Generasi:** $avgIq"))
        sb.appendLine(
            trBg(
                "- **Total Births:** $totalBirths | **Total Deaths:** $totalDeaths",
                "- **Jumlah Kelahiran:** $totalBirths | **Jumlah Kematian:** $totalDeaths"
            )
        )
        sb.appendLine(
            trBg(
                "- **Active Structures:** ${engine.structures.size} buildings | **Discoveries:** ${firstDiscoveries.size}",
                "- **Binaan Aktif:** ${engine.structures.size} struktur | **Penemuan Ilmu:** ${firstDiscoveries.size}"
            )
        )
        sb.appendLine()

        sb.appendLine(trBg("## Settlements & Villages (${engine.villages.size})", "## Penempatan & Kampung (${engine.villages.size})"))
        for (v in engine.villages) {
            val pop = engine.settlers.count { it.isAlive && it.villageId == v.id }
            val chief = v.chiefId?.let { cid -> engine.settlers.firstOrNull { it.id == cid } }?.displayName
                ?: trBg("Not elected", "Belum dilantik")
            val fYear = formatWorldYearLoc(v.foundedYear, useComposeState = false)
            sb.appendLine(
                trBg(
                    "- **${v.name}** (Founded $fYear by ${v.founderName}) — $pop $soulsWord • Chief: $chief",
                    "- **${v.name}** (Diasaskan $fYear oleh ${v.founderName}) — $pop $soulsWord • Tetua: $chief"
                )
            )
        }
        sb.appendLine()

        if (firstDiscoveries.isNotEmpty()) {
            sb.appendLine(trBg("## Discoveries & Structures", "## Penemuan Ilmu & Binaan"))
            val formatted = firstDiscoveries.map { localizedDiscoveryName(it) }.sorted()
            sb.appendLine(formatted.joinToString(", "))
            sb.appendLine()
        }

        sb.appendLine(
            trBg(
                "## Historical Chronicle ($yrStart – $yrNow)",
                "## Kronik Peristiwa Bersejarah ($yrStart – $yrNow)"
            )
        )
        if (permanentBook.isEmpty()) {
            sb.appendLine(trBg("_No chronicle entries yet._", "_Belum ada catatan kronik._"))
        } else {
            var lastEra = ""
            for (entry in permanentBook.asReversed()) {
                if (entry.eraTitle != lastEra) {
                    lastEra = entry.eraTitle
                    sb.appendLine()
                    sb.appendLine("### $lastEra")
                }
                val ey = formatWorldYearLoc(entry.year, useComposeState = false)
                sb.appendLine("- **[$ey $dayShort${entry.day}]** ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine(trBg("## Ancestral Graves & Legacy (${tombstones.size})", "## Pusara & Legasi Leluhur (${tombstones.size})"))
            for (t in tombstones.asReversed()) {
                val by = formatWorldYearLoc(t.birthYear, useComposeState = false)
                val dy = formatWorldYearLoc(t.deathYear, useComposeState = false)
                val clanWord = trBg("Clan", "Klan")
                sb.appendLine("- **${t.name}** ($by – $dy) • $clanWord ${t.clanName} — ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine(trBg("## Yearly Civilization Records", "## Rekod Tahunan Tamadun"))
            sb.appendLine(trBg("| Year | Population | Food Stock | Avg IQ |", "| Tahun | Populasi | Stok Makanan | Purata IQ |"))
            sb.appendLine("|---:|---:|---:|---:|")
            for (snap in yearlyHistory) {
                val sy = formatWorldYearLoc(snap.year, useComposeState = false)
                sb.appendLine("| $sy | ${snap.population} | ${snap.totalFood} | ${snap.avgIq} |")
            }
            sb.appendLine()
        }

        if (offlineSessions.isNotEmpty()) {
            sb.appendLine(
                trBg(
                    "## Offline Simulation Audit Log (${offlineSessions.size} Sessions)",
                    "## Rekod Audit Simulasi Masa Tiada (${offlineSessions.size} Sesi)"
                )
            )
            for (ses in offlineSessions.asReversed()) {
                val statusTag = if (ses.wasCapped) trBg("Optimal Cap", "Had Optimum") else trBg("Full", "Penuh")
                val sy = formatWorldYearLoc(ses.startYear, useComposeState = false)
                val ey = formatWorldYearLoc(ses.endYear, useComposeState = false)
                val away = formatSessionDuration(ses.elapsedRealSec)
                val sim = formatSessionDuration(ses.simulatedSec)
                sb.appendLine(
                    trBg(
                        "- **[$sy $dayShort${ses.startDay} → $ey $dayShort${ses.endDay}]** Away $away • Simulated $sim ($statusTag, ${ses.formatEngineAudit()}, ${ses.cpuDurationMs}ms CPU) • Population ${ses.startPop} → ${ses.endPop} (+${ses.births} / -${ses.deaths})",
                        "- **[$sy $dayShort${ses.startDay} → $ey $dayShort${ses.endDay}]** Tiada $away • Dikira $sim ($statusTag, ${ses.formatEngineAudit()}, ${ses.cpuDurationMs}ms CPU) • Populasi ${ses.startPop} → ${ses.endPop} (+${ses.births} / -${ses.deaths})"
                    )
                )
            }
            sb.appendLine()
        }

        sb.appendLine("---")
        sb.appendLine(
            trBg(
                "_Automatically generated by Unscripted — Organic Civilization Simulation._",
                "_Dijana secara automatik daripada Unscripted — Simulasi Tamadun Tanpa Skrip._"
            )
        )
        return sb.toString()
    }

    fun exportPlainText(engine: WorldEngine): String {
        val sb = StringBuilder()
        val avgIq = if (engine.settlers.isEmpty()) 0 else engine.settlers.map { it.iq }.average().toInt()
        val maxGen = engine.settlers.maxOfOrNull { it.generation } ?: 1
        val yrNow = formatWorldYearLoc(engine.currentYear, useComposeState = false)
        val yrStart = formatWorldYearLoc(1, useComposeState = false)
        val dayShort = trBg("D", "H")
        val dayWord = trBg("Day", "Hari")
        val soulsWord = trBg("souls", "jiwa")

        sb.appendLine("============================================================")
        sb.appendLine(trBg("  CIVILIZATION CHRONICLE: ${engine.config.worldName.uppercase()}", "  BUKU TAWARIKH TAMADUN: ${engine.config.worldName.uppercase()}"))
        sb.appendLine("============================================================")
        sb.appendLine(trBg("Current Era    : $currentEraTitle", "Era Semasa     : $currentEraTitle"))
        sb.appendLine(trBg("Civ Stage      : ${engine.currentStageLabel()}", "Tahap Tamadun  : ${engine.currentStageLabel()}"))
        sb.appendLine(trBg("World Date     : $yrNow, $dayWord ${engine.currentDay} (${engine.currentSeason.label})", "Tarikh Dunia   : $yrNow, $dayWord ${engine.currentDay} (${engine.currentSeason.label})"))
        sb.appendLine(trBg("Seed & Map     : ${engine.config.seed} (${engine.config.mapSize.label}, ${engine.config.terrainPreset.label})", "Seed & Peta    : ${engine.config.seed} (${engine.config.mapSize.label}, ${engine.config.terrainPreset.label})"))
        sb.appendLine(trBg("Population     : ${engine.settlers.size} $soulsWord (Gen $maxGen) | Avg IQ: $avgIq", "Populasi Hidup : ${engine.settlers.size} $soulsWord (Gen $maxGen) | Purata IQ: $avgIq"))
        sb.appendLine(trBg("Births/Deaths  : $totalBirths born / $totalDeaths died", "Kelahiran/Mati : $totalBirths lahir / $totalDeaths meninggal"))
        sb.appendLine()

        sb.appendLine(trBg("--- ACTIVE SETTLEMENTS (${engine.villages.size}) ---", "--- PENEMPATAN AKTIF (${engine.villages.size}) ---"))
        for (v in engine.villages) {
            val pop = engine.settlers.count { it.isAlive && it.villageId == v.id }
            val chief = v.chiefId?.let { cid -> engine.settlers.firstOrNull { it.id == cid } }?.displayName
                ?: trBg("Not elected", "Belum dilantik")
            val fy = formatWorldYearLoc(v.foundedYear, useComposeState = false)
            sb.appendLine(
                trBg(
                    "* ${v.name} ($fy, Founder: ${v.founderName}) - $pop $soulsWord, Chief: $chief",
                    "* ${v.name} ($fy, Pengasas: ${v.founderName}) - $pop $soulsWord, Tetua: $chief"
                )
            )
        }
        sb.appendLine()

        sb.appendLine(trBg("--- HISTORICAL CHRONICLE ($yrStart - $yrNow) ---", "--- KRONIK ZAMAN ($yrStart - $yrNow) ---"))
        if (permanentBook.isEmpty()) {
            sb.appendLine(trBg("(No chronicle entries yet)", "(Belum ada catatan kronik)"))
        } else {
            for (entry in permanentBook.asReversed()) {
                val ey = formatWorldYearLoc(entry.year, useComposeState = false)
                sb.appendLine("[$ey $dayShort${entry.day} | ${entry.eraTitle}] ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine(trBg("--- GRAVES & LEGACY (${tombstones.size}) ---", "--- PUSARA & LEGASI (${tombstones.size}) ---"))
            val clanWord = trBg("Clan", "Klan")
            for (t in tombstones.asReversed()) {
                val by = formatWorldYearLoc(t.birthYear, useComposeState = false)
                val dy = formatWorldYearLoc(t.deathYear, useComposeState = false)
                sb.appendLine("* ${t.name} ($by–$dy) | $clanWord ${t.clanName} | ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine(trBg("--- YEARLY RECORDS ---", "--- REKOD TAHUNAN ---"))
            for (snap in yearlyHistory) {
                val sy = formatWorldYearLoc(snap.year, useComposeState = false)
                sb.appendLine(
                    trBg(
                        "$sy: Population=${snap.population}, Food=${snap.totalFood}, AvgIQ=${snap.avgIq}",
                        "$sy: Populasi=${snap.population}, Makanan=${snap.totalFood}, Purata IQ=${snap.avgIq}"
                    )
                )
            }
            sb.appendLine()
        }

        if (offlineSessions.isNotEmpty()) {
            sb.appendLine(trBg("--- OFFLINE AUDIT LOG (${offlineSessions.size}) ---", "--- REKOD AUDIT SIMULASI MASA TIADA (${offlineSessions.size}) ---"))
            for (ses in offlineSessions.asReversed()) {
                val statusTag = if (ses.wasCapped) trBg("Optimal Cap", "Had Optimum") else trBg("Full", "Penuh")
                val sy = formatWorldYearLoc(ses.startYear, useComposeState = false)
                val ey = formatWorldYearLoc(ses.endYear, useComposeState = false)
                val away = formatSessionDuration(ses.elapsedRealSec)
                val sim = formatSessionDuration(ses.simulatedSec)
                sb.appendLine(
                    trBg(
                        "* $sy $dayShort${ses.startDay} -> $ey $dayShort${ses.endDay} | Away=$away, Sim=$sim ($statusTag, ${ses.formatEngineAudit()}, ${ses.cpuDurationMs}ms) | Pop=${ses.startPop}->${ses.endPop} (+${ses.births}/-${ses.deaths})",
                        "* $sy $dayShort${ses.startDay} -> $ey $dayShort${ses.endDay} | Tiada=$away, Sim=$sim ($statusTag, ${ses.formatEngineAudit()}, ${ses.cpuDurationMs}ms) | Pop=${ses.startPop}->${ses.endPop} (+${ses.births}/-${ses.deaths})"
                    )
                )
            }
            sb.appendLine()
        }

        sb.appendLine(
            trBg(
                "Generated by Unscripted - Organic Civilization Simulation.",
                "Dijana oleh Unscripted - Simulasi Tamadun Tanpa Skrip."
            )
        )
        return sb.toString()
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("currentEraTitle", currentEraTitle)
        put("chapterNumber", chapterNumber)
        put("lastEraThemeKey", lastEraThemeKey)
        put("peakStageSeen", peakStageSeen)
        put("totalBirths", totalBirths)
        put("totalDeaths", totalDeaths)
        put("firstDiscoveries", JSONArray(firstDiscoveries.toList()))
        put("liveTicker", JSONArray(liveTicker.map { it.toJson() }))
        put("permanentBook", JSONArray(permanentBook.map { it.toJson() }))
        put("tombstones", JSONArray(tombstones.map { it.toJson() }))
        put("yearlyHistory", JSONArray(yearlyHistory.map { it.toJson() }))
        put("offlineSessions", JSONArray(offlineSessions.map { it.toJson() }))
    }

    fun loadFromJson(obj: JSONObject) {
        reset()
        currentEraTitle = obj.optString("currentEraTitle", trBg("Chapter I: Age of Pioneers", "Bab I: Zaman Perintis"))
        chapterNumber = obj.optInt("chapterNumber", 1).coerceAtLeast(1)
        lastEraThemeKey = obj.optString("lastEraThemeKey", "PIONEER")
        peakStageSeen = obj.optInt("peakStageSeen", 1).coerceAtLeast(1)
        totalBirths = obj.optInt("totalBirths", 0)
        totalDeaths = obj.optInt("totalDeaths", 0)
        obj.optJSONArray("firstDiscoveries")?.let { arr ->
            for (i in 0 until arr.length()) firstDiscoveries.add(arr.getString(i))
        }
        obj.optJSONArray("liveTicker")?.let { arr ->
            for (i in 0 until arr.length()) liveTicker.add(LiveEvent.fromJson(arr.getJSONObject(i)))
        }
        obj.optJSONArray("permanentBook")?.let { arr ->
            for (i in 0 until arr.length()) permanentBook.add(ChronicleEntry.fromJson(arr.getJSONObject(i)))
        }
        obj.optJSONArray("tombstones")?.let { arr ->
            for (i in 0 until arr.length()) tombstones.add(TombstoneRecord.fromJson(arr.getJSONObject(i)))
        }
        obj.optJSONArray("yearlyHistory")?.let { arr ->
            for (i in 0 until arr.length()) yearlyHistory.add(YearlySnapshot.fromJson(arr.getJSONObject(i)))
        }
        obj.optJSONArray("offlineSessions")?.let { arr ->
            for (i in 0 until arr.length()) offlineSessions.add(OfflineSessionRecord.fromJson(arr.getJSONObject(i)))
        }
        if (totalDeaths == 0 && tombstones.isNotEmpty()) {
            totalDeaths = tombstones.size
        }
    }
}
