package com.muzrc.unscripted.engine

import java.security.SecureRandom
import kotlin.math.hypot
import kotlin.math.max

class SettlerBrain(private val rng: SecureRandom) {

    fun think(settler: Settler, world: WorldEngine) {
        if (!settler.isAlive) return
        if (settler.decisionCooldown > 0f) return

        // Kekalkan misi Hijrah atau Serbuan sehingga tiba
        if (settler.currentAction == ActionType.HIJRAH && settler.migrationTargetX >= 0f) {
            settler.targetX = settler.migrationTargetX
            settler.targetY = settler.migrationTargetY
            return
        }
        if (settler.currentAction == ActionType.SERBU && settler.targetStructureId != null) {
            return
        }
        if (settler.currentAction == ActionType.KARAVAN && settler.caravanTargetVillageId != null && settler.hunger < 85f && settler.thirst < 85f) {
            return
        }

        // Reset target lama bila buat keputusan baharu
        settler.targetNodeId = null
        settler.targetStructureId = null
        settler.targetWildlifeId = null
        settler.targetSettlerId = null

        // 0. Kanak-kanak kecil (< 8 tahun) sentiasa dekat ibu bapa / unggun api kampung
        if (settler.ageYears < 8f) {
            val parent = settler.parentIds.firstNotNullOfOrNull { pid -> world.settlers.firstOrNull { it.id == pid && it.isAlive } }
            val fire = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.UNGGUN_API), 40f)
            val anchorX = parent?.x ?: fire?.x ?: settler.x
            val anchorY = parent?.y ?: fire?.y ?: settler.y
            if (settler.hunger >= 60f) {
                if (!eatFromBag(settler, world)) {
                    val rack = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.JELAPANG, StructureType.RAK_SALAI), 34f)
                    if (rack != null && rack.storedFood > 0) {
                        settler.currentAction = ActionType.CARI_MAKAN
                        settler.targetStructureId = rack.id
                        settler.targetX = rack.x
                        settler.targetY = rack.y
                        settler.thoughtText = "Lapar, mengambil makanan di rak kem."
                        settler.decisionCooldown = 2.5f
                        return
                    }
                }
            }
            settler.currentAction = if (world.isNight()) ActionType.TIDUR else ActionType.BERSOSIAL
            settler.targetX = (anchorX + (rng.nextFloat() - 0.5f) * 3.5f).coerceIn(3f, world.gridSize - 4f)
            settler.targetY = (anchorY + (rng.nextFloat() - 0.5f) * 3.5f).coerceIn(3f, world.gridSize - 4f)
            settler.thoughtText = if (parent != null) "Bermain & belajar dekat ${parent.displayName}." else "Duduk selamat di kawasan kem."
            settler.decisionCooldown = 3.0f
            return
        }

        // 1A. Elak Kebakaran Padang (Wildfire) yang terlalu dekat
        val nearWildfire = world.wildfires.firstOrNull { hypot(it.x - settler.x, it.y - settler.y) < 6f }
        if (nearWildfire != null) {
            val dx = settler.x - nearWildfire.x
            val dy = settler.y - nearWildfire.y
            val d = max(0.5f, hypot(dx, dy))
            settler.currentAction = ActionType.LARI
            settler.targetX = (settler.x + (dx / d) * 12f).coerceIn(3f, world.gridSize - 4f)
            settler.targetY = (settler.y + (dy / d) * 12f).coerceIn(3f, world.gridSize - 4f)
            settler.thoughtText = "Api kebakaran padang! Menjauhkan diri segera!"
            settler.decisionCooldown = 2.0f
            return
        }

        // 1B. Keselamatan kritikal: elak pemangsa terlalu dekat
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

        // 2. Pengsan tenaga kosong atau malam tenang
        if (settler.energy <= 12f || (world.isNight() && settler.energy < 65f && settler.thirst < 75f && settler.hunger < 75f)) {
            val shelter = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.RUMAH_BATU, StructureType.PONDOK_KEKAL, StructureType.PONDOK_DAUN), 38f)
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
            val fireLaw = CraftRules.structureLaws.first { it.output == StructureType.UNGGUN_API }
            if (CraftRules.canBuild(settler, fireLaw, world.civStage)) {
                settler.currentAction = ActionType.BINA
                settler.targetX = settler.x
                settler.targetY = settler.y
                CraftRules.consumeForStructure(settler, fireLaw)
                world.spawnStructure(StructureType.UNGGUN_API, settler.x, settler.y, settler)
                settler.thoughtText = "Sejuk! Menyalakan unggun api dengan batu & ranting."
                settler.decisionCooldown = 3.0f
                return
            }
        }

        // 5. Sakit / Cedera (Luka Berdarah, Jangkitan, Bisa Ular, atau Kesihatan < 65%)
        if (settler.ailment != AilmentType.NONE || settler.health < 65f) {
            if (settler.countItem(ItemType.HERBA) > 0) {
                settler.removeItem(ItemType.HERBA, 1)
                settler.health = (settler.health + 30f).coerceAtMost(100f)
                val cured = settler.ailment
                settler.ailment = AilmentType.NONE
                settler.ailmentSeverity = 0f
                settler.thoughtText = if (cured != AilmentType.NONE) "Merawat ${cured.label} dengan Herba Hutan." else "Menggunakan Herba Hutan untuk pulihkan tenaga."
                settler.decisionCooldown = 2.5f
                return
            }
            val clinic = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.RUMAH_UBAT), 45f)
            if (clinic != null) {
                settler.currentAction = ActionType.RAWAT_DIRI
                settler.targetStructureId = clinic.id
                settler.targetX = clinic.x + (rng.nextFloat() - 0.5f) * 1.6f
                settler.targetY = clinic.y + (rng.nextFloat() - 0.5f) * 1.6f
                settler.thoughtText = "Mendapatkan rawatan herba di Rumah Tabib."
                settler.decisionCooldown = 2.8f
                return
            }
            val herbNode = world.findNearestResource(settler.x, settler.y, listOf(ResourceType.HERBA), 60f)
            if (herbNode != null) {
                settler.currentAction = ActionType.RAWAT_DIRI
                settler.targetNodeId = herbNode.id
                settler.targetX = herbNode.x
                settler.targetY = herbNode.y
                settler.thoughtText = "Perlu Herba Hutan untuk merawat ${if (settler.ailment != AilmentType.NONE) settler.ailment.label else "badan"}."
                settler.decisionCooldown = 2.5f
                return
            }
        }

        // 5B. Naluri Menolong (Caregiver): Settler Penyayang/Pemurah/Pasangan rawat rakan cedera
        if (settler.countItem(ItemType.HERBA) > 0 && (settler.traits.contains(Trait.PENYAYANG) || settler.traits.contains(Trait.PEMURAH) || settler.spouseId != null)) {
            val patient = world.settlers.firstOrNull { other ->
                other.id != settler.id &&
                    other.isAlive &&
                    other.villageId == settler.villageId &&
                    (other.ailment != AilmentType.NONE || other.health < 55f) &&
                    hypot(other.x - settler.x, other.y - settler.y) <= 28f
            }
            if (patient != null) {
                settler.currentAction = ActionType.RAWAT_RAKAN
                settler.targetSettlerId = patient.id
                settler.targetX = patient.x
                settler.targetY = patient.y
                settler.thoughtText = "Membawa Herba Hutan untuk merawat ${patient.displayName}!"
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
            // Semak petak tanaman masak dahulu
            val ripeFarm = world.structures.firstOrNull {
                it.type == StructureType.PETAK_TANAMAN && it.cropProgress >= 95f && hypot(it.x - settler.x, it.y - settler.y) <= 35f
            }
            if (ripeFarm != null) {
                settler.currentAction = ActionType.TANAM_TUAI
                settler.targetStructureId = ripeFarm.id
                settler.targetX = ripeFarm.x
                settler.targetY = ripeFarm.y
                settler.thoughtText = "Lapar — menuai hasil di Petak Tanaman!"
                settler.decisionCooldown = 2.5f
                return
            }
            val rack = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.JELAPANG, StructureType.RAK_SALAI), 44f)
            if (rack != null && rack.storedFood > 0) {
                settler.currentAction = ActionType.CARI_MAKAN
                settler.targetStructureId = rack.id
                settler.targetX = rack.x
                settler.targetY = rack.y
                settler.thoughtText = "Lapar (${settler.hunger.toInt()}%), ambil bekalan dari ${rack.type.label}."
                settler.decisionCooldown = 2.5f
                return
            }
            val berry = world.findNearestResource(settler.x, settler.y, listOf(ResourceType.SEMAK_BUAH), 65f)
            val prey = if (settler.ageYears >= world.config.adultAge && settler.countItem(ItemType.LEMBING) > 0 && settler.pregnancyTimer < 0f) {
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

        // 6B. Tradisi Pesta Unggun Api (Jika kampung sedang meraikan sesuatu & tidak kebuluran)
        val homeVillage = world.villages.firstOrNull { it.id == settler.villageId }
        if (homeVillage != null && homeVillage.festivalTimer > 0f && settler.hunger < 72f && settler.thirst < 72f) {
            val venue = world.findNearestStructure(homeVillage.centerX, homeVillage.centerY, listOf(StructureType.BALAI_AGUNG, StructureType.UNGGUN_API), 38f)
            if (venue != null) {
                settler.currentAction = ActionType.BERPESTA
                settler.targetStructureId = venue.id
                settler.targetX = venue.x + (rng.nextFloat() - 0.5f) * 4.8f
                settler.targetY = venue.y + (rng.nextFloat() - 0.5f) * 4.8f
                settler.thoughtText = "Meraikan ${homeVillage.festivalReason} di ${venue.type.label}!"
                settler.decisionCooldown = 3.5f
                return
            }
        }

        // 7. Zon Selesa -> Bounded Rationality + Weighted Chaos
        val candidates = mutableListOf<Pair<Int, () -> Unit>>()

        // A. Eksperimen Craft alat baharu (bonus jika dekat Bengkel Tukang)
        val nearWorkshop = world.countStructuresNear(settler.x, settler.y, StructureType.BENGKEL_TUKANG, 16f) > 0
        val craftable = CraftRules.craftLaws.filter { CraftRules.canCraft(settler, it, nearWorkshop) && settler.countItem(it.output) == 0 }
        if (craftable.isNotEmpty()) {
            val workshopBonus = if (nearWorkshop) 22 else 0
            val weight = (26 + workshopBonus + settler.iq / 2 + settler.curiosity.toInt() / 3).coerceAtLeast(10)
            candidates.add(weight to {
                val chosen = craftable[rng.nextInt(craftable.size)]
                CraftRules.consumeForCraft(settler, chosen)
                if (nearWorkshop && rng.nextInt(100) < 35) {
                    settler.addItem(chosen.output, 1) // Lebihan untuk barter di bengkel
                }
                settler.currentAction = ActionType.CIPTA_ALAT
                settler.thoughtText = if (nearWorkshop) "Menempa ${chosen.output.label} dengan pantas di Bengkel Tukang!" else "Berjaya mencipta ${chosen.output.label}!"
                settler.morale = (settler.morale + 10f).coerceAtMost(100f)
                world.onCraftDiscovered(settler, chosen)
                settler.decisionCooldown = 3.0f
            })
        }

        // B. Bina struktur penting (termasuk bangunan Era Pekan & Persekutuan)
        val buildable = CraftRules.structureLaws.filter { law ->
            CraftRules.canBuild(settler, law, world.civStage) &&
                world.countStructuresNear(settler.x, settler.y, law.output, 26f) < when (law.output) {
                    StructureType.UNGGUN_API -> 1
                    StructureType.RAK_SALAI -> 1
                    StructureType.PERIGI -> 1
                    StructureType.BENGKEL_TUKANG -> 1
                    StructureType.JELAPANG -> 1
                    StructureType.RUMAH_UBAT -> 1
                    StructureType.PASAR_BARTER -> 1
                    StructureType.BALAI_AGUNG -> 1
                    StructureType.MENARA_KAWAL -> 2
                    StructureType.JAMBATAN_KAYU -> 2
                    StructureType.PETAK_TANAMAN -> 3
                    StructureType.PAGAR_KAYU -> 3
                    StructureType.RUMAH_BATU -> 4
                    else -> 4
                }
        }
        if (buildable.isNotEmpty()) {
            val hasTierUpgrade = buildable.any { it.minStage.stageNumber >= 4 }
            val weight = (if (hasTierUpgrade) 48 else 36) + settler.iq / 2
            candidates.add(weight.coerceAtLeast(15) to {
                val tierPriority = buildable.filter { it.minStage.stageNumber >= 4 }
                val pool = if (tierPriority.isNotEmpty() && rng.nextInt(100) < 65) tierPriority else buildable
                val chosen = pool[rng.nextInt(pool.size)]
                settler.currentAction = ActionType.BINA
                if (chosen.output == StructureType.JAMBATAN_KAYU) {
                    val waterPt = world.findNearestWaterTile(settler.x, settler.y)
                    settler.targetX = waterPt.first.coerceIn(4f, world.gridSize - 5f)
                    settler.targetY = waterPt.second.coerceIn(4f, world.gridSize - 5f)
                } else {
                    settler.targetX = (settler.x + (rng.nextFloat() - 0.5f) * 5f).coerceIn(4f, world.gridSize - 5f)
                    settler.targetY = (settler.y + (rng.nextFloat() - 0.5f) * 5f).coerceIn(4f, world.gridSize - 5f)
                }
                CraftRules.consumeForStructure(settler, chosen)
                world.spawnStructure(chosen.output, settler.targetX, settler.targetY, settler)
                settler.thoughtText = "Membina ${chosen.output.label} untuk kemajuan kampung."
                settler.decisionCooldown = 3.5f
            })
        }

        // C. Jaga / Tuai Petak Tanaman yang sedia ada
        val farm = world.findNearestStructure(settler.x, settler.y, listOf(StructureType.PETAK_TANAMAN), 30f)
        if (farm != null && (farm.cropProgress >= 95f || settler.countItem(ItemType.CANGKUL) > 0)) {
            candidates.add(30 to {
                settler.currentAction = ActionType.TANAM_TUAI
                settler.targetStructureId = farm.id
                settler.targetX = farm.x
                settler.targetY = farm.y
                settler.thoughtText = if (farm.cropProgress >= 95f) "Menuai hasil tanaman matang!" else "Menggembur & menjaga Petak Tanaman."
                settler.decisionCooldown = 2.8f
            })
        }

        // D. Kumpul bahan alam
        val gatherWeight = if (settler.traits.contains(Trait.RAJIN)) 50 else if (settler.traits.contains(Trait.PEMALAS)) 15 else 34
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

        // E. Bersosial & Berbarter di Pasar Pekan, Balai Persekutuan atau Unggun Api
        val hub = world.findNearestStructure(
            settler.x, settler.y,
            listOf(StructureType.PASAR_BARTER, StructureType.BALAI_AGUNG, StructureType.UNGGUN_API),
            48f
        )
        if (hub != null) {
            val hubBonus = if (hub.type == StructureType.PASAR_BARTER || hub.type == StructureType.BALAI_AGUNG) 8 else 0
            val socialWeight = (if (settler.traits.contains(Trait.PEMURAH) || settler.traits.contains(Trait.PENYAYANG) || settler.isChief) 38 else 22) + hubBonus
            candidates.add(socialWeight to {
                settler.currentAction = if (hub.type == StructureType.PASAR_BARTER) ActionType.BARTER else ActionType.BERSOSIAL
                settler.targetStructureId = hub.id
                settler.targetX = hub.x + (rng.nextFloat() - 0.5f) * 4.2f
                settler.targetY = hub.y + (rng.nextFloat() - 0.5f) * 4.2f
                settler.thoughtText = when {
                    settler.isChief && hub.type == StructureType.BALAI_AGUNG -> "Mempengerusikan muafakat di Balai Persekutuan."
                    settler.isChief -> "Memantau keharmonian penduduk di ${hub.type.label}."
                    hub.type == StructureType.PASAR_BARTER -> "Menuju ke Pasar Pekan untuk berdagang & berbarter."
                    hub.type == StructureType.BALAI_AGUNG -> "Berkumpul menimba ilmu di Balai Persekutuan."
                    else -> "Berehat, berbual & berbarter di unggun api."
                }
                settler.decisionCooldown = 3.0f
            })
        }

        // E2. Tradisi Ziarah Pusara Leluhur / Ahli Klan
        val ancestorGrave = world.structures.firstOrNull { st ->
            st.type == StructureType.BATU_NISAN &&
                (st.clanName == settler.clanName || st.villageId == settler.villageId) &&
                hypot(st.x - settler.x, st.y - settler.y) <= 32f
        }
        if (ancestorGrave != null && settler.morale < 88f) {
            val ziarahWeight = if (settler.traits.contains(Trait.PENYAYANG)) 14 else 7
            candidates.add(ziarahWeight to {
                settler.currentAction = ActionType.ZIARAH
                settler.targetStructureId = ancestorGrave.id
                settler.targetX = ancestorGrave.x
                settler.targetY = ancestorGrave.y
                settler.thoughtText = "Menziarahi pusara ${ancestorGrave.inscription.ifBlank { "leluhur klan" }}."
                settler.decisionCooldown = 3.2f
            })
        }

        // F. Merantau / Meneroka
        val exploreWeight = (10 + settler.curiosity.toInt() / 3).coerceAtLeast(8)
        candidates.add(exploreWeight to {
            wander(settler, world)
            settler.decisionCooldown = 3.0f
        })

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
                // Kadang-kadang simpan benih liar dari buah yang dimakan!
                if (rng.nextInt(100) < 35 && settler.iq >= 42) {
                    settler.addItem(ItemType.BENIH, 1)
                }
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
                        settler.ailment = AilmentType.JANGKITAN
                        settler.ailmentSeverity = 40f
                        settler.thoughtText = "Terpaksa makan daging mentah — terkena jangkitan perut!"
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
        val isAdvancedEra = world.civStage.stageNumber >= CivStage.PEKAN.stageNumber
        val woodTarget = if (isAdvancedEra) 6 else 3
        val clayTarget = if (isAdvancedEra) 4 else 2
        val stoneTarget = if (isAdvancedEra) 4 else if (world.civStage.stageNumber >= CivStage.TUKANG.stageNumber) 3 else 0

        if (settler.countItem(ItemType.BATU_TAJAM) < 2) list.add(ResourceType.BATU_TAJAM)
        if (settler.countItem(ItemType.RANTING) < 3) list.add(ResourceType.RANTING)
        if (settler.countItem(ItemType.ROTAN) < 2) list.add(ResourceType.ROTAN)
        if (settler.countItem(ItemType.KAYU) < woodTarget) list.add(ResourceType.POKOK_BALAK)
        if (stoneTarget > 0 && settler.countItem(ItemType.BATU_BULAT) < stoneTarget && settler.iq >= 52) {
            list.add(ResourceType.BATU_BULAT)
        }
        if (settler.countItem(ItemType.TANAH_LIAT) < clayTarget && settler.iq >= 50) {
            list.add(ResourceType.TANAH_LIAT)
        }
        val herbTarget = if (isAdvancedEra && settler.iq >= 62) 3 else 2
        if (settler.countItem(ItemType.HERBA) < herbTarget && (isAdvancedEra || settler.traits.contains(Trait.PENYAYANG) || settler.traits.contains(Trait.PEMURAH))) {
            list.add(ResourceType.HERBA)
        }
        if (settler.totalFoodInBag() < 2) list.add(ResourceType.SEMAK_BUAH)
        if (list.isEmpty()) {
            list.addAll(listOf(ResourceType.POKOK_BALAK, ResourceType.BATU_BULAT, ResourceType.TANAH_LIAT, ResourceType.SEMAK_BUAH, ResourceType.ROTAN))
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
