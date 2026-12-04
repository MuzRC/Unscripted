package com.muzrc.unscripted.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private fun villageAccentColor(villageId: Int): Color = when ((villageId - 1).coerceAtLeast(0) % 6) {
    0 -> Color(0xFFFFD166) // Emas
    1 -> Color(0xFF4FC3F7) // Biru Langit
    2 -> Color(0xFF69F0AE) // Hijau Pudina
    3 -> Color(0xFFFF8A80) // Merah Karang
    4 -> Color(0xFFCE93D8) // Ungu Lavender
    else -> Color(0xFFFFB74D) // Jingga Hangat
}

private fun villageBorderAndroidColor(villageId: Int): Int = when ((villageId - 1).coerceAtLeast(0) % 6) {
    0 -> android.graphics.Color.parseColor("#88FFD166")
    1 -> android.graphics.Color.parseColor("#884FC3F7")
    2 -> android.graphics.Color.parseColor("#8869F0AE")
    3 -> android.graphics.Color.parseColor("#88FF8A80")
    4 -> android.graphics.Color.parseColor("#88CE93D8")
    else -> android.graphics.Color.parseColor("#88FFB74D")
}

private val NPC_SHIRT_PALETTE = arrayOf(
    Color(0xFF6B8E78), Color(0xFF8C7A6B), Color(0xFF5C7E96), Color(0xFFA67C52),
    Color(0xFF7D6B8E), Color(0xFF966B6B), Color(0xFF6F8A5B), Color(0xFF7A858C)
)

private val WORKING_ACTIONS = setOf(
    ActionType.TEBANG_KAYU, ActionType.KUTIP_SUMBER, ActionType.MEMBURU,
    ActionType.TANAM_TUAI, ActionType.SERBU, ActionType.LINDUNG,
    ActionType.CIPTA_ALAT, ActionType.BINA
)

