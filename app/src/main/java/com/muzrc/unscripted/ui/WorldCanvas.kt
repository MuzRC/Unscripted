package com.muzrc.unscripted.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import com.muzrc.unscripted.engine.*
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class CameraState(
    var worldX: Float = 125f,
    var worldY: Float = 125f,
    var zoom: Float = 18f
)

@Composable
fun WorldCanvas(
    engine: WorldEngine,
    camera: CameraState,
    frameTick: Long,
    selectedSettlerId: Int?,
    showVillageLabels: Boolean,
    overlayMode: MapOverlayMode = MapOverlayMode.NORMAL,
    onCameraChanged: () -> Unit,
    onUserPan: () -> Unit,
    onSelectSettler: (Settler?) -> Unit,
    modifier: Modifier = Modifier
) {
    val labelTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#FFF4E2")
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val labelBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#B80D1612")
            style = Paint.Style.FILL
        }
    }
    val bubbleTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 34f
            textAlign = Paint.Align.CENTER
        }
    }
    val labelBorderPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#88FFD166")
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    camera.zoom = (camera.zoom * zoomChange).coerceIn(6f, 48f)
                    if (hypot(pan.x, pan.y) > 2.5f) {
                        onUserPan()
                    }
                    camera.worldX = (camera.worldX - pan.x / camera.zoom).coerceIn(0f, engine.gridSize.toFloat())
                    camera.worldY = (camera.worldY - pan.y / camera.zoom).coerceIn(0f, engine.gridSize.toFloat())
                    onCameraChanged()
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { tapOffset ->
                    val wx = camera.worldX + (tapOffset.x - size.width / 2f) / camera.zoom
                    val wy = camera.worldY + (tapOffset.y - size.height / 2f) / camera.zoom
                    val hit = engine.settlers.minByOrNull { hypot(it.x - wx, it.y - wy) }
                        ?.takeIf { hypot(it.x - wx, it.y - wy) <= max(2.2f, 28f / camera.zoom) }
                    onSelectSettler(hit)
                }
            }
    ) {
        val tickRead = frameTick
        val z = camera.zoom
        val halfW = size.width / 2f
        val halfH = size.height / 2f

        fun toScreen(wx: Float, wy: Float): Offset =
            Offset(halfW + (wx - camera.worldX) * z, halfH + (wy - camera.worldY) * z)

        val grassBase = when (engine.currentSeason) {
            Season.SUBUR -> Color(0xFF4F6F52)
            Season.KEMARAU -> Color(0xFF8C7A4B)
            Season.MONSUN -> Color(0xFF3E5C48)
            Season.DINGIN -> Color(0xFF4A5D5E)
        }
        drawRect(color = grassBase, size = size)

        val minGx = max(0, (camera.worldX - halfW / z - 2f).toInt())
        val maxGx = min(engine.gridSize - 1, (camera.worldX + halfW / z + 2f).toInt())
        val minGy = max(0, (camera.worldY - halfH / z - 2f).toInt())
        val maxGy = min(engine.gridSize - 1, (camera.worldY + halfH / z + 2f).toInt())

        val n = engine.gridSize
        val waterColor = if (engine.currentSeason == Season.KEMARAU) Color(0xFF3E7C8C) else Color(0xFF2D6E8E)
        val bankColor = Color(0xFFA8946E)
        val rockTileColor = Color(0xFF6B6F68)

        // 1. Permukaan sungai, tebing, & denai tanah
        val tileStep = if (z < 10f) 2 else 1
        val tileDrawSize = z * tileStep + 1.2f
        for (gy in minGy..maxGy step tileStep) {
            for (gx in minGx..maxGx step tileStep) {
                val idx = gy * n + gx
                val t = engine.terrain[idx].toInt()
                val pos = toScreen(gx.toFloat(), gy.toFloat())
                when (t) {
                    1 -> {
                        drawRect(waterColor, topLeft = pos, size = Size(tileDrawSize, tileDrawSize))
                        if (z >= 11f && ((gx + gy * 3) % 7 == 0)) {
                            val drift = ((tickRead * 0.04f + gx * 0.7f) % 1f) * z * 0.65f
                            drawLine(
                                color = Color(0x44AEE4F5),
                                start = Offset(pos.x + drift, pos.y + z * 0.45f),
                                end = Offset(pos.x + drift + z * 0.35f, pos.y + z * 0.45f),
                                strokeWidth = max(1.2f, z * 0.06f),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    2 -> drawRect(bankColor, topLeft = pos, size = Size(tileDrawSize, tileDrawSize))
                    3 -> drawRect(rockTileColor, topLeft = pos, size = Size(tileDrawSize, tileDrawSize))
                    else -> {
                        val wear = engine.footpaths[idx].toInt()
                        if (wear > 2) {
                            val alpha = (wear / 60f).coerceIn(0.12f, 0.65f)
                            drawCircle(
                                color = Color(0xFF8B6F4E).copy(alpha = alpha),
                                radius = z * 0.55f,
                                center = Offset(pos.x + z * 0.5f, pos.y + z * 0.5f)
                            )
                        }
                    }
                }
            }
        }

        // 2. Sumber Alam
        val sway = sin((tickRead % 360) * 0.05).toFloat() * (z * 0.08f)
        for (node in engine.resources) {
            if (node.amount <= 0) continue
            if (node.x < minGx - 2 || node.x > maxGx + 2 || node.y < minGy - 2 || node.y > maxGy + 2) continue
            val p = toScreen(node.x, node.y)
            when (node.type) {
                ResourceType.POKOK_BALAK -> {
                    drawCircle(Color(0x33000000), radius = z * 0.55f, center = Offset(p.x + z * 0.12f, p.y + z * 0.18f))
                    drawCircle(Color(0xFF5D4037), radius = z * 0.18f, center = p)
                    val leafCol = if (engine.currentSeason == Season.KEMARAU) Color(0xFF6B7B3F) else Color(0xFF2E5936)
                    drawCircle(leafCol, radius = z * 0.52f, center = Offset(p.x + sway, p.y - z * 0.1f))
                    drawCircle(Color(0xFF3E7346), radius = z * 0.34f, center = Offset(p.x + sway - z * 0.12f, p.y - z * 0.2f))
                }
                ResourceType.SEMAK_BUAH -> {
                    drawCircle(Color(0xFF386641), radius = z * 0.32f, center = p)
                    drawCircle(Color(0xFFE63946), radius = z * 0.09f, center = Offset(p.x - z * 0.1f, p.y - z * 0.08f))
                    drawCircle(Color(0xFFE63946), radius = z * 0.09f, center = Offset(p.x + z * 0.12f, p.y + z * 0.05f))
                }
                ResourceType.BATU_TAJAM, ResourceType.BATU_BULAT -> {
                    val col = if (node.type == ResourceType.BATU_TAJAM) Color(0xFF9EA7AD) else Color(0xFF7D858A)
                    drawCircle(col, radius = z * 0.26f, center = p)
                }
                ResourceType.TANAH_LIAT -> drawCircle(Color(0xFFA46B49), radius = z * 0.28f, center = p)
                ResourceType.HERBA -> drawCircle(Color(0xFF52B788), radius = z * 0.22f, center = p)
                ResourceType.ROTAN, ResourceType.RANTING, ResourceType.RUMPUT_KERING -> {
                    drawLine(
                        color = Color(0xFFC2A878),
                        start = Offset(p.x - z * 0.2f, p.y - z * 0.1f),
                        end = Offset(p.x + z * 0.2f, p.y + z * 0.1f),
                        strokeWidth = max(1.5f, z * 0.1f),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // 3. Struktur & Binaan Kem (termasuk Petak Tanaman & Pagar Kayu)
        for (st in engine.structures) {
            if (st.x < minGx - 3 || st.x > maxGx + 3 || st.y < minGy - 3 || st.y > maxGy + 3) continue
            val p = toScreen(st.x, st.y)
            when (st.type) {
                StructureType.UNGGUN_API -> {
                    drawCircle(Color(0xFF5C5C5C), radius = z * 0.42f, center = p, style = Stroke(width = z * 0.12f))
                    if (st.fuel > 2f) {
                        val flicker = 1f + sin(tickRead * 0.35).toFloat() * 0.15f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x88FF9800), Color(0x00FF9800)),
                                center = p,
                                radius = z * 3.8f * flicker
                            ),
                            radius = z * 3.8f * flicker,
                            center = p
                        )
                        drawCircle(Color(0xFFFF6D00), radius = z * 0.28f * flicker, center = p)
                        drawCircle(Color(0xFFFFEB3B), radius = z * 0.14f * flicker, center = p)
                    } else {
                        drawCircle(Color(0xFF3E3E3E), radius = z * 0.2f, center = p)
                    }
                }
                StructureType.PONDOK_DAUN -> {
                    val path = Path().apply {
                        moveTo(p.x, p.y - z * 0.7f)
                        lineTo(p.x - z * 0.65f, p.y + z * 0.45f)
                        lineTo(p.x + z * 0.65f, p.y + z * 0.45f)
                        close()
                    }
                    drawPath(path, color = Color(0xFF7B9E62))
                    drawPath(path, color = Color(0xFF4A3728), style = Stroke(width = max(1.5f, z * 0.08f)))
                }
                StructureType.PONDOK_KEKAL -> {
                    drawRect(Color(0xFF8D6E63), topLeft = Offset(p.x - z * 0.6f, p.y - z * 0.55f), size = Size(z * 1.2f, z * 1.1f))
                    drawRect(Color(0xFFB5651D), topLeft = Offset(p.x - z * 0.68f, p.y - z * 0.62f), size = Size(z * 1.36f, z * 0.45f))
                }
                StructureType.RAK_SALAI -> {
                    drawRect(Color(0xFF6D4C41), topLeft = Offset(p.x - z * 0.45f, p.y - z * 0.28f), size = Size(z * 0.9f, z * 0.56f))
                    if (st.storedFood > 0) {
                        drawCircle(Color(0xFFE07A5F), radius = z * 0.14f, center = p)
                    }
                }
                StructureType.PETAK_TANAMAN -> {
                    // Petak tanah gembur + baris pokok tumbuh ikut cropProgress
                    drawRect(Color(0xFF5C4033), topLeft = Offset(p.x - z * 0.7f, p.y - z * 0.5f), size = Size(z * 1.4f, z * 1.0f))
                    val cropColor = if (st.cropProgress >= 95f) Color(0xFFFFCA3A) else Color(0xFF80B918)
                    val cropR = (z * 0.08f) + (st.cropProgress / 100f) * (z * 0.14f)
                    for (cx in listOf(-0.35f, 0f, 0.35f)) {
                        for (cy in listOf(-0.2f, 0.2f)) {
                            drawCircle(cropColor, radius = cropR, center = Offset(p.x + z * cx, p.y + z * cy))
                        }
                    }
                }
                StructureType.PAGAR_KAYU -> {
                    drawLine(
                        color = Color(0xFF795548),
                        start = Offset(p.x - z * 0.75f, p.y),
                        end = Offset(p.x + z * 0.75f, p.y),
                        strokeWidth = max(2.5f, z * 0.18f),
                        cap = StrokeCap.Round
                    )
                    for (px in listOf(-0.6f, 0f, 0.6f)) {
                        drawCircle(Color(0xFF4E342E), radius = z * 0.14f, center = Offset(p.x + z * px, p.y))
                    }
                }
                StructureType.JAMBATAN_KAYU -> {
                    // Geladak papan jambatan kayu merentas sungai
                    drawRect(
                        color = Color(0xFF795548),
                        topLeft = Offset(p.x - z * 0.9f, p.y - z * 0.52f),
                        size = Size(z * 1.8f, z * 1.04f)
                    )
                    for (px in listOf(-0.6f, -0.2f, 0.2f, 0.6f)) {
                        drawLine(
                            color = Color(0xFF4E342E),
                            start = Offset(p.x + z * px, p.y - z * 0.52f),
                            end = Offset(p.x + z * px, p.y + z * 0.52f),
                            strokeWidth = max(1.5f, z * 0.08f)
                        )
                    }
                    // Palang sisi jambatan
                    drawLine(Color(0xFFA1887F), Offset(p.x - z * 0.9f, p.y - z * 0.52f), Offset(p.x + z * 0.9f, p.y - z * 0.52f), strokeWidth = max(1.8f, z * 0.09f))
                    drawLine(Color(0xFFA1887F), Offset(p.x - z * 0.9f, p.y + z * 0.52f), Offset(p.x + z * 0.9f, p.y + z * 0.52f), strokeWidth = max(1.8f, z * 0.09f))
                }
                StructureType.BENGKEL_TUKANG -> {
                    // Bengkel kayu gelap + andas batu di tepi
                    drawRect(Color(0xFF5D4037), topLeft = Offset(p.x - z * 0.72f, p.y - z * 0.55f), size = Size(z * 1.44f, z * 1.1f))
                    drawRect(Color(0xFF3E2723), topLeft = Offset(p.x - z * 0.78f, p.y - z * 0.65f), size = Size(z * 1.56f, z * 0.42f))
                    drawCircle(Color(0xFF90A4AE), radius = z * 0.18f, center = Offset(p.x + z * 0.35f, p.y + z * 0.22f))
                }
                StructureType.PERIGI -> {
                    drawCircle(Color(0xFF8A8E91), radius = z * 0.45f, center = p)
                    drawCircle(Color(0xFF2B7A9E), radius = z * 0.28f, center = p)
                }
                StructureType.BATU_NISAN -> {
                    drawRect(Color(0xFFB0BEC5), topLeft = Offset(p.x - z * 0.15f, p.y - z * 0.25f), size = Size(z * 0.3f, z * 0.45f))
                }
            }
        }

        // 3B. Lukis Kebakaran Padang (Wildfires)
        for (fire in engine.wildfires) {
            if (fire.x < minGx - 4 || fire.x > maxGx + 4 || fire.y < minGy - 4 || fire.y > maxGy + 4) continue
            val p = toScreen(fire.x, fire.y)
            val flicker = 1f + sin((tickRead + fire.id) * 0.45).toFloat() * 0.2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xAAFF3D00), Color(0x00FF3D00)),
                    center = p,
                    radius = z * 2.8f * flicker
                ),
                radius = z * 2.8f * flicker,
                center = p
            )
            drawCircle(Color(0xFFFF3D00), radius = z * 0.45f * flicker, center = p)
            drawCircle(Color(0xFFFFEA00), radius = z * 0.22f * flicker, center = Offset(p.x, p.y - z * 0.1f))
        }

        // 4. Haiwan Liar
        for (w in engine.wildlife) {
            if (w.x < minGx - 2 || w.x > maxGx + 2 || w.y < minGy - 2 || w.y > maxGy + 2) continue
            val p = toScreen(w.x, w.y)
            val col = when (w.kind) {
                WildlifeKind.ARNAB -> Color(0xFFDEDBD2)
                WildlifeKind.RUSA -> Color(0xFFB07D4F)
                WildlifeKind.BABI_HUTAN -> Color(0xFF5C4B44)
                WildlifeKind.PEMANGSA_MALAM -> Color(0xFFD9822B)
            }
            val r = if (w.kind == WildlifeKind.ARNAB) z * 0.16f else z * 0.26f
            drawCircle(Color(0x33000000), radius = r, center = Offset(p.x, p.y + r * 0.4f))
            drawCircle(col, radius = r, center = p)
        }

        // 5. Figura Mini Settler
        for (s in engine.settlers) {
            if (s.x < minGx - 2 || s.x > maxGx + 2 || s.y < minGy - 2 || s.y > maxGy + 2) continue
            val p = toScreen(s.x, s.y)
            val bob = sin(s.animPhase.toDouble()).toFloat() * (z * 0.08f)
            val scale = when {
                s.ageYears < 6f -> 0.56f
                s.ageYears < engine.config.adultAge -> 0.76f
                else -> 1f
            }

            if (s.id == selectedSettlerId) {
                drawCircle(
                    color = Color(0xFFFFD166),
                    radius = z * 0.68f,
                    center = p,
                    style = Stroke(width = max(2f, z * 0.12f))
                )
            }

            // Aura emas lembut jika Tetua / Ketua Kampung
            if (s.isChief) {
                drawCircle(
                    color = Color(0x44FFD166),
                    radius = z * 0.55f,
                    center = p
                )
            }

            // Bayang kaki
            drawCircle(Color(0x44000000), radius = z * 0.28f * scale, center = Offset(p.x, p.y + z * 0.24f * scale))
            // Badan (warna baju + gelang kampung satelit)
            drawCircle(Color(s.clothesColorHex), radius = z * 0.28f * scale, center = Offset(p.x, p.y + bob))
            if (s.villageId > 1) {
                val vCol = if (s.villageId == 2) Color(0xFF4FC3F7) else Color(0xFF69F0AE)
                drawCircle(vCol, radius = z * 0.30f * scale, center = Offset(p.x, p.y + bob), style = Stroke(width = max(1.2f, z * 0.05f)))
            }
            // Kepala
            drawCircle(Color(s.skinColorHex), radius = z * 0.20f * scale, center = Offset(p.x, p.y - z * 0.22f * scale + bob))
            // Rambut
            drawArc(
                color = if (s.ageYears >= 55f) Color(0xFFE0E0E0) else Color(s.hairColorHex),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(p.x - z * 0.20f * scale, p.y - z * 0.42f * scale + bob),
                size = Size(z * 0.40f * scale, z * 0.36f * scale)
            )
            // Mahkota kecil emas atas kepala Tetua
            if (s.isChief) {
                drawCircle(Color(0xFFFFD700), radius = z * 0.10f, center = Offset(p.x, p.y - z * 0.52f + bob))
            }
            // Alat di tangan
            if (s.equippedTool != null && z >= 12f) {
                val toolColor = when (s.equippedTool) {
                    ItemType.OBOR_API -> Color(0xFFFF9800)
                    ItemType.LEMBING -> Color(0xFFD7CCC8)
                    else -> Color(0xFFCFD8DC)
                }
                drawLine(
                    color = toolColor,
                    start = Offset(p.x + z * 0.22f, p.y + bob),
                    end = Offset(p.x + z * 0.48f, p.y - z * 0.25f + bob),
                    strokeWidth = max(2f, z * 0.08f),
                    cap = StrokeCap.Round
                )
            }
            // Penunjuk kritikal / cedera / mengandung
            when {
                s.ailment != AilmentType.NONE || s.health < 40f ->
                    drawCircle(Color(0xFFEF476F), radius = z * 0.12f, center = Offset(p.x + z * 0.24f, p.y - z * 0.48f))
                s.pregnancyTimer >= 0f ->
                    drawCircle(Color(0xFFF48FB1), radius = z * 0.11f, center = Offset(p.x - z * 0.22f, p.y - z * 0.46f))
            }
        }

        // 5B. Kesan Persekitaran: Asap Unggun & Habuk Kayu
        for (pt in engine.particles) {
            if (pt.x < minGx - 2 || pt.x > maxGx + 2 || pt.y < minGy - 2 || pt.y > maxGy + 2) continue
            val p = toScreen(pt.x, pt.y)
            val ratio = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            when (pt.type) {
                ParticleType.SMOKE -> {
                    val radius = z * (0.18f + (1f - ratio) * 0.34f)
                    drawCircle(
                        color = Color(0xFFCFD8DC).copy(alpha = ratio * 0.38f),
                        radius = radius,
                        center = p
                    )
                }
                ParticleType.WOODCHIP -> {
                    drawCircle(
                        color = Color(0xFFD7A86E).copy(alpha = ratio * 0.9f),
                        radius = max(2f, z * 0.08f),
                        center = p
                    )
                }
            }
        }

        // 5C. Buih Aksi Mini Terapung (❤️ 💡 🤝 ⚔️ 🩺 🎒)
        if (engine.floatingIcons.isNotEmpty()) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                for (fi in engine.floatingIcons) {
                    if (fi.x < minGx - 3 || fi.x > maxGx + 3 || fi.y < minGy - 3 || fi.y > maxGy + 3) continue
                    val p = toScreen(fi.x, fi.y)
                    val alpha = ((fi.life / fi.maxLife).coerceIn(0f, 1f) * 255).toInt()
                    bubbleTextPaint.alpha = alpha
                    bubbleTextPaint.textSize = (z * 1.15f).coerceIn(22f, 44f)
                    native.drawText(fi.icon, p.x, p.y - z * 0.65f, bubbleTextPaint)
                }
            }
        }

        // 6. Pencahayaan Siang/Malam & Hujan
        drawAtmosphereOverlay(engine, tickRead)

        // 6B. Lapisan Peta Haba (Heatmaps: Subur / Denai / Hubungan)
        if (overlayMode != MapOverlayMode.NORMAL) {
            drawHeatmapOverlay(engine, overlayMode, minGx, maxGx, minGy, maxGy, z, ::toScreen)
        }

        // 7. Label Nama Kampung di atas peta (Dark Glass capsule)
        if (showVillageLabels) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                for (v in engine.villages) {
                    val p = toScreen(v.centerX, v.centerY)
                    if (p.x < -180f || p.x > size.width + 180f || p.y < -100f || p.y > size.height + 100f) continue
                    val popCount = engine.settlers.count { it.isAlive && it.villageId == v.id }
                    val fest = if (v.festivalTimer > 0f) " 🎉" else ""
                    val label = "🏕️ ${v.name} ($popCount)$fest"
                    val textW = labelTextPaint.measureText(label)
                    val padX = 18f
                    val boxH = 44f
                    val topY = p.y - max(32f, z * 2.1f) - boxH
                    val rect = RectF(p.x - textW / 2f - padX, topY, p.x + textW / 2f + padX, topY + boxH)
                    labelBorderPaint.color = when (v.id) { 1 -> android.graphics.Color.parseColor("#88FFD166"); 2 -> android.graphics.Color.parseColor("#884FC3F7"); else -> android.graphics.Color.parseColor("#8869F0AE") }
                    native.drawRoundRect(rect, 18f, 18f, labelBgPaint)
                    native.drawRoundRect(rect, 18f, 18f, labelBorderPaint)
                    native.drawText(label, p.x, topY + 30f, labelTextPaint)
                }
            }
        }
    }
}

