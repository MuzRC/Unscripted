package com.muzrc.unscripted.engine

import com.muzrc.unscripted.i18n.trBg
import kotlin.math.hypot
import kotlin.math.max

class SettlerBrain(private val rng: FastRng) {
    companion object {
        private val LIST_UNGGUN = listOf(StructureType.UNGGUN_API)
        private val LIST_PERIGI = listOf(StructureType.PERIGI)
        private val LIST_CLINIC = listOf(StructureType.RUMAH_UBAT)
        private val LIST_STORAGE = listOf(StructureType.JELAPANG, StructureType.RAK_SALAI)
        private val LIST_SHELTER = listOf(
            StructureType.RUMAH_AGAM, StructureType.RUMAH_BATU,
            StructureType.PONDOK_KEKAL, StructureType.PONDOK_DAUN
        )
        private val LIST_SHELTER_WAYSTATION = listOf(
            StructureType.RUMAH_AGAM, StructureType.RUMAH_BATU,
            StructureType.PONDOK_KEKAL, StructureType.PONDOK_DAUN, StructureType.PONDOK_SINGGAH
        )
        private val LIST_BERRY = listOf(ResourceType.SEMAK_BUAH)
        private val LIST_HERB = listOf(ResourceType.HERBA)
        private val LIST_FESTIVAL_VENUE = listOf(StructureType.BALAI_AGUNG, StructureType.UNGGUN_API)
        private val LIST_FARM = listOf(StructureType.PETAK_TANAMAN)
        private val LIST_HUB = listOf(
            StructureType.ISTANA_DIRAJA, StructureType.MENARA_ILMU,
            StructureType.PASAR_BARTER, StructureType.BALAI_AGUNG, StructureType.UNGGUN_API
        )
        private val LIST_HIGH_HUB = listOf(
            StructureType.PASAR_BARTER, StructureType.BALAI_AGUNG,
            StructureType.ISTANA_DIRAJA, StructureType.MENARA_ILMU
        )
        private val LIST_UPGRADE_HOUSES = listOf(
            StructureType.RUMAH_AGAM, StructureType.RUMAH_BATU, StructureType.PONDOK_KEKAL
        )
    }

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
        if (settler.currentAction == ActionType.EKSPEDISI && settler.expeditionSiteId != null && settler.health > 35f && settler.hunger < 88f && settler.thirst < 88f) {
            val site = world.mysterySites.firstOrNull { it.id == settler.expeditionSiteId && !it.discovered }
            if (site != null) {
                settler.targetX = site.x
                settler.targetY = site.y
                return
            } else {
                settler.expeditionSiteId = null
            }
        }
        if (settler.currentAction == ActionType.SERANG_SARANG && settler.targetDenId != null && settler.health > 40f && settler.hunger < 85f) {
            val den = world.predatorDens.firstOrNull { it.id == settler.targetDenId }
            if (den != null) {
                settler.targetX = den.x
                settler.targetY = den.y
                return
            } else {
                settler.targetDenId = null
            }
        }

        // Reset target lama bila buat keputusan baharu
        settler.targetNodeId = null
        settler.targetStructureId = null
        settler.targetWildlifeId = null
        settler.targetSettlerId = null
        settler.targetDenId = null

