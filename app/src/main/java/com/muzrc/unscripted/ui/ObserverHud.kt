package com.muzrc.unscripted.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.unscripted.data.UserSettings
import com.muzrc.unscripted.engine.*
import com.muzrc.unscripted.i18n.tr
import com.muzrc.unscripted.update.UpdateInfo

enum class SimTab(private val enLabel: String, private val msLabel: String) {
    PETA("🗺️ Map", "🗺️ Peta"),
    SEJARAH("📜 History", "📜 Sejarah"),
    PENDUDUK("👥 Settlers", "👥 Penduduk"),
    TETAPAN("⚙️ Settings", "⚙️ Tetapan");

    val label: String get() = tr(enLabel, msLabel)
}

@Composable
fun ObserverHud(
    engine: WorldEngine,
    camera: CameraState,
    stats: HudStats,
    selectedSettler: Settler?,
    followSelected: Boolean,
    overlayMode: MapOverlayMode,
    onCycleOverlayMode: () -> Unit,
    activePower: DivinePower? = null,
    onSelectPower: (DivinePower?) -> Unit = {},
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onRecenter: () -> Unit,
    onDockFollow: () -> Unit,
    onFollowNext: () -> Unit,
    settings: UserSettings,
    isCheckingUpdate: Boolean,
    updateStatusMessage: String?,
    updateInfo: UpdateInfo?,
    onSpeedChange: (Int) -> Unit,
    onToggleFollow: () -> Unit,
    onUpdateSettings: (UserSettings) -> Unit,
    onManualCheckUpdate: () -> Unit,
    onStartUpdate: (UpdateInfo) -> Unit,
    onJumpTo: (Float, Float) -> Unit,
    onSelectSettler: (Settler?) -> Unit,
    onOpenSaveMenu: () -> Unit,
    onExportChronicleMd: () -> Unit,
    onExportChronicleTxt: () -> Unit,
    onExitToSetup: () -> Unit
) {
    var activeTab by remember { mutableStateOf(SimTab.PETA) }
    var inspectorExpanded by remember { mutableStateOf(false) }
    var tickerExpanded by remember { mutableStateOf(true) }
    var showResourceDialog by remember { mutableStateOf(false) }
    var showPowerDialog by remember { mutableStateOf(false) }
    val screenCfg = LocalConfiguration.current
    val isLandscape = screenCfg.screenWidthDp > screenCfg.screenHeightDp || screenCfg.screenHeightDp < 500
    val dayShort = tr("D", "H")
    val stageDisplayLabel = if (stats.civStage == CivStage.ERA_DINASTI && stats.dynastyNumber > 0) {
        val roman = engine.toRoman(stats.dynastyNumber)
        val suffix = if (engine.dynastyName.isNotBlank()) " (${engine.dynastyName})" else ""
        tr("Dynasty Era $roman$suffix", "Era Dinasti $roman$suffix")
    } else {
        stats.civStage.label
    }

    LaunchedEffect(selectedSettler == null) {
        if (selectedSettler == null) inspectorExpanded = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // BAR ATAS 2 BARIS INFO + KAWALAN LAJU
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xD60D1612))
                .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "📅 ${formatWorldYear(stats.year)} • $dayShort${stats.day} (${stats.season.label}) • ${stats.weather.label} ${stats.temperatureC}°C",
                    color = Color(0xFFE8F5E9),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showResourceDialog = true },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("👥 ${stats.population}", color = Color(0xFFFFD166), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("🍗 ${stats.totalFood}", color = Color(0xFFFFB74D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("🏕️ ${stats.villageCount}", color = Color(0xFF81C784), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("🧬 Gen ${stats.maxGeneration}", color = Color(0xFF80DEEA), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(0 to "⏸", 1 to "1x", 3 to "3x", 10 to "10x").forEach { (spd, lbl) ->
                        HudPill(text = lbl, active = engine.speedMultiplier == spd) {
                            onSpeedChange(spd)
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (followSelected && selectedSettler != null) {
                        HudPill(text = tr("🎯 Follow", "🎯 Ikut"), active = true, onClick = onToggleFollow)
                    }
                    if (stats.activeFestivals > 0) {
                        Text("🎉", fontSize = 12.sp)
                    }
                    if (stats.activeFires > 0) {
                        Text("🔥${stats.activeFires}", color = Color(0xFFFF5722), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    if (stats.autoThrottled || engine.speedMultiplier >= 10 || NativeSimBridge.isAvailable) {
                        val rustBadge = if (NativeSimBridge.isAvailable) "🦀" else ""
                        Text(
                            text = if (stats.autoThrottled) "⚡$rustBadge${stats.fps}fps" else "$rustBadge${stats.fps}fps",
                            color = if (stats.autoThrottled) Color(0xFFFF8A65) else Color(0xFF9BB2A3),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    HudPill(text = "💾", active = false, onClick = onOpenSaveMenu)
                }
            }
        }

        // JALUR SUMBER TAMADUN NIPIS
        if (activeTab == SimTab.PETA) {
            ResourceHudStrip(
                stats = stats,
                onClick = { showResourceDialog = true },
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }

        // BANNER MOD KUASA LANGIT AKTIF
        if (activePower != null && activeTab == SimTab.PETA) {
            val pBg = if (activePower.isBlessing) Color(0xE6143A29) else Color(0xE6471616)
            val pBd = if (activePower.isBlessing) Color(0xFF69F0AE) else Color(0xFFFF5252)
            val pTxt = if (activePower.isBlessing) Color(0xFFB9F6CA) else Color(0xFFFFCDD2)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pBg)
                    .border(1.dp, pBd, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr(
                        "⚡ ${activePower.icon} ${activePower.label} — Tap on the map to cast",
                        "⚡ ${activePower.icon} ${activePower.label} — Ketik atas peta untuk lepaskan"
                    ),
                    color = pTxt,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tr("✕ Cancel", "✕ Batal"),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x44000000))
                        .clickable { onSelectPower(null) }
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }

        // BANNER FENOMENA ALAM AKTIF
        val liveEvent = engine.activeEvent
        if (liveEvent != null && activeTab == SimTab.PETA) {
            val isDisaster = liveEvent.type.isDisaster
            val bgCol = if (isDisaster) Color(0xDD4A1818) else Color(0xDD153D2C)
            val bdCol = if (isDisaster) Color(0xAAFF7043) else Color(0xAA69F0AE)
            val txtCol = if (isDisaster) Color(0xFFFFCCBC) else Color(0xFFB9F6CA)
            val tagPrefix = if (isDisaster) tr("DISASTER", "BENCANA") else tr("BLESSING", "RAHMAT")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgCol)
                    .border(1.dp, bdCol, RoundedCornerShape(10.dp))
                    .clickable {
                        if (liveEvent.epicentreX >= 0f && liveEvent.epicentreY >= 0f) {
                            onJumpTo(liveEvent.epicentreX, liveEvent.epicentreY)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${liveEvent.type.icon} $tagPrefix: ${liveEvent.type.label}",
                    color = txtCol,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = tr("📍 Focus", "📍 Fokus"),
                    color = Color(0xFFFFE082),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }

        // RUANGAN TENGAH
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                SimTab.PETA -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 8.dp, top = 4.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (settings.showMinimap) {
                            MinimapOverlay(
                                engine = engine,
                                camera = camera,
                                mapSizeDp = if (isLandscape) 80.dp else 100.dp,
                                onJumpTo = onJumpTo
                            )
                        }
                        HudPill(
                            text = "🎨 ${overlayMode.shortLabel}",
                            active = overlayMode != MapOverlayMode.NORMAL,
                            onClick = onCycleOverlayMode
                        )
                        HudPill(
                            text = if (activePower != null) "⚡ ${activePower.icon}" else tr("⚡ Powers", "⚡ Kuasa"),
                            active = activePower != null,
                            onClick = { showPowerDialog = true }
                        )
                        if (overlayMode != MapOverlayMode.NORMAL) {
                            val legendText = when (overlayMode) {
                                MapOverlayMode.KESUBURAN -> tr("Green: Fertile • Gold: Farms", "Hijau: Subur • Emas: Kebun")
                                MapOverlayMode.DENAI -> tr("Orange: Trails • Blue: Bridges", "Oren: Denai • Biru: Jambatan")
                                MapOverlayMode.HUBUNGAN -> tr("Green: Peaceful • Red: Hostile", "Hijau: Damai • Merah: Musuh")
                                MapOverlayMode.WILAYAH -> tr("Color: Realms • Purple: Spotted Site • Red: Spotted Den", "Warna: Kerajaan • Ungu: Misteri Dikesan • Merah: Sarang Dikesan")
                                MapOverlayMode.NORMAL -> ""
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xCC0D1612))
                                    .border(1.dp, Color(0x44FFD166), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(legendText, color = Color(0xFFE8F5E9), fontSize = 9.sp)
                            }
                        }
                    }

                    // KOTAK BERITA LANGSUNG
                    val hideTickerForInspector = isLandscape && inspectorExpanded && selectedSettler != null && selectedSettler.isAlive
                    if (!hideTickerForInspector) Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 8.dp, bottom = 6.dp, end = 66.dp)
                            .widthIn(max = if (isLandscape) 330.dp else 285.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xC60D1612))
                            .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(12.dp))
                            .padding(horizontal = 9.dp, vertical = if (tickerExpanded) 8.dp else 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val chiefTag = if (stats.chiefName.isNotBlank()) " • 👑 ${stats.chiefName}" else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { tickerExpanded = !tickerExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$stageDisplayLabel$chiefTag",
                                color = Color(0xFFFFD166),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (tickerExpanded) "▾" else "▴",
                                color = Color(0xFFFFE082),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                        if (tickerExpanded) {
                            engine.chronicle.liveTicker.take(if (isLandscape) 2 else 3).forEach { ev ->
                                Text(
                                    text = "${formatWorldYear(ev.year)} $dayShort${ev.day}: ${ev.text}",
                                    color = Color(0xFFD5E2D9),
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { onJumpTo(ev.x, ev.y) }
                                )
                            }
                        }
                    }

                    // KAWALAN IKUT SETTLER, ZOOM & FOKUS SEMULA
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 8.dp, bottom = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xD60D1612))
                            .border(1.dp, Color(0x38FFD166), RoundedCornerShape(12.dp))
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ZoomDockButton(
                            symbol = "🎯",
                            fontSizeSp = 14,
                            active = followSelected,
                            onClick = onDockFollow
                        )
                        if (followSelected) {
                            HorizontalDivider(
                                modifier = Modifier.width(24.dp),
                                color = Color(0x22FFFFFF)
                            )
                            ZoomDockButton(
                                symbol = "⏭",
                                fontSizeSp = 14,
                                onClick = onFollowNext
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.width(24.dp),
                            color = Color(0x22FFFFFF)
                        )
                        ZoomDockButton("+", onClick = onZoomIn)
                        HorizontalDivider(
                            modifier = Modifier.width(24.dp),
                            color = Color(0x22FFFFFF)
                        )
                        ZoomDockButton("−", onClick = onZoomOut)
                        HorizontalDivider(
                            modifier = Modifier.width(24.dp),
                            color = Color(0x22FFFFFF)
                        )
                        ZoomDockButton("⌖", fontSizeSp = 15, onClick = onRecenter)
                    }

                    // KAD INSPEKTOR SETTLER
                    if (selectedSettler != null && selectedSettler.isAlive) {
                        val bottomClear = when {
                            !inspectorExpanded -> 8.dp
                            isLandscape -> 8.dp
                            tickerExpanded -> 158.dp
                            else -> 54.dp
                        }
                        SettlerInspectorCard(
                            engine = engine,
                            settler = selectedSettler,
                            isFollowing = followSelected,
                            expanded = inspectorExpanded,
                            onToggleExpand = { inspectorExpanded = !inspectorExpanded },
                            onToggleFollow = onToggleFollow,
                            onSelectRelative = { rel ->
                                onSelectSettler(rel)
                                onJumpTo(rel.x, rel.y)
                            },
                            onClose = {
                                inspectorExpanded = false
                                onSelectSettler(null)
                            },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 8.dp, top = 4.dp, bottom = bottomClear)
                                .widthIn(
                                    max = if (inspectorExpanded) {
                                        if (isLandscape) 270.dp else 252.dp
                                    } else {
                                        if (isLandscape) 260.dp else 224.dp
                                    }
                                )
                        )
                    }
                }

                SimTab.SEJARAH -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xEE0D1511))
                    ) {
                        HistoryTabContent(
                            engine = engine,
                            onJumpToMap = { x, y ->
                                onJumpTo(x, y)
                                activeTab = SimTab.PETA
                            },
                            onFocusSettler = { s ->
                                onSelectSettler(s)
                                onJumpTo(s.x, s.y)
                                activeTab = SimTab.PETA
                            },
                            onExportMarkdown = onExportChronicleMd,
                            onExportPlainText = onExportChronicleTxt
                        )
                    }
                }

                SimTab.PENDUDUK -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xEE0D1511))
                    ) {
                        RosterTabContent(
                            engine = engine,
                            settlers = engine.settlers.toList(),
                            onPick = { s ->
                                onSelectSettler(s)
                                onJumpTo(s.x, s.y)
                                activeTab = SimTab.PETA
                            }
                        )
                    }
                }

                SimTab.TETAPAN -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xEE0D1511))
                    ) {
                        SettingsTabContent(
                            settings = settings,
                            inSimulation = true,
                            isCheckingUpdate = isCheckingUpdate,
                            updateStatusMessage = updateStatusMessage,
                            updateInfo = updateInfo,
                            onUpdateSettings = onUpdateSettings,
                            onManualCheckUpdate = onManualCheckUpdate,
                            onStartUpdate = onStartUpdate,
                            onOpenSaveMenu = onOpenSaveMenu,
                            onExitToSetup = onExitToSetup
                        )
                    }
                }
            }
        }

        // BAR TAB BAWAH BERSEPADU
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xF00B120F))
                .border(1.dp, Color(0x22FFFFFF))
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SimTab.entries.forEach { tab ->
                val isSel = tab == activeTab
                val label = if (tab == SimTab.TETAPAN && updateInfo != null) "${tab.label} •" else tab.label
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSel) Color(0xFFE07A2F) else Color(0xFF17241D))
                        .border(1.dp, if (isSel) Color(0xFFFFD166) else Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                        .clickable { activeTab = tab }
                        .padding(vertical = 9.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showResourceDialog) {
        ResourceStockDialog(
            engine = engine,
            onDismiss = { showResourceDialog = false },
            onJumpToVillage = { x, y ->
                showResourceDialog = false
                activeTab = SimTab.PETA
                onJumpTo(x, y)
            },
            onFocusSettler = { s ->
                showResourceDialog = false
                activeTab = SimTab.PETA
                onSelectSettler(s)
                onJumpTo(s.x, s.y)
            }
        )
    }

    if (showPowerDialog) {
        DivinePowerPickerDialog(
            activePower = activePower,
            onPick = { picked ->
                onSelectPower(picked)
                showPowerDialog = false
            },
            onDismiss = { showPowerDialog = false }
        )
    }
}

