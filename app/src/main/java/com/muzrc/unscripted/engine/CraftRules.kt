package com.muzrc.unscripted.engine

import com.muzrc.unscripted.i18n.trBg

enum class MaterialTag {
    TAJAM,
    PANJANG,
    MENGIKAT,
    MUDAH_TERBAKAR,
    PERCIKAN,
    MELINDUNG,
    BERAT_TUMPUL,
    BOLEH_BENTUK,
    PERUBATAN,
    MAKANAN,
    KULIT_TEBAT,
    LOGAM
}

data class CraftLaw(
    val output: ItemType,
    val requiredTags: Set<MaterialTag>,
    val ingredients: Map<ItemType, Int>,
    val minIq: Int,
    private val enDiscoveryNote: String,
    private val msDiscoveryNote: String
) {
    val discoveryNote: String get() = trBg(enDiscoveryNote, msDiscoveryNote)
}

data class StructureLaw(
    val output: StructureType,
    val ingredients: Map<ItemType, Int>,
    val minIq: Int,
    private val enDiscoveryNote: String,
    private val msDiscoveryNote: String,
    val minStage: CivStage = CivStage.NOMAD
) {
    val discoveryNote: String get() = trBg(enDiscoveryNote, msDiscoveryNote)
}

object CraftRules {

    val itemTags: Map<ItemType, Set<MaterialTag>> = mapOf(
        ItemType.BATU_TAJAM to setOf(MaterialTag.TAJAM, MaterialTag.PERCIKAN),
        ItemType.BATU_BULAT to setOf(MaterialTag.BERAT_TUMPUL),
        ItemType.KAYU to setOf(MaterialTag.PANJANG, MaterialTag.MUDAH_TERBAKAR),
        ItemType.RANTING to setOf(MaterialTag.MUDAH_TERBAKAR),
        ItemType.ROTAN to setOf(MaterialTag.MENGIKAT),
        ItemType.DEDAUN to setOf(MaterialTag.MELINDUNG),
        ItemType.RUMPUT_KERING to setOf(MaterialTag.MUDAH_TERBAKAR),
        ItemType.TANAH_LIAT to setOf(MaterialTag.BOLEH_BENTUK),
        ItemType.HERBA to setOf(MaterialTag.PERUBATAN),
        ItemType.KULIT to setOf(MaterialTag.KULIT_TEBAT, MaterialTag.MELINDUNG),
        ItemType.TULANG to setOf(MaterialTag.TAJAM),
        ItemType.BIJIH_LOGAM to setOf(MaterialTag.LOGAM, MaterialTag.BERAT_TUMPUL)
    )

