package com.muzrc.unscripted.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.unscripted.BuildConfig
import com.muzrc.unscripted.data.UserSettings
import com.muzrc.unscripted.i18n.AppLanguage
import com.muzrc.unscripted.i18n.tr
import com.muzrc.unscripted.i18n.trBg
import com.muzrc.unscripted.update.UpdateChecker
import com.muzrc.unscripted.update.UpdateDownloadService
import com.muzrc.unscripted.update.UpdateDownloadState
import com.muzrc.unscripted.update.UpdateDownloadStateHolder
import com.muzrc.unscripted.update.UpdateInfo
import com.muzrc.unscripted.update.UpdatePrefs
import kotlinx.coroutines.launch

@Composable
fun SettingsTabContent(
    settings: UserSettings,
    inSimulation: Boolean,
    isCheckingUpdate: Boolean,
    updateStatusMessage: String?,
    updateInfo: UpdateInfo?,
    onUpdateSettings: (UserSettings) -> Unit,
    onManualCheckUpdate: () -> Unit,
    onStartUpdate: (UpdateInfo) -> Unit,
    onOpenSaveMenu: (() -> Unit)? = null,
    onExitToSetup: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val dlState by UpdateDownloadStateHolder.state.collectAsState()
    val isTransferBusy = dlState is UpdateDownloadState.Downloading ||
        dlState is UpdateDownloadState.Verifying ||
        dlState is UpdateDownloadState.Staging

    fun triggerSafeApkInstall(
        apkPath: String,
        versionName: String,
        versionCode: Int,
        forceLegacy: Boolean = false
    ) {
        if (!UpdateChecker.canRequestPackageInstalls(context)) {
            UpdatePrefs.savePendingUpdate(
                context = context,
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
                context,
                trBg(
                    "Allow 'Install unknown apps' so updates can install automatically.",
                    "Benarkan 'Pasang apl tidak diketahui' supaya kemas kini boleh dipasang automatik."
                ),
                Toast.LENGTH_LONG
            ).show()
            context.startActivity(UpdateChecker.buildInstallPermissionIntent(context))
            return
        }
        uiScope.launch {
            UpdateChecker.installVerifiedApk(
                context = context,
                apkPath = apkPath,
                versionName = versionName,
                versionCode = versionCode,
                forceLegacyFileProvider = forceLegacy
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = tr("App Settings", "Tetapan Aplikasi"),
            color = Color(0xFFFFD166),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        // 0. Language / Bahasa (Default English, tukar terus tanpa restart)
        SettingsCard(title = tr("Language / Bahasa", "Bahasa / Language")) {
            Text(
                text = tr(
                    "Choose interface language (applies immediately):",
                    "Pilih bahasa antaramuka (berubah serta-merta):"
                ),
                color = Color(0xFFB5C7BC),
                fontSize = 11.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.language == lang,
                        onClick = { onUpdateSettings(settings.copy(language = lang)) },
                        label = {
                            val flag = if (lang == AppLanguage.EN) "🇬🇧" else "🇲🇾"
                            Text("$flag ${lang.displayLabel}", fontSize = 12.sp)
                        }
                    )
                }
            }
        }

        // 1. Audio & Kelantangan
        SettingsCard(title = tr("Audio & Nature Sounds", "Audio & Bunyi Alam")) {
            SwitchSettingRow(
                label = tr("Game Audio", "Bunyi Permainan"),
                subtitle = if (settings.isMuted) {
                    tr("Muted", "Disenyapkan")
                } else {
                    tr("Active (fire, rain & discoveries)", "Aktif (api, hujan & penemuan)")
                },
                checked = !settings.isMuted,
                onCheckedChange = { onUpdateSettings(settings.copy(isMuted = !it)) }
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(tr("Volume", "Kelantangan"), color = Color(0xFFB5C7BC), fontSize = 12.sp)
                Text("${(settings.volumeScale * 100).toInt()}%", color = Color(0xFFFFD166), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = settings.volumeScale,
                onValueChange = { onUpdateSettings(settings.copy(volumeScale = it)) },
                valueRange = 0f..1f,
                enabled = !settings.isMuted,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFFFFB74D),
                    activeTrackColor = Color(0xFFFFB74D)
                )
            )
        }

        // 2. Paparan & Skrin
        SettingsCard(title = tr("Display & Screen", "Paparan & Skrin")) {
            SwitchSettingRow(
                label = tr("Keep Screen On", "Skrin Kekal Menyala"),
                subtitle = tr("Prevent screen timeout in observer mode", "Elak skrin gelap masa mod pemerhati"),
                checked = settings.keepScreenOn,
                onCheckedChange = { onUpdateSettings(settings.copy(keepScreenOn = it)) }
            )
            HorizontalDivider(color = Color(0x1EFFFFFF), modifier = Modifier.padding(vertical = 6.dp))
            SwitchSettingRow(
                label = tr("Show Minimap", "Tunjuk Peta Mini"),
                subtitle = tr("Interactive mini map in the top-right corner", "Peta kecil interaktif di penjuru kanan atas"),
                checked = settings.showMinimap,
                onCheckedChange = { onUpdateSettings(settings.copy(showMinimap = it)) }
            )
            HorizontalDivider(color = Color(0x1EFFFFFF), modifier = Modifier.padding(vertical = 6.dp))
            SwitchSettingRow(
                label = tr("Village Name Labels", "Label Nama Kampung"),
                subtitle = tr("Display settlement names & population on map", "Papar nama kampung & populasi atas peta"),
                checked = settings.showVillageLabels,
                onCheckedChange = { onUpdateSettings(settings.copy(showVillageLabels = it)) }
            )
        }

        // 2B. Simulasi Masa Tiada (Offline Catch-Up — Jimat Bateri)
        SettingsCard(title = tr("Offline Simulation (Catch-Up)", "Simulasi Masa Tiada (Offline Catch-Up)")) {
            SwitchSettingRow(
                label = tr("Enable Offline Catch-Up", "Aktifkan Offline Catch-Up"),
                subtitle = tr(
                    "Simulate world progress when returning after screen off (0% background battery)",
                    "Kira perkembangan dunia bila buka balik app selepas tutup skrin (0% makan bateri)"
                ),
                checked = settings.offlineCatchUp,
                onCheckedChange = { onUpdateSettings(settings.copy(offlineCatchUp = it)) }
            )
            if (settings.offlineCatchUp) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = tr(
                        "Maximum offline time simulated per return:",
                        "Had maksimum masa tiada dikira setiap kali kembali:"
                    ),
                    color = Color(0xFFB5C7BC),
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(6.dp))
                listOf(2, 6, 12, 24, 48).chunked(3).forEach { hourRow ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        hourRow.forEach { hrs ->
                            FilterChip(
                                selected = settings.maxOfflineHours == hrs,
                                onClick = { onUpdateSettings(settings.copy(maxOfflineHours = hrs)) },
                                label = { Text(tr("$hrs Hours", "$hrs Jam"), fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }
        }

        // 3. Simpanan Automatik
        SettingsCard(title = tr("Auto-Save Frequency (GZIP)", "Kekerapan Auto-Save (GZIP)")) {
            Text(
                text = tr(
                    "The engine automatically saves your world using 2 rotating slots every:",
                    "Enjin menyimpan dunia secara automatik menggunakan 2 slot bergilir setiap:"
                ),
                color = Color(0xFFB5C7BC),
                fontSize = 11.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 5).forEach { yrs ->
                    FilterChip(
                        selected = settings.autoSaveIntervalYears == yrs,
                        onClick = { onUpdateSettings(settings.copy(autoSaveIntervalYears = yrs)) },
                        label = {
                            val unit = if (yrs == 1) tr("Year", "Tahun") else tr("Years", "Tahun")
                            Text("$yrs $unit", fontSize = 12.sp)
                        }
                    )
                }
            }
        }

        // 4. Tindakan Dunia Semasa (hanya bila dalam simulasi)
        if (inSimulation) {
            SettingsCard(title = tr("Current World Management", "Pengurusan Dunia Semasa")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenSaveMenu != null) {
                        Button(
                            onClick = onOpenSaveMenu,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF284235), contentColor = Color.White, disabledContentColor = Color(0xAAFFFFFF))
                        ) {
                            Text(tr("💾 Save / Export", "💾 Simpan / Eksport"), fontSize = 12.sp)
                        }
                    }
                    if (onExitToSetup != null) {
                        OutlinedButton(
                            onClick = onExitToSetup,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFAB91))
                        ) {
                            Text(tr("🏠 Main Menu", "🏠 Menu Utama"), fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 5. Kemas Kini Manual (Tahan Skrin Off & Anti-Freeze Auto-Install)
        SettingsCard(
            title = tr("App Updates (GitHub)", "Kemas Kini Aplikasi (GitHub)"),
            borderColor = if (updateInfo != null || dlState is UpdateDownloadState.ReadyToInstall) {
                Color(0xFF66BB6A)
            } else {
                Color(0x2AFFFFFF)
            }
        ) {
            Text(
                text = tr(
                    "Installed Version: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    "Versi Terpasang: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
                ),
                color = Color(0xFFE0EAE4),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))

            Button(
                onClick = onManualCheckUpdate,
                enabled = !isCheckingUpdate && !isTransferBusy,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B4136), contentColor = Color.White, disabledContentColor = Color(0xAAFFFFFF))
            ) {
                if (isCheckingUpdate) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFFFFD166)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Checking GitHub...", "Menyemak GitHub..."), fontSize = 13.sp)
                } else {
                    Text(tr("🔄 Check for Updates Now", "🔄 Semak Kemas Kini Sekarang"), fontSize = 13.sp)
                }
            }

            if (updateStatusMessage != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = updateStatusMessage,
                    color = if (updateInfo != null) Color(0xFFA5D6A7) else Color(0xFFB5C7BC),
                    fontSize = 11.sp
                )
            }

            when (val st = dlState) {
                is UpdateDownloadState.Downloading -> {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF162820))
                            .border(1.dp, Color(0x6666BB6A), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tr(
                                "⏳ Downloading v${st.versionName} (continues with screen off)",
                                "⏳ Memuat turun v${st.versionName} (jalan terus walau skrin off)"
                            ),
                            color = Color(0xFFA5D6A7),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        if (st.isIndeterminate) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                color = Color(0xFF66BB6A)
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { st.progress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                color = Color(0xFF66BB6A)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(st.detailText, color = Color(0xFFB5C7BC), fontSize = 11.sp)
                            TextButton(
                                onClick = { UpdateDownloadService.cancelDownload(context) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(tr("Cancel", "Batal"), color = Color(0xFFFF8A65), fontSize = 11.sp)
                            }
                        }
                    }
                }

                is UpdateDownloadState.Verifying -> {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = tr("🔍 Verifying APK v${st.versionName}...", "🔍 Mengesahkan fail APK v${st.versionName}..."),
                        color = Color(0xFFFFD166),
                        fontSize = 11.sp
                    )
                }

                is UpdateDownloadState.Staging -> {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = tr("⚙️ Preparing installer v${st.versionName}...", "⚙️ Menyediakan pemasang v${st.versionName}..."),
                        color = Color(0xFFA5D6A7),
                        fontSize = 11.sp
                    )
                }

                is UpdateDownloadState.ReadyToInstall -> {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1A2E23))
                            .border(1.dp, Color(0x8866BB6A), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tr(
                                "✅ Unscripted v${st.versionName} downloaded & verified",
                                "✅ Unscripted v${st.versionName} siap dimuat turun & disahkan"
                            ),
                            color = Color(0xFFA5D6A7),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Button(
                            onClick = {
                                triggerSafeApkInstall(
                                    apkPath = st.apkPath,
                                    versionName = st.versionName,
                                    versionCode = st.versionCode
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White)
                        ) {
                            Text(
                                tr("📦 Install v${st.versionName} Now", "📦 Pasang v${st.versionName} Sekarang"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                is UpdateDownloadState.NeedsInstallPermission -> {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF2A2214))
                            .border(1.dp, Color(0x88FFD166), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tr(
                                "⚠️ 'Install unknown apps' permission is required for v${st.versionName}.",
                                "⚠️ Kebenaran 'Pasang apl tidak diketahui' diperlukan untuk v${st.versionName}."
                            ),
                            color = Color(0xFFFFD166),
                            fontSize = 11.sp
                        )
                        Button(
                            onClick = {
                                UpdatePrefs.savePendingUpdate(
                                    context = context,
                                    apkPath = st.apkPath,
                                    versionCode = st.versionCode,
                                    versionName = st.versionName,
                                    autoTriggerOnResume = true
                                )
                                context.startActivity(UpdateChecker.buildInstallPermissionIntent(context))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE07A2F), contentColor = Color.White)
                        ) {
                            Text(
                                tr("Open Permission Settings", "Buka Tetapan Kebenaran"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                is UpdateDownloadState.Error -> {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF2B1717))
                            .border(1.dp, Color(0x66EF5350), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(st.message, color = Color(0xFFFFAB91), fontSize = 11.sp)
                        if (st.apkPath != null && st.versionName != null) {
                            OutlinedButton(
                                onClick = {
                                    triggerSafeApkInstall(
                                        apkPath = st.apkPath,
                                        versionName = st.versionName,
                                        versionCode = st.versionCode,
                                        forceLegacy = true
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(tr("Try Alternative Installer", "Cuba Pemasang Alternatif"), fontSize = 11.sp)
                            }
                        }
                    }
                }

                else -> Unit
            }

            if (updateInfo != null) {
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A2E23))
                        .border(1.dp, Color(0x6666BB6A), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tr(
                            "New Version v${updateInfo.versionName} (${updateInfo.updatedAt})",
                            "Versi Baharu v${updateInfo.versionName} (${updateInfo.updatedAt})"
                        ),
                        color = Color(0xFFA5D6A7),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = updateInfo.releaseNotes,
                        color = Color(0xFFDCE7E0),
                        fontSize = 11.sp
                    )
                    Button(
                        onClick = { onStartUpdate(updateInfo) },
                        enabled = !isTransferBusy,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White, disabledContentColor = Color(0xAAFFFFFF))
                    ) {
                        Text(
                            text = if (isTransferBusy) {
                                tr("⏳ Processing Update...", "⏳ Sedang Memproses Kemas Kini...")
                            } else {
                                tr("⬇️ Download & Auto-Install", "⬇️ Muat Turun & Pasang Automatik")
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = tr(
                            "Downloads continue even when the screen turns off & auto-opens installer when ready.",
                            "Muat turun kekal berjalan walaupun skrin ditutup & terus buka pemasang apabila siap."
                        ),
                        color = Color(0xFF9BB2A3),
                        fontSize = 10.sp
                    )
                }
            }
        }

        // 6. Tentang Aplikasi & Kredit
        SettingsCard(title = tr("About Unscripted", "Tentang Unscripted")) {
            Text(
                text = tr(
                    "Unscripted — Organic Civilization Simulation (Stable Edition)",
                    "Unscripted — Simulasi Tamadun Tanpa Skrip (Edisi Stabil)"
                ),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = tr(
                    "Developed by Musa Bin Sarudin (MuzRC)",
                    "Dibangunkan oleh Musa Bin Sarudin (MuzRC)"
                ),
                color = Color(0xFFFFD166),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = tr(
                    "100% offline emergent simulation (autonomous AI, genetics, barter, village culture & living chronicles).",
                    "100% simulasi organik luar talian (AI autonomi, genetik, barter, budaya kampung & tawarikh hidup)."
                ),
                color = Color(0xFF9BB2A3),
                fontSize = 11.sp
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsCard(
    title: String,
    borderColor: Color = Color(0x2AFFFFFF),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xCC131F19))
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(
            text = title,
            color = Color(0xFFFFD166),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        content()
    }
}

@Composable
private fun SwitchSettingRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xFF9BB2A3), fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFFE07A2F)
            )
        )
    }
}
