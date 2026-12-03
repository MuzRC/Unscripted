package com.muzrc.unscripted.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.unscripted.engine.*

@Composable
fun ObserverHud(
    engine: WorldEngine,
    camera: CameraState,
    stats: HudStats,
    selectedSettler: Settler?,
    isMuted: Boolean,
    keepScreenOn: Boolean,
    onSpeedChange: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onJumpTo: (Float, Float) -> Unit,
    onSelectSettler: (Settler?) -> Unit,
    onOpenSaveMenu: () -> Unit,
    onExitToSetup: () -> Unit
) {
    var showBookDialog by remember { mutableStateOf(false) }
    var showRosterDialog by remember { mutableStateOf(false) }
    var showMinimap by remember { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(8.dp)
    ) {
        // BAR ATAS (Dark Glass HUD)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xC80D1612))
                .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "T${stats.year} • H${stats.day} (${stats.season.label}) • ${stats.weather.label} ${stats.temperatureC}°C",
                    color = Color(0xFFE8F5E9),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "👥${stats.population} 🍖${stats.totalFood} 🏕️${stats.villageCount} G${stats.maxGeneration}",
                    color = Color(0xFFFFD166),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Kawalan kelajuan & suis utiliti
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(0 to "⏸", 1 to "1x", 3 to "3x", 10 to "10x", 20 to "20x").forEach { (spd, lbl) ->
                    val active = engine.speedMultiplier == spd
                    HudPill(text = lbl, active = active, onClick = { onSpeedChange(spd) })
                }
                Spacer(Modifier.width(4.dp))
                HudPill(text = if (isMuted) "🔇" else "🔊", active = !isMuted, onClick = onToggleMute)
                HudPill(text = if (keepScreenOn) "☀️ Kekal" else "🌙 Auto", active = keepScreenOn, onClick = onToggleKeepScreenOn)
                HudPill(text = "🗺️ Peta", active = showMinimap, onClick = { showMinimap = !showMinimap })
                HudPill(text = "💾 Simpan", active = false, onClick = onOpenSaveMenu)
                HudPill(text = "🏠 Menu", active = false, onClick = onExitToSetup)
                if (stats.activeFires > 0) {
                    Text("🔥Api:${stats.activeFires}", color = Color(0xFFFF5722), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                if (stats.autoThrottled) {
                    Text("⚡Throttle", color = Color(0xFFFF8A65), fontSize = 10.sp)
                }
            }
        }

        // PETA MINI INTERAKTIF (Kanan Atas di bawah Bar Utama)
        if (showMinimap) {
            MinimapOverlay(
                engine = engine,
                camera = camera,
                onJumpTo = onJumpTo,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 74.dp)
            )
        }

        // KOTAK BERITA LANGSUNG (Kiri Bawah)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .widthIn(max = 260.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xBD0D1612))
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(12.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val chiefTag = if (stats.chiefName.isNotBlank()) " • 👑 ${stats.chiefName}" else ""
            Text(
                text = "${stats.civStage.label}$chiefTag",
                color = Color(0xFFFFD166),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            engine.chronicle.liveTicker.take(3).forEach { ev ->
                Text(
                    text = "T${ev.year} H${ev.day}: ${ev.text}",
                    color = Color(0xFFD5E2D9),
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onJumpTo(ev.x, ev.y) }
                )
            }
        }

        // LACI PANTAS (Kanan Bawah)
        Column(
            modifier = Modifier.align(Alignment.BottomEnd),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.End
        ) {
            HudPill(text = "📜 Sejarah", active = false, onClick = { showBookDialog = true })
            HudPill(text = "👥 Penduduk", active = false, onClick = { showRosterDialog = true })
        }

        // KAD INSPEKTOR SETTLER (Dengan Salasilah Keluarga, Status Tetua, & Perubatan)
        if (selectedSettler != null && selectedSettler.isAlive) {
            SettlerInspectorCard(
                engine = engine,
                settler = selectedSettler,
                onSelectRelative = { rel ->
                    onSelectSettler(rel)
                    onJumpTo(rel.x, rel.y)
                },
                onFollow = { onJumpTo(selectedSettler.x, selectedSettler.y) },
                onClose = { onSelectSettler(null) },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(top = 74.dp, bottom = 92.dp)
                    .widthIn(max = 265.dp)
            )
        }
    }

    if (showBookDialog) {
        ChronicleBookDialog(
            chronicle = engine.chronicle,
            onDismiss = { showBookDialog = false }
        )
    }

    if (showRosterDialog) {
        RosterDialog(
            engine = engine,
            settlers = engine.settlers.toList(),
            onPick = { s ->
                showRosterDialog = false
                onSelectSettler(s)
                onJumpTo(s.x, s.y)
            },
            onDismiss = { showRosterDialog = false }
        )
    }
}