        // 0. Kanak-kanak kecil (< 8 tahun): selamatkan diri, minum air, makan, rawat & sentiasa rapat dengan ibu bapa
        if (settler.ageYears < 8f) {
            val parents = settler.parentIds.mapNotNull { pid -> world.findSettlerById(pid) }
            val mother = parents.firstOrNull { it.gender == Gender.PEREMPUAN }
            val primaryParent = mother ?: parents.firstOrNull()
            val fire = world.findNearestStructure(settler.x, settler.y, LIST_UNGGUN, 42f)
            val shelter = world.findNearestStructure(settler.x, settler.y, LIST_SHELTER, 42f)
            val anchorX = primaryParent?.x ?: shelter?.x ?: fire?.x ?: settler.x
            val anchorY = primaryParent?.y ?: shelter?.y ?: fire?.y ?: settler.y

            // 0A. Elak kebakaran padang
            val childWildfire = world.wildfires.firstOrNull { hypot(it.x - settler.x, it.y - settler.y) < 7f }
            if (childWildfire != null) {
                val dx = settler.x - childWildfire.x
                val dy = settler.y - childWildfire.y
                val d = max(0.5f, hypot(dx, dy))
                settler.currentAction = ActionType.LARI
                settler.targetX = (settler.x + (dx / d) * 13f).coerceIn(3f, world.gridSize - 4f)
                settler.targetY = (settler.y + (dy / d) * 13f).coerceIn(3f, world.gridSize - 4f)
                settler.thoughtText = trBg("Wildfire raging! Running to safety!", "Api marak! Lari ke tempat selamat!")
                settler.decisionCooldown = 1.8f
                return
            }

            // 0B. Lari dari pemangsa malam menuju ke arah ibu bapa / unggun api / rumah
            val childPredator = world.findNearestPredator(settler.x, settler.y, 12f)
            if (childPredator != null) {
                val safeSpot = fire ?: shelter
                settler.currentAction = ActionType.LARI
                if (safeSpot != null && hypot(safeSpot.x - childPredator.x, safeSpot.y - childPredator.y) > 5f) {
                    settler.targetX = safeSpot.x
                    settler.targetY = safeSpot.y
                } else {
                    val dx = settler.x - childPredator.x
                    val dy = settler.y - childPredator.y
                    val d = max(0.5f, hypot(dx, dy))
                    settler.targetX = (settler.x + (dx / d) * 15f).coerceIn(3f, world.gridSize - 4f)
                    settler.targetY = (settler.y + (dy / d) * 15f).coerceIn(3f, world.gridSize - 4f)
                }
                settler.thoughtText = trBg("Scared! A ${childPredator.kind.label} is nearby, running for cover!", "Takut! Ada ${childPredator.kind.label}, lari cari perlindungan!")
                settler.decisionCooldown = 1.6f
                return
            }

            // 0C. Dahaga kanak-kanak (>= 50%) — minum di perigi / sungai atau minta air ibu bapa
            if (settler.thirst >= 50f) {
                if (primaryParent != null && hypot(primaryParent.x - settler.x, primaryParent.y - settler.y) <= 10f && primaryParent.thirst < 75f && settler.ageYears < 3f) {
                    settler.currentAction = ActionType.BERSOSIAL
                    settler.targetX = primaryParent.x
                    settler.targetY = primaryParent.y
                    settler.thoughtText = trBg("Thirsty, staying close to ${primaryParent.displayName}.", "Haus, merapat ke ${primaryParent.displayName}.")
                    settler.decisionCooldown = 1.8f
                    return
                }
                val well = world.findNearestStructure(settler.x, settler.y, LIST_PERIGI, 40f)
                if (well != null) {
                    settler.currentAction = ActionType.CARI_AIR
                    settler.targetStructureId = well.id
                    settler.targetX = well.x
                    settler.targetY = well.y
                    settler.thoughtText = trBg("Thirsty (${settler.thirst.toInt()}%), drinking from the well.", "Haus (${settler.thirst.toInt()}%), pergi minum di perigi.")
                    settler.decisionCooldown = 2.0f
                    return
                }
                val waterPt = world.findNearestWaterTile(settler.x, settler.y)
                settler.currentAction = ActionType.CARI_AIR
                settler.targetX = waterPt.first
                settler.targetY = waterPt.second
                settler.thoughtText = trBg("Thirsty (${settler.thirst.toInt()}%), drinking at the riverbank.", "Haus (${settler.thirst.toInt()}%), minum air di tebing sungai.")
                settler.decisionCooldown = 2.0f
                return
            }

            // 0D. Kesejukan ekstrem — dekatkan diri pada unggun api / rumah / ibu bapa
            if (settler.bodyTemp < 32f) {
                val warmFire = world.findNearestStructure(settler.x, settler.y, LIST_UNGGUN, 42f)?.takeIf { it.fuel > 5f }
                val warmSpot = warmFire ?: shelter
                if (warmSpot != null) {
                    settler.currentAction = ActionType.PANAS_BADAN
                    settler.targetStructureId = warmSpot.id
                    settler.targetX = warmSpot.x + (rng.nextFloat() - 0.5f) * 1.8f
                    settler.targetY = warmSpot.y + (rng.nextFloat() - 0.5f) * 1.8f
                    settler.thoughtText = trBg("Cold, warming up at the ${warmSpot.type.label}.", "Sejuk, menghangatkan badan di ${warmSpot.type.label}.")
                    settler.decisionCooldown = 2.2f
                    return
                }
            }

            // 0E. Sakit / cedera — pergi Rumah Tabib atau rapat ke ibu bapa
            if (settler.ailment != AilmentType.NONE || settler.health < 68f) {
                val clinic = world.findNearestStructure(settler.x, settler.y, LIST_CLINIC, 48f)
                if (clinic != null) {
                    settler.currentAction = ActionType.RAWAT_DIRI
                    settler.targetStructureId = clinic.id
                    settler.targetX = clinic.x
                    settler.targetY = clinic.y
                    settler.thoughtText = trBg("Unwell, seeking treatment at the Healer's Clinic.", "Sakit, mendapatkan rawatan di Rumah Tabib.")
                    settler.decisionCooldown = 2.5f
                    return
                }
                if (primaryParent != null) {
                    settler.currentAction = ActionType.BERSOSIAL
                    settler.targetX = primaryParent.x
                    settler.targetY = primaryParent.y
                    settler.thoughtText = trBg("Feeling unwell, seeking care from ${primaryParent.displayName}.", "Kurang sihat, merapat minta dijaga ${primaryParent.displayName}.")
                    settler.decisionCooldown = 2.0f
                    return
                }
            }

            // 0F. Lapar kanak-kanak (>= 54%)
            if (settler.hunger >= 54f) {
                if (eatFromBag(settler, world)) {
                    settler.decisionCooldown = 2.0f
                    return
                }
                val rack = world.findNearestStructure(settler.x, settler.y, LIST_STORAGE, 38f)
                if (rack != null && rack.storedFood > 0) {
                    settler.currentAction = ActionType.CARI_MAKAN
                    settler.targetStructureId = rack.id
                    settler.targetX = rack.x
                    settler.targetY = rack.y
                    settler.thoughtText = trBg("Hungry, getting food from the ${rack.type.label}.", "Lapar, mengambil makanan di ${rack.type.label}.")
                    settler.decisionCooldown = 2.2f
                    return
                }
                val foodParent = parents.firstOrNull { it.totalFoodInBag() > 0 || (it.gender == Gender.PEREMPUAN && settler.ageYears < 3f) }
                if (foodParent != null) {
                    settler.currentAction = ActionType.BERSOSIAL
                    settler.targetX = foodParent.x
                    settler.targetY = foodParent.y
                    settler.thoughtText = trBg("Hungry, asking ${foodParent.displayName} for food.", "Lapar, mendekati ${foodParent.displayName} minta makan.")
                    settler.decisionCooldown = 2.0f
                    return
                }
                val berry = world.findNearestResource(settler.x, settler.y, LIST_BERRY, 48f)
                if (berry != null) {
                    settler.currentAction = ActionType.CARI_MAKAN
                    settler.targetNodeId = berry.id
                    settler.targetX = berry.x
                    settler.targetY = berry.y
                    settler.thoughtText = trBg("Hungry, picking wild berries near camp.", "Lapar, memetik buah liar berhampiran kem.")
                    settler.decisionCooldown = 2.2f
                    return
                }
            }

            // 0G. Tidur waktu malam atau letih
            if (settler.energy <= 20f || world.isNight()) {
                val restSpot = shelter ?: fire
                settler.currentAction = ActionType.TIDUR
                settler.targetX = ((restSpot?.x ?: anchorX) + (rng.nextFloat() - 0.5f) * 2.2f).coerceIn(3f, world.gridSize - 4f)
                settler.targetY = ((restSpot?.y ?: anchorY) + (rng.nextFloat() - 0.5f) * 2.2f).coerceIn(3f, world.gridSize - 4f)
                settler.thoughtText = if (shelter != null) trBg("Sleeping soundly inside ${shelter.type.label}.", "Tidur nyenyak di dalam ${shelter.type.label}.") else trBg("Sleeping safely beside family.", "Tidur selamat di sisi keluarga.")
                settler.decisionCooldown = 2.8f
                return
            }

            settler.currentAction = ActionType.BERSOSIAL
            settler.targetX = (anchorX + (rng.nextFloat() - 0.5f) * 3.2f).coerceIn(3f, world.gridSize - 4f)
            settler.targetY = (anchorY + (rng.nextFloat() - 0.5f) * 3.2f).coerceIn(3f, world.gridSize - 4f)
            settler.thoughtText = if (primaryParent != null) trBg("Playing & learning near ${primaryParent.displayName}.", "Bermain & belajar dekat ${primaryParent.displayName}.") else trBg("Staying safe around camp.", "Duduk selamat di kawasan kem.")
            settler.decisionCooldown = 2.8f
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
            settler.thoughtText = trBg("Wildfire nearby! Getting away immediately!", "Api kebakaran padang! Menjauhkan diri segera!")
            settler.decisionCooldown = 2.0f
            return
        }