private fun blendArgb(baseArgb: Int, overlayArgb: Int): Int {
    val a = (overlayArgb ushr 24) and 0xFF
    if (a == 0) return baseArgb
    val invA = 255 - a
    val r = (((baseArgb ushr 16) and 0xFF) * invA + ((overlayArgb ushr 16) and 0xFF) * a) / 255
    val g = (((baseArgb ushr 8) and 0xFF) * invA + ((overlayArgb ushr 8) and 0xFF) * a) / 255
    val b = ((baseArgb and 0xFF) * invA + (overlayArgb and 0xFF) * a) / 255
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

private fun buildTerrainBitmap(
    n: Int,
    terrain: ByteArray,
    biomes: ByteArray,
    season: Season,
    isFlood: Boolean
): Bitmap {
    val pixels = IntArray(n * n)
    val grassBase = when (season) {
        Season.SUBUR -> 0xFF476B46.toInt()
        Season.KEMARAU -> 0xFF847346.toInt()
        Season.MONSUN -> 0xFF34563F.toInt()
        Season.DINGIN -> 0xFF435B59.toInt()
    }
    val grassAlt = when (season) {
        Season.SUBUR -> 0xFF51774F.toInt()
        Season.KEMARAU -> 0xFF8F7D4E.toInt()
        Season.MONSUN -> 0xFF3D6249.toInt()
        Season.DINGIN -> 0xFF4E6866.toInt()
    }
    val waterDeep = if (season == Season.KEMARAU) 0xFF387687.toInt() else 0xFF216182.toInt()
    val waterEdge = if (season == Season.KEMARAU) 0xFF5394A4.toInt() else 0xFF3383A6.toInt()
    val bankColor = if (isFlood) 0xFF2D7B9B.toInt() else if (season == Season.KEMARAU) 0xFFB39D74.toInt() else 0xFFA69068.toInt()
    val rockColor = 0xFF646B66.toInt()

    val biome1 = blendArgb(grassBase, 0x286A6E62.toInt())
    val biome2 = blendArgb(grassBase, 0x3214361C.toInt())
    val biome3 = blendArgb(grassBase, 0x229C8B48.toInt())
    val biome1Alt = blendArgb(grassAlt, 0x286A6E62.toInt())
    val biome2Alt = blendArgb(grassAlt, 0x3214361C.toInt())
    val biome3Alt = blendArgb(grassAlt, 0x229C8B48.toInt())

    for (gy in 0 until n) {
        val rowOff = gy * n
        for (gx in 0 until n) {
            val idx = rowOff + gx
            val t = terrain[idx].toInt()
            pixels[idx] = when (t) {
                1 -> {
                    val isShore = (gy > 0 && terrain[idx - n] != 1.toByte()) ||
                        (gy < n - 1 && terrain[idx + n] != 1.toByte())
                    if (isShore) waterEdge else waterDeep
                }
                2 -> bankColor
                3 -> rockColor
                else -> {
                    val hash = (gx * 73856093 xor gy * 19349663) and 0x7FFFFFFF
                    val alt = (hash % 17) <= 2
                    val bCode = if (idx < biomes.size) biomes[idx].toInt() else 0
                    when (bCode) {
                        1 -> if (alt) biome1Alt else biome1
                        2 -> if (alt) biome2Alt else biome2
                        3 -> if (alt) biome3Alt else biome3
                        else -> if (alt) grassAlt else grassBase
                    }
                }
            }
        }
    }
    return Bitmap.createBitmap(pixels, n, n, Bitmap.Config.ARGB_8888)
}

class CameraState(
    var worldX: Float = 125f,
    var worldY: Float = 125f,
    var zoom: Float = 26f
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
    activePower: DivinePower? = null,
    onCastPowerAt: (Float, Float) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val latestActivePower by rememberUpdatedState(activePower)
    val latestOnCastPowerAt by rememberUpdatedState(onCastPowerAt)
    val latestOnSelectSettler by rememberUpdatedState(onSelectSettler)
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
    val settlerTagTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#FFF8EC")
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val settlerTagBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#C60D1612")
            style = Paint.Style.FILL
        }
    }
    val settlerTagBorderPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#66FFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
        }
    }

    val isFloodEvent = engine.activeEvent?.type == WorldEventType.BANJIR_KILAT
    val terrainBitmap = remember(engine.terrain, engine.currentSeason, isFloodEvent) {
        buildTerrainBitmap(engine.gridSize, engine.terrain, engine.biomes, engine.currentSeason, isFloodEvent)
    }
    val terrainBmpPaint = remember {
        Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
        }
    }
    val terrainSrcRect = remember { Rect() }
    val terrainDstRect = remember { RectF() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    camera.zoom = (camera.zoom * zoomChange).coerceIn(3.5f, 140f)
                    val isPurePan = abs(zoomChange - 1f) < 0.015f
                    if (isPurePan && hypot(pan.x, pan.y) > 4f) {
                        onUserPan()
                    }
                    if (isPurePan || hypot(pan.x, pan.y) > 8f) {
                        camera.worldX = (camera.worldX - pan.x / camera.zoom).coerceIn(0f, engine.gridSize.toFloat())
                        camera.worldY = (camera.worldY - pan.y / camera.zoom).coerceIn(0f, engine.gridSize.toFloat())
                    }
                    onCameraChanged()
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { tapOffset ->
                    val wx = camera.worldX + (tapOffset.x - size.width / 2f) / camera.zoom
                    val wy = camera.worldY + (tapOffset.y - size.height / 2f) / camera.zoom
                    if (latestActivePower != null) {
                        latestOnCastPowerAt(
                            wx.coerceIn(3f, engine.gridSize - 4f),
                            wy.coerceIn(3f, engine.gridSize - 4f)
                        )
                    } else {
                        val hitRadius = max(0.85f, 30f / camera.zoom)
                        val hit = engine.settlers.minByOrNull { hypot(it.x - wx, it.y - wy) }
                            ?.takeIf { hypot(it.x - wx, it.y - wy) <= hitRadius }
                        latestOnSelectSettler(hit)
                    }
                }
            }
    ) {
        val tickRead = frameTick
        val z = camera.zoom
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        val nightNow = engine.isNight()

        val quakeJitterX = if (engine.activeEvent?.type == WorldEventType.GEMPA_BUMI) {
            sin(tickRead * 1.9).toFloat() * 5.5f
        } else 0f
        val quakeJitterY = if (engine.activeEvent?.type == WorldEventType.GEMPA_BUMI) {
            cos(tickRead * 2.3).toFloat() * 4.5f
        } else 0f

        fun toScreen(wx: Float, wy: Float): Offset =
            Offset(halfW + (wx - camera.worldX) * z + quakeJitterX, halfH + (wy - camera.worldY) * z + quakeJitterY)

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
        // 1. Peta muka bumi & bioma pra-lukis (1 blit GPU — lancar 60fps walau zoom jauh!)
        val bmpMinX = max(0, minGx)
        val bmpMaxX = min(n, maxGx + 1)
        val bmpMinY = max(0, minGy)
        val bmpMaxY = min(n, maxGy + 1)
        if (bmpMaxX > bmpMinX && bmpMaxY > bmpMinY) {
            val tl = toScreen(bmpMinX.toFloat(), bmpMinY.toFloat())
            val br = toScreen(bmpMaxX.toFloat(), bmpMaxY.toFloat())
            terrainSrcRect.set(bmpMinX, bmpMinY, bmpMaxX, bmpMaxY)
            terrainDstRect.set(tl.x, tl.y, br.x, br.y)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawBitmap(terrainBitmap, terrainSrcRect, terrainDstRect, terrainBmpPaint)
            }
        }

        // 1B. Denai tapak kaki & perincian halus permukaan (LOD ikut zoom)
        val detailStep = when {
            z < 12f -> 3
            z < 22f -> 2
            else -> 1
        }
        val showMicroDetails = z >= 22f
        val isFloodNow = engine.activeEvent?.type == WorldEventType.BANJIR_KILAT
        for (gy in minGy..maxGy step detailStep) {
            val rowOff = gy * n
            for (gx in minGx..maxGx step detailStep) {
                val idx = rowOff + gx
                val t = engine.terrain[idx].toInt()
                if (t == 0) {
                    val wear = engine.footpaths[idx].toInt()
                    if (wear > 2) {
                        val pos = toScreen(gx.toFloat(), gy.toFloat())
                        val alpha = (wear / 55f).coerceIn(0.14f, 0.72f)
                        val rPath = z * (if (detailStep > 1) 0.75f else 0.56f)
                        drawCircle(
                            color = Color(0xFF9C7E58).copy(alpha = alpha),
                            radius = rPath,
                            center = Offset(pos.x + z * 0.5f, pos.y + z * 0.5f)
                        )
                        if (wear > 18 && showMicroDetails) {
                            drawCircle(
                                color = Color(0xFF7D6241).copy(alpha = alpha * 0.5f),
                                radius = z * 0.28f,
                                center = Offset(pos.x + z * 0.5f, pos.y + z * 0.5f)
                            )
                        }
                    }
                    if (showMicroDetails) {
                        val hash = (gx * 73856093 xor gy * 19349663) and 0x7FFFFFFF
                        when (hash % 17) {
                            3 -> {
                                val pos = toScreen(gx.toFloat(), gy.toFloat())
                                val bx = pos.x + z * 0.45f
                                val by = pos.y + z * 0.65f
                                drawLine(Color(0x55294629), Offset(bx, by), Offset(bx - z * 0.1f, by - z * 0.24f), strokeWidth = max(1.2f, z * 0.06f), cap = StrokeCap.Round)
                                drawLine(Color(0x55294629), Offset(bx, by), Offset(bx + z * 0.12f, by - z * 0.22f), strokeWidth = max(1.2f, z * 0.06f), cap = StrokeCap.Round)
                            }
                            4 -> if (engine.currentSeason != Season.KEMARAU) {
                                val pos = toScreen(gx.toFloat(), gy.toFloat())
                                drawCircle(flowerCol, radius = max(1.4f, z * 0.07f), center = Offset(pos.x + z * 0.55f, pos.y + z * 0.45f))
                            }
                        }
                    }
                } else if (showMicroDetails) {
                    val hash = (gx * 73856093 xor gy * 19349663) and 0x7FFFFFFF
                    when (t) {
                        1 -> {
                            val isShore = (gy > 0 && engine.terrain[idx - n] != 1.toByte()) ||
                                (gy < n - 1 && engine.terrain[idx + n] != 1.toByte())
                            if (isShore && (hash % 3 == 0)) {
                                val pos = toScreen(gx.toFloat(), gy.toFloat())
                                val wave = sin((tickRead * 0.08 + gx * 0.6)).toFloat() * (z * 0.08f)
                                drawLine(
                                    color = Color(0x55D4F1FA),
                                    start = Offset(pos.x + z * 0.1f, pos.y + z * 0.18f + wave),
                                    end = Offset(pos.x + z * 0.85f, pos.y + z * 0.18f + wave),
                                    strokeWidth = max(1.2f, z * 0.06f),
                                    cap = StrokeCap.Round
                                )
                            } else if ((gx + gy * 3) % 6 == 0) {
                                val pos = toScreen(gx.toFloat(), gy.toFloat())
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
                            if (isFloodNow && (hash % 4 == 0)) {
                                val pos = toScreen(gx.toFloat(), gy.toFloat())
                                val surge = sin(tickRead * 0.14 + gx).toFloat() * z * 0.1f
                                drawLine(Color(0x66B3E5FC), Offset(pos.x + z * 0.12f, pos.y + z * 0.45f + surge), Offset(pos.x + z * 0.82f, pos.y + z * 0.45f + surge), strokeWidth = max(1.2f, z * 0.06f), cap = StrokeCap.Round)
                            } else if (hash % 7 == 0) {
                                val pos = toScreen(gx.toFloat(), gy.toFloat())
                                drawCircle(Color(0x337A6542), radius = z * 0.11f, center = Offset(pos.x + z * 0.35f, pos.y + z * 0.6f))
                            }
                        }
                        3 -> if (hash % 4 == 0) {
                            val pos = toScreen(gx.toFloat(), gy.toFloat())
                            drawCircle(Color(0x44B0BEC5), radius = z * 0.16f, center = Offset(pos.x + z * 0.45f, pos.y + z * 0.4f))
                        }
                    }
                }
            }
        }

        // 2. Sumber Alam Berlapis & Bergoyang Lembut (LOD Pantas bila zoom jauh)
        val windBoost = when {
            engine.activeEvent?.type == WorldEventType.RIBUT_TAUFAN -> 3.8f
            engine.currentWeather == WeatherType.BERANGIN -> 2.2f
            else -> 1.0f
        }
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
        val detailedResources = z >= 22f
        for (node in engine.resources) {
            if (node.amount <= 0) continue
            if (node.x < minGx - 2 || node.x > maxGx + 2 || node.y < minGy - 2 || node.y > maxGy + 2) continue
            val p = toScreen(node.x, node.y)
            if (!detailedResources) {
                when (node.type) {
                    ResourceType.POKOK_BALAK -> {
                        drawCircle(Color(0xFF5D4037), radius = max(1.4f, z * 0.16f), center = Offset(p.x, p.y + z * 0.14f))
                        drawCircle(canopyMid, radius = max(2.2f, z * 0.54f), center = Offset(p.x, p.y - z * 0.16f))
                    }
                    ResourceType.SEMAK_BUAH -> {
                        drawCircle(Color(0xFF2E5E36), radius = max(1.8f, z * 0.34f), center = p)
                        drawCircle(Color(0xFFFF4D5A), radius = max(1.3f, z * 0.11f), center = Offset(p.x - z * 0.08f, p.y - z * 0.06f))
                    }
                    ResourceType.BATU_TAJAM, ResourceType.BATU_BULAT -> {
                        val baseCol = if (node.type == ResourceType.BATU_TAJAM) Color(0xFF8D99A3) else Color(0xFF707A80)
                        drawCircle(baseCol, radius = max(1.6f, z * 0.28f), center = p)
                    }
                    ResourceType.TANAH_LIAT -> {
                        drawCircle(Color(0xFF9E5A3C), radius = max(1.6f, z * 0.28f), center = p)
                    }
                    ResourceType.HERBA -> {
                        drawCircle(Color(0xFF39A86B), radius = max(1.6f, z * 0.26f), center = p)
                    }
                    ResourceType.BIJIH_LOGAM -> {
                        drawCircle(Color(0xFF4E5B61), radius = max(1.8f, z * 0.32f), center = p)
                        drawCircle(Color(0xFFFFD166), radius = max(1.2f, z * 0.12f), center = p)
                    }
                    ResourceType.ROTAN, ResourceType.RANTING, ResourceType.RUMPUT_KERING -> {
                        if (z >= 14f) {
                            val col = when (node.type) {
                                ResourceType.ROTAN -> Color(0xFF8FA354)
                                ResourceType.RANTING -> Color(0xFF8D6E63)
                                else -> Color(0xFFD4B572)
                            }
                            drawCircle(col, radius = max(1.3f, z * 0.16f), center = p)
                        }
                    }
                }
                continue
            }
            val sway = sin((tickRead * 0.055 + node.id * 0.9)).toFloat() * (z * 0.085f * windBoost)
            when (node.type) {
                ResourceType.POKOK_BALAK -> {
                    drawOval(
                        color = Color(0x38000000),
                        topLeft = Offset(p.x - z * 0.52f, p.y + z * 0.06f),
                        size = Size(z * 1.15f, z * 0.58f)
                    )
                    drawLine(
                        color = Color(0xFF5D4037),
                        start = Offset(p.x, p.y + z * 0.22f),
                        end = Offset(p.x + sway * 0.35f, p.y - z * 0.16f),
                        strokeWidth = max(2.2f, z * 0.24f),
                        cap = StrokeCap.Round
                    )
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
                ResourceType.BIJIH_LOGAM -> {
                    drawOval(Color(0x3D000000), Offset(p.x - z * 0.34f, p.y + z * 0.04f), Size(z * 0.72f, z * 0.36f))
                    drawCircle(Color(0xFF4E5B61), radius = z * 0.32f, center = p)
                    drawCircle(Color(0xFFD98A3A), radius = max(1.8f, z * 0.12f), center = Offset(p.x - z * 0.10f, p.y - z * 0.08f))
                    drawCircle(Color(0xFFFFD166), radius = max(1.4f, z * 0.08f), center = Offset(p.x + z * 0.10f, p.y + z * 0.04f))
                    drawCircle(Color(0xFFE6A24C), radius = max(1.4f, z * 0.07f), center = Offset(p.x + z * 0.02f, p.y - z * 0.15f))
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

        // 2B. Tapak Misteri Purba & Sarang Pemangsa Hutan Liar
        for (site in engine.mysterySites) {
            if (site.x < minGx - 4 || site.x > maxGx + 4 || site.y < minGy - 4 || site.y > maxGy + 4) continue
            val p = toScreen(site.x, site.y)
            val pulse = 0.5f + 0.5f * sin(tickRead * 0.12 + site.id).toFloat()
            if (!site.discovered) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0x66CE93D8).copy(alpha = 0.25f + pulse * 0.25f), Color(0x00CE93D8)),
                        center = p,
                        radius = z * 2.2f
                    ),
                    radius = z * 2.2f,
                    center = p
                )
            }
            when (site.type) {
                MysterySiteType.GUA_PURBA -> {
                    drawOval(Color(0xFF455A64), Offset(p.x - z * 0.85f, p.y - z * 0.65f), Size(z * 1.7f, z * 1.25f))
                    drawOval(Color(0xFF12181C), Offset(p.x - z * 0.42f, p.y - z * 0.15f), Size(z * 0.84f, z * 0.68f))
                    drawCircle(Color(0xFFFFD166).copy(alpha = 0.5f + pulse * 0.4f), radius = max(1.6f, z * 0.10f), center = Offset(p.x, p.y - z * 0.35f))
                }
                MysterySiteType.MATA_AIR_PANAS -> {
                    drawOval(Color(0xFF78909C), Offset(p.x - z * 0.88f, p.y - z * 0.55f), Size(z * 1.76f, z * 1.1f))
                    drawOval(Color(0xFF26C6DA), Offset(p.x - z * 0.68f, p.y - z * 0.38f), Size(z * 1.36f, z * 0.76f))
                    drawCircle(Color(0xAAFFFFFF), radius = max(1.6f, z * (0.14f + pulse * 0.08f)), center = Offset(p.x - z * 0.15f, p.y - z * 0.12f))
                }
                MysterySiteType.BATU_MONOLIT -> {
                    drawOval(Color(0x44000000), Offset(p.x - z * 0.55f, p.y + z * 0.18f), Size(z * 1.1f, z * 0.42f))
                    val mono = Path().apply {
                        moveTo(p.x, p.y - z * 1.25f)
                        lineTo(p.x - z * 0.36f, p.y + z * 0.32f)
                        lineTo(p.x + z * 0.36f, p.y + z * 0.32f)
                        close()
                    }
                    drawPath(mono, Color(0xFF546E7A))
                    drawLine(Color(0xFF80DEEA).copy(alpha = 0.6f + pulse * 0.4f), Offset(p.x, p.y - z * 0.85f), Offset(p.x, p.y - z * 0.05f), strokeWidth = max(1.8f, z * 0.08f), cap = StrokeCap.Round)
                }
                MysterySiteType.LOMBONG_LAMA -> {
                    drawOval(Color(0xFF5D4037), Offset(p.x - z * 0.8f, p.y - z * 0.5f), Size(z * 1.6f, z * 1.0f))
                    drawRect(Color(0xFF1B1410), topLeft = Offset(p.x - z * 0.38f, p.y - z * 0.32f), size = Size(z * 0.76f, z * 0.66f))
                    drawLine(Color(0xFF8D6E63), Offset(p.x - z * 0.44f, p.y - z * 0.36f), Offset(p.x + z * 0.44f, p.y - z * 0.36f), strokeWidth = max(2f, z * 0.12f))
                    drawCircle(Color(0xFFFFB74D), radius = max(1.8f, z * 0.11f), center = Offset(p.x + z * 0.52f, p.y + z * 0.18f))
                }
            }
        }

        for (den in engine.predatorDens) {
            if (den.x < minGx - 3 || den.x > maxGx + 3 || den.y < minGy - 3 || den.y > maxGy + 3) continue
            val p = toScreen(den.x, den.y)
            drawOval(Color(0xFF3E2723), Offset(p.x - z * 0.72f, p.y - z * 0.48f), Size(z * 1.44f, z * 0.96f))
            drawOval(Color(0xFF140D0B), Offset(p.x - z * 0.36f, p.y - z * 0.18f), Size(z * 0.72f, z * 0.52f))
            val eyeCol = if (nightNow) Color(0xFFFF5252) else Color(0xAAFFAB40)
            drawCircle(eyeCol, radius = max(1.4f, z * 0.07f), center = Offset(p.x - z * 0.12f, p.y + z * 0.02f))
            drawCircle(eyeCol, radius = max(1.4f, z * 0.07f), center = Offset(p.x + z * 0.12f, p.y + z * 0.02f))
        }

        // 3. Struktur & Binaan Kampung Lebih Terperinci
        val fencePosts = engine.structures.filter { it.type == StructureType.PAGAR_KAYU && it.x >= minGx - 4 && it.x <= maxGx + 4 && it.y >= minGy - 4 && it.y <= maxGy + 4 }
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
                    // Lukis palang penyambung pagar ke tiang bersebelahan membentuk kubu bersambung kemas
                    var connected = false
                    for (nb in fencePosts) {
                        if (nb.id > st.id && abs(nb.x - st.x) < 2.6f && abs(nb.y - st.y) < 2.6f) {
                            val fdx = nb.x - st.x
                            val fdy = nb.y - st.y
                            if (fdx * fdx + fdy * fdy <= 6.0025f) {
                                val np = toScreen(nb.x, nb.y)
                                drawLine(Color(0xFF6D4C41), Offset(p.x, p.y - z * 0.12f), Offset(np.x, np.y - z * 0.12f), strokeWidth = max(1.8f, z * 0.13f), cap = StrokeCap.Round)
                                drawLine(Color(0xFF8D6E63), Offset(p.x, p.y + z * 0.08f), Offset(np.x, np.y + z * 0.08f), strokeWidth = max(1.6f, z * 0.11f), cap = StrokeCap.Round)
                                connected = true
                            }
                        }
                    }
                    if (!connected) {
                        drawLine(Color(0xFF795548), Offset(p.x - z * 0.5f, p.y), Offset(p.x + z * 0.5f, p.y), strokeWidth = max(2f, z * 0.14f), cap = StrokeCap.Round)
                    }
                    // Tiang pancang kayu berkepala tajam
                    drawOval(Color(0x36000000), Offset(p.x - z * 0.20f, p.y + z * 0.06f), Size(z * 0.40f, z * 0.18f))
                    drawLine(Color(0xFF4E342E), Offset(p.x, p.y + z * 0.14f), Offset(p.x, p.y - z * 0.34f), strokeWidth = max(2.4f, z * 0.18f), cap = StrokeCap.Round)
                    drawCircle(Color(0xFFBCAAA4), radius = max(1.2f, z * 0.075f), center = Offset(p.x - z * 0.02f, p.y - z * 0.32f))
                }
                StructureType.SEMAIAN_POKOK -> {
                    // Tumbuh berperingkat: Tunas kecil (0-33%) -> Anak pokok (34-69%) -> Pokok muda (70-99%)
                    val prog = (st.cropProgress / 100f).coerceIn(0f, 1f)
                    val saplingSway = sin((tickRead * 0.06 + st.id * 0.9)).toFloat() * (z * (0.03f + prog * 0.04f))
                    // Busut tanah semaian
                    drawOval(Color(0xFF5D4037), Offset(p.x - z * 0.26f, p.y + z * 0.05f), Size(z * 0.52f, z * 0.22f))
                    when {
                        prog < 0.34f -> {
                            // Peringkat 1: Tunas kecil dengan 2 helai daun muda
                            val stemH = z * (0.14f + prog * 0.25f)
                            drawLine(
                                Color(0xFF66BB6A),
                                Offset(p.x, p.y + z * 0.12f),
                                Offset(p.x + saplingSway, p.y + z * 0.12f - stemH),
                                strokeWidth = max(1.6f, z * 0.07f),
                                cap = StrokeCap.Round
                            )
                            drawCircle(Color(0xFF81C784), radius = max(1.8f, z * 0.10f), center = Offset(p.x - z * 0.08f + saplingSway, p.y + z * 0.12f - stemH))
                            drawCircle(Color(0xFFA5D6A7), radius = max(1.6f, z * 0.09f), center = Offset(p.x + z * 0.08f + saplingSway, p.y + z * 0.14f - stemH))
                        }
                        prog < 0.70f -> {
                            // Peringkat 2: Anak pokok berbatang halus & rimbunan kecil
                            val t = (prog - 0.34f) / 0.36f
                            val stemH = z * (0.24f + t * 0.14f)
                            val crownR = z * (0.18f + t * 0.11f)
                            drawLine(
                                Color(0xFF6D4C41),
                                Offset(p.x, p.y + z * 0.14f),
                                Offset(p.x + saplingSway * 0.5f, p.y + z * 0.14f - stemH),
                                strokeWidth = max(2f, z * (0.09f + t * 0.05f)),
                                cap = StrokeCap.Round
                            )
                            drawCircle(Color(0xFF2E7D32), radius = crownR, center = Offset(p.x + saplingSway, p.y + z * 0.08f - stemH))
                            drawCircle(Color(0xFF66BB6A), radius = crownR * 0.65f, center = Offset(p.x + saplingSway - crownR * 0.25f, p.y + z * 0.04f - stemH))
                        }
                        else -> {
                            // Peringkat 3: Pokok muda hampir matang (2 lapis daun)
                            val t = (prog - 0.70f) / 0.30f
                            val stemH = z * (0.36f + t * 0.10f)
                            val crownR = z * (0.30f + t * 0.14f)
                            drawOval(Color(0x2C000000), Offset(p.x - crownR, p.y + z * 0.06f), Size(crownR * 2f, crownR * 0.9f))
                            drawLine(
                                Color(0xFF5D4037),
                                Offset(p.x, p.y + z * 0.18f),
                                Offset(p.x + saplingSway * 0.4f, p.y + z * 0.18f - stemH),
                                strokeWidth = max(2.2f, z * (0.14f + t * 0.06f)),
                                cap = StrokeCap.Round
                            )
                            drawCircle(Color(0xFF255930), radius = crownR, center = Offset(p.x + saplingSway, p.y + z * 0.10f - stemH))
                            drawCircle(Color(0xFF43A047), radius = crownR * 0.72f, center = Offset(p.x + saplingSway - crownR * 0.2f, p.y + z * 0.02f - stemH))
                        }
                    }
                }
                StructureType.JAMBATAN_KAYU -> {
                    // Segmen jambatan merentas sungai secara menegak (Utara <-> Selatan)
                    val isComplete = st.id in engine.completedBridgeSegmentIds
                    val deckCol = if (isComplete) Color(0xFF8B634B) else Color(0xCC5E4638)
                    val railCol = if (isComplete) Color(0xFFD7CCC8) else Color(0xAAFFB74D)
                    drawRect(Color(0x40000000), topLeft = Offset(p.x - z * 0.62f, p.y - z * 0.84f), size = Size(z * 1.32f, z * 1.78f))
                    drawRect(deckCol, topLeft = Offset(p.x - z * 0.58f, p.y - z * 0.88f), size = Size(z * 1.16f, z * 1.76f))
                    for (py in listOf(-0.62f, -0.22f, 0.22f, 0.62f)) {
                        drawLine(Color(0xFF4E342E), Offset(p.x - z * 0.58f, p.y + z * py), Offset(p.x + z * 0.58f, p.y + z * py), strokeWidth = max(1.4f, z * 0.08f))
                    }
                    // Susur kayu kiri & kanan
                    drawLine(railCol, Offset(p.x - z * 0.58f, p.y - z * 0.88f), Offset(p.x - z * 0.58f, p.y + z * 0.88f), strokeWidth = max(2f, z * 0.10f))
                    drawLine(railCol, Offset(p.x + z * 0.58f, p.y - z * 0.88f), Offset(p.x + z * 0.58f, p.y + z * 0.88f), strokeWidth = max(2f, z * 0.10f))
                    if (!isComplete) {
                        // Tanda pembinaan dalam proses (belum bersambung penuh ke tebing seberang)
                        drawCircle(Color(0xDDFFB74D), radius = max(1.8f, z * 0.10f), center = p)
                    }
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
                StructureType.RUMAH_BATU -> {
                    // Rumah Batu Era Pekan: Dinding batu kukuh, genting terakota, cerobong & tingkap berlampu
                    drawOval(Color(0x44000000), Offset(p.x - z * 0.92f, p.y + z * 0.30f), Size(z * 1.90f, z * 0.62f))
                    // Dinding batu kelabu-krim
                    drawRoundRect(
                        color = Color(0xFFB0A89E),
                        topLeft = Offset(p.x - z * 0.78f, p.y - z * 0.42f),
                        size = Size(z * 1.56f, z * 1.06f),
                        cornerRadius = CornerRadius(z * 0.08f, z * 0.08f)
                    )
                    drawRoundRect(
                        color = Color(0xFF6D655E),
                        topLeft = Offset(p.x - z * 0.78f, p.y - z * 0.42f),
                        size = Size(z * 1.56f, z * 1.06f),
                        cornerRadius = CornerRadius(z * 0.08f, z * 0.08f),
                        style = Stroke(width = max(1.3f, z * 0.055f))
                    )
                    // Cerobong batu di kanan atas
                    drawRect(Color(0xFF7D746B), topLeft = Offset(p.x + z * 0.34f, p.y - z * 0.94f), size = Size(z * 0.24f, z * 0.42f))
                    // Bumbung genting merah-terakota
                    val roof = Path().apply {
                        moveTo(p.x, p.y - z * 1.02f)
                        lineTo(p.x - z * 0.92f, p.y - z * 0.30f)
                        lineTo(p.x + z * 0.92f, p.y - z * 0.30f)
                        close()
                    }
                    drawPath(roof, Color(0xFFC15338))
                    drawPath(roof, Color(0xFF752F1E), style = Stroke(width = max(1.5f, z * 0.07f)))
                    // Pintu kayu gerbang + 2 tingkap kaca bercahaya malam
                    drawRoundRect(Color(0xFF4E342E), Offset(p.x - z * 0.18f, p.y + z * 0.12f), Size(z * 0.36f, z * 0.52f), CornerRadius(z * 0.12f, z * 0.12f))
                    val winCol = if (nightNow) Color(0xFFFFD54F) else Color(0xFF546E7A)
                    drawRect(winCol, topLeft = Offset(p.x - z * 0.58f, p.y - z * 0.10f), size = Size(z * 0.26f, z * 0.26f))
                    drawRect(winCol, topLeft = Offset(p.x + z * 0.32f, p.y - z * 0.10f), size = Size(z * 0.26f, z * 0.26f))
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x66FFD54F), Color(0x00FFD54F)), center = Offset(p.x, p.y + z * 0.05f), radius = z * 2.1f),
                            radius = z * 2.1f,
                            center = Offset(p.x, p.y + z * 0.05f)
                        )
                    }
                }
                StructureType.RUMAH_AGAM -> {
                    // Rumah Bangsawan 2 Tingkat: Laman batu, tiang marmar, balkoni kayu ukir & bumbung bertingkat hiasan emas
                    drawOval(Color(0x4C000000), Offset(p.x - z * 1.18f, p.y + z * 0.32f), Size(z * 2.40f, z * 0.72f))
                    // Laman batu cerah
                    drawRoundRect(Color(0xFFA8A095), Offset(p.x - z * 1.06f, p.y + z * 0.10f), Size(z * 2.12f, z * 0.66f), CornerRadius(z * 0.12f, z * 0.12f))
                    // Tingkat bawah (dinding batu putih-krim elegan)
                    drawRoundRect(Color(0xFFE7DFD3), Offset(p.x - z * 0.94f, p.y - z * 0.24f), Size(z * 1.88f, z * 0.88f), CornerRadius(z * 0.08f, z * 0.08f))
                    drawRoundRect(Color(0xFF7D7265), Offset(p.x - z * 0.94f, p.y - z * 0.24f), Size(z * 1.88f, z * 0.88f), CornerRadius(z * 0.08f, z * 0.08f), style = Stroke(width = max(1.3f, z * 0.05f)))
                    // Tingkat atas (balkoni kayu jati gelap berukir)
                    drawRoundRect(Color(0xFF6D442B), Offset(p.x - z * 0.76f, p.y - z * 0.78f), Size(z * 1.52f, z * 0.58f), CornerRadius(z * 0.06f, z * 0.06f))
                    // Susur balkoni emas
                    drawLine(Color(0xFFFFD166), Offset(p.x - z * 0.80f, p.y - z * 0.22f), Offset(p.x + z * 0.80f, p.y - z * 0.22f), strokeWidth = max(1.6f, z * 0.065f))
                    // Bumbung bawah biru-zamrud diraja + hiasan emas
                    val mRoofLow = Path().apply {
                        moveTo(p.x - z * 1.08f, p.y - z * 0.18f)
                        lineTo(p.x - z * 0.78f, p.y - z * 0.50f)
                        lineTo(p.x + z * 0.78f, p.y - z * 0.50f)
                        lineTo(p.x + z * 1.08f, p.y - z * 0.18f)
                        close()
                    }
                    drawPath(mRoofLow, Color(0xFF1F5466))
                    drawPath(mRoofLow, Color(0xFFD4AF37), style = Stroke(width = max(1.3f, z * 0.055f)))
                    // Bumbung puncak bertingkat dengan kemuncak emas
                    val mRoofTop = Path().apply {
                        moveTo(p.x, p.y - z * 1.32f)
                        lineTo(p.x - z * 0.88f, p.y - z * 0.70f)
                        lineTo(p.x + z * 0.88f, p.y - z * 0.70f)
                        close()
                    }
                    drawPath(mRoofTop, Color(0xFF28697E))
                    drawPath(mRoofTop, Color(0xFFFFD700), style = Stroke(width = max(1.6f, z * 0.07f)))
                    drawCircle(Color(0xFFFFD700), radius = max(2f, z * 0.11f), center = Offset(p.x, p.y - z * 1.34f))
                    // Pintu gerbang besar & 4 tingkap bercahaya hangat
                    drawRoundRect(Color(0xFF3E2216), Offset(p.x - z * 0.22f, p.y + z * 0.12f), Size(z * 0.44f, z * 0.52f), CornerRadius(z * 0.14f, z * 0.14f))
                    val richWin = if (nightNow) Color(0xFFFFE082) else Color(0xFF5D7B8A)
                    drawRect(richWin, topLeft = Offset(p.x - z * 0.72f, p.y + z * 0.04f), size = Size(z * 0.28f, z * 0.28f))
                    drawRect(richWin, topLeft = Offset(p.x + z * 0.44f, p.y + z * 0.04f), size = Size(z * 0.28f, z * 0.28f))
                    drawRect(richWin, topLeft = Offset(p.x - z * 0.48f, p.y - z * 0.62f), size = Size(z * 0.26f, z * 0.24f))
                    drawRect(richWin, topLeft = Offset(p.x + z * 0.22f, p.y - z * 0.62f), size = Size(z * 0.26f, z * 0.24f))
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x70FFE082), Color(0x00FFE082)), center = p, radius = z * 3.1f),
                            radius = z * 3.1f,
                            center = p
                        )
                    }
                }
                StructureType.JELAPANG -> {
                    // Jelapang Besar Nusantara bertiang batu & bumbung melengkung tinggi
                    drawOval(Color(0x40000000), Offset(p.x - z * 0.84f, p.y + z * 0.30f), Size(z * 1.74f, z * 0.52f))
                    // Tiang batu penyokong
                    for (px in listOf(-0.56f, 0f, 0.56f)) {
                        drawRect(Color(0xFF78828A), topLeft = Offset(p.x + z * px - z * 0.08f, p.y + z * 0.18f), size = Size(z * 0.16f, z * 0.36f))
                    }
                    // Badan lumbung kayu gelap
                    drawRoundRect(Color(0xFF8C5E3C), Offset(p.x - z * 0.68f, p.y - z * 0.34f), Size(z * 1.36f, z * 0.64f), CornerRadius(z * 0.08f, z * 0.08f))
                    // Bumbung tajam melengkung
                    val gRoof = Path().apply {
                        moveTo(p.x, p.y - z * 1.05f)
                        lineTo(p.x - z * 0.88f, p.y - z * 0.22f)
                        lineTo(p.x + z * 0.88f, p.y - z * 0.22f)
                        close()
                    }
                    drawPath(gRoof, Color(0xFF4E3629))
                    drawPath(gRoof, Color(0xFFD4A359), style = Stroke(width = max(1.4f, z * 0.06f)))
                    // Penunjuk stok makanan emas
                    if (st.storedFood > 0) {
                        val bundles = min(4, (st.storedFood + 1) / 2)
                        for (b in 0 until bundles) {
                            val bx = p.x + (b - (bundles - 1) / 2f) * z * 0.24f
                            drawCircle(Color(0xFFFFCA3A), radius = max(1.8f, z * 0.10f), center = Offset(bx, p.y + z * 0.02f))
                        }
                    }
                }
                StructureType.RUMAH_UBAT -> {
                    // Rumah Tabib: Dinding cerah bersih, bumbung hijau zamrud & simbol palang herba
                    drawOval(Color(0x3D000000), Offset(p.x - z * 0.82f, p.y + z * 0.26f), Size(z * 1.68f, z * 0.56f))
                    drawRoundRect(Color(0xFFE6E0D4), Offset(p.x - z * 0.68f, p.y - z * 0.36f), Size(z * 1.36f, z * 0.94f), CornerRadius(z * 0.10f, z * 0.10f))
                    val cRoof = Path().apply {
                        moveTo(p.x, p.y - z * 0.92f)
                        lineTo(p.x - z * 0.82f, p.y - z * 0.26f)
                        lineTo(p.x + z * 0.82f, p.y - z * 0.26f)
                        close()
                    }
                    drawPath(cRoof, Color(0xFF2B7A58))
                    drawPath(cRoof, Color(0xFF1A4F38), style = Stroke(width = max(1.4f, z * 0.06f)))
                    // Palang hijau herba jelas pada bumbung
                    drawLine(Color(0xFFA7FFEB), Offset(p.x, p.y - z * 0.68f), Offset(p.x, p.y - z * 0.38f), strokeWidth = max(2f, z * 0.11f), cap = StrokeCap.Round)
                    drawLine(Color(0xFFA7FFEB), Offset(p.x - z * 0.15f, p.y - z * 0.53f), Offset(p.x + z * 0.15f, p.y - z * 0.53f), strokeWidth = max(2f, z * 0.11f), cap = StrokeCap.Round)
                    // Pintu & pasu herba kecil
                    drawRect(Color(0xFF5D4037), topLeft = Offset(p.x - z * 0.15f, p.y + z * 0.14f), size = Size(z * 0.30f, z * 0.44f))
                    drawCircle(Color(0xFF00E676), radius = max(1.8f, z * 0.11f), center = Offset(p.x - z * 0.42f, p.y + z * 0.42f))
                    drawCircle(Color(0xFF00E676), radius = max(1.8f, z * 0.11f), center = Offset(p.x + z * 0.42f, p.y + z * 0.42f))
                }
                StructureType.PASAR_BARTER -> {
                    // Pasar Pekan: Kanopi berjalur merah-krim-emas, meja dagangan & tanglung malam
                    drawOval(Color(0x38000000), Offset(p.x - z * 0.96f, p.y + z * 0.26f), Size(z * 1.96f, z * 0.56f))
                    // Meja kayu dagangan
                    drawRoundRect(Color(0xFF795548), Offset(p.x - z * 0.82f, p.y + z * 0.06f), Size(z * 1.64f, z * 0.42f), CornerRadius(z * 0.06f, z * 0.06f))
                    // Barang dagangan berwarna-warni di atas meja
                    drawCircle(Color(0xFFFF7043), radius = z * 0.11f, center = Offset(p.x - z * 0.46f, p.y + z * 0.24f))
                    drawCircle(Color(0xFF4FC3F7), radius = z * 0.11f, center = Offset(p.x, p.y + z * 0.24f))
                    drawCircle(Color(0xFFFFCA3A), radius = z * 0.11f, center = Offset(p.x + z * 0.46f, p.y + z * 0.24f))
                    // Kanopi berjalur
                    val stripeW = (z * 1.80f) / 5f
                    for (k in 0 until 5) {
                        val scol = if (k % 2 == 0) Color(0xFFD6453A) else Color(0xFFFFF3D6)
                        drawRect(scol, topLeft = Offset(p.x - z * 0.90f + k * stripeW, p.y - z * 0.58f), size = Size(stripeW + 0.5f, z * 0.62f))
                    }
                    drawRect(Color(0xFFFFD166), topLeft = Offset(p.x - z * 0.90f, p.y - z * 0.58f), size = Size(z * 1.80f, z * 0.62f), style = Stroke(width = max(1.4f, z * 0.06f)))
                    // Tanglung bercahaya pada waktu malam
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x77FFB74D), Color(0x00FFB74D)), center = p, radius = z * 2.5f),
                            radius = z * 2.5f,
                            center = p
                        )
                        drawCircle(Color(0xFFFFE082), radius = max(2f, z * 0.09f), center = Offset(p.x - z * 0.72f, p.y + z * 0.04f))
                        drawCircle(Color(0xFFFFE082), radius = max(2f, z * 0.09f), center = Offset(p.x + z * 0.72f, p.y + z * 0.04f))
                    }
                }
                StructureType.MENARA_KAWAL -> {
                    // Menara Kawalan Era Persekutuan: Tapak batu, menara tinggi, obor suar & panji kampung
                    drawOval(Color(0x48000000), Offset(p.x - z * 0.68f, p.y + z * 0.24f), Size(z * 1.44f, z * 0.48f))
                    // Tapak batu & tiang menara
                    drawRoundRect(Color(0xFF7D858B), Offset(p.x - z * 0.48f, p.y - z * 0.05f), Size(z * 0.96f, z * 0.56f), CornerRadius(z * 0.08f, z * 0.08f))
                    drawRect(Color(0xFF6D4C41), topLeft = Offset(p.x - z * 0.34f, p.y - z * 0.95f), size = Size(z * 0.68f, z * 0.95f))
                    // Pelantar tinjau atas
                    drawRoundRect(Color(0xFF4E342E), Offset(p.x - z * 0.54f, p.y - z * 1.15f), Size(z * 1.08f, z * 0.30f), CornerRadius(z * 0.06f, z * 0.06f))
                    // Panji warna kampung
                    val flagCol = villageAccentColor(st.villageId)
                    val flag = Path().apply {
                        moveTo(p.x - z * 0.42f, p.y - z * 1.15f)
                        lineTo(p.x - z * 0.42f, p.y - z * 1.52f)
                        lineTo(p.x - z * 0.05f, p.y - z * 1.36f)
                        lineTo(p.x - z * 0.42f, p.y - z * 1.22f)
                        close()
                    }
                    drawPath(flag, flagCol)
                    // Obor suar di puncak (cahaya jauh pada waktu malam)
                    val beaconCenter = Offset(p.x + z * 0.24f, p.y - z * 1.28f)
                    val flicker = 1f + sin(tickRead * 0.35 + st.id).toFloat() * 0.14f
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x88FF9800), Color(0x00FF9800)), center = beaconCenter, radius = z * 4.2f * flicker),
                            radius = z * 4.2f * flicker,
                            center = beaconCenter
                        )
                    }
                    drawCircle(Color(0xFFFF6D00), radius = max(2.2f, z * 0.16f * flicker), center = beaconCenter)
                    drawCircle(Color(0xFFFFF59D), radius = max(1.2f, z * 0.08f * flicker), center = beaconCenter)
                }
                StructureType.BALAI_AGUNG -> {
                    // Balai Persekutuan: Mercu tanda megah bumbung bertingkat Nusantara & obor berkembar
                    drawOval(Color(0x4C000000), Offset(p.x - z * 1.42f, p.y + z * 0.36f), Size(z * 2.90f, z * 0.76f))
                    // Lantai teras batu
                    drawRoundRect(Color(0xFF8C9499), Offset(p.x - z * 1.30f, p.y - z * 0.16f), Size(z * 2.60f, z * 0.96f), CornerRadius(z * 0.12f, z * 0.12f))
                    // Dinding dewan kayu berukir
                    drawRoundRect(Color(0xFF6B3F26), Offset(p.x - z * 1.12f, p.y - z * 0.56f), Size(z * 2.24f, z * 1.18f), CornerRadius(z * 0.10f, z * 0.10f))
                    // Bumbung tingkat bawah
                    val lowerRoof = Path().apply {
                        moveTo(p.x - z * 1.36f, p.y - z * 0.36f)
                        lineTo(p.x - z * 0.96f, p.y - z * 0.96f)
                        lineTo(p.x + z * 0.96f, p.y - z * 0.96f)
                        lineTo(p.x + z * 1.36f, p.y - z * 0.36f)
                        close()
                    }
                    drawPath(lowerRoof, Color(0xFF9E3623))
                    drawPath(lowerRoof, Color(0xFFFFD166), style = Stroke(width = max(1.5f, z * 0.06f)))
                    // Bumbung tingkat atas (mahkota emas Nusantara)
                    val upperRoof = Path().apply {
                        moveTo(p.x, p.y - z * 1.48f)
                        lineTo(p.x - z * 0.86f, p.y - z * 0.84f)
                        lineTo(p.x + z * 0.86f, p.y - z * 0.84f)
                        close()
                    }
                    drawPath(upperRoof, Color(0xFFB8432A))
                    drawPath(upperRoof, Color(0xFFFFD700), style = Stroke(width = max(1.8f, z * 0.075f)))
                    // Puncak kubah emas
                    drawCircle(Color(0xFFFFD700), radius = max(2.2f, z * 0.13f), center = Offset(p.x, p.y - z * 1.50f))
                    // Gerbang pintu utama + 2 tingkap emas
                    drawRoundRect(Color(0xFF2E1A12), Offset(p.x - z * 0.26f, p.y + z * 0.08f), Size(z * 0.52f, z * 0.58f), CornerRadius(z * 0.16f, z * 0.16f))
                    val hallWin = if (nightNow) Color(0xFFFFE082) else Color(0xFFD7A86E)
                    drawRect(hallWin, topLeft = Offset(p.x - z * 0.84f, p.y - z * 0.12f), size = Size(z * 0.32f, z * 0.28f))
                    drawRect(hallWin, topLeft = Offset(p.x + z * 0.52f, p.y - z * 0.12f), size = Size(z * 0.32f, z * 0.28f))
                    // Obor berkembar di kiri kanan tangga
                    for (side in listOf(-0.98f, 0.98f)) {
                        val tx = p.x + z * side
                        val ty = p.y + z * 0.42f
                        drawCircle(Color(0xFFFF9800), radius = max(2f, z * 0.12f), center = Offset(tx, ty))
                        drawCircle(Color(0xFFFFF59D), radius = max(1.2f, z * 0.06f), center = Offset(tx, ty))
                    }
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x77FFD166), Color(0x00FFD166)), center = p, radius = z * 4.4f),
                            radius = z * 4.4f,
                            center = p
                        )
                    }
                }
                StructureType.JETI_KAYU -> {
                    drawRect(Color(0x38000000), topLeft = Offset(p.x - z * 0.72f, p.y - z * 0.42f), size = Size(z * 1.48f, z * 0.92f))
                    drawRect(Color(0xFF8D6E63), topLeft = Offset(p.x - z * 0.68f, p.y - z * 0.44f), size = Size(z * 1.36f, z * 0.88f))
                    for (px in listOf(-0.42f, 0f, 0.42f)) {
                        drawLine(Color(0xFF4E342E), Offset(p.x + z * px, p.y - z * 0.44f), Offset(p.x + z * px, p.y + z * 0.44f), strokeWidth = max(1.3f, z * 0.07f))
                    }
                    drawCircle(Color(0xFFD7CCC8), radius = max(1.8f, z * 0.11f), center = Offset(p.x - z * 0.56f, p.y - z * 0.34f))
                    drawCircle(Color(0xFFD7CCC8), radius = max(1.8f, z * 0.11f), center = Offset(p.x + z * 0.56f, p.y - z * 0.34f))
                    drawOval(Color(0xFFA1887F), Offset(p.x - z * 0.40f, p.y + z * 0.32f), Size(z * 0.80f, z * 0.28f))
                }
                StructureType.PONDOK_SINGGAH -> {
                    drawOval(Color(0x36000000), Offset(p.x - z * 0.68f, p.y + z * 0.16f), Size(z * 1.36f, z * 0.48f))
                    drawRoundRect(Color(0xFF795548), Offset(p.x - z * 0.55f, p.y - z * 0.25f), Size(z * 1.10f, z * 0.66f), CornerRadius(z * 0.08f, z * 0.08f))
                    val wRoof = Path().apply {
                        moveTo(p.x, p.y - z * 0.78f)
                        lineTo(p.x - z * 0.72f, p.y - z * 0.18f)
                        lineTo(p.x + z * 0.72f, p.y - z * 0.18f)
                        close()
                    }
                    drawPath(wRoof, Color(0xFF2E7D32))
                    drawPath(wRoof, Color(0xFFFFD166), style = Stroke(width = max(1.3f, z * 0.06f)))
                    val lampPos = Offset(p.x + z * 0.46f, p.y + z * 0.06f)
                    drawCircle(Color(0xFFFFD54F), radius = max(1.8f, z * 0.10f), center = lampPos)
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x66FFD54F), Color(0x00FFD54F)), center = lampPos, radius = z * 2.2f),
                            radius = z * 2.2f,
                            center = lampPos
                        )
                    }
                }
                StructureType.RELAU_GANGSA -> {
                    drawOval(Color(0x40000000), Offset(p.x - z * 0.78f, p.y + z * 0.16f), Size(z * 1.56f, z * 0.56f))
                    drawCircle(Color(0xFF5D666A), radius = z * 0.62f, center = Offset(p.x, p.y - z * 0.06f))
                    drawCircle(Color(0xFF3E4548), radius = z * 0.36f, center = Offset(p.x, p.y - z * 0.16f))
                    drawCircle(Color(0xFFFF6D00), radius = z * (0.22f + 0.04f * sin(tickRead * 0.3 + st.id).toFloat()), center = Offset(p.x, p.y + z * 0.08f))
                    drawCircle(Color(0xFFFFE082), radius = z * 0.11f, center = Offset(p.x, p.y + z * 0.08f))
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x66FF6D00), Color(0x00FF6D00)), center = p, radius = z * 2.5f),
                            radius = z * 2.5f,
                            center = p
                        )
                    }
                }
                StructureType.ISTANA_DIRAJA -> {
                    drawOval(Color(0x46000000), Offset(p.x - z * 1.25f, p.y + z * 0.25f), Size(z * 2.50f, z * 0.85f))
                    drawRoundRect(Color(0xFFECEFF1), Offset(p.x - z * 1.05f, p.y - z * 0.36f), Size(z * 2.10f, z * 0.88f), CornerRadius(z * 0.10f, z * 0.10f))
                    drawRoundRect(Color(0xFFD7CCC8), Offset(p.x - z * 1.05f, p.y - z * 0.36f), Size(z * 2.10f, z * 0.88f), CornerRadius(z * 0.10f, z * 0.10f), style = Stroke(width = max(1.4f, z * 0.06f)))
                    drawCircle(Color(0xFFFFC107), radius = z * 0.56f, center = Offset(p.x, p.y - z * 0.52f))
                    drawCircle(Color(0xFFFFE082), radius = z * 0.32f, center = Offset(p.x - z * 0.10f, p.y - z * 0.62f))
                    drawCircle(Color(0xFFFFB300), radius = z * 0.28f, center = Offset(p.x - z * 0.84f, p.y - z * 0.42f))
                    drawCircle(Color(0xFFFFB300), radius = z * 0.28f, center = Offset(p.x + z * 0.84f, p.y - z * 0.42f))
                    drawRoundRect(Color(0xFF5D4037), Offset(p.x - z * 0.24f, p.y + z * 0.02f), Size(z * 0.48f, z * 0.50f), CornerRadius(z * 0.12f, z * 0.12f))
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x77FFD166), Color(0x00FFD166)), center = p, radius = z * 4.8f),
                            radius = z * 4.8f,
                            center = p
                        )
                    }
                }
                StructureType.KOTA_KUBU -> {
                    drawOval(Color(0x42000000), Offset(p.x - z * 0.95f, p.y + z * 0.20f), Size(z * 1.90f, z * 0.68f))
                    drawRect(Color(0xFF607D8B), topLeft = Offset(p.x - z * 0.82f, p.y - z * 0.54f), size = Size(z * 1.64f, z * 1.04f))
                    drawRect(Color(0xFF37474F), topLeft = Offset(p.x - z * 0.82f, p.y - z * 0.54f), size = Size(z * 1.64f, z * 1.04f), style = Stroke(width = max(1.5f, z * 0.07f)))
                    for (mx in listOf(-0.74f, -0.26f, 0.22f, 0.58f)) {
                        drawRect(Color(0xFF78909C), topLeft = Offset(p.x + z * mx, p.y - z * 0.72f), size = Size(z * 0.24f, z * 0.22f))
                    }
                    drawLine(Color(0xFFD7CCC8), Offset(p.x, p.y - z * 0.70f), Offset(p.x, p.y - z * 1.18f), strokeWidth = max(1.5f, z * 0.07f))
                    drawRect(Color(0xFFEF5350), topLeft = Offset(p.x, p.y - z * 1.18f), size = Size(z * 0.42f, z * 0.24f))
                }
                StructureType.MENARA_ILMU -> {
                    drawOval(Color(0x40000000), Offset(p.x - z * 0.88f, p.y + z * 0.22f), Size(z * 1.76f, z * 0.64f))
                    drawRoundRect(Color(0xFFE0F2F1), Offset(p.x - z * 0.62f, p.y - z * 0.68f), Size(z * 1.24f, z * 1.18f), CornerRadius(z * 0.12f, z * 0.12f))
                    drawCircle(Color(0xFF1E88E5), radius = z * 0.52f, center = Offset(p.x, p.y - z * 0.72f))
                    drawCircle(Color(0xFF80DEEA), radius = max(2f, z * 0.14f), center = Offset(p.x, p.y - z * 1.24f))
                    drawRect(Color(0xFF26A69A), topLeft = Offset(p.x - z * 0.20f, p.y + z * 0.02f), size = Size(z * 0.40f, z * 0.48f))
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x6680DEEA), Color(0x0080DEEA)), center = Offset(p.x, p.y - z * 0.8f), radius = z * 3.4f),
                            radius = z * 3.4f,
                            center = Offset(p.x, p.y - z * 0.8f)
                        )
                    }
                }
                StructureType.MONUMEN_DINASTI -> {
                    drawOval(Color(0x44000000), Offset(p.x - z * 0.78f, p.y + z * 0.18f), Size(z * 1.56f, z * 0.58f))
                    drawRect(Color(0xFFB0BEC5), topLeft = Offset(p.x - z * 0.64f, p.y + z * 0.08f), size = Size(z * 1.28f, z * 0.36f))
                    val obelisk = Path().apply {
                        moveTo(p.x, p.y - z * 1.48f)
                        lineTo(p.x - z * 0.34f, p.y + z * 0.14f)
                        lineTo(p.x + z * 0.34f, p.y + z * 0.14f)
                        close()
                    }
                    drawPath(obelisk, Color(0xFFECEFF1))
                    drawPath(obelisk, Color(0xFFFFD166), style = Stroke(width = max(1.5f, z * 0.07f)))
                    drawCircle(Color(0xFFFFD700), radius = max(2.2f, z * 0.16f), center = Offset(p.x, p.y - z * 1.48f))
                    if (nightNow) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x77FFD700), Color(0x00FFD700)), center = Offset(p.x, p.y - z * 1.2f), radius = z * 3.8f),
                            radius = z * 3.8f,
                            center = Offset(p.x, p.y - z * 1.2f)
                        )
                    }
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

        // 4B. Warga Kampung Tambahan (NPC Ultra-Ringan — Viewport Culling + Zoom LOD, jimat GPU & bateri)
        if (engine.npcCount > 0) {

            val npcSkinCol = Color(0xFFD2A074)
            val npcHairCol = Color(0xFF2B211A)
            val npcCountNow = engine.npcCount
            // Pelindung GPU: bila NPC sangat ramai (ratusan-ribuan) & kamera jauh, lukis secara bertapis supaya FPS kekal lancar
            val npcDrawStep = when {
                npcCountNow > 4500 && z < 20f -> 10
                npcCountNow > 2200 && z < 20f -> 6
                npcCountNow > 1000 && z < 20f -> 4
                npcCountNow > 300 && z < 18f -> 2
                else -> 1
            }
            for (i in 0 until npcCountNow step npcDrawStep) {
                if (engine.npcState[i] == 1.toByte()) continue // Sedang tidur dalam rumah -> langkau lukis
                val nx = engine.npcX[i]
                val ny = engine.npcY[i]
                if (nx < minGx - 1 || nx > maxGx + 1 || ny < minGy - 1 || ny > maxGy + 1) continue
                val np = toScreen(nx, ny)
                val shirt = NPC_SHIRT_PALETTE[engine.npcColorIdx[i].toInt() and 7]
                val zn = z * 0.84f

                if (z < 22f) {
                    // LOD 1 (Zoom Jauh): 2 bulatan super pantas
                    drawCircle(shirt, radius = max(1.8f, zn * 0.24f), center = np)
                    drawCircle(npcSkinCol, radius = max(1.3f, zn * 0.15f), center = Offset(np.x, np.y - zn * 0.22f))
                } else if (z < 36f) {
                    // LOD 2 (Zoom Sederhana): bayang + badan + kepala
                    drawOval(Color(0x36000000), Offset(np.x - zn * 0.24f, np.y + zn * 0.14f), Size(zn * 0.48f, zn * 0.20f))
                    drawRoundRect(shirt, Offset(np.x - zn * 0.20f, np.y - zn * 0.14f), Size(zn * 0.40f, zn * 0.34f), CornerRadius(zn * 0.12f, zn * 0.12f))
                    drawCircle(npcSkinCol, radius = zn * 0.18f, center = Offset(np.x, np.y - zn * 0.28f))
                } else {
                    // LOD 3 (Zoom Dekat): bayang + kaki berayun + baju + kepala + rambut
                    val nBob = sin(engine.npcPhase[i].toDouble()).toFloat() * (zn * 0.045f)
                    val nStride = sin(engine.npcPhase[i].toDouble()).toFloat() * (zn * 0.10f)
                    drawOval(Color(0x40000000), Offset(np.x - zn * 0.26f, np.y + zn * 0.16f), Size(zn * 0.52f, zn * 0.22f))
                    val lw = max(1.4f, zn * 0.08f)
                    drawLine(Color(0xFF3E2723), Offset(np.x - zn * 0.08f, np.y + zn * 0.12f + nBob), Offset(np.x - zn * 0.08f - nStride, np.y + zn * 0.30f), strokeWidth = lw, cap = StrokeCap.Round)
                    drawLine(Color(0xFF3E2723), Offset(np.x + zn * 0.08f, np.y + zn * 0.12f + nBob), Offset(np.x + zn * 0.08f + nStride, np.y + zn * 0.30f), strokeWidth = lw, cap = StrokeCap.Round)
                    drawRoundRect(shirt, Offset(np.x - zn * 0.21f, np.y - zn * 0.16f + nBob), Size(zn * 0.42f, zn * 0.34f), CornerRadius(zn * 0.12f, zn * 0.12f))
                    drawCircle(npcSkinCol, radius = zn * 0.19f, center = Offset(np.x, np.y - zn * 0.30f + nBob))
                    drawArc(npcHairCol, startAngle = 190f, sweepAngle = 160f, useCenter = true, topLeft = Offset(np.x - zn * 0.20f, np.y - zn * 0.50f + nBob), size = Size(zn * 0.40f, zn * 0.26f))
                }
            }
        }

        // 5. Figura Mini Settler Hidup (LOD pantas bila zoom jauh; perincian penuh bila zoom >= 22f)
        val visibleCloseUpSettlers = if (z >= 65f) ArrayList<Pair<Settler, Offset>>() else null
        val detailedSettlers = z >= 22f
        for (s in engine.settlers) {
            if (s.x < minGx - 2 || s.x > maxGx + 2 || s.y < minGy - 2 || s.y > maxGy + 2) continue
            val p = toScreen(s.x, s.y)
            val scale = when {
                s.ageYears < 6f -> 0.56f
                s.ageYears < engine.config.adultAge -> 0.76f
                else -> 1f
            }
            val zs = z * scale

            if (!detailedSettlers) {
                if (s.id == selectedSettlerId) {
                    drawCircle(Color(0xFFFFD166), radius = max(5f, zs * 0.65f), center = p, style = Stroke(width = 2.2f))
                }
                if (s.isChief) {
                    drawCircle(Color(0x44FFD166), radius = max(4.5f, zs * 0.68f), center = p)
                }
                drawCircle(Color(s.clothesColorHex), radius = max(2.2f, zs * 0.25f), center = p)
                drawCircle(Color(s.skinColorHex), radius = max(1.6f, zs * 0.17f), center = Offset(p.x, p.y - zs * 0.25f))
                if (s.isChief) {
                    drawCircle(Color(0xFFFFD700), radius = max(1.5f, zs * 0.11f), center = Offset(p.x, p.y - zs * 0.44f))
                }
                when {
                    s.ailment != AilmentType.NONE || s.health < 40f ->
                        drawCircle(Color(0xFFEF476F), radius = 2.8f, center = Offset(p.x + zs * 0.25f, p.y - zs * 0.42f))
                    s.pregnancyTimer >= 0f ->
                        drawCircle(Color(0xFFF48FB1), radius = 2.6f, center = Offset(p.x - zs * 0.23f, p.y - zs * 0.42f))
                }
                continue
            }

            val isMoving = s.currentAction != ActionType.IDLE && s.currentAction != ActionType.TIDUR
            val isWorking = s.currentAction in WORKING_ACTIONS
            val bob = if (s.currentAction == ActionType.TIDUR) 0f else sin(s.animPhase.toDouble()).toFloat() * (z * 0.065f)
            val stride = if (isMoving) sin(s.animPhase.toDouble()).toFloat() * (z * 0.13f) else 0f
            val workSwing = if (isWorking) sin(tickRead * 0.34 + s.id).toFloat() * (z * 0.12f) else 0f


            if (s.id == selectedSettlerId) {
                val selPulse = 0.62f + sin(tickRead * 0.2).toFloat() * 0.05f
                drawCircle(
                    color = Color(0xFFFFD166),
                    radius = zs * selPulse,
                    center = p,
                    style = Stroke(width = max(2f, min(6f, z * 0.075f)))
                )
            }

            // Aura emas lembut jika Tetua / Ketua Kampung
            if (s.isChief) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0x55FFD166), Color(0x00FFD166)), center = p, radius = zs * 0.78f),
                    radius = zs * 0.78f,
                    center = p
                )
            }

            // Jika sedang belayar di atas sungai (bukan atas jambatan), lukis Perahu Kayu + riak air!
            val sailingNow = engine.isWater(s.x, s.y) && !engine.isOnCompletedBridge(s.x, s.y)
            if (sailingNow) {
                drawOval(
                    color = Color(0x55B3E5FC),
                    topLeft = Offset(p.x - zs * 0.68f, p.y + zs * 0.14f),
                    size = Size(zs * 1.36f, zs * 0.44f),
                    style = Stroke(width = max(1.2f, zs * 0.05f))
                )
                drawOval(
                    color = Color(0xFF6D4C41),
                    topLeft = Offset(p.x - zs * 0.56f, p.y + zs * 0.12f),
                    size = Size(zs * 1.12f, zs * 0.36f)
                )
                drawOval(
                    color = Color(0xFFA1887F),
                    topLeft = Offset(p.x - zs * 0.42f, p.y + zs * 0.17f),
                    size = Size(zs * 0.84f, zs * 0.22f)
                )
            } else {
                // Bayang kaki lembut
                drawOval(
                    color = Color(0x48000000),
                    topLeft = Offset(p.x - zs * 0.30f, p.y + zs * 0.16f),
                    size = Size(zs * 0.60f, zs * 0.24f)
                )
            }

            // Kaki kecil yang berayun semasa berjalan + kasut bila zoom dekat
            if (z >= 12f && s.currentAction != ActionType.TIDUR) {
                val legW = max(1.6f, zs * 0.095f)
                val leftFoot = Offset(p.x - zs * 0.10f - stride * scale, p.y + zs * 0.33f)
                val rightFoot = Offset(p.x + zs * 0.10f + stride * scale, p.y + zs * 0.33f)
                drawLine(
                    color = Color(0xFF3E2723),
                    start = Offset(p.x - zs * 0.10f, p.y + zs * 0.12f + bob),
                    end = leftFoot,
                    strokeWidth = legW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFF3E2723),
                    start = Offset(p.x + zs * 0.10f, p.y + zs * 0.12f + bob),
                    end = rightFoot,
                    strokeWidth = legW,
                    cap = StrokeCap.Round
                )
                if (z >= 50f) {
                    drawCircle(Color(0xFF261712), radius = zs * 0.06f, center = leftFoot)
                    drawCircle(Color(0xFF261712), radius = zs * 0.06f, center = rightFoot)
                }
            }

            val isFemale = s.gender == Gender.PEREMPUAN
            val hairColor = if (s.ageYears >= 55f) Color(0xFFE0E0E0) else Color(s.hairColorHex)

            // Rambut panjang beralun di belakang bahu (khas Perempuan)
            if (isFemale) {
                drawRoundRect(
                    color = hairColor,
                    topLeft = Offset(p.x - zs * 0.255f, p.y - zs * 0.38f + bob),
                    size = Size(zs * 0.51f, zs * 0.45f),
                    cornerRadius = CornerRadius(zs * 0.20f, zs * 0.20f)
                )
            }

            // Lengan kiri & kanan (muncul hidup bila zoom >= 34f)
            val rightHandPos = if (z >= 34f && s.currentAction != ActionType.TIDUR) {
                val armW = max(2f, zs * (if (isFemale) 0.075f else 0.09f))
                val shoulderW = if (isFemale) 0.20f else 0.24f
                val lShoulder = Offset(p.x - zs * shoulderW, p.y - zs * 0.04f + bob)
                val lHand = Offset(p.x - zs * (shoulderW + 0.09f) + stride * 0.65f * scale, p.y + zs * 0.14f + bob)
                val rShoulder = Offset(p.x + zs * shoulderW, p.y - zs * 0.04f + bob)
                val rHand = Offset(
                    p.x + zs * (shoulderW + 0.09f) - stride * 0.65f * scale,
                    p.y + zs * 0.12f + bob - workSwing * scale
                )
                drawLine(Color(s.clothesColorHex), lShoulder, lHand, strokeWidth = armW, cap = StrokeCap.Round)
                drawLine(Color(s.clothesColorHex), rShoulder, rHand, strokeWidth = armW, cap = StrokeCap.Round)
                drawCircle(Color(s.skinColorHex), radius = zs * 0.062f, center = lHand)
                drawCircle(Color(s.skinColorHex), radius = zs * 0.062f, center = rHand)
                rHand
            } else {
                Offset(p.x + zs * 0.23f, p.y + bob)
            }

            // Badan & Pakaian (Beza jelas: Kain/Tunik kembang Perempuan vs Tunik tegap Lelaki)
            if (isFemale) {
                val dress = Path().apply {
                    moveTo(p.x - zs * 0.19f, p.y - zs * 0.12f + bob)
                    lineTo(p.x + zs * 0.19f, p.y - zs * 0.12f + bob)
                    lineTo(p.x + zs * 0.33f, p.y + zs * 0.24f + bob)
                    lineTo(p.x - zs * 0.33f, p.y + zs * 0.24f + bob)
                    close()
                }
                drawPath(dress, Color(s.clothesColorHex))
                drawCircle(Color(s.clothesColorHex), radius = zs * 0.21f, center = Offset(p.x, p.y - zs * 0.04f + bob))
                drawCircle(Color(0x28FFFFFF), radius = zs * 0.11f, center = Offset(p.x - zs * 0.06f, p.y - zs * 0.07f + bob))
                // Selempang / bengkung pinggang lembut
                if (z >= 26f) {
                    drawLine(
                        color = Color(0xCCFFE082),
                        start = Offset(p.x - zs * 0.21f, p.y + zs * 0.05f + bob),
                        end = Offset(p.x + zs * 0.21f, p.y + zs * 0.05f + bob),
                        strokeWidth = max(1.6f, zs * 0.055f),
                        cap = StrokeCap.Round
                    )
                }
            } else {
                drawRoundRect(
                    color = Color(s.clothesColorHex),
                    topLeft = Offset(p.x - zs * 0.26f, p.y - zs * 0.16f + bob),
                    size = Size(zs * 0.52f, zs * 0.38f),
                    cornerRadius = CornerRadius(zs * 0.14f, zs * 0.14f)
                )
                drawCircle(Color(0x28FFFFFF), radius = zs * 0.12f, center = Offset(p.x - zs * 0.09f, p.y - zs * 0.06f + bob))
                if (z >= 45f) {
                    // Tali pinggang kulit & gancu emas kecil
                    drawLine(
                        color = Color(0xFF3E2723),
                        start = Offset(p.x - zs * 0.24f, p.y + zs * 0.09f + bob),
                        end = Offset(p.x + zs * 0.24f, p.y + zs * 0.09f + bob),
                        strokeWidth = max(2f, zs * 0.065f),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color(0xFFFFD54F),
                        radius = zs * 0.042f,
                        center = Offset(p.x, p.y + zs * 0.09f + bob)
                    )
                }
            }

            if (s.villageId > 1) {
                val vCol = villageAccentColor(s.villageId)
                drawCircle(vCol, radius = zs * 0.31f, center = Offset(p.x, p.y + bob), style = Stroke(width = max(1.3f, min(4f, z * 0.045f))))
            }

            // Kepala
            val headCenter = Offset(p.x, p.y - zs * 0.25f + bob)
            drawCircle(Color(s.skinColorHex), radius = zs * 0.21f, center = headCenter)
            if (z >= 55f) {
                drawCircle(Color(0x28000000), radius = zs * 0.21f, center = headCenter, style = Stroke(width = max(1.2f, zs * 0.018f)))
            }

            // Pipi kemerahan halus (semula jadi untuk perempuan di close-up, atau bila gembira/mengandung)
            if ((isFemale && z >= 48f) || (z >= 55f && (s.currentAction == ActionType.BERPESTA || s.morale >= 80f || s.pregnancyTimer >= 0f))) {
                val cheekY = headCenter.y + zs * 0.055f
                drawCircle(Color(0x44FF8A80), radius = zs * 0.036f, center = Offset(headCenter.x - zs * 0.11f, cheekY))
                drawCircle(Color(0x44FF8A80), radius = zs * 0.036f, center = Offset(headCenter.x + zs * 0.11f, cheekY))
            }

            // Mata ekspresif + bulu mata halus Perempuan / kening tegas Lelaki
            if (z >= 16f) {
                val eyeY = headCenter.y + zs * 0.015f
                val eyeR = max(1.1f, zs * 0.032f)
                val eyeStroke = max(1.4f, zs * 0.022f)
                if (s.currentAction == ActionType.TIDUR) {
                    drawLine(Color(0xFF2B211A), Offset(headCenter.x - zs * 0.10f, eyeY), Offset(headCenter.x - zs * 0.03f, eyeY), strokeWidth = eyeStroke, cap = StrokeCap.Round)
                    drawLine(Color(0xFF2B211A), Offset(headCenter.x + zs * 0.03f, eyeY), Offset(headCenter.x + zs * 0.10f, eyeY), strokeWidth = eyeStroke, cap = StrokeCap.Round)
                } else {
                    val leftEye = Offset(headCenter.x - zs * 0.068f, eyeY)
                    val rightEye = Offset(headCenter.x + zs * 0.068f, eyeY)
                    drawCircle(Color(0xFF1F1712), radius = eyeR, center = leftEye)
                    drawCircle(Color(0xFF1F1712), radius = eyeR, center = rightEye)
                    if (isFemale && z >= 42f) {
                        // Lentik bulu mata kecil di sudut luar
                        drawLine(Color(0xFF1F1712), Offset(leftEye.x - eyeR, eyeY), Offset(leftEye.x - eyeR * 2.1f, eyeY - eyeR * 1.1f), strokeWidth = max(1.2f, zs * 0.018f), cap = StrokeCap.Round)
                        drawLine(Color(0xFF1F1712), Offset(rightEye.x + eyeR, eyeY), Offset(rightEye.x + eyeR * 2.1f, eyeY - eyeR * 1.1f), strokeWidth = max(1.2f, zs * 0.018f), cap = StrokeCap.Round)
                    } else if (!isFemale && z >= 48f && s.ageYears >= engine.config.adultAge) {
                        // Kening sedikit tegas untuk lelaki dewasa
                        val browY = eyeY - zs * 0.052f
                        drawLine(hairColor, Offset(leftEye.x - zs * 0.045f, browY), Offset(leftEye.x + zs * 0.04f, browY), strokeWidth = max(1.5f, zs * 0.024f), cap = StrokeCap.Round)
                        drawLine(hairColor, Offset(rightEye.x - zs * 0.04f, browY), Offset(rightEye.x + zs * 0.045f, browY), strokeWidth = max(1.5f, zs * 0.024f), cap = StrokeCap.Round)
                    }
                    if (z >= 68f) {
                        drawCircle(Color(0xEEFFFFFF), radius = eyeR * 0.36f, center = Offset(leftEye.x - eyeR * 0.28f, leftEye.y - eyeR * 0.28f))
                        drawCircle(Color(0xEEFFFFFF), radius = eyeR * 0.36f, center = Offset(rightEye.x - eyeR * 0.28f, rightEye.y - eyeR * 0.28f))
                    }
                }
            }

            // Misai & Janggut halus untuk Lelaki Dewasa & Warga Emas
            if (!isFemale && s.ageYears >= engine.config.adultAge + 2f && z >= 34f) {
                val beardColor = if (s.ageYears >= 55f) Color(0xFFDCDCDC) else hairColor
                if (s.ageYears >= 36f) {
                    // Janggut penuh kemas di dagu
                    drawArc(
                        color = beardColor,
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(headCenter.x - zs * 0.16f, headCenter.y - zs * 0.02f),
                        size = Size(zs * 0.32f, zs * 0.24f),
                        style = Stroke(width = max(2f, zs * 0.055f), cap = StrokeCap.Round)
                    )
                } else {
                    // Misai & janggut nipis dewasa muda
                    drawLine(
                        color = beardColor,
                        start = Offset(headCenter.x - zs * 0.06f, headCenter.y + zs * 0.068f),
                        end = Offset(headCenter.x + zs * 0.06f, headCenter.y + zs * 0.068f),
                        strokeWidth = max(1.5f, zs * 0.024f),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = beardColor,
                        radius = max(1.4f, zs * 0.032f),
                        center = Offset(headCenter.x, headCenter.y + zs * 0.165f)
                    )
                }
            }

            // Ekspresi mulut hidup pada zoom dekat (senyum / muram / mengantuk)
            if (z >= 50f) {
                val mouthY = headCenter.y + zs * 0.092f
                val mouthStroke = max(1.5f, zs * 0.022f)
                val isDistressed = s.hunger >= 68f || s.thirst >= 68f || s.ailment != AilmentType.NONE || s.health < 50f
                val isHappy = s.currentAction == ActionType.BERPESTA || (s.morale >= 60f && !isDistressed)
                when {
                    s.currentAction == ActionType.TIDUR -> {
                        drawCircle(Color(0xFF3E2723), radius = zs * 0.024f, center = Offset(headCenter.x, mouthY + zs * 0.01f), style = Stroke(width = mouthStroke))
                    }
                    isDistressed -> {
                        drawArc(
                            color = Color(0xFF3E2723),
                            startAngle = 205f,
                            sweepAngle = 130f,
                            useCenter = false,
                            topLeft = Offset(headCenter.x - zs * 0.055f, mouthY),
                            size = Size(zs * 0.11f, zs * 0.07f),
                            style = Stroke(width = mouthStroke, cap = StrokeCap.Round)
                        )
                    }
                    isHappy -> {
                        drawArc(
                            color = Color(0xFF3E2723),
                            startAngle = 20f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(headCenter.x - zs * 0.06f, mouthY - zs * 0.035f),
                            size = Size(zs * 0.12f, zs * 0.075f),
                            style = Stroke(width = mouthStroke, cap = StrokeCap.Round)
                        )
                    }
                    else -> {
                        drawLine(
                            color = Color(0xFF3E2723),
                            start = Offset(headCenter.x - zs * 0.045f, mouthY),
                            end = Offset(headCenter.x + zs * 0.045f, mouthY),
                            strokeWidth = mouthStroke,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // Gaya Rambut Atas (Sanggul & bunga kecil Perempuan vs Rambut pendek kemas Lelaki)
            if (isFemale) {
                // Sanggul di atas kepala
                val bunCenter = Offset(p.x, p.y - zs * 0.47f + bob)
                drawCircle(hairColor, radius = zs * 0.115f, center = bunCenter)
                // Rambut depan berbelah lembut
                drawArc(
                    color = hairColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(p.x - zs * 0.22f, p.y - zs * 0.46f + bob),
                    size = Size(zs * 0.44f, zs * 0.34f)
                )
                // Cucuk sanggul / bunga hiasan kecil
                if (z >= 22f && !s.isChief) {
                    val flowerAccent = if (s.id % 2 == 0) Color(0xFFFF8A80) else Color(0xFFFFD54F)
                    drawCircle(flowerAccent, radius = max(1.8f, zs * 0.052f), center = Offset(bunCenter.x + zs * 0.08f, bunCenter.y + zs * 0.03f))
                }
            } else {
                // Potongan rambut pendek kemas lelaki
                drawArc(
                    color = hairColor,
                    startAngle = 188f,
                    sweepAngle = 164f,
                    useCenter = true,
                    topLeft = Offset(p.x - zs * 0.21f, p.y - zs * 0.46f + bob),
                    size = Size(zs * 0.42f, zs * 0.30f)
                )
            }

            // Mahkota emas 3 bucu untuk Tetua Kampung
            if (s.isChief) {
                val cy = p.y - zs * (if (isFemale) 0.54f else 0.46f) + bob
                val crown = Path().apply {
                    moveTo(p.x - zs * 0.14f, cy)
                    lineTo(p.x - zs * 0.15f, cy - zs * 0.15f)
                    lineTo(p.x - zs * 0.05f, cy - zs * 0.07f)
                    lineTo(p.x, cy - zs * 0.18f)
                    lineTo(p.x + zs * 0.05f, cy - zs * 0.07f)
                    lineTo(p.x + zs * 0.15f, cy - zs * 0.15f)
                    lineTo(p.x + zs * 0.14f, cy)
                    close()
                }
                drawPath(crown, Color(0xFFFFD700))
            }

            // Alat di tangan (ikut ayunan lengan kanan + obor bercahaya di malam hari)
            if (s.equippedTool != null && z >= 11f) {
                val handStart = rightHandPos
                val handEnd = Offset(
                    rightHandPos.x + zs * 0.26f,
                    rightHandPos.y - zs * 0.30f - workSwing * 0.7f * scale
                )
                when (s.equippedTool) {
                    ItemType.OBOR_API -> {
                        drawLine(Color(0xFF6D4C41), handStart, handEnd, strokeWidth = max(2f, zs * 0.075f), cap = StrokeCap.Round)
                        drawCircle(Color(0xFFFF9800), radius = max(2.2f, zs * 0.11f), center = handEnd)
                        drawCircle(Color(0xFFFFF59D), radius = max(1.2f, zs * 0.06f), center = handEnd)
                        if (nightNow) {
                            drawCircle(
                                brush = Brush.radialGradient(listOf(Color(0x66FF9800), Color(0x00FF9800)), center = handEnd, radius = z * 1.8f),
                                radius = z * 1.8f,
                                center = handEnd
                            )
                        }
                    }
                    ItemType.LEMBING -> {
                        drawLine(Color(0xFF8D6E63), handStart, handEnd, strokeWidth = max(1.8f, zs * 0.065f), cap = StrokeCap.Round)
                        drawCircle(Color(0xFFE0E6EA), radius = max(1.8f, zs * 0.075f), center = handEnd)
                    }
                    ItemType.KAPAK_BATU -> {
                        drawLine(Color(0xFF795548), handStart, handEnd, strokeWidth = max(1.8f, zs * 0.075f), cap = StrokeCap.Round)
                        drawRect(Color(0xFFB0BEC5), topLeft = Offset(handEnd.x - zs * 0.09f, handEnd.y - zs * 0.08f), size = Size(zs * 0.18f, zs * 0.13f))
                    }
                    ItemType.ALAT_GANGSA -> {
                        drawLine(Color(0xFF5D4037), handStart, handEnd, strokeWidth = max(2f, zs * 0.08f), cap = StrokeCap.Round)
                        drawCircle(Color(0xFFFFB74D), radius = max(2.2f, zs * 0.11f), center = handEnd)
                        drawCircle(Color(0xFFFFF59D), radius = max(1.1f, zs * 0.055f), center = handEnd)
                    }
                    ItemType.SENJATA_BESI -> {
                        drawLine(Color(0xFFCFD8DC), handStart, handEnd, strokeWidth = max(2.2f, zs * 0.09f), cap = StrokeCap.Round)
                        drawCircle(Color(0xFF80DEEA), radius = max(2.2f, zs * 0.11f), center = handEnd)
                        drawCircle(Color(0xFFFFFFFF), radius = max(1.2f, zs * 0.055f), center = handEnd)
                    }
                    else -> {
                        drawLine(Color(0xFFCFD8DC), handStart, handEnd, strokeWidth = max(1.8f, zs * 0.07f), cap = StrokeCap.Round)
                    }
                }
            }

            // Penunjuk kritikal / cedera / mengandung
            when {
                s.ailment != AilmentType.NONE || s.health < 40f ->
                    drawCircle(Color(0xFFEF476F), radius = max(3f, min(9f, zs * 0.10f)), center = Offset(p.x + zs * 0.25f, p.y - zs * 0.48f))
                s.pregnancyTimer >= 0f ->
                    drawCircle(Color(0xFFF48FB1), radius = max(3f, min(8f, zs * 0.09f)), center = Offset(p.x - zs * 0.23f, p.y - zs * 0.46f))
            }

            visibleCloseUpSettlers?.add(s to Offset(p.x, p.y - zs * (if (isFemale || s.isChief) 0.66f else 0.56f) + bob))
        }

        // 5A. Tag Nama & Ikon Aksi Mini di Atas Kepala (Mod Close-Up z >= 65f)
        if (visibleCloseUpSettlers != null && visibleCloseUpSettlers.isNotEmpty()) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                settlerTagTextPaint.textSize = (z * 0.25f).coerceIn(22f, 30f)
                val boxH = settlerTagTextPaint.textSize + 14f
                for ((s, anchor) in visibleCloseUpSettlers) {
                    val crownPrefix = if (s.isChief) "👑 " else ""
                    val tag = "$crownPrefix${s.baseName} ${s.currentAction.icon}"
                    val tw = settlerTagTextPaint.measureText(tag)
                    val padX = 12f
                    val topY = anchor.y - boxH - 6f
                    val rect = RectF(anchor.x - tw / 2f - padX, topY, anchor.x + tw / 2f + padX, topY + boxH)
                    settlerTagBorderPaint.color = when {
                        s.id == selectedSettlerId -> android.graphics.Color.parseColor("#EEFFD166")
                        s.isChief -> android.graphics.Color.parseColor("#BBFFD700")
                        else -> android.graphics.Color.parseColor("#55FFFFFF")
                    }
                    native.drawRoundRect(rect, 14f, 14f, settlerTagBgPaint)
                    native.drawRoundRect(rect, 14f, 14f, settlerTagBorderPaint)
                    native.drawText(tag, anchor.x, topY + boxH - 10f, settlerTagTextPaint)
                }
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
                    bubbleTextPaint.textSize = (z * 0.7f).coerceIn(24f, 44f)
                    val yLift = if (z >= 65f) z * 1.18f else z * 0.65f
                    native.drawText(fi.icon, p.x, p.y - yLift, bubbleTextPaint)
                }
            }
        }

        // 6. Pencahayaan Emas Senja/Subuh, Kunang-Kunang Malam, Hujan & Angin
        drawAtmosphereOverlay(engine, tickRead, z, ::toScreen)

        // 6A. Gelombang Visual Kuasa Langit (Blessing / Curse)
        for (dp in engine.divinePulses) {
            val prog = (1f - (dp.life / dp.maxLife)).coerceIn(0f, 1f)
            val p = toScreen(dp.x, dp.y)
            val rad = max(12f, z * (1.2f + prog * 14f))
            val alpha = (1f - prog).coerceIn(0f, 1f)
            val col = Color(dp.colorHex)
            drawCircle(
                color = col.copy(alpha = alpha * 0.20f),
                radius = rad,
                center = p
            )
            drawCircle(
                color = col.copy(alpha = alpha * 0.90f),
                radius = rad,
                center = p,
                style = Stroke(width = max(2f, 5f * (1f - prog * 0.5f)))
            )
        }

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
                    val npcInV = engine.countNpcsInVillage(v.id)
                    val popTag = if (npcInV > 0) "$popCount+$npcInV" else "$popCount"
                    val fest = if (v.festivalTimer > 0f) " 🎉" else ""
                    val kingdom = v.kingdomId?.let { kid -> engine.kingdoms.firstOrNull { it.id == kid } }
                    val isCapital = kingdom != null && kingdom.capitalVillageId == v.id
                    val iconPrefix = if (isCapital) "👑" else "🏕️"
                    val label = "$iconPrefix ${v.name} ($popTag)$fest"
                    val textW = labelTextPaint.measureText(label)
                    val padX = 18f
                    val boxH = 44f
                    val topY = p.y - min(170f, max(32f, z * 1.9f)) - boxH
                    val rect = RectF(p.x - textW / 2f - padX, topY, p.x + textW / 2f + padX, topY + boxH)
                    labelBorderPaint.color = villageBorderAndroidColor(v.id)
                    native.drawRoundRect(rect, 18f, 18f, labelBgPaint)
                    native.drawRoundRect(rect, 18f, 18f, labelBorderPaint)
                    native.drawText(label, p.x, topY + 30f, labelTextPaint)
                }
            }
        }
    }
}

