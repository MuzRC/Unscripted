package com.muzrc.unscripted

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.unscripted.audio.SoundEngine
import com.muzrc.unscripted.data.AppPreferences
import com.muzrc.unscripted.data.SaveManager
import com.muzrc.unscripted.data.SaveSlotMeta
import com.muzrc.unscripted.data.UserSettings
import com.muzrc.unscripted.engine.*
import com.muzrc.unscripted.ui.*
import com.muzrc.unscripted.update.UpdateCheckResult
import com.muzrc.unscripted.update.UpdateChecker
import com.muzrc.unscripted.update.UpdateInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot

class MainActivity : ComponentActivity() {
    private val soundEngine = SoundEngine()
    private lateinit var appPrefs: AppPreferences
    private lateinit var saveManager: SaveManager
    private lateinit var worldEngine: WorldEngine
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var inSimulation = false
    private var offlineCatchUpEnabled = true
    private var isCatchingUpFlag = false
    private var pausedAtMs = 0L
    private val pendingOfflineSignal = mutableStateOf<Pair<Long, Long>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appPrefs = AppPreferences(applicationContext)
        val savedSettings = appPrefs.load()
        soundEngine.isMuted = savedSettings.isMuted
        soundEngine.volumeScale = savedSettings.volumeScale
        offlineCatchUpEnabled = savedSettings.offlineCatchUp

        saveManager = SaveManager(applicationContext)
        if (appPrefs.consumeOneTimeLegacySaveWipe()) {
            saveManager.deleteAllSaves()
        }
        worldEngine = WorldEngine(WorldConfig(), soundEngine).apply {
            autoSaveIntervalYears = savedSettings.autoSaveIntervalYears
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                UnscriptedApp(initialSettings = savedSettings)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        soundEngine.setAppPaused(true)
        if (inSimulation) {
            if (offlineCatchUpEnabled && worldEngine.speedMultiplier > 0 && !isCatchingUpFlag) {
                pausedAtMs = System.currentTimeMillis()
            } else {
                pausedAtMs = 0L
            }
            bgScope.launch { saveManager.autoSave(worldEngine) }
        }
    }

    override fun onResume() {
        super.onResume()
        soundEngine.setAppPaused(false)
        if (inSimulation && pausedAtMs > 0L) {
            val elapsedSec = ((System.currentTimeMillis() - pausedAtMs) / 1000L).coerceAtLeast(0L)
            pausedAtMs = 0L
            if (offlineCatchUpEnabled && worldEngine.speedMultiplier > 0 && !isCatchingUpFlag && elapsedSec >= 30L) {
                pendingOfflineSignal.value = System.nanoTime() to elapsedSec
            }
        }
    }