    val craftLaws: List<CraftLaw> = listOf(
        CraftLaw(
            output = ItemType.KAPAK_BATU,
            requiredTags = setOf(MaterialTag.TAJAM, MaterialTag.PANJANG, MaterialTag.MENGIKAT),
            ingredients = mapOf(ItemType.BATU_TAJAM to 1, ItemType.KAYU to 1, ItemType.ROTAN to 1),
            minIq = 35,
            enDiscoveryNote = "bound a sharp stone to a wooden shaft with rattan to craft a Stone Axe",
            msDiscoveryNote = "mengikat batu tajam pada batang kayu dengan rotan lalu terhasil Kapak Batu"
        ),
        CraftLaw(
            output = ItemType.LEMBING,
            requiredTags = setOf(MaterialTag.TAJAM, MaterialTag.PANJANG, MaterialTag.MENGIKAT),
            ingredients = mapOf(ItemType.BATU_TAJAM to 1, ItemType.KAYU to 2, ItemType.ROTAN to 1),
            minIq = 40,
            enDiscoveryNote = "sharpened a wooden shaft with flint to forge a hunting Spear",
            msDiscoveryNote = "meruncingkan hujung kayu dengan batu tajam untuk mencipta Lembing pemburu"
        ),
        CraftLaw(
            output = ItemType.PISAU_BATU,
            requiredTags = setOf(MaterialTag.TAJAM, MaterialTag.MENGIKAT),
            ingredients = mapOf(ItemType.BATU_TAJAM to 1, ItemType.ROTAN to 1),
            minIq = 30,
            enDiscoveryNote = "wrapped rattan around sharp flint to create a Stone Knife",
            msDiscoveryNote = "membalut pangkal batu tajam untuk dijadikan Pisau Batu"
        ),
        CraftLaw(
            output = ItemType.TUKUL_BATU,
            requiredTags = setOf(MaterialTag.BERAT_TUMPUL, MaterialTag.PANJANG, MaterialTag.MENGIKAT),
            ingredients = mapOf(ItemType.BATU_BULAT to 1, ItemType.KAYU to 1, ItemType.ROTAN to 1),
            minIq = 45,
            enDiscoveryNote = "lashed a heavy stone to a handle to craft a Stone Hammer",
            msDiscoveryNote = "mengikat batu berat pada kayu untuk mencipta Tukul Batu"
        ),
        CraftLaw(
            output = ItemType.CANGKUL,
            requiredTags = setOf(MaterialTag.TAJAM, MaterialTag.PANJANG, MaterialTag.MENGIKAT),
            ingredients = mapOf(ItemType.BATU_TAJAM to 1, ItemType.KAYU to 1, ItemType.ROTAN to 1),
            minIq = 48,
            enDiscoveryNote = "mounted a flat stone across a wooden handle to fashion a Primitive Hoe",
            msDiscoveryNote = "memasang batu pipih secara melintang pada kayu untuk mencipta Cangkul Primitif"
        ),
        CraftLaw(
            output = ItemType.OBOR_API,
            requiredTags = setOf(MaterialTag.PANJANG, MaterialTag.MUDAH_TERBAKAR),
            ingredients = mapOf(ItemType.KAYU to 1, ItemType.RUMPUT_KERING to 1),
            minIq = 40,
            enDiscoveryNote = "wound dry grass onto wood to craft a Fire Torch to light the night",
            msDiscoveryNote = "membelit rumput kering pada kayu menjadi Obor Api untuk menerangi malam"
        ),
        CraftLaw(
            output = ItemType.PERIUK_TANAH,
            requiredTags = setOf(MaterialTag.BOLEH_BENTUK),
            ingredients = mapOf(ItemType.TANAH_LIAT to 2),
            minIq = 65,
            enDiscoveryNote = "fired shaped clay beside hot embers until it hardened into a Clay Pot",
            msDiscoveryNote = "membakar tanah liat di tepi bara api sehingga keras menjadi Periuk Tanah"
        ),
        CraftLaw(
            output = ItemType.KENDI_AIR,
            requiredTags = setOf(MaterialTag.BOLEH_BENTUK),
            ingredients = mapOf(ItemType.TANAH_LIAT to 2, ItemType.ROTAN to 1),
            minIq = 60,
            enDiscoveryNote = "molded clay into a sturdy Water Flask for long journeys",
            msDiscoveryNote = "membentuk tanah liat menjadi Kendi Air untuk bekalan merantau"
        ),
        CraftLaw(
            output = ItemType.PAKAIAN_KULIT,
            requiredTags = setOf(MaterialTag.KULIT_TEBAT, MaterialTag.MENGIKAT),
            ingredients = mapOf(ItemType.KULIT to 2, ItemType.ROTAN to 1),
            minIq = 50,
            enDiscoveryNote = "stitched animal hides into an insulating Hide Coat against the cold",
            msDiscoveryNote = "menjahit kulit haiwan menjadi Pakaian Kulit penebat sejuk"
        ),
        CraftLaw(
            output = ItemType.PERAHU_KAYU,
            requiredTags = setOf(MaterialTag.PANJANG, MaterialTag.MENGIKAT),
            ingredients = mapOf(ItemType.KAYU to 3, ItemType.ROTAN to 2),
            minIq = 52,
            enDiscoveryNote = "hollowed timber and tied rattan outriggers into a Wooden Boat for river sailing",
            msDiscoveryNote = "menebuk balak dan mengikat cadik rotan menjadi Perahu Kayu untuk belayar di sungai"
        ),
        CraftLaw(
            output = ItemType.ALAT_GANGSA,
            requiredTags = setOf(MaterialTag.LOGAM, MaterialTag.PANJANG),
            ingredients = mapOf(ItemType.BIJIH_LOGAM to 2, ItemType.KAYU to 1, ItemType.RANTING to 1),
            minIq = 68,
            enDiscoveryNote = "smelted metal ore over roaring embers to forge a keen Bronze Tool",
            msDiscoveryNote = "melebur bijih logam di bara api hingga tercipta Alat Gangsa yang tajam dan ampuh"
        ),
        CraftLaw(
            output = ItemType.SENJATA_BESI,
            requiredTags = setOf(MaterialTag.LOGAM, MaterialTag.PANJANG),
            ingredients = mapOf(ItemType.BIJIH_LOGAM to 3, ItemType.KAYU to 1, ItemType.RANTING to 2),
            minIq = 74,
            enDiscoveryNote = "forged glowing iron ore in the smelter to create a mighty Iron Weapon",
            msDiscoveryNote = "menempa bijih besi membara di relau hingga melahirkan Senjata Besi paling perkasa"
        )
    )

