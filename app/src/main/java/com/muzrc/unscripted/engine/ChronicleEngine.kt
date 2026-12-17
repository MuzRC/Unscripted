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

    fun evaluateEraName(year: Int, population: Int, deathsRecent: Int, totalDiscoveries: Int, civStage: CivStage) {
        val roman = when {
            year <= 3 -> trBg("Chapter I", "Bab I")
            year <= 10 -> trBg("Chapter II", "Bab II")
            year <= 20 -> trBg("Chapter III", "Bab III")
            year <= 35 -> trBg("Chapter IV", "Bab IV")
            else -> trBg("Chapter V", "Bab V")
        }
        val subtitle = when {
            deathsRecent >= 4 -> trBg("Dark Years & Trials", "Tahun-Tahun Kelam & Ujian")
            civStage.stageNumber >= 4 -> trBg("Age of Towns & Federation", "Era Pekan & Persekutuan")
            totalDiscoveries >= 5 -> trBg("Rise of Artisans & Fire", "Kebangkitan Tukang & Api")
            population >= 15 -> trBg("Age of Prosperity & Births", "Era Kemakmuran & Kelahiran")
            else -> trBg("Age of Pioneers", "Zaman Perintis")
        }
        val nextTitle = "$roman: $subtitle"
        if (nextTitle != currentEraTitle) {
            currentEraTitle = nextTitle
            permanentBook.add(
                0,
                ChronicleEntry(
                    year = year,
                    day = 1,
                    eraTitle = currentEraTitle,
                    narrative = trBg(
                        "Entered $currentEraTitle with $population surviving souls.",
                        "Memasuki $currentEraTitle dengan $population jiwa yang masih bertahan."
                    ),
                    importance = 8
                )
            )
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
