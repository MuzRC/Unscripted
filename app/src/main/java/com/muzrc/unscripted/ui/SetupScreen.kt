package com.muzrc.unscripted.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.unscripted.BuildConfig
import com.muzrc.unscripted.data.SaveSlotMeta
import com.muzrc.unscripted.data.UserSettings
import com.muzrc.unscripted.engine.*
import com.muzrc.unscripted.update.UpdateInfo

@Composable
fun SetupScreen(
    initialConfig: WorldConfig,
    saveSlots: List<SaveSlotMeta>,
    settings: UserSettings,
    isCheckingUpdate: Boolean,
    updateStatusMessage: String?,
    updateInfo: UpdateInfo?,
    onStartNewWorld: (WorldConfig) -> Unit,
    onLoadSlot: (String) -> Unit,
    onImportFile: () -> Unit,
    onDeleteSlot: (String) -> Unit,
    onUpdateSettings: (UserSettings) -> Unit,
    onManualCheckUpdate: () -> Unit,
    onStartUpdate: (UpdateInfo) -> Unit
) {
    var config by remember { mutableStateOf(initialConfig) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Mula, 1=Muat Dunia, 2=Tetapan
    var showCustomNames by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0E1713), Color(0xFF16241D), Color(0xFF0D1411))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header Ringkas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "UNSCRIPTED",
                    color = Color(0xFFE8F5E9),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "Simulasi Tamadun Tanpa Skrip • v${BuildConfig.VERSION_NAME}",
                    color = Color(0xFF9BB2A3),
                    fontSize = 11.sp
                )
            }
            if (updateInfo != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF2E7D32))
                        .clickable { activeTab = 2 }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("⬆️ v${updateInfo.versionName}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Kandungan mengikut Tab
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (updateInfo != null) {
                            GlassCard(borderColor = Color(0xFF66BB6A)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Versi Baharu v${updateInfo.versionName} Tersedia!",
                                            color = Color(0xFFA5D6A7),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            updateInfo.releaseNotes.take(110),
                                            color = Color(0xFFD0DDD4),
                                            fontSize = 11.sp
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = { onStartUpdate(updateInfo) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White, disabledContentColor = Color(0xAAFFFFFF))
                                    ) {
                                        Text("Kemas Kini", fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        // 1. Identiti Dunia & Kod Seed
                        GlassCard {
                            SectionTitle("1. Identiti Dunia & Peta")
                            OutlinedTextField(
                                value = config.worldName,
                                onValueChange = { config = config.copy(worldName = it) },
                                label = { Text("Nama Tamadun") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = glassFieldColors()
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = config.seed,
                                    onValueChange = { config = config.copy(seed = it) },
                                    label = { Text("Kod Seed Peta") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    colors = glassFieldColors()
                                )
                                Button(
                                    onClick = { config = config.copy(seed = WorldConfig.generateRandomSeed()) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B4136), contentColor = Color.White, disabledContentColor = Color(0xAAFFFFFF))
                                ) {
                                    Text("Rawak")
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            ChipSelector(
                                title = "Saiz Peta",
                                options = MapSizePreset.entries,
                                selected = config.mapSize,
                                labelOf = { it.label },
                                onSelect = { config = config.copy(mapSize = it) }
                            )
                            Spacer(Modifier.height(8.dp))
                            ChipSelector(
                                title = "Bentuk Muka Bumi",
                                options = TerrainPreset.entries,
                                selected = config.terrainPreset,
                                labelOf = { it.label },
                                onSelect = { config = config.copy(terrainPreset = it) }
                            )
                        }

                        // 2. Kumpulan Perintis
                        GlassCard {
                            SectionTitle("2. Kumpulan Perintis (${config.pioneerCount} Orang)")
                            Slider(
                                value = config.pioneerCount.toFloat(),
                                onValueChange = { config = config.copy(pioneerCount = it.toInt()) },
                                valueRange = 4f..12f,
                                steps = 7,
                                colors = SliderDefaults.colors(thumbColor = Color(0xFFFFB74D), activeTrackColor = Color(0xFFFFB74D))
                            )
                            ChipSelector(
                                title = "Taburan IQ",
                                options = IqDistribution.entries,
                                selected = config.iqDistribution,
                                labelOf = { it.label },
                                onSelect = { config = config.copy(iqDistribution = it) }
                            )
                            Spacer(Modifier.height(8.dp))
                            ChipSelector(
                                title = "Kecenderungan Sifat",
                                options = TraitBias.entries,
                                selected = config.traitBias,
                                labelOf = { it.label },
                                onSelect = { config = config.copy(traitBias = it) }
                            )
                            Spacer(Modifier.height(8.dp))
                            ChipSelector(
                                title = "Tema Nama Tamadun",
                                options = NamingTheme.entries,
                                selected = config.namingTheme,
                                labelOf = { it.label },
                                onSelect = { config = config.copy(namingTheme = it) }
                            )
                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                onClick = { showCustomNames = !showCustomNames },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    if (showCustomNames) "▲ Tutup Sunting Nama Perintis" else "✎ Sunting Nama Perintis (Pilihan)",
                                    color = Color(0xFFFFD166),
                                    fontSize = 12.sp
                                )
                            }
                            if (showCustomNames) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    for (idx in 0 until config.pioneerCount) {
                                        val curVal = config.customPioneerNames.getOrNull(idx) ?: ""
                                        OutlinedTextField(
                                            value = curVal,
                                            onValueChange = { typed ->
                                                val mutable = MutableList(config.pioneerCount) { i ->
                                                    config.customPioneerNames.getOrNull(i) ?: ""
                                                }
                                                mutable[idx] = typed
                                                config = config.copy(customPioneerNames = mutable)
                                            },
                                            label = { Text("Perintis #${idx + 1} (kosong = auto)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = glassFieldColors()
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Bekalan Awal
                        GlassCard {
                            SectionTitle("3. Bekalan Tools Awal (${if (config.startingTools.isEmpty()) "0 Barang - Tangan Kosong" else "${config.startingTools.size} dipilih"})")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StartingTool.entries.forEach { tool ->
                                    val active = tool in config.startingTools
                                    FilterChip(
                                        selected = active,
                                        onClick = {
                                            val next = config.startingTools.toMutableSet()
                                            if (active) next.remove(tool) else next.add(tool)
                                            config = config.copy(startingTools = next)
                                        },
                                        label = { Text(tool.label, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }

                        // 4. Alam, Cuaca & Skala Masa
                        GlassCard {
                            SectionTitle("4. Alam, Cuaca & Skala Masa")
                            ChipSelector(
                                title = "Kitaran Cuaca",
                                options = WeatherPreset.entries,
                                selected = config.weatherPreset,
                                labelOf = { it.label },
                                onSelect = { config = config.copy(weatherPreset = it) }
                            )
                            Spacer(Modifier.height(8.dp))
                            ChipSelector(
                                title = "Hidupan Liar",
                                options = WildlifePreset.entries,
                                selected = config.wildlifePreset,
                                labelOf = { it.label },
                                onSelect = { config = config.copy(wildlifePreset = it) }
                            )
                            Spacer(Modifier.height(8.dp))
                            ChipSelector(
                                title = "Nisbah Tahun Simulasi (Dewasa: 16 Tahun)",
                                options = listOf(12, 8, 4, 24),
                                selected = config.daysPerYear,
                                labelOf = {
                                    when (it) {
                                        12 -> "1:12 (Default - Pantas)"
                                        8 -> "1:8 (Lebih Pantas)"
                                        4 -> "1:4 (Ultra Pantas)"
                                        24 -> "1:24 (Klasik - 4 Musim)"
                                        else -> "1:$it"
                                    }
                                },
                                onSelect = { config = config.copy(daysPerYear = it) }
                            )
                        }

                        Button(
                            onClick = { onStartNewWorld(config) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE07A2F), contentColor = Color.White, disabledContentColor = Color(0xAAFFFFFF))
                        ) {
                            Text(
                                text = "MULAKAN SIMULASI",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = Color.White
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }

                1 -> {
                    // Tab Muat Dunia
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Muat & Sambung Dunia", color = Color(0xFFFFD166), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        OutlinedButton(
                            onClick = onImportFile,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFD166))
                        ) {
                            Text("📂 Import Fail (.sav) Dari Storan Telefon")
                        }
                        saveSlots.forEach { slot ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xCC16241D))
                                    .border(
                                        1.dp,
                                        if (slot.exists) Color(0x44FFD166) else Color(0x22FFFFFF),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = slot.exists) { onLoadSlot(slot.slotId) }
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(slot.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                                    if (slot.exists) {
                                        TextButton(onClick = { onDeleteSlot(slot.slotId) }) {
                                            Text("Padam", color = Color(0xFFEF6C6C), fontSize = 11.sp)
                                        }
                                    }
                                }
                                if (slot.exists) {
                                    Text(
                                        "${formatWorldYear(slot.year)} • ${slot.population} Jiwa • ${slot.civStageLabel}",
                                        fontSize = 12.sp,
                                        color = Color(0xFFFFD166)
                                    )
                                    Text("Disimpan: ${slot.savedAtText}", fontSize = 11.sp, color = Color(0xFF9BB2A3))
                                } else {
                                    Text("Slot kosong", fontSize = 11.sp, color = Color(0xFF708578))
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Tab Tetapan & Kemas Kini Manual
                    SettingsTabContent(
                        settings = settings,
                        inSimulation = false,
                        isCheckingUpdate = isCheckingUpdate,
                        updateStatusMessage = updateStatusMessage,
                        updateInfo = updateInfo,
                        onUpdateSettings = onUpdateSettings,
                        onManualCheckUpdate = onManualCheckUpdate,
                        onStartUpdate = onStartUpdate
                    )
                }
            }
        }

        // Bar Tab Bawah Bersepadu (Skrin Mula)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xEE0B120F))
                .border(1.dp, Color(0x22FFFFFF))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SetupNavTab("🏕️ Mula", activeTab == 0, Modifier.weight(1f)) { activeTab = 0 }
            SetupNavTab("📂 Muat Dunia", activeTab == 1, Modifier.weight(1f)) { activeTab = 1 }
            SetupNavTab(
                label = if (updateInfo != null) "⚙️ Tetapan •" else "⚙️ Tetapan",
                active = activeTab == 2,
                modifier = Modifier.weight(1f)
            ) { activeTab = 2 }
        }
    }
}

@Composable
private fun SetupNavTab(label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) Color(0xFFE07A2F) else Color(0xFF17241D))
            .border(1.dp, if (active) Color(0xFFFFD166) else Color(0x22FFFFFF), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun GlassCard(
    borderColor: Color = Color(0x2AFFFFFF),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xB814201A))
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(12.dp),
        content = content
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = Color(0xFFFFD166),
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun <T> ChipSelector(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
    Text(title, color = Color(0xFFB5C7BC), fontSize = 12.sp)
    Spacer(Modifier.height(4.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { item ->
            val isSel = item == selected
            FilterChip(
                selected = isSel,
                onClick = { onSelect(item) },
                label = { Text(labelOf(item), fontSize = 12.sp) }
            )
        }
    }
}

@Composable
private fun glassFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color(0xFFE0EAE4),
    focusedBorderColor = Color(0xFFFFB74D),
    unfocusedBorderColor = Color(0x44FFFFFF),
    focusedLabelColor = Color(0xFFFFB74D),
    unfocusedLabelColor = Color(0xFF9BB2A3)
)
