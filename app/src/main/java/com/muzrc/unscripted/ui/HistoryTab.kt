package com.muzrc.unscripted.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.unscripted.engine.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

private enum class StatDetailType(val title: String, val icon: String) {
    JIWA_HIDUP("Senarai Jiwa Hidup", "👥"),
    GENERASI("Pecahan Generasi & Klan", "🧬"),
    PURATA_IQ("Kedudukan IQ Penduduk", "🧠"),
    KELAHIRAN("Rekod Kelahiran & Zuriat", "👶"),
    KEMATIAN("Rekod Kematian & Pusara", "🪦"),
    PENEMUAN("Ilmu & Penemuan Tamadun", "💡"),
    BINAAN("Senarai Binaan Aktif", "🏗️")
}

@Composable
fun HistoryTabContent(
    engine: WorldEngine,
    onJumpToMap: (Float, Float) -> Unit,
    onFocusSettler: (Settler) -> Unit = { s -> onJumpToMap(s.x, s.y) },
    onExportMarkdown: () -> Unit,
    onExportPlainText: () -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by remember { mutableIntStateOf(0) } // 0=Kronik, 1=Pusara, 2=Ringkas, 3=Graf, 4=Offline
    var selectedTombIdx by remember { mutableStateOf<Int?>(null) }
    var majorOnly by remember { mutableStateOf(false) }
    var activeStatDetail by remember { mutableStateOf<StatDetailType?>(null) }
    var showResourceStockDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Buku Tawarikh Tamadun",
                    color = Color(0xFFFFD166),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${engine.config.worldName} • ${engine.chronicle.currentEraTitle}",
                    color = Color(0xFF9BB2A3),
                    fontSize = 12.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ExportChipButton("📄 .MD", onExportMarkdown)
                ExportChipButton("📝 .TXT", onExportPlainText)
            }
        }

        // 5 Sub-Tab Utama (termasuk Rekod Audit Masa Tiada)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SubTabButton("📜 Kronik", subTab == 0, Modifier.weight(1f)) { subTab = 0 }
            SubTabButton("🪦 Pusara", subTab == 1, Modifier.weight(1f)) { subTab = 1 }
            SubTabButton("📊 Ringkas", subTab == 2, Modifier.weight(1f)) { subTab = 2 }
            SubTabButton("📈 Graf", subTab == 3, Modifier.weight(1f)) { subTab = 3 }
            SubTabButton("🌙 Offline", subTab == 4, Modifier.weight(1f)) { subTab = 4 }
        }

        when (subTab) {
            0 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !majorOnly,
                        onClick = { majorOnly = false },
                        label = { Text("Semua (${engine.chronicle.permanentBook.size})", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = majorOnly,
                        onClick = { majorOnly = true },
                        label = { Text("Peristiwa Besar Sahaja", fontSize = 11.sp) }
                    )
                }

                val entries = if (majorOnly) {
                    engine.chronicle.permanentBook.filter { it.importance >= 8 }
                } else {
                    engine.chronicle.permanentBook
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (entries.isEmpty()) {
                        Text("Belum ada catatan kronik untuk tapisan ini.", color = Color(0xFF9BB2A3), fontSize = 12.sp)
                    }
                    entries.forEach { entry ->
                        val hasLoc = entry.x >= 0f && entry.y >= 0f
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xCC17241D))
                                .border(
                                    1.dp,
                                    if (entry.importance >= 8) Color(0x55FFD166) else Color(0x22FFFFFF),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(enabled = hasLoc) { onJumpToMap(entry.x, entry.y) }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${formatWorldYear(entry.year)} H${entry.day} • ${entry.eraTitle}",
                                    color = Color(0xFFFFD166),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (hasLoc) {
                                    Text("📍 Lihat", color = Color(0xFF81C784), fontSize = 10.sp)
                                }
                            }
                            Text(entry.narrative, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }

            1 -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (engine.chronicle.tombstones.isEmpty()) {
                        Text("Tiada penduduk meninggal dunia setakat ini.", color = Color(0xFF9BB2A3), fontSize = 12.sp)
                    }
                    engine.chronicle.tombstones.forEachIndexed { idx, t ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xCC17241D))
                                .border(1.dp, Color(0x33FFD166), RoundedCornerShape(10.dp))
                                .clickable { selectedTombIdx = idx }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🪦 ${t.name} (${formatWorldYear(t.birthYear)} – ${formatWorldYear(t.deathYear)})",
                                    color = Color(0xFFE0EAE4),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "📜 Riwayat ›",
                                    color = Color(0xFFFFD166),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                            Text("Klan: ${t.clanName}", color = Color(0xFFFFD166), fontSize = 11.sp)
                            Text(t.legacySummary, color = Color(0xFF9BB2A3), fontSize = 11.sp)
                        }
                    }
                }
            }

            2 -> {
                val avgIq = if (engine.settlers.isEmpty()) 0 else engine.settlers.map { it.iq }.average().toInt()
                val maxGen = engine.settlers.maxOfOrNull { it.generation } ?: 1
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StatTile("Jiwa Hidup", if (engine.npcCount > 0) "${engine.settlers.size}(+${engine.npcCount})" else "${engine.settlers.size}", Modifier.weight(1f)) {
                            activeStatDetail = StatDetailType.JIWA_HIDUP
                        }
                        StatTile("Generasi", "Gen $maxGen", Modifier.weight(1f)) {
                            activeStatDetail = StatDetailType.GENERASI
                        }
                        StatTile("Purata IQ", "$avgIq", Modifier.weight(1f)) {
                            activeStatDetail = StatDetailType.PURATA_IQ
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StatTile("Kelahiran", "${engine.chronicle.totalBirths}", Modifier.weight(1f)) {
                            activeStatDetail = StatDetailType.KELAHIRAN
                        }
                        StatTile("Kematian", "${engine.chronicle.totalDeaths}", Modifier.weight(1f)) {
                            activeStatDetail = StatDetailType.KEMATIAN
                        }
                        StatTile("Penemuan", "${engine.chronicle.firstDiscoveries.size}", Modifier.weight(1f)) {
                            activeStatDetail = StatDetailType.PENEMUAN
                        }
                    }

                    val liveStats = engine.getHudStats()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xCC131F19))
                            .border(1.dp, Color(0x384FC3F7), RoundedCornerShape(12.dp))
                            .clickable { showResourceStockDialog = true }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📦 Khazanah & Stok Sumber",
                                color = Color(0xFF4FC3F7),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Pecahan Penuh ›",
                                color = Color(0xFFFFD166),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "🍖 Makanan ${liveStats.totalFood}  •  🪵 Kayu ${liveStats.totalWood}  •  🪨 Batu ${liveStats.totalStone}  •  🧱 Liat ${liveStats.totalClay}",
                            color = Color(0xFFE0EAE4),
                            fontSize = 11.sp
                        )
                        Text(
                            text = "🌿 Herba ${liveStats.totalHerbs}  •  ⛏️ Bijih ${liveStats.totalMetal}  •  🛠️ Alatan ${liveStats.totalTools}  •  ⚔️ Gangsa ${liveStats.totalBronze}  •  🛶 Perahu ${liveStats.totalBoats}",
                            color = Color(0xFF9BB2A3),
                            fontSize = 11.sp
                        )
                    }

                    if (engine.kingdoms.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xCC131F19))
                                .border(1.dp, Color(0x38FFD166), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "👑 Kerajaan & Wilayah (${engine.kingdoms.size})",
                                color = Color(0xFFFFD166),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            engine.kingdoms.forEach { k ->
                                val cap = engine.villages.firstOrNull { it.id == k.capitalVillageId }
                                val memberCount = engine.villages.count { it.kingdomId == k.id }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF1D2C24))
                                        .clickable(enabled = cap != null) {
                                            if (cap != null) onJumpToMap(cap.centerX, cap.centerY)
                                        }
                                        .padding(9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("👑 ${k.name} (${formatWorldYear(k.foundedYear)})", color = Color(k.colorHex), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(
                                            "Ibu Kota: ${cap?.name ?: "-"} • $memberCount penempatan",
                                            color = Color(0xFFB5C7BC),
                                            fontSize = 11.sp
                                        )
                                    }
                                    if (cap != null) {
                                        Text("📍 Ibu Kota", color = Color(0xFFFFD166), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    if (engine.mysterySites.isNotEmpty()) {
                        val foundCount = engine.mysterySites.count { it.discovered }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xCC131F19))
                                .border(1.dp, Color(0x38CE93D8), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "🗺️ Tapak Misteri Purba ($foundCount / ${engine.mysterySites.size} ditemui)",
                                color = Color(0xFFCE93D8),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            engine.mysterySites.forEach { site ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF1A2622))
                                        .clickable { onJumpToMap(site.x, site.y) }
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${site.type.icon} ${site.type.label}",
                                            color = if (site.discovered) Color(0xFF81C784) else Color(0xFFE0EAE4),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            if (site.discovered) "Ditemui oleh ${site.discoveredBy} (${formatWorldYear(site.discoveredYear)})" else "Belum diteroka — menanti ekspedisi",
                                            color = Color(0xFF9BB2A3),
                                            fontSize = 10.sp
                                        )
                                    }
                                    Text("📍 Lihat", color = Color(0xFFCE93D8), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xCC131F19))
                            .border(1.dp, Color(0x2AFFFFFF), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Penempatan Aktif (${engine.villages.size})",
                            color = Color(0xFFFFD166),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        engine.villages.forEach { v ->
                            val pop = engine.settlers.count { it.isAlive && it.villageId == v.id }
                            val vNpc = engine.countNpcsInVillage(v.id)
                            val popLabel = if (vNpc > 0) "$pop (+$vNpc NPC)" else "$pop"
                            val chief = v.chiefId?.let { cid -> engine.settlers.firstOrNull { it.id == cid } }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1D2C24))
                                    .clickable { onJumpToMap(v.centerX, v.centerY) }
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("🏕️ ${v.name} (${formatWorldYear(v.foundedYear)})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(
                                        text = "👥 $popLabel jiwa • Tetua: ${chief?.displayName ?: "Belum dilantik"}",
                                        color = Color(0xFFB5C7BC),
                                        fontSize = 11.sp
                                    )
                                }
                                Text("📍 Fokus", color = Color(0xFFFFD166), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xCC131F19))
                            .border(1.dp, Color(0x2AFFFFFF), RoundedCornerShape(12.dp))
                            .clickable { activeStatDetail = StatDetailType.BINAAN }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Tahap Tamadun & Ilmu", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Butiran ▸", color = Color(0xFF81C784), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text("Tahap Semasa: ${engine.currentStageLabel()} (Tahap ${engine.civStage.stageNumber})", color = Color.White, fontSize = 12.sp)
                        val activeBuildCount = engine.structures.count { it.type != StructureType.BATU_NISAN }
                        Text("Binaan Aktif: $activeBuildCount struktur (klik untuk pecahan)", color = Color(0xFFB5C7BC), fontSize = 11.sp)
                        val discText = if (engine.chronicle.firstDiscoveries.isEmpty()) {
                            "Belum ada penemuan baharu."
                        } else {
                            engine.chronicle.firstDiscoveries.joinToString(", ") {
                                it.removePrefix("CRAFT_").removePrefix("STRUCT_").replace("_", " ")
                            }
                        }
                        Text("Penemuan: $discText", color = Color(0xFF90CAF9), fontSize = 11.sp)
                    }
                }
            }

            3 -> {
                // Sub-Tab Graf Sejarah Tamadun
                val history = engine.chronicle.yearlyHistory.toList()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (history.size < 2) {
                        Text(
                            text = "Rekod graf dijana setiap kali memasuki tahun baharu. Biarkan simulasi berjalan beberapa tahun untuk melihat lengkung penuh.",
                            color = Color(0xFF9BB2A3),
                            fontSize = 11.sp
                        )
                    }

                    DualLineChartCard(
                        title = "Populasi & Bekalan Makanan",
                        series1Label = "Populasi (Jiwa)",
                        series1Color = Color(0xFF66BB6A),
                        series1Values = history.map { it.population.toFloat() },
                        series2Label = "Stok Makanan",
                        series2Color = Color(0xFFFFB74D),
                        series2Values = history.map { it.totalFood.toFloat() },
                        years = history.map { it.year }
                    )

                    SingleLineChartCard(
                        title = "Evolusi Purata IQ Generasi",
                        seriesLabel = "Purata IQ (0–100)",
                        lineColor = Color(0xFF4FC3F7),
                        values = history.map { it.avgIq.toFloat() },
                        fixedMax = 100f,
                        years = history.map { it.year }
                    )
                }
            }

            4 -> {
                // Sub-Tab Rekod Audit Sebenar Simulasi Masa Tiada (Offline Catch-Up)
                val sessions = engine.chronicle.offlineSessions.toList()
                val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }
                val totalSimSec = sessions.sumOf { it.simulatedSec }
                val totalMacroDays = sessions.sumOf { it.macroDaysExecuted.toLong() }
                val totalMicroTicks = sessions.sumOf { if (it.macroDaysExecuted > 0) it.microTicksExecuted.toLong() else it.ticksExecuted.toLong() }
                val totalOfflineBirths = sessions.sumOf { it.births }
                val totalOfflineDeaths = sessions.sumOf { it.deaths }
                val engineTotalSummary = if (totalMacroDays > 0L) {
                    "$totalMacroDays hari makro + $totalMicroTicks tick"
                } else {
                    "$totalMicroTicks tick"
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Kad Ringkasan Audit Keseluruhan
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xCC17241D))
                            .border(1.dp, Color(0x44FFD166), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🌙 Rekod Audit Masa Tiada",
                                color = Color(0xFFFFD166),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${sessions.size} Sesi Direkod",
                                color = Color(0xFF81C784),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Jumlah Simulasi: ${formatOfflineSpan(totalSimSec)} • Enjin: $engineTotalSummary",
                            color = Color(0xFFE0EAE4),
                            fontSize = 11.sp
                        )
                        Text(
                            text = "Kesan Kumulatif: +$totalOfflineBirths Lahir • -$totalOfflineDeaths Meninggal",
                            color = Color(0xFF9BB2A3),
                            fontSize = 11.sp
                        )
                    }

                    if (sessions.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xCC17241D))
                                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Belum ada sesi Offline Catch-Up direkodkan untuk dunia ini.",
                                color = Color(0xFFE0EAE4),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Apabila anda keluar sekurang-kurangnya 30 saat dan kembali ke dunia ini, setiap tick simulasi yang dijalankan akan direkodkan di sini dan disimpan dalam fail .sav.",
                                color = Color(0xFF9BB2A3),
                                fontSize = 11.sp
                            )
                        }
                    } else {
                        sessions.forEachIndexed { idx, ses ->
                            val sessionNumber = sessions.size - idx
                            val recordedStr = if (ses.recordedAtMs > 0L) dateFmt.format(Date(ses.recordedAtMs)) else "Masa tidak direkod"
                            val popDelta = ses.endPop - ses.startPop
                            val popDeltaStr = when {
                                popDelta > 0 -> "+$popDelta"
                                popDelta < 0 -> "$popDelta"
                                else -> "±0"
                            }
                            val yearSpan = (ses.endYear - ses.startYear).coerceAtLeast(0)
                            val worldRangeStr = if (yearSpan > 0) {
                                "${formatWorldYear(ses.startYear)} H${ses.startDay} → ${formatWorldYear(ses.endYear)} H${ses.endDay} (+$yearSpan Thn)"
                            } else {
                                val daySpan = (ses.endDay - ses.startDay).coerceAtLeast(0)
                                "${formatWorldYear(ses.startYear)} H${ses.startDay} → ${formatWorldYear(ses.endYear)} H${ses.endDay} (+$daySpan Hari)"
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xCC17241D))
                                    .border(
                                        1.dp,
                                        if (ses.wasCapped) Color(0x44FFB74D) else Color(0x3381C784),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Sesi #$sessionNumber • $recordedStr",
                                        color = Color(0xFFFFD166),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (ses.wasCapped) "⚡ Had Optimum" else "✅ Penuh",
                                        color = if (ses.wasCapped) Color(0xFFFFB74D) else Color(0xFF81C784),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Text(
                                    text = "📅 $worldRangeStr",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )

                                Text(
                                    text = "⏱️ Tiada: ${formatOfflineSpan(ses.elapsedRealSec)} • Dikira: ${formatOfflineSpan(ses.simulatedSec)}",
                                    color = Color(0xFFB5C7BC),
                                    fontSize = 11.sp
                                )

                                Text(
                                    text = "⚙️ Audit Enjin: ${ses.formatEngineAudit()} • CPU ${ses.cpuDurationMs} ms",
                                    color = Color(0xFF80DEEA),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "👥 Populasi: ${ses.startPop} → ${ses.endPop} ($popDeltaStr)",
                                        color = if (popDelta >= 0) Color(0xFF81C784) else Color(0xFFFF8A65),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "👶 +${ses.births}  •  🪦 -${ses.deaths}",
                                        color = Color(0xFFE0EAE4),
                                        fontSize = 11.sp
                                    )
                                }

                                if (ses.startStageLabel != ses.endStageLabel) {
                                    Text(
                                        text = "🏛️ Tahap: ${ses.startStageLabel} → ${ses.endStageLabel}",
                                        color = Color(0xFFFFD166),
                                        fontSize = 11.sp
                                    )
                                }

                                if (ses.newBuildingsCount > 0 && ses.newBuildingsSummary.isNotBlank()) {
                                    Text(
                                        text = "🏗️ Binaan Baharu (${ses.newBuildingsCount}): ${ses.newBuildingsSummary}",
                                        color = Color(0xFFA5D6A7),
                                        fontSize = 10.sp
                                    )
                                }

                                if (ses.newDiscoveriesCount > 0) {
                                    Text(
                                        text = "💡 Penemuan Baharu: +${ses.newDiscoveriesCount} ilmu/binaan pertama",
                                        color = Color(0xFF90CAF9),
                                        fontSize = 10.sp
                                    )
                                }

                                if (ses.highlightTexts.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF132019))
                                            .padding(7.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        ses.highlightTexts.forEach { hl ->
                                            Text(
                                                text = "• $hl",
                                                color = Color(0xFFD0DDD5),
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog Butiran Interaktif untuk Setiap Kad Statistik
    selectedTombIdx?.let { idx ->
        val tomb = engine.chronicle.tombstones.getOrNull(idx)
        if (tomb != null) {
            PusaraLifeCardDialog(
                tombName = tomb.name,
                clanName = tomb.clanName,
                birthYear = tomb.birthYear,
                deathYear = tomb.deathYear,
                legacySummary = tomb.legacySummary,
                engine = engine,
                onDismiss = { selectedTombIdx = null },
                onJumpToMap = { x, y ->
                    selectedTombIdx = null
                    onJumpToMap(x, y)
                }
            )
        }
    }

    if (showResourceStockDialog) {
        ResourceStockDialog(
            engine = engine,
            onDismiss = { showResourceStockDialog = false },
            onJumpToVillage = { x, y ->
                showResourceStockDialog = false
                onJumpToMap(x, y)
            },
            onFocusSettler = { s ->
                showResourceStockDialog = false
                onFocusSettler(s)
            }
        )
    }

    activeStatDetail?.let { detailType ->
        StatDetailDialog(
            type = detailType,
            engine = engine,
            onFocusSettler = { s ->
                activeStatDetail = null
                onFocusSettler(s)
            },
            onJumpToMap = { x, y ->
                activeStatDetail = null
                onJumpToMap(x, y)
            },
            onOpenTombstonesTab = {
                activeStatDetail = null
                subTab = 1
            },
            onDismiss = { activeStatDetail = null }
        )
    }
}

@Composable
private fun StatDetailDialog(
    type: StatDetailType,
    engine: WorldEngine,
    onFocusSettler: (Settler) -> Unit,
    onJumpToMap: (Float, Float) -> Unit,
    onOpenTombstonesTab: () -> Unit,
    onDismiss: () -> Unit
) {
    val living = remember(engine.settlers.size, engine.currentDay, engine.currentYear, type) {
        engine.settlers.filter { it.isAlive }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF111C16),
        titleContentColor = Color(0xFFFFD166),
        textContentColor = Color(0xFFE0EAE4),
        title = {
            Text(
                text = "${type.icon} ${type.title}",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (type) {
                    StatDetailType.JIWA_HIDUP -> {
                        val maleCount = living.count { it.gender == Gender.LELAKI }
                        val femaleCount = living.count { it.gender == Gender.PEREMPUAN }
                        val childCount = living.count { it.ageYears < engine.config.adultAge }
                        val elderCount = living.count { it.ageYears >= 55f }
                        val adultCount = living.size - childCount - elderCount
                        val pregnantCount = living.count { it.pregnancyTimer >= 0f }
                        val sickCount = living.count { it.ailment != AilmentType.NONE }

                        DetailSummaryBox {
                            DetailRow("Settler Utama", "${living.size} jiwa (♂ $maleCount • ♀ $femaleCount)", Color(0xFF81C784))
                            DetailRow("Warga Kampung (NPC)", "+${engine.npcCount} jiwa (ringan & automatik)", Color(0xFF4FC3F7))
                            DetailRow("Pecahan Umur", "Kanak $childCount • Dewasa $adultCount • Emas $elderCount", Color(0xFFE0EAE4))
                            if (pregnantCount > 0 || sickCount > 0) {
                                DetailRow("Status Khas", "🤰 Hamil: $pregnantCount  •  🩹 Sakit: $sickCount", Color(0xFFFFE082))
                            }
                        }

                        if (living.isEmpty()) {
                            Text("Tiada penduduk yang masih hidup.", color = Color(0xFF9BB2A3), fontSize = 12.sp)
                        } else {
                            Text("Ketik mana-mana penduduk untuk fokus di peta:", color = Color(0xFF9BB2A3), fontSize = 10.sp)
                            living.sortedWith(compareByDescending<Settler> { it.isChief }.thenByDescending { it.ageYears }).forEach { s ->
                                val gTag = if (s.gender == Gender.LELAKI) "♂" else "♀"
                                val crown = if (s.isChief) "👑 " else ""
                                val statusExtra = when {
                                    s.ailment != AilmentType.NONE -> " • ${s.ailment.icon} ${s.ailment.label}"
                                    s.pregnancyTimer >= 0f -> " • 🤰 Hamil"
                                    else -> ""
                                }
                                ClickableDetailItem(
                                    title = "$crown${s.displayName} ($gTag, ${s.ageYears.toInt()} thn)",
                                    subtitle = "${s.currentAction.icon} ${s.currentAction.label} • ❤️${s.health.toInt()}% • ${engine.getVillageName(s.villageId)}$statusExtra",
                                    badge = "Gen ${s.generation}",
                                    onClick = { onFocusSettler(s) }
                                )
                            }
                        }
                    }

                    StatDetailType.GENERASI -> {
                        val byGen = living.groupBy { it.generation }.toSortedMap()
                        val byClan = living.groupBy { it.clanName }.entries.sortedByDescending { it.value.size }

                        DetailSummaryBox {
                            DetailRow("Generasi Tertinggi", "Gen ${byGen.keys.maxOrNull() ?: 1}", Color(0xFFFFD166))
                            DetailRow("Jumlah Klan Aktif", "${byClan.size} klan", Color(0xFF4FC3F7))
                            if (byClan.isNotEmpty()) {
                                val clanText = byClan.take(5).joinToString(", ") { "${it.key} (${it.value.size})" }
                                Text("Klan Utama: $clanText", color = Color(0xFFB5C7BC), fontSize = 11.sp)
                            }
                        }

                        if (byGen.isEmpty()) {
                            Text("Tiada rekod generasi aktif.", color = Color(0xFF9BB2A3), fontSize = 12.sp)
                        } else {
                            byGen.forEach { (gen, members) ->
                                val gIq = members.map { it.iq }.average().toInt()
                                Text(
                                    text = "Generasi $gen (${members.size} jiwa • Purata IQ $gIq)",
                                    color = Color(0xFFFFD166),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                members.sortedByDescending { it.ageYears }.forEach { s ->
                                    val gTag = if (s.gender == Gender.LELAKI) "♂" else "♀"
                                    val kidsTag = if (s.childrenIds.isNotEmpty()) " • ${s.childrenIds.size} zuriat" else ""
                                    ClickableDetailItem(
                                        title = "${s.displayName} ($gTag, ${s.ageYears.toInt()} thn)",
                                        subtitle = "Klan ${s.clanName} • IQ ${s.iq}$kidsTag",
                                        badge = "📍 Fokus",
                                        onClick = { onFocusSettler(s) }
                                    )
                                }
                            }
                        }
                    }

                    StatDetailType.PURATA_IQ -> {
                        val avgIq = if (living.isEmpty()) 0 else living.map { it.iq }.average().toInt()
                        val maxIq = living.maxOfOrNull { it.iq } ?: 0
                        val minIq = living.minOfOrNull { it.iq } ?: 0
                        val geniusCount = living.count { it.iq >= 75 }

                        DetailSummaryBox {
                            DetailRow("Purata IQ Semasa", "$avgIq", Color(0xFF4FC3F7))
                            DetailRow("Julat IQ", "Tertinggi $maxIq  •  Terendah $minIq", Color(0xFFE0EAE4))
                            DetailRow("Golongan Cendekia (≥75)", "$geniusCount jiwa", Color(0xFFFFD166))
                        }

                        if (living.isEmpty()) {
                            Text("Tiada penduduk aktif.", color = Color(0xFF9BB2A3), fontSize = 12.sp)
                        } else {
                            living.sortedByDescending { it.iq }.forEachIndexed { idx, s ->
                                val rank = "#${idx + 1}"
                                val iqColor = when {
                                    s.iq >= 80 -> Color(0xFFFFD166)
                                    s.iq >= 65 -> Color(0xFF81C784)
                                    else -> Color(0xFFB5C7BC)
                                }
                                ClickableDetailItem(
                                    title = "$rank ${s.displayName}",
                                    subtitle = "Gen ${s.generation} • ${s.ageYears.toInt()} thn • Ilmu alat: ${s.knownCrafts.size} • Cipta: ${s.craftsCreated}",
                                    badge = "IQ ${s.iq}",
                                    badgeColor = iqColor,
                                    onClick = { onFocusSettler(s) }
                                )
                            }
                        }
                    }

                    StatDetailType.KELAHIRAN -> {
                        val pregnant = living.filter { it.pregnancyTimer >= 0f }
                        val bornInWorld = living.filter { it.generation >= 2 }.sortedBy { it.ageYears }
                        val birthChronicles = engine.chronicle.permanentBook
                            .filter { it.narrative.contains("Kelahiran baharu", ignoreCase = true) || it.narrative.contains("melahirkan", ignoreCase = true) }
                            .take(15)

                        DetailSummaryBox {
                            DetailRow("Jumlah Kelahiran", "${engine.chronicle.totalBirths} kelahiran", Color(0xFF81C784))
                            DetailRow("Zuriat Hidup (Gen 2+)", "${bornInWorld.size} jiwa", Color(0xFFE0EAE4))
                            DetailRow("Sedang Mengandung", "${pregnant.size} ibu", Color(0xFFF48FB1))
                        }

                        if (pregnant.isNotEmpty()) {
                            Text("🤰 Ibu Sedang Mengandung", color = Color(0xFFF48FB1), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            pregnant.forEach { m ->
                                val daysLeft = (m.pregnancyTimer / 60f).toInt().coerceAtLeast(1)
                                ClickableDetailItem(
                                    title = m.displayName,
                                    subtitle = "Dijangka bersalin ~$daysLeft hari lagi • ${engine.getVillageName(m.villageId)}",
                                    badge = "📍 Fokus",
                                    onClick = { onFocusSettler(m) }
                                )
                            }
                        }

                        if (bornInWorld.isNotEmpty()) {
                            Text("👶 Zuriat Dilahirkan (Masih Hidup)", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            bornInWorld.forEach { kid ->
                                val parentNames = kid.parentIds.mapNotNull { pid ->
                                    engine.settlers.firstOrNull { it.id == pid }?.baseName
                                }.joinToString(" & ").ifBlank { kid.fatherName ?: "Klan ${kid.clanName}" }
                                val ageStr = if (kid.ageYears < 1f) "< 1 thn (Bayi)" else "${kid.ageYears.toInt()} thn"
                                ClickableDetailItem(
                                    title = "${kid.displayName} ($ageStr)",
                                    subtitle = "Ibu/Bapa: $parentNames • Gen ${kid.generation} • IQ ${kid.iq}",
                                    badge = "📍 Fokus",
                                    onClick = { onFocusSettler(kid) }
                                )
                            }
                        }

                        if (birthChronicles.isNotEmpty()) {
                            Text("📜 Catatan Kelahiran Terkini", color = Color(0xFF90CAF9), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            birthChronicles.forEach { entry ->
                                val hasLoc = entry.x >= 0f && entry.y >= 0f
                                ClickableDetailItem(
                                    title = "${formatWorldYear(entry.year)} H${entry.day}",
                                    subtitle = entry.narrative,
                                    badge = if (hasLoc) "📍 Lihat" else "",
                                    enabled = hasLoc,
                                    onClick = { onJumpToMap(entry.x, entry.y) }
                                )
                            }
                        } else if (bornInWorld.isEmpty() && pregnant.isEmpty()) {
                            Text("Belum ada kelahiran dicatatkan setakat ini.", color = Color(0xFF9BB2A3), fontSize = 12.sp)
                        }
                    }

                    StatDetailType.KEMATIAN -> {
                        val tombs = engine.chronicle.tombstones
                        val deathEntries = engine.chronicle.permanentBook.filter {
                            it.narrative.contains("meragut nyawa", true) ||
                                it.narrative.contains("rebah kehausan", true) ||
                                it.narrative.contains("menamatkan riwayat", true) ||
                                it.narrative.contains("nafas terakhir", true) ||
                                it.narrative.contains("terkorban akibat", true)
                        }
                        DetailSummaryBox {
                            DetailRow("Jumlah Kematian", "${engine.chronicle.totalDeaths} jiwa", Color(0xFFFF8A65))
                            DetailRow("Pusara Direkodkan", "${tombs.size} pusara", Color(0xFFE0EAE4))
                        }

                        if (tombs.isEmpty()) {
                            Text("Alhamdulillah, tiada penduduk meninggal dunia setakat ini.", color = Color(0xFF81C784), fontSize = 12.sp)
                        } else {
                            tombs.take(20).forEach { t ->
                                val lifespan = (t.deathYear - t.birthYear).coerceAtLeast(0)
                                val matchingEntry = deathEntries.firstOrNull { it.year == t.deathYear && it.narrative.contains(t.name, ignoreCase = true) }
                                val hasLoc = matchingEntry != null && matchingEntry.x >= 0f && matchingEntry.y >= 0f
                                ClickableDetailItem(
                                    title = "🪦 ${t.name} (${formatWorldYear(t.birthYear)}–${formatWorldYear(t.deathYear)}, ~$lifespan thn)",
                                    subtitle = "Klan ${t.clanName} • ${t.legacySummary}" + (if (matchingEntry != null) "\n${matchingEntry.narrative}" else ""),
                                    badge = if (hasLoc) "📍 Lokasi" else "",
                                    enabled = hasLoc,
                                    onClick = {
                                        if (matchingEntry != null) onJumpToMap(matchingEntry.x, matchingEntry.y)
                                    }
                                )
                            }
                        }
                    }

                    StatDetailType.PENEMUAN -> {
                        val craftKeys = engine.chronicle.firstDiscoveries.filter { it.startsWith("CRAFT_") }
                        val structKeys = engine.chronicle.firstDiscoveries.filter { it.startsWith("STRUCT_") }
                        val totalPossible = CraftRules.craftLaws.size + CraftRules.structureLaws.size

                        DetailSummaryBox {
                            DetailRow("Jumlah Penemuan", "${engine.chronicle.firstDiscoveries.size} / $totalPossible", Color(0xFFFFD166))
                            DetailRow("Pecahan", "🛠️ Alatan: ${craftKeys.size}  •  ⛺ Binaan: ${structKeys.size}", Color(0xFF90CAF9))
                        }

                        if (engine.chronicle.firstDiscoveries.isEmpty()) {
                            Text("Belum ada alatan atau binaan pertama ditemui.", color = Color(0xFF9BB2A3), fontSize = 12.sp)
                        } else {
                            if (craftKeys.isNotEmpty()) {
                                Text("🛠️ Alatan & Teknologi Ditemui", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                craftKeys.forEach { key ->
                                    val enumName = key.removePrefix("CRAFT_")
                                    val item = runCatching { ItemType.valueOf(enumName) }.getOrNull()
                                    val law = CraftRules.craftLaws.firstOrNull { it.output == item }
                                    val label = item?.label ?: enumName.replace("_", " ")
                                    val entry = engine.chronicle.permanentBook.firstOrNull {
                                        it.narrative.contains(label, ignoreCase = true) && it.narrative.contains("Penemuan", ignoreCase = true)
                                    }
                                    val hasLoc = entry != null && entry.x >= 0f && entry.y >= 0f
                                    val sub = buildString {
                                        if (entry != null) append("${formatWorldYear(entry.year)} H${entry.day} • ")
                                        if (law != null) append("IQ ≥${law.minIq} • ")
                                        append(entry?.narrative ?: law?.discoveryNote ?: "Ditemui secara organik")
                                    }
                                    ClickableDetailItem(
                                        title = "💡 $label",
                                        subtitle = sub,
                                        badge = if (hasLoc) "📍 Lihat" else "",
                                        enabled = hasLoc,
                                        onClick = { if (entry != null) onJumpToMap(entry.x, entry.y) }
                                    )
                                }
                            }
                            if (structKeys.isNotEmpty()) {
                                Text("⛺ Binaan & Kemudahan Ditemui", color = Color(0xFF81C784), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                structKeys.forEach { key ->
                                    val enumName = key.removePrefix("STRUCT_")
                                    val stType = runCatching { StructureType.valueOf(enumName) }.getOrNull()
                                    val law = CraftRules.structureLaws.firstOrNull { it.output == stType }
                                    val label = stType?.label ?: enumName.replace("_", " ")
                                    val builtCount = if (stType != null) engine.structures.count { it.type == stType } else 0
                                    val entry = engine.chronicle.permanentBook.firstOrNull {
                                        it.narrative.contains(label, ignoreCase = true)
                                    }
                                    val hasLoc = entry != null && entry.x >= 0f && entry.y >= 0f
                                    val sub = buildString {
                                        if (entry != null) append("${formatWorldYear(entry.year)} H${entry.day} • ")
                                        if (law != null) append("Era ${law.minStage.label} • ")
                                        append("Aktif di peta: $builtCount")
                                    }
                                    ClickableDetailItem(
                                        title = "🏗️ $label",
                                        subtitle = sub,
                                        badge = if (hasLoc) "📍 Lihat" else "",
                                        enabled = hasLoc,
                                        onClick = { if (entry != null) onJumpToMap(entry.x, entry.y) }
                                    )
                                }
                            }
                        }
                    }

                    StatDetailType.BINAAN -> {
                        val activeStructs = engine.structures.filter { it.type != StructureType.BATU_NISAN }
                        val grouped = activeStructs.groupBy { it.type }.entries.sortedByDescending { it.value.size }
                        val totalStoredFood = activeStructs.sumOf { it.storedFood }

                        DetailSummaryBox {
                            DetailRow("Jumlah Binaan Aktif", "${activeStructs.size} struktur", Color(0xFFFFD166))
                            DetailRow("Makanan Dalam Stor", "$totalStoredFood unit", Color(0xFF81C784))
                            DetailRow("Tahap Tamadun", engine.civStage.label, Color(0xFF90CAF9))
                        }

                        if (grouped.isEmpty()) {
                            Text("Belum ada binaan aktif di atas peta.", color = Color(0xFF9BB2A3), fontSize = 12.sp)
                        } else {
                            grouped.forEach { (stType, list) ->
                                val sample = list.first()
                                val extra = when (stType) {
                                    StructureType.JELAPANG, StructureType.RAK_SALAI -> " • Stok: ${list.sumOf { it.storedFood }}"
                                    StructureType.UNGGUN_API -> " • Menyala: ${list.count { it.fuel > 5f }}/${list.size}"
                                    StructureType.PETAK_TANAMAN -> " • Matang: ${list.count { it.cropProgress >= 95f }}/${list.size}"
                                    StructureType.SEMAIAN_POKOK -> " • Purata tumbuh: ${list.map { it.cropProgress }.average().toInt()}%"
                                    StructureType.JAMBATAN_KAYU -> " • Jambatan lengkap: ${engine.completedBridgeCrossings.size}"
                                    StructureType.MONUMEN_DINASTI -> list.firstOrNull()?.inscription?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
                                    else -> ""
                                }
                                ClickableDetailItem(
                                    title = "${stType.label} ×${list.size}",
                                    subtitle = "Ketik untuk fokus binaan ini di peta$extra",
                                    badge = "📍 Fokus",
                                    onClick = { onJumpToMap(sample.x, sample.y) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (type == StatDetailType.KEMATIAN && engine.chronicle.tombstones.isNotEmpty()) {
                    TextButton(onClick = onOpenTombstonesTab) {
                        Text("Tab Pusara", color = Color(0xFF81C784))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Tutup", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}

@Composable
private fun DetailSummaryBox(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF182820))
            .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content
    )
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color(0xFFB5C7BC), fontSize = 11.sp)
        Text(value, color = valueColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ClickableDetailItem(
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color = Color(0xFF81C784),
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF17241D))
            .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 9.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xFF9BB2A3), fontSize = 10.sp)
        }
        if (badge.isNotBlank()) {
            Text(badge, color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DualLineChartCard(
    title: String,
    series1Label: String,
    series1Color: Color,
    series1Values: List<Float>,
    series2Label: String,
    series2Color: Color,
    series2Values: List<Float>,
    years: List<Int>
) {
    val maxVal = max(10f, max(series1Values.maxOrNull() ?: 10f, series2Values.maxOrNull() ?: 10f))
    val last1 = series1Values.lastOrNull()?.toInt() ?: 0
    val last2 = series2Values.lastOrNull()?.toInt() ?: 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xCC131F19))
            .border(1.dp, Color(0x2AFFFFFF), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = Color(0xFFFFD166), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("● $series1Label: $last1", color = series1Color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text("● $series2Label: $last2", color = series2Color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0C1410))
                .padding(8.dp)
        ) {
            val w = size.width
            val h = size.height
            for (g in 0..3) {
                val gy = h * (g / 3f)
                drawLine(Color(0x1EFFFFFF), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
            }

            fun drawSeries(vals: List<Float>, col: Color) {
                if (vals.isEmpty()) return
                if (vals.size == 1) {
                    val y = h - (vals[0] / maxVal).coerceIn(0f, 1f) * h
                    drawCircle(col, radius = 5f, center = Offset(w * 0.5f, y))
                    return
                }
                val path = Path()
                vals.forEachIndexed { idx, v ->
                    val x = (idx.toFloat() / (vals.size - 1)) * w
                    val y = h - (v / maxVal).coerceIn(0f, 1f) * h
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = col, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
            }

            drawSeries(series2Values, series2Color)
            drawSeries(series1Values, series1Color)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatWorldYear(years.firstOrNull() ?: 1), color = Color(0xFF9BB2A3), fontSize = 10.sp)
            Text("Puncak: ${maxVal.toInt()}", color = Color(0xFF9BB2A3), fontSize = 10.sp)
            Text(formatWorldYear(years.lastOrNull() ?: 1), color = Color(0xFF9BB2A3), fontSize = 10.sp)
        }
    }
}

@Composable
private fun SingleLineChartCard(
    title: String,
    seriesLabel: String,
    lineColor: Color,
    values: List<Float>,
    fixedMax: Float,
    years: List<Int>
) {
    val latest = values.lastOrNull()?.toInt() ?: 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xCC131F19))
            .border(1.dp, Color(0x2AFFFFFF), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = Color(0xFFFFD166), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("$seriesLabel: $latest", color = lineColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0C1410))
                .padding(8.dp)
        ) {
            val w = size.width
            val h = size.height
            for (g in 0..2) {
                val gy = h * (g / 2f)
                drawLine(Color(0x1EFFFFFF), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
            }
            if (values.size == 1) {
                val y = h - (values[0] / fixedMax).coerceIn(0f, 1f) * h
                drawCircle(lineColor, radius = 5f, center = Offset(w * 0.5f, y))
            } else if (values.size > 1) {
                val path = Path()
                values.forEachIndexed { idx, v ->
                    val x = (idx.toFloat() / (values.size - 1)) * w
                    val y = h - (v / fixedMax).coerceIn(0f, 1f) * h
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = lineColor, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatWorldYear(years.firstOrNull() ?: 1), color = Color(0xFF9BB2A3), fontSize = 10.sp)
            Text("Julat IQ: 0 – ${fixedMax.toInt()}", color = Color(0xFF9BB2A3), fontSize = 10.sp)
            Text(formatWorldYear(years.lastOrNull() ?: 1), color = Color(0xFF9BB2A3), fontSize = 10.sp)
        }
    }
}

private fun formatOfflineSpan(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    val hrs = s / 3600L
    val mins = (s % 3600L) / 60L
    val remSec = s % 60L
    return when {
        hrs > 0L && mins > 0L -> "$hrs jam $mins min"
        hrs > 0L -> "$hrs jam"
        mins > 0L -> "$mins minit"
        else -> "$remSec saat"
    }
}

@Composable
private fun SubTabButton(label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) Color(0xFFE07A2F) else Color(0xFF1A2821))
            .border(1.dp, if (active) Color(0xFFFFD166) else Color(0x2AFFFFFF), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC17241D))
            .border(1.dp, Color(0x38FFD166), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = Color(0xFFFFD166), fontWeight = FontWeight.ExtraBold, fontSize = if (value.length > 6) 14.sp else 18.sp, maxLines = 1)
        Text("$label ▸", color = Color(0xFFB5C7BC), fontSize = 10.sp)
    }
}

@Composable
private fun ExportChipButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF20332A))
            .border(1.dp, Color(0x55FFD166), RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(label, color = Color(0xFFFFD166), fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PusaraLifeCardDialog(
    tombName: String,
    clanName: String,
    birthYear: Int,
    deathYear: Int,
    legacySummary: String,
    engine: WorldEngine,
    onDismiss: () -> Unit,
    onJumpToMap: (Float, Float) -> Unit
) {
    val lifespan = (deathYear - birthYear).coerceAtLeast(0)
    // Ekstrak nama asas (perkataan pertama sebelum "dari" / "bin" / "binti" / "(") untuk padanan rekod sejarah
    val baseToken = tombName
        .substringBefore(" dari ")
        .substringBefore(" bin ")
        .substringBefore(" binti ")
        .substringBefore(" (")
        .trim()

    val lifeEvents = engine.chronicle.permanentBook
        .filter { entry ->
            entry.year in birthYear..deathYear && (
                entry.narrative.contains(tombName, ignoreCase = true) ||
                    (baseToken.length >= 3 && entry.narrative.contains(baseToken, ignoreCase = true))
                )
        }
        .sortedWith(compareBy<ChronicleEntry> { it.year }.thenBy { it.day })

    val deathEntry = lifeEvents.lastOrNull {
        it.year == deathYear && (
            it.narrative.contains("meninggal", ignoreCase = true) ||
                it.narrative.contains("terkorban", ignoreCase = true) ||
                it.narrative.contains("pergi", ignoreCase = true)
            )
    }

    val graveStruct = engine.structures.firstOrNull { st ->
        st.type == StructureType.BATU_NISAN && (
            st.inscription.contains(tombName, ignoreCase = true) ||
                (baseToken.length >= 3 && st.inscription.contains(baseToken, ignoreCase = true) && st.clanName.equals(clanName, ignoreCase = true))
            )
    }

    val locX = graveStruct?.x ?: deathEntry?.x ?: -1f
    val locY = graveStruct?.y ?: deathEntry?.y ?: -1f
    val hasLoc = locX >= 0f && locY >= 0f

    val livingClanMembers = engine.settlers.count { it.isAlive && it.clanName.equals(clanName, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101C16),
        titleContentColor = Color(0xFFFFD166),
        textContentColor = Color(0xFFE0EAE4),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "🪦 Kad Riwayat Hidup",
                    fontSize = 12.sp,
                    color = Color(0xFF81C784),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = tombName,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFFD166)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailSummaryBox {
                    DetailRow("Hayat", "${formatWorldYear(birthYear)} – ${formatWorldYear(deathYear)} (~$lifespan tahun)", Color(0xFFE0EAE4))
                    DetailRow("Klan", clanName, Color(0xFFFFD166))
                    DetailRow("Waris Klan Hidup", "$livingClanMembers jiwa", Color(0xFF81C784))
                    if (legacySummary.isNotBlank()) {
                        DetailRow("Legasi", legacySummary, Color(0xFFB5C7BC))
                    }
                }

                if (deathEntry != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x33FF7043))
                            .border(1.dp, Color(0x44FF7043), RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Catatan Pemergian (${formatWorldYear(deathEntry.year)} H${deathEntry.day})",
                            color = Color(0xFFFFAB91),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = deathEntry.narrative,
                            color = Color(0xFFE0EAE4),
                            fontSize = 11.sp
                        )
                    }
                }

                Text(
                    text = "📜 Jejak Sejarah (${lifeEvents.size} catatan)",
                    color = Color(0xFFFFD166),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )

                if (lifeEvents.isEmpty()) {
                    Text(
                        text = "Tiada catatan sejarah tambahan ditemui dalam Buku Tawarikh untuk $tombName.",
                        color = Color(0xFF9BB2A3),
                        fontSize = 11.sp
                    )
                } else {
                    lifeEvents.forEach { ev ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xAA17241D))
                                .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${formatWorldYear(ev.year)} • Hari ${ev.day}",
                                color = Color(0xFF81C784),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = ev.narrative,
                                color = Color(0xFFE0EAE4),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasLoc) {
                    TextButton(onClick = { onJumpToMap(locX, locY) }) {
                        Text("📍 Lokasi Pusara", color = Color(0xFF81C784), fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Tutup", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}