    val structureLaws: List<StructureLaw> = listOf(
        StructureLaw(
            output = StructureType.UNGGUN_API,
            ingredients = mapOf(ItemType.RANTING to 2, ItemType.BATU_TAJAM to 1),
            minIq = 30,
            enDiscoveryNote = "struck sharp stone beside dry twigs to ignite the first Campfire",
            msDiscoveryNote = "menggesel batu tajam berhampiran ranting kering hingga menyalakan Unggun Api pertama"
        ),
        StructureLaw(
            output = StructureType.PONDOK_DAUN,
            ingredients = mapOf(ItemType.KAYU to 2, ItemType.DEDAUN to 2, ItemType.ROTAN to 1),
            minIq = 35,
            enDiscoveryNote = "raised a Leaf Hut as shelter from heavy rain and scorching sun",
            msDiscoveryNote = "mendirikan Pondok Daun sebagai teduhan dari hujan dan terik matahari"
        ),
        StructureLaw(
            output = StructureType.PONDOK_KEKAL,
            ingredients = mapOf(ItemType.KAYU to 4, ItemType.TANAH_LIAT to 2, ItemType.DEDAUN to 2),
            minIq = 55,
            enDiscoveryNote = "built a sturdy Family Cabin from timber and packed clay",
            msDiscoveryNote = "membina Pondok Keluarga kukuh daripada balak dan tanah liat"
        ),
        StructureLaw(
            output = StructureType.RAK_SALAI,
            ingredients = mapOf(ItemType.KAYU to 2, ItemType.ROTAN to 1),
            minIq = 48,
            enDiscoveryNote = "constructed a Smokehouse & Rack to preserve food for droughts",
            msDiscoveryNote = "membina Rak Salai & Stor untuk mengawet makanan menghadapi kemarau"
        ),
        StructureLaw(
            output = StructureType.PETAK_TANAMAN,
            ingredients = mapOf(ItemType.KAYU to 1, ItemType.BENIH to 1),
            minIq = 44,
            enDiscoveryNote = "tilled the earth and sowed wild seeds to establish the first Crop Plot",
            msDiscoveryNote = "menggembur tanah dan menyemai benih liar hingga lahir Petak Tanaman pertama"
        ),
        StructureLaw(
            output = StructureType.PAGAR_KAYU,
            ingredients = mapOf(ItemType.KAYU to 2, ItemType.ROTAN to 1),
            minIq = 38,
            enDiscoveryNote = "drove a fortified Wooden Palisade around the settlement to hold back night predators",
            msDiscoveryNote = "memacakkan Pagar Pancang berkubu mengelilingi kampung untuk menahan pemangsa malam"
        ),
        StructureLaw(
            output = StructureType.SEMAIAN_POKOK,
            ingredients = mapOf(ItemType.ANAK_POKOK to 1),
            minIq = 52,
            enDiscoveryNote = "was inspired to replant timber saplings on open land to renew the forest",
            msDiscoveryNote = "mendapat ilham menanam semula anak pokok balak di tanah lapang demi kelangsungan hutan"
        ),
        StructureLaw(
            output = StructureType.JAMBATAN_KAYU,
            ingredients = mapOf(ItemType.KAYU to 2, ItemType.ROTAN to 1),
            minIq = 48,
            enDiscoveryNote = "began laying Wooden Bridge segments across the river to connect both banks",
            msDiscoveryNote = "mula menyusun segmen Jambatan Kayu merentas sungai untuk menghubungkan kedua-dua tebing"
        ),
        StructureLaw(
            output = StructureType.BENGKEL_TUKANG,
            ingredients = mapOf(ItemType.KAYU to 3, ItemType.BATU_BULAT to 2, ItemType.TANAH_LIAT to 2),
            minIq = 58,
            enDiscoveryNote = "built an Artisan Workshop dedicated to accelerating tool and weapon crafting",
            msDiscoveryNote = "membina Bengkel Tukang khusus untuk mempercepat penghasilan senjata dan alatan"
        ),
        StructureLaw(
            output = StructureType.PERIGI,
            ingredients = mapOf(ItemType.BATU_BULAT to 3, ItemType.TANAH_LIAT to 2),
            minIq = 68,
            enDiscoveryNote = "dug a stone-lined Stone Well as a lifeline of water during dry seasons",
            msDiscoveryNote = "menggali Takungan Perigi batu sebagai penyelamat air musim kering"
        ),
        // --- ERA PEKAN MAKMUR (TAHAP 4+) ---
        StructureLaw(
            output = StructureType.JELAPANG,
            ingredients = mapOf(ItemType.KAYU to 5, ItemType.TANAH_LIAT to 3, ItemType.ROTAN to 2),
            minIq = 60,
            enDiscoveryNote = "raised a stone-pillared Grand Granary to store abundant town provisions",
            msDiscoveryNote = "mendirikan Jelapang Besar bertiang batu untuk menyimpan bekalan makanan pekan",
            minStage = CivStage.PEKAN
        ),
        StructureLaw(
            output = StructureType.RUMAH_BATU,
            ingredients = mapOf(ItemType.BATU_BULAT to 4, ItemType.TANAH_LIAT to 3, ItemType.KAYU to 3),
            minIq = 62,
            enDiscoveryNote = "laid stone and clay masonry to build a fire- and storm-resistant Stone House",
            msDiscoveryNote = "menyusun batu dan tanah liat membina Rumah Batu yang kalis api dan ribut",
            minStage = CivStage.PEKAN
        ),
        StructureLaw(
            output = StructureType.RUMAH_AGAM,
            ingredients = mapOf(ItemType.BATU_BULAT to 4, ItemType.TANAH_LIAT to 3, ItemType.KAYU to 4),
            minIq = 74,
            enDiscoveryNote = "upgraded a residence into a grand two-story Noble Manor",
            msDiscoveryNote = "menaik taraf kediaman menjadi Rumah Bangsawan bertingkat yang mewah dan megah",
            minStage = CivStage.PEKAN
        ),
        StructureLaw(
            output = StructureType.PASAR_BARTER,
            ingredients = mapOf(ItemType.KAYU to 4, ItemType.DEDAUN to 2, ItemType.ROTAN to 2),
            minIq = 64,
            enDiscoveryNote = "opened a canopied Barter Market as a hub for trade and visiting caravans",
            msDiscoveryNote = "membuka Pasar Pekan berkanopi sebagai pusat barter dan pertemuan karavan dagang",
            minStage = CivStage.PEKAN
        ),
        StructureLaw(
            output = StructureType.RUMAH_UBAT,
            ingredients = mapOf(ItemType.KAYU to 3, ItemType.TANAH_LIAT to 2, ItemType.HERBA to 3),
            minIq = 66,
            enDiscoveryNote = "established an herbal Healer's Clinic to treat the injured and curb outbreaks",
            msDiscoveryNote = "menubuhkan Rumah Tabib herba untuk merawat penduduk cedera dan mengekang wabak",
            minStage = CivStage.PEKAN
        ),
        // --- ERA PERSEKUTUAN PENEMPATAN (TAHAP 5) ---
        StructureLaw(
            output = StructureType.MENARA_KAWAL,
            ingredients = mapOf(ItemType.KAYU to 5, ItemType.BATU_BULAT to 3, ItemType.ROTAN to 2),
            minIq = 68,
            enDiscoveryNote = "erected a beacon-lit Watchtower to guard the federation frontier",
            msDiscoveryNote = "mendirikan Menara Kawalan bersuar tinggi bagi melindungi sempadan persekutuan",
            minStage = CivStage.PERSEKUTUAN
        ),
        StructureLaw(
            output = StructureType.BALAI_AGUNG,
            ingredients = mapOf(ItemType.KAYU to 6, ItemType.BATU_BULAT to 4, ItemType.TANAH_LIAT to 4),
            minIq = 75,
            enDiscoveryNote = "completed a majestic Grand Hall as a center of learning, counsel, and feasts",
            msDiscoveryNote = "menyiapkan Balai Persekutuan yang megah sebagai pusat ilmu, muafakat dan perayaan",
            minStage = CivStage.PERSEKUTUAN
        ),
        StructureLaw(
            output = StructureType.JETI_KAYU,
            ingredients = mapOf(ItemType.KAYU to 3, ItemType.ROTAN to 2),
            minIq = 50,
            enDiscoveryNote = "constructed a River Jetty along the bank for boats to moor and sail smoothly",
            msDiscoveryNote = "membina Jeti Sungai di tebing untuk perahu berlabuh dan melancarkan pelayaran",
            minStage = CivStage.KAMPUNG
        ),
        StructureLaw(
            output = StructureType.PONDOK_SINGGAH,
            ingredients = mapOf(ItemType.KAYU to 2, ItemType.DEDAUN to 2, ItemType.ROTAN to 1),
            minIq = 46,
            enDiscoveryNote = "built a roadside Waystation along distant trails for resting traders & explorers",
            msDiscoveryNote = "mendirikan Pondok Singgah di laluan perantauan sebagai tempat rehat pedagang & peneroka",
            minStage = CivStage.KAMPUNG
        ),
        // --- ERA BAHARU (TAHAP 6..10+) ---
        StructureLaw(
            output = StructureType.RELAU_GANGSA,
            ingredients = mapOf(ItemType.BATU_BULAT to 4, ItemType.TANAH_LIAT to 3, ItemType.BIJIH_LOGAM to 2),
            minIq = 66,
            enDiscoveryNote = "built a high-heat Bronze Smelter to refine metal ore and forge superior weapons",
            msDiscoveryNote = "membina Relau Gangsa bersuhu tinggi untuk melebur bijih logam dan menempa senjata unggul",
            minStage = CivStage.ZAMAN_GANGSA
        ),
        StructureLaw(
            output = StructureType.ISTANA_DIRAJA,
            ingredients = mapOf(ItemType.BATU_BULAT to 6, ItemType.KAYU to 6, ItemType.TANAH_LIAT to 4),
            minIq = 72,
            enDiscoveryNote = "erected a golden-domed Royal Palace as the seat of sovereign authority",
            msDiscoveryNote = "mendirikan Istana Diraja berkubah emas sebagai pusat kedaulatan kerajaan",
            minStage = CivStage.KERAJAAN_BERDAULAT
        ),
        StructureLaw(
            output = StructureType.KOTA_KUBU,
            ingredients = mapOf(ItemType.BATU_BULAT to 6, ItemType.KAYU to 4, ItemType.BIJIH_LOGAM to 2),
            minIq = 70,
            enDiscoveryNote = "built a formidable Stone Fortress that keeps predators and raiders far from the borders",
            msDiscoveryNote = "membina Kota Kubu Batu perkasa yang menghalau pemangsa dan penceroboh jauh dari sempadan",
            minStage = CivStage.ZAMAN_BESI
        ),
        StructureLaw(
            output = StructureType.MENARA_ILMU,
            ingredients = mapOf(ItemType.BATU_BULAT to 5, ItemType.KAYU to 5, ItemType.TANAH_LIAT to 4),
            minIq = 78,
            enDiscoveryNote = "raised a Tower of Knowledge as a beacon of wisdom nurturing brighter generations",
            msDiscoveryNote = "mendirikan Menara Ilmu & Pustaka sebagai mercu kecendekiaan dan melahirkan generasi bijaksana",
            minStage = CivStage.EMPAYAR_NUSANTARA
        ),
        StructureLaw(
            output = StructureType.MONUMEN_DINASTI,
            ingredients = mapOf(ItemType.BATU_BULAT to 6, ItemType.BIJIH_LOGAM to 3, ItemType.KAYU to 4),
            minIq = 76,
            enDiscoveryNote = "carved a gilded Dynasty Monument to immortalize the ruling house in history",
            msDiscoveryNote = "memahat Monumen Dinasti emas untuk mengabadikan kegemilangan wangsa di peta sejarah",
            minStage = CivStage.ERA_DINASTI
        )
    )

