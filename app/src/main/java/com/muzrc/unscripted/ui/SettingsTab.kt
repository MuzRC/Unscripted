package com.muzrc.unscripted.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.unscripted.BuildConfig
import com.muzrc.unscripted.data.UserSettings
import com.muzrc.unscripted.update.UpdateInfo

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
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Tetapan Aplikasi",
            color = Color(0xFFFFD166),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        // 1. Audio & Kelantangan
        SettingsCard(title = "Audio & Bunyi Alam") {
            SwitchSettingRow(
                label = "Bunyi Permainan",
                subtitle = if (settings.isMuted) "Disenyapkan" else "Aktif (api, hujan & penemuan)",
                checked = !settings.isMuted,
                onCheckedChange = { onUpdateSettings(settings.copy(isMuted = !it)) }
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Kelantangan", color = Color(0xFFB5C7BC), fontSize = 12.sp)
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
        SettingsCard(title = "Paparan & Skrin") {
            SwitchSettingRow(
                label = "Skrin Kekal Menyala",
                subtitle = "Elak skrin gelap masa mod pemerhati",
                checked = settings.keepScreenOn,
                onCheckedChange = { onUpdateSettings(settings.copy(keepScreenOn = it)) }
            )
            HorizontalDivider(color = Color(0x1EFFFFFF), modifier = Modifier.padding(vertical = 6.dp))
            SwitchSettingRow(
                label = "Tunjuk Peta Mini",
                subtitle = "Peta kecil interaktif di penjuru kanan atas",
                checked = settings.showMinimap,
                onCheckedChange = { onUpdateSettings(settings.copy(showMinimap = it)) }
            )
            HorizontalDivider(color = Color(0x1EFFFFFF), modifier = Modifier.padding(vertical = 6.dp))
            SwitchSettingRow(
                label = "Label Nama Kampung",
                subtitle = "Papar nama kampung & populasi atas peta",
                checked = settings.showVillageLabels,
                onCheckedChange = { onUpdateSettings(settings.copy(showVillageLabels = it)) }
            )
        }

        // 2B. Simulasi Masa Tiada (Offline Catch-Up — Jimat Bateri)
        SettingsCard(title = "Simulasi Masa Tiada (Offline Catch-Up)") {
            SwitchSettingRow(
                label = "Aktifkan Offline Catch-Up",
                subtitle = "Kira perkembangan dunia bila buka balik app selepas tutup skrin (0% makan bateri)",
                checked = settings.offlineCatchUp,
                onCheckedChange = { onUpdateSettings(settings.copy(offlineCatchUp = it)) }
            )
            if (settings.offlineCatchUp) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Had maksimum masa tiada dikira setiap kali kembali:",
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
                                label = { Text("$hrs Jam", fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }
        }

        // 3. Simpanan Automatik
        SettingsCard(title = "Kekerapan Auto-Save (GZIP)") {
            Text(
                text = "Enjin menyimpan dunia secara automatik menggunakan 2 slot bergilir setiap:",
                color = Color(0xFFB5C7BC),
                fontSize = 11.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 5).forEach { yrs ->
                    FilterChip(
                        selected = settings.autoSaveIntervalYears == yrs,
                        onClick = { onUpdateSettings(settings.copy(autoSaveIntervalYears = yrs)) },
                        label = { Text("$yrs Tahun", fontSize = 12.sp) }
                    )
                }
            }
        }

        // 4. Tindakan Dunia Semasa (hanya bila dalam simulasi)
        if (inSimulation) {
            SettingsCard(title = "Pengurusan Dunia Semasa") {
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
                            Text("💾 Simpan / Eksport", fontSize = 12.sp)
                        }
                    }
                    if (onExitToSetup != null) {
                        OutlinedButton(
                            onClick = onExitToSetup,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFAB91))
                        ) {
                            Text("🏠 Menu Utama", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 5. Kemas Kini Manual (Foreground GitHub Updater)
        SettingsCard(
            title = "Kemas Kini Aplikasi (GitHub)",
            borderColor = if (updateInfo != null) Color(0xFF66BB6A) else Color(0x2AFFFFFF)
        ) {
            Text(
                text = "Versi Terpasang: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                color = Color(0xFFE0EAE4),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))

            Button(
                onClick = onManualCheckUpdate,
                enabled = !isCheckingUpdate,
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
                    Text("Menyemak GitHub...", fontSize = 13.sp)
                } else {
                    Text("🔄 Semak Kemas Kini Sekarang", fontSize = 13.sp)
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
                        text = "Versi Baharu v${updateInfo.versionName} (${updateInfo.updatedAt})",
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
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White, disabledContentColor = Color(0xAAFFFFFF))
                    ) {
                        Text("⬇️ Muat Turun & Pasang (Foreground)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 6. Tentang Aplikasi & Kredit
        SettingsCard(title = "Tentang Unscripted") {
            Text(
                text = "Unscripted — Simulasi Tamadun Tanpa Skrip (Edisi Stabil)",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "Dibangunkan oleh Musa Bin Sarudin (MuzRC)",
                color = Color(0xFFFFD166),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "100% simulasi organik luar talian (AI autonomi, genetik, barter, budaya kampung & tawarikh hidup).",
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
