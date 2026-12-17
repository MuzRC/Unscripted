#![allow(dead_code)]

use std::collections::HashMap;

use crate::craft;
use crate::economy;
use crate::types::*;
use crate::world::WorldState;

const TRADEABLE_ITEMS: [usize; 12] = [
    ITEM_DAGING_SALAI,
    ITEM_BUAH,
    ITEM_HERBA,
    ITEM_LEMBING,
    ITEM_KAPAK_BATU,
    ITEM_CANGKUL,
    ITEM_PAKAIAN_KULIT,
    ITEM_KENDI_AIR,
    ITEM_BIJIH_LOGAM,
    ITEM_ALAT_GANGSA,
    ITEM_SENJATA_BESI,
    ITEM_PERAHU_KAYU,
];

const HEIRLOOM_ITEMS: [usize; 15] = [
    ITEM_KAPAK_BATU,
    ITEM_LEMBING,
    ITEM_PISAU_BATU,
    ITEM_TUKUL_BATU,
    ITEM_CANGKUL,
    ITEM_OBOR_API,
    ITEM_PERIUK_TANAH,
    ITEM_KENDI_AIR,
    ITEM_PAKAIAN_KULIT,
    ITEM_DAGING_SALAI,
    ITEM_HERBA,
    ITEM_SENJATA_BESI,
    ITEM_ALAT_GANGSA,
    ITEM_PERAHU_KAYU,
    ITEM_BIJIH_LOGAM,
];

/// Langkah sosial berterusan (kehamilan/kelahiran, didikan kanak-kanak, pesta, denyut 8s & evolusi era dua hala).
pub fn step_social_continuous(ws: &mut WorldState, dt: f32) {
    if dt <= 0.0 {
        return;
    }

    update_pregnancies_and_births(ws, dt);
    update_childhood_maturation(ws, dt);

    for v in &mut ws.villages {
        if v.festival_timer > 0.0 {
            v.festival_timer = (v.festival_timer - dt).max(0.0);
        }
    }

    ws.social_pulse_accum += dt;
    if ws.social_pulse_accum >= 8.0 {
        ws.social_pulse_accum = 0.0;
        run_periodic_social_pulse(ws);
    }

    if ws.current_year != ws.last_evaluated_year {
        ws.last_evaluated_year = ws.current_year;
        evaluate_civilization_stage_bidirectional(ws);
    }
}

/// Denyut sosial berkala (setiap 8 saat simulasi): kahwin tanpa teleport, Tetua, hijrah, karavan, kerajaan, serbuan, wabak.
pub fn run_periodic_social_pulse(ws: &mut WorldState) {
    evaluate_courtship_and_marriage(ws);
    evaluate_village_chiefs(ws);
    evaluate_satellite_migration(ws);
    evaluate_caravan_trade(ws);
    evaluate_kingdoms(ws);
    evaluate_inter_village_conflict(ws);
    evaluate_disease_contagion(ws);
}

fn broadcast_respect_social(ws: &mut WorldState, target_id: i32, village_id: i32, delta: f32) {
    let total = ws.settlers.len();
    if total == 0 {
        return;
    }
    let step = (total / 48).max(1);
    let start = ws.rng.next_usize(step);
    let mut updated = 0usize;
    let mut i = start;
    while i < total && updated < 24 {
        let s = &mut ws.settlers[i];
        if s.is_alive && s.village_id == village_id && s.id != target_id {
            s.adjust_respect(target_id, delta);
            updated += 1;
        }
        i += step;
    }
}

fn are_blood_relatives(a: &SettlerState, b: &SettlerState) -> bool {
    if a.id == b.id {
        return true;
    }
    if a.parent_ids.contains(&b.id) || b.parent_ids.contains(&a.id) {
        return true;
    }
    if a.children_ids.contains(&b.id) || b.children_ids.contains(&a.id) {
        return true;
    }
    for &p in &a.parent_ids {
        if p > 0 && b.parent_ids.contains(&p) {
            return true;
        }
    }
    false
}

fn compute_compatibility(a: &SettlerState, b: &SettlerState) -> f32 {
    let mut score = 38.0f32;
    let shared = (a.traits_mask & b.traits_mask).count_ones() as f32;
    score += shared * 12.0;
    if a.has_trait(TRAIT_PENYAYANG) || b.has_trait(TRAIT_PENYAYANG) {
        score += 10.0;
    }
    if a.has_trait(TRAIT_AGRESIF) && b.has_trait(TRAIT_PENAKUT) {
        score -= 14.0;
    }
    let iq_diff = (a.iq as i32 - b.iq as i32).abs() as f32;
    score += (18.0 - iq_diff * 0.25).clamp(-10.0, 18.0);
    let age_diff = (a.age_years - b.age_years).abs();
    if age_diff > 20.0 {
        score -= 10.0;
    }
    score += a.get_affinity(b.id) * 0.25;
    let min_id = a.id.min(b.id).wrapping_mul(73_856_093);
    let max_id = a.id.max(b.id).wrapping_mul(19_349_663);
    let pair_hash = (min_id ^ max_id).unsigned_abs() % 23;
    score += pair_hash as f32;
    score.clamp(0.0, 100.0)
}

/// 1. Perkahwinan Organik + Kahwin Rentas Kampung (100% TANPA TELEPORT RENTAS SUNGAI!)
fn evaluate_courtship_and_marriage(ws: &mut WorldState) {
    let adult_age = ws.config.adult_age as f32;
    let mut single_males: Vec<usize> = Vec::with_capacity(64);
    let mut single_females: Vec<usize> = Vec::with_capacity(64);
    let mut females_by_village: HashMap<i32, Vec<usize>> = HashMap::new();

    for (idx, s) in ws.settlers.iter().enumerate() {
        if !s.is_alive
            || s.spouse_id > 0
            || s.age_years < adult_age
            || s.health <= 50.0
            || s.hunger >= 70.0
        {
            continue;
        }
        if s.gender == GENDER_LELAKI {
            single_males.push(idx);
        } else {
            single_females.push(idx);
            females_by_village.entry(s.village_id).or_default().push(idx);
        }
    }

    if single_males.is_empty() || single_females.is_empty() {
        return;
    }

    let mut paired: Vec<i32> = Vec::with_capacity(28);
    let max_males = single_males.len().min(14);
    let start_off = ws.rng.next_usize(single_males.len());

    for step in 0..max_males {
        let a_idx = single_males[(start_off + step) % single_males.len()];
        let a_id = ws.settlers[a_idx].id;
        if paired.contains(&a_id) {
            continue;
        }
        let a_vid = ws.settlers[a_idx].village_id;
        let a_x = ws.settlers[a_idx].x;
        let a_y = ws.settlers[a_idx].y;

        let mut best_b: Option<usize> = None;
        let mut best_compat = -1.0f32;

        // 1A. Semak sehingga 14 calon sekampung dahulu (d2 <= 2025)
        if let Some(same_list) = females_by_village.get(&a_vid) {
            let n_same = same_list.len();
            if n_same > 0 {
                let sample = n_same.min(14);
                let f_off = ws.rng.next_usize(n_same);
                for k in 0..sample {
                    let b_idx = same_list[(f_off + k) % n_same];
                    let b_id = ws.settlers[b_idx].id;
                    if paired.contains(&b_id) {
                        continue;
                    }
                    let dx = a_x - ws.settlers[b_idx].x;
                    let dy = a_y - ws.settlers[b_idx].y;
                    if dx * dx + dy * dy > 2025.0 {
                        continue;
                    }
                    if are_blood_relatives(&ws.settlers[a_idx], &ws.settlers[b_idx]) {
                        continue;
                    }
                    let c = compute_compatibility(&ws.settlers[a_idx], &ws.settlers[b_idx]);
                    if c > best_compat {
                        best_compat = c;
                        best_b = Some(b_idx);
                    }
                }
            }
        }

        // 1B. Calon rentas kampung HANYA jika laluan fizikal boleh dicapai (jambatan / perahu / jeti — SIFAR TELEPORT!)
        if ws.villages.len() > 1 && (best_b.is_none() || ws.rng.next_i32(100) < 18) {
            let n_all = single_females.len();
            let sample = n_all.min(6);
            let c_off = ws.rng.next_usize(n_all);
            for k in 0..sample {
                let b_idx = single_females[(c_off + k) % n_all];
                let b = &ws.settlers[b_idx];
                if b.village_id == a_vid || paired.contains(&b.id) {
                    continue;
                }
                if ws.settlers[a_idx].get_affinity(b.id) <= -35.0 {
                    continue;
                }
                let b_has_boat = b.count_item(ITEM_PERAHU_KAYU) > 0 || ws.has_any_jetty;
                if !economy::can_reach(ws, b.x, b.y, a_x, a_y, b_has_boat) {
                    continue;
                }
                if are_blood_relatives(&ws.settlers[a_idx], b) {
                    continue;
                }
                let c = compute_compatibility(&ws.settlers[a_idx], b);
                if c > best_compat {
                    best_compat = c;
                    best_b = Some(b_idx);
                }
            }
        }

        let Some(b_idx) = best_b else {
            continue;
        };
        if best_compat < 50.0 || ws.rng.next_i32(100) >= 68 {
            continue;
        }

        let b_id = ws.settlers[b_idx].id;
        let old_b_vid = ws.settlers[b_idx].village_id;
        let cross_village = a_vid != old_b_vid;

        ws.settlers[a_idx].spouse_id = b_id;
        ws.settlers[a_idx].adjust_affinity(b_id, 45.0);
        ws.settlers[a_idx].morale = (ws.settlers[a_idx].morale + 18.0).min(100.0);

        ws.settlers[b_idx].spouse_id = a_id;
        ws.settlers[b_idx].adjust_affinity(a_id, 45.0);
        ws.settlers[b_idx].morale = (ws.settlers[b_idx].morale + 18.0).min(100.0);

        paired.push(a_id);
        paired.push(b_id);

        if cross_village {
            // Pendamaian organik: eratkan hubungan sehingga 12 wakil setiap kampung
            let mut reps_a: Vec<usize> = Vec::with_capacity(12);
            let mut reps_b: Vec<usize> = Vec::with_capacity(12);
            for (idx, m) in ws.settlers.iter().enumerate() {
                if !m.is_alive {
                    continue;
                }
                if m.village_id == a_vid && reps_a.len() < 12 {
                    reps_a.push(idx);
                } else if m.village_id == old_b_vid && reps_b.len() < 12 {
                    reps_b.push(idx);
                }
                if reps_a.len() >= 12 && reps_b.len() >= 12 {
                    break;
                }
            }
            let reps_a_ids: Vec<i32> = reps_a.iter().map(|&i| ws.settlers[i].id).collect();
            let reps_b_ids: Vec<i32> = reps_b.iter().map(|&i| ws.settlers[i].id).collect();
            for &i1 in &reps_a {
                for &id2 in &reps_b_ids {
                    ws.settlers[i1].adjust_affinity(id2, 18.0);
                }
            }
            for &i2 in &reps_b {
                for &id1 in &reps_a_ids {
                    ws.settlers[i2].adjust_affinity(id1, 18.0);
                }
            }

            // Pasangan berjalan kaki / belayar secara fizikal ke kampung pasangan (TIDAK PERNAH TELEPORT)
            ws.settlers[b_idx].village_id = a_vid;
            ws.settlers[b_idx].target_x = a_x;
            ws.settlers[b_idx].target_y = a_y;
            ws.settlers[b_idx].current_action = ACT_MERANTAU;

            ws.push_event(
                SIM_EV_CROSS_VILLAGE_MARRIAGE,
                8,
                a_id,
                b_id,
                a_vid,
                old_b_vid,
                a_x,
                a_y,
            );
        } else {
            ws.push_event(SIM_EV_MARRIAGE, 6, a_id, b_id, a_vid, 0, a_x, a_y);
        }
    }
}

