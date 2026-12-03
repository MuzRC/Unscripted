package com.muzrc.unscripted.engine

import java.security.SecureRandom
import kotlin.math.hypot
import kotlin.math.max

class SettlerBrain(private val rng: SecureRandom) {

    fun think(settler: Settler, world: WorldEngine) {
        if (!settler.isAlive) return
        if (settler.decisionCooldown > 0f) return

        // Reset target lama bila buat keputusan baharu
        settler.targetNodeId = null
        settler.targetStructureId = null
        settler.targetWildlifeId = null

        // 1. Keselamatan kritikal: elak pemangsa terlalu dekat
        val nearPredator = world.findNearestPredator(settler.x, settler.y, 10f)
        if (nearPredator != null && !settler.traits.contains(Trait.BERANI)) {
            val dx = settler.x - nearPredator.x
            val dy = settler.y - nearPredator.y
            val dist = max(0.5f, hypot(dx, dy))
            settler.currentAction = ActionType.LARI
            settler.targetX = (settler.x + (dx / dist) * 14f).coerceIn(3f, world.gridSize - 4f)
            settler.targetY = (settler.y + (dy / dist) * 14f).coerceIn(3f, world.gridSize - 4f)
            settler.thoughtText = "Bahaya! Ada ${nearPredator.kind.label} menghampiri!"
            settler.decisionCooldown = 2.0f
            return
        }

        // 2. Pengsan tenaga kosong
        if (settler.energy <= 12f || (world.isNight() && settler.energy < 65f && settler.thirst < 75f && settler.hunger < 75f)) {
            val shelter = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.PONDOK_KEKAL, StructureType.PONDOK_DAUN), 35f)
            val fire = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.UNGGUN_API), 35f)
            val restSpot = shelter ?: fire
            settler.currentAction = ActionType.TIDUR
            if (restSpot != null) {
                settler.targetX = restSpot.x + (rng.nextFloat() - 0.5f) * 2.2f
                settler.targetY = restSpot.y + (rng.nextFloat() - 0.5f) * 2.2f
                settler.thoughtText = if (shelter != null) "Masuk berteduh & tidur dalam ${shelter.type.label}." else "Tidur dekat unggun api."
            } else {
                settler.targetX = settler.x
                settler.targetY = settler.y
                settler.thoughtText = "Terlalu letih, tidur di atas padang."
            }
            settler.decisionCooldown = 3.0f
            return
        }

        // 3. Dahaga kritikal (> 60%)
        if (settler.thirst >= 60f) {
            if (settler.countItem(ItemType.KENDI_AIR) > 0) {
                settler.thirst = (settler.thirst - 45f).coerceAtLeast(0f)
                settler.thoughtText = "Minum air bekalan dari Kendi Air."
                settler.decisionCooldown = 2.0f
                return
            }
            val well = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.PERIGI), 30f)
            if (well != null) {
                settler.currentAction = ActionType.CARI_AIR
                settler.targetX = well.x
                settler.targetY = well.y
                settler.targetStructureId = well.id
                settler.thoughtText = "Dahaga (${settler.thirst.toInt()}%), pergi minum di perigi."
                settler.decisionCooldown = 2.5f
                return
            }
            val waterPt = world.findNearestWaterTile(settler.x, settler.y)
            settler.currentAction = ActionType.CARI_AIR
            settler.targetX = waterPt.first
            settler.targetY = waterPt.second
            settler.thoughtText = "Dahaga (${settler.thirst.toInt()}%), berjalan ke tebing sungai."
            settler.decisionCooldown = 2.5f
            return
        }

        // 4. Kesejukan ekstrem (Suhu badan < 30)
        if (settler.bodyTemp < 30f) {
            val fire = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.UNGGUN_API), 45f)
            if (fire != null && fire.fuel > 5f) {
                settler.currentAction = ActionType.PANAS_BADAN
                settler.targetX = fire.x + (rng.nextFloat() - 0.5f) * 2.5f
                settler.targetY = fire.y + (rng.nextFloat() - 0.5f) * 2.5f
                settler.targetStructureId = fire.id
                settler.thoughtText = "Badan menggigil, mendekati unggun api."
                settler.decisionCooldown = 2.5f
                return
            }
            // Cuba bina unggun api jika ada bahan
            val fireLaw = CraftRules.structureLaws.first { it.output == StructureType.UNGGUN_API }
            if (CraftRules.canBuild(settler, fireLaw)) {
                settler.currentAction = ActionType.BINA
                settler.targetX = settler.x
                settler.targetY = settler.y
                settler.thoughtText = "Sejuk! Cuba nyalakan unggun api dengan batu & ranting."
                settler.decisionCooldown = 2.5f
                return
            }
        }

        // 5. Kesihatan rendah (< 65%) -> cari herba atau rawat diri
        if (settler.health < 65f) {
            if (settler.countItem(ItemType.HERBA) > 0) {
                settler.removeItem(ItemType.HERBA, 1)
                settler.health = (settler.health + 28f).coerceAtMost(100f)
                settler.thoughtText = "Menggunakan Herba Hutan untuk merawat tubuh."
                settler.decisionCooldown = 2.5f
                return
            }
            val herbNode = world.findNearestResource(settler.x, settler.y, listOf(ResourceType.HERBA), 55f)
            if (herbNode != null) {
                settler.currentAction = ActionType.RAWAT_DIRI
                settler.targetNodeId = herbNode.id
                settler.targetX = herbNode.x
                settler.targetY = herbNode.y
                settler.thoughtText = "Tubuh kurang sihat, mencari Herba Hutan."
                settler.decisionCooldown = 2.5f
                return
            }
        }

        // 6. Lapar (> 62%)
        if (settler.hunger >= 62f) {
            if (eatFromBag(settler, world)) {
                settler.decisionCooldown = 2.0f
                return
            }
            val rack = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.RAK_SALAI), 40f)
            if (rack != null && rack.storedFood > 0) {
                settler.currentAction = ActionType.CARI_MAKAN
                settler.targetStructureId = rack.id
                settler.targetX = rack.x
                settler.targetY = rack.y
                settler.thoughtText = "Lapar (${settler.hunger.toInt()}%), ambil makanan dari Rak Salai."
                settler.decisionCooldown = 2.5f
                return
            }
            // Pilih secara logik antara kutip buah atau memburu (jika ada senjata & dewasa)
            val berry = world.findNearestResource(settler.x, settler.y, listOf(ResourceType.SEMAK_BUAH), 65f)
            val prey = if (settler.ageYears >= world.config.adultAge && settler.countItem(ItemType.LEMBING) > 0) {
                world.findNearestPrey(settler.x, settler.y, 45f)
            } else null

            if (prey != null && (berry == null || rng.nextInt(100) < 55)) {
                settler.currentAction = ActionType.MEMBURU
                settler.targetWildlifeId = prey.id
                settler.targetX = prey.x
                settler.targetY = prey.y
                settler.thoughtText = "Memburu ${prey.kind.label} dengan lembing."
                settler.decisionCooldown = 2.5f
                return
            }
            if (berry != null) {
                settler.currentAction = ActionType.CARI_MAKAN
                settler.targetNodeId = berry.id
                settler.targetX = berry.x
                settler.targetY = berry.y
                settler.thoughtText = "Perut lapar, menuju ke semak buah liar."
                settler.decisionCooldown = 2.5f
                return
            }
        }

        // 7. Zon Selesa -> Bounded Rationality + Weighted Chaos (Crafting, Membina, Kumpul Bahan, Bersosial, Meneroka)
        val candidates = mutableListOf<Pair<Int, () -> Unit>>()

        // A. Eksperimen Craft alat baharu jika ada bahan
        val craftable = CraftRules.craftLaws.filter { CraftRules.canCraft(settler, it) && settler.countItem(it.output) == 0 }
        if (craftable.isNotEmpty()) {
            val weight = (25 + settler.iq / 2 + settler.curiosity.toInt() / 3).coerceAtLeast(10)
            candidates.add(weight to {
                val chosen = craftable[rng.nextInt(craftable.size)]
                CraftRules.consumeForCraft(settler, chosen)
                settler.currentAction = ActionType.CIPTA_ALAT
                settler.thoughtText = "Berjaya mencipta ${chosen.output.label}!"
                settler.morale = (settler.morale + 10f).coerceAtMost(100f)
                world.onCraftDiscovered(settler, chosen)
                settler.decisionCooldown = 3.0f
            })
        }

        // B. Bina struktur penting jika tiada berdekatan & ada bahan
        val buildable = CraftRules.structureLaws.filter { law ->
            CraftRules.canBuild(settler, law) &&
                world.countStructuresNear(settler.x, settler.y, law.output, 22f) < when (law.output) {
                    StructureType.UNGGUN_API -> 1
                    StructureType.RAK_SALAI -> 1
                    StructureType.PERIGI -> 1
                    else -> 4
                }
        }
        if (buildable.isNotEmpty()) {
            val weight = (35 + settler.iq / 2).coerceAtLeast(15)
            candidates.add(weight to {
                val chosen = buildable[rng.nextInt(buildable.size)]
                settler.currentAction = ActionType.BINA
                settler.targetX = (settler.x + (rng.nextFloat() - 0.5f) * 5f).coerceIn(4f, world.gridSize - 5f)
                settler.targetY = (settler.y + (rng.nextFloat() - 0.5f) * 5f).coerceIn(4f, world.gridSize - 5f)
                CraftRules.consumeForStructure(settler, chosen)
                world.spawnStructure(chosen.output, settler.targetX, settler.targetY, settler)
                settler.thoughtText = "Membina ${chosen.output.label} untuk keperluan kem."
                settler.decisionCooldown = 3.5f
            })
        }

        // C. Kumpul bahan alam (logik: cari apa yang kurang dalam beg)
        val gatherWeight = if (settler.traits.contains(Trait.RAJIN)) 50 else if (settler.traits.contains(Trait.PEMALAS)) 15 else 35
        candidates.add(gatherWeight to {
            val desiredTypes = pickDesiredResources(settler, world)
            val node = world.findNearestResource(settler.x, settler.y, desiredTypes, 60f)
            if (node != null) {
                settler.currentAction = if (node.type == ResourceType.POKOK_BALAK) ActionType.TEBANG_KAYU else ActionType.KUTIP_SUMBER
                settler.targetNodeId = node.id
                settler.targetX = node.x
                settler.targetY = node.y
                settler.thoughtText = "Mengumpul ${node.type.label} sebagai bekalan."
            } else {
                wander(settler, world)
            }
            settler.decisionCooldown = 2.5f
        })

        // D. Bersosial di unggun api (bantu bina hubungan & peniruan ilmu)
        val fire = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.UNGGUN_API), 45f)
        if (fire != null) {
            val socialWeight = if (settler.traits.contains(Trait.PEMURAH) || settler.traits.contains(Trait.PENYAYANG)) 35 else 20
            candidates.add(socialWeight to {
                settler.currentAction = ActionType.BERSOSIAL
                settler.targetStructureId = fire.id
                settler.targetX = fire.x + (rng.nextFloat() - 0.5f) * 4f
                settler.targetY = fire.y + (rng.nextFloat() - 0.5f) * 4f
                settler.thoughtText = "Berehat & berbual bersama penduduk di unggun api."
                settler.decisionCooldown = 3.0f
            })
        }

        // E. Merantau / Meneroka kawasan lapang
        val exploreWeight = (10 + settler.curiosity.toInt() / 3).coerceAtLeast(8)
        candidates.add(exploreWeight to {
            wander(settler, world)
            settler.decisionCooldown = 3.0f
        })

        // Weighted Chaos Roll menggunakan SecureRandom
        val totalWeight = candidates.sumOf { it.first }
        var roll = rng.nextInt(max(1, totalWeight))
        for ((w, action) in candidates) {
            roll -= w
            if (roll < 0) {
                action()
                return
            }
        }
        wander(settler, world)
    }

    private fun eatFromBag(settler: Settler, world: WorldEngine): Boolean {
        val hasFire = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.UNGGUN_API), 20f) != null
        return when {
            settler.removeItem(ItemType.DAGING_SALAI, 1) -> {
                settler.hunger = (settler.hunger - 55f).coerceAtLeast(0f)
                settler.morale = (settler.morale + 5f).coerceAtMost(100f)
                settler.thoughtText = "Menikmati Daging Salai yang berkhasiat."
                true
            }
            settler.removeItem(ItemType.BUAH, 1) -> {
                settler.hunger = (settler.hunger - 32f).coerceAtLeast(0f)
                settler.thirst = (settler.thirst - 8f).coerceAtLeast(0f)
                settler.thoughtText = "Memakan buah liar dari beg."
                true
            }
            settler.removeItem(ItemType.DAGING_MENTAH, 1) -> {
                if (hasFire) {
                    settler.hunger = (settler.hunger - 48f).coerceAtLeast(0f)
                    settler.thoughtText = "Memanggang dan memakan daging di unggun api."
                } else {
                    settler.hunger = (settler.hunger - 30f).coerceAtLeast(0f)
                    if (rng.nextInt(100) < 35) {
                        settler.health = (settler.health - 12f).coerceAtLeast(0f)
                        settler.thoughtText = "Terpaksa makan daging mentah — perut rasa memulas!"
                    } else {
                        settler.thoughtText = "Memakan daging mentah kerana terlalu lapar."
                    }
                }
                true
            }
            else -> false
        }
    }

    private fun pickDesiredResources(settler: Settler, world: WorldEngine): List<ResourceType> {
        val list = mutableListOf<ResourceType>()
        if (settler.countItem(ItemType.BATU_TAJAM) < 2) list.add(ResourceType.BATU_TAJAM)
        if (settler.countItem(ItemType.RANTING) < 3) list.add(ResourceType.RANTING)
        if (settler.countItem(ItemType.ROTAN) < 2) list.add(ResourceType.ROTAN)
        if (settler.countItem(ItemType.KAYU) < 3) list.add(ResourceType.POKOK_BALAK)
        if (settler.countItem(ItemType.TANAH_LIAT) < 2 && settler.iq >= 50) list.add(ResourceType.TANAH_LIAT)
        if (settler.totalFoodInBag() < 2) list.add(ResourceType.SEMAK_BUAH)
        if (list.isEmpty()) {
            list.addAll(listOf(ResourceType.POKOK_BALAK, ResourceType.SEMAK_BUAH, ResourceType.BATU_TAJAM, ResourceType.ROTAN))
        }
        return list
    }

    private fun wander(settler: Settler, world: WorldEngine) {
        val radius = 18f
        settler.currentAction = ActionType.MERANTAU
        settler.targetX = (settler.x + (rng.nextFloat() - 0.5f) * radius * 2f).coerceIn(4f, world.gridSize - 5f)
        settler.targetY = (settler.y + (rng.nextFloat() - 0.5f) * radius * 2f).coerceIn(4f, world.gridSize - 5f)
        settler.thoughtText = "Meneroka sekitar mencari peluang & sumber baharu."
    }
}