@Composable
private fun MinimapOverlay(
    engine: WorldEngine,
    camera: CameraState,
    onJumpTo: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val mapDp = 104.dp
    Box(
        modifier = modifier
            .size(mapDp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC0D1612))
            .border(1.dp, Color(0x44FFD166), RoundedCornerShape(10.dp))
            .padding(3.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(engine.gridSize) {
                    detectTapGestures { offset ->
                        val wx = (offset.x / size.width) * engine.gridSize
                        val wy = (offset.y / size.height) * engine.gridSize
                        onJumpTo(wx.coerceIn(0f, engine.gridSize.toFloat()), wy.coerceIn(0f, engine.gridSize.toFloat()))
                    }
                }
        ) {
            val n = engine.gridSize
            val sx = size.width / n
            val sy = size.height / n

            drawRect(Color(0xFF283D2D), size = size)

            // Lukis sungai secara sampel ringan (setiap 4 petak)
            val step = (n / 48).coerceAtLeast(2)
            for (gy in 0 until n step step) {
                for (gx in 0 until n step step) {
                    if (engine.terrain[gy * n + gx] == 1.toByte()) {
                        drawRect(
                            color = Color(0xFF2D6E8E),
                            topLeft = Offset(gx * sx, gy * sy),
                            size = Size(step * sx + 1f, step * sy + 1f)
                        )
                    }
                }
            }

            // Lukis pusat kampung
            for (v in engine.villages) {
                drawCircle(
                    color = if (v.id == 1) Color(0xFFFFD166) else Color(0xFF4FC3F7),
                    radius = 4f,
                    center = Offset(v.centerX * sx, v.centerY * sy),
                    style = Stroke(width = 1.5f)
                )
            }

            // Lukis kebakaran padang
            for (f in engine.wildfires) {
                drawCircle(Color(0xFFFF3D00), radius = 2.6f, center = Offset(f.x * sx, f.y * sy))
            }

            // Lukis penduduk
            for (s in engine.settlers) {
                drawCircle(
                    color = if (s.isChief) Color(0xFFFFD700) else Color(0xFFE8F5E9),
                    radius = if (s.isChief) 2.5f else 1.5f,
                    center = Offset(s.x * sx, s.y * sy)
                )
            }

            // Petak fokus kamera semasa
            val cx = camera.worldX * sx
            val cy = camera.worldY * sy
            drawRect(
                color = Color.White,
                topLeft = Offset(cx - 7f, cy - 7f),
                size = Size(14f, 14f),
                style = Stroke(width = 1.2f)
            )
        }
    }
}