        // 1B. Pertahanan Pemangsa: Ibu bapa & penduduk bersenjata/berani halau Harimau Dahan!
        var predatorNearKid: Wildlife? = null
        if (settler.childrenIds.isNotEmpty()) {
            for (cid in settler.childrenIds) {
                val kid = world.findSettlerById(cid) ?: continue
                if (kid.ageYears >= 12f) continue
                val kdx = kid.x - settler.x
                val kdy = kid.y - settler.y
                if (kdx * kdx + kdy * kdy <= 1024f) {
                    val pred = world.findNearestPredator(kid.x, kid.y, 15f)
                    if (pred != null) {
                        predatorNearKid = pred
                        break
                    }
                }
            }
        }
        val nearPredator = predatorNearKid ?: world.findNearestPredator(settler.x, settler.y, 12f)
        if (nearPredator != null) {
            val isArmed = settler.countItem(ItemType.SENJATA_BESI) > 0 ||
                settler.countItem(ItemType.ALAT_GANGSA) > 0 ||
                settler.countItem(ItemType.LEMBING) > 0 ||
                settler.countItem(ItemType.KAPAK_BATU) > 0 ||
                settler.countItem(ItemType.OBOR_API) > 0 ||
                settler.countItem(ItemType.PISAU_BATU) > 0 ||
                settler.countItem(ItemType.TUKUL_BATU) > 0
            val canDefend = settler.ageYears >= world.config.adultAge &&
                settler.health >= 35f &&
                settler.pregnancyTimer < 0f &&
                (predatorNearKid != null || isArmed || settler.isChief || settler.traits.contains(Trait.BERANI)) &&
                (!settler.traits.contains(Trait.PENAKUT) || predatorNearKid != null)

            if (canDefend) {
                settler.currentAction = ActionType.LINDUNG
                settler.targetWildlifeId = nearPredator.id
                settler.targetX = nearPredator.x
                settler.targetY = nearPredator.y
                settler.thoughtText = if (predatorNearKid != null) {
                    trBg("Protecting child! Driving away ${nearPredator.kind.label}!", "Melindungi anak! Menghalau ${nearPredator.kind.label}!")
                } else {
                    trBg("Driving off ${nearPredator.kind.label} to keep the village safe!", "Menghalau ${nearPredator.kind.label} demi keselamatan kampung!")
                }
                settler.decisionCooldown = 1.5f
                return
            }

            val dx = settler.x - nearPredator.x
            val dy = settler.y - nearPredator.y
            val dist = max(0.5f, hypot(dx, dy))
            settler.currentAction = ActionType.LARI
            settler.targetX = (settler.x + (dx / dist) * 14f).coerceIn(3f, world.gridSize - 4f)
            settler.targetY = (settler.y + (dy / dist) * 14f).coerceIn(3f, world.gridSize - 4f)
            settler.thoughtText = trBg("Danger! A ${nearPredator.kind.label} is approaching!", "Bahaya! Ada ${nearPredator.kind.label} menghampiri!")
            settler.decisionCooldown = 1.8f
            return
        }

        // 2. Pengsan tenaga kosong atau malam tenang
        if (settler.energy <= 12f || (world.isNight() && settler.energy < 65f && settler.thirst < 75f && settler.hunger < 75f)) {
            val shelter = world.findNearestStructure(settler.x, settler.y, LIST_SHELTER_WAYSTATION, 38f)
            val fire = world.findNearestStructure(settler.x, settler.y, LIST_UNGGUN, 35f)
            val restSpot = shelter ?: fire
            settler.currentAction = ActionType.TIDUR
            if (restSpot != null) {
                settler.targetX = restSpot.x + (rng.nextFloat() - 0.5f) * 2.2f
                settler.targetY = restSpot.y + (rng.nextFloat() - 0.5f) * 2.2f
                settler.thoughtText = if (shelter != null) trBg("Sheltering & sleeping inside ${shelter.type.label}.", "Masuk berteduh & tidur dalam ${shelter.type.label}.") else trBg("Sleeping beside the campfire.", "Tidur dekat unggun api.")
            } else {
                settler.targetX = settler.x
                settler.targetY = settler.y
                settler.thoughtText = trBg("Too exhausted, sleeping on the open ground.", "Terlalu letih, tidur di atas padang.")
            }
            settler.decisionCooldown = 3.0f
            return
        }

        // 3. Dahaga kritikal (> 60%)
        if (settler.thirst >= 60f) {
            if (settler.countItem(ItemType.KENDI_AIR) > 0) {
                settler.thirst = (settler.thirst - 45f).coerceAtLeast(0f)
                settler.thoughtText = trBg("Drinking water from a Water Flask.", "Minum air bekalan dari Kendi Air.")
                settler.decisionCooldown = 2.0f
                return
            }
            val well = world.findNearestStructure(settler.x, settler.y, LIST_PERIGI, 30f)
            if (well != null) {
                settler.currentAction = ActionType.CARI_AIR
                settler.targetX = well.x
                settler.targetY = well.y
                settler.targetStructureId = well.id
                settler.thoughtText = trBg("Thirsty (${settler.thirst.toInt()}%), heading to the well to drink.", "Dahaga (${settler.thirst.toInt()}%), pergi minum di perigi.")
                settler.decisionCooldown = 2.5f
                return
            }
            val waterPt = world.findNearestWaterTile(settler.x, settler.y)
            settler.currentAction = ActionType.CARI_AIR
            settler.targetX = waterPt.first
            settler.targetY = waterPt.second
            settler.thoughtText = trBg("Thirsty (${settler.thirst.toInt()}%), walking to the riverbank.", "Dahaga (${settler.thirst.toInt()}%), berjalan ke tebing sungai.")
            settler.decisionCooldown = 2.5f
            return
        }