    private val rawMaterialPool: List<ItemType> = listOf(
        ItemType.KAYU, ItemType.RANTING, ItemType.DEDAUN, ItemType.ROTAN,
        ItemType.RUMPUT_KERING, ItemType.BUAH, ItemType.DAGING_MENTAH, ItemType.DAGING_SALAI,
        ItemType.HERBA, ItemType.BATU_TAJAM, ItemType.BATU_BULAT, ItemType.TANAH_LIAT,
        ItemType.KULIT, ItemType.TULANG, ItemType.BENIH, ItemType.ANAK_POKOK, ItemType.BIJIH_LOGAM
    )

    private fun fallbackTagFor(preferred: ItemType, allowedTags: Set<MaterialTag>?): MaterialTag? {
        val tags = itemTags[preferred] ?: return null
        if (allowedTags != null) {
            return tags.firstOrNull { it in allowedTags }
        }
        return when (preferred) {
            ItemType.BATU_TAJAM -> MaterialTag.TAJAM
            ItemType.BATU_BULAT -> MaterialTag.BERAT_TUMPUL
            ItemType.KAYU -> MaterialTag.PANJANG
            ItemType.RANTING, ItemType.RUMPUT_KERING -> MaterialTag.MUDAH_TERBAKAR
            ItemType.ROTAN -> MaterialTag.MENGIKAT
            ItemType.DEDAUN -> MaterialTag.MELINDUNG
            ItemType.TANAH_LIAT -> MaterialTag.BOLEH_BENTUK
            ItemType.HERBA -> MaterialTag.PERUBATAN
            ItemType.KULIT -> MaterialTag.KULIT_TEBAT
            ItemType.BIJIH_LOGAM -> MaterialTag.LOGAM
            else -> null
        }
    }

