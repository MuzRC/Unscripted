package com.muzrc.unscripted.engine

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
        "$macroDaysExecuted hari makro + $microTicksExecuted tick mikro"
    } else {
        "$ticksExecuted tick (dt=${dtStepSec}s)"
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
    var currentEraTitle: String = "Bab I: Zaman Perintis"
    var totalBirths: Int = 0
    var totalDeaths: Int = 0

    fun reset() {
        liveTicker.clear()
        permanentBook.clear()
        tombstones.clear()
        firstDiscoveries.clear()
        yearlyHistory.clear()
        offlineSessions.clear()
        currentEraTitle = "Bab I: Zaman Perintis"
        totalBirths = 0
        totalDeaths = 0
    }

    fun recordOfflineSession(session: OfflineSessionRecord) {
        offlineSessions.add(0, session)
        if (offlineSessions.size > 80) {
            offlineSessions.removeAt(offlineSessions.lastIndex)
        }
        val spanYears = (session.endYear - session.startYear).coerceAtLeast(0)
        val spanText = if (spanYears > 0) "+$spanYears tahun" else "+${(session.endDay - session.startDay).coerceAtLeast(0)} hari"
        val popDelta = session.endPop - session.startPop
        val popDeltaStr = when {
            popDelta > 0 -> "+$popDelta"
            popDelta < 0 -> "$popDelta"
            else -> "±0"
        }
        recordHistoric(
            year = session.endYear,
            day = session.endDay,
            narrative = "Rekod Masa Tiada (${formatSessionDuration(session.simulatedSec)} simulasi, ${session.formatEngineAudit()}): " +
                "${formatWorldYear(session.startYear)} → ${formatWorldYear(session.endYear)} ($spanText), " +
                "populasi ${session.startPop} → ${session.endPop} ($popDeltaStr), +${session.births} lahir, -${session.deaths} meninggal.",
            x = -1f,
            y = -1f,
            importance = 7
        )
    }

    private fun formatSessionDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val hrs = s / 3600L
        val mins = (s % 3600L) / 60L
        val remSec = s % 60L
        return when {
            hrs > 0L && mins > 0L -> "$hrs jam $mins min"
            hrs > 0L -> "$hrs jam"
            mins > 0L -> "$mins min"
            else -> "$remSec saat"
        }
    }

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
            year <= 3 -> "Bab I"
            year <= 10 -> "Bab II"
            year <= 20 -> "Bab III"
            year <= 35 -> "Bab IV"
            else -> "Bab V"
        }
        val subtitle = when {
            deathsRecent >= 4 -> "Tahun-Tahun Kelam & Ujian"
            civStage.stageNumber >= 4 -> "Era Pekan & Persekutuan"
            totalDiscoveries >= 5 -> "Kebangkitan Tukang & Api"
            population >= 15 -> "Era Kemakmuran & Kelahiran"
            else -> "Zaman Perintis"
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
                    narrative = "Memasuki $currentEraTitle dengan $population jiwa yang masih bertahan.",
                    importance = 8
                )
            )
        }
    }

    fun recordDeath(settler: Settler, year: Int, day: Int, weather: WeatherType) {
        totalDeaths++
        val birthYear = (year - settler.ageYears.toInt()).coerceAtLeast(1)
        val contextText = when {
            settler.causeOfDeath.contains("kebuluran", true) && weather == WeatherType.KEMARAU_TERIK ->
                "Pada ${formatWorldYear(year)} (Hari $day), kemarau panjang meragut nyawa ${settler.fullNameWithTitle()} selepas gagal mendapatkan makanan."
            settler.causeOfDeath.contains("dahaga", true) ->
                "Pada ${formatWorldYear(year)} (Hari $day), ${settler.fullNameWithTitle()} rebah kehausan di padang yang kering."
            settler.causeOfDeath.contains("sejuk", true) ->
                "Pada ${formatWorldYear(year)} (Hari $day), kesejukan malam yang menggigit akhirnya menamatkan riwayat ${settler.fullNameWithTitle()}."
            settler.causeOfDeath.contains("uzur", true) ->
                "Pada ${formatWorldYear(year)} (Hari $day), ${settler.fullNameWithTitle()} menghembuskan nafas terakhir pada usia ${settler.ageYears.toInt()} tahun."
            else ->
                "Pada ${formatWorldYear(year)} (Hari $day), ${settler.fullNameWithTitle()} terkorban akibat ${settler.causeOfDeath}."
        }
        val legacyParts = mutableListOf<String>()
        if (settler.title.isNotBlank()) legacyParts.add(settler.title)
        if (settler.craftsCreated > 0) legacyParts.add("Mencipta ${settler.craftsCreated} alat")
        if (settler.huntsCompleted > 0) legacyParts.add("Memburu ${settler.huntsCompleted} ekor haiwan")
        if (settler.childrenIds.isNotEmpty()) legacyParts.add("${settler.childrenIds.size} zuriat")
        if (legacyParts.isEmpty()) legacyParts.add("Perintis Generasi ${settler.generation}")

        tombstones.add(
            0,
            TombstoneRecord(
                name = settler.fullNameWithTitle(),
                clanName = settler.clanName,
                birthYear = birthYear,
                deathYear = year,
                legacySummary = legacyParts.joinToString(" • ")
            )
        )
        if (tombstones.size > 300) tombstones.removeAt(tombstones.lastIndex)
        recordHistoric(year, day, contextText, settler.x, settler.y, 8)
    }

    fun exportMarkdown(engine: WorldEngine): String {
        val sb = StringBuilder()
        val avgIq = if (engine.settlers.isEmpty()) 0 else engine.settlers.map { it.iq }.average().toInt()
        val maxGen = engine.settlers.maxOfOrNull { it.generation } ?: 1
        sb.appendLine("# Buku Tawarikh Tamadun: ${engine.config.worldName}")
        sb.appendLine()
        sb.appendLine("> **Era Semasa:** $currentEraTitle")
        sb.appendLine("> **Tahap Tamadun:** ${engine.civStage.label} • **${formatWorldYear(engine.currentYear)}, Hari ${engine.currentDay}** (${engine.currentSeason.label})")
        sb.appendLine("> **Kod Seed Peta:** `${engine.config.seed}` (${engine.config.mapSize.label}, ${engine.config.terrainPreset.label})")
        sb.appendLine()
        sb.appendLine("## Ringkasan Statistik")
        sb.appendLine("- **Populasi Hidup:** ${engine.settlers.size} jiwa (Generasi tertinggi: Gen $maxGen)")
        sb.appendLine("- **Purata IQ Generasi:** $avgIq")
        sb.appendLine("- **Jumlah Kelahiran:** $totalBirths | **Jumlah Kematian:** $totalDeaths")
        sb.appendLine("- **Binaan Aktif:** ${engine.structures.size} struktur | **Penemuan Ilmu:** ${firstDiscoveries.size}")
        sb.appendLine()

        sb.appendLine("## Penempatan & Kampung (${engine.villages.size})")
        for (v in engine.villages) {
            val pop = engine.settlers.count { it.isAlive && it.villageId == v.id }
            val chief = v.chiefId?.let { cid -> engine.settlers.firstOrNull { it.id == cid } }?.displayName ?: "Belum dilantik"
            sb.appendLine("- **${v.name}** (Diasaskan ${formatWorldYear(v.foundedYear)} oleh ${v.founderName}) — $pop jiwa • Tetua: $chief")
        }
        sb.appendLine()

        if (firstDiscoveries.isNotEmpty()) {
            sb.appendLine("## Penemuan Ilmu & Binaan")
            val formatted = firstDiscoveries.map {
                it.removePrefix("CRAFT_").removePrefix("STRUCT_").replace("_", " ")
            }.sorted()
            sb.appendLine(formatted.joinToString(", "))
            sb.appendLine()
        }

        sb.appendLine("## Kronik Peristiwa Bersejarah (${formatWorldYear(1)} – ${formatWorldYear(engine.currentYear)})")
        if (permanentBook.isEmpty()) {
            sb.appendLine("_Belum ada catatan kronik._")
        } else {
            var lastEra = ""
            for (entry in permanentBook.asReversed()) {
                if (entry.eraTitle != lastEra) {
                    lastEra = entry.eraTitle
                    sb.appendLine()
                    sb.appendLine("### $lastEra")
                }
                sb.appendLine("- **[${formatWorldYear(entry.year)} H${entry.day}]** ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine("## Pusara & Legasi Leluhur (${tombstones.size})")
            for (t in tombstones.asReversed()) {
                sb.appendLine("- **${t.name}** (${formatWorldYear(t.birthYear)} – ${formatWorldYear(t.deathYear)}) • Klan ${t.clanName} — ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine("## Rekod Tahunan Tamadun")
            sb.appendLine("| Tahun | Populasi | Stok Makanan | Purata IQ |")
            sb.appendLine("|---:|---:|---:|---:|")
            for (snap in yearlyHistory) {
                sb.appendLine("| ${formatWorldYear(snap.year)} | ${snap.population} | ${snap.totalFood} | ${snap.avgIq} |")
            }
            sb.appendLine()
        }

        if (offlineSessions.isNotEmpty()) {
            sb.appendLine("## Rekod Audit Simulasi Masa Tiada (${offlineSessions.size} Sesi)")
            for (ses in offlineSessions.asReversed()) {
                val statusTag = if (ses.wasCapped) "Had Optimum" else "Penuh"
                sb.appendLine(
                    "- **[${formatWorldYear(ses.startYear)} H${ses.startDay} → ${formatWorldYear(ses.endYear)} H${ses.endDay}]** " +
                        "Tiada ${formatSessionDuration(ses.elapsedRealSec)} • Dikira ${formatSessionDuration(ses.simulatedSec)} ($statusTag, ${ses.formatEngineAudit()}, ${ses.cpuDurationMs}ms CPU) • " +
                        "Populasi ${ses.startPop} → ${ses.endPop} (+${ses.births} / -${ses.deaths})"
                )
            }
            sb.appendLine()
        }

        sb.appendLine("---")
        sb.appendLine("_Dijana secara automatik daripada Unscripted — Simulasi Tamadun Tanpa Skrip._")
        return sb.toString()
    }

    fun exportPlainText(engine: WorldEngine): String {
        val sb = StringBuilder()
        val avgIq = if (engine.settlers.isEmpty()) 0 else engine.settlers.map { it.iq }.average().toInt()
        val maxGen = engine.settlers.maxOfOrNull { it.generation } ?: 1
        sb.appendLine("============================================================")
        sb.appendLine("  BUKU TAWARIKH TAMADUN: ${engine.config.worldName.uppercase()}")
        sb.appendLine("============================================================")
        sb.appendLine("Era Semasa     : $currentEraTitle")
        sb.appendLine("Tahap Tamadun  : ${engine.civStage.label}")
        sb.appendLine("Tarikh Dunia   : ${formatWorldYear(engine.currentYear)}, Hari ${engine.currentDay} (${engine.currentSeason.label})")
        sb.appendLine("Seed & Peta    : ${engine.config.seed} (${engine.config.mapSize.label}, ${engine.config.terrainPreset.label})")
        sb.appendLine("Populasi Hidup : ${engine.settlers.size} jiwa (Gen $maxGen) | Purata IQ: $avgIq")
        sb.appendLine("Kelahiran/Mati : $totalBirths lahir / $totalDeaths meninggal")
        sb.appendLine()

        sb.appendLine("--- PENEMPATAN AKTIF (${engine.villages.size}) ---")
        for (v in engine.villages) {
            val pop = engine.settlers.count { it.isAlive && it.villageId == v.id }
            val chief = v.chiefId?.let { cid -> engine.settlers.firstOrNull { it.id == cid } }?.displayName ?: "Belum dilantik"
            sb.appendLine("* ${v.name} (${formatWorldYear(v.foundedYear)}, Pengasas: ${v.founderName}) - $pop jiwa, Tetua: $chief")
        }
        sb.appendLine()

        sb.appendLine("--- KRONIK ZAMAN (${formatWorldYear(1)} - ${formatWorldYear(engine.currentYear)}) ---")
        if (permanentBook.isEmpty()) {
            sb.appendLine("(Belum ada catatan kronik)")
        } else {
            for (entry in permanentBook.asReversed()) {
                sb.appendLine("[${formatWorldYear(entry.year)} H${entry.day} | ${entry.eraTitle}] ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine("--- PUSARA & LEGASI (${tombstones.size}) ---")
            for (t in tombstones.asReversed()) {
                sb.appendLine("* ${t.name} (${formatWorldYear(t.birthYear)}–${formatWorldYear(t.deathYear)}) | Klan ${t.clanName} | ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine("--- REKOD TAHUNAN ---")
            for (snap in yearlyHistory) {
                sb.appendLine("${formatWorldYear(snap.year)}: Populasi=${snap.population}, Makanan=${snap.totalFood}, Purata IQ=${snap.avgIq}")
            }
            sb.appendLine()
        }

        if (offlineSessions.isNotEmpty()) {
            sb.appendLine("--- REKOD AUDIT SIMULASI MASA TIADA (${offlineSessions.size}) ---")
            for (ses in offlineSessions.asReversed()) {
                val statusTag = if (ses.wasCapped) "Had Optimum" else "Penuh"
                sb.appendLine(
                    "* ${formatWorldYear(ses.startYear)} H${ses.startDay} -> ${formatWorldYear(ses.endYear)} H${ses.endDay} | " +
                        "Tiada=${formatSessionDuration(ses.elapsedRealSec)}, Sim=${formatSessionDuration(ses.simulatedSec)} ($statusTag, ${ses.formatEngineAudit()}, ${ses.cpuDurationMs}ms) | " +
                        "Pop=${ses.startPop}->${ses.endPop} (+${ses.births}/-${ses.deaths})"
                )
            }
            sb.appendLine()
        }

        sb.appendLine("Dijana oleh Unscripted - Simulasi Tamadun Tanpa Skrip.")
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
        currentEraTitle = obj.optString("currentEraTitle", "Bab I: Zaman Perintis")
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