        // 4. Kesejukan ekstrem (Suhu badan < 30)
        if (settler.bodyTemp < 30f) {
            val fire = world.findNearestStructure(settler.x, settler.y, LIST_UNGGUN, 45f)
            if (fire != null && fire.fuel > 5f) {
                settler.currentAction = ActionType.PANAS_BADAN
                settler.targetX = fire.x + (rng.nextFloat() - 0.5f) * 2.5f
                settler.targetY = fire.y + (rng.nextFloat() - 0.5f) * 2.5f
                settler.targetStructureId = fire.id
                settler.thoughtText = trBg("Shivering from cold, moving toward the campfire.", "Badan menggigil, mendekati unggun api.")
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
                settler.thoughtText = trBg("Freezing! Starting a campfire with flint & twigs.", "Sejuk! Menyalakan unggun api dengan batu & ranting.")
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
                settler.thoughtText = if (cured != AilmentType.NONE) trBg("Treating ${cured.label} with Forest Herbs.", "Merawat ${cured.label} dengan Herba Hutan.") else trBg("Using Forest Herbs to recover strength.", "Menggunakan Herba Hutan untuk pulihkan tenaga.")
                settler.decisionCooldown = 2.5f
                return
            }
            val clinic = world.findNearestStructure(settler.x, settler.y, LIST_CLINIC, 45f)
            if (clinic != null) {
                settler.currentAction = ActionType.RAWAT_DIRI
                settler.targetStructureId = clinic.id
                settler.targetX = clinic.x + (rng.nextFloat() - 0.5f) * 1.6f
                settler.targetY = clinic.y + (rng.nextFloat() - 0.5f) * 1.6f
                settler.thoughtText = trBg("Receiving herbal treatment at the Healer's Clinic.", "Mendapatkan rawatan herba di Rumah Tabib.")
                settler.decisionCooldown = 2.8f
                return
            }
            val herbNode = world.findNearestResource(settler.x, settler.y, LIST_HERB, 60f)
            if (herbNode != null) {
                settler.currentAction = ActionType.RAWAT_DIRI
                settler.targetNodeId = herbNode.id
                settler.targetX = herbNode.x
                settler.targetY = herbNode.y
                settler.thoughtText = trBg("Need Forest Herbs to treat ${if (settler.ailment != AilmentType.NONE) settler.ailment.label else "myself"}.", "Perlu Herba Hutan untuk merawat ${if (settler.ailment != AilmentType.NONE) settler.ailment.label else "badan"}.")
                settler.decisionCooldown = 2.5f
                return
            }
        }

        // 5A-IbuBapa. Naluri Ibu Bapa: Rawat, suap makan & beri air kepada anak kecil (< 8 tahun)
        if (settler.childrenIds.isNotEmpty() && settler.health > 40f && settler.thirst < 80f && settler.hunger < 80f) {
            var needyChild: Settler? = null
            var bestUrgency = -1f
            for (cid in settler.childrenIds) {
                val c = world.findSettlerById(cid) ?: continue
                if (c.ageYears >= 8f) continue
                val cdx = c.x - settler.x
                val cdy = c.y - settler.y
                if (cdx * cdx + cdy * cdy > 1764f) continue
                var urgency = 0f
                if (c.ailment != AilmentType.NONE || c.health < 70f) urgency += 95f
                if (c.thirst >= 48f) urgency += c.thirst
                if (c.hunger >= 48f) urgency += c.hunger
                if (c.bodyTemp < 32f) urgency += 45f
                if (urgency > bestUrgency) {
                    bestUrgency = urgency
                    needyChild = c
                }
            }
            if (needyChild != null) {
                val childSick = needyChild.ailment != AilmentType.NONE || needyChild.health < 70f
                val childThirsty = needyChild.thirst >= 48f
                val childHungry = needyChild.hunger >= 48f
                val childCold = needyChild.bodyTemp < 32f

                // 1) Anak sakit/cedera -> rawat terus dengan herba atau cari herba khas untuk anak
                if (childSick) {
                    if (settler.countItem(ItemType.HERBA) > 0) {
                        settler.currentAction = ActionType.RAWAT_RAKAN
                        settler.targetSettlerId = needyChild.id
                        settler.targetX = needyChild.x
                        settler.targetY = needyChild.y
                        settler.thoughtText = trBg("Rushing to treat child (${needyChild.baseName}) with Forest Herbs!", "Segera merawat anak (${needyChild.baseName}) dengan Herba Hutan!")
                        settler.decisionCooldown = 2.0f
                        return
                    }
                    val herbNode = world.findNearestResource(settler.x, settler.y, LIST_HERB, 55f)
                    if (herbNode != null) {
                        settler.currentAction = ActionType.KUTIP_SUMBER
                        settler.targetNodeId = herbNode.id
                        settler.targetX = herbNode.x
                        settler.targetY = herbNode.y
                        settler.thoughtText = trBg("Searching for Forest Herbs to heal child (${needyChild.baseName})!", "Mencari Herba Hutan untuk merawat anak (${needyChild.baseName})!")
                        settler.decisionCooldown = 2.2f
                        return
                    }
                }

                // 2) Anak dahaga / lapar / kesejukan -> suap & jaga anak, atau cari makanan dulu jika beg kosong
                if (childThirsty || childHungry || childCold) {
                    val canFeedNow = !childHungry ||
                        settler.totalFoodInBag() > 0 ||
                        (settler.gender == Gender.PEREMPUAN && needyChild.ageYears < 3f)
                    if (canFeedNow) {
                        settler.currentAction = ActionType.JAGA_ANAK
                        settler.targetSettlerId = needyChild.id
                        settler.targetX = needyChild.x
                        settler.targetY = needyChild.y
                        settler.thoughtText = when {
                            childThirsty -> trBg("Giving water to child (${needyChild.baseName}).", "Memberi air minuman kepada anak (${needyChild.baseName}).")
                            childHungry -> trBg("Feeding child (${needyChild.baseName}).", "Menyuap makanan kepada anak (${needyChild.baseName}).")
                            else -> trBg("Holding & warming child (${needyChild.baseName}).", "Memeluk & menghangatkan anak (${needyChild.baseName}).")
                        }
                        settler.decisionCooldown = 2.0f
                        return
                    } else {
                        // Beg kosong: ibu bapa cepat ambil makanan dari stor atau petik buah untuk anak
                        val rack = world.findNearestStructure(settler.x, settler.y, LIST_STORAGE, 40f)
                        if (rack != null && rack.storedFood > 0) {
                            settler.currentAction = ActionType.CARI_MAKAN
                            settler.targetStructureId = rack.id
                            settler.targetX = rack.x
                            settler.targetY = rack.y
                            settler.thoughtText = trBg("Fetching food from ${rack.type.label} for child (${needyChild.baseName}).", "Mengambil bekalan di ${rack.type.label} untuk anak (${needyChild.baseName}).")
                            settler.decisionCooldown = 2.0f
                            return
                        }
                        val berry = world.findNearestResource(settler.x, settler.y, LIST_BERRY, 55f)
                        if (berry != null) {
                            settler.currentAction = ActionType.CARI_MAKAN
                            settler.targetNodeId = berry.id
                            settler.targetX = berry.x
                            settler.targetY = berry.y
                            settler.thoughtText = trBg("Picking fresh berries for child (${needyChild.baseName}).", "Memetik buah segar untuk anak (${needyChild.baseName}).")
                            settler.decisionCooldown = 2.0f
                            return
                        }
                    }
                }
            }
        }

