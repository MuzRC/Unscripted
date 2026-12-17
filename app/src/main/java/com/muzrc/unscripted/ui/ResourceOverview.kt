package com.muzrc.unscripted.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.unscripted.engine.*
import com.muzrc.unscripted.i18n.tr

private data class ResourceCategoryDef(
    val enTitle: String,
    val msTitle: String,
    val color: Color,
    val items: List<ItemType>
) {
    val title: String get() = tr(enTitle, msTitle)
}

private val RESOURCE_CATEGORIES = listOf(
    ResourceCategoryDef(
        enTitle = "🍖 Food & Seeds (Settler Bags)",
        msTitle = "🍖 Makanan & Benih (Beg Penduduk)",
        color = Color(0xFFFFB74D),
        items = listOf(ItemType.DAGING_SALAI, ItemType.BUAH, ItemType.DAGING_MENTAH, ItemType.BENIH)
    ),
    ResourceCategoryDef(
        enTitle = "🪵 Raw Materials & Nature",
        msTitle = "🪵 Bahan Mentah & Sumber Alam",
        color = Color(0xFFA5D6A7),
        items = listOf(
            ItemType.KAYU, ItemType.RANTING, ItemType.BATU_TAJAM, ItemType.BATU_BULAT,
            ItemType.TANAH_LIAT, ItemType.BIJIH_LOGAM, ItemType.ROTAN, ItemType.DEDAUN,
            ItemType.RUMPUT_KERING, ItemType.KULIT, ItemType.TULANG, ItemType.ANAK_POKOK
        )
    ),
    ResourceCategoryDef(
        enTitle = "🌿 Medicine",
        msTitle = "🌿 Perubatan",
        color = Color(0xFF69F0AE),
        items = listOf(ItemType.HERBA)
    ),
    ResourceCategoryDef(
        enTitle = "🛠️ Tools, Weapons & Boats",
        msTitle = "🛠️ Alatan, Senjata & Pelayaran",
        color = Color(0xFF4FC3F7),
        items = listOf(
            ItemType.SENJATA_BESI, ItemType.ALAT_GANGSA, ItemType.PERAHU_KAYU, ItemType.LEMBING, ItemType.KAPAK_BATU,
            ItemType.CANGKUL, ItemType.PISAU_BATU, ItemType.TUKUL_BATU, ItemType.OBOR_API,
            ItemType.PERIUK_TANAH, ItemType.KENDI_AIR, ItemType.PAKAIAN_KULIT
        )
    )
)

internal fun itemEmoji(item: ItemType): String = when (item) {
    ItemType.KAYU -> "🪵"
    ItemType.RANTING -> "🌿"
    ItemType.DEDAUN -> "🍃"
    ItemType.ROTAN -> "🪢"
    ItemType.RUMPUT_KERING -> "🌾"
    ItemType.BUAH -> "🍎"
    ItemType.DAGING_MENTAH -> "🥩"
    ItemType.DAGING_SALAI -> "🍖"
    ItemType.HERBA -> "🌿"
    ItemType.BATU_TAJAM -> "🪨"
    ItemType.BATU_BULAT -> "⚪"
    ItemType.TANAH_LIAT -> "🧱"
    ItemType.KULIT -> "🧥"
    ItemType.TULANG -> "🦴"
    ItemType.BENIH -> "🌱"
    ItemType.ANAK_POKOK -> "🌳"
    ItemType.KAPAK_BATU -> "🪓"
    ItemType.LEMBING -> "🔱"
    ItemType.PISAU_BATU -> "🔪"
    ItemType.TUKUL_BATU -> "🔨"
    ItemType.OBOR_API -> "🔥"
    ItemType.PERIUK_TANAH -> "🏺"
    ItemType.KENDI_AIR -> "💧"
    ItemType.PAKAIAN_KULIT -> "🥋"
    ItemType.CANGKUL -> "⛏️"
    ItemType.BIJIH_LOGAM -> "⛏️"
    ItemType.ALAT_GANGSA -> "⚔️"
    ItemType.PERAHU_KAYU -> "🛶"
    ItemType.SENJATA_BESI -> "🗡️"
}