/// 2. Kehamilan, Kelahiran & Pewarisan Genetik IQ (purata ±12 + 3% lompatan gen + bonus ilmu)
fn update_pregnancies_and_births(ws: &mut WorldState, dt: f32) {
    let max_pop_cap = ws.config.max_settlers;
    let adult_age = ws.config.adult_age as f32;
    let days_per_year = ws.config.days_per_year.max(1) as f32;
    let year_pace_scale = (12.0 / days_per_year).clamp(1.0, 2.5);

    let mut village_pops: HashMap<i32, usize> = HashMap::new();
    let mut living_total = 0usize;
    for s in &ws.settlers {
        if s.is_alive {
            living_total += 1;
            *village_pops.entry(s.village_id).or_insert(0) += 1;
        }
    }

    let mut village_has_good_house: HashMap<i32, bool> = HashMap::new();
    let mut village_has_any_house: HashMap<i32, bool> = HashMap::new();
    let mut village_edu_bonus: HashMap<i32, i32> = HashMap::new();
    for st in &ws.structures {
        match st.struct_type {
            STRUCT_RUMAH_AGAM | STRUCT_RUMAH_BATU => {
                village_has_good_house.insert(st.village_id, true);
                village_has_any_house.insert(st.village_id, true);
            }
            STRUCT_PONDOK_KEKAL | STRUCT_PONDOK_DAUN => {
                village_has_any_house.insert(st.village_id, true);
            }
            STRUCT_MENARA_ILMU => {
                let cur = village_edu_bonus.entry(st.village_id).or_insert(0);
                *cur = (*cur).max(8);
            }
            STRUCT_ISTANA_DIRAJA => {
                let cur = village_edu_bonus.entry(st.village_id).or_insert(0);
                *cur = (*cur).max(6);
            }
            STRUCT_BALAI_AGUNG => {
                let cur = village_edu_bonus.entry(st.village_id).or_insert(0);
                *cur = (*cur).max(4);
            }
            _ => {}
        }
    }

    let mut newborns: Vec<SettlerState> = Vec::new();
    let mut parent_child_links: Vec<(usize, i32)> = Vec::new();
    let mut birth_events: Vec<(i32, i32, i32, i32, f32, f32)> = Vec::new();
    let mut respect_bumps: Vec<(i32, i32, f32)> = Vec::new();

    let sc = ws.settlers.len();
    for i in 0..sc {
        if !ws.settlers[i].is_alive || ws.settlers[i].gender != GENDER_PEREMPUAN {
            continue;
        }

        if ws.settlers[i].pregnancy_timer >= 0.0 {
            ws.settlers[i].pregnancy_timer -= dt;
            if ws.settlers[i].pregnancy_timer <= 0.0 {
                ws.settlers[i].pregnancy_timer = -1.0;
                let cur_pop = living_total + newborns.len();
                let remaining = max_pop_cap.saturating_sub(cur_pop);
                if remaining == 0 {
                    continue;
                }

                let m_id = ws.settlers[i].id;
                let m_vid = ws.settlers[i].village_id;
                let m_x = ws.settlers[i].x;
                let m_y = ws.settlers[i].y;
                let m_iq = ws.settlers[i].iq as i32;
                let m_gen = ws.settlers[i].generation;
                let m_traits = ws.settlers[i].traits_mask;
                let m_cur = ws.settlers[i].curiosity;
                let m_clan = ws.settlers[i].clan_id;
                let spouse_id = ws.settlers[i].spouse_id;

                let father_idx = if spouse_id > 0 {
                    ws.settler_id_to_idx
                        .get(&spouse_id)
                        .copied()
                        .filter(|&fi| fi < ws.settlers.len() && ws.settlers[fi].is_alive)
                } else {
                    None
                };

                let (f_id, f_iq, f_gen, f_traits, f_cur, f_clan) = if let Some(fi) = father_idx {
                    let f = &ws.settlers[fi];
                    (f.id, f.iq as i32, f.generation, f.traits_mask, f.curiosity, f.clan_id)
                } else {
                    (-1, m_iq, m_gen, 0u32, 50.0f32, m_clan)
                };

                let roll = ws.rng.next_i32(100);
                let desired = if roll < 6 {
                    3
                } else if roll < 22 {
                    2
                } else {
                    1
                };
                let count = desired.min(remaining);
                let edu_bonus = *village_edu_bonus.get(&m_vid).unwrap_or(&0);
                let max_c = (ws.config.grid_size as f32 - 4.0).max(4.0);
                let mut first_baby_id = -1;

                for _ in 0..count {
                    let baby_id = ws.allocate_id();
                    if first_baby_id < 0 {
                        first_baby_id = baby_id;
                    }
                    let gender = if ws.rng.next_bool() {
                        GENDER_LELAKI
                    } else {
                        GENDER_PEREMPUAN
                    };
                    let avg_iq = (m_iq + f_iq) / 2;
                    let raw_iq = if ws.rng.next_i32(100) < 3 {
                        if ws.rng.next_bool() {
                            avg_iq + 22 + ws.rng.next_i32(12)
                        } else {
                            avg_iq - 18
                        }
                    } else {
                        avg_iq + ws.rng.next_i32(25) - 12
                    };
                    let baby_iq = (raw_iq + edu_bonus).clamp(15, 99) as u8;

                    let combined_traits = m_traits | f_traits;
                    let mut baby_traits = 0u32;
                    if combined_traits != 0 && ws.rng.next_i32(100) < 75 {
                        let mut pool = [0u8; TRAIT_COUNT];
                        let mut plen = 0usize;
                        for t in 0..(TRAIT_COUNT as u8) {
                            if (combined_traits & (1u32 << t)) != 0 {
                                pool[plen] = t;
                                plen += 1;
                            }
                        }
                        if plen > 0 {
                            let picked = pool[ws.rng.next_usize(plen)];
                            baby_traits |= 1u32 << picked;
                        }
                    }

                    let bx = (m_x + (ws.rng.next_f32() - 0.5) * 1.2).clamp(3.0, max_c);
                    let by = (m_y + (ws.rng.next_f32() - 0.5) * 1.2).clamp(3.0, max_c);

                    let baby = SettlerState {
                        id: baby_id,
                        clan_id: if f_clan != 0 { f_clan } else { m_clan },
                        gender,
                        generation: m_gen.max(f_gen).saturating_add(1),
                        age_years: 0.1,
                        iq: baby_iq,
                        traits_mask: baby_traits,
                        known_crafts_mask: 0,
                        known_structs_mask: 0,
                        inventory: [0u16; ITEM_COUNT],
                        equipped_tool: -1,
                        x: bx,
                        y: by,
                        target_x: bx,
                        target_y: by,
                        anim_phase: 0.0,
                        thirst: 15.0,
                        hunger: 15.0,
                        energy: 95.0,
                        body_temp: 50.0,
                        health: 100.0,
                        morale: 75.0,
                        curiosity: ((m_cur + f_cur) * 0.5).clamp(20.0, 95.0),
                        ailment: AILMENT_NONE,
                        ailment_severity: 0.0,
                        pregnancy_timer: -1.0,
                        traits_locked: false,
                        childhood_upbringing_score: 0.0,
                        is_chief: false,
                        migration_target_x: -1.0,
                        migration_target_y: -1.0,
                        caravan_target_village_id: -1,
                        expedition_site_id: -1,
                        target_den_id: -1,
                        current_action: ACT_IDLE,
                        decision_cooldown: 1.0,
                        fail_counter: 0,
                        target_node_id: -1,
                        target_struct_id: -1,
                        target_wildlife_id: -1,
                        target_settler_id: -1,
                        village_id: m_vid,
                        is_alive: true,
                        cause_of_death_code: DEATH_UNKNOWN,
                        spouse_id: -1,
                        parent_ids: [m_id, f_id],
                        children_ids: Vec::new(),
                        respect: Vec::new(),
                        affinity: Vec::new(),
                        hunts_completed: 0,
                        crafts_created: 0,
                        heals_given: 0,
                        flask_water: 0,
                    };

                    newborns.push(baby);
                    ws.total_births += 1;
                    parent_child_links.push((i, baby_id));
                    if let Some(fi) = father_idx {
                        parent_child_links.push((fi, baby_id));
                    }
                }

                *village_pops.entry(m_vid).or_insert(0) += count;
                birth_events.push((m_id, first_baby_id, count as i32, m_vid, m_x, m_y));
                respect_bumps.push((m_id, m_vid, if count >= 2 { 7.0 } else { 4.0 }));
            }
        } else {
            let cur_pop = living_total + newborns.len();
            let fill_ratio = cur_pop as f32 / (max_pop_cap.max(1) as f32);
            let max_kids = if fill_ratio >= 0.85 {
                2
            } else if fill_ratio >= 0.65 {
                3
            } else if fill_ratio >= 0.45 {
                5
            } else if fill_ratio >= 0.25 {
                7
            } else {
                9
            };

            let (spouse_id, age, health, hunger, thirst, kids_n, vid, sx, sy) = {
                let s = &ws.settlers[i];
                (
                    s.spouse_id,
                    s.age_years,
                    s.health,
                    s.hunger,
                    s.thirst,
                    s.children_ids.len(),
                    s.village_id,
                    s.x,
                    s.y,
                )
            };

            if cur_pop < max_pop_cap
                && spouse_id > 0
                && age >= adult_age
                && age <= 48.0
                && health > 55.0
                && hunger < 68.0
                && thirst < 68.0
                && kids_n < max_kids
            {
                let spouse_close = ws
                    .settler_id_to_idx
                    .get(&spouse_id)
                    .copied()
                    .filter(|&si| si < ws.settlers.len() && ws.settlers[si].is_alive)
                    .map(|si| {
                        let sp = &ws.settlers[si];
                        sp.village_id == vid
                            || ((sp.x - sx) * (sp.x - sx) + (sp.y - sy) * (sp.y - sy)) < 1225.0
                    })
                    .unwrap_or(false);

                if spouse_close {
                    let has_good = *village_has_good_house.get(&vid).unwrap_or(&false);
                    let has_any = has_good || *village_has_any_house.get(&vid).unwrap_or(&false);
                    let base_chance = if has_good {
                        0.0062f32
                    } else if has_any {
                        0.0048f32
                    } else {
                        0.0020f32
                    };
                    let density_scale = if fill_ratio >= 0.92 {
                        0.14
                    } else if fill_ratio >= 0.80 {
                        0.26
                    } else if fill_ratio >= 0.65 {
                        0.42
                    } else if fill_ratio >= 0.45 {
                        0.68
                    } else {
                        1.0
                    };
                    let local_pop = *village_pops.get(&vid).unwrap_or(&0);
                    let crowd_scale = if local_pop >= 46 {
                        0.35
                    } else if local_pop >= 36 {
                        0.65
                    } else {
                        1.0
                    };
                    let fertility_rand = 0.85 + ws.rng.next_f32() * 1.15;
                    let chance_per_sec =
                        base_chance * fertility_rand * year_pace_scale * density_scale * crowd_scale;
                    if ws.rng.next_f32() < chance_per_sec * dt {
                        ws.settlers[i].pregnancy_timer = (days_per_year * 60.0) * 0.55;
                    }
                }
            }
        }
    }

    for (p_idx, child_id) in parent_child_links {
        if p_idx < ws.settlers.len() {
            ws.settlers[p_idx].children_ids.push(child_id);
        }
    }

    if !newborns.is_empty() {
        ws.settlers.extend(newborns);
        ws.rebuild_settler_index();
        ws.rebuild_settler_grid();
    }

    for (m_id, first_id, cnt, vid, mx, my) in birth_events {
        ws.push_event(
            SIM_EV_SETTLER_BORN,
            if cnt >= 2 { 7 } else { 6 },
            m_id,
            first_id,
            cnt,
            vid,
            mx,
            my,
        );
    }
    for (m_id, vid, delta) in respect_bumps {
        broadcast_respect_social(ws, m_id, vid, delta);
    }
}