        // 5B. Naluri Menolong (Caregiver): Utamakan anak sendiri, pasangan, kanak-kanak kampung, lalu rakan lain
        if (settler.countItem(ItemType.HERBA) > 0 && (settler.childrenIds.isNotEmpty() || settler.traits.contains(Trait.PENYAYANG) || settler.traits.contains(Trait.PEMURAH) || settler.spouseId != null)) {
            val patient = world.settlers
                .filter { other ->
                    other.id != settler.id &&
                        other.isAlive &&
                        other.villageId == settler.villageId &&
                        (other.ailment != AilmentType.NONE || other.health < 60f) &&
                        hypot(other.x - settler.x, other.y - settler.y) <= 32f
                }
                .minByOrNull { other ->
                    when {
                        other.id in settler.childrenIds -> 0f
                        other.id == settler.spouseId -> 1f
                        other.ageYears < 10f -> 2f
                        else -> 3f
                    } * 100f + hypot(other.x - settler.x, other.y - settler.y)
                }
            if (patient != null) {
                settler.currentAction = ActionType.RAWAT_RAKAN
                settler.targetSettlerId = patient.id
                settler.targetX = patient.x
                settler.targetY = patient.y
                settler.thoughtText = trBg("Bringing Forest Herbs to treat ${patient.displayName}!", "Membawa Herba Hutan untuk merawat ${patient.displayName}!")
                settler.decisionCooldown = 2.2f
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
                settler.thoughtText = trBg("Hungry — harvesting ripe crops from the Crop Plot!", "Lapar — menuai hasil di Petak Tanaman!")
                settler.decisionCooldown = 2.5f
                return
            }
            val rack = world.findNearestStructure(settler.x, settler.y, LIST_STORAGE, 44f)
            if (rack != null && rack.storedFood > 0) {
                settler.currentAction = ActionType.CARI_MAKAN
                settler.targetStructureId = rack.id
                settler.targetX = rack.x
                settler.targetY = rack.y
                settler.thoughtText = trBg("Hungry (${settler.hunger.toInt()}%), taking supplies from ${rack.type.label}.", "Lapar (${settler.hunger.toInt()}%), ambil bekalan dari ${rack.type.label}.")
                settler.decisionCooldown = 2.5f
                return
            }
            val berry = world.findNearestResource(settler.x, settler.y, LIST_BERRY, 65f)
            val prey = if (settler.ageYears >= world.config.adultAge && (settler.countItem(ItemType.SENJATA_BESI) > 0 || settler.countItem(ItemType.ALAT_GANGSA) > 0 || settler.countItem(ItemType.LEMBING) > 0) && settler.pregnancyTimer < 0f) {
                world.findNearestPrey(settler.x, settler.y, 45f)
            } else null

            if (prey != null && (berry == null || rng.nextInt(100) < 55)) {
                settler.currentAction = ActionType.MEMBURU
                settler.targetWildlifeId = prey.id
                settler.targetX = prey.x
                settler.targetY = prey.y
                settler.thoughtText = trBg("Hunting ${prey.kind.label} with a spear.", "Memburu ${prey.kind.label} dengan lembing.")
                settler.decisionCooldown = 2.5f
                return
            }
            if (berry != null) {
                settler.currentAction = ActionType.CARI_MAKAN
                settler.targetNodeId = berry.id
                settler.targetX = berry.x
                settler.targetY = berry.y
                settler.thoughtText = trBg("Stomach growling, heading to wild berry bushes.", "Perut lapar, menuju ke semak buah liar.")
                settler.decisionCooldown = 2.5f
                return
            }
        }

        // 6B. Tradisi Pesta Unggun Api (Jika kampung sedang meraikan sesuatu & tidak kebuluran)
        val homeVillage = world.villages.firstOrNull { it.id == settler.villageId }
        if (homeVillage != null && homeVillage.festivalTimer > 0f && settler.hunger < 72f && settler.thirst < 72f) {
            val venue = world.findNearestStructure(homeVillage.centerX, homeVillage.centerY, LIST_FESTIVAL_VENUE, 38f)
            if (venue != null) {
                settler.currentAction = ActionType.BERPESTA
                settler.targetStructureId = venue.id
                settler.targetX = venue.x + (rng.nextFloat() - 0.5f) * 4.8f
                settler.targetY = venue.y + (rng.nextFloat() - 0.5f) * 4.8f
                settler.thoughtText = trBg("Celebrating ${homeVillage.festivalReason} at the ${venue.type.label}!", "Meraikan ${homeVillage.festivalReason} di ${venue.type.label}!")
                settler.decisionCooldown = 3.5f
                return
            }
        }

        // 7. Zon Selesa -> Bounded Rationality + Weighted Chaos
        val candidates = mutableListOf<Pair<Int, () -> Unit>>()