@Composable
private fun RosterTabContent(
    engine: WorldEngine,
    settlers: List<Settler>,
    onPick: (Settler) -> Unit
) {
    val ageShort = tr("y", "t")
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = tr("Living Settlers (${settlers.size})", "Senarai Penduduk Hidup (${settlers.size})"),
            color = Color(0xFFFFD166),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            settlers.forEach { s ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xCC17241D))
                        .border(
                            1.dp,
                            if (s.isChief) Color(0x88FFD700) else Color(0x22FFFFFF),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onPick(s) }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = (if (s.isChief) "👑 " else "") + s.fullNameWithTitle(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color.White
                        )
                        Text(
                            text = "${s.currentAction.icon} ${s.currentAction.label} • ${engine.getVillageName(s.villageId)}",
                            fontSize = 11.sp,
                            color = Color(0xFF9BB2A3)
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("IQ ${s.iq} • ${s.ageYears.toInt()}$ageShort", fontSize = 11.sp, color = Color(0xFFFFD166), fontWeight = FontWeight.Bold)
                        Text(
                            text = if (s.ailment != AilmentType.NONE) s.ailment.icon else if (s.pregnancyTimer >= 0f) "🤰" else "❤️${s.health.toInt()}%",
                            fontSize = 10.sp,
                            color = Color(0xFFB5C7BC)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimapOverlay(
    engine: WorldEngine,
    camera: CameraState,
    onJumpTo: (Float, Float) -> Unit,
    mapSizeDp: androidx.compose.ui.unit.Dp = 100.dp,
    modifier: Modifier = Modifier
) {
    val mapDp = mapSizeDp
    val minimapBitmap = remember(engine.terrain) {
        val n = engine.gridSize
        val px = IntArray(n * n)
        val grass = 0xFF283D2D.toInt()
        val water = 0xFF2D6E8E.toInt()
        for (i in 0 until n * n) {
            px[i] = if (engine.terrain[i] == 1.toByte()) water else grass
        }
        Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }
    val minimapPaint = remember { Paint().apply { isFilterBitmap = false } }
    val minimapDst = remember { RectF() }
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

            minimapDst.set(0f, 0f, size.width, size.height)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawBitmap(minimapBitmap, null, minimapDst, minimapPaint)
            }

            // Kabus Penerokaan pada Peta Mini: sembunyikan tapak & sarang yang belum pernah dikesan
            for (site in engine.mysterySites) {
                if (!site.discovered && site.knownByVillagesMask == 0) continue
                drawCircle(
                    color = if (site.discovered) Color(0xFF69F0AE) else Color(0xFFCE93D8),
                    radius = 2.8f,
                    center = Offset(site.x * sx, site.y * sy)
                )
            }
            for (den in engine.predatorDens) {
                if (den.discoveredMask == 0) continue
                drawCircle(
                    color = Color(0xFFFF5252),
                    radius = 2.5f,
                    center = Offset(den.x * sx, den.y * sy)
                )
            }
            for (v in engine.villages) {
                val k = v.kingdomId?.let { kid -> engine.kingdoms.firstOrNull { it.id == kid } }
                val col = if (k != null) Color(k.colorHex) else when (v.id) { 1 -> Color(0xFFFFD166); 2 -> Color(0xFF4FC3F7); else -> Color(0xFF69F0AE) }
                drawCircle(
                    color = col,
                    radius = if (k != null && k.capitalVillageId == v.id) 5f else 4f,
                    center = Offset(v.centerX * sx, v.centerY * sy),
                    style = Stroke(width = 1.6f)
                )
            }

            for (f in engine.wildfires) {
                drawCircle(Color(0xFFFF3D00), radius = 2.6f, center = Offset(f.x * sx, f.y * sy))
            }

            val sList = engine.settlers
            val dotStep = (sList.size / 180).coerceAtLeast(1)
            for (i in 0 until sList.size step dotStep) {
                val s = sList[i]
                drawCircle(
                    color = if (s.isChief) Color(0xFFFFD700) else Color(0xFFE8F5E9),
                    radius = if (s.isChief) 2.5f else 1.5f,
                    center = Offset(s.x * sx, s.y * sy)
                )
            }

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
    isFollowing: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleFollow: () -> Unit,
    onSelectRelative: (Settler) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ageShort = tr("y", "t")
    if (!expanded) {
        val statusIcon = when {
            settler.ailment != AilmentType.NONE -> " ${settler.ailment.icon}"
            settler.pregnancyTimer >= 0f -> " 🤰"
            else -> ""
        }
        val hpColor = when {
            settler.health < 45f -> Color(0xFFFF6B6B)
            settler.health < 75f -> Color(0xFFFFD166)
            else -> Color(0xFF66BB6A)
        }
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xDA0F1914))
                .border(1.dp, if (settler.isChief) Color(0xFFFFD700) else Color(0x66FFD166), RoundedCornerShape(12.dp))
                .clickable { onToggleExpand() }
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${if (settler.isChief) "👑 " else ""}${settler.baseName} (${settler.gender.symbol} • ${settler.ageYears.toInt()}$ageShort)$statusIcon",
                    color = Color(0xFFFFD166),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    Text(
                        text = "▾",
                        color = Color(0xFFFFE082),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onToggleExpand() }.padding(horizontal = 2.dp)
                    )
                    Text(
                        text = "✕",
                        color = Color(0xFFD0DDD4),
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { onClose() }.padding(horizontal = 2.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${settler.currentAction.icon} ${settler.currentAction.label}",
                    color = Color(0xFFE0EAE4),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "♥${settler.health.toInt()}%",
                    color = hpColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
        return
    }

    val spouse = settler.spouseId?.let { id -> engine.settlers.firstOrNull { it.id == id && it.isAlive } }
    val livingChildren = engine.settlers.filter { it.id in settler.childrenIds && it.isAlive }
    val yrUnit = tr("Yrs", "Thn")

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xE60F1914))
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
            Column(modifier = Modifier.weight(1f).clickable { onToggleExpand() }) {
                Text(
                    text = (if (settler.isChief) "👑 " else "") + settler.fullNameWithTitle(),
                    color = Color(0xFFFFD166),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    "Gen ${settler.generation} • ${settler.ageYears.toInt()} $yrUnit • IQ ${settler.iq} • ${settler.gender.symbol} • ${engine.getVillageName(settler.villageId)}",
                    color = Color(0xFFB5C7BC),
                    fontSize = 10.sp
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("▴", color = Color(0xFFFFE082), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onToggleExpand() }.padding(4.dp))
                Text("✕", color = Color.White, fontSize = 15.sp, modifier = Modifier.clickable { onClose() }.padding(4.dp))
            }
        }

        if (settler.ailment != AilmentType.NONE) {
            Text(
                text = tr("${settler.ailment.icon} Condition: ${settler.ailment.label}", "${settler.ailment.icon} Status: ${settler.ailment.label}"),
                color = Color(0xFFFF6B6B),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        }
        if (settler.pregnancyTimer >= 0f) {
            Text(tr("🤰 Pregnant", "🤰 Sedang Mengandung"), color = Color(0xFFF48FB1), fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        }

        val traitsText = if (settler.traits.isEmpty()) {
            tr("Growing up...", "Membesar...")
        } else {
            settler.traits.joinToString(", ") { it.label }
        }
        Text(
            text = tr("Traits: $traitsText", "Sifat: $traitsText"),
            color = Color(0xFFA5D6A7),
            fontSize = 11.sp
        )
        Text(
            text = "${settler.currentAction.icon} ${settler.thoughtText}",
            color = Color.White,
            fontSize = 11.sp
        )

        MeterRow(tr("Health", "Kesihatan"), settler.health, Color(0xFF66BB6A))
        MeterRow(tr("Hydration", "Dahaga"), 100f - settler.thirst, Color(0xFF4FC3F7))
        MeterRow(tr("Satiety", "Kenyang"), 100f - settler.hunger, Color(0xFFFFB74D))
        MeterRow(tr("Energy", "Tenaga"), settler.energy, Color(0xFFAED581))
        MeterRow(tr("Morale", "Morale"), settler.morale, Color(0xFFBA68C8))

        if (spouse != null || livingChildren.isNotEmpty() || settler.fatherName != null) {
            HorizontalDivider(color = Color(0x22FFFFFF), modifier = Modifier.padding(vertical = 2.dp))
            Text(
                tr("Lineage & Clan (${settler.clanName})", "Salasilah & Klan (${settler.clanName})"),
                color = Color(0xFFFFD166),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            if (spouse != null) {
                Text(
                    text = tr("❤️ Spouse: ${spouse.displayName} (tap to focus)", "❤️ Pasangan: ${spouse.displayName} (ketik fokus)"),
                    color = Color(0xFFFFAB91),
                    fontSize = 10.sp,
                    modifier = Modifier.clickable { onSelectRelative(spouse) }
                )
            }
            if (livingChildren.isNotEmpty()) {
                val kidsPreview = livingChildren.take(3).joinToString(", ") { it.baseName }
                Text(
                    text = tr("👶 Children (${livingChildren.size}): $kidsPreview", "👶 Anak (${livingChildren.size}): $kidsPreview"),
                    color = Color(0xFFC8E6C9),
                    fontSize = 10.sp
                )
            }
        }

        val bagSummary = if (settler.inventory.isEmpty()) {
            tr("Empty", "Kosong")
        } else {
            settler.inventory.entries.joinToString(", ") { "${it.key.label}×${it.value}" }
        }
        Text(tr("Bag: $bagSummary", "Beg: $bagSummary"), color = Color(0xFFD0DDD4), fontSize = 10.sp)

        if (settler.knownCrafts.isNotEmpty()) {
            val craftsText = settler.knownCrafts.joinToString(", ") { it.label }
            Text(tr("Knowledge: $craftsText", "Ilmu: $craftsText"), color = Color(0xFF90CAF9), fontSize = 10.sp)
        }

        if (settler.personalDiary.isNotEmpty()) {
            Text(
                tr("Diary: ${settler.personalDiary.first()}", "Diari: ${settler.personalDiary.first()}"),
                color = Color(0xFF9BB2A3),
                fontSize = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(2.dp))
        HudPill(
            text = if (isFollowing) {
                tr("🎯 Following Settler (Stop)", "🎯 Sedang Ikut Watak (Henti)")
            } else {
                tr("🎯 Follow Settler (Camera)", "🎯 Ikut Watak (Camera Follow)")
            },
            active = isFollowing,
            onClick = onToggleFollow
        )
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
private fun ZoomDockButton(
    symbol: String,
    fontSizeSp: Int = 18,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Color(0xFFE07A2F) else Color(0xFF1A2A22))
            .border(
                width = if (active) 1.dp else 0.dp,
                color = if (active) Color(0xFFFFD166) else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            color = if (active) Color.White else Color(0xFFFFE082),
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DivinePowerPickerDialog(
    activePower: DivinePower?,
    onPick: (DivinePower?) -> Unit,
    onDismiss: () -> Unit
) {
    var tabIdx by remember { mutableIntStateOf(if (activePower != null && !activePower.isBlessing) 1 else 0) }
    val powers = remember(tabIdx) {
        DivinePower.entries.filter { if (tabIdx == 0) it.isBlessing else !it.isBlessing }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101B15),
        titleContentColor = Color(0xFFFFD166),
        textContentColor = Color(0xFFE0EAE4),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("⚡ Divine Powers (Map)", "⚡ Kuasa Langit (Peta)"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    text = tr(
                        "Pick a power, then tap anywhere on the map to cast freely at any time.",
                        "Pilih kuasa, kemudian ketik mana-mana lokasi di atas peta (bebas guna bila-bila masa)."
                    ),
                    color = Color(0xFF9BB2A3),
                    fontSize = 11.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 390.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val blessSel = tabIdx == 0
                    val curseSel = tabIdx == 1
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (blessSel) Color(0xFF1D4D36) else Color(0xFF17241D))
                            .border(1.dp, if (blessSel) Color(0xFF69F0AE) else Color(0x28FFFFFF), RoundedCornerShape(10.dp))
                            .clickable { tabIdx = 0 }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tr("✨ Blessings (6)", "✨ Rahmat (6)"), color = if (blessSel) Color(0xFFB9F6CA) else Color(0xFF9BB2A3), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (curseSel) Color(0xFF541C1C) else Color(0xFF17241D))
                            .border(1.dp, if (curseSel) Color(0xFFFF5252) else Color(0x28FFFFFF), RoundedCornerShape(10.dp))
                            .clickable { tabIdx = 1 }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tr("💀 Curses (6)", "💀 Sumpahan (6)"), color = if (curseSel) Color(0xFFFFCDD2) else Color(0xFF9BB2A3), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                powers.forEach { power ->
                    val isSel = activePower == power
                    val bg = when {
                        isSel && power.isBlessing -> Color(0xFF21523A)
                        isSel -> Color(0xFF5A1F1F)
                        else -> Color(0xFF16241C)
                    }
                    val bd = when {
                        isSel && power.isBlessing -> Color(0xFF69F0AE)
                        isSel -> Color(0xFFFF5252)
                        power.isBlessing -> Color(0x3369F0AE)
                        else -> Color(0x33FF7043)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .border(1.dp, bd, RoundedCornerShape(10.dp))
                            .clickable { onPick(power) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(power.icon, fontSize = 20.sp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = power.label,
                                color = if (power.isBlessing) Color(0xFFE8F5E9) else Color(0xFFFFE0B2),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = power.description,
                                color = Color(0xFFA8BDB0),
                                fontSize = 10.sp
                            )
                        }
                        if (isSel) {
                            Text(tr("ACTIVE", "AKTIF"), color = Color(0xFFFFD166), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (activePower != null) {
                TextButton(onClick = { onPick(null) }) {
                    Text(tr("Cancel Power Mode", "Batal Mod Kuasa"), color = Color(0xFFFF8A65))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Close", "Tutup"), color = Color(0xFFFFD166))
            }
        }
    )
}
