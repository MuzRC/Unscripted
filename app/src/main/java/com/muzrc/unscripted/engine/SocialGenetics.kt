package com.muzrc.unscripted.engine

import com.muzrc.unscripted.i18n.AppLocale
import com.muzrc.unscripted.i18n.trBg
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class SocialGenetics(private val rng: FastRng) {
    private val lastBarterSimSec = hashMapOf<Int, Double>()
    private var migrationBackoffUntilMacroDay: Int = 0

    fun updateAll(world: WorldEngine, dt: Float) {
        updatePregnanciesAndBirths(world, dt)
        updateChildhoodMaturation(world, dt)
    }

    fun runPeriodicSocialPulse(world: WorldEngine) {
        evaluateCourtshipAndMarriage(world)
        evaluateVillageChiefs(world)
        evaluateSatelliteMigration(world)
        evaluateCaravanTrade(world)
        evaluateKingdoms(world)
        evaluateInterVillageConflict(world)
        evaluateDiseaseContagion(world)
    }

    fun runMacroSocialDay(world: WorldEngine, dayIndex: Int) {
        if (dayIndex % 3 == 0) {
            evaluateCourtshipAndMarriage(world)
        }
        if (dayIndex % 4 == 0) {
            evaluateDiseaseContagion(world)
        }
        if (dayIndex % 6 == 0) {
            evaluateVillageChiefs(world)
            if (dayIndex >= migrationBackoffUntilMacroDay) {
                val founded = evaluateSatelliteMigration(world)
                if (!founded) {
                    migrationBackoffUntilMacroDay = dayIndex + 30
                }
            }
        }
        if (dayIndex % 12 == 0) {
            evaluateKingdoms(world)
        }
    }

    /**
     * 1. Perkahwinan Organik + Kahwin Rentas Kampung (Pendamaian Generasi, O(1) berhad)
     */
    private fun evaluateCourtshipAndMarriage(world: WorldEngine) {
        val adultAge = world.config.adultAge
        val singleMales = ArrayList<Settler>(64)
        val singleFemales = ArrayList<Settler>(64)
        val femalesByVillage = hashMapOf<Int, MutableList<Settler>>()

        for (s in world.settlers) {
            if (!s.isAlive || s.spouseId != null || s.ageYears < adultAge || s.health <= 50f || s.hunger >= 70f) continue
            if (s.gender == Gender.LELAKI) {
                singleMales.add(s)
            } else {
                singleFemales.add(s)
                femalesByVillage.getOrPut(s.villageId) { ArrayList() }.add(s)
            }
        }
        if (singleMales.isEmpty() || singleFemales.isEmpty()) return

        val pairedThisTick = hashSetOf<Int>()
        val maxMalesToCheck = min(singleMales.size, 14)
        val startOffset = rng.nextInt(singleMales.size)

        for (step in 0 until maxMalesToCheck) {
            val a = singleMales[(startOffset + step) % singleMales.size]
            if (a.id in pairedThisTick) continue

            var bestCandidate: Settler? = null
            var bestCompat = -1f

            // 1. Semak sehingga 14 calon wanita sekampung dahulu (jarak <= 45 -> d2 <= 2025)
            val sameVillageList = femalesByVillage[a.villageId]
            if (sameVillageList != null && sameVillageList.isNotEmpty()) {
                val nSame = sameVillageList.size
                val sampleSame = min(nSame, 14)
                val fOff = rng.nextInt(nSame)
                for (k in 0 until sampleSame) {
                    val b = sameVillageList[(fOff + k) % nSame]
                    if (b.id in pairedThisTick) continue
                    val dx = a.x - b.x
                    val dy = a.y - b.y
                    if (dx * dx + dy * dy > 2025f) continue
                    if (areBloodRelatives(a, b)) continue
                    val c = computeCompatibility(a, b)
                    if (c > bestCompat) {
                        bestCompat = c
                        bestCandidate = b
                    }
                }
            }

            // 2. Peluang kecil calon rentas kampung (sehingga 4 sampel supaya kekal pantas & organik)
            if (world.villages.size > 1 && (bestCandidate == null || rng.nextInt(100) < 18)) {
                val nAll = singleFemales.size
                val sampleCross = min(nAll, 6)
                val cOff = rng.nextInt(nAll)
                for (k in 0 until sampleCross) {
                    val b = singleFemales[(cOff + k) % nAll]
                    if (b.villageId == a.villageId || b.id in pairedThisTick) continue
                    if ((a.affinityMap[b.id] ?: 10f) <= -35f) continue
                    if (areBloodRelatives(a, b)) continue
                    val c = computeCompatibility(a, b)
                    if (c > bestCompat) {
                        bestCompat = c
                        bestCandidate = b
                    }
                }
            }

            val candidate = bestCandidate ?: continue
            val crossVillage = a.villageId != candidate.villageId

            if (bestCompat >= 50f && rng.nextInt(100) < 68) {
                a.spouseId = candidate.id
                candidate.spouseId = a.id
                a.adjustAffinity(candidate.id, 45f)
                candidate.adjustAffinity(a.id, 45f)
                a.morale = (a.morale + 18f).coerceAtMost(100f)
                candidate.morale = (candidate.morale + 18f).coerceAtMost(100f)
                pairedThisTick.add(a.id)
                pairedThisTick.add(candidate.id)

                world.spawnFloatingIcon("❤️", (a.x + candidate.x) / 2f, (a.y + candidate.y) / 2f)

                if (crossVillage) {
                    val oldVillageId = candidate.villageId
                    val oldVillageName = world.getVillageName(oldVillageId)
                    val newVillageName = world.getVillageName(a.villageId)
                    // Pendamaian organik: eratkan hubungan wakil kedua-dua kampung (terhad 12 wakil/kampung -> sifar lag O(N^2))
                    val repsA = ArrayList<Settler>(12)
                    val repsB = ArrayList<Settler>(12)
                    for (m in world.settlers) {
                        if (!m.isAlive) continue
                        if (m.villageId == a.villageId && repsA.size < 12) {
                            repsA.add(m)
                        } else if (m.villageId == oldVillageId && repsB.size < 12) {
                            repsB.add(m)
                        }
                        if (repsA.size >= 12 && repsB.size >= 12) break
                    }
                    for (m1 in repsA) {
                        for (m2 in repsB) {
                            m1.adjustAffinity(m2.id, 18f)
                            m2.adjustAffinity(m1.id, 18f)
                        }
                    }
                    candidate.villageId = a.villageId
                    if (world.canReach(candidate.x, candidate.y, a.x, a.y)) {
                        candidate.targetX = a.x
                        candidate.targetY = a.y
                        candidate.currentAction = ActionType.MERANTAU
                    } else {
                        val destV = world.villages.firstOrNull { it.id == a.villageId }
                        val (nx, ny) = world.findNearestDryBuildSpot(destV?.centerX ?: a.x, destV?.centerY ?: a.y)
                        candidate.x = nx
                        candidate.y = ny
                        candidate.targetX = nx
                        candidate.targetY = ny
                    }
                    if (a.title.isBlank()) a.title = trBg("Peacemaker", "Pendamai")
                    val msg = trBg("Cross-village marriage! ${a.displayName} ($newVillageName) and ${candidate.displayName} ($oldVillageName) united, easing tensions between two settlements.", "Perkahwinan rentas kampung! ${a.displayName} ($newVillageName) dan ${candidate.displayName} ($oldVillageName) bersatu, meredakan ketegangan dua penempatan.")
                    a.addDiary(trBg("Y${world.currentYear}: Married across villages to ${candidate.displayName}.", "T${world.currentYear}: Berkahwin rentas kampung dengan ${candidate.displayName}."))
                    candidate.addDiary(trBg("Y${world.currentYear}: Moved to $newVillageName after marrying ${a.displayName}.", "T${world.currentYear}: Berhijrah ke $newVillageName selepas berkahwin dengan ${a.displayName}."))
                    world.chronicle.recordHistoric(world.currentYear, world.currentDay, msg, a.x, a.y, 8)
                } else {
                    val msg = trBg("${a.displayName} and ${candidate.displayName} bonded as life partners.", "${a.displayName} dan ${candidate.displayName} mengikat kasih sebagai pasangan hidup.")
                    a.addDiary(trBg("Y${world.currentYear}: Married ${candidate.displayName}.", "T${world.currentYear}: Berkahwin dengan ${candidate.displayName}."))
                    candidate.addDiary(trBg("Y${world.currentYear}: Married ${a.displayName}.", "T${world.currentYear}: Berkahwin dengan ${a.displayName}."))
                    world.chronicle.recordHistoric(world.currentYear, world.currentDay, msg, a.x, a.y, 6)
                }
            }
        }
    }

    private fun areBloodRelatives(a: Settler, b: Settler): Boolean {
        if (a.id == b.id) return true
        if (b.id in a.parentIds || a.id in b.parentIds) return true
        if (b.id in a.childrenIds || a.id in b.childrenIds) return true
        if (a.parentIds.isNotEmpty() && b.parentIds.isNotEmpty()) {
            for (pid in a.parentIds) {
                if (pid in b.parentIds) return true
            }
        }
        return false
    }

    private fun computeCompatibility(a: Settler, b: Settler): Float {
        var score = 38f
        var shared = 0
        for (t in a.traits) {
            if (t in b.traits) shared++
        }
        score += shared * 12f
        if (a.traits.contains(Trait.PENYAYANG) || b.traits.contains(Trait.PENYAYANG)) score += 10f
        if (a.traits.contains(Trait.AGRESIF) && b.traits.contains(Trait.PENAKUT)) score -= 14f
        val iqDiff = abs(a.iq - b.iq)
        score += (18f - iqDiff * 0.25f).coerceIn(-10f, 18f)
        val ageDiff = abs(a.ageYears - b.ageYears)
        if (ageDiff > 20f) score -= 10f
        score += ((a.affinityMap[b.id] ?: 10f) * 0.25f)
        val pairHash = abs((min(a.id, b.id) * 73856093) xor (max(a.id, b.id) * 19349663)) % 23
        score += pairHash.toFloat()
        return score.coerceIn(0f, 100f)
    }

    /**
     * 2. Kehamilan, Kelahiran & Pewarisan Genetik IQ (purata ±12 + 3% lompatan gen)
     */
    private fun updatePregnanciesAndBirths(world: WorldEngine, dt: Float) {
        val newborns = mutableListOf<Settler>()
        val maxPopCap = world.maxSettlerCap
        val isMacroStep = dt > 2f

        // Kira populasi semasa setiap kampung dalam satu laluan ringkas untuk imbangan kepadatan tempatan
        val villagePopCounts = hashMapOf<Int, Int>()
        for (st in world.settlers) {
            if (st.isAlive) {
                villagePopCounts[st.villageId] = (villagePopCounts[st.villageId] ?: 0) + 1
            }
        }

        for (s in world.settlers) {
            if (!s.isAlive || s.gender != Gender.PEREMPUAN) continue

            if (s.pregnancyTimer >= 0f) {
                s.pregnancyTimer -= dt
                if (s.pregnancyTimer <= 0f) {
                    s.pregnancyTimer = -1f
                    // Had keras populasi dinamik mengikut saiz peta: jangan sesekali tembus maxPopCap
                    val remainingSlots = (maxPopCap - (world.settlers.size + newborns.size)).coerceAtLeast(0)
                    if (remainingSlots <= 0) continue

                    val father = s.spouseId?.let { fid -> world.findSettlerById(fid) }
                    // Peluang kelahiran: 6% Triplet (kembar 3), 16% Kembar 2, 78% Tunggal
                    val multiRoll = rng.nextInt(100)
                    val desiredCount = when {
                        multiRoll < 6 -> 3
                        multiRoll < 22 -> 2
                        else -> 1
                    }
                    val birthCount = min(desiredCount, remainingSlots)
                    val babies = mutableListOf<Settler>()
                    repeat(birthCount) {
                        val baby = createBaby(s, father, world)
                        babies.add(baby)
                        newborns.add(baby)
                        world.chronicle.totalBirths++
                        s.childrenIds.add(baby.id)
                        father?.childrenIds?.add(baby.id)
                    }
                    villagePopCounts[s.villageId] = (villagePopCounts[s.villageId] ?: 0) + birthCount
                    world.spawnFloatingIcon("❤️", s.x, s.y)

                    val namesList = babies.joinToString(", ") { it.displayName }
                    val firstBaby = babies.first()
                    val msg = when (birthCount) {
                        3 -> trBg("Triplets Born! ${s.displayName} gave birth to $namesList (Generation ${firstBaby.generation})!", "Kelahiran Kembar Tiga (Triplet)! ${s.displayName} melahirkan $namesList (Generasi ${firstBaby.generation})!")
                        2 -> trBg("Twins Born! ${s.displayName} gave birth to $namesList (Generation ${firstBaby.generation})!", "Kelahiran Kembar Dua! ${s.displayName} melahirkan $namesList (Generasi ${firstBaby.generation})!")
                        else -> trBg("New birth! ${s.displayName} gave birth to ${firstBaby.displayName} (Generation ${firstBaby.generation}, IQ ${firstBaby.iq}).", "Kelahiran baharu! ${s.displayName} melahirkan ${firstBaby.displayName} (Generasi ${firstBaby.generation}, IQ ${firstBaby.iq}).")
                    }
                    s.addDiary(trBg("Y${world.currentYear}: Gave birth to $namesList.", "T${world.currentYear}: Melahirkan $namesList."))
                    father?.addDiary(trBg("Y${world.currentYear}: Welcomed child: $namesList.", "T${world.currentYear}: Menimang cahaya mata: $namesList."))
                    world.chronicle.recordHistoric(world.currentYear, world.currentDay, msg, s.x, s.y, if (birthCount >= 2) 7 else 6)

                    if (s.childrenIds.size >= 5 && s.title.isBlank()) {
                        s.title = trBg("Village Matriarch", "Ibu Kampung")
                    }
                    world.broadcastRespect(s.id, s.villageId, if (birthCount >= 2) 7f else 4f)
                }
            } else {
                val curPop = world.settlers.size + newborns.size
                val fillRatio = curPop.toFloat() / max(1, maxPopCap).toFloat()
                val maxKidsPerMother = when {
                    fillRatio >= 0.85f -> 2
                    fillRatio >= 0.65f -> 3
                    fillRatio >= 0.45f -> 5
                    fillRatio >= 0.25f -> 7
                    else -> 9
                }
                if (
                    curPop < maxPopCap &&
                    s.spouseId != null &&
                    s.ageYears in world.config.adultAge.toFloat()..48f &&
                    s.health > 55f &&
                    s.hunger < 68f &&
                    s.thirst < 68f &&
                    s.childrenIds.size < maxKidsPerMother
                ) {
                    val spouse = s.spouseId?.let { sid -> world.findSettlerById(sid) }
                    if (spouse != null && (spouse.villageId == s.villageId || hypot(spouse.x - s.x, spouse.y - s.y) < 35f)) {
                        val hasGoodHouse = world.hasGoodHouseInVillage(s.villageId)
                        val hasHut = hasGoodHouse || world.hasAnyHouseInVillage(s.villageId)
                        val baseChance = when {
                            hasGoodHouse -> 0.0062f
                            hasHut -> 0.0048f
                            else -> 0.0020f
                        }
                        // Imbangan demografi mengikut nisbah kapasiti peta supaya kitaran generasi sentiasa hidup
                        val densityScale = when {
                            fillRatio >= 0.92f -> 0.14f
                            fillRatio >= 0.80f -> 0.26f
                            fillRatio >= 0.65f -> 0.42f
                            fillRatio >= 0.45f -> 0.68f
                            else -> 1.0f
                        }
                        val localPop = villagePopCounts[s.villageId] ?: 0
                        val villageCrowdingScale = when {
                            localPop >= 46 -> 0.35f
                            localPop >= 36 -> 0.65f
                            else -> 1.0f
                        }
                        val macroActivityFactor = if (isMacroStep) 0.36f else 1.0f
                        val randomFertilityBoost = 0.85f + rng.nextFloat() * 1.15f
                        val yearPaceScale = (12f / world.config.daysPerYear.coerceAtLeast(1)).coerceIn(1f, 2.5f)
                        val chancePerSec = baseChance * randomFertilityBoost * yearPaceScale * densityScale * villageCrowdingScale * macroActivityFactor
                        val rollProb = if (isMacroStep) {
                            1f - exp((-chancePerSec * dt).toDouble()).toFloat()
                        } else {
                            chancePerSec * dt
                        }
                        if (rng.nextFloat() < rollProb) {
                            s.pregnancyTimer = (world.config.daysPerYear * 60f) * 0.55f
                            s.thoughtText = trBg("Expecting a new child...", "Sedang mengandungkan zuriat baharu...")
                        }
                    }
                }
            }
        }

        if (newborns.isNotEmpty()) {
            world.settlers.addAll(newborns)
            world.registerNewSettlers(newborns)
        }
    }

    private fun createBaby(mother: Settler, father: Settler?, world: WorldEngine): Settler {
        val gender = if (rng.nextBoolean()) Gender.LELAKI else Gender.PEREMPUAN
        val baseName = world.generateNextPersonName(gender)
        val fatherBase = father?.baseName ?: mother.baseName
        val clan = father?.clanName ?: mother.clanName
        val gen = max(mother.generation, father?.generation ?: mother.generation) + 1

        val avgIq = ((mother.iq + (father?.iq ?: mother.iq)) / 2)
        val vid = mother.villageId
        val hasLibrary = world.countStructuresInVillage(vid, StructureType.MENARA_ILMU) > 0
        val hasPalace = world.countStructuresInVillage(vid, StructureType.ISTANA_DIRAJA) > 0
        val hallEduBonus = when {
            hasLibrary -> 8
            hasPalace -> 6
            world.countStructuresInVillage(vid, StructureType.BALAI_AGUNG) > 0 -> 4
            else -> 0
        }
        val mutatedIq = (if (rng.nextInt(100) < 3) {
            if (rng.nextBoolean()) (avgIq + 22 + rng.nextInt(12)) else (avgIq - 18)
        } else {
            avgIq + rng.nextInt(25) - 12
        } + hallEduBonus).coerceIn(15, 99)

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
        baby.addDiary(trBg("Y${world.currentYear}: Born in ${world.getVillageName(baby.villageId)}.", "T${world.currentYear}: Lahir di ${world.getVillageName(baby.villageId)}."))
        return baby
    }

    /**
     * 3. Pembentukan Sifat 70% Didikan Persekitaran (Kanak-Kanak -> Remaja 12 Tahun)
     */
    private fun updateChildhoodMaturation(world: WorldEngine, dt: Float) {
        for (s in world.settlers) {
            if (!s.isAlive || s.traitsLocked) continue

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
                s.addDiary(trBg("Y${world.currentYear}: Grew into youth with the ${nurtureTrait.label} trait.", "T${world.currentYear}: Membesar remaja dengan perwatakan ${nurtureTrait.label}."))
            }
        }
    }

    /**
     * 4. Ketua Kampung Semula Jadi (Respect Graph)
     */
    private fun evaluateVillageChiefs(world: WorldEngine) {
        val byVillage = hashMapOf<Int, MutableList<Settler>>()
        for (s in world.settlers) {
            s.isChief = false
            if (s.isAlive) {
                byVillage.getOrPut(s.villageId) { ArrayList() }.add(s)
            }
        }

        val adultAge = world.config.adultAge
        for (village in world.villages) {
            val members = byVillage[village.id]
            if (members == null || members.size < 6) {
                village.chiefId = null
                continue
            }

            // Pilih sehingga 24 calon terbaik & sampel sehingga 32 pengundi supaya kekal O(1) walaupun populasi 1000
            val candidates = if (members.size <= 24) {
                members.filter { it.ageYears >= adultAge }
            } else {
                members
                    .filter { it.ageYears >= adultAge }
                    .sortedByDescending { c ->
                        val w = ((c.ageYears - adultAge) * 0.45f).coerceIn(0f, 18f)
                        val sv = (c.craftsCreated * 3f + c.huntsCompleted * 2.5f + c.healsGiven * 5f).coerceAtMost(28f)
                        val inc = if (c.id == village.chiefId) 10f else 0f
                        w + sv + c.iq * 0.15f + inc
                    }
                    .take(24)
            }

            val mSize = members.size
            val voterStep = max(1, mSize / 32)
            var bestCandidate: Settler? = null
            var bestScore = 0f

            for (cand in candidates) {
                var respectSum = 0f
                var voterCount = 0
                var idx = 0
                while (idx < mSize) {
                    respectSum += (members[idx].respectMap[cand.id] ?: 20f)
                    voterCount++
                    idx += voterStep
                }
                val avgRespect = if (voterCount > 0) respectSum / voterCount else 20f
                val wisdomBonus = ((cand.ageYears - adultAge) * 0.45f).coerceIn(0f, 18f)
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
                    if (bestCandidate.title.isBlank()) bestCandidate.title = trBg("Elder of ${village.name}", "Tetua ${village.name}")
                    if (prevId == null) {
                        world.chronicle.recordHistoric(
                            world.currentYear, world.currentDay,
                            trBg("${bestCandidate.displayName} earned natural respect as Chief Elder of ${village.name}.", "${bestCandidate.displayName} secara semula jadi dihormati sebagai Tetua Kampung ${village.name}."),
                            bestCandidate.x, bestCandidate.y, 7
                        )
                    } else {
                        world.logLive(
                            world.currentYear, world.currentDay,
                            trBg("${bestCandidate.displayName} is now the respected leader of ${village.name}.", "${bestCandidate.displayName} kini menjadi rujukan utama di ${village.name}."),
                            bestCandidate.x, bestCandidate.y, 5
                        )
                    }
                    startVillageFestival(village, trBg("Inauguration of Chief ${bestCandidate.displayName}", "Pelantikan Tetua ${bestCandidate.displayName}"), 42f, world)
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
        if ((a.affinityMap[b.id] ?: 10f) < -25f) return false
        val nowSim = world.totalSimSeconds
        val lastA = lastBarterSimSec[a.id]
        val lastB = lastBarterSimSec[b.id]
        if ((lastA != null && nowSim - lastA < 22.0) || (lastB != null && nowSim - lastB < 22.0)) return false

        val tradeables = listOf(
            ItemType.DAGING_SALAI, ItemType.BUAH, ItemType.HERBA,
            ItemType.LEMBING, ItemType.KAPAK_BATU, ItemType.CANGKUL,
            ItemType.PAKAIAN_KULIT, ItemType.KENDI_AIR,
            ItemType.BIJIH_LOGAM, ItemType.ALAT_GANGSA, ItemType.SENJATA_BESI, ItemType.PERAHU_KAYU
        )

        val aOffers = tradeables.filter { a.countItem(it) >= 2 }
        val bOffers = tradeables.filter { b.countItem(it) >= 2 }
        if (aOffers.isEmpty() || bOffers.isEmpty()) return false

        for (itemA in aOffers) {
            for (itemB in bOffers) {
                if (itemA == itemB) continue
                if (a.countItem(itemB) >= 2 || b.countItem(itemA) >= 2) continue
                val aValGive = CraftRules.subjectiveItemValue(a, itemA, isOwnedBySettler = true)
                val aValGet = CraftRules.subjectiveItemValue(a, itemB, isOwnedBySettler = false)
                val bValGive = CraftRules.subjectiveItemValue(b, itemB, isOwnedBySettler = true)
                val bValGet = CraftRules.subjectiveItemValue(b, itemA, isOwnedBySettler = false)

                if (aValGet > aValGive * 1.15f && bValGet > bValGive * 1.15f) {
                    if (a.removeItem(itemA, 1) && b.removeItem(itemB, 1)) {
                        a.addItem(itemB, 1)
                        b.addItem(itemA, 1)
                        lastBarterSimSec[a.id] = nowSim
                        lastBarterSimSec[b.id] = nowSim
                        if (lastBarterSimSec.size > 1500) lastBarterSimSec.clear()
                        a.adjustAffinity(b.id, 6f)
                        b.adjustAffinity(a.id, 6f)
                        a.adjustRespect(b.id, 3f)
                        b.adjustRespect(a.id, 3f)
                        a.currentAction = ActionType.BARTER
                        b.currentAction = ActionType.BARTER
                        a.thoughtText = trBg("Traded ${itemA.label} for ${b.displayName}'s ${itemB.label}.", "Tukar ${itemA.label} dengan ${itemB.label} milik ${b.displayName}.")
                        b.thoughtText = trBg("Traded ${itemB.label} for ${a.displayName}'s ${itemA.label}.", "Tukar ${itemB.label} dengan ${itemA.label} milik ${a.displayName}.")
                        world.spawnFloatingIcon("🤝", (a.x + b.x) / 2f, (a.y + b.y) / 2f)
                        world.logLive(
                            world.currentYear, world.currentDay,
                            trBg("${a.displayName} bartered ${itemA.label} for ${itemB.label} with ${b.displayName}.", "${a.displayName} berbarter ${itemA.label} dengan ${itemB.label} bersama ${b.displayName}."),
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
     * 6. Ekspedisi Hijrah & Pembukaan Kawasan Penempatan Baharu (sehingga 4-8 kampung merata peta)
     */
    private fun evaluateSatelliteMigration(world: WorldEngine): Boolean {
        val maxVillages = when (world.config.mapSize) {
            MapSizePreset.SEDERHANA -> 6
            MapSizePreset.LUAS -> 9
            MapSizePreset.RAKSASA -> 12
            MapSizePreset.BENUA -> 18
        }
        if (world.villages.size >= maxVillages) return false
        // Tunggu ekspedisi hijrah semasa tiba dan mendirikan kem dahulu sebelum buka ekspedisi berikutnya
        if (world.settlers.any { it.isAlive && it.currentAction == ActionType.HIJRAH }) return false

        // Kampung bersedia menghantar perintis apabila sudah cukup ramai (>=14 jiwa) atau rumah sudah penuh (>=8 rumah & >=12 jiwa)
        val sourceVillage = world.villages.firstOrNull { v ->
            val pop = world.settlers.count { it.isAlive && it.villageId == v.id }
            val houses = world.countAllHousesInVillage(v.id)
            pop >= 14 || (houses >= 8 && pop >= 12)
        } ?: return false

        val members = world.settlers.filter { it.isAlive && it.villageId == sourceVillage.id }
        if (members.size < 10) return false

        // Cari tapak penempatan baharu yang subur & boleh dicapai (utamakan seberang sungai jika jambatan siap, atau lembah/hutan baharu)
        val minDist = when (world.config.mapSize) {
            MapSizePreset.SEDERHANA -> 44f
            MapSizePreset.LUAS -> 52f
            MapSizePreset.RAKSASA -> 58f
            MapSizePreset.BENUA -> 68f
        }
        val newSpot = world.findFertileMigrationSpotAwayFromAll(minDist, sourceVillage.centerX, sourceVillage.centerY) ?: return false

        val reachableMembers = members.filter { world.canReach(it.x, it.y, newSpot.first, newSpot.second) }
        // Pilih ketua ekspedisi: utamakan pasangan berkahwin bukan Tetua yang sihat & tinggi rasa ingin tahu/IQ
        val marriedLeader = reachableMembers
            .filter { s ->
                s.spouseId != null &&
                    !s.isChief &&
                    s.ageYears in world.config.adultAge.toFloat()..46f &&
                    s.health > 60f &&
                    reachableMembers.any { it.id == s.spouseId }
            }
            .maxByOrNull { it.curiosity + it.iq * 0.6f + (if (it.traits.contains(Trait.INGIN_TAHU)) 25f else 0f) }

        val pioneers = mutableListOf<Settler>()
        val leader: Settler
        if (marriedLeader != null) {
            leader = marriedLeader
            val spouse = reachableMembers.first { it.id == leader.spouseId }
            pioneers.add(leader)
            pioneers.add(spouse)
            pioneers.addAll(reachableMembers.filter { it !in pioneers && (it.id in leader.childrenIds || it.id in spouse.childrenIds) && it.ageYears < 14f })
        } else {
            // Sandaran: pilih 1 lelaki & 1 perempuan dewasa bujang yang bukan saudara darah untuk meneroka bersama
            val male = reachableMembers
                .filter { !it.isChief && it.gender == Gender.LELAKI && it.ageYears >= world.config.adultAge && it.health > 60f }
                .maxByOrNull { it.curiosity + it.iq } ?: return false
            val female = reachableMembers
                .filter { !it.isChief && it.gender == Gender.PEREMPUAN && it.ageYears >= world.config.adultAge && it.health > 60f && !areBloodRelatives(male, it) }
                .maxByOrNull { it.curiosity + it.iq } ?: return false
            leader = male
            pioneers.add(male)
            pioneers.add(female)
        }

        // Tambah sehingga 2-3 orang dewasa bujang tambahan (had kumpulan perintis 4-6 orang, tinggalkan sekurang-kurangnya 8 orang di kampung asal)
        val extraSlots = min(3, (members.size - 8 - pioneers.size).coerceAtLeast(0))
        if (extraSlots > 0) {
            pioneers.addAll(
                reachableMembers
                    .filter { it !in pioneers && !it.isChief && it.spouseId == null && it.ageYears >= world.config.adultAge && it.health > 60f }
                    .sortedByDescending { it.curiosity + it.iq }
                    .take(extraSlots)
            )
        }
        if (pioneers.size < 2) return false

        val newVillageId = (world.villages.maxOfOrNull { it.id } ?: 1) + 1
        val villageNames = if (AppLocale.isMalay) listOf(
            "Bukit Timur", "Lembah Utara", "Tanjung Baru", "Kuala Damai",
            "Padang Emas", "Muara Hijau", "Puncak Bayu", "Desa Rimba", "Teluk Indah", "Kota Kinabatangan", "Lembah Mutiara", "Bukit Permata", "Tanjung Naga", "Pantai Nilam", "Sungai Perak", "Rimban Jaya", "Gunung Emas", "Kuala Seri", "Bandar Angsana", "Hulu Pelangi"
        ) else listOf(
            "East Ridge", "North Valley", "New Cape", "Peaceful Creek",
            "Golden Plains", "Green Estuary", "Breeze Peak", "Forest Hamlet", "Clear Bay", "Kinabatangan Town", "Pearl Valley", "Gemstone Hill", "Dragon Cape", "Sapphire Coast", "Silver River", "Timber Haven", "Gold Mount", "Seri Mouth", "Angsana Town", "Rainbow Reach"
        )
        val existingNames = world.villages.map { it.name }.toSet()
        val newVillageName = villageNames.getOrNull(newVillageId - 2)?.takeIf { it !in existingNames }
            ?: villageNames.firstOrNull { it !in existingNames }
            ?: trBg("Settlement $newVillageId", "Penempatan $newVillageId")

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

        for (p in pioneers) {
            p.villageId = newVillageId
            // Bekalkan makanan perjalanan supaya perintis tiba dengan selamat
            if (p.totalFoodInBag() < 2) p.addItem(ItemType.DAGING_SALAI, 2)
            p.migrationTargetX = (newSpot.first + (rng.nextFloat() - 0.5f) * 3.5f).coerceIn(5f, world.gridSize - 6f)
            p.migrationTargetY = (newSpot.second + (rng.nextFloat() - 0.5f) * 3.5f).coerceIn(5f, world.gridSize - 6f)
            p.currentAction = ActionType.HIJRAH
            p.targetX = p.migrationTargetX
            p.targetY = p.migrationTargetY
            p.thoughtText = trBg("Leading pioneers to settle $newVillageName!", "Membawa kumpulan perintis berhijrah membuka $newVillageName!")
            p.decisionCooldown = 6f
        }
        if (leader.title.isBlank()) {
            leader.title = trBg("Founder of $newVillageName", "Peneroka $newVillageName")
        }

        world.spawnFloatingIcon("🏕️", leader.x, leader.y)
        world.chronicle.recordHistoric(
            world.currentYear, world.currentDay,
            trBg("🏕️ ${leader.displayName} and ${pioneers.size} pioneers from ${sourceVillage.name} set out to found a new settlement: $newVillageName!", "🏕️ ${leader.displayName} bersama ${pioneers.size} perintis dari ${sourceVillage.name} berangkat berhijrah membuka kawasan baharu: $newVillageName!"),
            newSpot.first, newSpot.second, 9
        )
         return true
    }

    fun startVillageFestival(village: VillageInfo, reason: String, durationSec: Float, world: WorldEngine) {
        if (village.festivalTimer > 5f) return
        val grandHall = world.findNearestStructure(village.centerX, village.centerY, listOf(StructureType.BALAI_AGUNG), 38f)
        val hasVenue = grandHall != null || world.findNearestStructure(village.centerX, village.centerY, listOf(StructureType.UNGGUN_API), 35f) != null
        if (!hasVenue) return
        village.festivalTimer = durationSec
        village.festivalReason = reason
        world.spawnFloatingIcon("🎉", village.centerX, village.centerY)
        val venueTitle = if (grandHall != null) trBg("Grand Festival at ${village.name} Hall", "Pesta Agung di Balai ${village.name}") else trBg("Campfire Festival in ${village.name}", "Pesta Unggun Api di ${village.name}")
        world.chronicle.recordHistoric(
            world.currentYear, world.currentDay,
            trBg("$venueTitle! Settlers gathered to celebrate $reason.", "$venueTitle! Penduduk berkumpul meraikan $reason."),
            village.centerX, village.centerY, 6
        )
    }

    fun computeInterVillageRelation(v1Id: Int, v2Id: Int, world: WorldEngine): Float {
        val m1 = world.settlers.filter { it.isAlive && it.villageId == v1Id }.take(8)
        val m2 = world.settlers.filter { it.isAlive && it.villageId == v2Id }.take(8)
        if (m1.isEmpty() || m2.isEmpty()) return 10f
        var sum = 0f
        var count = 0
        for (a in m1) {
            for (b in m2) {
                sum += (a.affinityMap[b.id] ?: 10f)
                count++
            }
        }
        return if (count == 0) 10f else (sum / count).coerceIn(-100f, 100f)
    }

    /**
     * 7. Karavan Barter Antara Kampung (Jika Aman)
     */
    private fun evaluateCaravanTrade(world: WorldEngine) {
        if (world.villages.size < 2 || world.isNight()) return
        if (world.settlers.count { it.currentAction == ActionType.KARAVAN } >= 2) return
        if (rng.nextInt(100) >= 24) return

        val fromV = world.villages[rng.nextInt(world.villages.size)]
        val others = world.villages.filter { it.id != fromV.id }
        if (others.isEmpty()) return
        val toV = others[rng.nextInt(others.size)]

        val fromMembers = world.settlers.filter { it.isAlive && it.villageId == fromV.id }
        if (fromMembers.isEmpty()) return

        if (!world.canReach(fromV.centerX, fromV.centerY, toV.centerX, toV.centerY, hasBoat = world.hasAnyJetty())) return
        val avgAff = computeInterVillageRelation(fromV.id, toV.id, world)
        if (avgAff < -15f) return

        val trader = fromMembers.firstOrNull { s ->
            s.ageYears >= world.config.adultAge &&
                !s.isChief &&
                s.pregnancyTimer < 0f &&
                s.ailment == AilmentType.NONE &&
                s.hunger < 55f &&
                s.thirst < 55f &&
                s.currentAction !in listOf(ActionType.KARAVAN, ActionType.HIJRAH, ActionType.SERBU, ActionType.LARI, ActionType.JAGA_ANAK, ActionType.LINDUNG, ActionType.EKSPEDISI, ActionType.SERANG_SARANG) &&
                s.inventory.values.any { it >= 2 }
        } ?: return

        val targetMarket = world.findNearestStructure(toV.centerX, toV.centerY, listOf(StructureType.PASAR_BARTER, StructureType.BALAI_AGUNG), 38f)
        trader.currentAction = ActionType.KARAVAN
        trader.caravanTargetVillageId = toV.id
        trader.targetX = targetMarket?.x ?: toV.centerX
        trader.targetY = targetMarket?.y ?: toV.centerY
        trader.thoughtText = trBg("Carrying surplus goods to trade in ${toV.name}.", "Membawa lebihan barang berdagang ke ${toV.name}.")
        trader.decisionCooldown = 6f
        world.spawnFloatingIcon("🎒", trader.x, trader.y)
        world.logLive(
            world.currentYear, world.currentDay,
            trBg("${trader.displayName} departed on a trade caravan to ${toV.name}.", "${trader.displayName} memulakan karavan dagang menuju ke ${toV.name}."),
            trader.x, trader.y, 4
        )
    }

    fun handleCaravanArrival(trader: Settler, world: WorldEngine) {
        val targetVid = trader.caravanTargetVillageId
        val locals = world.settlers.filter {
            it.isAlive && it.villageId == targetVid && hypot(it.x - trader.x, it.y - trader.y) <= 18f
        }
        var traded = false
        for (local in locals.take(4)) {
            if (tryBarter(trader, local, world)) {
                traded = true
                break
            }
        }
        // Walaupun tiada barter langsung, ziarah aman eratkan persahabatan dua kampung
        val atMarket = world.findNearestStructure(trader.x, trader.y, listOf(StructureType.PASAR_BARTER, StructureType.BALAI_AGUNG), 16f) != null
        val dipGain = if (atMarket) 14f else 8f
        locals.firstOrNull()?.let { host ->
            trader.adjustAffinity(host.id, dipGain)
            host.adjustAffinity(trader.id, dipGain)
            if (!traded) {
                world.spawnFloatingIcon("🤝", trader.x, trader.y)
            }
        }
        trader.caravanTargetVillageId = null
        val home = world.villages.firstOrNull { it.id == trader.villageId }
        trader.currentAction = ActionType.MERANTAU
        trader.targetX = home?.centerX ?: (world.gridSize / 2f)
        trader.targetY = home?.centerY ?: (world.gridSize / 2f)
        trader.thoughtText = if (traded) trBg("Finished trading at the neighboring village, heading home.", "Selesai berdagang di kampung sebelah, pulang ke kem.") else trBg("Finished visiting the neighboring village, walking home.", "Selesai menziarahi kampung sebelah, berjalan pulang.")
        trader.decisionCooldown = 4f
    }

    /**
     * 8. Pewarisan Harta & Alatan Apabila Penduduk Meninggal Dunia (Inheritance)
     */
    fun handleInheritance(dead: Settler, world: WorldEngine) {
        val valuableTypes = setOf(
            ItemType.KAPAK_BATU, ItemType.LEMBING, ItemType.PISAU_BATU,
            ItemType.TUKUL_BATU, ItemType.CANGKUL, ItemType.OBOR_API,
            ItemType.PERIUK_TANAH, ItemType.KENDI_AIR, ItemType.PAKAIAN_KULIT,
            ItemType.DAGING_SALAI, ItemType.HERBA, ItemType.SENJATA_BESI, ItemType.ALAT_GANGSA, ItemType.PERAHU_KAYU, ItemType.BIJIH_LOGAM
        )
        val heirloom = dead.inventory.filter { (k, v) -> k in valuableTypes && v > 0 }
        if (heirloom.isEmpty()) return

        // Keutamaan pewaris: 1) Pasangan hidup, 2) Anak sulung hidup, 3) Ahli klan terdekat di kampung sama
        val spouse = dead.spouseId?.let { sid -> world.findSettlerById(sid) }
        val oldestChild = world.settlers.filter { it.id in dead.childrenIds && it.isAlive }.maxByOrNull { it.ageYears }
        val clanMember = world.settlers
            .filter { it.id != dead.id && it.isAlive && it.villageId == dead.villageId && it.clanName == dead.clanName }
            .minByOrNull { hypot(it.x - dead.x, it.y - dead.y) }

        val heir = spouse ?: oldestChild ?: clanMember ?: return

        val inheritedLabels = mutableListOf<String>()
        for ((item, qty) in heirloom) {
            heir.addItem(item, qty)
            inheritedLabels.add(item.label)
        }
        // Wariskan satu ilmu crafting jika pewaris belum tahu
        dead.knownCrafts.firstOrNull { it !in heir.knownCrafts }?.let { craft ->
            heir.knownCrafts.add(craft)
        }

        val summary = inheritedLabels.take(2).joinToString(" & ")
        heir.addDiary(trBg("Y${world.currentYear}: Inherited $summary left by ${dead.displayName}.", "T${world.currentYear}: Mewarisi $summary peninggalan ${dead.displayName}."))
        world.spawnFloatingIcon("💡", heir.x, heir.y)
        world.logLive(
            world.currentYear, world.currentDay,
            trBg("${heir.displayName} inherited $summary from the late ${dead.displayName}.", "${heir.displayName} mewarisi $summary peninggalan arwah ${dead.displayName}."),
            heir.x, heir.y, 5
        )
    }

    /**
     * 9. Penularan Penyakit Di Kawasan Sesak (Crowded Contagion)
     */
    private fun evaluateDiseaseContagion(world: WorldEngine) {
        if (world.currentYear < 2) return
        val infectedList = world.settlers.filter { it.isAlive && it.ailment == AilmentType.JANGKITAN }
        if (infectedList.isEmpty()) return

        for (carrier in infectedList.take(8)) {
            var crowdCount = 0
            var victim: Settler? = null
            for (other in world.settlers) {
                if (!other.isAlive || other.id == carrier.id || other.villageId != carrier.villageId) continue
                val dx = other.x - carrier.x
                val dy = other.y - carrier.y
                if (dx * dx + dy * dy <= 17.64f) {
                    crowdCount++
                    if (victim == null && other.ailment == AilmentType.NONE && other.countItem(ItemType.HERBA) == 0) {
                        victim = other
                    }
                    if (crowdCount >= 3 && victim != null) break
                }
            }
            if (crowdCount < 3 || victim == null) continue
            val hasClinic = world.countStructuresInVillage(carrier.villageId, StructureType.RUMAH_UBAT) > 0
            val baseSpread = if (victim.health < 75f || victim.hunger > 60f) 14 else 6
            val spreadChance = if (hasClinic) (baseSpread / 2).coerceAtLeast(2) else baseSpread
            if (rng.nextInt(100) < spreadChance) {
                victim.ailment = AilmentType.JANGKITAN
                victim.ailmentSeverity = 45f
                victim.thoughtText = trBg("Caught a fever from crowded camp conditions!", "Terjangkit demam daripada penduduk yang bersesak di kem!")
                world.spawnFloatingIcon("🦠", victim.x, victim.y)
                world.logLive(
                    world.currentYear, world.currentDay,
                    trBg("Local outbreak! ${victim.displayName} caught a fever in crowded ${world.getVillageName(victim.villageId)}.", "Wabak kecil! ${victim.displayName} terjangkit demam di kawasan sesak ${world.getVillageName(victim.villageId)}."),
                    victim.x, victim.y, 6
                )
            }
        }
    }

    /**
     * 10. Konflik & Rampasan Sumber Antara Kampung (Desperation Math)
     */
    private fun evaluateInterVillageConflict(world: WorldEngine) {
        if (world.villages.size < 2) return
        for (attacker in world.villages) {
            for (target in world.villages) {
                if (attacker.id != target.id) {
                    checkVillageDesperationRaid(attacker, target, world)
                }
            }
        }
    }

    private fun checkVillageDesperationRaid(attackerVillage: VillageInfo, targetVillage: VillageInfo, world: WorldEngine) {
        if (!world.canReach(attackerVillage.centerX, attackerVillage.centerY, targetVillage.centerX, targetVillage.centerY)) return
        val ownFood = world.structures.filter {
            it.villageId == attackerVillage.id && (it.type == StructureType.RAK_SALAI || it.type == StructureType.JELAPANG)
        }.sumOf { it.storedFood }
        if (ownFood > 0) return

        val targetRack = world.structures.firstOrNull {
            it.villageId == targetVillage.id && (it.type == StructureType.JELAPANG || it.type == StructureType.RAK_SALAI) && it.storedFood > 0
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
            r.thoughtText = trBg("Camp food is gone & starving! Attempting to raid supplies from ${targetVillage.name}.", "Stok kem habis & terlalu lapar! Cuba merampas makanan dari ${targetVillage.name}.")
            r.decisionCooldown = 5f
            world.spawnFloatingIcon("⚔️", r.x, r.y)
        }
        world.chronicle.recordHistoric(
            world.currentYear, world.currentDay,
            trBg("Desperate famine drove ${desperateRaiders.first().displayName} of ${attackerVillage.name} to raid food stores in ${targetVillage.name}!", "Krisis kelaparan memaksa ${desperateRaiders.first().displayName} dari ${attackerVillage.name} bergerak merampas stok makanan di ${targetVillage.name}!"),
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
            val raiderArmed = raider.countItem(ItemType.LEMBING) > 0 || raider.countItem(ItemType.KAPAK_BATU) > 0
            val defArmed = defender.countItem(ItemType.LEMBING) > 0 || defender.countItem(ItemType.KAPAK_BATU) > 0

            val hasWatchtower = world.findNearestStructure(targetRack.x, targetRack.y, listOf(StructureType.KOTA_KUBU, StructureType.MENARA_KAWAL), 26f) != null
            val dmgToRaider = (if (defArmed) 32f else 18f) + (if (hasWatchtower) 16f else 0f)
            val dmgToDef = (if (raiderArmed) 28f else 14f) * (if (hasWatchtower) 0.55f else 1.0f)

            raider.health = (raider.health - dmgToRaider).coerceAtLeast(0f)
            raider.ailment = AilmentType.LUKA_BERDARAH
            raider.ailmentSeverity = 55f
            raider.causeOfDeath = trBg("resource raid battle", "pertempuran rampasan sumber")

            defender.health = (defender.health - dmgToDef).coerceAtLeast(0f)
            defender.ailment = AilmentType.LUKA_BERDARAH
            defender.ailmentSeverity = 45f
            defender.causeOfDeath = trBg("defending village supplies", "mempertahankan stok kampung")

            world.spawnFloatingIcon("⚔️", targetRack.x, targetRack.y)

            for (m in world.settlers.filter { it.villageId == targetRack.villageId }) {
                m.adjustAffinity(raider.id, -55f)
            }
            for (m in world.settlers.filter { it.villageId == raider.villageId }) {
                m.adjustAffinity(defender.id, -45f)
            }

            if (raider.title.isBlank()) raider.title = trBg("The Raider", "Si Tangan Panjang")
            world.chronicle.recordHistoric(
                world.currentYear, world.currentDay,
                trBg("Skirmish broke out in ${world.getVillageName(targetRack.villageId)}! ${defender.displayName} fought off raider ${raider.displayName}.", "Pertempuran meletus di ${world.getVillageName(targetRack.villageId)}! ${defender.displayName} menghalang pencerobohan ${raider.displayName}."),
                targetRack.x, targetRack.y, 8
            )
        } else {
            world.logLive(
                world.currentYear, world.currentDay,
                trBg("${raider.displayName} slipped away with stolen supplies from ${world.getVillageName(targetRack.villageId)}.", "${raider.displayName} berjaya mencuri bekalan dari ${world.getVillageName(targetRack.villageId)} tanpa disedari."),
                targetRack.x, targetRack.y, 6
            )
        }

        val home = world.villages.firstOrNull { it.id == raider.villageId }
        raider.currentAction = ActionType.LARI
        raider.targetX = home?.centerX ?: (world.gridSize / 2f)
        raider.targetY = home?.centerY ?: (world.gridSize / 2f)
        raider.decisionCooldown = 4f
    }

    /**
     * 11. Pembentukan Kerajaan, Ibu Kota & Sempadan Wilayah Organik
     */
    private fun evaluateKingdoms(world: WorldEngine) {
        if (world.villages.size < 2) return
        if (world.civStage.stageNumber < CivStage.PEKAN.stageNumber && world.villages.size < 3) return

        val kingdomNames = if (AppLocale.isMalay) listOf(
            "Kerajaan Kinabalu", "Kesultanan Lembah", "Persekutuan Rimba",
            "Kerajaan Sungai Emas", "Negeri Tanjung", "Kerajaan Bayu"
        ) else listOf(
            "Kingdom of Kinabalu", "Valley Sultanate", "Forest Federation",
            "Golden River Kingdom", "Cape Realm", "Kingdom of the Breeze"
        )
        val kingdomColors = listOf(
            0xFFFFD166L, 0xFF4FC3F7L, 0xFF69F0AEL, 0xFFFF8A80L, 0xFFCE93D8L, 0xFFFFB74DL
        )

        for (v in world.villages) {
            if (v.kingdomId != null && world.kingdoms.any { it.id == v.kingdomId }) continue

            val friendlyKingdom = world.kingdoms.firstOrNull { k ->
                val cap = world.villages.firstOrNull { it.id == k.capitalVillageId } ?: return@firstOrNull false
                computeInterVillageRelation(v.id, cap.id, world) >= 12f
            }
            if (friendlyKingdom != null) {
                v.kingdomId = friendlyKingdom.id
                world.chronicle.recordHistoric(
                    world.currentYear, world.currentDay,
                    trBg("👑 ${v.name} agreed to join the banner of ${friendlyKingdom.name}!", "👑 ${v.name} bersetuju menyertai panji ${friendlyKingdom.name}!"),
                    v.centerX, v.centerY, 7
                )
                continue
            }

            val vPop = world.settlers.count { it.isAlive && it.villageId == v.id }
            if (world.kingdoms.isEmpty() || vPop >= 8) {
                val newKid = (world.kingdoms.maxOfOrNull { it.id } ?: 0) + 1
                val usedNames = world.kingdoms.map { it.name }.toSet()
                val kName = kingdomNames.firstOrNull { it !in usedNames } ?: trBg("Kingdom of ${v.name}", "Kerajaan ${v.name}")
                val kCol = kingdomColors[(newKid - 1) % kingdomColors.size]
                val newK = KingdomInfo(
                    id = newKid,
                    name = kName,
                    colorHex = kCol,
                    capitalVillageId = v.id,
                    foundedYear = world.currentYear
                )
                world.kingdoms.add(newK)
                v.kingdomId = newKid
                world.spawnFloatingIcon("👑", v.centerX, v.centerY)
                world.chronicle.recordHistoric(
                    world.currentYear, world.currentDay,
                    trBg("👑 Rise of $kName! ${v.name} was proclaimed its first Capital.", "👑 Lahirnya $kName! ${v.name} diisytiharkan sebagai Ibu Kota pertama."),
                    v.centerX, v.centerY, 9
                )
            }
        }

        for (k in world.kingdoms) {
            val memberVillages = world.villages.filter { it.kingdomId == k.id }
            if (memberVillages.isEmpty()) continue
            val bestCap = memberVillages.maxByOrNull { v ->
                val pop = world.settlers.count { it.isAlive && it.villageId == v.id }
                val structs = world.structures.count { it.villageId == v.id && it.type != StructureType.BATU_NISAN }
                val hasHall = (if (world.countStructuresInVillage(v.id, StructureType.BALAI_AGUNG) > 0) 15 else 0) +
                    (if (world.countStructuresInVillage(v.id, StructureType.ISTANA_DIRAJA) > 0) 25 else 0)
                pop * 3 + structs + hasHall
            }
            if (bestCap != null && bestCap.id != k.capitalVillageId) {
                k.capitalVillageId = bestCap.id
                world.chronicle.recordHistoric(
                    world.currentYear, world.currentDay,
                    trBg("👑 ${bestCap.name} flourished and was elevated as the new Capital of ${k.name}!", "👑 ${bestCap.name} berkembang pesat lalu diangkat menjadi Ibu Kota baharu ${k.name}!"),
                    bestCap.centerX, bestCap.centerY, 8
                )
            }
        }
    }
}
