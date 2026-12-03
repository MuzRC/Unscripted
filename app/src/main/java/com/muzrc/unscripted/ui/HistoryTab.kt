package com.muzrc.unscripted.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.unscripted.engine.WorldEngine

@Composable
fun HistoryTabContent(
    engine: WorldEngine,
    onJumpToMap: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by remember { mutableIntStateOf(0) } // 0=Kronik, 1=Pusara, 2=Ringkasan
    var majorOnly by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column {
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

        // 3 Sub-Tab Utama
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SubTabButton("📜 Kronik", subTab == 0, Modifier.weight(1f)) { subTab = 0 }
            SubTabButton("🪦 Pusara (${engine.chronicle.tombstones.size})", subTab == 1, Modifier.weight(1f)) { subTab = 1 }
            SubTabButton("📊 Ringkasan", subTab == 2, Modifier.weight(1f)) { subTab = 2 }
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

                    // Senarai Penempatan / Kampung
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

                    // Senarai Penemuan Ilmu & Struktur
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
            .padding(vertical = 8.dp, horizontal = 6.dp),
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