/// 3. Pembentukan Sifat 70% Didikan Persekitaran (Kanak-kanak -> Remaja 12 Tahun)
fn update_childhood_maturation(ws: &mut WorldState, dt: f32) {
    let pos_traits = [TRAIT_RAJIN, TRAIT_PEMURAH, TRAIT_PENYAYANG, TRAIT_INGIN_TAHU];
    let neg_traits = [TRAIT_TAMAK, TRAIT_AGRESIF, TRAIT_PENAKUT, TRAIT_BERANI];

    for i in 0..ws.settlers.len() {
        if !ws.settlers[i].is_alive || ws.settlers[i].traits_locked {
            continue;
        }
        let env_delta = if ws.settlers[i].morale >= 65.0 && ws.settlers[i].hunger < 55.0 {
            0.4
        } else if ws.settlers[i].hunger > 75.0 || ws.settlers[i].morale < 35.0 {
            -0.6
        } else {
            0.05
        };
        ws.settlers[i].childhood_upbringing_score =
            (ws.settlers[i].childhood_upbringing_score + env_delta * dt).clamp(-100.0, 100.0);

        if ws.settlers[i].age_years >= 12.0 {
            ws.settlers[i].traits_locked = true;
            let score = ws.settlers[i].childhood_upbringing_score;
            let picked = if score >= 12.0 {
                pos_traits[ws.rng.next_usize(4)]
            } else if score <= -10.0 {
                neg_traits[ws.rng.next_usize(4)]
            } else {
                ws.rng.next_usize(TRAIT_COUNT) as u8
            };
            ws.settlers[i].set_trait(picked);
        }
    }
}

/// 4. Lantikan Tetua Kampung Semula Jadi (Respect Graph O(1) berhad)
fn evaluate_village_chiefs(ws: &mut WorldState) {
    let mut by_village: HashMap<i32, Vec<usize>> = HashMap::new();
    for (idx, s) in ws.settlers.iter_mut().enumerate() {
        s.is_chief = false;
        if s.is_alive {
            by_village.entry(s.village_id).or_default().push(idx);
        }
    }

    let adult_age = ws.config.adult_age as f32;
    let v_len = ws.villages.len();
    let mut festival_triggers: Vec<(usize, f32)> = Vec::new();
    let mut chief_events: Vec<(i32, i32, i32, f32, f32)> = Vec::new();

    for vi in 0..v_len {
        let vid = ws.villages[vi].id;
        let prev_chief = ws.villages[vi].chief_id;
        let Some(members) = by_village.get(&vid) else {
            ws.villages[vi].chief_id = -1;
            continue;
        };
        if members.len() < 6 {
            ws.villages[vi].chief_id = -1;
            continue;
        }

        let mut candidates: Vec<usize> = members
            .iter()
            .copied()
            .filter(|&idx| ws.settlers[idx].age_years >= adult_age)
            .collect();
        if candidates.len() > 24 {
            candidates.sort_by(|&a, &b| {
                let sa = &ws.settlers[a];
                let sb = &ws.settlers[b];
                let score_of = |c: &SettlerState| -> f32 {
                    let w = ((c.age_years - adult_age) * 0.45).clamp(0.0, 18.0);
                    let sv = (c.crafts_created as f32 * 3.0
                        + c.hunts_completed as f32 * 2.5
                        + c.heals_given as f32 * 5.0)
                        .min(28.0);
                    let inc = if c.id == prev_chief { 10.0 } else { 0.0 };
                    w + sv + c.iq as f32 * 0.15 + inc
                };
                score_of(sb)
                    .partial_cmp(&score_of(sa))
                    .unwrap_or(std::cmp::Ordering::Equal)
            });
            candidates.truncate(24);
        }

        let m_size = members.len();
        let voter_step = (m_size / 32).max(1);
        let mut best_cand: Option<usize> = None;
        let mut best_score = 0.0f32;

        for &c_idx in &candidates {
            let cid = ws.settlers[c_idx].id;
            let mut respect_sum = 0.0f32;
            let mut voter_cnt = 0usize;
            let mut m_i = 0usize;
            while m_i < m_size {
                respect_sum += ws.settlers[members[m_i]].get_respect(cid);
                voter_cnt += 1;
                m_i += voter_step;
            }
            let avg_respect = if voter_cnt > 0 {
                respect_sum / voter_cnt as f32
            } else {
                20.0
            };
            let c = &ws.settlers[c_idx];
            let wisdom = ((c.age_years - adult_age) * 0.45).clamp(0.0, 18.0);
            let service = (c.crafts_created as f32 * 3.0
                + c.hunts_completed as f32 * 2.5
                + c.heals_given as f32 * 5.0)
                .min(28.0);
            let total = avg_respect + wisdom + service + c.iq as f32 * 0.15;
            if total > best_score {
                best_score = total;
                best_cand = Some(c_idx);
            }
        }

        if let Some(bc_idx) = best_cand {
            if best_score >= 36.0 {
                ws.settlers[bc_idx].is_chief = true;
                let new_cid = ws.settlers[bc_idx].id;
                if prev_chief != new_cid {
                    ws.villages[vi].chief_id = new_cid;
                    chief_events.push((
                        new_cid,
                        vid,
                        if prev_chief <= 0 { 1 } else { 0 },
                        ws.settlers[bc_idx].x,
                        ws.settlers[bc_idx].y,
                    ));
                    festival_triggers.push((vi, 42.0));
                }
            } else {
                ws.villages[vi].chief_id = -1;
            }
        } else {
            ws.villages[vi].chief_id = -1;
        }
    }

    for (cid, vid, is_first, cx, cy) in chief_events {
        ws.push_event(
            SIM_EV_CHIEF_ELECTED,
            if is_first != 0 { 7 } else { 5 },
            cid,
            vid,
            is_first,
            0,
            cx,
            cy,
        );
    }
    for (vi, dur) in festival_triggers {
        start_village_festival(ws, vi, dur, 1);
    }
}

