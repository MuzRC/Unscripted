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

    fun exportMarkdown(engine: WorldEngine): String {
        val sb = StringBuilder()
        val avgIq = if (engine.settlers.isEmpty()) 0 else engine.settlers.map { it.iq }.average().toInt()
        val maxGen = engine.settlers.maxOfOrNull { it.generation } ?: 1
        sb.appendLine("# Buku Tawarikh Tamadun: ${engine.config.worldName}")
        sb.appendLine()
        sb.appendLine("> **Era Semasa:** $currentEraTitle")
        sb.appendLine("> **Tahap Tamadun:** ${engine.civStage.label} • **Tahun ${engine.currentYear}, Hari ${engine.currentDay}** (${engine.currentSeason.label})")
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
            sb.appendLine("- **${v.name}** (Diasaskan Tahun ${v.foundedYear} oleh ${v.founderName}) — $pop jiwa • Tetua: $chief")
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

        sb.appendLine("## Kronik Peristiwa Bersejarah (Tahun 1 – Tahun ${engine.currentYear})")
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
                sb.appendLine("- **[T${entry.year} H${entry.day}]** ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine("## Pusara & Legasi Leluhur (${tombstones.size})")
            for (t in tombstones.asReversed()) {
                sb.appendLine("- **${t.name}** (T${t.birthYear} – T${t.deathYear}) • Klan ${t.clanName} — ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine("## Rekod Tahunan Tamadun")
            sb.appendLine("| Tahun | Populasi | Stok Makanan | Purata IQ |")
            sb.appendLine("|---:|---:|---:|---:|")
            for (snap in yearlyHistory) {
                sb.appendLine("| ${snap.year} | ${snap.population} | ${snap.totalFood} | ${snap.avgIq} |")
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
        sb.appendLine("Tarikh Dunia   : Tahun ${engine.currentYear}, Hari ${engine.currentDay} (${engine.currentSeason.label})")
        sb.appendLine("Seed & Peta    : ${engine.config.seed} (${engine.config.mapSize.label}, ${engine.config.terrainPreset.label})")
        sb.appendLine("Populasi Hidup : ${engine.settlers.size} jiwa (Gen $maxGen) | Purata IQ: $avgIq")
        sb.appendLine("Kelahiran/Mati : $totalBirths lahir / $totalDeaths meninggal")
        sb.appendLine()

        sb.appendLine("--- PENEMPATAN AKTIF (${engine.villages.size}) ---")
        for (v in engine.villages) {
            val pop = engine.settlers.count { it.isAlive && it.villageId == v.id }
            val chief = v.chiefId?.let { cid -> engine.settlers.firstOrNull { it.id == cid } }?.displayName ?: "Belum dilantik"
            sb.appendLine("* ${v.name} (Tahun ${v.foundedYear}, Pengasas: ${v.founderName}) - $pop jiwa, Tetua: $chief")
        }
        sb.appendLine()

        sb.appendLine("--- KRONIK ZAMAN (TAHUN 1 - TAHUN ${engine.currentYear}) ---")
        if (permanentBook.isEmpty()) {
            sb.appendLine("(Belum ada catatan kronik)")
        } else {
            for (entry in permanentBook.asReversed()) {
                sb.appendLine("[T${entry.year} H${entry.day} | ${entry.eraTitle}] ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine("--- PUSARA & LEGASI (${tombstones.size}) ---")
            for (t in tombstones.asReversed()) {
                sb.appendLine("* ${t.name} (T${t.birthYear}-T${t.deathYear}) | Klan ${t.clanName} | ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine("--- REKOD TAHUNAN ---")
            for (snap in yearlyHistory) {
                sb.appendLine("Tahun ${snap.year}: Populasi=${snap.population}, Makanan=${snap.totalFood}, Purata IQ=${snap.avgIq}")
            }
            sb.appendLine()
        }

        sb.appendLine("Dijana oleh Unscripted - Simulasi Tamadun Tanpa Skrip.")
        return sb.toString()
    }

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

    fun exportMarkdown(engine: WorldEngine): String {
        val sb = StringBuilder()
        val avgIq = if (engine.settlers.isEmpty()) 0 else engine.settlers.map { it.iq }.average().toInt()
        val maxGen = engine.settlers.maxOfOrNull { it.generation } ?: 1
        sb.appendLine("# Buku Tawarikh Tamadun: ${engine.config.worldName}")
        sb.appendLine()
        sb.appendLine("> **Era Semasa:** $currentEraTitle")
        sb.appendLine("> **Tahap Tamadun:** ${engine.civStage.label} • **Tahun ${engine.currentYear}, Hari ${engine.currentDay}** (${engine.currentSeason.label})")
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
            sb.appendLine("- **${v.name}** (Diasaskan Tahun ${v.foundedYear} oleh ${v.founderName}) — $pop jiwa • Tetua: $chief")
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

        sb.appendLine("## Kronik Peristiwa Bersejarah (Tahun 1 – Tahun ${engine.currentYear})")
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
                sb.appendLine("- **[T${entry.year} H${entry.day}]** ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine("## Pusara & Legasi Leluhur (${tombstones.size})")
            for (t in tombstones.asReversed()) {
                sb.appendLine("- **${t.name}** (T${t.birthYear} – T${t.deathYear}) • Klan ${t.clanName} — ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine("## Rekod Tahunan Tamadun")
            sb.appendLine("| Tahun | Populasi | Stok Makanan | Purata IQ |")
            sb.appendLine("|---:|---:|---:|---:|")
            for (snap in yearlyHistory) {
                sb.appendLine("| ${snap.year} | ${snap.population} | ${snap.totalFood} | ${snap.avgIq} |")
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
        sb.appendLine("Tarikh Dunia   : Tahun ${engine.currentYear}, Hari ${engine.currentDay} (${engine.currentSeason.label})")
        sb.appendLine("Seed & Peta    : ${engine.config.seed} (${engine.config.mapSize.label}, ${engine.config.terrainPreset.label})")
        sb.appendLine("Populasi Hidup : ${engine.settlers.size} jiwa (Gen $maxGen) | Purata IQ: $avgIq")
        sb.appendLine("Kelahiran/Mati : $totalBirths lahir / $totalDeaths meninggal")
        sb.appendLine()

        sb.appendLine("--- PENEMPATAN AKTIF (${engine.villages.size}) ---")
        for (v in engine.villages) {
            val pop = engine.settlers.count { it.isAlive && it.villageId == v.id }
            val chief = v.chiefId?.let { cid -> engine.settlers.firstOrNull { it.id == cid } }?.displayName ?: "Belum dilantik"
            sb.appendLine("* ${v.name} (Tahun ${v.foundedYear}, Pengasas: ${v.founderName}) - $pop jiwa, Tetua: $chief")
        }
        sb.appendLine()

        sb.appendLine("--- KRONIK ZAMAN (TAHUN 1 - TAHUN ${engine.currentYear}) ---")
        if (permanentBook.isEmpty()) {
            sb.appendLine("(Belum ada catatan kronik)")
        } else {
            for (entry in permanentBook.asReversed()) {
                sb.appendLine("[T${entry.year} H${entry.day} | ${entry.eraTitle}] ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine("--- PUSARA & LEGASI (${tombstones.size}) ---")
            for (t in tombstones.asReversed()) {
                sb.appendLine("* ${t.name} (T${t.birthYear}-T${t.deathYear}) | Klan ${t.clanName} | ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine("--- REKOD TAHUNAN ---")
            for (snap in yearlyHistory) {
                sb.appendLine("Tahun ${snap.year}: Populasi=${snap.population}, Makanan=${snap.totalFood}, Purata IQ=${snap.avgIq}")
            }
            sb.appendLine()
        }

        sb.appendLine("Dijana oleh Unscripted - Simulasi Tamadun Tanpa Skrip.")
        return sb.toString()
    }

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

    fun exportMarkdown(engine: WorldEngine): String {
        val sb = StringBuilder()
        val avgIq = if (engine.settlers.isEmpty()) 0 else engine.settlers.map { it.iq }.average().toInt()
        val maxGen = engine.settlers.maxOfOrNull { it.generation } ?: 1
        sb.appendLine("# Buku Tawarikh Tamadun: ${engine.config.worldName}")
        sb.appendLine()
        sb.appendLine("> **Era Semasa:** $currentEraTitle")
        sb.appendLine("> **Tahap Tamadun:** ${engine.civStage.label} • **Tahun ${engine.currentYear}, Hari ${engine.currentDay}** (${engine.currentSeason.label})")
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
            sb.appendLine("- **${v.name}** (Diasaskan Tahun ${v.foundedYear} oleh ${v.founderName}) — $pop jiwa • Tetua: $chief")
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

        sb.appendLine("## Kronik Peristiwa Bersejarah (Tahun 1 – Tahun ${engine.currentYear})")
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
                sb.appendLine("- **[T${entry.year} H${entry.day}]** ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine("## Pusara & Legasi Leluhur (${tombstones.size})")
            for (t in tombstones.asReversed()) {
                sb.appendLine("- **${t.name}** (T${t.birthYear} – T${t.deathYear}) • Klan ${t.clanName} — ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine("## Rekod Tahunan Tamadun")
            sb.appendLine("| Tahun | Populasi | Stok Makanan | Purata IQ |")
            sb.appendLine("|---:|---:|---:|---:|")
            for (snap in yearlyHistory) {
                sb.appendLine("| ${snap.year} | ${snap.population} | ${snap.totalFood} | ${snap.avgIq} |")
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
        sb.appendLine("Tarikh Dunia   : Tahun ${engine.currentYear}, Hari ${engine.currentDay} (${engine.currentSeason.label})")
        sb.appendLine("Seed & Peta    : ${engine.config.seed} (${engine.config.mapSize.label}, ${engine.config.terrainPreset.label})")
        sb.appendLine("Populasi Hidup : ${engine.settlers.size} jiwa (Gen $maxGen) | Purata IQ: $avgIq")
        sb.appendLine("Kelahiran/Mati : $totalBirths lahir / $totalDeaths meninggal")
        sb.appendLine()

        sb.appendLine("--- PENEMPATAN AKTIF (${engine.villages.size}) ---")
        for (v in engine.villages) {
            val pop = engine.settlers.count { it.isAlive && it.villageId == v.id }
            val chief = v.chiefId?.let { cid -> engine.settlers.firstOrNull { it.id == cid } }?.displayName ?: "Belum dilantik"
            sb.appendLine("* ${v.name} (Tahun ${v.foundedYear}, Pengasas: ${v.founderName}) - $pop jiwa, Tetua: $chief")
        }
        sb.appendLine()

        sb.appendLine("--- KRONIK ZAMAN (TAHUN 1 - TAHUN ${engine.currentYear}) ---")
        if (permanentBook.isEmpty()) {
            sb.appendLine("(Belum ada catatan kronik)")
        } else {
            for (entry in permanentBook.asReversed()) {
                sb.appendLine("[T${entry.year} H${entry.day} | ${entry.eraTitle}] ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine("--- PUSARA & LEGASI (${tombstones.size}) ---")
            for (t in tombstones.asReversed()) {
                sb.appendLine("* ${t.name} (T${t.birthYear}-T${t.deathYear}) | Klan ${t.clanName} | ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine("--- REKOD TAHUNAN ---")
            for (snap in yearlyHistory) {
                sb.appendLine("Tahun ${snap.year}: Populasi=${snap.population}, Makanan=${snap.totalFood}, Purata IQ=${snap.avgIq}")
            }
            sb.appendLine()
        }

        sb.appendLine("Dijana oleh Unscripted - Simulasi Tamadun Tanpa Skrip.")
        return sb.toString()
    }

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

class ChronicleEngine {
    val liveTicker = mutableListOf<LiveEvent>()
    val permanentBook = mutableListOf<ChronicleEntry>()
    val tombstones = mutableListOf<TombstoneRecord>()
    val firstDiscoveries = mutableSetOf<String>()
    val yearlyHistory = mutableListOf<YearlySnapshot>()
    var currentEraTitle: String = "Bab I: Zaman Perintis"
    var totalBirths: Int = 0
    var totalDeaths: Int = 0

    fun reset() {
        liveTicker.clear()
        permanentBook.clear()
        tombstones.clear()
        firstDiscoveries.clear()
        yearlyHistory.clear()
        currentEraTitle = "Bab I: Zaman Perintis"
        totalBirths = 0
        totalDeaths = 0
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
                "Pada Tahun $year (Hari $day), kemarau panjang meragut nyawa ${settler.fullNameWithTitle()} selepas gagal mendapatkan makanan."
            settler.causeOfDeath.contains("dahaga", true) ->
                "Pada Tahun $year (Hari $day), ${settler.fullNameWithTitle()} rebah kehausan di padang yang kering."
            settler.causeOfDeath.contains("sejuk", true) ->
                "Pada Tahun $year (Hari $day), kesejukan malam yang menggigit akhirnya menamatkan riwayat ${settler.fullNameWithTitle()}."
            settler.causeOfDeath.contains("uzur", true) ->
                "Pada Tahun $year (Hari $day), ${settler.fullNameWithTitle()} menghembuskan nafas terakhir pada usia ${settler.ageYears.toInt()} tahun."
            else ->
                "Pada Tahun $year (Hari $day), ${settler.fullNameWithTitle()} terkorban akibat ${settler.causeOfDeath}."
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
        sb.appendLine("> **Tahap Tamadun:** ${engine.civStage.label} • **Tahun ${engine.currentYear}, Hari ${engine.currentDay}** (${engine.currentSeason.label})")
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
            sb.appendLine("- **${v.name}** (Diasaskan Tahun ${v.foundedYear} oleh ${v.founderName}) — $pop jiwa • Tetua: $chief")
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

        sb.appendLine("## Kronik Peristiwa Bersejarah (Tahun 1 – Tahun ${engine.currentYear})")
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
                sb.appendLine("- **[T${entry.year} H${entry.day}]** ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine("## Pusara & Legasi Leluhur (${tombstones.size})")
            for (t in tombstones.asReversed()) {
                sb.appendLine("- **${t.name}** (T${t.birthYear} – T${t.deathYear}) • Klan ${t.clanName} — ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine("## Rekod Tahunan Tamadun")
            sb.appendLine("| Tahun | Populasi | Stok Makanan | Purata IQ |")
            sb.appendLine("|---:|---:|---:|---:|")
            for (snap in yearlyHistory) {
                sb.appendLine("| ${snap.year} | ${snap.population} | ${snap.totalFood} | ${snap.avgIq} |")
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
        sb.appendLine("Tarikh Dunia   : Tahun ${engine.currentYear}, Hari ${engine.currentDay} (${engine.currentSeason.label})")
        sb.appendLine("Seed & Peta    : ${engine.config.seed} (${engine.config.mapSize.label}, ${engine.config.terrainPreset.label})")
        sb.appendLine("Populasi Hidup : ${engine.settlers.size} jiwa (Gen $maxGen) | Purata IQ: $avgIq")
        sb.appendLine("Kelahiran/Mati : $totalBirths lahir / $totalDeaths meninggal")
        sb.appendLine()

        sb.appendLine("--- PENEMPATAN AKTIF (${engine.villages.size}) ---")
        for (v in engine.villages) {
            val pop = engine.settlers.count { it.isAlive && it.villageId == v.id }
            val chief = v.chiefId?.let { cid -> engine.settlers.firstOrNull { it.id == cid } }?.displayName ?: "Belum dilantik"
            sb.appendLine("* ${v.name} (Tahun ${v.foundedYear}, Pengasas: ${v.founderName}) - $pop jiwa, Tetua: $chief")
        }
        sb.appendLine()

        sb.appendLine("--- KRONIK ZAMAN (TAHUN 1 - TAHUN ${engine.currentYear}) ---")
        if (permanentBook.isEmpty()) {
            sb.appendLine("(Belum ada catatan kronik)")
        } else {
            for (entry in permanentBook.asReversed()) {
                sb.appendLine("[T${entry.year} H${entry.day} | ${entry.eraTitle}] ${entry.narrative}")
            }
        }
        sb.appendLine()

        if (tombstones.isNotEmpty()) {
            sb.appendLine("--- PUSARA & LEGASI (${tombstones.size}) ---")
            for (t in tombstones.asReversed()) {
                sb.appendLine("* ${t.name} (T${t.birthYear}-T${t.deathYear}) | Klan ${t.clanName} | ${t.legacySummary}")
            }
            sb.appendLine()
        }

        if (yearlyHistory.isNotEmpty()) {
            sb.appendLine("--- REKOD TAHUNAN ---")
            for (snap in yearlyHistory) {
                sb.appendLine("Tahun ${snap.year}: Populasi=${snap.population}, Makanan=${snap.totalFood}, Purata IQ=${snap.avgIq}")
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
        if (totalDeaths == 0 && tombstones.isNotEmpty()) {
            totalDeaths = tombstones.size
        }
    }
}