private fun DrawScope.drawAtmosphereOverlay(engine: WorldEngine, tick: Long, z: Float, toScreen: (Float, Float) -> Offset) {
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

    // Kesan Visual Fenomena Alam Organik (Bencana & Rahmat Rawak)
    val ev = engine.activeEvent ?: return
    val wInt = size.width.toInt().coerceAtLeast(100)
    val hInt = size.height.toInt().coerceAtLeast(100)
    when (ev.type) {
        WorldEventType.BANJIR_KILAT -> {
            drawRect(color = Color(0x1F1E6B8A), size = size)
        }
        WorldEventType.RIBUT_TAUFAN -> {
            drawRect(color = Color(0x24121E26), size = size)
            for (i in 0 until 24) {
                val wx = (((tick * 18 + i * 131) % (wInt + 180)) - 90).toFloat()
                val wy = ((i * 89 + tick * 4) % hInt).toFloat()
                drawLine(
                    color = Color(0x55DCE7EE),
                    start = Offset(wx, wy),
                    end = Offset(wx + 82f, wy + 18f),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round
                )
            }
            if ((tick % 71L) in 0L..1L) {
                drawRect(color = Color(0x38FFFFFF), size = size)
            }
        }
        WorldEventType.GEMPA_BUMI -> {
            val ep = toScreen(ev.epicentreX, ev.epicentreY)
            val wave = ((tick * 0.06f) % 1f)
            val rad = (z * 2f) + wave * (z * 18f)
            drawCircle(
                color = Color(0xFFFFAB40).copy(alpha = (1f - wave) * 0.7f),
                radius = rad,
                center = ep,
                style = Stroke(width = 4f)
            )
        }
        WorldEventType.SERANGAN_BELALANG -> {
            drawRect(color = Color(0x145D4037), size = size)
            for (i in 0 until 38) {
                val lx = (((tick * 7 + i * 173) % (wInt + 60)) - 30).toFloat()
                val ly = (((i * 97 + sin(tick * 0.25 + i).toFloat() * 24f) % hInt) + hInt) % hInt
                drawOval(
                    color = Color(0xBB4E342E),
                    topLeft = Offset(lx, ly),
                    size = Size(8f, 4f)
                )
            }
        }
        WorldEventType.MUSIM_BUAH -> {
            drawRect(color = Color(0x12FFE082), size = size)
            for (i in 0 until 18) {
                val px = (((i * 149 + tick * 2) % wInt)).toFloat()
                val py = (((i * 83 + tick * 3) % hInt)).toFloat()
                val pCol = if (i % 2 == 0) Color(0x99FFAB91) else Color(0x99FFE082)
                drawCircle(pCol, radius = 3.5f, center = Offset(px, py))
            }
        }
        WorldEventType.HUJAN_METEOR -> {
            for (i in 0 until 6) {
                val prog = ((tick * 0.035f + i * 0.19f) % 1f)
                val sx = ((i * 211 + 80) % wInt).toFloat() + prog * 240f
                val sy = ((i * 113) % (hInt / 2).coerceAtLeast(50)).toFloat() + prog * 170f
                drawLine(
                    color = Color(0xCCFFF59D),
                    start = Offset(sx, sy),
                    end = Offset(sx - 58f, sy - 40f),
                    strokeWidth = 2.8f,
                    cap = StrokeCap.Round
                )
                drawCircle(Color(0xFFFFFFFF), radius = 3.2f, center = Offset(sx, sy))
            }
        }
        WorldEventType.PENGEMBARA_BIJAK -> {
            val ep = toScreen(ev.epicentreX, ev.epicentreY)
            val pulse = 0.5f + 0.5f * sin(tick * 0.18).toFloat()
            drawCircle(
                color = Color(0xFFFFD166).copy(alpha = 0.22f + pulse * 0.25f),
                radius = z * (1.8f + pulse * 0.7f),
                center = ep,
                style = Stroke(width = 3f)
            )
        }
        WorldEventType.HUJAN_PENAWAR -> {
            drawRect(color = Color(0x1A69F0AE), size = size)
            for (i in 0 until 20) {
                val sx = ((i * 137 + tick * 1) % wInt).toFloat()
                val sy = (((hInt - (tick * 2 + i * 97) % hInt)) % hInt).toFloat()
                drawCircle(Color(0x88A7FFEB), radius = 3f, center = Offset(sx, sy))
            }
        }
        WorldEventType.NOMAD_ASING -> {
            val ep = toScreen(ev.epicentreX, ev.epicentreY)
            val pulse = 0.5f + 0.5f * sin(tick * 0.16).toFloat()
            drawCircle(
                color = Color(0xFFFFB74D).copy(alpha = 0.25f + pulse * 0.25f),
                radius = z * (2.2f + pulse * 0.9f),
                center = ep,
                style = Stroke(width = 3f)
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
                if (st.type in listOf(StructureType.PETAK_TANAMAN, StructureType.PERIGI, StructureType.JELAPANG, StructureType.RUMAH_UBAT)) {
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
                val vCol = villageAccentColor(v.id).copy(alpha = 0.27f)
                drawCircle(vCol, radius = z * 12f, center = p)
                drawCircle(vCol.copy(alpha = 0.85f), radius = z * 12f, center = p, style = Stroke(width = 2.5f))
            }
        }

        MapOverlayMode.WILAYAH -> {
            drawRect(Color(0x55080F14), size = size)
            for (v in engine.villages) {
                val p = toScreen(v.centerX, v.centerY)
                val k = v.kingdomId?.let { kid -> engine.kingdoms.firstOrNull { it.id == kid } }
                val baseCol = if (k != null) Color(k.colorHex) else villageAccentColor(v.id)
                val rad = if (k != null && k.capitalVillageId == v.id) z * 22f else z * 16f
                drawCircle(baseCol.copy(alpha = 0.22f), radius = rad, center = p)
                drawCircle(baseCol.copy(alpha = 0.85f), radius = rad, center = p, style = Stroke(width = 3f))
            }
            for (k in engine.kingdoms) {
                val cap = engine.villages.firstOrNull { it.id == k.capitalVillageId } ?: continue
                val kCol = Color(k.colorHex).copy(alpha = 0.8f)
                for (mv in engine.villages) {
                    if (mv.kingdomId == k.id && mv.id != cap.id) {
                        drawLine(kCol, toScreen(cap.centerX, cap.centerY), toScreen(mv.centerX, mv.centerY), strokeWidth = 4f, cap = StrokeCap.Round)
                    }
                }
            }
            for (site in engine.mysterySites) {
                val p = toScreen(site.x, site.y)
                val col = if (site.discovered) Color(0xAA69F0AE) else Color(0xCCCE93D8)
                drawCircle(col, radius = z * 3.0f, center = p, style = Stroke(width = 2.5f))
            }
            for (den in engine.predatorDens) {
                val p = toScreen(den.x, den.y)
                drawCircle(Color(0xCCFF5252), radius = z * 3.0f, center = p, style = Stroke(width = 2.5f))
            }
        }

        MapOverlayMode.NORMAL -> {}
    }
}