pub fn start_village_festival(ws: &mut WorldState, village_idx: usize, duration_sec: f32, reason_code: i32) {
    if village_idx >= ws.villages.len() || ws.villages[village_idx].festival_timer > 5.0 {
        return;
    }
    let vx = ws.villages[village_idx].center_x;
    let vy = ws.villages[village_idx].center_y;
    let vid = ws.villages[village_idx].id;

    let mut has_venue = false;
    let mut has_hall = false;
    let structures = &ws.structures;
    ws.structure_grid.for_each_in_radius(vx, vy, 38.0, |st_idx| {
        let st = &structures[st_idx];
        let dx = st.x - vx;
        let dy = st.y - vy;
        let d2 = dx * dx + dy * dy;
        if st.struct_type == STRUCT_BALAI_AGUNG && d2 <= 1444.0 {
            has_venue = true;
            has_hall = true;
            return false;
        } else if st.struct_type == STRUCT_UNGGUN_API && d2 <= 1225.0 {
            has_venue = true;
        }
        true
    });
    if !has_venue {
        return;
    }

    ws.villages[village_idx].festival_timer = duration_sec;
    ws.push_event(
        SIM_EV_FESTIVAL_STARTED,
        6,
        vid,
        if has_hall { 1 } else { 0 },
        reason_code,
        0,
        vx,
        vy,
    );
}

/// 5. Sistem Barter Subjektif Sesama Settler (Need-Surplus Utility Swap, sifar harga tetap)
pub fn try_barter(ws: &mut WorldState, a_idx: usize, b_idx: usize) -> bool {
    if a_idx == b_idx || a_idx >= ws.settlers.len() || b_idx >= ws.settlers.len() {
        return false;
    }
    if !ws.settlers[a_idx].is_alive || !ws.settlers[b_idx].is_alive {
        return false;
    }
    let a_id = ws.settlers[a_idx].id;
    let b_id = ws.settlers[b_idx].id;
    if ws.settlers[a_idx].get_affinity(b_id) < -25.0 {
        return false;
    }

    let now = ws.total_sim_seconds;
    if let Some(&la) = ws.last_barter_sim_sec.get(&a_id) {
        if now - la < 22.0 {
            return false;
        }
    }
    if let Some(&lb) = ws.last_barter_sim_sec.get(&b_id) {
        if now - lb < 22.0 {
            return false;
        }
    }

    let mut a_offers = [0usize; 12];
    let mut a_len = 0usize;
    let mut b_offers = [0usize; 12];
    let mut b_len = 0usize;
    for &item in &TRADEABLE_ITEMS {
        if ws.settlers[a_idx].count_item(item) >= 2 {
            a_offers[a_len] = item;
            a_len += 1;
        }
        if ws.settlers[b_idx].count_item(item) >= 2 {
            b_offers[b_len] = item;
            b_len += 1;
        }
    }
    if a_len == 0 || b_len == 0 {
        return false;
    }

    let mut chosen_pair: Option<(usize, usize)> = None;
    'outer: for &item_a in &a_offers[..a_len] {
        for &item_b in &b_offers[..b_len] {
            if item_a == item_b {
                continue;
            }
            if ws.settlers[a_idx].count_item(item_b) >= 2 || ws.settlers[b_idx].count_item(item_a) >= 2 {
                continue;
            }
            let a_give = craft::subjective_item_value(&ws.settlers[a_idx], item_a, true);
            let a_get = craft::subjective_item_value(&ws.settlers[a_idx], item_b, false);
            let b_give = craft::subjective_item_value(&ws.settlers[b_idx], item_b, true);
            let b_get = craft::subjective_item_value(&ws.settlers[b_idx], item_a, false);
            if a_get > a_give * 1.15 && b_get > b_give * 1.15 {
                chosen_pair = Some((item_a, item_b));
                break 'outer;
            }
        }
    }

    let Some((item_a, item_b)) = chosen_pair else {
        return false;
    };
    if !ws.settlers[a_idx].remove_item(item_a, 1) {
        return false;
    }
    if !ws.settlers[b_idx].remove_item(item_b, 1) {
        ws.settlers[a_idx].add_item(item_a, 1);
        return false;
    }

    ws.settlers[a_idx].add_item(item_b, 1);
    ws.settlers[b_idx].add_item(item_a, 1);
    ws.settlers[a_idx].adjust_affinity(b_id, 6.0);
    ws.settlers[b_idx].adjust_affinity(a_id, 6.0);
    ws.settlers[a_idx].adjust_respect(b_id, 3.0);
    ws.settlers[b_idx].adjust_respect(a_id, 3.0);
    ws.settlers[a_idx].current_action = ACT_BARTER;
    ws.settlers[b_idx].current_action = ACT_BARTER;

    ws.last_barter_sim_sec.insert(a_id, now);
    ws.last_barter_sim_sec.insert(b_id, now);
    if ws.last_barter_sim_sec.len() > 1500 {
        ws.last_barter_sim_sec.clear();
    }

    let ax = ws.settlers[a_idx].x;
    let ay = ws.settlers[a_idx].y;
    ws.push_event(
        SIM_EV_BARTER,
        4,
        a_id,
        b_id,
        item_a as i32,
        item_b as i32,
        ax,
        ay,
    );
    true
}

fn find_fertile_migration_spot_away_from_all(
    ws: &mut WorldState,
    min_dist: f32,
    from_x: f32,
    from_y: f32,
) -> Option<(f32, f32)> {
    let n = ws.config.grid_size as i32;
    if n < 40 {
        return None;
    }
    let from_side = ws.get_river_side(from_x, from_y);
    let has_bridge = !ws.completed_bridge_crossings.is_empty();
    let min_d2 = min_dist * min_dist;
    let pre_m = (min_dist - 6.0).max(0.0);
    let pre_d2 = pre_m * pre_m;

    let mut best_spot: Option<(f32, f32)> = None;
    let mut best_score = f32::NEG_INFINITY;

    for attempt in 0..48 {
        let rx = 18 + ws.rng.next_i32((n - 36).max(1));
        let ry = if attempt < 28 {
            let pick_north = if has_bridge {
                ws.rng.next_bool()
            } else {
                from_side < 0
            };
            let base_y = if pick_north {
                ws.river_min_y[rx as usize] - (6 + ws.rng.next_i32(14))
            } else {
                ws.river_max_y[rx as usize] + (6 + ws.rng.next_i32(14))
            };
            base_y.clamp(16, n - 17)
        } else {
            18 + ws.rng.next_i32((n - 36).max(1))
        };

        if ws.terrain[(ry as usize) * (n as usize) + (rx as usize)] == 1 {
            continue;
        }
        let rxf = rx as f32;
        let ryf = ry as f32;
        if !economy::can_reach(ws, from_x, from_y, rxf, ryf, false) {
            continue;
        }

        let mut too_close = false;
        for v in &ws.villages {
            let dx = rxf - v.center_x;
            let dy = ryf - v.center_y;
            if dx * dx + dy * dy < pre_d2 {
                too_close = true;
                break;
            }
        }
        if too_close {
            continue;
        }

        let (dry_x, dry_y) = economy::find_nearest_dry_spot(ws, rxf, ryf, 10);
        if dry_x < 15.0 || dry_x > (n - 16) as f32 || dry_y < 15.0 || dry_y > (n - 16) as f32 {
            continue;
        }
        if !economy::can_reach(ws, from_x, from_y, dry_x, dry_y, false) {
            continue;
        }

        let mut far_enough = true;
        for v in &ws.villages {
            let dx = dry_x - v.center_x;
            let dy = dry_y - v.center_y;
            if dx * dx + dy * dy < min_d2 {
                far_enough = false;
                break;
            }
        }
        if !far_enough {
            continue;
        }

        let gx = (dry_x as i32).clamp(0, n - 1) as usize;
        let dist_river = (dry_y - ws.river_min_y[gx] as f32)
            .abs()
            .min((dry_y - ws.river_max_y[gx] as f32).abs());
        if dist_river < 5.5 {
            continue;
        }

        let mut score = 0.0f32;
        let spot_side = ws.get_river_side(dry_x, dry_y);
        if has_bridge && from_side != 0 && spot_side != 0 && spot_side != from_side {
            score += 32.0;
        }
        if (6.0..=20.0).contains(&dist_river) {
            score += 24.0;
        }

        let mut near_trees = 0i32;
        let mut near_food = 0i32;
        let mut near_metal = 0i32;
        let resources = &ws.resources;
        ws.resource_grid
            .for_each_in_radius(dry_x, dry_y, 26.0, |idx| {
                let r = &resources[idx];
                if r.amount <= 0 {
                    return true;
                }
                let dx = r.x - dry_x;
                let dy = r.y - dry_y;
                let d2 = dx * dx + dy * dy;
                if d2 > 676.0 {
                    return true;
                }
                match r.res_type {
                    RES_POKOK_BALAK if d2 <= 576.0 && near_trees < 8 => near_trees += 1,
                    RES_SEMAK_BUAH if d2 <= 576.0 && near_food < 6 => near_food += 1,
                    RES_BIJIH_LOGAM if near_metal < 4 => near_metal += 1,
                    _ => {}
                }
                true
            });

        let near_discovered = ws.mystery_sites.iter().any(|ms| {
            ms.discovered && {
                let dx = ms.x - dry_x;
                let dy = ms.y - dry_y;
                dx * dx + dy * dy <= 784.0
            }
        });
        score += (near_trees * 3 + near_food * 4 + near_metal * 7) as f32
            + if near_discovered { 28.0 } else { 0.0 };

        let march_d = ((dry_x - from_x) * (dry_x - from_x) + (dry_y - from_y) * (dry_y - from_y)).sqrt();
        if march_d >= min_dist && march_d <= min_dist * 1.9 {
            score += 14.0;
        }
        if score > best_score {
            best_score = score;
            best_spot = Some((dry_x, dry_y));
        }
    }
    best_spot
}

