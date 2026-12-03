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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.muzrc.unscripted.data.SaveManager
import com.muzrc.unscripted.data.SaveSlotMeta
import com.muzrc.unscripted.engine.*
import com.muzrc.unscripted.ui.*
import com.muzrc.unscripted.update.UpdateChecker
import com.muzrc.unscripted.update.UpdateInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val soundEngine = SoundEngine()
    private lateinit var saveManager: SaveManager
    private lateinit var worldEngine: WorldEngine
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var inSimulation = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        saveManager = SaveManager(applicationContext)
        worldEngine = WorldEngine(WorldConfig(), soundEngine)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                UnscriptedApp()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        soundEngine.setAppPaused(true)
        if (inSimulation) {
            bgScope.launch { saveManager.autoSave(worldEngine) }
        }
    }

    override fun onResume() {
        super.onResume()
        soundEngine.setAppPaused(false)
    }

    private fun updateKeepScreenOn(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    @Composable
    private fun UnscriptedApp() {
        val scope = rememberCoroutineScope()
        var isSimulating by remember { mutableStateOf(false) }
        var saveSlots by remember { mutableStateOf<List<SaveSlotMeta>>(emptyList()) }
        var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
        var downloadingUpdate by remember { mutableStateOf(false) }
        var downloadProgress by remember { mutableFloatStateOf(0f) }
        var downloadText by remember { mutableStateOf("Memulakan muat turun...") }

        var frameTick by remember { mutableLongStateOf(0L) }
        var hudStats by remember { mutableStateOf(worldEngine.getHudStats()) }
        var selectedSettlerId by remember { mutableStateOf<Int?>(null) }
        var isMuted by remember { mutableStateOf(false) }
        var keepScreenOn by remember { mutableStateOf(true) }
        var showSaveDialog by remember { mutableStateOf(false) }

        val camera = remember { CameraState(125f, 125f, 18f) }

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

        val importLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    val ok = saveManager.importFromUri(worldEngine, uri)
                    if (ok) {
                        centerCameraOnCamp(camera)
                        isSimulating = true
                        inSimulation = true
                        Toast.makeText(this@MainActivity, "Dunia berjaya diimport!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@MainActivity, "Fail simpanan tidak sah.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        // Semak kemas kini GitHub + senarai slot simpanan masa mula buka app
        LaunchedEffect(Unit) {
            saveSlots = saveManager.listSlots()
            updateInfo = UpdateChecker.checkForUpdate()
        }

        LaunchedEffect(isSimulating, keepScreenOn) {
            updateKeepScreenOn(isSimulating && keepScreenOn)
            inSimulation = isSimulating
        }

        // Gelung Simulasi Utama (~30 FPS kiraan stabil di latar belakang)
        LaunchedEffect(isSimulating) {
            if (!isSimulating) return@LaunchedEffect
            var lastTime = System.nanoTime()
            var hudAccum = 0f
            while (isSimulating) {
                val now = System.nanoTime()
                val dt = ((now - lastTime) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.08f)
                lastTime = now

                worldEngine.step(dt)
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
                updateInfo = updateInfo,
                onStartNewWorld = { cfg ->
                    worldEngine.generateNewWorld(cfg)
                    worldEngine.speedMultiplier = 1
                    centerCameraOnCamp(camera)
                    selectedSettlerId = null
                    hudStats = worldEngine.getHudStats()
                    isSimulating = true
                },
                onLoadSlot = { slotId ->
                    scope.launch {
                        val ok = saveManager.loadFromSlot(worldEngine, slotId)
                        if (ok) {
                            worldEngine.speedMultiplier = 1
                            centerCameraOnCamp(camera)
                            hudStats = worldEngine.getHudStats()
                            isSimulating = true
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
                onStartUpdate = { info ->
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
                    onCameraChanged = { frameTick++ },
                    onSelectSettler = { selectedSettlerId = it?.id }
                )

                ObserverHud(
                    engine = worldEngine,
                    stats = hudStats,
                    selectedSettler = selectedSettler,
                    isMuted = isMuted,
                    keepScreenOn = keepScreenOn,
                    onSpeedChange = { spd ->
                        worldEngine.speedMultiplier = spd
                        hudStats = worldEngine.getHudStats()
                    },
                    onToggleMute = {
                        isMuted = !isMuted
                        soundEngine.isMuted = isMuted
                    },
                    onToggleKeepScreenOn = { keepScreenOn = !keepScreenOn },
                    onJumpTo = { x, y ->
                        camera.worldX = x
                        camera.worldY = y
                        frameTick++
                    },
                    onSelectSettler = { selectedSettlerId = it?.id },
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
                        exportLauncher.launch("${worldEngine.config.worldName.replace(" ", "_")}_T${worldEngine.currentYear}.sav")
                    },
                    onDismiss = { showSaveDialog = false }
                )
            }
        }

        // Modal Foreground Auto-Updater (kekal depan skrin sampai selesai muat turun)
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
        camera.zoom = 18f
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
    var label by remember { mutableStateOf("${engine.config.worldName} (T${engine.currentYear})") }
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
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22352C))
                    ) {
                        Text("Simpan ke ${slot.slotId.uppercase()} (${if (slot.exists) "T${slot.year}" else "Kosong"})")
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