    private fun resolveIngredientsByTags(
        settler: Settler,
        ingredients: Map<ItemType, Int>,
        allowedTags: Set<MaterialTag>? = null
    ): Map<ItemType, Int>? {
        val tempInv = HashMap<ItemType, Int>(settler.inventory)
        val deductions = LinkedHashMap<ItemType, Int>()
        for ((preferred, qty) in ingredients) {
            var need = qty
            if (need <= 0) continue
            val havePref = tempInv[preferred] ?: 0
            if (havePref > 0) {
                val take = minOf(need, havePref)
                tempInv[preferred] = havePref - take
                deductions[preferred] = (deductions[preferred] ?: 0) + take
                need -= take
            }
            if (need > 0) {
                val tag = fallbackTagFor(preferred, allowedTags)
                if (tag != null) {
                    for (candidate in rawMaterialPool) {
                        if (candidate == preferred) continue
                        val haveCand = tempInv[candidate] ?: 0
                        if (haveCand <= 0) continue
                        if (tag in (itemTags[candidate] ?: emptySet())) {
                            val take = minOf(need, haveCand)
                            tempInv[candidate] = haveCand - take
                            deductions[candidate] = (deductions[candidate] ?: 0) + take
                            need -= take
                            if (need == 0) break
                        }
                    }
                }
            }
            if (need > 0) return null
        }
        return deductions
    }