/// 6. Ekspedisi Hijrah Organik (TIADA makanan percuma! Bekalan hanya diambil daripada stor kampung sebenar).
fn evaluate_satellite_migration(ws: &mut WorldState) -> bool {
    let max_villages = match ws.config.grid_size {
        0..=180 => 6,
        181..=300 => 9,
        301..=450 => 12,
        _ => 18,
    };
    if ws.villages.len() >= max_villages {
        return false;
    }
    if ws
        .settlers
        .iter()
        .any(|s| s.is_alive && s.current_action == ACT_HIJRAH)
    {
        return false;
    }

    let mut source_vid: Option<(i32, f32, f32)> = None;
    for v in &ws.villages {
        let pop = economy::village_population(ws, v.id);
        let houses = economy::village_house_count(ws, v.id);
        if pop >= 14 || (houses >= 8 && pop >= 12) {
            source_vid = Some((v.id, v.center_x, v.center_y));
            break;
        }
    }
    let Some((src_vid, src_x, src_y)) = source_vid else {
        return false;
    };

    let min_dist = match ws.config.grid_size {
        0..=180 => 44.0,
        181..=300 => 52.0,
        301..=450 => 58.0,
        _ => 68.0,
    };
    let Some((spot_x, spot_y)) =
        find_fertile_migration_spot_away_from_all(ws, min_dist, src_x, src_y)
    else {
        return false;
    };

    let adult_age = ws.config.adult_age as f32;
    let members: Vec<usize> = ws
        .settlers
        .iter()
        .enumerate()
        .filter(|(_, s)| s.is_alive && s.village_id == src_vid)
        .map(|(idx, _)| idx)
        .collect();
    if members.len() < 10 {
        return false;
    }

    let reachable: Vec<usize> = members
        .iter()
        .copied()
        .filter(|&idx| {
            let s = &ws.settlers[idx];
            let has_boat = s.count_item(ITEM_PERAHU_KAYU) > 0 || ws.has_any_jetty;
            economy::can_reach(ws, s.x, s.y, spot_x, spot_y, has_boat)
        })
        .collect();

    // Pilih ketua perintis berkahwin (bukan Tetua) atau pasangan dewasa bujang
    let mut pioneers: Vec<usize> = Vec::with_capacity(6);
    let married_leader = reachable
        .iter()
        .copied()
        .filter(|&idx| {
            let s = &ws.settlers[idx];
            s.spouse_id > 0
                && !s.is_chief
                && s.age_years >= adult_age
                && s.age_years <= 46.0
                && s.health > 60.0
                && reachable.iter().any(|&oi| ws.settlers[oi].id == s.spouse_id)
        })
        .max_by(|&a, &b| {
            let sa = &ws.settlers[a];
            let sb = &ws.settlers[b];
            let score = |x: &SettlerState| {
                x.curiosity + x.iq as f32 * 0.6 + if x.has_trait(TRAIT_INGIN_TAHU) { 25.0 } else { 0.0 }
            };
            score(sa)
                .partial_cmp(&score(sb))
                .unwrap_or(std::cmp::Ordering::Equal)
        });

    let leader_idx = if let Some(l_idx) = married_leader {
        let sp_id = ws.settlers[l_idx].spouse_id;
        let sp_idx = reachable.iter().copied().find(|&oi| ws.settlers[oi].id == sp_id);
        pioneers.push(l_idx);
        if let Some(si) = sp_idx {
            pioneers.push(si);
            let l_kids = ws.settlers[l_idx].children_ids.clone();
            let s_kids = ws.settlers[si].children_ids.clone();
            for &oi in &reachable {
                let oid = ws.settlers[oi].id;
                if !pioneers.contains(&oi)
                    && ws.settlers[oi].age_years < 14.0
                    && (l_kids.contains(&oid) || s_kids.contains(&oid))
                {
                    pioneers.push(oi);
                }
            }
        }
        l_idx
    } else {
        let male = reachable
            .iter()
            .copied()
            .filter(|&i| {
                let s = &ws.settlers[i];
                !s.is_chief && s.gender == GENDER_LELAKI && s.age_years >= adult_age && s.health > 60.0
            })
            .max_by(|&a, &b| {
                let sa = ws.settlers[a].curiosity + ws.settlers[a].iq as f32;
                let sb = ws.settlers[b].curiosity + ws.settlers[b].iq as f32;
                sa.partial_cmp(&sb).unwrap_or(std::cmp::Ordering::Equal)
            });
        let Some(m_idx) = male else {
            return false;
        };
        let female = reachable
            .iter()
            .copied()
            .filter(|&i| {
                let s = &ws.settlers[i];
                !s.is_chief
                    && s.gender == GENDER_PEREMPUAN
                    && s.age_years >= adult_age
                    && s.health > 60.0
                    && !are_blood_relatives(&ws.settlers[m_idx], s)
            })
            .max_by(|&a, &b| {
                let sa = ws.settlers[a].curiosity + ws.settlers[a].iq as f32;
                let sb = ws.settlers[b].curiosity + ws.settlers[b].iq as f32;
                sa.partial_cmp(&sb).unwrap_or(std::cmp::Ordering::Equal)
            });
        let Some(f_idx) = female else {
            return false;
        };
        pioneers.push(m_idx);
        pioneers.push(f_idx);
        m_idx
    };

    let extra_slots = members.len().saturating_sub(8 + pioneers.len()).min(3);
    if extra_slots > 0 {
        let mut singles: Vec<usize> = reachable
            .iter()
            .copied()
            .filter(|&i| {
                let s = &ws.settlers[i];
                !pioneers.contains(&i)
                    && !s.is_chief
                    && s.spouse_id <= 0
                    && s.age_years >= adult_age
                    && s.health > 60.0
            })
            .collect();
        singles.sort_by(|&a, &b| {
            let sa = ws.settlers[a].curiosity + ws.settlers[a].iq as f32;
            let sb = ws.settlers[b].curiosity + ws.settlers[b].iq as f32;
            sb.partial_cmp(&sa).unwrap_or(std::cmp::Ordering::Equal)
        });
        for idx in singles.into_iter().take(extra_slots) {
            pioneers.push(idx);
        }
    }
    if pioneers.len() < 2 {
        return false;
    }

    let new_vid = ws.villages.iter().map(|v| v.id).max().unwrap_or(1) + 1;
    ws.villages.push(VillageState {
        id: new_vid,
        center_x: spot_x,
        center_y: spot_y,
        founded_year: ws.current_year,
        chief_id: -1,
        festival_timer: 0.0,
        kingdom_id: -1,
    });

    let max_c = (ws.config.grid_size as f32 - 6.0).max(6.0);
    for &p_idx in &pioneers {
        // Ambil bekalan daripada stor SEBENAR kampung asal jika wujud (TIADA makanan percuma dari udara!)
        if ws.settlers[p_idx].total_food() < 2 {
            let need = (2 - ws.settlers[p_idx].total_food()) as i32;
            let mut taken = 0i32;
            for st in &mut ws.structures {
                if st.village_id == src_vid
                    && (st.struct_type == STRUCT_JELAPANG || st.struct_type == STRUCT_RAK_SALAI)
                    && st.stored_food > 0
                {
                    let grab = (need - taken).min(st.stored_food);
                    st.stored_food -= grab;
                    taken += grab;
                    if taken >= need {
                        break;
                    }
                }
            }
            if taken > 0 {
                ws.settlers[p_idx].add_item(ITEM_DAGING_SALAI, taken as u16);
            }
        }
        let ox = (ws.rng.next_f32() - 0.5) * 3.5;
        let oy = (ws.rng.next_f32() - 0.5) * 3.5;
        let mx = (spot_x + ox).clamp(5.0, max_c);
        let my = (spot_y + oy).clamp(5.0, max_c);
        let p = &mut ws.settlers[p_idx];
        p.village_id = new_vid;
        p.migration_target_x = mx;
        p.migration_target_y = my;
        p.target_x = mx;
        p.target_y = my;
        p.current_action = ACT_HIJRAH;
        p.decision_cooldown = 6.0;
    }

    let leader_id = ws.settlers[leader_idx].id;
    ws.push_event(
        SIM_EV_MIGRATION_STARTED,
        9,
        leader_id,
        new_vid,
        pioneers.len() as i32,
        src_vid,
        spot_x,
        spot_y,
    );
    true
}

pub fn compute_inter_village_relation(ws: &WorldState, v1_id: i32, v2_id: i32) -> f32 {
    let mut m1: [usize; 8] = [0; 8];
    let mut n1 = 0usize;
    let mut m2: [usize; 8] = [0; 8];
    let mut n2 = 0usize;
    for (idx, s) in ws.settlers.iter().enumerate() {
        if !s.is_alive {
            continue;
        }
        if s.village_id == v1_id && n1 < 8 {
            m1[n1] = idx;
            n1 += 1;
        } else if s.village_id == v2_id && n2 < 8 {
            m2[n2] = idx;
            n2 += 1;
        }
        if n1 >= 8 && n2 >= 8 {
            break;
        }
    }
    if n1 == 0 || n2 == 0 {
        return 10.0;
    }
    let mut sum = 0.0f32;
    let mut count = 0usize;
    for &i1 in &m1[..n1] {
        for &i2 in &m2[..n2] {
            sum += ws.settlers[i1].get_affinity(ws.settlers[i2].id);
            count += 1;
        }
    }
    if count == 0 {
        10.0
    } else {
        (sum / count as f32).clamp(-100.0, 100.0)
    }
}