    private fun updateKeepScreenOn(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    @Composable
    private fun UnscriptedApp(initialSettings: UserSettings) {
        val scope = rememberCoroutineScope()
        var isSimulating by remember { mutableStateOf(false) }
        var saveSlots by remember { mutableStateOf<List<SaveSlotMeta>>(emptyList()) }
        var settings by remember { mutableStateOf(initialSettings) }

        var isCheckingUpdate by remember { mutableStateOf(false) }
        var updateStatusMessage by remember { mutableStateOf<String?>(null) }
        var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
        var downloadingUpdate by remember { mutableStateOf(false) }
        var downloadProgress by remember { mutableFloatStateOf(0f) }
        var downloadText by remember { mutableStateOf("Memulakan muat turun...") }

        var frameTick by remember { mutableLongStateOf(0L) }
        var hudStats by remember { mutableStateOf(worldEngine.getHudStats()) }
        var selectedSettlerId by remember { mutableStateOf<Int?>(null) }
        var followSelected by remember { mutableStateOf(false) }
        var overlayMode by remember { mutableStateOf(MapOverlayMode.NORMAL) }
        var activePower by remember { mutableStateOf<DivinePower?>(null) }
        var showSaveDialog by remember { mutableStateOf(false) }
        var isCatchingUp by remember { mutableStateOf(false) }
        var catchUpProgress by remember { mutableFloatStateOf(0f) }
        var catchUpReport by remember { mutableStateOf<OfflineCatchUpReport?>(null) }

        val camera = remember { CameraState(125f, 125f, 26f) }

        fun applySettings(next: UserSettings) {
            settings = next
            appPrefs.save(next)
            soundEngine.isMuted = next.isMuted
            soundEngine.volumeScale = next.volumeScale
            worldEngine.autoSaveIntervalYears = next.autoSaveIntervalYears
            offlineCatchUpEnabled = next.offlineCatchUp
        }

        fun runManualUpdateCheck() {
            if (isCheckingUpdate) return
            isCheckingUpdate = true
            updateStatusMessage = "Menyemak versi terkini di GitHub..."
            scope.launch {
                when (val res = UpdateChecker.checkForUpdateDetailed()) {
                    is UpdateCheckResult.Available -> {
                        updateInfo = res.info
                        updateStatusMessage = "Versi baharu v${res.info.versionName} dijumpai!"
                    }
                    is UpdateCheckResult.UpToDate -> {
                        updateInfo = null
                        updateStatusMessage = "Aplikasi sudah versi terkini (v${res.currentVersion})."
                    }
                    is UpdateCheckResult.Error -> {
                        updateStatusMessage = res.message
                    }
                }
                isCheckingUpdate = false
            }
        }

        fun startForegroundUpdate(info: UpdateInfo) {
            downloadingUpdate = true
            downloadProgress = 0f
            downloadText = "Menghubungi GitHub Releases..."
            scope.launch {
                val ok = UpdateChecker.downloadAndInstallForeground(
                    context = this@MainActivity,
                    info = info,
                    onProgress = { p, txt ->
                        downloadProgress = p
                        downloadText = txt
                    }
                )
                downloadingUpdate = false
                if (!ok) {
                    Toast.makeText(this@MainActivity, "Muat turun kemaskini gagal.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val exportLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    val ok = saveManager.exportToUri(worldEngine, uri)
                    Toast.makeText(
                        this@MainActivity,
                        if (ok) "Dunia berjaya dieksport (.sav)" else "Gagal eksport fail.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        val exportChronicleMdLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/markdown")
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    val text = worldEngine.chronicle.exportMarkdown(worldEngine)
                    val ok = saveManager.exportTextToUri(text, uri)
                    Toast.makeText(
                        this@MainActivity,
                        if (ok) "Buku Tawarikh (.md) berjaya dieksport!" else "Gagal eksport tawarikh.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        val exportChronicleTxtLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/plain")
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    val text = worldEngine.chronicle.exportPlainText(worldEngine)
                    val ok = saveManager.exportTextToUri(text, uri)
                    Toast.makeText(
                        this@MainActivity,
                        if (ok) "Buku Tawarikh (.txt) berjaya dieksport!" else "Gagal eksport tawarikh.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        val importLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    val ok = saveManager.importFromUri(worldEngine, uri)
                    if (ok) {
                        centerCameraOnCamp(camera)
                        followSelected = false
                        appPrefs.setWasInSimulation(true)
                        isSimulating = true
                        inSimulation = true
                        Toast.makeText(this@MainActivity, "Dunia berjaya diimport!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@MainActivity, "Fail simpanan tidak sah.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        var lastHandledOfflineId by remember { mutableLongStateOf(0L) }

        // Muat senarai slot + sambung automatik dunia terakhir jika Android tutup proses latar belakang
        LaunchedEffect(Unit) {
            saveSlots = saveManager.listSlots()
            if (appPrefs.wasInSimulation() && !isSimulating) {
                val loaded = saveManager.loadLatestAutoSave(worldEngine)
                if (loaded) {
                    worldEngine.autoSaveIntervalYears = settings.autoSaveIntervalYears
                    worldEngine.speedMultiplier = 1
                    centerCameraOnCamp(camera)
                    selectedSettlerId = null
                    followSelected = false
                    hudStats = worldEngine.getHudStats()
                    isSimulating = true
                    inSimulation = true
                    if (settings.offlineCatchUp && worldEngine.lastSavedAtMs > 0L) {
                        val awaySec = ((System.currentTimeMillis() - worldEngine.lastSavedAtMs) / 1000L).coerceAtLeast(0L)
                        if (awaySec >= 30L) {
                            pendingOfflineSignal.value = System.nanoTime() to awaySec
                        }
                    }
                } else {
                    appPrefs.setWasInSimulation(false)
                }
            }
        }

        LaunchedEffect(isSimulating, settings.keepScreenOn) {
            updateKeepScreenOn(isSimulating && settings.keepScreenOn)
            inSimulation = isSimulating
        }

        // Pemprosesan Simulasi Masa Tiada (Offline Catch-Up — tidak membatalkan kunci LaunchedEffect)
        LaunchedEffect(pendingOfflineSignal.value, isSimulating) {
            val signal = pendingOfflineSignal.value ?: return@LaunchedEffect
            val (reqId, pendingSec) = signal
            if (!isSimulating || reqId == lastHandledOfflineId || pendingSec < 30L || !settings.offlineCatchUp) {
                return@LaunchedEffect
            }
            lastHandledOfflineId = reqId
            isCatchingUp = true
            isCatchingUpFlag = true
            catchUpProgress = 0f
            try {
                val report = withContext(Dispatchers.Default) {
                    worldEngine.runOfflineCatchUp(
                        elapsedRealSec = pendingSec,
                        maxHours = settings.maxOfflineHours,
                        onProgress = { p ->
                            runOnUiThread { catchUpProgress = p }
                        }
                    )
                }
                hudStats = worldEngine.getHudStats()
                frameTick++
                catchUpReport = report
                scope.launch {
                    saveManager.autoSave(worldEngine)
                    saveSlots = saveManager.listSlots()
                }
            } finally {
                isCatchingUp = false
                isCatchingUpFlag = false
            }
        }

        // Gelung Simulasi Utama + Camera Follow (berhenti sementara jika sedang kira Offline Catch-Up)
        LaunchedEffect(isSimulating, isCatchingUp) {
            if (!isSimulating || isCatchingUp) return@LaunchedEffect
            var lastTime = System.nanoTime()
            var hudAccum = 0f
            while (isSimulating && !isCatchingUp) {
                val now = System.nanoTime()
                val dt = ((now - lastTime) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.08f)
                lastTime = now

                worldEngine.step(dt)

                // Mod Ikut Watak (Camera Follow lancar)
                if (followSelected && selectedSettlerId != null) {
                    val target = worldEngine.settlers.firstOrNull { it.id == selectedSettlerId && it.isAlive }
                    if (target != null) {
                        camera.worldX += (target.x - camera.worldX) * 0.22f
                        camera.worldY += (target.y - camera.worldY) * 0.22f
                    } else {
                        followSelected = false
                    }
                }

                frameTick++

                hudAccum += dt
                if (hudAccum >= 0.25f) {
                    hudAccum = 0f
                    hudStats = worldEngine.getHudStats()
                }
                if (worldEngine.needsAutoSave) {
                    worldEngine.needsAutoSave = false
                    scope.launch {
                        saveManager.autoSave(worldEngine)
                        saveSlots = saveManager.listSlots()
                    }
                }
                delay(33L)
            }
        }

        if (!isSimulating) {
            SetupScreen(
                initialConfig = worldEngine.config,
                saveSlots = saveSlots,
                settings = settings,
                isCheckingUpdate = isCheckingUpdate,
                updateStatusMessage = updateStatusMessage,
                updateInfo = updateInfo,
                onStartNewWorld = { cfg ->
                    worldEngine.generateNewWorld(cfg)
                    worldEngine.autoSaveIntervalYears = settings.autoSaveIntervalYears
                    worldEngine.speedMultiplier = 1
                    centerCameraOnCamp(camera)
                    selectedSettlerId = null
                    followSelected = false
                    hudStats = worldEngine.getHudStats()
                    appPrefs.setWasInSimulation(true)
                    isSimulating = true
                },
                onLoadSlot = { slotId ->
                    scope.launch {
                        val ok = saveManager.loadFromSlot(worldEngine, slotId)
                        if (ok) {
                            worldEngine.autoSaveIntervalYears = settings.autoSaveIntervalYears
                            worldEngine.speedMultiplier = 1
                            centerCameraOnCamp(camera)
                            selectedSettlerId = null
                            followSelected = false
                            hudStats = worldEngine.getHudStats()
                            appPrefs.setWasInSimulation(true)
                            isSimulating = true
                            if (slotId.startsWith("autosave_") && settings.offlineCatchUp && worldEngine.lastSavedAtMs > 0L) {
                                val awaySec = ((System.currentTimeMillis() - worldEngine.lastSavedAtMs) / 1000L).coerceAtLeast(0L)
                                if (awaySec >= 30L) {
                                    pendingOfflineSignal.value = System.nanoTime() to awaySec
                                }
                            }
                        } else {
                            Toast.makeText(this@MainActivity, "Gagal memuat slot.", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onImportFile = { importLauncher.launch(arrayOf("*/*")) },
                onDeleteSlot = { slotId ->
                    scope.launch {
                        saveManager.deleteSlot(slotId)
                        saveSlots = saveManager.listSlots()
                    }
                },
                onUpdateSettings = ::applySettings,
                onManualCheckUpdate = ::runManualUpdateCheck,
                onStartUpdate = ::startForegroundUpdate
            )
        } else {
            val selectedSettler = remember(frameTick, selectedSettlerId) {
                selectedSettlerId?.let { id -> worldEngine.settlers.firstOrNull { it.id == id } }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                WorldCanvas(
                    engine = worldEngine,
                    camera = camera,
                    frameTick = frameTick,
                    selectedSettlerId = selectedSettlerId,
                    showVillageLabels = settings.showVillageLabels,
                    overlayMode = overlayMode,
                    onCameraChanged = { frameTick++ },
                    onUserPan = { if (followSelected) followSelected = false },
                    onSelectSettler = { hit ->
                        selectedSettlerId = hit?.id
                        if (hit == null) followSelected = false
                    },
                    activePower = activePower,
                    onCastPowerAt = { wx, wy ->
                        activePower?.let { power ->
                            worldEngine.castDivinePower(power, wx, wy)
                            hudStats = worldEngine.getHudStats()
                            frameTick++
                        }
                    }
                )

                ObserverHud(
                    engine = worldEngine,
                    camera = camera,
                    stats = hudStats,
                    selectedSettler = selectedSettler,
                    followSelected = followSelected,
                    overlayMode = overlayMode,
                    activePower = activePower,
                    onSelectPower = { p -> activePower = p },
                    onCycleOverlayMode = {
                        val modes = MapOverlayMode.entries
                        overlayMode = modes[(overlayMode.ordinal + 1) % modes.size]
                        frameTick++
                    },
                    onZoomIn = {
                        camera.zoom = (camera.zoom * 1.32f).coerceIn(3.5f, 140f)
                        frameTick++
                    },
                    onZoomOut = {
                        camera.zoom = (camera.zoom / 1.32f).coerceIn(3.5f, 140f)
                        frameTick++
                    },
                    onRecenter = {
                        followSelected = false
                        centerCameraOnCamp(camera)
                        frameTick++
                    },
                    onDockFollow = {
                        if (followSelected) {
                            followSelected = false
                        } else {
                            val current = selectedSettler?.takeIf { it.isAlive }
                            val target = current
                                ?: worldEngine.settlers.firstOrNull { it.isAlive && it.isChief && it.villageId == 1 }
                                ?: worldEngine.settlers.firstOrNull { it.isAlive && it.isChief }
                                ?: worldEngine.settlers
                                    .filter { it.isAlive }
                                    .minByOrNull { hypot(it.x - camera.worldX, it.y - camera.worldY) }
                            if (target != null) {
                                selectedSettlerId = target.id
                                followSelected = true
                                camera.worldX = target.x
                                camera.worldY = target.y
                                if (camera.zoom < 75f) camera.zoom = 82f
                                frameTick++
                            }
                        }
                    },
                    onFollowNext = {
                        val living = worldEngine.settlers.filter { it.isAlive }
                        if (living.isNotEmpty()) {
                            val curIdx = living.indexOfFirst { it.id == selectedSettlerId }
                            val next = living[(curIdx + 1) % living.size]
                            selectedSettlerId = next.id
                            followSelected = true
                            camera.worldX = next.x
                            camera.worldY = next.y
                            if (camera.zoom < 75f) camera.zoom = 82f
                            frameTick++
                        }
                    },
                    settings = settings,
                    isCheckingUpdate = isCheckingUpdate,
                    updateStatusMessage = updateStatusMessage,
                    updateInfo = updateInfo,
                    onSpeedChange = { spd ->
                        worldEngine.speedMultiplier = spd
                        hudStats = worldEngine.getHudStats()
                    },
                    onToggleFollow = {
                        if (selectedSettler != null && selectedSettler.isAlive) {
                            followSelected = !followSelected
                            if (followSelected) {
                                camera.worldX = selectedSettler.x
                                camera.worldY = selectedSettler.y
                                if (camera.zoom < 75f) camera.zoom = 82f
                                frameTick++
                            }
                        }
                    },
                    onUpdateSettings = ::applySettings,
                    onManualCheckUpdate = ::runManualUpdateCheck,
                    onStartUpdate = ::startForegroundUpdate,
                    onJumpTo = { x, y ->
                        followSelected = false
                        camera.worldX = x
                        camera.worldY = y
                        frameTick++
                    },
                    onSelectSettler = { s ->
                        selectedSettlerId = s?.id
                        if (s == null) followSelected = false
                    },
                    onExportChronicleMd = {
                        val safeName = worldEngine.config.worldName.replace(Regex("[^A-Za-z0-9_-]"), "_")
                        exportChronicleMdLauncher.launch("Tawarikh_${safeName}_${formatWorldYear(worldEngine.currentYear).replace(" ", "_")}.md")
                    },
                    onExportChronicleTxt = {
                        val safeName = worldEngine.config.worldName.replace(Regex("[^A-Za-z0-9_-]"), "_")
                        exportChronicleTxtLauncher.launch("Tawarikh_${safeName}_${formatWorldYear(worldEngine.currentYear).replace(" ", "_")}.txt")
                    },
                    onOpenSaveMenu = {
                        scope.launch {
                            saveSlots = saveManager.listSlots()
                            showSaveDialog = true
                        }
                    },
                    onExitToSetup = {
                        scope.launch {
                            saveManager.autoSave(worldEngine)
                            saveSlots = saveManager.listSlots()
                            appPrefs.setWasInSimulation(false)
                            followSelected = false
                            activePower = null
                            isSimulating = false
                        }
                    }
                )
            }

            if (showSaveDialog) {
                SaveWorldDialog(
                    engine = worldEngine,
                    slots = saveSlots.filter { it.slotId.startsWith("slot_") },
                    onSaveSlot = { slotId, label ->
                        scope.launch {
                            val ok = saveManager.saveToSlot(worldEngine, slotId, label)
                            saveSlots = saveManager.listSlots()
                            Toast.makeText(
                                this@MainActivity,
                                if (ok) "Berjaya disimpan ke $slotId!" else "Gagal menyimpan.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onExportSav = {
                        showSaveDialog = false
                        exportLauncher.launch("${worldEngine.config.worldName.replace(" ", "_")}_${formatWorldYear(worldEngine.currentYear).replace(" ", "_")}.sav")
                    },
                    onDismiss = { showSaveDialog = false }
                )
            }
        }

        // Paparan Kemajuan Kiraan Masa Tiada (Offline Catch-Up)
        if (isCatchingUp) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xBB070E0A)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(290.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF132019))
                        .border(1.dp, Color(0x88FFD166), RoundedCornerShape(16.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("⏳ Mengira Masa Tiada...", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    LinearProgressIndicator(
                        progress = { catchUpProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFFFFB74D),
                        trackColor = Color(0x33FFFFFF)
                    )
                    Text(
                        text = "Menyusun kelahiran, binaan & sejarah tamadun (${(catchUpProgress * 100).toInt()}%)",
                        color = Color(0xFFB5C7BC),
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Dialog Ringkasan Masa Tiada (Offline Catch-Up Report)
        catchUpReport?.let { report ->
            OfflineCatchUpSummaryDialog(
                report = report,
                onJumpToEvent = { x, y ->
                    followSelected = false
                    camera.worldX = x
                    camera.worldY = y
                    frameTick++
                    catchUpReport = null
                },
                onDismiss = { catchUpReport = null }
            )
        }

        // Modal Foreground Auto-Updater
        if (downloadingUpdate) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(300.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF14201A))
                        .border(1.dp, Color(0xFF66BB6A), RoundedCornerShape(16.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Memuat Turun Kemaskini...", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF66BB6A)
                    )
                    Text(downloadText, color = Color(0xFFB5C7BC), fontSize = 12.sp)
                    Text("Jangan tutup skrin sehingga pemasang dibuka.", color = Color(0xFFFFD166), fontSize = 11.sp)
                }
            }
        }
    }

    private fun centerCameraOnCamp(camera: CameraState) {
        val first = worldEngine.settlers.firstOrNull()
        if (first != null) {
            camera.worldX = first.x
            camera.worldY = first.y
        } else {
            camera.worldX = worldEngine.gridSize / 2f
            camera.worldY = worldEngine.gridSize / 2f
        }
        camera.zoom = 26f
    }
}

@Composable
private fun SaveWorldDialog(
    engine: WorldEngine,
    slots: List<SaveSlotMeta>,
    onSaveSlot: (String, String) -> Unit,
    onExportSav: () -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf("${engine.config.worldName} (${formatWorldYear(engine.currentYear)})") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141E19),
        titleContentColor = Color(0xFFFFD166),
        textContentColor = Color(0xFFE0EAE4),
        title = { Text("Simpan & Eksport Dunia") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label Simpanan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                slots.forEach { slot ->
                    Button(
                        onClick = { onSaveSlot(slot.slotId, label) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22352C), contentColor = Color.White, disabledContentColor = Color(0xAAFFFFFF))
                    ) {
                        Text("Simpan ke ${slot.slotId.uppercase()} (${if (slot.exists) formatWorldYear(slot.year) else "Kosong"})")
                    }
                }
                OutlinedButton(onClick = onExportSav, modifier = Modifier.fillMaxWidth()) {
                    Text("Eksport Fail (.sav) Ke Storan Telefon")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun OfflineCatchUpSummaryDialog(
    report: OfflineCatchUpReport,
    onJumpToEvent: (Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    val awayText = formatAwayDuration(report.elapsedRealSec)
    val simText = formatAwayDuration(report.simulatedSec)
    val popDelta = report.endPop - report.startPop
    val popDeltaStr = when {
        popDelta > 0 -> "+$popDelta"
        popDelta < 0 -> "$popDelta"
        else -> "±0"
    }
    val yearSpan = (report.endYear - report.startYear).coerceAtLeast(0)
    val timeRangeText = if (yearSpan > 0) {
        "${formatWorldYear(report.startYear)} H${report.startDay} → ${formatWorldYear(report.endYear)} H${report.endDay} (+$yearSpan Thn)"
    } else {
        val daySpan = (report.endDay - report.startDay).coerceAtLeast(0)
        "${formatWorldYear(report.startYear)} H${report.startDay} → ${formatWorldYear(report.endYear)} H${report.endDay} (+$daySpan Hari)"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF111C16),
        titleContentColor = Color(0xFFFFD166),
        textContentColor = Color(0xFFE0EAE4),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("🌙 Ringkasan Masa Tiada", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    text = if (report.wasCapped) {
                        "Tiada $awayText • Dikira $simText (had optimum)"
                    } else {
                        "Tiada selama $awayText • $timeRangeText"
                    },
                    color = Color(0xFF9BB2A3),
                    fontSize = 11.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (report.wasCapped) {
                    Text(
                        text = "📅 $timeRangeText",
                        color = Color(0xFFFFE082),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Kad Statistik Ringkas
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF182820))
                        .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("👥 Populasi", color = Color(0xFFB5C7BC), fontSize = 12.sp)
                        Text(
                            text = "${report.startPop} → ${report.endPop} ($popDeltaStr)",
                            color = if (popDelta >= 0) Color(0xFF81C784) else Color(0xFFFF8A65),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("👶 Kelahiran / 🪦 Kematian", color = Color(0xFFB5C7BC), fontSize = 11.sp)
                        Text(
                            text = "+${report.births} Lahir  •  -${report.deaths} Meninggal",
                            color = Color(0xFFE0EAE4),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("🏛️ Tahap Tamadun", color = Color(0xFFB5C7BC), fontSize = 11.sp)
                        Text(
                            text = if (report.startStage != report.endStage) {
                                "${report.startStage.label} → ${report.endStage.label}"
                            } else {
                                report.endStage.label
                            },
                            color = Color(0xFFFFD166),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (report.endVillages > report.startVillages) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("🏕️ Penempatan", color = Color(0xFFB5C7BC), fontSize = 11.sp)
                            Text(
                                text = "${report.startVillages} → ${report.endVillages} kampung",
                                color = Color(0xFF4FC3F7),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (report.newDiscoveriesCount > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("💡 Penemuan Baharu", color = Color(0xFFB5C7BC), fontSize = 11.sp)
                            Text(
                                text = "+${report.newDiscoveriesCount} ilmu/binaan pertama",
                                color = Color(0xFF90CAF9),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (report.newBuildingsByType.isNotEmpty()) {
                        val bSummary = report.newBuildingsByType.entries
                            .sortedByDescending { it.value }
                            .take(4)
                            .joinToString(", ") { "${it.key}×${it.value}" }
                        Text(
                            text = "🏗️ Binaan Baharu: $bSummary",
                            color = Color(0xFFA5D6A7),
                            fontSize = 11.sp
                        )
                    }
                    val auditDetail = if (report.macroDaysExecuted > 0) {
                        "${report.macroDaysExecuted} hari makro + ${report.microTicksExecuted} tick mikro"
                    } else {
                        "${report.ticksExecuted} tick (dt=${report.dtStepSec}s)"
                    }
                    Text(
                        text = "⚙️ Audit Enjin: $auditDetail • CPU ${report.cpuDurationMs} ms",
                        color = Color(0xFF80DEEA),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "💾 Rekod sesi ini telah disimpan kekal dalam Tawarikh → 🌙 Offline.",
                        color = Color(0xFF9BB2A3),
                        fontSize = 10.sp
                    )
                }

                // Sorotan Kejadian Penting
                if (report.highlights.isNotEmpty()) {
                    Text(
                        text = "📜 Sorotan Kejadian Penting",
                        color = Color(0xFFFFD166),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    report.highlights.forEach { entry ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF16231C))
                                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(8.dp))
                                .clickable(enabled = entry.x >= 0f && entry.y >= 0f) {
                                    onJumpToEvent(entry.x, entry.y)
                                }
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${formatWorldYear(entry.year)} H${entry.day}",
                                    color = Color(0xFFFFB74D),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (entry.x >= 0f && entry.y >= 0f) {
                                    Text("📍 Fokus", color = Color(0xFF81C784), fontSize = 10.sp)
                                }
                            }
                            Text(
                                text = entry.narrative,
                                color = Color(0xFFE0EAE4),
                                fontSize = 11.sp
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Suasana di kampung berjalan tenang tanpa insiden besar sepanjang tempoh tiada.",
                        color = Color(0xFF9BB2A3),
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE07A2F), contentColor = Color.White, disabledContentColor = Color(0xAAFFFFFF))
            ) {
                Text("Teruskan Memerhati", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    )
}

private fun formatAwayDuration(seconds: Long): String {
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
