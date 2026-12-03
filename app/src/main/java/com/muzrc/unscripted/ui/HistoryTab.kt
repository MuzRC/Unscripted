package com.muzrc.unscripted.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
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
import com.muzrc.unscripted.engine.WorldEngine
import com.muzrc.unscripted.engine.YearlySnapshot
import kotlin.math.max

@Composable
fun HistoryTabContent(
    engine: WorldEngine,
    onJumpToMap: (Float, Float) -> Unit,
    onExportMarkdown: () -> Unit,
    onExportPlainText: () -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by remember { mutableIntStateOf(0) } // 0=Kronik, 1=Pusara, 2=Ringkas, 3=Graf
    var majorOnly by remember { mutableStateOf(false) }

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

        // 4 Sub-Tab Utama
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            SubTabButton("📜 Kronik", subTab == 0, Modifier.weight(1f)) { subTab = 0 }
            SubTabButton("🪦 Pusara", subTab == 1, Modifier.weight(1f)) { subTab = 1 }
            SubTabButton("📊 Ringkas", subTab == 2, Modifier.weight(1f)) { subTab = 2 }
            SubTabButton("📈 Graf", subTab == 3, Modifier.weight(1f)) { subTab = 3 }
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
                                    text = "T${entry.year} H${entry.day} • ${entry.eraTitle}",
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
                    engine.chronicle.tombstones.forEach { t ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xCC17241D))
                                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "🪦 ${t.name} (T${t.birthYear} – T${t.deathYear})",
                                color = Color(0xFFE0EAE4),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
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
                        StatTile("Jiwa Hidup", "${engine.settlers.size}", Modifier.weight(1f))
                        StatTile("Generasi", "Gen $maxGen", Modifier.weight(1f))
                        StatTile("Purata IQ", "$avgIq", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StatTile("Kelahiran", "${engine.chronicle.totalBirths}", Modifier.weight(1f))
                        StatTile("Kematian", "${engine.chronicle.totalDeaths}", Modifier.weight(1f))
                        StatTile("Penemuan", "${engine.chronicle.firstDiscoveries.size}", Modifier.weight(1f))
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
                                    Text("🏕️ ${v.name} (Tahun ${v.foundedYear})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(
                                        text = "👥 $pop jiwa • Tetua: ${chief?.displayName ?: "Belum dilantik"}",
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
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Tahap Tamadun & Ilmu", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Tahap Semasa: ${engine.civStage.label}", color = Color.White, fontSize = 12.sp)
                        Text("Binaan Aktif: ${engine.structures.size} struktur", color = Color(0xFFB5C7BC), fontSize = 11.sp)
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
            // Garisan grid halus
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
            Text("T${years.firstOrNull() ?: 1}", color = Color(0xFF9BB2A3), fontSize = 10.sp)
            Text("Puncak: ${maxVal.toInt()}", color = Color(0xFF9BB2A3), fontSize = 10.sp)
            Text("T${years.lastOrNull() ?: 1}", color = Color(0xFF9BB2A3), fontSize = 10.sp)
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
            Text("T${years.firstOrNull() ?: 1}", color = Color(0xFF9BB2A3), fontSize = 10.sp)
            Text("Julat IQ: 0 – ${fixedMax.toInt()}", color = Color(0xFF9BB2A3), fontSize = 10.sp)
            Text("T${years.lastOrNull() ?: 1}", color = Color(0xFF9BB2A3), fontSize = 10.sp)
        }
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
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC17241D))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(10.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = Color(0xFFFFD166), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        Text(label, color = Color(0xFF9BB2A3), fontSize = 10.sp)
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