    fun canCraft(settler: Settler, law: CraftLaw, nearWorkshop: Boolean = false): Boolean {
        val effectiveMinIq = if (nearWorkshop) (law.minIq - 12).coerceAtLeast(20) else law.minIq
        if (settler.iq < effectiveMinIq && !settler.knownCrafts.contains(law.output)) return false
        return resolveIngredientsByTags(settler, law.ingredients, law.requiredTags) != null
    }

    /**
     * Binaan organik tanpa sekatan kunci era (minStage): terbuka terus mengikut IQ/ilmu & bahan fizikal sebenar.
     */
    fun canBuild(settler: Settler, law: StructureLaw, @Suppress("UNUSED_PARAMETER") currentStage: CivStage = CivStage.ERA_DINASTI): Boolean {
        if (settler.iq < law.minIq && !settler.knownStructures.contains(law.output)) return false
        return resolveIngredientsByTags(settler, law.ingredients) != null
    }

    fun consumeForCraft(settler: Settler, law: CraftLaw) {
        val plan = resolveIngredientsByTags(settler, law.ingredients, law.requiredTags) ?: law.ingredients
        plan.forEach { (item, qty) -> settler.removeItem(item, qty) }
        settler.addItem(law.output, 1)
        settler.knownCrafts.add(law.output)
        settler.craftsCreated += 1
    }