        // A. Eksperimen Craft alat baharu (bonus jika dekat Bengkel Tukang)
        val nearWorkshop = world.countStructuresNear(settler.x, settler.y, StructureType.BENGKEL_TUKANG, 16f) > 0 || world.countStructuresNear(settler.x, settler.y, StructureType.RELAU_GANGSA, 18f) > 0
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
                settler.thoughtText = if (nearWorkshop) trBg("Rapidly crafting ${chosen.output.label} at the Workshop!", "Menempa ${chosen.output.label} dengan pantas di Bengkel Tukang!") else trBg("Successfully crafted ${chosen.output.label}!", "Berjaya mencipta ${chosen.output.label}!")
                settler.morale = (settler.morale + 10f).coerceAtMost(100f)
                world.onCraftDiscovered(settler, chosen)
                settler.decisionCooldown = 3.0f
            })
        }

        // B. Bina & Naik Taraf struktur terancang (Zon Perumahan ikut IQ, Pagar Perimeter, 1 Jambatan/Kampung, Semaian)
        val homeV = world.villages.firstOrNull { it.id == settler.villageId } ?: world.villages.firstOrNull()
        val refX = homeV?.centerX ?: settler.x
        val refY = homeV?.centerY ?: settler.y
        val localTrees = world.countResourcesNear(refX, refY, ResourceType.POKOK_BALAK, 42f)
        val villageHouses = world.countAllHousesInVillage(settler.villageId)
        val hasAdvancedDiscovery = "STRUCT_RUMAH_BATU" in world.chronicle.firstDiscoveries || "STRUCT_PASAR_BARTER" in world.chronicle.firstDiscoveries
        val buildable = CraftRules.structureLaws.filter { law ->
            if (!CraftRules.canBuild(settler, law, world.civStage)) return@filter false
            when (law.output) {
                StructureType.JAMBATAN_KAYU -> world.needsBridgeSegmentNear(settler.x, settler.y, settler.villageId)
                StructureType.PAGAR_KAYU -> world.needsPerimeterFenceNear(settler.x, settler.y, settler.villageId)
                StructureType.JETI_KAYU -> world.countStructuresInVillage(settler.villageId, StructureType.JETI_KAYU) < 1 && world.findNearestJettySpot(settler.villageId) != null
                StructureType.PONDOK_SINGGAH -> world.countStructuresInVillage(settler.villageId, StructureType.PONDOK_SINGGAH) < 1 && world.findWaystationSpot(settler.villageId) != null
                StructureType.SEMAIAN_POKOK -> world.countStructuresInVillage(settler.villageId, StructureType.SEMAIAN_POKOK) < (if (localTrees < 10) 10 else 5)
                StructureType.PONDOK_DAUN -> villageHouses < 5 && world.civStage.stageNumber < CivStage.PEKAN.stageNumber
                StructureType.PONDOK_KEKAL -> {
                    val canUpgradeLeaf = world.findUpgradeableHouse(refX, refY, StructureType.PONDOK_KEKAL, 32f) != null
                    canUpgradeLeaf || villageHouses < 7
                }
                StructureType.RUMAH_BATU -> {
                    val canUpgradeOld = world.findUpgradeableHouse(refX, refY, StructureType.RUMAH_BATU, 34f) != null
                    canUpgradeOld || villageHouses < 9
                }
                StructureType.RUMAH_AGAM -> {
                    hasAdvancedDiscovery &&
                        world.countStructuresInVillage(settler.villageId, StructureType.RUMAH_AGAM) < 3 &&
                        world.findUpgradeableHouse(refX, refY, StructureType.RUMAH_AGAM, 34f) != null
                }
                else -> world.countStructuresInVillage(settler.villageId, law.output) < when (law.output) {
                    StructureType.UNGGUN_API -> 1
                    StructureType.RAK_SALAI -> 2
                    StructureType.PERIGI -> 1
                    StructureType.BENGKEL_TUKANG -> 1
                    StructureType.JELAPANG -> 1
                    StructureType.RUMAH_UBAT -> 1
                    StructureType.PASAR_BARTER -> 1
                    StructureType.BALAI_AGUNG -> 1
                    StructureType.MENARA_KAWAL -> 2
                    StructureType.RELAU_GANGSA -> 1
                    StructureType.ISTANA_DIRAJA -> 1
                    StructureType.KOTA_KUBU -> 2
                    StructureType.MENARA_ILMU -> 1
                    StructureType.MONUMEN_DINASTI -> world.dynastyNumber.coerceIn(1, 3)
                    StructureType.PETAK_TANAMAN -> 4
                    else -> 4
                }
            }
        }
        if (buildable.isNotEmpty()) {
            val houseUpgradeOptions = buildable.filter { law ->
                law.output in LIST_UPGRADE_HOUSES &&
                    world.findUpgradeableHouse(refX, refY, law.output, 34f) != null
            }
            val hasTierUpgrade = buildable.any { it.minIq >= 60 } || houseUpgradeOptions.isNotEmpty()
            val urgentReforest = localTrees < 8 && buildable.any { it.output == StructureType.SEMAIAN_POKOK }
            val weight = (if (hasTierUpgrade || urgentReforest) 52 else 36) + settler.iq / 2
            candidates.add(weight.coerceAtLeast(15) to {
                val saplingLaw = if (urgentReforest) buildable.firstOrNull { it.output == StructureType.SEMAIAN_POKOK } else null
                val highIqPriority = buildable.filter { it.minIq >= 60 }
                val pool = when {
                    saplingLaw != null && rng.nextInt(100) < 55 -> listOf(saplingLaw)
                    houseUpgradeOptions.isNotEmpty() && rng.nextInt(100) < 62 -> houseUpgradeOptions
                    highIqPriority.isNotEmpty() && rng.nextInt(100) < 65 -> highIqPriority
                    else -> buildable
                }
                val chosen = pool[rng.nextInt(pool.size)]
                settler.currentAction = ActionType.BINA
                when (chosen.output) {
                    StructureType.JAMBATAN_KAYU -> {
                        val segPlan = world.findNextBridgeSegmentSpot(settler.x, settler.y, settler.villageId)
                        if (segPlan != null) {
                            val (segPos, bankPos) = segPlan
                            settler.targetX = bankPos.first
                            settler.targetY = bankPos.second
                            CraftRules.consumeForStructure(settler, chosen)
                            world.spawnStructure(StructureType.JAMBATAN_KAYU, segPos.first, segPos.second, settler)
                            settler.thoughtText = trBg("Building a Wooden Bridge segment across the river!", "Memasang segmen Jambatan Kayu merentas sungai!")
                        }
                    }
                    StructureType.PAGAR_KAYU -> {
                        val fenceSpot = world.findNextPerimeterFenceSpot(settler.x, settler.y, settler.villageId)
                        if (fenceSpot != null) {
                            settler.targetX = fenceSpot.first
                            settler.targetY = fenceSpot.second
                            CraftRules.consumeForStructure(settler, chosen)
                            world.spawnStructure(StructureType.PAGAR_KAYU, fenceSpot.first, fenceSpot.second, settler)
                            settler.thoughtText = trBg("Raising Wooden Palisades around the settlement perimeter!", "Memasang Pagar Pancang di sekeliling perimeter kampung!")
                        }
                    }
                    StructureType.JETI_KAYU -> {
                        val jettySpot = world.findNearestJettySpot(settler.villageId)
                        if (jettySpot != null) {
                            settler.targetX = jettySpot.first
                            settler.targetY = jettySpot.second
                            CraftRules.consumeForStructure(settler, chosen)
                            world.spawnStructure(StructureType.JETI_KAYU, jettySpot.first, jettySpot.second, settler)
                            settler.thoughtText = trBg("Building a River Jetty along the bank for boats!", "Membina Jeti Sungai di tebing untuk pelayaran perahu!")
                        }
                    }
                    StructureType.PONDOK_SINGGAH -> {
                        val waySpot = world.findWaystationSpot(settler.villageId)
                        if (waySpot != null) {
                            settler.targetX = waySpot.first
                            settler.targetY = waySpot.second
                            CraftRules.consumeForStructure(settler, chosen)
                            world.spawnStructure(StructureType.PONDOK_SINGGAH, waySpot.first, waySpot.second, settler)
                            settler.thoughtText = trBg("Erecting a Waystation along distant travel trails!", "Mendirikan Pondok Singgah di laluan perantauan jauh!")
                        }
                    }
                    StructureType.PONDOK_KEKAL, StructureType.RUMAH_BATU, StructureType.RUMAH_AGAM -> {
                        val upgradeTarget = world.findUpgradeableHouse(refX, refY, chosen.output, 34f)
                        if (upgradeTarget != null) {
                            settler.targetX = upgradeTarget.x
                            settler.targetY = upgradeTarget.y
                            CraftRules.consumeForStructure(settler, chosen)
                            world.upgradeStructure(upgradeTarget, chosen.output, settler)
                            settler.thoughtText = trBg("Upgrading ${upgradeTarget.type.label} into ${chosen.output.label}!", "Menaik taraf ${upgradeTarget.type.label} menjadi ${chosen.output.label}!")
                        } else if (chosen.output != StructureType.RUMAH_AGAM) {
                            val (plotX, plotY) = world.findOrganizedBuildSpot(chosen.output, settler.villageId, settler.iq, refX, refY)
                            settler.targetX = plotX
                            settler.targetY = plotY
                            CraftRules.consumeForStructure(settler, chosen)
                            world.spawnStructure(chosen.output, plotX, plotY, settler)
                            settler.thoughtText = trBg("Building ${chosen.output.label} in the settlement housing district.", "Membina ${chosen.output.label} di zon perumahan kampung.")
                        }
                    }
                    else -> {
                        val (plotX, plotY) = world.findOrganizedBuildSpot(chosen.output, settler.villageId, settler.iq, refX, refY)
                        settler.targetX = plotX
                        settler.targetY = plotY
                        CraftRules.consumeForStructure(settler, chosen)
                        world.spawnStructure(chosen.output, plotX, plotY, settler)
                        settler.thoughtText = when (chosen.output) {
                            StructureType.SEMAIAN_POKOK -> trBg("Planting a timber sapling on the outskirts of camp.", "Menanam anak pokok balak di pinggir luar kampung.")
                            StructureType.PONDOK_DAUN -> trBg("Building a Leaf Hut in the settlement.", "Mendirikan Pondok Daun di kawasan penempatan.")
                            else -> trBg("Constructing ${chosen.output.label} in the village district.", "Membina ${chosen.output.label} di kawasan terancang kampung.")
                        }
                    }
                }
                settler.decisionCooldown = 3.5f
            })
        }

        // C. Jaga / Tuai Petak Tanaman yang sedia ada
        val farm = world.findNearestStructure(settler.x, settler.y, LIST_FARM, 30f)
        if (farm != null && (farm.cropProgress >= 95f || settler.countItem(ItemType.CANGKUL) > 0)) {
            candidates.add(30 to {
                settler.currentAction = ActionType.TANAM_TUAI
                settler.targetStructureId = farm.id
                settler.targetX = farm.x
                settler.targetY = farm.y
                settler.thoughtText = if (farm.cropProgress >= 95f) trBg("Harvesting ripe crops!", "Menuai hasil tanaman matang!") else trBg("Tilling & tending the Crop Plot.", "Menggembur & menjaga Petak Tanaman.")
                settler.decisionCooldown = 2.8f
            })
        }

        // D. Kumpul bahan alam
        val gatherWeight = if (settler.traits.contains(Trait.RAJIN)) 50 else if (settler.traits.contains(Trait.PEMALAS)) 15 else 34
        candidates.add(gatherWeight to {
            val desiredTypes = pickDesiredResources(settler, world)
            val searchDist = if (ResourceType.BIJIH_LOGAM in desiredTypes) 115f else 62f
            val node = world.findNearestResource(settler.x, settler.y, desiredTypes, searchDist, hasBoat = world.hasRiverTransport(settler))
            if (node != null) {
                settler.currentAction = if (node.type == ResourceType.POKOK_BALAK) ActionType.TEBANG_KAYU else ActionType.KUTIP_SUMBER
                settler.targetNodeId = node.id
                settler.targetX = node.x
                settler.targetY = node.y
                settler.thoughtText = trBg("Gathering ${node.type.label} for supplies.", "Mengumpul ${node.type.label} sebagai bekalan.")
            } else {
                wander(settler, world)
            }
            settler.decisionCooldown = 2.5f
        })

        // E. Bersosial & Berbarter di Pasar Pekan, Balai Persekutuan atau Unggun Api
        val hub = world.findNearestStructure(
            settler.x, settler.y,
            LIST_HUB,
            48f
        )
        if (hub != null) {
            val hubBonus = if (hub.type in LIST_HIGH_HUB) 10 else 0
            val socialWeight = (if (settler.traits.contains(Trait.PEMURAH) || settler.traits.contains(Trait.PENYAYANG) || settler.isChief) 38 else 22) + hubBonus
            candidates.add(socialWeight to {
                settler.currentAction = if (hub.type == StructureType.PASAR_BARTER) ActionType.BARTER else ActionType.BERSOSIAL
                settler.targetStructureId = hub.id
                settler.targetX = hub.x + (rng.nextFloat() - 0.5f) * 4.2f
                settler.targetY = hub.y + (rng.nextFloat() - 0.5f) * 4.2f
                settler.thoughtText = when {
                    settler.isChief && hub.type == StructureType.BALAI_AGUNG -> trBg("Presiding over council at the Grand Hall.", "Mempengerusikan muafakat di Balai Persekutuan.")
                    settler.isChief -> trBg("Watching over community harmony at ${hub.type.label}.", "Memantau keharmonian penduduk di ${hub.type.label}.")
                    hub.type == StructureType.PASAR_BARTER -> trBg("Heading to the Barter Market to trade goods.", "Menuju ke Pasar Pekan untuk berdagang & berbarter.")
                    hub.type == StructureType.BALAI_AGUNG -> trBg("Gathering to share knowledge at the Grand Hall.", "Berkumpul menimba ilmu di Balai Persekutuan.")
                    else -> trBg("Resting, chatting & bartering by the campfire.", "Berehat, berbual & berbarter di unggun api.")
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
                settler.thoughtText = trBg("Visiting the grave of ${ancestorGrave.inscription.ifBlank { "a clan ancestor" }}.", "Menziarahi pusara ${ancestorGrave.inscription.ifBlank { "leluhur klan" }}.")
                settler.decisionCooldown = 3.2f
            })
        }

        // E3. Misi Ekspedisi Peneroka ke Tapak Misteri YANG SUDAH DIKESAN (tiada GPS ghaib & tiada makanan percuma)
        val vBit = 1 shl ((settler.villageId - 1).coerceAtLeast(0) and 31)
        val activeExplorers = world.settlers.count { it.isAlive && it.currentAction == ActionType.EKSPEDISI }
        if (activeExplorers < 3 &&
            settler.ageYears >= world.config.adultAge &&
            !settler.isChief &&
            settler.pregnancyTimer < 0f &&
            settler.health > 75f &&
            settler.hunger < 50f &&
            settler.thirst < 50f &&
            settler.energy > 55f &&
            settler.totalFoodInBag() >= 1
        ) {
            val hasBoat = world.hasRiverTransport(settler)
            val targetSite = world.mysterySites
                .filter { !it.discovered && (it.knownByVillagesMask and vBit) != 0 && world.canReach(settler.x, settler.y, it.x, it.y, hasBoat) }
                .minByOrNull { hypot(it.x - settler.x, it.y - settler.y) }
            if (targetSite != null) {
                val isExplorerType = settler.traits.contains(Trait.INGIN_TAHU) || settler.traits.contains(Trait.BERANI) || settler.iq >= 64
                val expWeight = if (isExplorerType) 34 else 14
                candidates.add(expWeight to {
                    settler.expeditionSiteId = targetSite.id
                    settler.currentAction = ActionType.EKSPEDISI
                    settler.targetX = targetSite.x
                    settler.targetY = targetSite.y
                    settler.thoughtText = trBg("Setting out on a distant expedition to discover ${targetSite.type.label}!", "Memulakan ekspedisi jauh merentas peta mencari ${targetSite.type.label}!")
                    settler.decisionCooldown = 6.0f
                    world.spawnFloatingIcon("🗺️", settler.x, settler.y)
                })
            }
        }

        // E4. Misi Berani: Bersihkan Sarang Pemangsa di pinggir hutan liar
        val isWellArmed = settler.countItem(ItemType.SENJATA_BESI) > 0 || settler.countItem(ItemType.ALAT_GANGSA) > 0 || settler.countItem(ItemType.LEMBING) > 0 || settler.countItem(ItemType.KAPAK_BATU) > 0
        if (isWellArmed &&
            settler.ageYears >= world.config.adultAge &&
            settler.pregnancyTimer < 0f &&
            settler.health > 75f &&
            (settler.traits.contains(Trait.BERANI) || settler.countItem(ItemType.SENJATA_BESI) > 0 || settler.countItem(ItemType.ALAT_GANGSA) > 0) &&
            world.settlers.count { it.isAlive && it.currentAction == ActionType.SERANG_SARANG } < 2
        ) {
            val hasBoat = world.hasRiverTransport(settler)
            val den = world.predatorDens
                .filter { (it.discoveredMask and vBit) != 0 && world.canReach(settler.x, settler.y, it.x, it.y, hasBoat) }
                .minByOrNull { hypot(it.x - settler.x, it.y - settler.y) }
            if (den != null && hypot(den.x - settler.x, den.y - settler.y) <= 130f) {
                candidates.add(22 to {
                    settler.targetDenId = den.id
                    settler.currentAction = ActionType.SERANG_SARANG
                    settler.targetX = den.x
                    settler.targetY = den.y
                    settler.thoughtText = trBg("Setting out to clear a Predator Den in the wild forest!", "Berangkat menghapuskan Sarang Pemangsa di hutan liar!")
                    settler.decisionCooldown = 5.0f
                    world.spawnFloatingIcon("🔥", settler.x, settler.y)
                })
            }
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
        val hasFire = world.findNearestStructure(settler.x, settler.y, LIST_UNGGUN, 20f) != null
        return when {
            settler.removeItem(ItemType.DAGING_SALAI, 1) -> {
                settler.hunger = (settler.hunger - 55f).coerceAtLeast(0f)
                settler.morale = (settler.morale + 5f).coerceAtMost(100f)
                settler.thoughtText = trBg("Enjoying hearty Smoked Meat.", "Menikmati Daging Salai yang berkhasiat.")
                true
            }
            settler.removeItem(ItemType.BUAH, 1) -> {
                settler.hunger = (settler.hunger - 32f).coerceAtLeast(0f)
                settler.thirst = (settler.thirst - 8f).coerceAtLeast(0f)
                // Kadang-kadang simpan benih liar dari buah yang dimakan!
                if (rng.nextInt(100) < 35 && settler.iq >= 42) {
                    settler.addItem(ItemType.BENIH, 1)
                }
                settler.thoughtText = trBg("Eating wild berries from bag.", "Memakan buah liar dari beg.")
                true
            }
            settler.removeItem(ItemType.DAGING_MENTAH, 1) -> {
                if (hasFire) {
                    settler.hunger = (settler.hunger - 48f).coerceAtLeast(0f)
                    settler.thoughtText = trBg("Roasting and eating meat by the campfire.", "Memanggang dan memakan daging di unggun api.")
                } else {
                    settler.hunger = (settler.hunger - 30f).coerceAtLeast(0f)
                    if (rng.nextInt(100) < 35) {
                        settler.health = (settler.health - 12f).coerceAtLeast(0f)
                        settler.ailment = AilmentType.JANGKITAN
                        settler.ailmentSeverity = 40f
                        settler.thoughtText = trBg("Forced to eat raw meat — caught a stomach infection!", "Terpaksa makan daging mentah — terkena jangkitan perut!")
                    } else {
                        settler.thoughtText = trBg("Eating raw meat out of sheer hunger.", "Memakan daging mentah kerana terlalu lapar.")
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
        val metalTarget = if (world.civStage.stageNumber >= CivStage.ZAMAN_GANGSA.stageNumber) 3 else 2
        if (settler.countItem(ItemType.BIJIH_LOGAM) < metalTarget && (settler.iq >= 58 || world.civStage.stageNumber >= CivStage.TUKANG.stageNumber)) {
            list.add(ResourceType.BIJIH_LOGAM)
        }
        val herbTarget = if (isAdvancedEra && settler.iq >= 62) 3 else 2
        val hasYoungKids = settler.childrenIds.isNotEmpty()
        if (settler.countItem(ItemType.HERBA) < herbTarget && (hasYoungKids || isAdvancedEra || settler.traits.contains(Trait.PENYAYANG) || settler.traits.contains(Trait.PEMURAH))) {
            list.add(ResourceType.HERBA)
        }
        if (settler.totalFoodInBag() < (if (hasYoungKids) 3 else 2)) list.add(ResourceType.SEMAK_BUAH)
        if (list.isEmpty()) {
            list.addAll(listOf(ResourceType.POKOK_BALAK, ResourceType.BATU_BULAT, ResourceType.TANAH_LIAT, ResourceType.SEMAK_BUAH, ResourceType.ROTAN))
        }
        return list
    }

    private fun wander(settler: Settler, world: WorldEngine) {
        val radius = 18f
        settler.currentAction = ActionType.MERANTAU
        var chosenX = settler.x
        var chosenY = settler.y
        for (attempt in 0..8) {
            val rx = (settler.x + (rng.nextFloat() - 0.5f) * radius * 2f).coerceIn(4f, world.gridSize - 5f)
            val ry = (settler.y + (rng.nextFloat() - 0.5f) * radius * 2f).coerceIn(4f, world.gridSize - 5f)
            if (!world.isWater(rx, ry) && world.canReach(settler.x, settler.y, rx, ry)) {
                chosenX = rx
                chosenY = ry
                break
            }
        }
        settler.targetX = chosenX
        settler.targetY = chosenY
        settler.thoughtText = trBg("Exploring the area for opportunities & new resources.", "Meneroka sekitar mencari peluang & sumber baharu.")
    }
}