/// 7. Karavan Dagang Antara Kampung (Jika Boleh Dicapai & Aman)
fn evaluate_caravan_trade(ws: &mut WorldState) {
    if ws.villages.len() < 2 || ws.is_night() {
        return;
    }
    let active_caravans = ws
        .settlers
        .iter()
        .filter(|s| s.is_alive && s.current_action == ACT_KARAVAN)
        .count();
    if active_caravans >= 2 || ws.rng.next_i32(100) >= 24 {
        return;
    }

    let from_i = ws.rng.next_usize(ws.villages.len());
    let mut to_i = ws.rng.next_usize(ws.villages.len() - 1);
    if to_i >= from_i {
        to_i += 1;
    }
    let from_vid = ws.villages[from_i].id;
    let from_x = ws.villages[from_i].center_x;
    let from_y = ws.villages[from_i].center_y;
    let to_vid = ws.villages[to_i].id;
    let to_x = ws.villages[to_i].center_x;
    let to_y = ws.villages[to_i].center_y;

    if !economy::can_reach(ws, from_x, from_y, to_x, to_y, ws.has_any_jetty) {
        return;
    }
    if compute_inter_village_relation(ws, from_vid, to_vid) < -15.0 {
        return;
    }

    let adult_age = ws.config.adult_age as f32;
    let trader_idx = ws.settlers.iter().position(|s| {
        s.is_alive
            && s.village_id == from_vid
            && s.age_years >= adult_age
            && !s.is_chief
            && s.pregnancy_timer < 0.0
            && s.ailment == AILMENT_NONE
            && s.hunger < 55.0
            && s.thirst < 55.0
            && !matches!(
                s.current_action,
                ACT_KARAVAN
                    | ACT_HIJRAH
                    | ACT_SERBU
                    | ACT_LARI
                    | ACT_JAGA_ANAK
                    | ACT_LINDUNG
                    | ACT_EKSPEDISI
                    | ACT_SERANG_SARANG
            )
            && s.inventory.iter().any(|&q| q >= 2)
    });
    let Some(t_idx) = trader_idx else {
        return;
    };

    // Utamakan Pasar Pekan atau Balai Persekutuan kampung destinasi jika ada
    let mut dest_x = to_x;
    let mut dest_y = to_y;
    let structures = &ws.structures;
    ws.structure_grid.for_each_in_radius(to_x, to_y, 38.0, |st_idx| {
        let st = &structures[st_idx];
        if st.struct_type == STRUCT_PASAR_BARTER || st.struct_type == STRUCT_BALAI_AGUNG {
            dest_x = st.x;
            dest_y = st.y;
            return false;
        }
        true
    });

    let tid = ws.settlers[t_idx].id;
    let tx = ws.settlers[t_idx].x;
    let ty = ws.settlers[t_idx].y;
    {
        let tr = &mut ws.settlers[t_idx];
        tr.current_action = ACT_KARAVAN;
        tr.caravan_target_village_id = to_vid;
        tr.target_x = dest_x;
        tr.target_y = dest_y;
        tr.decision_cooldown = 6.0;
    }
    ws.push_event(SIM_EV_CARAVAN_STARTED, 4, tid, to_vid, from_vid, 0, tx, ty);
}

pub fn handle_caravan_arrival(ws: &mut WorldState, trader_idx: usize) {
    if trader_idx >= ws.settlers.len() || !ws.settlers[trader_idx].is_alive {
        return;
    }
    let tid = ws.settlers[trader_idx].id;
    let tx = ws.settlers[trader_idx].x;
    let ty = ws.settlers[trader_idx].y;
    let target_vid = ws.settlers[trader_idx].caravan_target_village_id;
    let home_vid = ws.settlers[trader_idx].village_id;

    let mut locals: Vec<usize> = Vec::with_capacity(4);
    let settlers = &ws.settlers;
    ws.settler_grid.for_each_in_radius(tx, ty, 18.0, |idx| {
        let s = &settlers[idx];
        if s.is_alive && s.village_id == target_vid && idx != trader_idx {
            let dx = s.x - tx;
            let dy = s.y - ty;
            if dx * dx + dy * dy <= 324.0 {
                locals.push(idx);
                if locals.len() >= 4 {
                    return false;
                }
            }
        }
        true
    });

    let mut traded = false;
    for &l_idx in &locals {
        if try_barter(ws, trader_idx, l_idx) {
            traded = true;
            break;
        }
    }

    let mut at_market = false;
    let structures = &ws.structures;
    ws.structure_grid.for_each_in_radius(tx, ty, 16.0, |st_idx| {
        let st = &structures[st_idx];
        if (st.struct_type == STRUCT_PASAR_BARTER || st.struct_type == STRUCT_BALAI_AGUNG)
            && ((st.x - tx) * (st.x - tx) + (st.y - ty) * (st.y - ty)) <= 256.0
        {
            at_market = true;
            return false;
        }
        true
    });
    let dip_gain = if at_market { 14.0 } else { 8.0 };
    if let Some(&host_idx) = locals.first() {
        let host_id = ws.settlers[host_idx].id;
        ws.settlers[trader_idx].adjust_affinity(host_id, dip_gain);
        ws.settlers[host_idx].adjust_affinity(tid, dip_gain);
    }

    let (hx, hy) = ws
        .villages
        .iter()
        .find(|v| v.id == home_vid)
        .map(|v| (v.center_x, v.center_y))
        .unwrap_or((ws.config.grid_size as f32 * 0.5, ws.config.grid_size as f32 * 0.5));

    {
        let tr = &mut ws.settlers[trader_idx];
        tr.caravan_target_village_id = -1;
        tr.current_action = ACT_MERANTAU;
        tr.target_x = hx;
        tr.target_y = hy;
        tr.decision_cooldown = 4.0;
    }
    ws.push_event(
        SIM_EV_CARAVAN_ARRIVED,
        4,
        tid,
        target_vid,
        if traded { 1 } else { 0 },
        0,
        tx,
        ty,
    );
}

/// 8. Pewarisan Harta & Ilmu Apabila Penduduk Meninggal Dunia
pub fn handle_inheritance(ws: &mut WorldState, dead: &SettlerState) {
    let mut has_any = false;
    for &item in &HEIRLOOM_ITEMS {
        if dead.count_item(item) > 0 {
            has_any = true;
            break;
        }
    }
    if !has_any {
        return;
    }

    // Keutamaan pewaris: 1) Pasangan hidup, 2) Anak sulung hidup, 3) Ahli klan terdekat sekampung
    let spouse_idx = if dead.spouse_id > 0 {
        ws.settler_id_to_idx
            .get(&dead.spouse_id)
            .copied()
            .filter(|&i| i < ws.settlers.len() && ws.settlers[i].is_alive)
    } else {
        None
    };

    let oldest_child = if spouse_idx.is_none() {
        let mut best: Option<(usize, f32)> = None;
        for &cid in &dead.children_ids {
            if let Some(&ci) = ws.settler_id_to_idx.get(&cid) {
                if ci < ws.settlers.len() && ws.settlers[ci].is_alive {
                    let age = ws.settlers[ci].age_years;
                    if best.map(|(_, ba)| age > ba).unwrap_or(true) {
                        best = Some((ci, age));
                    }
                }
            }
        }
        best.map(|(i, _)| i)
    } else {
        None
    };

    let clan_member = if spouse_idx.is_none() && oldest_child.is_none() {
        let mut best: Option<(usize, f32)> = None;
        for (i, s) in ws.settlers.iter().enumerate() {
            if s.is_alive && s.id != dead.id && s.village_id == dead.village_id && s.clan_id == dead.clan_id {
                let d2 = (s.x - dead.x) * (s.x - dead.x) + (s.y - dead.y) * (s.y - dead.y);
                if best.map(|(_, bd)| d2 < bd).unwrap_or(true) {
                    best = Some((i, d2));
                }
            }
        }
        best.map(|(i, _)| i)
    } else {
        None
    };

    let Some(heir_idx) = spouse_idx.or(oldest_child).or(clan_member) else {
        return;
    };

    let mut first_item: i32 = -1;
    let mut total_inherited: i32 = 0;
    for &item in &HEIRLOOM_ITEMS {
        let qty = dead.count_item(item);
        if qty > 0 {
            if first_item < 0 {
                first_item = item as i32;
            }
            ws.settlers[heir_idx].add_item(item, qty);
            total_inherited += qty as i32;
        }
    }

    // Wariskan satu ilmu kraf yang belum dimiliki pewaris
    let missing_crafts = dead.known_crafts_mask & !ws.settlers[heir_idx].known_crafts_mask;
    if missing_crafts != 0 {
        let craft_idx = missing_crafts.trailing_zeros() as usize;
        if craft_idx < ITEM_COUNT {
            ws.settlers[heir_idx].learn_craft(craft_idx);
        }
    }

    let heir_id = ws.settlers[heir_idx].id;
    let hx = ws.settlers[heir_idx].x;
    let hy = ws.settlers[heir_idx].y;
    ws.push_event(
        SIM_EV_INHERITANCE,
        5,
        heir_id,
        dead.id,
        first_item,
        total_inherited,
        hx,
        hy,
    );
}