@Composable
private fun HudPill(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Color(0xFFE07A2F) else Color(0xFF1D2C24))
            .border(1.dp, if (active) Color(0xFFFFD166) else Color(0x33FFFFFF), RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SettlerInspectorCard(
    engine: WorldEngine,
    settler: Settler,
    onSelectRelative: (Settler) -> Unit,
    onFollow: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spouse = settler.spouseId?.let { id -> engine.settlers.firstOrNull { it.id == id && it.isAlive } }
    val livingChildren = engine.settlers.filter { it.id in settler.childrenIds && it.isAlive }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xDD0F1914))
            .border(1.dp, if (settler.isChief) Color(0xFFFFD700) else Color(0x55FFD166), RoundedCornerShape(14.dp))
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = (if (settler.isChief) "👑 " else "") + settler.fullNameWithTitle(),
                    color = Color(0xFFFFD166),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    "Gen ${settler.generation} • ${settler.ageYears.toInt()} Thn • IQ ${settler.iq} • ${settler.gender.symbol} • ${engine.getVillageName(settler.villageId)}",
                    color = Color(0xFFB5C7BC),
                    fontSize = 10.sp
                )
            }
            Text("✕", color = Color.White, fontSize = 15.sp, modifier = Modifier.clickable { onClose() }.padding(4.dp))
        }

        if (settler.ailment != AilmentType.NONE) {
            Text(
                text = "${settler.ailment.icon} Status: ${settler.ailment.label}",
                color = Color(0xFFFF6B6B),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        }
        if (settler.pregnancyTimer >= 0f) {
            Text("🤰 Sedang Mengandung", color = Color(0xFFF48FB1), fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        }

        Text(
            text = "Sifat: ${if (settler.traits.isEmpty()) "Membesar..." else settler.traits.joinToString(", ") { it.label }}",
            color = Color(0xFFA5D6A7),
            fontSize = 11.sp
        )
        Text(
            text = "${settler.currentAction.icon} ${settler.thoughtText}",
            color = Color.White,
            fontSize = 11.sp
        )

        MeterRow("Kesihatan", settler.health, Color(0xFF66BB6A))
        MeterRow("Dahaga", 100f - settler.thirst, Color(0xFF4FC3F7))
        MeterRow("Kenyang", 100f - settler.hunger, Color(0xFFFFB74D))
        MeterRow("Tenaga", settler.energy, Color(0xFFAED581))
        MeterRow("Morale", settler.morale, Color(0xFFBA68C8))

        // Salasilah Ringkas
        if (spouse != null || livingChildren.isNotEmpty() || settler.fatherName != null) {
            HorizontalDivider(color = Color(0x22FFFFFF), modifier = Modifier.padding(vertical = 2.dp))
            Text("Salasilah & Klan (${settler.clanName})", color = Color(0xFFFFD166), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            if (spouse != null) {
                Text(
                    text = "❤️ Pasangan: ${spouse.displayName} (ketik fokus)",
                    color = Color(0xFFFFAB91),
                    fontSize = 10.sp,
                    modifier = Modifier.clickable { onSelectRelative(spouse) }
                )
            }
            if (livingChildren.isNotEmpty()) {
                Text(
                    text = "👶 Anak (${livingChildren.size}): ${livingChildren.take(3).joinToString(", ") { it.baseName }}",
                    color = Color(0xFFC8E6C9),
                    fontSize = 10.sp
                )
            }
        }

        val bagSummary = if (settler.inventory.isEmpty()) "Kosong" else settler.inventory.entries.joinToString(", ") { "${it.key.label}×${it.value}" }
        Text("Beg: $bagSummary", color = Color(0xFFD0DDD4), fontSize = 10.sp)

        if (settler.knownCrafts.isNotEmpty()) {
            Text("Ilmu: ${settler.knownCrafts.joinToString(", ") { it.label }}", color = Color(0xFF90CAF9), fontSize = 10.sp)
        }

        if (settler.personalDiary.isNotEmpty()) {
            Text("Diari: ${settler.personalDiary.first()}", color = Color(0xFF9BB2A3), fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        TextButton(onClick = onFollow, contentPadding = PaddingValues(0.dp)) {
            Text("📍 Fokus Kamera", color = Color(0xFFFFD166), fontSize = 11.sp)
        }
    }
}

@Composable
private fun MeterRow(label: String, value: Float, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Color(0xFF9BB2A3), fontSize = 10.sp, modifier = Modifier.width(56.dp))
        LinearProgressIndicator(
            progress = { (value / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = color,
            trackColor = Color(0x33FFFFFF)
        )
    }
}

@Composable
private fun ChronicleBookDialog(chronicle: ChronicleEngine, onDismiss: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D18),
        titleContentColor = Color(0xFFFFD166),
        textContentColor = Color(0xFFE0EAE4),
        title = { Text("Buku Tawarikh Tamadun") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudPill("Sejarah (${chronicle.permanentBook.size})", tab == 0) { tab = 0 }
                    HudPill("Pusara (${chronicle.tombstones.size})", tab == 1) { tab = 1 }
                }
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (tab == 0) {
                        if (chronicle.permanentBook.isEmpty()) {
                            Text("Belum ada catatan sejarah besar.", fontSize = 12.sp)
                        }
                        chronicle.permanentBook.forEach { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1D2A23))
                                    .padding(8.dp)
                            ) {
                                Text("T${entry.year} H${entry.day} • ${entry.eraTitle}", color = Color(0xFFFFD166), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(entry.narrative, fontSize = 12.sp, color = Color.White)
                            }
                        }
                    } else {
                        if (chronicle.tombstones.isEmpty()) {
                            Text("Tiada penduduk meninggal dunia setakat ini.", fontSize = 12.sp)
                        }
                        chronicle.tombstones.forEach { t ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1D2A23))
                                    .padding(8.dp)
                            ) {
                                Text("${t.name} (T${t.birthYear} – T${t.deathYear})", color = Color(0xFFCFD8DC), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(t.legacySummary, color = Color(0xFF9BB2A3), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun RosterDialog(engine: WorldEngine, settlers: List<Settler>, onPick: (Settler) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D18),
        titleContentColor = Color(0xFFFFD166),
        textContentColor = Color(0xFFE0EAE4),
        title = { Text("Penduduk Hidup (${settlers.size})") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                settlers.forEach { s ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1D2A23))
                            .clickable { onPick(s) }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                (if (s.isChief) "👑 " else "") + s.fullNameWithTitle(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color.White
                            )
                            Text(
                                "${s.currentAction.icon} ${s.currentAction.label} • ${engine.getVillageName(s.villageId)}",
                                fontSize = 11.sp,
                                color = Color(0xFF9BB2A3)
                            )
                        }
                        Text("IQ ${s.iq} • ${s.ageYears.toInt()}t", fontSize = 11.sp, color = Color(0xFFFFD166))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
