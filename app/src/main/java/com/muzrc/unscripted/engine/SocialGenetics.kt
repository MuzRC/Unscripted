package com.muzrc.unscripted.engine

import java.security.SecureRandom
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class SocialGenetics(private val rng: SecureRandom) {

    fun updateAll(world: WorldEngine, dt: Float) {
        updatePregnanciesAndBirths(world, dt)
        updateChildhoodMaturation(world, dt)
    }

    fun runPeriodicSocialPulse(world: WorldEngine) {
        evaluateCourtshipAndMarriage(world)
        evaluateVillageChiefs(world)
        evaluateSatelliteMigration(world)
        evaluateInterVillageConflict(world)
    }

    /**
     * 1. Perkahwinan Organik: Skor keserasian 0-100 + Hidden Spark + Penapis Pertalian Darah
     */
    private fun evaluateCourtshipAndMarriage(world: WorldEngine) {
        val singles = world.settlers.filter {
            it.isAlive && it.spouseId == null && it.ageYears >= world.config.adultAge && it.health > 50f && it.hunger < 70f
        }
        if (singles.size < 2) return

        val pairedThisTick = mutableSetOf<Int>()
        for (a in singles) {
            if (a.id in pairedThisTick || a.gender != Gender.LELAKI) continue
            val candidate = singles.firstOrNull { b ->
                b.id !in pairedThisTick &&
                    b.gender == Gender.PEREMPUAN &&
                    b.villageId == a.villageId &&
                    hypot(a.x - b.x, a.y - b.y) <= 18f &&
                    !areBloodRelatives(a, b)
            } ?: continue

            val compat = computeCompatibility(a, candidate)
            if (compat >= 62f && rng.nextInt(100) < 35) {
                a.spouseId = candidate.id
                candidate.spouseId = a.id
                a.adjustAffinity(candidate.id, 45f)
                candidate.adjustAffinity(a.id, 45f)
                a.morale = (a.morale + 18f).coerceAtMost(100f)
                candidate.morale = (candidate.morale + 18f).coerceAtMost(100f)
                pairedThisTick.add(a.id)
                pairedThisTick.add(candidate.id)

                val msg = "${a.displayName} dan ${candidate.displayName} mengikat kasih sebagai pasangan hidup."
                a.addDiary("T${world.currentYear}: Berkahwin dengan ${candidate.displayName}.")
                candidate.addDiary("T${world.currentYear}: Berkahwin dengan ${a.displayName}.")
                world.chronicle.recordHistoric(world.currentYear, world.currentDay, msg, a.x, a.y, 6)
            }
        }
    }

    private fun areBloodRelatives(a: Settler, b: Settler): Boolean {
        if (a.id == b.id) return true
        if (b.id in a.parentIds || a.id in b.parentIds) return true
        if (b.id in a.childrenIds || a.id in b.childrenIds) return true
        if (a.parentIds.isNotEmpty() && b.parentIds.isNotEmpty()) {
            if (a.parentIds.any { it in b.parentIds }) return true
        }
        return false
    }

    private fun computeCompatibility(a: Settler, b: Settler): Float {
        var score = 38f
        // Kesamaan sifat & toleransi
        val shared = a.traits.intersect(b.traits).size
        score += shared * 12f
        if (a.traits.contains(Trait.PENYAYANG) || b.traits.contains(Trait.PENYAYANG)) score += 10f
        if (a.traits.contains(Trait.AGRESIF) && b.traits.contains(Trait.PENAKUT)) score -= 14f
        // Jarak IQ & umur
        val iqDiff = abs(a.iq - b.iq)
        score += (18f - iqDiff * 0.25f).coerceIn(-10f, 18f)
        val ageDiff = abs(a.ageYears - b.ageYears)
        if (ageDiff > 16f) score -= 18f
        // Affinity semasa
        score += ((a.affinityMap[b.id] ?: 10f) * 0.25f)
        // Hidden Spark deterministik untuk pasangan (0..22)
        val pairHash = abs((min(a.id, b.id) * 73856093) xor (max(a.id, b.id) * 19349663)) % 23
        score += pairHash.toFloat()
        return score.coerceIn(0f, 100f)
    }

    /**
     * 2. Kehamilan, Kelahiran & Pewarisan Genetik IQ (purata ±12 + 3% lompatan gen)
     */
    private fun updatePregnanciesAndBirths(world: WorldEngine, dt: Float) {
        val newborns = mutableListOf<Settler>()
        val maxPopCap = when (world.config.mapSize) {
            MapSizePreset.SEDERHANA -> 95
            MapSizePreset.LUAS -> 160
            MapSizePreset.RAKSASA -> 220
        }

        for (s in world.settlers) {
            if (!s.isAlive || s.gender != Gender.PEREMPUAN) continue

            if (s.pregnancyTimer >= 0f) {
                s.pregnancyTimer -= dt
                if (s.pregnancyTimer <= 0f) {
                    s.pregnancyTimer = -1f
                    val father = s.spouseId?.let { fid -> world.settlers.firstOrNull { it.id == fid } }
                    val baby = createBaby(s, father, world)
                    newborns.add(baby)
                    world.chronicle.totalBirths++
                    s.childrenIds.add(baby.id)
                    father?.childrenIds?.add(baby.id)

                    val msg = "Kelahiran baharu! ${s.displayName} melahirkan ${baby.displayName} (Generasi ${baby.generation}, IQ ${baby.iq})."
                    s.addDiary("T${world.currentYear}: Melahirkan ${baby.displayName}.")
                    father?.addDiary("T${world.currentYear}: Menimang cahaya mata, ${baby.displayName}.")
                    world.chronicle.recordHistoric(world.currentYear, world.currentDay, msg, s.x, s.y, 6)

                    if (s.childrenIds.size >= 5 && s.title.isBlank()) {
                        s.title = "Ibu Kampung"
                    }
                    // Hormat naik kepada ibu
                    world.broadcastRespect(s.id, s.villageId, 4f)
                }
            } else if (
                world.settlers.size + newborns.size < maxPopCap &&
                s.spouseId != null &&
                s.ageYears in world.config.adultAge.toFloat()..44f &&
                s.health > 70f &&
                s.hunger < 55f &&
                s.thirst < 55f &&
                s.childrenIds.size < 6
            ) {
                val spouse = world.settlers.firstOrNull { it.id == s.spouseId && it.isAlive }
                val hasHut = world.findNearestStructure(s.x, s.y, listOf(StructureType.PONDOK_KEKAL, StructureType.PONDOK_DAUN), 35f) != null
                if (spouse != null && hypot(spouse.x - s.x, spouse.y - s.y) < 16f) {
                    // Peluang mengandung semula jadi setiap saat simulasi (lebih tinggi jika ada pondok)
                    val chancePerSec = if (hasHut) 0.0014f else 0.00055f
                    if (rng.nextFloat() < chancePerSec * dt) {
                        // ~0.65 tahun simulasi (sekitar 15 hari untuk nisbah 1:24)
                        s.pregnancyTimer = (world.config.daysPerYear * 60f) * 0.65f
                        s.thoughtText = "Sedang mengandungkan zuriat baharu..."
                    }
                }
            }
        }

        world.settlers.addAll(newborns)
    }

    private fun createBaby(mother: Settler, father: Settler?, world: WorldEngine): Settler {
        val gender = if (rng.nextBoolean()) Gender.LELAKI else Gender.PEREMPUAN
        val baseName = world.generateNextPersonName(gender)
        val fatherBase = father?.baseName ?: mother.baseName
        val clan = father?.clanName ?: mother.clanName
        val gen = max(mother.generation, father?.generation ?: mother.generation) + 1

        // Pewarisan IQ: purata ibu bapa ±12 + 3% lompatan gen (mutasi genius/unik)
        val avgIq = ((mother.iq + (father?.iq ?: mother.iq)) / 2)
        val mutatedIq = if (rng.nextInt(100) < 3) {
            if (rng.nextBoolean()) (avgIq + 22 + rng.nextInt(12)) else (avgIq - 18)
        } else {
            avgIq + rng.nextInt(25) - 12
        }.coerceIn(15, 99)

        // 30% genetik: warisi 1 sifat awal dari ibu atau bapa; 70% lagi dikunci semasa membesar (didikan)
        val geneticPool = (mother.traits + (father?.traits ?: emptySet())).toList()
        val initialTraits = mutableSetOf<Trait>()
        if (geneticPool.isNotEmpty() && rng.nextInt(100) < 75) {
            initialTraits.add(geneticPool[rng.nextInt(geneticPool.size)])
        }

        val baby = Settler(
            id = world.allocateId(),
            baseName = baseName,
            displayName = baseName,
            clanName = clan,
            fatherName = fatherBase,
            gender = gender,
            generation = gen,
            ageYears = 0.1f,
            iq = mutatedIq,
            traits = initialTraits,
            skinColorHex = if (rng.nextBoolean()) mother.skinColorHex else (father?.skinColorHex ?: mother.skinColorHex),
            clothesColorHex = mother.clothesColorHex,
            hairColorHex = father?.hairColorHex ?: mother.hairColorHex,
            x = mother.x + (rng.nextFloat() - 0.5f) * 1.2f,
            y = mother.y + (rng.nextFloat() - 0.5f) * 1.2f,
            traitsLocked = false,
            villageId = mother.villageId,
            curiosity = ((mother.curiosity + (father?.curiosity ?: 50f)) / 2f).coerceIn(20f, 95f)
        )
        baby.parentIds.add(mother.id)
        if (father != null) baby.parentIds.add(father.id)
        baby.displayName = world.formatEvolvedName(baby, world.civStage)
        baby.addDiary("T${world.currentYear}: Lahir di ${world.getVillageName(baby.villageId)}.")
        return baby
    }

    /**
     * 3. Pembentukan Sifat 70% Didikan Persekitaran ketika Kanak-Kanak -> Remaja (umur 12)
     */
    private fun updateChildhoodMaturation(world: WorldEngine, dt: Float) {
        for (s in world.settlers) {
            if (!s.isAlive || s.traitsLocked) continue

            // Pantau suasana membesar: lapar/stres vs tenang/selamat
            val envDelta = when {
                s.morale >= 65f && s.hunger < 55f -> 0.4f
                s.hunger > 75f || s.morale < 35f -> -0.6f
                else -> 0.05f
            }
            s.childhoodUpbringingScore = (s.childhoodUpbringingScore + envDelta * dt).coerceIn(-100f, 100f)

            if (s.ageYears >= 12f) {
                s.traitsLocked = true
                val nurtureTrait = when {
                    s.childhoodUpbringingScore >= 12f -> listOf(Trait.RAJIN, Trait.PEMURAH, Trait.PENYAYANG, Trait.INGIN_TAHU)[rng.nextInt(4)]
                    s.childhoodUpbringingScore <= -10f -> listOf(Trait.TAMAK, Trait.AGRESIF, Trait.PENAKUT, Trait.BERANI)[rng.nextInt(4)]
                    else -> Trait.entries[rng.nextInt(Trait.entries.size)]
                }
                s.traits.add(nurtureTrait)
                s.addDiary("T${world.currentYear}: Membesar remaja dengan perwatakan ${nurtureTrait.label}.")
            }
        }
    }

    /**
     * 4. Ketua Kampung Semula Jadi (Social Gravity & Respect Graph)
     */
    private fun evaluateVillageChiefs(world: WorldEngine) {
        for (s in world.settlers) s.isChief = false

        for (village in world.villages) {
            val members = world.settlers.filter { it.isAlive && it.villageId == village.id }
            if (members.size < 6) {
                village.chiefId = null
                continue
            }

            var bestCandidate: Settler? = null
            var bestScore = 0f

            for (cand in members) {
                if (cand.ageYears < world.config.adultAge) continue
                val avgRespect = members.map { m -> m.respectMap[cand.id] ?: 20f }.average().toFloat()
                val wisdomBonus = ((cand.ageYears - world.config.adultAge) * 0.45f).coerceIn(0f, 18f)
                val serviceBonus = (cand.craftsCreated * 3f + cand.huntsCompleted * 2.5f + cand.healsGiven * 5f).coerceAtMost(28f)
                val iqBonus = cand.iq * 0.15f
                val total = avgRespect + wisdomBonus + serviceBonus + iqBonus
                if (total > bestScore) {
                    bestScore = total
                    bestCandidate = cand
                }
            }

            if (bestCandidate != null && bestScore >= 36f) {
                bestCandidate.isChief = true
                if (village.chiefId != bestCandidate.id) {
                    val prevId = village.chiefId
                    village.chiefId = bestCandidate.id
                    if (bestCandidate.title.isBlank()) bestCandidate.title = "Tetua ${village.name}"
                    if (prevId == null) {
                        world.chronicle.recordHistoric(
                            world.currentYear, world.currentDay,
                            "${bestCandidate.displayName} secara semula jadi dihormati sebagai Tetua Kampung ${village.name}.",
                            bestCandidate.x, bestCandidate.y, 7
                        )
                    } else {
                        world.chronicle.recordLive(
                            world.currentYear, world.currentDay,
                            "${bestCandidate.displayName} kini menjadi rujukan utama di ${village.name}.",
                            bestCandidate.x, bestCandidate.y, 5
                        )
                    }
                }
            } else {
                village.chiefId = null
            }
        }
    }

    /**
     * 5. Sistem Barter Sesama Settler (Need-Surplus Utility Swap)
     */
    fun tryBarter(a: Settler, b: Settler, world: WorldEngine): Boolean {
        if (a.id == b.id || !a.isAlive || !b.isAlive) return false
        if ((a.affinityMap[b.id] ?: 10f) < -25f) return false // Bermusuhan -> enggan berdagang

        val tradeables = listOf(
            ItemType.DAGING_SALAI, ItemType.BUAH, ItemType.HERBA,
            ItemType.LEMBING, ItemType.KAPAK_BATU, ItemType.CANGKUL,
            ItemType.PAKAIAN_KULIT, ItemType.KENDI_AIR
        )

        val aOffers = tradeables.filter { a.countItem(it) >= 2 || (it == ItemType.LEMBING && a.countItem(it) >= 2) }
        val bOffers = tradeables.filter { b.countItem(it) >= 2 || (it == ItemType.LEMBING && b.countItem(it) >= 2) }
        if (aOffers.isEmpty() || bOffers.isEmpty()) return false

        for (itemA in aOffers) {
            for (itemB in bOffers) {
                if (itemA == itemB) continue
                val aValGive = CraftRules.subjectiveItemValue(a, itemA, isOwnedBySettler = true)
                val aValGet = CraftRules.subjectiveItemValue(a, itemB, isOwnedBySettler = false)
                val bValGive = CraftRules.subjectiveItemValue(b, itemB, isOwnedBySettler = true)
                val bValGet = CraftRules.subjectiveItemValue(b, itemA, isOwnedBySettler = false)

                // Menang-menang untuk kedua-dua pihak
                if (aValGet > aValGive * 1.15f && bValGet > bValGive * 1.15f) {
                    if (a.removeItem(itemA, 1) && b.removeItem(itemB, 1)) {
                        a.addItem(itemB, 1)
                        b.addItem(itemA, 1)
                        a.adjustAffinity(b.id, 6f)
                        b.adjustAffinity(a.id, 6f)
                        a.adjustRespect(b.id, 3f)
                        b.adjustRespect(a.id, 3f)
                        a.currentAction = ActionType.BARTER
                        b.currentAction = ActionType.BARTER
                        a.thoughtText = "Tukar ${itemA.label} dengan ${itemB.label} milik ${b.displayName}."
                        b.thoughtText = "Tukar ${itemB.label} dengan ${itemA.label} milik ${a.displayName}."
                        world.chronicle.recordLive(
                            world.currentYear, world.currentDay,
                            "${a.displayName} berbarter ${itemA.label} dengan ${itemB.label} bersama ${b.displayName}.",
                            a.x, a.y, 4
                        )
                        return true
                    }
                }
            }
        }
        return false
    }

    /**
     * 6. Pembukaan Kampung Satelit Kedua (Push-Pull Migration Math)
     */
    private fun evaluateSatelliteMigration(world: WorldEngine) {
        if (world.villages.size >= 2) return
        val v1 = world.villages.firstOrNull() ?: return
        val v1Members = world.settlers.filter { it.isAlive && it.villageId == 1 }
        val crowdingThreshold = if (world.config.mapSize == MapSizePreset.SEDERHANA) 18 else 28
        if (v1Members.size < crowdingThreshold) return

        // Cari pasangan muda sihat yang ada sifat peneroka / cukup berani
        val leader = v1Members.firstOrNull { s ->
            s.spouseId != null &&
                !s.isChief &&
                s.ageYears in world.config.adultAge.toFloat()..35f &&
                s.health > 75f &&
                (s.curiosity >= 55f || s.traits.contains(Trait.INGIN_TAHU))
        } ?: return
        val spouse = v1Members.firstOrNull { it.id == leader.spouseId && it.isAlive } ?: return

        // Cari zon subur jauh dari Kampung 1 (sekurang-kurangnya 38% lebar peta)
        val minShift = world.gridSize * 0.36f
        val newSpot = world.findFertileMigrationSpot(v1.centerX, v1.centerY, minShift) ?: return

        val newVillageId = 2
        val newVillageName = "Bukit Timur"
        world.villages.add(
            VillageInfo(
                id = newVillageId,
                name = newVillageName,
                centerX = newSpot.first,
                centerY = newSpot.second,
                founderName = leader.displayName,
                foundedYear = world.currentYear
            )
        )

        val pioneers = mutableListOf(leader, spouse)
        // Ajak anak-anak mereka + sehingga 2 orang muda bujang yang rapat
        pioneers.addAll(v1Members.filter { it.id in leader.childrenIds || it.id in spouse.childrenIds })
        pioneers.addAll(
            v1Members.filter { it !in pioneers && it.spouseId == null && it.ageYears >= world.config.adultAge && !it.isChief }
                .take(2)
        )

        for (p in pioneers) {
            p.villageId = newVillageId
            p.migrationTargetX = newSpot.first + (rng.nextFloat() - 0.5f) * 4f
            p.migrationTargetY = newSpot.second + (rng.nextFloat() - 0.5f) * 4f
            p.currentAction = ActionType.HIJRAH
            p.targetX = p.migrationTargetX
            p.targetY = p.migrationTargetY
            p.thoughtText = "Kampung asal makin sesak — berhijrah membuka $newVillageName!"
            p.decisionCooldown = 6f
        }
        if (leader.title.isBlank()) leader.title = "Peneroka Timur"

        world.chronicle.recordHistoric(
            world.currentYear, world.currentDay,
            "Kesesakan mendorong ${leader.displayName} bersama ${pioneers.size} perintis berhijrah membuka kampung satelit baharu: $newVillageName!",
            newSpot.first, newSpot.second, 9
        )
    }

    /**
     * 7. Konflik & Rampasan Sumber Antara Kampung (Tanpa Skrip - Desperation Math)
     */
    private fun evaluateInterVillageConflict(world: WorldEngine) {
        if (world.villages.size < 2) return
        val v1 = world.villages[0]
        val v2 = world.villages[1]

        // Semak kedua-dua arah: kampung yang kebuluran serbu kampung yang masih ada stok makanan
        checkVillageDesperationRaid(v1, v2, world)
        checkVillageDesperationRaid(v2, v1, world)
    }

    private fun checkVillageDesperationRaid(attackerVillage: VillageInfo, targetVillage: VillageInfo, world: WorldEngine) {
        val ownFood = world.structures.filter { it.villageId == attackerVillage.id && it.type == StructureType.RAK_SALAI }.sumOf { it.storedFood }
        if (ownFood > 0) return

        val targetRack = world.structures.firstOrNull {
            it.villageId == targetVillage.id && it.type == StructureType.RAK_SALAI && it.storedFood > 0
        } ?: return

        val desperateRaiders = world.settlers.filter { s ->
            s.isAlive &&
                s.villageId == attackerVillage.id &&
                s.ageYears >= world.config.adultAge &&
                s.hunger >= 78f &&
                s.currentAction != ActionType.SERBU &&
                (s.traits.contains(Trait.AGRESIF) || s.traits.contains(Trait.TAMAK) || s.generation >= 3)
        }.take(2)

        if (desperateRaiders.isEmpty()) return

        for (r in desperateRaiders) {
            r.currentAction = ActionType.SERBU
            r.targetStructureId = targetRack.id
            r.targetX = targetRack.x
            r.targetY = targetRack.y
            r.thoughtText = "Stok kem habis & terlalu lapar! Cuba merampas makanan dari ${targetVillage.name}."
            r.decisionCooldown = 5f
        }
        world.chronicle.recordHistoric(
            world.currentYear, world.currentDay,
            "Krisis kelaparan memaksa ${desperateRaiders.first().displayName} dari ${attackerVillage.name} bergerak merampas stok makanan di ${targetVillage.name}!",
            targetRack.x, targetRack.y, 8
        )
    }

    fun handleRaidArrival(raider: Settler, targetRack: Structure, world: WorldEngine) {
        val defenders = world.settlers.filter {
            it.isAlive && it.villageId == targetRack.villageId && hypot(it.x - targetRack.x, it.y - targetRack.y) <= 16f
        }

        if (targetRack.storedFood > 0) {
            val stolen = min(2, targetRack.storedFood)
            targetRack.storedFood -= stolen
            raider.addItem(ItemType.DAGING_SALAI, stolen)
        }

        if (defenders.isNotEmpty()) {
            val defender = defenders.first()
            // Pertembungan: kedua-dua pihak berisiko cedera
            val raiderArmed = raider.countItem(ItemType.LEMBING) > 0 || raider.countItem(ItemType.KAPAK_BATU) > 0
            val defArmed = defender.countItem(ItemType.LEMBING) > 0 || defender.countItem(ItemType.KAPAK_BATU) > 0

            val dmgToRaider = if (defArmed) 32f else 18f
            val dmgToDef = if (raiderArmed) 28f else 14f

            raider.health = (raider.health - dmgToRaider).coerceAtLeast(0f)
            raider.ailment = AilmentType.LUKA_BERDARAH
            raider.ailmentSeverity = 55f
            raider.causeOfDeath = "pertempuran rampasan sumber"

            defender.health = (defender.health - dmgToDef).coerceAtLeast(0f)
            defender.ailment = AilmentType.LUKA_BERDARAH
            defender.ailmentSeverity = 45f
            defender.causeOfDeath = "mempertahankan stok kampung"

            // Social Gossip: seluruh kampung sasaran mencatat permusuhan terhadap penceroboh
            for (m in world.settlers.filter { it.villageId == targetRack.villageId }) {
                m.adjustAffinity(raider.id, -55f)
            }
            for (m in world.settlers.filter { it.villageId == raider.villageId }) {
                m.adjustAffinity(defender.id, -45f)
            }

            if (raider.title.isBlank()) raider.title = "Si Tangan Panjang"
            world.chronicle.recordHistoric(
                world.currentYear, world.currentDay,
                "Pertempuran meletus di ${world.getVillageName(targetRack.villageId)}! ${defender.displayName} menghalang pencerobohan ${raider.displayName}.",
                targetRack.x, targetRack.y, 8
            )
        } else {
            world.chronicle.recordLive(
                world.currentYear, world.currentDay,
                "${raider.displayName} berjaya mencuri bekalan dari ${world.getVillageName(targetRack.villageId)} tanpa disedari.",
                targetRack.x, targetRack.y, 6
            )
        }

        // Lari balik ke kampung asal
        val home = world.villages.firstOrNull { it.id == raider.villageId }
        raider.currentAction = ActionType.LARI
        raider.targetX = home?.centerX ?: (world.gridSize / 2f)
        raider.targetY = home?.centerY ?: (world.gridSize / 2f)
        raider.decisionCooldown = 4f
    }
}