/// 9. Penularan Penyakit Di Kawasan Sesak (TIADA kunci currentYear >= 2 — 100% fizikal!)
fn evaluate_disease_contagion(ws: &mut WorldState) {
    let carriers: Vec<(i32, i32, f32, f32)> = ws
        .settlers
        .iter()
        .filter(|s| s.is_alive && s.ailment == AILMENT_JANGKITAN)
        .take(8)
        .map(|s| (s.id, s.village_id, s.x, s.y))
        .collect();
    if carriers.is_empty() {
        return;
    }

    let mut new_infections: Vec<(usize, i32, i32, f32, f32)> = Vec::new();
    for (c_id, c_vid, cx, cy) in carriers {
        let mut crowd = 0usize;
        let mut victim_idx: Option<usize> = None;
        let settlers = &ws.settlers;
        ws.settler_grid.for_each_in_radius(cx, cy, 4.3, |oidx| {
            let o = &settlers[oidx];
            if !o.is_alive || o.id == c_id || o.village_id != c_vid {
                return true;
            }
            let dx = o.x - cx;
            let dy = o.y - cy;
            if dx * dx + dy * dy <= 17.64 {
                crowd += 1;
                if victim_idx.is_none()
                    && o.ailment == AILMENT_NONE
                    && o.count_item(ITEM_HERBA) == 0
                {
                    victim_idx = Some(oidx);
                }
                if crowd >= 3 && victim_idx.is_some() {
                    return false;
                }
            }
            true
        });

        let Some(v_idx) = victim_idx else {
            continue;
        };
        if crowd < 3 {
            continue;
        }
        let has_clinic = economy::village_structure_count(ws, c_vid, STRUCT_RUMAH_UBAT) > 0;
        let base_spread = if ws.settlers[v_idx].health < 75.0 || ws.settlers[v_idx].hunger > 60.0 {
            14
        } else {
            6
        };
        let spread_chance = if has_clinic {
            (base_spread / 2).max(2)
        } else {
            base_spread
        };
        if ws.rng.next_i32(100) < spread_chance {
            new_infections.push((
                v_idx,
                ws.settlers[v_idx].id,
                c_vid,
                ws.settlers[v_idx].x,
                ws.settlers[v_idx].y,
            ));
        }
    }

    for (v_idx, vid_s, village_id, vx, vy) in new_infections {
        if v_idx < ws.settlers.len()
            && ws.settlers[v_idx].is_alive
            && ws.settlers[v_idx].ailment == AILMENT_NONE
        {
            ws.settlers[v_idx].ailment = AILMENT_JANGKITAN;
            ws.settlers[v_idx].ailment_severity = 45.0;
            ws.push_event(SIM_EV_CONTAGION, 6, vid_s, village_id, 0, 0, vx, vy);
        }
    }
}

/// 10. Konflik & Serbuan Sumber Antara Kampung (Matematik Kebuluran Tulen)
fn evaluate_inter_village_conflict(ws: &mut WorldState) {
    if ws.villages.len() < 2 {
        return;
    }
    let adult_age = ws.config.adult_age as f32;
    let v_snapshot: Vec<(i32, f32, f32)> = ws
        .villages
        .iter()
        .map(|v| (v.id, v.center_x, v.center_y))
        .collect();

    for &(att_vid, att_x, att_y) in &v_snapshot {
        let own_food: i32 = ws
            .structures
            .iter()
            .filter(|st| {
                st.village_id == att_vid
                    && (st.struct_type == STRUCT_RAK_SALAI || st.struct_type == STRUCT_JELAPANG)
            })
            .map(|st| st.stored_food)
            .sum();
        if own_food > 0 {
            continue;
        }

        for &(tgt_vid, tgt_x, tgt_y) in &v_snapshot {
            if att_vid == tgt_vid {
                continue;
            }
            if !economy::can_reach(ws, att_x, att_y, tgt_x, tgt_y, false) {
                continue;
            }
            let target_rack = ws.structures.iter().find(|st| {
                st.village_id == tgt_vid
                    && (st.struct_type == STRUCT_JELAPANG || st.struct_type == STRUCT_RAK_SALAI)
                    && st.stored_food > 0
            });
            let Some(rack) = target_rack else {
                continue;
            };
            let rack_id = rack.id;
            let rack_x = rack.x;
            let rack_y = rack.y;

            let mut raiders: Vec<usize> = Vec::with_capacity(2);
            for (idx, s) in ws.settlers.iter().enumerate() {
                if s.is_alive
                    && s.village_id == att_vid
                    && s.age_years >= adult_age
                    && s.hunger >= 78.0
                    && s.current_action != ACT_SERBU
                    && (s.has_trait(TRAIT_AGRESIF) || s.has_trait(TRAIT_TAMAK) || s.generation >= 3)
                {
                    raiders.push(idx);
                    if raiders.len() >= 2 {
                        break;
                    }
                }
            }
            if raiders.is_empty() {
                continue;
            }
            let first_rid = ws.settlers[raiders[0]].id;
            for &r_idx in &raiders {
                let r = &mut ws.settlers[r_idx];
                r.current_action = ACT_SERBU;
                r.target_struct_id = rack_id;
                r.target_x = rack_x;
                r.target_y = rack_y;
                r.decision_cooldown = 5.0;
            }
            ws.push_event(
                SIM_EV_RAID_STARTED,
                8,
                first_rid,
                tgt_vid,
                att_vid,
                raiders.len() as i32,
                rack_x,
                rack_y,
            );
            break;
        }
    }
}

pub fn handle_raid_arrival(ws: &mut WorldState, raider_idx: usize) {
    if raider_idx >= ws.settlers.len() || !ws.settlers[raider_idx].is_alive {
        return;
    }
    let rack_id = ws.settlers[raider_idx].target_struct_id;
    let Some(r_idx) = ws.structures.iter().position(|st| st.id == rack_id) else {
        ws.settlers[raider_idx].current_action = ACT_IDLE;
        ws.settlers[raider_idx].decision_cooldown = 0.0;
        return;
    };

    let tgt_vid = ws.structures[r_idx].village_id;
    let rx = ws.structures[r_idx].x;
    let ry = ws.structures[r_idx].y;
    let raider_id = ws.settlers[raider_idx].id;
    let raider_vid = ws.settlers[raider_idx].village_id;

    let stolen = ws.structures[r_idx].stored_food.min(2);
    if stolen > 0 {
        ws.structures[r_idx].stored_food -= stolen;
        ws.settlers[raider_idx].add_item(ITEM_DAGING_SALAI, stolen as u16);
    }

    let mut defender_idx: Option<usize> = None;
    let settlers = &ws.settlers;
    ws.settler_grid.for_each_in_radius(rx, ry, 16.0, |idx| {
        let s = &settlers[idx];
        if s.is_alive && s.village_id == tgt_vid {
            let dx = s.x - rx;
            let dy = s.y - ry;
            if dx * dx + dy * dy <= 256.0 {
                defender_idx = Some(idx);
                return false;
            }
        }
        true
    });

    if let Some(def_idx) = defender_idx {
        let def_id = ws.settlers[def_idx].id;
        let raider_armed = ws.settlers[raider_idx].count_item(ITEM_SENJATA_BESI) > 0
            || ws.settlers[raider_idx].count_item(ITEM_ALAT_GANGSA) > 0
            || ws.settlers[raider_idx].count_item(ITEM_LEMBING) > 0
            || ws.settlers[raider_idx].count_item(ITEM_KAPAK_BATU) > 0;
        let def_armed = ws.settlers[def_idx].count_item(ITEM_SENJATA_BESI) > 0
            || ws.settlers[def_idx].count_item(ITEM_ALAT_GANGSA) > 0
            || ws.settlers[def_idx].count_item(ITEM_LEMBING) > 0
            || ws.settlers[def_idx].count_item(ITEM_KAPAK_BATU) > 0;

        let mut has_tower = false;
        let structures = &ws.structures;
        ws.structure_grid.for_each_in_radius(rx, ry, 26.0, |st_idx| {
            let st = &structures[st_idx];
            if (st.struct_type == STRUCT_KOTA_KUBU || st.struct_type == STRUCT_MENARA_KAWAL)
                && ((st.x - rx) * (st.x - rx) + (st.y - ry) * (st.y - ry)) <= 676.0
            {
                has_tower = true;
                return false;
            }
            true
        });

        let dmg_raider = (if def_armed { 32.0 } else { 18.0 }) + if has_tower { 16.0 } else { 0.0 };
        let dmg_def = (if raider_armed { 28.0 } else { 14.0 }) * if has_tower { 0.55 } else { 1.0 };

        {
            let r = &mut ws.settlers[raider_idx];
            r.health = (r.health - dmg_raider).max(0.0);
            r.ailment = AILMENT_LUKA_BERDARAH;
            r.ailment_severity = 55.0;
            r.cause_of_death_code = DEATH_COMBAT;
        }
        {
            let d = &mut ws.settlers[def_idx];
            d.health = (d.health - dmg_def).max(0.0);
            d.ailment = AILMENT_LUKA_BERDARAH;
            d.ailment_severity = 45.0;
            d.cause_of_death_code = DEATH_COMBAT;
        }

        for m in &mut ws.settlers {
            if !m.is_alive {
                continue;
            }
            if m.village_id == tgt_vid {
                m.adjust_affinity(raider_id, -55.0);
            } else if m.village_id == raider_vid {
                m.adjust_affinity(def_id, -45.0);
            }
        }
        ws.push_event(SIM_EV_RAID_BATTLE, 8, def_id, raider_id, tgt_vid, stolen, rx, ry);
    } else {
        ws.push_event(SIM_EV_RAID_STOLEN, 6, raider_id, tgt_vid, stolen, 0, rx, ry);
    }

    let (hx, hy) = ws
        .villages
        .iter()
        .find(|v| v.id == raider_vid)
        .map(|v| (v.center_x, v.center_y))
        .unwrap_or((ws.config.grid_size as f32 * 0.5, ws.config.grid_size as f32 * 0.5));
    let r = &mut ws.settlers[raider_idx];
    r.current_action = ACT_LARI;
    r.target_struct_id = -1;
    r.target_x = hx;
    r.target_y = hy;
    r.decision_cooldown = 4.0;
}

