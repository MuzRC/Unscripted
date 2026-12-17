package com.muzrc.unscripted

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.core.content.ContextCompat
import com.muzrc.unscripted.audio.SoundEngine
import com.muzrc.unscripted.data.AppPreferences
import com.muzrc.unscripted.data.SaveManager
import com.muzrc.unscripted.data.SaveSlotMeta
import com.muzrc.unscripted.data.UserSettings
import com.muzrc.unscripted.engine.*
import com.muzrc.unscripted.i18n.*
import com.muzrc.unscripted.ui.*
import com.muzrc.unscripted.update.UpdateCheckResult
import com.muzrc.unscripted.update.UpdateChecker
import com.muzrc.unscripted.update.UpdateDownloadService
import com.muzrc.unscripted.update.UpdateDownloadState
import com.muzrc.unscripted.update.UpdateDownloadStateHolder
import com.muzrc.unscripted.update.UpdateInfo
import com.muzrc.unscripted.update.UpdatePrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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
    private var skipNextPauseAutoSave = false
    private val pendingOfflineSignal = mutableStateOf<Pair<Long, Long>?>(null)
    private val resumeUpdateTick = mutableLongStateOf(0L)
    private val pendingDownloadAfterInstallPerm = mutableStateOf<UpdateInfo?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appPrefs = AppPreferences(applicationContext)
        val savedSettings = appPrefs.load()
        AppLocale.setLanguage(savedSettings.language)

        UpdateDownloadService.ensureNotificationChannels(applicationContext)
        UpdateChecker.cleanupAfterStartup(applicationContext)

        soundEngine.isMuted = savedSettings.isMuted
        soundEngine.volumeScale = savedSettings.volumeScale
        offlineCatchUpEnabled = savedSettings.offlineCatchUp

        saveManager = SaveManager(applicationContext)
        if (appPrefs.consumeOneTimeLegacySaveWipe()) {
            saveManager.deleteAllSaves()
        }
        val initialWorldCfg = WorldConfig(
            worldName = if (savedSettings.language == AppLanguage.MS) "Tamadun Perintis" else "Pioneer Civilization"
        )
        worldEngine = WorldEngine(initialWorldCfg, soundEngine).apply {
            autoSaveIntervalYears = savedSettings.autoSaveIntervalYears
        }

        handleUpdateLaunchIntent(intent)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                UnscriptedApp(initialSettings = savedSettings)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleUpdateLaunchIntent(intent)
    }

    private fun handleUpdateLaunchIntent(launchIntent: Intent?) {
        if (launchIntent?.getBooleanExtra(UpdateDownloadService.EXTRA_TRIGGER_INSTALL, false) == true) {
            launchIntent.removeExtra(UpdateDownloadService.EXTRA_TRIGGER_INSTALL)
            UpdatePrefs.setAutoTriggerOnResume(applicationContext, true)
            resumeUpdateTick.longValue = System.nanoTime()
        }
    }

    override fun onPause() {
        super.onPause()
        UpdateDownloadStateHolder.isAppInForeground = false
        soundEngine.setAppPaused(true)
        if (inSimulation) {
            if (offlineCatchUpEnabled && worldEngine.speedMultiplier > 0 && !isCatchingUpFlag) {
                pausedAtMs = System.currentTimeMillis()
            } else {
                pausedAtMs = 0L
            }
            if (skipNextPauseAutoSave) {
                skipNextPauseAutoSave = false
            } else {
                bgScope.launch { saveManager.autoSave(worldEngine) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        UpdateDownloadStateHolder.isAppInForeground = true
        UpdateDownloadService.clearReadyNotification(applicationContext)
        soundEngine.setAppPaused(false)
        resumeUpdateTick.longValue = System.nanoTime()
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
        val downloadState by UpdateDownloadStateHolder.state.collectAsState()
        val confirmIntentSignal by UpdateDownloadStateHolder.confirmIntentSignal.collectAsState()
        var hideDownloadModal by remember { mutableStateOf(false) }
        var pendingDownloadAfterNotifPerm by remember { mutableStateOf<UpdateInfo?>(null) }
        var hasRequestedNotifPerm by remember { mutableStateOf(false) }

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
        val isUpdateBlockingSim = downloadState is UpdateDownloadState.Verifying ||
            downloadState is UpdateDownloadState.Staging

        fun applySettings(next: UserSettings) {
            val langChanged = next.language != settings.language
            settings = next
            appPrefs.save(next)
            AppLocale.setLanguage(next.language)
            soundEngine.isMuted = next.isMuted
            soundEngine.volumeScale = next.volumeScale
            worldEngine.autoSaveIntervalYears = next.autoSaveIntervalYears
            offlineCatchUpEnabled = next.offlineCatchUp
            if (langChanged) {
                UpdateDownloadService.ensureNotificationChannels(applicationContext)
                scope.launch { saveSlots = saveManager.listSlots() }
            }
        }

        val notifPermLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { _ ->
            val queued = pendingDownloadAfterNotifPerm
            pendingDownloadAfterNotifPerm = null
            if (queued != null) {
                hideDownloadModal = false
                UpdateDownloadService.startDownload(this@MainActivity, queued)
            }
        }

        fun launchVerifiedInstallSafe(
            apkPath: String,
            versionName: String,
            versionCode: Int,
            forceLegacy: Boolean = false
        ) {
            scope.launch {
                if (UpdateDownloadStateHolder.isActiveTransfer()) return@launch

                if (!UpdateChecker.canRequestPackageInstalls(this@MainActivity)) {
                    UpdatePrefs.savePendingUpdate(
                        context = this@MainActivity,
                        apkPath = apkPath,
                        versionCode = versionCode,
                        versionName = versionName,
                        autoTriggerOnResume = true
                    )
                    UpdateDownloadStateHolder.setState(
                        UpdateDownloadState.NeedsInstallPermission(
                            versionName = versionName,
                            versionCode = versionCode,
                            apkPath = apkPath
                        )
                    )
                    Toast.makeText(
                        this@MainActivity,
                        trBg(
                            "Allow 'Install unknown apps' so updates can install automatically.",
                            "Benarkan 'Pasang apl tidak diketahui' supaya kemas kini boleh dipasang automatik."
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(UpdateChecker.buildInstallPermissionIntent(this@MainActivity))
                    return@launch
                }

                if (inSimulation) {
                    withContext(Dispatchers.IO) {
                        saveManager.autoSave(worldEngine)
                    }
                    skipNextPauseAutoSave = true
                }

                UpdateChecker.installVerifiedApk(
                    context = this@MainActivity,
                    apkPath = apkPath,
                    versionName = versionName,
                    versionCode = versionCode,
                    forceLegacyFileProvider = forceLegacy
                )
            }
        }

        fun beginServiceDownload(info: UpdateInfo) {
            if (UpdateDownloadStateHolder.isActiveTransfer()) {
                hideDownloadModal = false
                return
            }

            if (!UpdateChecker.canRequestPackageInstalls(this@MainActivity)) {
                pendingDownloadAfterInstallPerm.value = info
                Toast.makeText(
                    this@MainActivity,
                    trBg(
                        "Please enable 'Install unknown apps' first; the download will start automatically afterward.",
                        "Sila aktifkan kebenaran 'Pasang apl tidak diketahui' dahulu, kemudian muat turun bermula automatik."
                    ),
                    Toast.LENGTH_LONG
                ).show()
                startActivity(UpdateChecker.buildInstallPermissionIntent(this@MainActivity))
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasRequestedNotifPerm &&
                ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                hasRequestedNotifPerm = true
                pendingDownloadAfterNotifPerm = info
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }

            hideDownloadModal = false
            UpdateDownloadService.startDownload(this@MainActivity, info)
        }

        fun runManualUpdateCheck() {
            if (isCheckingUpdate) return
            isCheckingUpdate = true
            updateStatusMessage = trBg("Checking latest version on GitHub...", "Menyemak versi terkini di GitHub...")
            scope.launch {
                when (val res = UpdateChecker.checkForUpdateDetailed()) {
                    is UpdateCheckResult.Available -> {
                        updateInfo = res.info
                        updateStatusMessage = trBg(
                            "New version v${res.info.versionName} found!",
                            "Versi baharu v${res.info.versionName} dijumpai!"
                        )
                    }
                    is UpdateCheckResult.UpToDate -> {
                        updateInfo = null
                        updateStatusMessage = trBg(
                            "App is already up to date (v${res.currentVersion}).",
                            "Aplikasi sudah versi terkini (v${res.currentVersion})."
                        )
                    }
                    is UpdateCheckResult.Error -> {
                        updateStatusMessage = res.message
                    }
                }
                isCheckingUpdate = false
            }
        }

        // Lancar pengesahan PackageInstaller terus daripada konteks Activity hadapan (elak sekatan BAL Android 13-15)
        LaunchedEffect(confirmIntentSignal, resumeUpdateTick.longValue) {
            val deferredConfirm = UpdateDownloadStateHolder.pendingConfirmIntent ?: return@LaunchedEffect
            if (!UpdateDownloadStateHolder.isAppInForeground || !UpdateChecker.isScreenInteractive(this@MainActivity)) {
                return@LaunchedEffect
            }
            UpdateDownloadStateHolder.pendingConfirmIntent = null
            UpdatePrefs.setAutoTriggerOnResume(this@MainActivity, false)
            if (inSimulation) {
                withContext(Dispatchers.IO) { saveManager.autoSave(worldEngine) }
                skipNextPauseAutoSave = true
            }
            val launched = runCatching { startActivity(deferredConfirm) }.isSuccess
            if (!launched) {
                val pending = UpdatePrefs.loadPendingUpdate(this@MainActivity)
                if (pending != null && File(pending.apkPath).exists()) {
                    launchVerifiedInstallSafe(
                        apkPath = pending.apkPath,
                        versionName = pending.versionName,
                        versionCode = pending.versionCode,
                        forceLegacy = true
                    )
                }
            }
        }

        // Auto-sambung muat turun atau auto-pasang bila pengguna balik dari skrin off / tetapan izin
        LaunchedEffect(resumeUpdateTick.longValue) {
            if (resumeUpdateTick.longValue == 0L) return@LaunchedEffect

            val queuedAfterPerm = pendingDownloadAfterInstallPerm.value
            if (queuedAfterPerm != null) {
                pendingDownloadAfterInstallPerm.value = null
                if (UpdateChecker.canRequestPackageInstalls(this@MainActivity)) {
                    beginServiceDownload(queuedAfterPerm)
                    return@LaunchedEffect
                } else {
                    updateStatusMessage = trBg(
                        "APK installation permission is not enabled yet.",
                        "Kebenaran pasang APK belum diaktifkan."
                    )
                }
            }

            if (UpdateDownloadStateHolder.pendingConfirmIntent != null) {
                return@LaunchedEffect
            }

            val pending = UpdatePrefs.loadPendingUpdate(this@MainActivity)
            if (pending != null &&
                pending.autoTriggerOnResume &&
                pending.versionCode > BuildConfig.VERSION_CODE &&
                File(pending.apkPath).exists() &&
                UpdateChecker.canRequestPackageInstalls(this@MainActivity) &&
                !UpdateDownloadStateHolder.isActiveTransfer()
            ) {
                UpdatePrefs.setAutoTriggerOnResume(this@MainActivity, false)
                launchVerifiedInstallSafe(
                    apkPath = pending.apkPath,
                    versionName = pending.versionName,
                    versionCode = pending.versionCode
                )
            }
        }

        LaunchedEffect(downloadState) {
            val st = downloadState
            if (st is UpdateDownloadState.ReadyToInstall &&
                st.autoLaunchRequested &&
                UpdateDownloadStateHolder.isAppInForeground &&
                UpdateChecker.isScreenInteractive(this@MainActivity) &&
                !UpdateDownloadStateHolder.isActiveTransfer()
            ) {
                UpdateDownloadStateHolder.setState(st.copy(autoLaunchRequested = false))
                launchVerifiedInstallSafe(
                    apkPath = st.apkPath,
                    versionName = st.versionName,
                    versionCode = st.versionCode
                )
            } else if (st is UpdateDownloadState.Error) {
                updateStatusMessage = st.message
                Toast.makeText(this@MainActivity, st.message, Toast.LENGTH_LONG).show()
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
                        if (ok) trBg("World exported successfully (.sav)", "Dunia berjaya dieksport (.sav)")
                        else trBg("Failed to export file.", "Gagal eksport fail."),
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
                        if (ok) trBg("Chronicle Book (.md) exported!", "Buku Tawarikh (.md) berjaya dieksport!")
                        else trBg("Failed to export chronicle.", "Gagal eksport tawarikh."),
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
                        if (ok) trBg("Chronicle Book (.txt) exported!", "Buku Tawarikh (.txt) berjaya dieksport!")
                        else trBg("Failed to export chronicle.", "Gagal eksport tawarikh."),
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
                        Toast.makeText(
                            this@MainActivity,
                            trBg("World imported successfully!", "Dunia berjaya diimport!"),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            this@MainActivity,
                            trBg("Invalid save file.", "Fail simpanan tidak sah."),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }

        var lastHandledOfflineId by remember { mutableLongStateOf(0L) }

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

        LaunchedEffect(isSimulating, isCatchingUp, isUpdateBlockingSim) {
            if (!isSimulating || isCatchingUp || isUpdateBlockingSim) return@LaunchedEffect
            var lastTime = System.nanoTime()
            var hudAccum = 0f
            while (isSimulating && !isCatchingUp && !isUpdateBlockingSim) {
                val now = System.nanoTime()
                val dt = ((now - lastTime) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.08f)
                lastTime = now

                worldEngine.step(dt)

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
                if (worldEngine.speedMultiplier <= 0) {
                    delay(50L)
                } else {
                    val frameWorkMs = (System.nanoTime() - now) / 1_000_000L
                    delay((16L - frameWorkMs).coerceAtLeast(1L))
                }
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
                            Toast.makeText(
                                this@MainActivity,
                                trBg("Failed to load slot.", "Gagal memuat slot."),
                                Toast.LENGTH_SHORT
                            ).show()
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
                onStartUpdate = ::beginServiceDownload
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
                    onStartUpdate = ::beginServiceDownload,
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
                        val prefix = trBg("Chronicle", "Tawarikh")
                        val yrTag = formatWorldYearLoc(worldEngine.currentYear, useComposeState = false).replace(" ", "_")
                        exportChronicleMdLauncher.launch("${prefix}_${safeName}_${yrTag}.md")
                    },
                    onExportChronicleTxt = {
                        val safeName = worldEngine.config.worldName.replace(Regex("[^A-Za-z0-9_-]"), "_")
                        val prefix = trBg("Chronicle", "Tawarikh")
                        val yrTag = formatWorldYearLoc(worldEngine.currentYear, useComposeState = false).replace(" ", "_")
                        exportChronicleTxtLauncher.launch("${prefix}_${safeName}_${yrTag}.txt")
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
                                if (ok) trBg("Saved to $slotId!", "Berjaya disimpan ke $slotId!")
                                else trBg("Failed to save.", "Gagal menyimpan."),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onExportSav = {
                        showSaveDialog = false
                        val yrTag = formatWorldYearLoc(worldEngine.currentYear, useComposeState = false).replace(" ", "_")
                        exportLauncher.launch("${worldEngine.config.worldName.replace(" ", "_")}_${yrTag}.sav")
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
                    Text(
                        tr("⏳ Simulating Offline Time...", "⏳ Mengira Masa Tiada..."),
                        color = Color(0xFFFFD166),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    LinearProgressIndicator(
                        progress = { catchUpProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFFFFB74D),
                        trackColor = Color(0x33FFFFFF)
                    )
                    Text(
                        text = tr(
                            "Calculating births, buildings & civilization history (${(catchUpProgress * 100).toInt()}%)",
                            "Menyusun kelahiran, binaan & sejarah tamadun (${(catchUpProgress * 100).toInt()}%)"
                        ),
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

        // Modal Kemajuan Muat Turun & Pemasangan Anti-Freeze (Tahan Skrin Off)
        when (val st = downloadState) {
            is UpdateDownloadState.Downloading -> {
                if (!hideDownloadModal) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xAA000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .width(310.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF14201A))
                                .border(1.dp, Color(0xFF66BB6A), RoundedCornerShape(16.dp))
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                tr("Downloading v${st.versionName}...", "Memuat Turun v${st.versionName}..."),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            if (st.isIndeterminate) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                    color = Color(0xFF66BB6A)
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { st.progress },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                    color = Color(0xFF66BB6A)
                                )
                            }
                            Text(st.detailText, color = Color(0xFFB5C7BC), fontSize = 12.sp)
                            Text(
                                tr(
                                    "Download continues even if the screen turns off. Installer will open automatically when ready.",
                                    "Muat turun berjalan terus walaupun skrin dimatikan. Pemasang akan dibuka automatik apabila siap."
                                ),
                                color = Color(0xFFA5D6A7),
                                fontSize = 11.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { hideDownloadModal = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(tr("Background", "Latar Belakang"), fontSize = 11.sp)
                                }
                                TextButton(
                                    onClick = { UpdateDownloadService.cancelDownload(this@MainActivity) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(tr("Cancel", "Batal"), color = Color(0xFFFF8A65), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            is UpdateDownloadState.Verifying -> {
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
                            .border(1.dp, Color(0xFFFFD166), RoundedCornerShape(16.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            tr("Verifying APK v${st.versionName}...", "Mengesahkan APK v${st.versionName}..."),
                            color = Color(0xFFFFD166),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = Color(0xFFFFD166)
                        )
                        Text(
                            tr("Checking package integrity before installation.", "Menyemak integriti pakej sebelum pemasangan."),
                            color = Color(0xFFB5C7BC),
                            fontSize = 12.sp
                        )
                    }
                }
            }

            is UpdateDownloadState.Staging -> {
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
                        Text(
                            tr("Preparing Installer v${st.versionName}...", "Menyediakan Pemasang v${st.versionName}..."),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = Color(0xFF66BB6A)
                        )
                        Text(
                            tr(
                                "Simulation paused briefly for a smooth, freeze-free installation.",
                                "Simulasi dijeda seketika supaya pemasangan lancar tanpa sangkut."
                            ),
                            color = Color(0xFFB5C7BC),
                            fontSize = 12.sp
                        )
                    }
                }
            }

            else -> Unit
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
    var label by remember { mutableStateOf("${engine.config.worldName} (${formatWorldYearLoc(engine.currentYear)})") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141E19),
        titleContentColor = Color(0xFFFFD166),
        textContentColor = Color(0xFFE0EAE4),
        title = { Text(tr("Save & Export World", "Simpan & Eksport Dunia")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(tr("Save Label", "Label Simpanan")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                slots.forEach { slot ->
                    Button(
                        onClick = { onSaveSlot(slot.slotId, label) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22352C), contentColor = Color.White, disabledContentColor = Color(0xAAFFFFFF))
                    ) {
                        val slotState = if (slot.exists) formatWorldYearLoc(slot.year) else tr("Empty", "Kosong")
                        Text(tr("Save to ${slot.slotId.uppercase()} ($slotState)", "Simpan ke ${slot.slotId.uppercase()} ($slotState)"))
                    }
                }
                OutlinedButton(onClick = onExportSav, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Export File (.sav) To Phone Storage", "Eksport Fail (.sav) Ke Storan Telefon"))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Close", "Tutup")) }
        }
    )
}

@Composable
private fun OfflineCatchUpSummaryDialog(
    report: OfflineCatchUpReport,
    onJumpToEvent: (Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    val awayText = formatDurationLoc(report.elapsedRealSec)
    val simText = formatDurationLoc(report.simulatedSec)
    val popDelta = report.endPop - report.startPop
    val popDeltaStr = when {
        popDelta > 0 -> "+$popDelta"
        popDelta < 0 -> "$popDelta"
        else -> "±0"
    }
    val dayShort = tr("D", "H")
    val yearSpan = (report.endYear - report.startYear).coerceAtLeast(0)
    val timeRangeText = if (yearSpan > 0) {
        val yrUnit = tr("Yrs", "Thn")
        "${formatWorldYearLoc(report.startYear)} $dayShort${report.startDay} → ${formatWorldYearLoc(report.endYear)} $dayShort${report.endDay} (+$yearSpan $yrUnit)"
    } else {
        val daySpan = (report.endDay - report.startDay).coerceAtLeast(0)
        val dayUnit = tr("Days", "Hari")
        "${formatWorldYearLoc(report.startYear)} $dayShort${report.startDay} → ${formatWorldYearLoc(report.endYear)} $dayShort${report.endDay} (+$daySpan $dayUnit)"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF111C16),
        titleContentColor = Color(0xFFFFD166),
        textContentColor = Color(0xFFE0EAE4),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("🌙 Offline Summary", "🌙 Ringkasan Masa Tiada"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    text = if (report.wasCapped) {
                        tr("Away $awayText • Simulated $simText (optimal cap)", "Tiada $awayText • Dikira $simText (had optimum)")
                    } else {
                        tr("Away for $awayText • $timeRangeText", "Tiada selama $awayText • $timeRangeText")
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
                        Text(tr("👥 Population", "👥 Populasi"), color = Color(0xFFB5C7BC), fontSize = 12.sp)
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
                        Text(tr("👶 Births / 🪦 Deaths", "👶 Kelahiran / 🪦 Kematian"), color = Color(0xFFB5C7BC), fontSize = 11.sp)
                        Text(
                            text = tr("+${report.births} Born  •  -${report.deaths} Died", "+${report.births} Lahir  •  -${report.deaths} Meninggal"),
                            color = Color(0xFFE0EAE4),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(tr("🏛️ Civilization Stage", "🏛️ Tahap Tamadun"), color = Color(0xFFB5C7BC), fontSize = 11.sp)
                        Text(
                            text = if (report.startStage != report.endStage) {
                                "${report.startStage.localizedLabel()} → ${report.endStage.localizedLabel()}"
                            } else {
                                report.endStage.localizedLabel()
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
                            Text(tr("🏕️ Settlements", "🏕️ Penempatan"), color = Color(0xFFB5C7BC), fontSize = 11.sp)
                            Text(
                                text = tr("${report.startVillages} → ${report.endVillages} villages", "${report.startVillages} → ${report.endVillages} kampung"),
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
                            Text(tr("💡 New Discoveries", "💡 Penemuan Baharu"), color = Color(0xFFB5C7BC), fontSize = 11.sp)
                            Text(
                                text = tr("+${report.newDiscoveriesCount} first discoveries", "+${report.newDiscoveriesCount} ilmu/binaan pertama"),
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
                            text = tr("🏗️ New Buildings: $bSummary", "🏗️ Binaan Baharu: $bSummary"),
                            color = Color(0xFFA5D6A7),
                            fontSize = 11.sp
                        )
                    }
                    val auditDetail = if (report.macroDaysExecuted > 0) {
                        tr(
                            "${report.macroDaysExecuted} macro days + ${report.microTicksExecuted} micro ticks",
                            "${report.macroDaysExecuted} hari makro + ${report.microTicksExecuted} tick mikro"
                        )
                    } else {
                        "${report.ticksExecuted} ticks (dt=${report.dtStepSec}s)"
                    }
                    Text(
                        text = tr("⚙️ Engine Audit: $auditDetail • CPU ${report.cpuDurationMs} ms", "⚙️ Audit Enjin: $auditDetail • CPU ${report.cpuDurationMs} ms"),
                        color = Color(0xFF80DEEA),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = tr(
                            "💾 Session saved permanently in Chronicle → 🌙 Offline.",
                            "💾 Rekod sesi ini telah disimpan kekal dalam Tawarikh → 🌙 Offline."
                        ),
                        color = Color(0xFF9BB2A3),
                        fontSize = 10.sp
                    )
                }

                if (report.highlights.isNotEmpty()) {
                    Text(
                        text = tr("📜 Key Event Highlights", "📜 Sorotan Kejadian Penting"),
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
                                    text = "${formatWorldYearLoc(entry.year)} $dayShort${entry.day}",
                                    color = Color(0xFFFFB74D),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (entry.x >= 0f && entry.y >= 0f) {
                                    Text(tr("📍 Focus", "📍 Fokus"), color = Color(0xFF81C784), fontSize = 10.sp)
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
                        text = tr(
                            "Life in the settlements ran peacefully with no major incidents while you were away.",
                            "Suasana di kampung berjalan tenang tanpa insiden besar sepanjang tempoh tiada."
                        ),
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
                Text(tr("Continue Observing", "Teruskan Memerhati"), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    )
}