    fun consumeForStructure(settler: Settler, law: StructureLaw) {
        val plan = resolveIngredientsByTags(settler, law.ingredients) ?: law.ingredients
        plan.forEach { (item, qty) -> settler.removeItem(item, qty) }
        settler.knownStructures.add(law.output)
    }

    /**
     * Kiraan Nilai Subjektif untuk Sistem Barter (Need-Surplus Utility Swap).
     * Barang tiada harga tetap; bergantung pada lapar, sakit, senjata, & sifat Tamak.
     */
    fun subjectiveItemValue(settler: Settler, item: ItemType, isOwnedBySettler: Boolean): Float {
        val base = when (item) {
            ItemType.DAGING_SALAI -> 30f + settler.hunger * 0.85f
            ItemType.BUAH, ItemType.DAGING_MENTAH -> 18f + settler.hunger * 0.65f
            ItemType.HERBA -> if (settler.ailment != AilmentType.NONE || settler.health < 70f) 90f else 22f
            ItemType.LEMBING -> if (settler.countItem(ItemType.LEMBING) == 0) 78f else 20f
            ItemType.KAPAK_BATU -> if (settler.countItem(ItemType.KAPAK_BATU) == 0) 75f else 18f
            ItemType.CANGKUL -> if (settler.countItem(ItemType.CANGKUL) == 0) 65f else 18f
            ItemType.PAKAIAN_KULIT -> if (settler.countItem(ItemType.PAKAIAN_KULIT) == 0 && settler.bodyTemp < 38f) 85f else 25f
            ItemType.KENDI_AIR -> if (settler.countItem(ItemType.KENDI_AIR) == 0) 60f else 15f
            ItemType.SENJATA_BESI -> if (settler.countItem(ItemType.SENJATA_BESI) == 0) 135f else 45f
            ItemType.ALAT_GANGSA -> if (settler.countItem(ItemType.ALAT_GANGSA) == 0) 110f else 35f
            ItemType.BIJIH_LOGAM -> 65f
            ItemType.PERAHU_KAYU -> if (settler.countItem(ItemType.PERAHU_KAYU) == 0) 75f else 20f
            else -> 15f
        }
        val qty = settler.countItem(item)
        val surplusDiscount = if (isOwnedBySettler && qty >= 2) 0.48f else 1.0f
        val hoarderBias = if (isOwnedBySettler && settler.traits.contains(Trait.TAMAK) && settler.hunger < 85f) 2.0f else 1.0f
        return base * surplusDiscount * hoarderBias
    }
}