/// 11. Pembentukan Kerajaan & Peralihan Ibu Kota Secara Organik (Tiada Kunci Era Kaku!)
fn evaluate_kingdoms(ws: &mut WorldState) {
    if ws.villages.len() < 2 {
        return;
    }
    let total_pop: usize = ws.settlers.iter().filter(|s| s.is_alive).count();
    if ws.villages.len() < 3 && total_pop < 24 {
        return;
    }

    let v_len = ws.villages.len();
    for vi in 0..v_len {
        let vid = ws.villages[vi].id;
        let cur_kid = ws.villages[vi].kingdom_id;
        if cur_kid > 0 && ws.kingdoms.iter().any(|k| k.id == cur_kid) {
            continue;
        }

        let mut friendly_kid: Option<i32> = None;
        for k in &ws.kingdoms {
            if compute_inter_village_relation(ws, vid, k.capital_village_id) >= 12.0 {
                friendly_kid = Some(k.id);
                break;
            }
        }
        if let Some(fk) = friendly_kid {
            ws.villages[vi].kingdom_id = fk;
            let vx = ws.villages[vi].center_x;
            let vy = ws.villages[vi].center_y;
            ws.push_event(SIM_EV_KINGDOM_JOINED, 7, vid, fk, 0, 0, vx, vy);
            continue;
        }

        let v_pop = economy::village_population(ws, vid);
        if ws.kingdoms.is_empty() || v_pop >= 8 {
            let new_kid = ws.kingdoms.iter().map(|k| k.id).max().unwrap_or(0) + 1;
            ws.kingdoms.push(KingdomState {
                id: new_kid,
                capital_village_id: vid,
                founded_year: ws.current_year,
            });
            ws.villages[vi].kingdom_id = new_kid;
            let vx = ws.villages[vi].center_x;
            let vy = ws.villages[vi].center_y;
            ws.push_event(SIM_EV_KINGDOM_FOUNDED, 9, new_kid, vid, 0, 0, vx, vy);
        }
    }

    // Semak peralihan ibu kota organik kepada penempatan paling kuat dalam kerajaan
    let k_len = ws.kingdoms.len();
    for ki in 0..k_len {
        let kid = ws.kingdoms[ki].id;
        let old_cap = ws.kingdoms[ki].capital_village_id;
        let mut best_cap: Option<(i32, usize, f32, f32)> = None;
        for v in &ws.villages {
            if v.kingdom_id != kid {
                continue;
            }
            let pop = economy::village_population(ws, v.id);
            let structs = ws
                .structures
                .iter()
                .filter(|st| st.village_id == v.id && st.struct_type != STRUCT_BATU_NISAN)
                .count();
            let bonus = (if economy::village_structure_count(ws, v.id, STRUCT_BALAI_AGUNG) > 0 {
                15
            } else {
                0
            }) + (if economy::village_structure_count(ws, v.id, STRUCT_ISTANA_DIRAJA) > 0 {
                25
            } else {
                0
            });
            let power = pop * 3 + structs + bonus;
            if best_cap.map(|(_, bp, _, _)| power > bp).unwrap_or(true) {
                best_cap = Some((v.id, power, v.center_x, v.center_y));
            }
        }
        if let Some((new_cap, _, cx, cy)) = best_cap {
            if new_cap != old_cap {
                ws.kingdoms[ki].capital_village_id = new_cap;
                ws.push_event(SIM_EV_CAPITAL_SHIFTED, 8, kid, new_cap, old_cap, 0, cx, cy);
            }
        }
    }
}

fn pick_ruling_clan_id(ws: &WorldState) -> i32 {
    let cap_vid = ws
        .kingdoms
        .first()
        .map(|k| k.capital_village_id)
        .or_else(|| ws.villages.first().map(|v| v.id))
        .unwrap_or(1);

    if let Some(chief) = ws
        .settlers
        .iter()
        .find(|s| s.is_alive && s.is_chief && s.village_id == cap_vid)
        .or_else(|| ws.settlers.iter().find(|s| s.is_alive && s.is_chief))
    {
        return chief.clan_id;
    }

    let mut counts: HashMap<i32, usize> = HashMap::new();
    for s in &ws.settlers {
        if s.is_alive && s.clan_id != 0 {
            *counts.entry(s.clan_id).or_insert(0) += 1;
        }
    }
    counts
        .into_iter()
        .max_by_key(|&(_, c)| c)
        .map(|(cid, _)| cid)
        .unwrap_or(0)
}

/// 12. Evolusi Tahap Tamadun DUA HALA (Boleh Naik DAN Boleh Runtuh / Zaman Gelap + Dinasti Organik!)
pub fn evaluate_civilization_stage_bidirectional(ws: &mut WorldState) {
    let mut pop = 0usize;
    let mut max_gen = 1u16;
    let mut has_bronze = (ws.first_discoveries_crafts_mask & (1u32 << ITEM_ALAT_GANGSA)) != 0;
    for s in &ws.settlers {
        if !s.is_alive {
            continue;
        }
        pop += 1;
        if s.generation > max_gen {
            max_gen = s.generation;
        }
        if !has_bronze && (s.count_item(ITEM_ALAT_GANGSA) > 0 || s.count_item(ITEM_BIJIH_LOGAM) > 0)
        {
            has_bronze = true;
        }
    }

    let active_structs = ws
        .structures
        .iter()
        .filter(|st| st.struct_type != STRUCT_BATU_NISAN)
        .count();
    let has_perm_hut = ws
        .structures
        .iter()
        .any(|st| matches!(st.struct_type, STRUCT_PONDOK_KEKAL | STRUCT_RUMAH_BATU | STRUCT_RUMAH_AGAM));
    let discovered_sites = ws.mystery_sites.iter().filter(|m| m.discovered).count();
    let total_discoveries = (ws.first_discoveries_crafts_mask.count_ones()
        + ws.first_discoveries_structs_mask.count_ones()) as usize;
    let active_villages = ws
        .villages
        .iter()
        .filter(|v| economy::village_population(ws, v.id) > 0)
        .count();
    let active_kingdoms = ws
        .kingdoms
        .iter()
        .filter(|k| economy::village_population(ws, k.capital_village_id) > 0)
        .count();

    let pop_scale = (ws.config.max_settlers as f32 / 480.0).clamp(0.4, 1.3);
    let req_pop = |base: usize, floor: usize| -> usize {
        ((base as f32 * pop_scale) as usize).max(floor)
    };

    let candidate = if (pop >= req_pop(460, 8) && max_gen >= 10)
        || (ws.civ_stage >= STAGE_EMPAYAR_NUSANTARA && pop >= req_pop(340, 8) && active_structs >= 40)
    {
        STAGE_ERA_DINASTI
    } else if (pop >= req_pop(320, 8) && active_villages >= 5 && max_gen >= 7)
        || (active_kingdoms >= 2 && pop >= req_pop(260, 8))
    {
        STAGE_EMPAYAR_NUSANTARA
    } else if (pop >= req_pop(210, 8) && active_villages >= 4)
        || (max_gen >= 5 && discovered_sites >= 2 && pop >= req_pop(140, 8))
    {
        STAGE_ZAMAN_BESI
    } else if (active_kingdoms >= 1 && pop >= req_pop(130, 8))
        || (active_villages >= 3 && max_gen >= 4 && pop >= req_pop(110, 8))
    {
        STAGE_KERAJAAN_BERDAULAT
    } else if pop >= req_pop(85, 32) || (has_bronze && active_villages >= 2 && max_gen >= 3) {
        STAGE_ZAMAN_GANGSA
    } else if active_villages >= 2 || pop >= req_pop(70, 26) {
        STAGE_PERSEKUTUAN
    } else if (pop >= req_pop(28, 14) && max_gen >= 2)
        || (pop >= req_pop(22, 12) && active_structs >= 10)
    {
        STAGE_PEKAN
    } else if pop >= req_pop(16, 10) && total_discoveries >= 4 {
        STAGE_TUKANG
    } else if pop >= req_pop(11, 8) || (has_perm_hut && pop >= 5) {
        STAGE_KAMPUNG
    } else {
        STAGE_NOMAD
    };

    let half = ws.config.grid_size as f32 * 0.5;
    let prev_stage = ws.civ_stage;

    if candidate > prev_stage {
        ws.civ_stage = candidate;
        ws.stage_decline_years = 0;
        if candidate == STAGE_ERA_DINASTI && ws.dynasty_number <= 0 {
            ws.dynasty_number = 1;
            ws.dynasty_clan_id = pick_ruling_clan_id(ws);
            ws.dynasty_start_year = ws.current_year;
        }
        ws.push_event(
            SIM_EV_STAGE_CHANGED,
            10,
            -1,
            -1,
            candidate as i32,
            prev_stage as i32,
            half,
            half,
        );
        if !ws.villages.is_empty() {
            start_village_festival(ws, 0, 48.0, 2);
        }
    } else if candidate < prev_stage {
        // Tamadun BOLEH RUNTUH ke Zaman Gelap secara organik jika populasi/struktur merosot teruk!
        let drop_gap = prev_stage - candidate;
        ws.stage_decline_years += 1;
        if drop_gap >= 2 || ws.stage_decline_years >= 2 || pop <= 4 {
            let next_stage = if drop_gap >= 2 {
                prev_stage.saturating_sub(1).max(candidate)
            } else {
                candidate
            };
            ws.civ_stage = next_stage;
            ws.stage_decline_years = 0;
            ws.push_event(
                SIM_EV_STAGE_COLLAPSED,
                10,
                -1,
                -1,
                next_stage as i32,
                prev_stage as i32,
                half,
                half,
            );
        }
    } else {
        ws.stage_decline_years = 0;
        // Era Dinasti Organik: Dinasti HANYA bertukar apabila wangsa/klan penguasa sebenar bertukar (TIADA paksa 25 tahun!)
        if ws.civ_stage == STAGE_ERA_DINASTI {
            let cur_clan = pick_ruling_clan_id(ws);
            if ws.dynasty_number <= 0 {
                ws.dynasty_number = 1;
                ws.dynasty_clan_id = cur_clan;
                ws.dynasty_start_year = ws.current_year;
            } else if cur_clan != 0
                && ws.dynasty_clan_id != 0
                && cur_clan != ws.dynasty_clan_id
                && (ws.current_year - ws.dynasty_start_year) >= 3
            {
                ws.dynasty_number += 1;
                ws.dynasty_clan_id = cur_clan;
                ws.dynasty_start_year = ws.current_year;
                ws.push_event(
                    SIM_EV_DYNASTY_CHANGED,
                    10,
                    cur_clan,
                    -1,
                    ws.dynasty_number,
                    0,
                    half,
                    half,
                );
                if !ws.villages.is_empty() {
                    start_village_festival(ws, 0, 50.0, 3);
                }
            }
        }
    }
}
