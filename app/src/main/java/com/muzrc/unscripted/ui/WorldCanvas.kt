package com.muzrc.unscripted.ui

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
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
import kotlin.math.cos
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
            color = android.graphics.Color.parseColor("#C40D1612")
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
        val nightNow = engine.isNight()

        fun toScreen(wx: Float, wy: Float): Offset =
            Offset(halfW + (wx - camera.worldX) * z, halfH + (wy - camera.worldY) * z)

        // Latar rumput bermusim dengan tona semula jadi lebih kaya
        val grassBase = when (engine.currentSeason) {
            Season.SUBUR -> Color(0xFF476B46)
            Season.KEMARAU -> Color(0xFF847346)
            Season.MONSUN -> Color(0xFF34563F)
            Season.DINGIN -> Color(0xFF435B59)
        }
        val grassAlt = when (engine.currentSeason) {
            Season.SUBUR -> Color(0xFF51774F)
            Season.KEMARAU -> Color(0xFF8F7D4E)
            Season.MONSUN -> Color(0xFF3D6249)
            Season.DINGIN -> Color(0xFF4E6866)
        }
        val flowerCol = when (engine.currentSeason) {
            Season.SUBUR -> Color(0xCCFFE082)
            Season.KEMARAU -> Color(0x88D7B36A)
            Season.MONSUN -> Color(0xAA80DEEA)
            Season.DINGIN -> Color(0xAAE0F2F1)
        }
        drawRect(color = grassBase, size = size)

        val minGx = max(0, (camera.worldX - halfW / z - 2f).toInt())
        val maxGx = min(engine.gridSize - 1, (camera.worldX + halfW / z + 2f).toInt())
        val minGy = max(0, (camera.worldY - halfH / z - 2f).toInt())
        val maxGy = min(engine.gridSize - 1, (camera.worldY + halfH / z + 2f).toInt())

        val n = engine.gridSize
        val waterDeep = if (engine.currentSeason == Season.KEMARAU) Color(0xFF387687) else Color(0xFF216182)
        val waterEdge = if (engine.currentSeason == Season.KEMARAU) Color(0xFF5394A4) else Color(0xFF3383A6)
        val bankColor = if (engine.currentSeason == Season.KEMARAU) Color(0xFFB39D74) else Color(0xFFA69068)
        val rockTileColor = Color(0xFF646B66)

        // 1. Permukaan sungai hidup, tebing berpasir, tekstur rumput & denai tanah
        val tileStep = if (z < 10f) 2 else 1
        val tileDrawSize = z * tileStep + 1.3f
        for (gy in minGy..maxGy step tileStep) {
            for (gx in minGx..maxGx step tileStep) {
                val idx = gy * n + gx
                val t = engine.terrain[idx].toInt()
                val pos = toScreen(gx.toFloat(), gy.toFloat())
                val hash = (gx * 73856093 xor gy * 19349663) and 0x7FFFFFFF
                when (t) {
                    1 -> {
                        val isShore = (gy > 0 && engine.terrain[(gy - 1) * n + gx] != 1.toByte()) ||
                            (gy < n - 1 && engine.terrain[(gy + 1) * n + gx] != 1.toByte())
                        drawRect(if (isShore) waterEdge else waterDeep, topLeft = pos, size = Size(tileDrawSize, tileDrawSize))
                        if (isShore && z >= 12f && (hash % 3 == 0)) {
                            // Buih halus di gigi air tebing
                            val wave = sin((tickRead * 0.08 + gx * 0.6)).toFloat() * (z * 0.08f)
                            drawLine(
                                color = Color(0x55D4F1FA),
                                start = Offset(pos.x + z * 0.1f, pos.y + z * 0.18f + wave),
                                end = Offset(pos.x + z * 0.85f, pos.y + z * 0.18f + wave),
                                strokeWidth = max(1.2f, z * 0.06f),
                                cap = StrokeCap.Round
                            )
                        } else if (z >= 10f && ((gx + gy * 3) % 6 == 0)) {
                            // Riak kilauan arus sungai
                            val drift = ((tickRead * 0.045f + (hash % 10) * 0.1f) % 1f) * z * 0.65f
                            drawLine(
                                color = Color(0x55B8ECFA),
                                start = Offset(pos.x + drift, pos.y + z * 0.5f),
                                end = Offset(pos.x + drift + z * 0.36f, pos.y + z * 0.5f),
                                strokeWidth = max(1.2f, z * 0.065f),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    2 -> {
                        drawRect(bankColor, topLeft = pos, size = Size(tileDrawSize, tileDrawSize))
                        if (z >= 14f && (hash % 7 == 0)) {
                            drawCircle(Color(0x337A6542), radius = z * 0.11f, center = Offset(pos.x + z * 0.35f, pos.y + z * 0.6f))
                        }
                    }
                    3 -> {
                        drawRect(rockTileColor, topLeft = pos, size = Size(tileDrawSize, tileDrawSize))
                        if (z >= 12f && (hash % 4 == 0)) {
                            drawCircle(Color(0x44B0BEC5), radius = z * 0.16f, center = Offset(pos.x + z * 0.45f, pos.y + z * 0.4f))
                        }
                    }
                    else -> {
                        // Tompokan rumput organik & bunga liar halus supaya padang tak nampak rata
                        if (z >= 11f) {
                            when (hash % 17) {
                                0, 1, 2 -> drawCircle(
                                    color = grassAlt,
                                    radius = z * 0.58f,
                                    center = Offset(pos.x + z * 0.5f, pos.y + z * 0.5f)
                                )
                                3 -> if (z >= 15f) {
                                    // Helai rumput kecil
                                    val bx = pos.x + z * 0.45f
                                    val by = pos.y + z * 0.65f
                                    drawLine(Color(0x55294629), Offset(bx, by), Offset(bx - z * 0.1f, by - z * 0.24f), strokeWidth = max(1.2f, z * 0.06f), cap = StrokeCap.Round)
                                    drawLine(Color(0x55294629), Offset(bx, by), Offset(bx + z * 0.12f, by - z * 0.22f), strokeWidth = max(1.2f, z * 0.06f), cap = StrokeCap.Round)
                                }
                                4 -> if (z >= 16f && engine.currentSeason != Season.KEMARAU) {
                                    // Kuntum bunga padang halus
                                    drawCircle(flowerCol, radius = max(1.4f, z * 0.07f), center = Offset(pos.x + z * 0.55f, pos.y + z * 0.45f))
                                }
                            }
                        }

                        // Denai tapak kaki lembut
                        val wear = engine.footpaths[idx].toInt()
                        if (wear > 2) {
                            val alpha = (wear / 55f).coerceIn(0.14f, 0.72f)
                            drawCircle(
                                color = Color(0xFF9C7E58).copy(alpha = alpha),
                                radius = z * 0.56f,
                                center = Offset(pos.x + z * 0.5f, pos.y + z * 0.5f)
                            )
                            if (wear > 18 && z >= 13f) {
                                drawCircle(
                                    color = Color(0xFF7D6241).copy(alpha = alpha * 0.5f),
                                    radius = z * 0.28f,
                                    center = Offset(pos.x + z * 0.5f, pos.y + z * 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Sumber Alam Berlapis & Bergoyang Lembut
        val windBoost = if (engine.currentWeather == WeatherType.BERANGIN) 2.2f else 1.0f
        for (node in engine.resources) {
            if (node.amount <= 0) continue
            if (node.x < minGx - 2 || node.x > maxGx + 2 || node.y < minGy - 2 || node.y > maxGy + 2) continue
            val p = toScreen(node.x, node.y)
            val sway = sin((tickRead * 0.055 + node.id * 0.9)).toFloat() * (z * 0.085f * windBoost)
            when (node.type) {
                ResourceType.POKOK_BALAK -> {
                    // Bayang tanah lembut
                    drawOval(
                        color = Color(0x38000000),
                        topLeft = Offset(p.x - z * 0.52f, p.y + z * 0.06f),
                        size = Size(z * 1.15f, z * 0.58f)
                    )
                    // Batang pokok + highlight kulit kayu
                    drawLine(
                        color = Color(0xFF5D4037),
                        start = Offset(p.x, p.y + z * 0.22f),
                        end = Offset(p.x + sway * 0.35f, p.y - z * 0.16f),
                        strokeWidth = max(2.2f, z * 0.24f),
                        cap = StrokeCap.Round
                    )
                    val canopyBack = when (engine.currentSeason) {
                        Season.KEMARAU -> Color(0xFF6B7738)
                        Season.MONSUN -> Color(0xFF1F4E2E)
                        Season.DINGIN -> Color(0xFF2B524D)
                        Season.SUBUR -> Color(0xFF255930)
                    }
                    val canopyMid = when (engine.currentSeason) {
                        Season.KEMARAU -> Color(0xFF8A9144)
                        Season.MONSUN -> Color(0xFF2D6A3E)
                        Season.DINGIN -> Color(0xFF386B63)
                        Season.SUBUR -> Color(0xFF33733D)
                    }
                    val canopyHi = when (engine.currentSeason) {
                        Season.KEMARAU -> Color(0xFFB5AC55)
                        Season.MONSUN -> Color(0xFF478A55)
                        Season.DINGIN -> Color(0xFF598F86)
                        Season.SUBUR -> Color(0xFF529B56)
                    }
                    // 3 lapisan rimbunan daun
                    drawCircle(canopyBack, radius = z * 0.56f, center = Offset(p.x + sway, p.y - z * 0.14f))
                    drawCircle(canopyMid, radius = z * 0.44f, center = Offset(p.x + sway - z * 0.14f, p.y - z * 0.26f))
                    drawCircle(canopyHi, radius = z * 0.26f, center = Offset(p.x + sway - z * 0.2f, p.y - z * 0.36f))
                }
                ResourceType.SEMAK_BUAH -> {
                    drawCircle(Color(0x2E000000), radius = z * 0.36f, center = Offset(p.x + z * 0.06f, p.y + z * 0.1f))
                    drawCircle(Color(0xFF2E5E36), radius = z * 0.35f, center = p)
                    drawCircle(Color(0xFF437A48), radius = z * 0.24f, center = Offset(p.x - z * 0.08f, p.y - z * 0.08f))
                    drawCircle(Color(0xFFFF4D5A), radius = max(1.6f, z * 0.09f), center = Offset(p.x - z * 0.12f, p.y - z * 0.08f))
                    drawCircle(Color(0xFFFF6B57), radius = max(1.6f, z * 0.085f), center = Offset(p.x + z * 0.12f, p.y + z * 0.05f))
                    drawCircle(Color(0xFFFF4D5A), radius = max(1.4f, z * 0.075f), center = Offset(p.x + z * 0.04f, p.y - z * 0.16f))
                }
                ResourceType.BATU_TAJAM, ResourceType.BATU_BULAT -> {
                    val baseCol = if (node.type == ResourceType.BATU_TAJAM) Color(0xFF8D99A3) else Color(0xFF707A80)
                    val hiCol = if (node.type == ResourceType.BATU_TAJAM) Color(0xFFC5CFD6) else Color(0xFF9EA8AE)
                    drawOval(Color(0x33000000), Offset(p.x - z * 0.28f, p.y + z * 0.02f), Size(z * 0.62f, z * 0.34f))
                    drawCircle(baseCol, radius = z * 0.28f, center = p)
                    drawCircle(hiCol, radius = z * 0.14f, center = Offset(p.x - z * 0.08f, p.y - z * 0.08f))
                }
                ResourceType.TANAH_LIAT -> {
                    drawOval(Color(0xFF9E5A3C), Offset(p.x - z * 0.34f, p.y - z * 0.22f), Size(z * 0.68f, z * 0.44f))
                    drawOval(Color(0xFFB8704E), Offset(p.x - z * 0.2f, p.y - z * 0.12f), Size(z * 0.34f, z * 0.2f))
                }
                ResourceType.HERBA -> {
                    drawCircle(Color(0x3300E676), radius = z * 0.38f, center = p)
                    drawCircle(Color(0xFF39A86B), radius = z * 0.22f, center = p)
                    drawCircle(Color(0xFFA7FFEB), radius = max(1.4f, z * 0.08f), center = Offset(p.x - z * 0.06f, p.y - z * 0.08f))
                    drawCircle(Color(0xFFE0F7FA), radius = max(1.2f, z * 0.06f), center = Offset(p.x + z * 0.09f, p.y + z * 0.04f))
                }
                ResourceType.ROTAN, ResourceType.RANTING, ResourceType.RUMPUT_KERING -> {
                    val col = when (node.type) {
                        ResourceType.ROTAN -> Color(0xFF8FA354)
                        ResourceType.RANTING -> Color(0xFF8D6E63)
                        else -> Color(0xFFD4B572)
                    }
                    drawLine(col, Offset(p.x - z * 0.22f, p.y - z * 0.12f), Offset(p.x + z * 0.22f, p.y + z * 0.12f), strokeWidth = max(1.5f, z * 0.1f), cap = StrokeCap.Round)
                    drawLine(col, Offset(p.x - z * 0.12f, p.y + z * 0.14f), Offset(p.x + z * 0.18f, p.y - z * 0.1f), strokeWidth = max(1.3f, z * 0.08f), cap = StrokeCap.Round)
                }
            }
        }

        // 3. Struktur & Binaan Kampung Lebih Terperinci
        for (st in engine.structures) {
            if (st.x < minGx - 3 || st.x > maxGx + 3 || st.y < minGy - 3 || st.y > maxGy + 3) continue
            val p = toScreen(st.x, st.y)
            when (st.type) {
                StructureType.UNGGUN_API -> {
                    // Gelang batu unggun + kayu bersilang
                    drawCircle(Color(0x33000000), radius = z * 0.52f, center = Offset(p.x, p.y + z * 0.08f))
                    for (ang in 0 until 6) {
                        val rad = ang * (Math.PI / 3.0)
                        drawCircle(
                            color = Color(0xFF6B7075),
                            radius = max(1.6f, z * 0.13f),
                            center = Offset(p.x + (cos(rad) * z * 0.4f).toFloat(), p.y + (sin(rad) * z * 0.36f).toFloat())
                        )
                    }
                    drawLine(Color(0xFF5D4037), Offset(p.x - z * 0.26f, p.y - z * 0.12f), Offset(p.x + z * 0.26f, p.y + z * 0.12f), strokeWidth = max(2f, z * 0.11f), cap = StrokeCap.Round)
                    drawLine(Color(0xFF4E342E), Offset(p.x + z * 0.24f, p.y - z * 0.14f), Offset(p.x - z * 0.24f, p.y + z * 0.14f), strokeWidth = max(2f, z * 0.11f), cap = StrokeCap.Round)

                    if (st.fuel > 2f) {
                        val flicker = 1f + sin(tickRead * 0.38 + st.id).toFloat() * 0.16f
                        val glowRad = z * (if (nightNow) 4.8f else 3.4f) * flicker
                        val glowAlpha = if (nightNow) 0xAAFF9800 else 0x77FF9800
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(glowAlpha), Color(0x00FF9800)),
                                center = p,
                                radius = glowRad
                            ),
                            radius = glowRad,
                            center = p
                        )
                        // Lidah api 3 lapis
                        val flamePath = Path().apply {
                            moveTo(p.x, p.y - z * 0.45f * flicker)
                            lineTo(p.x - z * 0.24f, p.y + z * 0.08f)
                            lineTo(p.x + z * 0.24f, p.y + z * 0.08f)
                            close()
                        }
                        drawPath(flamePath, Color(0xFFFF5722))
                        drawCircle(Color(0xFFFF9800), radius = z * 0.24f * flicker, center = Offset(p.x, p.y - z * 0.05f))
                        drawCircle(Color(0xFFFFF59D), radius = z * 0.12f * flicker, center = Offset(p.x, p.y - z * 0.02f))
                        // Percikan bara naik
                        val sparkY = ((tickRead * 0.08f + st.id) % 1f) * z * 0.9f
                        drawCircle(Color(0xCCFFD54F), radius = max(1.2f, z * 0.05f), center = Offset(p.x + sin(tickRead * 0.25 + st.id).toFloat() * z * 0.18f, p.y - z * 0.2f - sparkY))
                    } else {
                        drawCircle(Color(0xFF3E3E3E), radius = z * 0.18f, center = p)
                    }
                }
                StructureType.PONDOK_DAUN -> {
                    drawOval(Color(0x38000000), Offset(p.x - z * 0.72f, p.y + z * 0.15f), Size(z * 1.48f, z * 0.56f))
                    val path = Path().apply {
                        moveTo(p.x, p.y - z * 0.78f)
                        lineTo(p.x - z * 0.68f, p.y + z * 0.46f)
                        lineTo(p.x + z * 0.68f, p.y + z * 0.46f)
                        close()
                    }
                    drawPath(path, color = Color(0xFF76995C))
                    val shadePath = Path().apply {
                        moveTo(p.x, p.y - z * 0.78f)
                        lineTo(p.x, p.y + z * 0.46f)
                        lineTo(p.x + z * 0.68f, p.y + z * 0.46f)
                        close()
                    }
                    drawPath(shadePath, color = Color(0x2A1B2E14))
                    drawPath(path, color = Color(0xFF4A3728), style = Stroke(width = max(1.5f, z * 0.08f)))
                    // Pintu masuk kecil
                    drawRoundRect(
                        color = Color(0xFF2B1F16),
                        topLeft = Offset(p.x - z * 0.16f, p.y + z * 0.08f),
                        size = Size(z * 0.32f, z * 0.38f),
                        cornerRadius = CornerRadius(z * 0.12f, z * 0.12f)
                    )
                }
                StructureType.PONDOK_KEKAL -> {
                    drawOval(Color(0x3D000000), Offset(p.x - z * 0.76f, p.y + z * 0.26f), Size(z * 1.6f, z * 0.55f))
                    // Dinding kayu
                    drawRoundRect(
                        color = Color(0xFF8D6E63),
                        topLeft = Offset(p.x - z * 0.64f, p.y - z * 0.34f),
                        size = Size(z * 1.28f, z * 0.92f),
                        cornerRadius = CornerRadius(z * 0.08f, z * 0.08f)
                    )
                    // Bumbung condong hangat
                    val roof = Path().apply {
                        moveTo(p.x, p.y - z * 0.84f)
                        lineTo(p.x - z * 0.78f, p.y - z * 0.24f)
                        lineTo(p.x + z * 0.78f, p.y - z * 0.24f)
                        close()
                    }
                    drawPath(roof, Color(0xFFAD5D28))
                    drawPath(roof, Color(0xFF5D3418), style = Stroke(width = max(1.4f, z * 0.07f)))
                    // Pintu + Tingkap bercahaya pada waktu malam!
                    drawRect(Color(0xFF3E2723), topLeft = Offset(p.x - z * 0.16f, p.y + z * 0.12f), size = Size(z * 0.32f, z * 0.46f))
                    val winCol = if (nightNow) Color(0xFFFFD54F) else Color(0xFF4E342E)
                    drawRect(winCol, topLeft = Offset(p.x + z * 0.24f, p.y - z * 0.06f), size = Size(z * 0.22f, z * 0.22f))
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x55FFD54F), Color(0x00FFD54F)), center = Offset(p.x + z * 0.35f, p.y + z * 0.05f), radius = z * 1.3f),
                            radius = z * 1.3f,
                            center = Offset(p.x + z * 0.35f, p.y + z * 0.05f)
                        )
                    }
                }
                StructureType.RAK_SALAI -> {
                    drawOval(Color(0x2E000000), Offset(p.x - z * 0.5f, p.y + z * 0.15f), Size(z * 1.0f, z * 0.32f))
                    drawRoundRect(Color(0xFF6D4C41), Offset(p.x - z * 0.48f, p.y - z * 0.28f), Size(z * 0.96f, z * 0.56f), CornerRadius(z * 0.08f, z * 0.08f))
                    drawLine(Color(0xFFA1887F), Offset(p.x - z * 0.44f, p.y - z * 0.16f), Offset(p.x + z * 0.44f, p.y - z * 0.16f), strokeWidth = max(1.5f, z * 0.07f))
                    if (st.storedFood > 0) {
                        val pieces = min(3, st.storedFood)
                        for (k in 0 until pieces) {
                            val ox = (k - (pieces - 1) / 2f) * z * 0.25f
                            drawRoundRect(Color(0xFFE07A5F), Offset(p.x + ox - z * 0.08f, p.y - z * 0.1f), Size(z * 0.16f, z * 0.28f), CornerRadius(3f, 3f))
                        }
                    }
                }
                StructureType.PETAK_TANAMAN -> {
                    drawRoundRect(Color(0xFF543A2C), Offset(p.x - z * 0.75f, p.y - z * 0.54f), Size(z * 1.5f, z * 1.08f), CornerRadius(z * 0.12f, z * 0.12f))
                    // Alur batas tanah
                    for (ry in listOf(-0.22f, 0.22f)) {
                        drawLine(Color(0xFF3E291E), Offset(p.x - z * 0.62f, p.y + z * ry), Offset(p.x + z * 0.62f, p.y + z * ry), strokeWidth = max(1.2f, z * 0.07f))
                    }
                    val cropColor = if (st.cropProgress >= 95f) Color(0xFFFFCA3A) else Color(0xFF7BC950)
                    val cropR = (z * 0.08f) + (st.cropProgress / 100f) * (z * 0.15f)
                    for (cx in listOf(-0.4f, 0f, 0.4f)) {
                        for (cy in listOf(-0.22f, 0.22f)) {
                            drawCircle(cropColor, radius = cropR, center = Offset(p.x + z * cx, p.y + z * cy))
                            if (st.cropProgress >= 95f) {
                                drawCircle(Color(0xFFFFF59D), radius = cropR * 0.45f, center = Offset(p.x + z * cx - cropR * 0.2f, p.y + z * cy - cropR * 0.2f))
                            }
                        }
                    }
                }
                StructureType.PAGAR_KAYU -> {
                    drawLine(Color(0xFF795548), Offset(p.x - z * 0.78f, p.y), Offset(p.x + z * 0.78f, p.y), strokeWidth = max(2.2f, z * 0.16f), cap = StrokeCap.Round)
                    for (px in listOf(-0.62f, -0.2f, 0.2f, 0.62f)) {
                        drawCircle(Color(0xFF4E342E), radius = z * 0.14f, center = Offset(p.x + z * px, p.y))
                        drawCircle(Color(0xFFA1887F), radius = z * 0.06f, center = Offset(p.x + z * px - z * 0.03f, p.y - z * 0.03f))
                    }
                }
                StructureType.JAMBATAN_KAYU -> {
                    drawRect(Color(0x44000000), topLeft = Offset(p.x - z * 0.9f, p.y - z * 0.38f), size = Size(z * 1.85f, z * 1.08f))
                    drawRect(Color(0xFF7D5A47), topLeft = Offset(p.x - z * 0.92f, p.y - z * 0.52f), size = Size(z * 1.84f, z * 1.04f))
                    for (px in listOf(-0.65f, -0.22f, 0.22f, 0.65f)) {
                        drawLine(Color(0xFF4E342E), Offset(p.x + z * px, p.y - z * 0.52f), Offset(p.x + z * px, p.y + z * 0.52f), strokeWidth = max(1.5f, z * 0.08f))
                    }
                    drawLine(Color(0xFFBCAAA4), Offset(p.x - z * 0.92f, p.y - z * 0.52f), Offset(p.x + z * 0.92f, p.y - z * 0.52f), strokeWidth = max(2f, z * 0.1f))
                    drawLine(Color(0xFFBCAAA4), Offset(p.x - z * 0.92f, p.y + z * 0.52f), Offset(p.x + z * 0.92f, p.y + z * 0.52f), strokeWidth = max(2f, z * 0.1f))
                }
                StructureType.BENGKEL_TUKANG -> {
                    drawOval(Color(0x38000000), Offset(p.x - z * 0.8f, p.y + z * 0.24f), Size(z * 1.65f, z * 0.5f))
                    drawRoundRect(Color(0xFF5D4037), Offset(p.x - z * 0.72f, p.y - z * 0.5f), Size(z * 1.44f, z * 1.05f), CornerRadius(z * 0.08f, z * 0.08f))
                    drawRect(Color(0xFF3E2723), topLeft = Offset(p.x - z * 0.78f, p.y - z * 0.64f), size = Size(z * 1.56f, z * 0.42f))
                    // Andas besi & bara tempaan
                    drawCircle(Color(0xFF90A4AE), radius = z * 0.19f, center = Offset(p.x + z * 0.34f, p.y + z * 0.22f))
                    val forgePulse = 0.6f + 0.4f * sin(tickRead * 0.25 + st.id).toFloat()
                    drawCircle(Color(0xFFFF6D00).copy(alpha = forgePulse), radius = z * 0.15f, center = Offset(p.x - z * 0.32f, p.y + z * 0.2f))
                }
                StructureType.PERIGI -> {
                    drawCircle(Color(0x33000000), radius = z * 0.5f, center = Offset(p.x + z * 0.06f, p.y + z * 0.1f))
                    drawCircle(Color(0xFF8A9299), radius = z * 0.46f, center = p)
                    drawCircle(Color(0xFF287FA3), radius = z * 0.30f, center = p)
                    drawCircle(Color(0x66B3E5FC), radius = z * 0.12f, center = Offset(p.x - z * 0.08f, p.y - z * 0.08f))
                    drawLine(Color(0xFF5D4037), Offset(p.x - z * 0.48f, p.y), Offset(p.x + z * 0.48f, p.y), strokeWidth = max(1.6f, z * 0.08f))
                }
                StructureType.BATU_NISAN -> {
                    drawOval(Color(0x33000000), Offset(p.x - z * 0.2f, p.y + z * 0.1f), Size(z * 0.42f, z * 0.18f))
                    drawRoundRect(
                        color = Color(0xFFB0BEC5),
                        topLeft = Offset(p.x - z * 0.16f, p.y - z * 0.28f),
                        size = Size(z * 0.32f, z * 0.46f),
                        cornerRadius = CornerRadius(z * 0.14f, z * 0.14f)
                    )
                    drawLine(Color(0xFF607D8B), Offset(p.x - z * 0.08f, p.y - z * 0.08f), Offset(p.x + z * 0.08f, p.y - z * 0.08f), strokeWidth = max(1f, z * 0.05f))
                }
            }
        }

        // 3B. Kebakaran Padang (Wildfires)
        for (fire in engine.wildfires) {
            if (fire.x < minGx - 4 || fire.x > maxGx + 4 || fire.y < minGy - 4 || fire.y > maxGy + 4) continue
            val p = toScreen(fire.x, fire.y)
            val flicker = 1f + sin((tickRead + fire.id) * 0.45).toFloat() * 0.2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xAAFF3D00), Color(0x00FF3D00)),
                    center = p,
                    radius = z * 3.0f * flicker
                ),
                radius = z * 3.0f * flicker,
                center = p
            )
            drawCircle(Color(0xFFFF3D00), radius = z * 0.46f * flicker, center = p)
            drawCircle(Color(0xFFFFEA00), radius = z * 0.22f * flicker, center = Offset(p.x, p.y - z * 0.1f))
        }

        // 4. Haiwan Liar Dengan Siluet Jelas
        for (w in engine.wildlife) {
            if (w.x < minGx - 2 || w.x > maxGx + 2 || w.y < minGy - 2 || w.y > maxGy + 2) continue
            val p = toScreen(w.x, w.y)
            val hop = sin(tickRead * 0.22 + w.id).toFloat() * (z * 0.04f)
            when (w.kind) {
                WildlifeKind.ARNAB -> {
                    val r = z * 0.17f
                    drawCircle(Color(0x33000000), radius = r, center = Offset(p.x, p.y + r * 0.5f))
                    drawCircle(Color(0xFFE6DFD5), radius = r, center = Offset(p.x, p.y + hop))
                    // Telinga kecil arnab
                    drawLine(Color(0xFFD5CBBF), Offset(p.x - r * 0.3f, p.y - r * 0.5f + hop), Offset(p.x - r * 0.5f, p.y - r * 1.45f + hop), strokeWidth = max(1.4f, z * 0.06f), cap = StrokeCap.Round)
                    drawLine(Color(0xFFD5CBBF), Offset(p.x + r * 0.2f, p.y - r * 0.5f + hop), Offset(p.x + r * 0.35f, p.y - r * 1.45f + hop), strokeWidth = max(1.4f, z * 0.06f), cap = StrokeCap.Round)
                }
                WildlifeKind.RUSA -> {
                    val r = z * 0.26f
                    drawOval(Color(0x33000000), Offset(p.x - r, p.y + r * 0.2f), Size(r * 2f, r * 0.9f))
                    drawOval(Color(0xFFB57B4C), Offset(p.x - r, p.y - r * 0.5f + hop), Size(r * 1.8f, r * 1.1f))
                    drawCircle(Color(0xFFC98F5D), radius = r * 0.55f, center = Offset(p.x + r * 0.7f, p.y - r * 0.55f + hop))
                    // Tanduk kecil rusa
                    if (z >= 13f) {
                        drawLine(Color(0xFFD7CCC8), Offset(p.x + r * 0.7f, p.y - r + hop), Offset(p.x + r * 0.95f, p.y - r * 1.55f + hop), strokeWidth = max(1.2f, z * 0.05f))
                    }
                }
                WildlifeKind.BABI_HUTAN -> {
                    val r = z * 0.27f
                    drawOval(Color(0x33000000), Offset(p.x - r, p.y + r * 0.2f), Size(r * 2.1f, r * 0.9f))
                    drawOval(Color(0xFF5D4B43), Offset(p.x - r, p.y - r * 0.6f + hop), Size(r * 2.0f, r * 1.3f))
                    drawCircle(Color(0xFF8D6E63), radius = r * 0.32f, center = Offset(p.x + r * 0.85f, p.y + hop))
                }
                WildlifeKind.PEMANGSA_MALAM -> {
                    val r = z * 0.29f
                    drawOval(Color(0x44000000), Offset(p.x - r, p.y + r * 0.25f), Size(r * 2.2f, r * 0.9f))
                    drawOval(Color(0xFFD6842A), Offset(p.x - r, p.y - r * 0.55f + hop), Size(r * 2.0f, r * 1.15f))
                    drawCircle(Color(0xFFE09536), radius = r * 0.58f, center = Offset(p.x + r * 0.78f, p.y - r * 0.15f + hop))
                    // Mata menyala waktu malam
                    val eyeCol = if (nightNow) Color(0xFFFFEE58) else Color(0xFF212121)
                    drawCircle(eyeCol, radius = max(1.3f, z * 0.06f), center = Offset(p.x + r * 0.98f, p.y - r * 0.22f + hop))
                }
            }
        }

        // 5. Figura Mini Settler Hidup (Kaki melangkah, mata, mahkota 3 bucu, obor bercahaya)
        for (s in engine.settlers) {
            if (s.x < minGx - 2 || s.x > maxGx + 2 || s.y < minGy - 2 || s.y > maxGy + 2) continue
            val p = toScreen(s.x, s.y)
            val isMoving = s.currentAction != ActionType.IDLE && s.currentAction != ActionType.TIDUR
            val bob = if (s.currentAction == ActionType.TIDUR) 0f else sin(s.animPhase.toDouble()).toFloat() * (z * 0.08f)
            val stride = if (isMoving) sin(s.animPhase.toDouble()).toFloat() * (z * 0.14f) else 0f
            val scale = when {
                s.ageYears < 6f -> 0.56f
                s.ageYears < engine.config.adultAge -> 0.76f
                else -> 1f
            }

            if (s.id == selectedSettlerId) {
                val selPulse = 0.68f + sin(tickRead * 0.2).toFloat() * 0.06f
                drawCircle(
                    color = Color(0xFFFFD166),
                    radius = z * selPulse,
                    center = p,
                    style = Stroke(width = max(2f, z * 0.12f))
                )
            }

            // Aura emas lembut jika Tetua / Ketua Kampung
            if (s.isChief) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0x55FFD166), Color(0x00FFD166)), center = p, radius = z * 0.75f),
                    radius = z * 0.75f,
                    center = p
                )
            }

            // Bayang kaki lembut
            drawOval(
                color = Color(0x48000000),
                topLeft = Offset(p.x - z * 0.30f * scale, p.y + z * 0.14f * scale),
                size = Size(z * 0.60f * scale, z * 0.26f * scale)
            )

            // Kaki kecil yang berayun semasa berjalan
            if (z >= 12f && s.currentAction != ActionType.TIDUR) {
                val legW = max(1.6f, z * 0.09f * scale)
                drawLine(
                    color = Color(0xFF3E2723),
                    start = Offset(p.x - z * 0.10f * scale, p.y + z * 0.12f * scale + bob),
                    end = Offset(p.x - z * 0.10f * scale - stride, p.y + z * 0.32f * scale),
                    strokeWidth = legW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFF3E2723),
                    start = Offset(p.x + z * 0.10f * scale, p.y + z * 0.12f * scale + bob),
                    end = Offset(p.x + z * 0.10f * scale + stride, p.y + z * 0.32f * scale),
                    strokeWidth = legW,
                    cap = StrokeCap.Round
                )
            }

            // Badan (warna baju + gelang kampung satelit)
            drawCircle(Color(s.clothesColorHex), radius = z * 0.28f * scale, center = Offset(p.x, p.y + bob))
            // Highlight bahu kecil
            drawCircle(Color(0x28FFFFFF), radius = z * 0.13f * scale, center = Offset(p.x - z * 0.08f * scale, p.y - z * 0.06f * scale + bob))
            if (s.villageId > 1) {
                val vCol = if (s.villageId == 2) Color(0xFF4FC3F7) else Color(0xFF69F0AE)
                drawCircle(vCol, radius = z * 0.30f * scale, center = Offset(p.x, p.y + bob), style = Stroke(width = max(1.3f, z * 0.055f)))
            }

            // Kepala
            val headCenter = Offset(p.x, p.y - z * 0.23f * scale + bob)
            drawCircle(Color(s.skinColorHex), radius = z * 0.21f * scale, center = headCenter)

            // Mata ekspresif apabila di-zoom dekat
            if (z >= 16f) {
                val eyeY = headCenter.y + z * 0.03f * scale
                val eyeR = max(1.1f, z * 0.032f * scale)
                if (s.currentAction == ActionType.TIDUR) {
                    drawLine(Color(0xFF2B211A), Offset(headCenter.x - z * 0.09f * scale, eyeY), Offset(headCenter.x - z * 0.03f * scale, eyeY), strokeWidth = 1.4f)
                    drawLine(Color(0xFF2B211A), Offset(headCenter.x + z * 0.03f * scale, eyeY), Offset(headCenter.x + z * 0.09f * scale, eyeY), strokeWidth = 1.4f)
                } else {
                    drawCircle(Color(0xFF1F1712), radius = eyeR, center = Offset(headCenter.x - z * 0.065f * scale, eyeY))
                    drawCircle(Color(0xFF1F1712), radius = eyeR, center = Offset(headCenter.x + z * 0.065f * scale, eyeY))
                }
            }

            // Rambut (uban bila usia >= 55)
            drawArc(
                color = if (s.ageYears >= 55f) Color(0xFFE0E0E0) else Color(s.hairColorHex),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(p.x - z * 0.21f * scale, p.y - z * 0.44f * scale + bob),
                size = Size(z * 0.42f * scale, z * 0.36f * scale)
            )

            // Mahkota emas 3 bucu untuk Tetua Kampung
            if (s.isChief) {
                val cy = p.y - z * 0.46f * scale + bob
                val crown = Path().apply {
                    moveTo(p.x - z * 0.14f, cy)
                    lineTo(p.x - z * 0.15f, cy - z * 0.15f)
                    lineTo(p.x - z * 0.05f, cy - z * 0.07f)
                    lineTo(p.x, cy - z * 0.18f)
                    lineTo(p.x + z * 0.05f, cy - z * 0.07f)
                    lineTo(p.x + z * 0.15f, cy - z * 0.15f)
                    lineTo(p.x + z * 0.14f, cy)
                    close()
                }
                drawPath(crown, Color(0xFFFFD700))
            }

            // Alat di tangan (lebih jelas + obor bercahaya di malam hari)
            if (s.equippedTool != null && z >= 11f) {
                val handStart = Offset(p.x + z * 0.22f * scale, p.y + bob)
                val handEnd = Offset(p.x + z * 0.48f * scale, p.y - z * 0.28f * scale + bob)
                when (s.equippedTool) {
                    ItemType.OBOR_API -> {
                        drawLine(Color(0xFF6D4C41), handStart, handEnd, strokeWidth = max(2f, z * 0.08f), cap = StrokeCap.Round)
                        drawCircle(Color(0xFFFF9800), radius = max(2.2f, z * 0.11f), center = handEnd)
                        drawCircle(Color(0xFFFFF59D), radius = max(1.2f, z * 0.06f), center = handEnd)
                        if (nightNow) {
                            drawCircle(
                                brush = Brush.radialGradient(listOf(Color(0x66FF9800), Color(0x00FF9800)), center = handEnd, radius = z * 1.8f),
                                radius = z * 1.8f,
                                center = handEnd
                            )
                        }
                    }
                    ItemType.LEMBING -> {
                        drawLine(Color(0xFF8D6E63), handStart, handEnd, strokeWidth = max(1.8f, z * 0.07f), cap = StrokeCap.Round)
                        drawCircle(Color(0xFFE0E6EA), radius = max(1.8f, z * 0.075f), center = handEnd)
                    }
                    ItemType.KAPAK_BATU -> {
                        drawLine(Color(0xFF795548), handStart, handEnd, strokeWidth = max(1.8f, z * 0.08f), cap = StrokeCap.Round)
                        drawRect(Color(0xFFB0BEC5), topLeft = Offset(handEnd.x - z * 0.09f, handEnd.y - z * 0.08f), size = Size(z * 0.18f, z * 0.13f))
                    }
                    else -> {
                        drawLine(Color(0xFFCFD8DC), handStart, handEnd, strokeWidth = max(1.8f, z * 0.075f), cap = StrokeCap.Round)
                    }
                }
            }

            // Penunjuk kritikal / cedera / mengandung
            when {
                s.ailment != AilmentType.NONE || s.health < 40f ->
                    drawCircle(Color(0xFFEF476F), radius = z * 0.12f, center = Offset(p.x + z * 0.25f, p.y - z * 0.48f))
                s.pregnancyTimer >= 0f ->
                    drawCircle(Color(0xFFF48FB1), radius = z * 0.11f, center = Offset(p.x - z * 0.23f, p.y - z * 0.46f))
            }
        }

        // 5B. Kesan Persekitaran: Asap Unggun & Habuk Kayu
        for (pt in engine.particles) {
            if (pt.x < minGx - 2 || pt.x > maxGx + 2 || pt.y < minGy - 2 || pt.y > maxGy + 2) continue
            val p = toScreen(pt.x, pt.y)
            val ratio = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            when (pt.type) {
                ParticleType.SMOKE -> {
                    val radius = z * (0.18f + (1f - ratio) * 0.38f)
                    drawCircle(
                        color = Color(0xFFCFD8DC).copy(alpha = ratio * 0.36f),
                        radius = radius,
                        center = p
                    )
                }
                ParticleType.WOODCHIP -> {
                    drawCircle(
                        color = Color(0xFFD7A86E).copy(alpha = ratio * 0.92f),
                        radius = max(2f, z * 0.08f),
                        center = p
                    )
                }
            }
        }

        // 5C. Buih Aksi Mini Terapung (❤️ 💡 🤝 ⚔️ 🩺 🎒 🎉 🕯️)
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

        // 6. Pencahayaan Emas Senja/Subuh, Kunang-Kunang Malam, Hujan & Angin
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
                    labelBorderPaint.color = when (v.id) {
                        1 -> android.graphics.Color.parseColor("#88FFD166")
                        2 -> android.graphics.Color.parseColor("#884FC3F7")
                        else -> android.graphics.Color.parseColor("#8869F0AE")
                    }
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

    // Cahaya emas lembut waktu Subuh (0.17..0.28) & Senja (0.64..0.75)
    val goldenAlpha = when {
        t in 0.17f..0.225f -> ((t - 0.17f) / 0.055f) * 0.15f
        t in 0.225f..0.28f -> ((0.28f - t) / 0.055f) * 0.15f
        t in 0.64f..0.695f -> ((t - 0.64f) / 0.055f) * 0.19f
        t in 0.695f..0.75f -> ((0.75f - t) / 0.055f) * 0.19f
        else -> 0f
    }
    if (goldenAlpha > 0.01f) {
        drawRect(color = Color(0xFFFF9E40).copy(alpha = goldenAlpha), size = size)
    }

    // Gelap malam biru-indigo semula jadi
    val nightAlpha = when {
        t in 0.72f..0.82f -> ((t - 0.72f) / 0.10f) * 0.48f
        t > 0.82f || t < 0.14f -> 0.48f
        t in 0.14f..0.22f -> ((0.22f - t) / 0.08f) * 0.48f
        else -> 0f
    }
    if (nightAlpha > 0.01f) {
        drawRect(color = Color(0xFF0A1426).copy(alpha = nightAlpha), size = size)
    }

    // Kunang-kunang lembut melayang waktu malam cerah
    if (nightAlpha > 0.22f && engine.currentWeather != WeatherType.HUJAN) {
        for (i in 0 until 14) {
            val phase = tick * 0.05 + i * 1.7
            val fx = (((i * 97 + sin(phase * 0.7) * 28.0) % size.width) + size.width) % size.width
            val fy = (((i * 151 + cos(phase * 0.6) * 24.0) % size.height) + size.height) % size.height
            val glow = ((sin(phase * 1.9) + 1.0) * 0.5).toFloat().coerceIn(0.1f, 0.9f)
            drawCircle(
                color = Color(0xFFC6FF00).copy(alpha = glow * 0.55f),
                radius = 6f,
                center = Offset(fx.toFloat(), fy.toFloat())
            )
            drawCircle(
                color = Color(0xFFFFFF8D).copy(alpha = glow),
                radius = 2.2f,
                center = Offset(fx.toFloat(), fy.toFloat())
            )
        }
    }

    // Kesan Cuaca: Hujan + Percikan / Angin / Kemarau Terik
    when (engine.currentWeather) {
        WeatherType.HUJAN -> {
            drawRect(color = Color(0xFF1B2B34).copy(alpha = 0.15f), size = size)
            for (i in 0 until 48) {
                val seed = (i * 7919 + tick * 19)
                val rx = ((seed % 1000) / 1000f) * size.width
                val ry = (((seed * 3 + tick * 33) % 1000) / 1000f) * size.height
                drawLine(
                    color = Color(0x88B8D8E8),
                    start = Offset(rx, ry),
                    end = Offset(rx - 6f, ry + 18f),
                    strokeWidth = 1.6f
                )
                if (i % 6 == 0) {
                    drawCircle(
                        color = Color(0x44CBE8F5),
                        radius = 4f,
                        center = Offset(rx - 6f, ry + 18f),
                        style = Stroke(width = 1f)
                    )
                }
            }
        }
        WeatherType.BERANGIN -> {
            for (i in 0 until 10) {
                val wx = (((tick * 9 + i * 193) % (size.width.toInt().coerceAtLeast(100) + 120)) - 60).toFloat()
                val wy = ((i * 137) % size.height.toInt().coerceAtLeast(100)).toFloat()
                drawLine(
                    color = Color(0x2AFFFFFF),
                    start = Offset(wx, wy),
                    end = Offset(wx + 54f, wy - 6f),
                    strokeWidth = 1.5f,
                    cap = StrokeCap.Round
                )
            }
        }
        WeatherType.KEMARAU_TERIK -> {
            if (nightAlpha < 0.1f) {
                drawRect(color = Color(0x16FFB74D), size = size)
            }
        }
        else -> {}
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
            for (i in engine.villages.indices) {
                for (j in i + 1 until engine.villages.size) {
                    val v1 = engine.villages[i]
                    val v2 = engine.villages[j]
                    val rel = engine.computeVillageRelation(v1.id, v2.id)
                    val lineCol = when {
                        rel >= 20f -> Color(0xCC66BB6A)
                        rel <= -20f -> Color(0xCCEF5350)
                        else -> Color(0xCCFFD54F)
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