private fun DrawScope.drawAtmosphereOverlay(engine: WorldEngine, tick: Long) {
    val t = engine.timeOfDay
    val nightAlpha = when {
        t in 0.72f..0.82f -> ((t - 0.72f) / 0.10f) * 0.52f
        t > 0.82f || t < 0.14f -> 0.52f
        t in 0.14f..0.22f -> ((0.22f - t) / 0.08f) * 0.52f
        else -> 0f
    }
    if (nightAlpha > 0.01f) {
        drawRect(color = Color(0xFF0A1426).copy(alpha = nightAlpha), size = size)
    }

    if (engine.currentWeather == WeatherType.HUJAN) {
        drawRect(color = Color(0xFF1B2B34).copy(alpha = 0.16f), size = size)
        val dropCount = 45
        for (i in 0 until dropCount) {
            val seed = (i * 7919 + tick * 17)
            val rx = ((seed % 1000) / 1000f) * size.width
            val ry = (((seed * 3 + tick * 31) % 1000) / 1000f) * size.height
            drawLine(
                color = Color(0x88B8D8E8),
                start = Offset(rx, ry),
                end = Offset(rx - 6f, ry + 18f),
                strokeWidth = 1.6f
            )
        }
    }
}


private fun DrawScope.drawHeatmapOverlay(
    engine: WorldEngine,
    mode: MapOverlayMode,
    minGx: Int,
    maxGx: Int,
    minGy: Int,
    maxGy: Int,
    z: Float,
    toScreen: (Float, Float) -> Offset
) {
    val n = engine.gridSize
    when (mode) {
        MapOverlayMode.KESUBURAN -> {
            drawRect(Color(0x5508120D), size = size)
            val step = if (z < 12f) 3 else 2
            val cellSize = z * step + 1f
            for (gy in minGy..maxGy step step) {
                for (gx in minGx..maxGx step step) {
                    val t = engine.terrain[gy * n + gx].toInt()
                    if (t == 2) {
                        val pos = toScreen(gx.toFloat(), gy.toFloat())
                        drawRect(Color(0x554CAF50), topLeft = pos, size = Size(cellSize, cellSize))
                    }
                }
            }
            for (node in engine.resources) {
                if (node.amount <= 0) continue
                if (node.x < minGx - 2 || node.x > maxGx + 2 || node.y < minGy - 2 || node.y > maxGy + 2) continue
                if (node.type in listOf(ResourceType.SEMAK_BUAH, ResourceType.HERBA, ResourceType.POKOK_BALAK)) {
                    val p = toScreen(node.x, node.y)
                    val col = if (node.type == ResourceType.HERBA) Color(0x6600E676) else Color(0x4480E27E)
                    drawCircle(col, radius = z * 1.15f, center = p)
                }
            }
            for (st in engine.structures) {
                if (st.type == StructureType.PETAK_TANAMAN || st.type == StructureType.PERIGI) {
                    val p = toScreen(st.x, st.y)
                    drawCircle(Color(0x77FFD54F), radius = z * 1.6f, center = p)
                }
            }
        }

        MapOverlayMode.DENAI -> {
            drawRect(Color(0x77090E0C), size = size)
            val step = if (z < 10f) 2 else 1
            for (gy in minGy..maxGy step step) {
                for (gx in minGx..maxGx step step) {
                    val wear = engine.footpaths[gy * n + gx].toInt()
                    if (wear >= 2) {
                        val p = toScreen(gx.toFloat() + 0.5f, gy.toFloat() + 0.5f)
                        val intensity = (wear / 45f).coerceIn(0.25f, 0.95f)
                        drawCircle(Color(0xFFFFB74D).copy(alpha = intensity), radius = z * 0.65f, center = p)
                    }
                }
            }
            for (st in engine.structures) {
                if (st.type == StructureType.JAMBATAN_KAYU) {
                    val p = toScreen(st.x, st.y)
                    drawCircle(Color(0xAA4FC3F7), radius = z * 1.2f, center = p)
                }
            }
            for (s in engine.settlers) {
                if (s.currentAction == ActionType.KARAVAN || s.currentAction == ActionType.HIJRAH) {
                    val p1 = toScreen(s.x, s.y)
                    val p2 = toScreen(s.targetX, s.targetY)
                    drawLine(Color(0xCCFFD166), p1, p2, strokeWidth = 3f, cap = StrokeCap.Round)
                }
            }
        }

        MapOverlayMode.HUBUNGAN -> {
            drawRect(Color(0x66080E12), size = size)
            // Garis hubungan antara setiap pasangan kampung
            for (i in engine.villages.indices) {
                for (j in i + 1 until engine.villages.size) {
                    val v1 = engine.villages[i]
                    val v2 = engine.villages[j]
                    val rel = engine.computeVillageRelation(v1.id, v2.id)
                    val lineCol = when {
                        rel >= 20f -> Color(0xCC66BB6A) // Damai / Sekutu
                        rel <= -20f -> Color(0xCCEF5350) // Bermusuhan / Konflik
                        else -> Color(0xCCFFD54F) // Neutral
                    }
                    drawLine(
                        color = lineCol,
                        start = toScreen(v1.centerX, v1.centerY),
                        end = toScreen(v2.centerX, v2.centerY),
                        strokeWidth = 5f,
                        cap = StrokeCap.Round
                    )
                }
            }
            // Zon wilayah kampung
            for (v in engine.villages) {
                val p = toScreen(v.centerX, v.centerY)
                val vCol = when (v.id) {
                    1 -> Color(0x44FFD166)
                    2 -> Color(0x444FC3F7)
                    else -> Color(0x4469F0AE)
                }
                drawCircle(vCol, radius = z * 12f, center = p)
                drawCircle(vCol.copy(alpha = 0.85f), radius = z * 12f, center = p, style = Stroke(width = 2.5f))
            }
        }

        MapOverlayMode.NORMAL -> {}
    }
}