/**
 * Jalur sumber nipis di bawah bar atas HUD — boleh tatal melintang & diketik untuk buka pecahan penuh.
 */
@Composable
fun ResourceHudStrip(
    stats: HudStats,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xC80D1612))
            .border(1.dp, Color(0x28FFD166), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResourceStripChip("🪵", stats.totalWood, Color(0xFFD7A86E))
            ResourceStripChip("🪨", stats.totalStone, Color(0xFFB0BEC5))
            ResourceStripChip("🧱", stats.totalClay, Color(0xFFE08E6D))
            ResourceStripChip("🌿", stats.totalHerbs, Color(0xFF69F0AE))
            ResourceStripChip("⛏️", stats.totalMetal, Color(0xFFFFCA3A))
            ResourceStripChip("🛠️", stats.totalTools, Color(0xFF4FC3F7))
            if (stats.totalBronze > 0) {
                ResourceStripChip("⚔️", stats.totalBronze, Color(0xFFFFD166))
            }
            if (stats.totalBoats > 0) {
                ResourceStripChip("🛶", stats.totalBoats, Color(0xFF80DEEA))
            }
        }
        Text(
            text = "📦 ›",
            color = Color(0xFFFFD166),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}

@Composable
private fun ResourceStripChip(icon: String, value: Int, tint: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(icon, fontSize = 10.sp)
        Text(
            text = "$value",
            color = if (value > 0) tint else Color(0xFF6C7D73),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Dialog interaktif khazanah & stok sumber tamadun (Semua Stok / Ikut Kampung / Pemegang).
 */
@Composable
fun ResourceStockDialog(
    engine: WorldEngine,
    onDismiss: () -> Unit,
    onJumpToVillage: (Float, Float) -> Unit,
    onFocusSettler: (Settler) -> Unit
) {
    var innerTab by remember { mutableIntStateOf(0) } // 0=All, 1=Villages, 2=Holders
    var expandedItem by remember { mutableStateOf<ItemType?>(null) }

    val living = remember(engine.settlers.size, engine.currentDay, engine.currentYear) {
        engine.settlers.filter { it.isAlive }
    }
    val storedFoodTotal = remember(engine.structures.size, engine.currentDay) {
        engine.structures.sumOf { it.storedFood }
    }
    val itemTotals = remember(living, engine.currentDay) {
        val map = LinkedHashMap<ItemType, Int>()
        for (s in living) {
            for ((k, v) in s.inventory) {
                if (v > 0) map[k] = (map[k] ?: 0) + v
            }
        }
        map
    }
    val bagFoodTotal = (itemTotals[ItemType.BUAH] ?: 0) +
        (itemTotals[ItemType.DAGING_MENTAH] ?: 0) +
        (itemTotals[ItemType.DAGING_SALAI] ?: 0)
    val grandFoodTotal = storedFoodTotal + bagFoodTotal
    val totalAllBagItems = itemTotals.values.sum()
    val unitWord = tr("units", "unit")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101C16),
        titleContentColor = Color(0xFFFFD166),
        textContentColor = Color(0xFFE0EAE4),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("📦 Treasury & Resource Stock", "📦 Khazanah & Stok Sumber"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFFFFD166)
                    )
                    Text(
                        text = tr("${living.size} souls", "${living.size} jiwa"),
                        fontSize = 11.sp,
                        color = Color(0xFF81C784),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ResTabPill(tr("📦 All", "📦 Semua"), innerTab == 0, Modifier.weight(1f)) { innerTab = 0 }
                    ResTabPill(tr("🏕️ Villages", "🏕️ Kampung"), innerTab == 1, Modifier.weight(1f)) { innerTab = 1 }
                    ResTabPill(tr("👥 Holders", "👥 Pemegang"), innerTab == 2, Modifier.weight(1f)) { innerTab = 2 }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (innerTab) {
                    0 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF182820))
                                .border(1.dp, Color(0x38FFB74D), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            ResStatLine(tr("🍖 Total Civilization Food", "🍖 Jumlah Makanan Tamadun"), "$grandFoodTotal $unitWord", Color(0xFFFFD166))
                            ResStatLine(tr("   • In Storage (Granaries & Racks)", "   • Dalam Stor (Jelapang & Rak)"), "$storedFoodTotal $unitWord", Color(0xFFFFB74D))
                            ResStatLine(tr("   • In Settler Bags", "   • Dalam Beg Penduduk"), "$bagFoodTotal $unitWord", Color(0xFFA5D6A7))
                            ResStatLine(tr("🎒 Total Inventory Items", "🎒 Jumlah Barang Inventori"), "$totalAllBagItems $unitWord", Color(0xFF4FC3F7))
                        }

                        Text(
                            text = tr(
                                "Tap any resource to see who is carrying it:",
                                "Ketik mana-mana sumber untuk lihat siapa yang menyimpannya:"
                            ),
                            color = Color(0xFF9BB2A3),
                            fontSize = 10.sp
                        )

                        RESOURCE_CATEGORIES.forEach { cat ->
                            val catTotal = cat.items.sumOf { itemTotals[it] ?: 0 }
                            Text(
                                text = "${cat.title} ($catTotal)",
                                color = cat.color,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            cat.items.forEach { item ->
                                val qty = itemTotals[item] ?: 0
                                val isExpanded = expandedItem == item
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isExpanded) Color(0xFF1F3329) else Color(0xFF17241D))
                                        .border(
                                            1.dp,
                                            if (isExpanded) Color(0x66FFD166) else Color(0x22FFFFFF),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable(enabled = qty > 0) {
                                            expandedItem = if (isExpanded) null else item
                                        }
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${itemEmoji(item)} ${item.label}",
                                            color = if (qty > 0) Color.White else Color(0xFF6C7D73),
                                            fontSize = 12.sp,
                                            fontWeight = if (qty > 0) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "$qty",
                                                color = if (qty > 0) cat.color else Color(0xFF5D6D63),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (qty > 0) {
                                                Text(
                                                    text = if (isExpanded) "▲" else "▼",
                                                    color = Color(0xFF9BB2A3),
                                                    fontSize = 9.sp
                                                )
                                            }
                                        }
                                    }

                                    if (isExpanded && qty > 0) {
                                        val holders = living
                                            .filter { it.countItem(item) > 0 }
                                            .sortedByDescending { it.countItem(item) }
                                            .take(15)
                                        holders.forEach { h ->
                                            val hQty = h.countItem(item)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xAA101B15))
                                                    .clickable { onFocusSettler(h) }
                                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${h.displayName} • ${engine.getVillageName(h.villageId)}",
                                                    color = Color(0xFFE0EAE4),
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = "×$hQty  📍",
                                                    color = Color(0xFFFFD166),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(start = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        if (engine.villages.isEmpty()) {
                            Text(tr("No active settlements.", "Tiada penempatan aktif."), color = Color(0xFF9BB2A3), fontSize = 12.sp)
                        } else {
                            Text(
                                text = tr(
                                    "Tap a settlement to focus camera on its location:",
                                    "Ketik kampung untuk fokus kamera ke lokasi:"
                                ),
                                color = Color(0xFF9BB2A3),
                                fontSize = 10.sp
                            )
                            engine.villages.forEach { v ->
                                val members = living.filter { it.villageId == v.id }
                                val vStorFood = engine.structures
                                    .filter { it.villageId == v.id }
                                    .sumOf { it.storedFood }
                                val vBagFood = members.sumOf { it.totalFoodInBag() }
                                val vWood = members.sumOf { it.countItem(ItemType.KAYU) + it.countItem(ItemType.RANTING) }
                                val vStone = members.sumOf { it.countItem(ItemType.BATU_TAJAM) + it.countItem(ItemType.BATU_BULAT) }
                                val vClay = members.sumOf { it.countItem(ItemType.TANAH_LIAT) }
                                val vHerb = members.sumOf { it.countItem(ItemType.HERBA) }
                                val vMetal = members.sumOf { it.countItem(ItemType.BIJIH_LOGAM) }
                                val vBronze = members.sumOf { it.countItem(ItemType.ALAT_GANGSA) }
                                val vBoats = members.sumOf { it.countItem(ItemType.PERAHU_KAYU) }
                                val vTools = members.sumOf { s ->
                                    RESOURCE_CATEGORIES[3].items.sumOf { s.countItem(it) }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF17241D))
                                        .border(1.dp, Color(0x33FFD166), RoundedCornerShape(10.dp))
                                        .clickable { onJumpToVillage(v.centerX, v.centerY) }
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tr("🏕️ ${v.name} (${members.size} settlers)", "🏕️ ${v.name} (${members.size} settler)"),
                                            color = Color(0xFFFFD166),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        Text(tr("📍 Focus", "📍 Fokus"), color = Color(0xFF81C784), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Text(
                                        text = tr(
                                            "🍖 ${vStorFood + vBagFood} (Storage $vStorFood + Bags $vBagFood)",
                                            "🍖 ${vStorFood + vBagFood} (Stor $vStorFood + Beg $vBagFood)"
                                        ),
                                        color = Color(0xFFFFB74D),
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = tr(
                                            "🪵 Wood $vWood • 🪨 Stone $vStone • 🧱 Clay $vClay • 🌿 Herbs $vHerb",
                                            "🪵 Kayu $vWood • 🪨 Batu $vStone • 🧱 Liat $vClay • 🌿 Herba $vHerb"
                                        ),
                                        color = Color(0xFFE0EAE4),
                                        fontSize = 10.sp
                                    )
                                    Text(
                                        text = tr(
                                            "⛏️ Ore $vMetal • 🛠️ Tools $vTools • ⚔️ Bronze $vBronze • 🛶 Boats $vBoats",
                                            "⛏️ Bijih $vMetal • 🛠️ Alatan $vTools • ⚔️ Gangsa $vBronze • 🛶 Perahu $vBoats"
                                        ),
                                        color = Color(0xFF80DEEA),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        val topHolders = living
                            .map { s -> s to s.inventory.values.sum() }
                            .filter { it.second > 0 }
                            .sortedByDescending { it.second }
                            .take(25)

                        if (topHolders.isEmpty()) {
                            Text(
                                tr("No items in settler bags yet.", "Belum ada barang dalam beg penduduk."),
                                color = Color(0xFF9BB2A3),
                                fontSize = 12.sp
                            )
                        } else {
                            Text(
                                text = tr(
                                    "Top settlers carrying supplies & tools (tap to focus):",
                                    "Penduduk paling sarat bekalan & alatan (ketik untuk fokus):"
                                ),
                                color = Color(0xFF9BB2A3),
                                fontSize = 10.sp
                            )
                            topHolders.forEach { (s, totalQty) ->
                                val preview = s.inventory.entries
                                    .filter { it.value > 0 }
                                    .sortedByDescending { it.value }
                                    .take(5)
                                    .joinToString("  ") { "${itemEmoji(it.key)}${it.value}" }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF17241D))
                                        .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(8.dp))
                                        .clickable { onFocusSettler(s) }
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                        Text(
                                            text = "${s.displayName} (${engine.getVillageName(s.villageId)})",
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = preview,
                                            color = Color(0xFFB5C7BC),
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "$totalQty $unitWord 📍",
                                        color = Color(0xFFFFD166),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Close", "Tutup"), color = Color(0xFFFFD166), fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun ResTabPill(label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Color(0xFFE07A2F) else Color(0xFF1A2821))
            .border(1.dp, if (active) Color(0xFFFFD166) else Color(0x2AFFFFFF), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun ResStatLine(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color(0xFFB5C7BC), fontSize = 11.sp)
        Text(value, color = valueColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
