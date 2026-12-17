#![allow(dead_code)]

use crate::craft;
use crate::economy;
use crate::types::*;
use crate::world::WorldState;

// Bitflags aura struktur per settler
const AURA_LUXURY: u8 = 1 << 0;
const AURA_STONE: u8 = 1 << 1;
const AURA_SHELTER: u8 = 1 << 2;
const AURA_FIRE: u8 = 1 << 3;
const AURA_HALL: u8 = 1 << 4;
const AURA_CLINIC: u8 = 1 << 5;

/// Jalankan 1 tick penuh otak penduduk, 7 meter badan, pergerakan, aksi fizikal, hidupan liar & sarang pemangsa.
pub fn step_brain_and_wildlife(ws: &mut WorldState, dt: f32) {
    if dt <= 0.0 {
        return;
    }
    step_settlers(ws, dt);
    step_wildlife(ws, dt);
    step_predator_dens(ws, dt);
}

fn has_river_transport(ws: &WorldState, s: &SettlerState) -> bool {
    s.count_item(ITEM_PERAHU_KAYU) > 0 || ws.has_any_jetty
}

fn is_armed_for_defense(s: &SettlerState) -> bool {
    s.count_item(ITEM_SENJATA_BESI) > 0
        || s.count_item(ITEM_ALAT_GANGSA) > 0
        || s.count_item(ITEM_LEMBING) > 0
        || s.count_item(ITEM_KAPAK_BATU) > 0
        || s.count_item(ITEM_OBOR_API) > 0
        || s.count_item(ITEM_PISAU_BATU) > 0
        || s.count_item(ITEM_TUKUL_BATU) > 0
}

fn is_armed_for_hunt(s: &SettlerState) -> bool {
    s.count_item(ITEM_SENJATA_BESI) > 0
        || s.count_item(ITEM_ALAT_GANGSA) > 0
        || s.count_item(ITEM_LEMBING) > 0
}

fn village_bit(village_id: i32) -> u32 {
    if village_id <= 0 {
        1u32
    } else {
        1u32 << ((village_id - 1) as u32 & 31)
    }
}

fn broadcast_respect(ws: &mut WorldState, target_id: i32, village_id: i32, delta: f32) {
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

fn compute_all_settler_auras(ws: &WorldState, out: &mut Vec<u8>) {
    let sc = ws.settlers.len();
    out.clear();
    out.resize(sc, 0);
    if ws.structures.is_empty() {
        return;
    }

    let structures = &ws.structures;
    for i in 0..sc {
        let s = &ws.settlers[i];
        if !s.is_alive {
            continue;
        }
        let sx = s.x;
        let sy = s.y;
        let mut flags = 0u8;
        ws.structure_grid.for_each_in_radius(sx, sy, 24.0, |st_idx| {
            let st = &structures[st_idx];
            if !matches!(
                st.struct_type,
                STRUCT_RUMAH_AGAM
                    | STRUCT_RUMAH_BATU
                    | STRUCT_PONDOK_KEKAL
                    | STRUCT_PONDOK_DAUN
                    | STRUCT_PONDOK_SINGGAH
                    | STRUCT_UNGGUN_API
                    | STRUCT_BALAI_AGUNG
                    | STRUCT_ISTANA_DIRAJA
                    | STRUCT_MENARA_ILMU
                    | STRUCT_MONUMEN_DINASTI
                    | STRUCT_RUMAH_UBAT
            ) {
                return true;
            }
            let dx = st.x - sx;
            let dy = st.y - sy;
            let d2 = dx * dx + dy * dy;
            if d2 > 576.0 {
                return true;
            }
            match st.struct_type {
                STRUCT_RUMAH_AGAM => {
                    if d2 <= 42.25 {
                        flags |= AURA_LUXURY | AURA_STONE | AURA_SHELTER;
                    }
                }
                STRUCT_RUMAH_BATU => {
                    if d2 <= 30.25 {
                        flags |= AURA_STONE | AURA_SHELTER;
                    }
                }
                STRUCT_PONDOK_KEKAL | STRUCT_PONDOK_DAUN | STRUCT_PONDOK_SINGGAH => {
                    if d2 <= 25.0 {
                        flags |= AURA_SHELTER;
                    }
                }
                STRUCT_UNGGUN_API => {
                    if st.fuel > 5.0 && d2 <= 64.0 {
                        flags |= AURA_FIRE;
                    }
                }
                STRUCT_BALAI_AGUNG
                | STRUCT_ISTANA_DIRAJA
                | STRUCT_MENARA_ILMU
                | STRUCT_MONUMEN_DINASTI => {
                    flags |= AURA_HALL;
                }
                STRUCT_RUMAH_UBAT => {
                    if d2 <= 30.25 {
                        flags |= AURA_CLINIC;
                    }
                }
                _ => {}
            }
            true
        });
        out[i] = flags;
    }
}

fn find_nearest_structure_by_mask(
    ws: &WorldState,
    x: f32,
    y: f32,
    type_mask: u32,
    max_dist: f32,
    require_food: bool,
    require_fuel: bool,
    require_ripe: bool,
) -> Option<usize> {
    let max_d2 = max_dist * max_dist;
    let mut best_idx: Option<usize> = None;
    let mut best_d2 = max_d2;
    let structures = &ws.structures;

    ws.structure_grid
        .for_each_in_radius(x, y, max_dist, |idx| {
            let st = &structures[idx];
            let bit = 1u32 << (st.struct_type as u32 & 31);
            if (type_mask & bit) == 0 {
                return true;
            }
            if require_food && st.stored_food <= 0 {
                return true;
            }
            if require_fuel && st.fuel <= 5.0 {
                return true;
            }
            if require_ripe && st.crop_progress < 95.0 {
                return true;
            }
            let dx = st.x - x;
            let dy = st.y - y;
            let d2 = dx * dx + dy * dy;
            if d2 >= best_d2 {
                return true;
            }
            if st.struct_type != STRUCT_JAMBATAN_KAYU && !economy::can_reach(ws, x, y, st.x, st.y, false)
            {
                return true;
            }
            best_d2 = d2;
            best_idx = Some(idx);
            true
        });
    best_idx
}

fn find_nearest_resource_by_mask(
    ws: &WorldState,
    x: f32,
    y: f32,
    res_mask: u32,
    max_dist: f32,
    has_boat: bool,
) -> Option<usize> {
    let max_d2 = max_dist * max_dist;
    let mut best_idx: Option<usize> = None;
    let mut best_d2 = max_d2;
    let resources = &ws.resources;

    ws.resource_grid
        .for_each_in_radius(x, y, max_dist, |idx| {
            let r = &resources[idx];
            if r.amount <= 0 {
                return true;
            }
            let bit = 1u32 << (r.res_type as u32 & 31);
            if (res_mask & bit) == 0 {
                return true;
            }
            let dx = r.x - x;
            let dy = r.y - y;
            let d2 = dx * dx + dy * dy;
            if d2 >= best_d2 {
                return true;
            }
            if !economy::can_reach(ws, x, y, r.x, r.y, has_boat) {
                return true;
            }
            best_d2 = d2;
            best_idx = Some(idx);
            true
        });
    best_idx
}

fn find_nearest_wildlife(
    ws: &WorldState,
    x: f32,
    y: f32,
    predators_only: bool,
    max_dist: f32,
    check_reach: bool,
) -> Option<usize> {
    let max_d2 = max_dist * max_dist;
    let mut best_idx: Option<usize> = None;
    let mut best_d2 = max_d2;
    let wildlife = &ws.wildlife;

    ws.wildlife_grid
        .for_each_in_radius(x, y, max_dist, |idx| {
            let w = &wildlife[idx];
            if w.health <= 0.0 {
                return true;
            }
            let is_pred = w.kind == WILD_PEMANGSA_MALAM;
            if is_pred != predators_only {
                return true;
            }
            let dx = w.x - x;
            let dy = w.y - y;
            let d2 = dx * dx + dy * dy;
            if d2 >= best_d2 {
                return true;
            }
            if check_reach && !economy::can_reach(ws, x, y, w.x, w.y, false) {
                return true;
            }
            best_d2 = d2;
            best_idx = Some(idx);
            true
        });
    best_idx
}

fn find_nearest_water_bank(ws: &WorldState, x: f32, y: f32) -> (f32, f32) {
    let n = ws.config.grid_size as i32;
    if n < 8 {
        return (x, y);
    }
    let sx = (x as i32).clamp(2, n - 3);
    let my_side = ws.get_river_side(x, y);
    let mut best_x = x;
    let mut best_y = y;
    let mut best_d2 = f32::MAX;
    let min_rx = (sx - 55).max(3);
    let max_rx = (sx + 55).min(n - 4);
    let n_u = ws.config.grid_size;

    let mut rx = min_rx;
    while rx <= max_rx {
        let rx_u = rx as usize;
        let edge_y = if my_side < 0 {
            (ws.river_min_y[rx_u] - 1).clamp(2, n - 3)
        } else {
            (ws.river_max_y[rx_u] + 1).clamp(2, n - 3)
        };
        if ws.terrain[(edge_y as usize) * n_u + rx_u] != 1 {
            let fx = rx as f32 + 0.5;
            let fy = edge_y as f32 + 0.5;
            let dx = fx - x;
            let dy = fy - y;
            let d2 = dx * dx + dy * dy;
            if d2 < best_d2 {
                best_d2 = d2;
                best_x = fx;
                best_y = fy;
            }
        }
        rx += 2;
    }
    (best_x, best_y)
}

fn eat_from_bag(ws: &mut WorldState, s_idx: usize, near_fire: bool) -> bool {
    if ws.settlers[s_idx].remove_item(ITEM_DAGING_SALAI, 1) {
        let s = &mut ws.settlers[s_idx];
        s.hunger = (s.hunger - 55.0).max(0.0);
        s.morale = (s.morale + 5.0).min(100.0);
        return true;
    }
    if ws.settlers[s_idx].remove_item(ITEM_BUAH, 1) {
        let iq = ws.settlers[s_idx].iq;
        let keep_seed = iq >= 42 && ws.rng.next_i32(100) < 35;
        let s = &mut ws.settlers[s_idx];
        s.hunger = (s.hunger - 32.0).max(0.0);
        s.thirst = (s.thirst - 8.0).max(0.0);
        if keep_seed {
            s.add_item(ITEM_BENIH, 1);
        }
        return true;
    }
    if ws.settlers[s_idx].remove_item(ITEM_DAGING_MENTAH, 1) {
        if near_fire {
            ws.settlers[s_idx].hunger = (ws.settlers[s_idx].hunger - 48.0).max(0.0);
        } else {
            let sick_roll = ws.rng.next_i32(100) < 35;
            let s = &mut ws.settlers[s_idx];
            s.hunger = (s.hunger - 30.0).max(0.0);
            if sick_roll {
                s.health = (s.health - 12.0).max(0.0);
                s.ailment = AILMENT_JANGKITAN;
                s.ailment_severity = 40.0;
            }
        }
        return true;
    }
    false
}

/// Penglihatan organik semasa merantau: kesan Tapak Misteri & Sarang Pemangsa apabila betul-betul berdekatan (TIADA GPS ghaib!).
fn scan_organic_sight(ws: &mut WorldState, s_idx: usize) {
    let (s_id, sx, sy, vid, is_explorer) = {
        let s = &ws.settlers[s_idx];
        if !s.is_alive {
            return;
        }
        (
            s.id,
            s.x,
            s.y,
            s.village_id,
            s.has_trait(TRAIT_INGIN_TAHU) || s.curiosity >= 70.0,
        )
    };
    let sight_r = if is_explorer { 16.0f32 } else { 11.5f32 };
    let sight_r2 = sight_r * sight_r;
    let vbit = village_bit(vid);

    let mut spotted_sites: Vec<(i32, u8, f32, f32)> = Vec::new();
    for site in &mut ws.mystery_sites {
        if (site.known_by_villages_mask & vbit) != 0 {
            continue;
        }
        let dx = site.x - sx;
        let dy = site.y - sy;
        if dx * dx + dy * dy <= sight_r2 {
            site.known_by_villages_mask |= vbit;
            spotted_sites.push((site.id, site.site_type, site.x, site.y));
        }
    }
    for (site_id, s_type, mx, my) in spotted_sites {
        ws.push_event(
            SIM_EV_MYSTERY_SPOTTED,
            6,
            s_id,
            site_id,
            s_type as i32,
            vid,
            mx,
            my,
        );
    }

    let mut spotted_dens: Vec<(i32, f32, f32)> = Vec::new();
    for den in &mut ws.predator_dens {
        if (den.discovered_mask & vbit) != 0 {
            continue;
        }
        let dx = den.x - sx;
        let dy = den.y - sy;
        if dx * dx + dy * dy <= sight_r2 {
            den.discovered_mask |= vbit;
            spotted_dens.push((den.id, den.x, den.y));
        }
    }
    for (den_id, dx, dy) in spotted_dens {
        ws.push_event(SIM_EV_DEN_SPOTTED, 6, s_id, den_id, vid, 0, dx, dy);
    }
}

fn wander_organic(ws: &mut WorldState, s_idx: usize) {
    let (sx, sy, is_explorer, has_boat) = {
        let s = &ws.settlers[s_idx];
        (
            s.x,
            s.y,
            s.has_trait(TRAIT_INGIN_TAHU) || s.has_trait(TRAIT_BERANI) || s.curiosity >= 68.0,
            has_river_transport(ws, s),
        )
    };
    let radius = if is_explorer { 38.0f32 } else { 18.0f32 };
    let max_c = (ws.config.grid_size as f32 - 5.0).max(5.0);
    let mut chosen_x = sx;
    let mut chosen_y = sy;

    for _ in 0..10 {
        let rx = (sx + (ws.rng.next_f32() - 0.5) * radius * 2.0).clamp(4.0, max_c);
        let ry = (sy + (ws.rng.next_f32() - 0.5) * radius * 2.0).clamp(4.0, max_c);
        if !ws.is_water(rx, ry) && economy::can_reach(ws, sx, sy, rx, ry, has_boat) {
            chosen_x = rx;
            chosen_y = ry;
            break;
        }
    }
    let s = &mut ws.settlers[s_idx];
    s.current_action = ACT_MERANTAU;
    s.target_x = chosen_x;
    s.target_y = chosen_y;
}

fn pick_desired_resource_mask(ws: &WorldState, s: &SettlerState) -> (u32, f32) {
    let mut mask = 0u32;
    let high_iq = s.iq >= 52;
    let wood_target: u16 = if s.iq >= 60 { 6 } else { 3 };
    let clay_target: u16 = if s.iq >= 60 { 4 } else { 2 };
    let stone_target: u16 = if s.iq >= 60 { 4 } else if high_iq { 3 } else { 0 };

    if s.count_item(ITEM_BATU_TAJAM) < 2 {
        mask |= 1 << RES_BATU_TAJAM;
    }
    if s.count_item(ITEM_RANTING) < 3 {
        mask |= 1 << RES_RANTING;
    }
    if s.count_item(ITEM_ROTAN) < 2 {
        mask |= 1 << RES_ROTAN;
    }
    if s.count_item(ITEM_KAYU) < wood_target {
        mask |= 1 << RES_POKOK_BALAK;
    }
    if stone_target > 0 && s.count_item(ITEM_BATU_BULAT) < stone_target && high_iq {
        mask |= 1 << RES_BATU_BULAT;
    }
    if s.count_item(ITEM_TANAH_LIAT) < clay_target && s.iq >= 50 {
        mask |= 1 << RES_TANAH_LIAT;
    }
    if s.count_item(ITEM_BIJIH_LOGAM) < 3 && s.iq >= 58 {
        mask |= 1 << RES_BIJIH_LOGAM;
    }
    let has_kids = !s.children_ids.is_empty();
    let herb_target: u16 = if s.iq >= 62 { 3 } else { 2 };
    if s.count_item(ITEM_HERBA) < herb_target
        && (has_kids || s.has_trait(TRAIT_PENYAYANG) || s.has_trait(TRAIT_PEMURAH) || s.iq >= 62)
    {
        mask |= 1 << RES_HERBA;
    }
    if s.total_food() < if has_kids { 3 } else { 2 } {
        mask |= 1 << RES_SEMAK_BUAH;
    }
    if mask == 0 {
        mask = (1 << RES_POKOK_BALAK)
            | (1 << RES_BATU_BULAT)
            | (1 << RES_TANAH_LIAT)
            | (1 << RES_SEMAK_BUAH)
            | (1 << RES_ROTAN);
    }
    let search_dist = if (mask & (1 << RES_BIJIH_LOGAM)) != 0 {
        115.0
    } else {
        62.0
    };
    let _ = ws;
    (mask, search_dist)
}

/// Otak keputusan individu tulen (SettlerBrain dalam Rust — sifar alokasi String & sifar GPS ghaib).
pub fn think_settler(ws: &mut WorldState, s_idx: usize) {
    if s_idx >= ws.settlers.len() {
        return;
    }
    if !ws.settlers[s_idx].is_alive || ws.settlers[s_idx].decision_cooldown > 0.0 {
        return;
    }

    // 0. Kekalkan misi jangka panjang (tapi hanya jika tidak kebuluran/dahaga kritikal!)
    {
        let (act, mig_x, mig_y, hunger, thirst, health, tgt_st, car_vid, exp_sid, den_id) = {
            let s = &ws.settlers[s_idx];
            (
                s.current_action,
                s.migration_target_x,
                s.migration_target_y,
                s.hunger,
                s.thirst,
                s.health,
                s.target_struct_id,
                s.caravan_target_village_id,
                s.expedition_site_id,
                s.target_den_id,
            )
        };
        if act == ACT_HIJRAH && mig_x >= 0.0 && hunger < 82.0 && thirst < 82.0 {
            ws.settlers[s_idx].target_x = mig_x;
            ws.settlers[s_idx].target_y = mig_y;
            return;
        }
        if act == ACT_SERBU && tgt_st >= 0 {
            return;
        }
        if act == ACT_KARAVAN && car_vid >= 0 && hunger < 82.0 && thirst < 82.0 {
            return;
        }
        if act == ACT_EKSPEDISI && exp_sid >= 0 && health > 35.0 && hunger < 80.0 && thirst < 80.0 {
            let found_site = ws
                .mystery_sites
                .iter()
                .find(|ms| ms.id == exp_sid && !ms.discovered)
                .map(|ms| (ms.x, ms.y));
            if let Some((tx, ty)) = found_site {
                ws.settlers[s_idx].target_x = tx;
                ws.settlers[s_idx].target_y = ty;
                return;
            } else {
                ws.settlers[s_idx].expedition_site_id = -1;
            }
        }
        if act == ACT_SERANG_SARANG
            && den_id >= 0
            && health > 40.0
            && hunger < 82.0
            && thirst < 82.0
        {
            let found_den = ws
                .predator_dens
                .iter()
                .find(|d| d.id == den_id)
                .map(|d| (d.x, d.y));
            if let Some((tx, ty)) = found_den {
                ws.settlers[s_idx].target_x = tx;
                ws.settlers[s_idx].target_y = ty;
                return;
            } else {
                ws.settlers[s_idx].target_den_id = -1;
            }
        }
    }

    // Reset sasaran lama
    {
        let s = &mut ws.settlers[s_idx];
        s.target_node_id = -1;
        s.target_struct_id = -1;
        s.target_wildlife_id = -1;
        s.target_settler_id = -1;
        s.target_den_id = -1;
    }

    let max_c = (ws.config.grid_size as f32 - 4.0).max(4.0);
    let night_now = ws.is_night();
    let adult_age = ws.config.adult_age as f32;

    let mask_fire: u32 = 1 << STRUCT_UNGGUN_API;
    let mask_well: u32 = 1 << STRUCT_PERIGI;
    let mask_clinic: u32 = 1 << STRUCT_RUMAH_UBAT;
    let mask_storage: u32 = (1 << STRUCT_JELAPANG) | (1 << STRUCT_RAK_SALAI);
    let mask_shelter: u32 = (1 << STRUCT_RUMAH_AGAM)
        | (1 << STRUCT_RUMAH_BATU)
        | (1 << STRUCT_PONDOK_KEKAL)
        | (1 << STRUCT_PONDOK_DAUN);
    let mask_shelter_way: u32 = mask_shelter | (1 << STRUCT_PONDOK_SINGGAH);
    let mask_festival: u32 = (1 << STRUCT_BALAI_AGUNG) | (1 << STRUCT_UNGGUN_API);
    let mask_farm: u32 = 1 << STRUCT_PETAK_TANAMAN;
    let mask_hub: u32 = (1 << STRUCT_ISTANA_DIRAJA)
        | (1 << STRUCT_MENARA_ILMU)
        | (1 << STRUCT_PASAR_BARTER)
        | (1 << STRUCT_BALAI_AGUNG)
        | (1 << STRUCT_UNGGUN_API);
    let mask_workshop: u32 = (1 << STRUCT_BENGKEL_TUKANG) | (1 << STRUCT_RELAU_GANGSA);

    let (sx, sy, age, vid) = {
        let s = &ws.settlers[s_idx];
        (s.x, s.y, s.age_years, s.village_id)
    };

    // ==================== 0. KANAK-KANAK (< 8 TAHUN) ====================
    if age < 8.0 {
        let parents = ws.settlers[s_idx].parent_ids;
        let mut primary_parent_idx: Option<usize> = None;
        for pid in parents {
            if pid > 0 {
                if let Some(&pidx) = ws.settler_id_to_idx.get(&pid) {
                    if pidx < ws.settlers.len() && ws.settlers[pidx].is_alive {
                        if primary_parent_idx.is_none()
                            || ws.settlers[pidx].gender == GENDER_PEREMPUAN
                        {
                            primary_parent_idx = Some(pidx);
                        }
                    }
                }
            }
        }
        let fire_idx = find_nearest_structure_by_mask(ws, sx, sy, mask_fire, 42.0, false, false, false);
        let shelter_idx = find_nearest_structure_by_mask(ws, sx, sy, mask_shelter, 42.0, false, false, false);
        let (anchor_x, anchor_y) = if let Some(pidx) = primary_parent_idx {
            (ws.settlers[pidx].x, ws.settlers[pidx].y)
        } else if let Some(sh) = shelter_idx {
            (ws.structures[sh].x, ws.structures[sh].y)
        } else if let Some(fi) = fire_idx {
            (ws.structures[fi].x, ws.structures[fi].y)
        } else {
            (sx, sy)
        };

        // 0A. Elak kebakaran padang
        let wf_pos = ws
            .wildfires
            .iter()
            .find(|f| {
                let dx = f.x - sx;
                let dy = f.y - sy;
                dx * dx + dy * dy < 49.0
            })
            .map(|f| (f.x, f.y));
        if let Some((wfx, wfy)) = wf_pos {
            let dx = sx - wfx;
            let dy = sy - wfy;
            let d = (dx * dx + dy * dy).sqrt().max(0.5);
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_LARI;
            s.target_x = (sx + (dx / d) * 13.0).clamp(3.0, max_c);
            s.target_y = (sy + (dy / d) * 13.0).clamp(3.0, max_c);
            s.decision_cooldown = 1.8;
            return;
        }

        // 0B. Lari dari pemangsa
        if let Some(pred_idx) = find_nearest_wildlife(ws, sx, sy, true, 12.0, false) {
            let px = ws.wildlife[pred_idx].x;
            let py = ws.wildlife[pred_idx].y;
            let safe_idx = fire_idx.or(shelter_idx);
            let (tx, ty) = if let Some(si) = safe_idx {
                let sfx = ws.structures[si].x;
                let sfy = ws.structures[si].y;
                if (sfx - px) * (sfx - px) + (sfy - py) * (sfy - py) > 25.0 {
                    (sfx, sfy)
                } else {
                    let dx = sx - px;
                    let dy = sy - py;
                    let d = (dx * dx + dy * dy).sqrt().max(0.5);
                    ((sx + (dx / d) * 15.0).clamp(3.0, max_c), (sy + (dy / d) * 15.0).clamp(3.0, max_c))
                }
            } else {
                let dx = sx - px;
                let dy = sy - py;
                let d = (dx * dx + dy * dy).sqrt().max(0.5);
                ((sx + (dx / d) * 15.0).clamp(3.0, max_c), (sy + (dy / d) * 15.0).clamp(3.0, max_c))
            };
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_LARI;
            s.target_x = tx;
            s.target_y = ty;
            s.decision_cooldown = 1.6;
            return;
        }

        // 0C. Dahaga (>= 50)
        if ws.settlers[s_idx].thirst >= 50.0 {
            if let Some(pidx) = primary_parent_idx {
                let p = &ws.settlers[pidx];
                let d2 = (p.x - sx) * (p.x - sx) + (p.y - sy) * (p.y - sy);
                if d2 <= 100.0 && p.thirst < 75.0 && age < 3.0 {
                    let tx = p.x;
                    let ty = p.y;
                    let s = &mut ws.settlers[s_idx];
                    s.current_action = ACT_BERSOSIAL;
                    s.target_x = tx;
                    s.target_y = ty;
                    s.decision_cooldown = 1.8;
                    return;
                }
            }
            if let Some(w_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_well, 40.0, false, false, false) {
                let wid = ws.structures[w_idx].id;
                let wx = ws.structures[w_idx].x;
                let wy = ws.structures[w_idx].y;
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_CARI_AIR;
                s.target_struct_id = wid;
                s.target_x = wx;
                s.target_y = wy;
                s.decision_cooldown = 2.0;
                return;
            }
            let (wx, wy) = find_nearest_water_bank(ws, sx, sy);
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_CARI_AIR;
            s.target_x = wx;
            s.target_y = wy;
            s.decision_cooldown = 2.0;
            return;
        }

        // 0D. Sejuk (< 32)
        if ws.settlers[s_idx].body_temp < 32.0 {
            let warm_fire = find_nearest_structure_by_mask(ws, sx, sy, mask_fire, 42.0, false, true, false);
            if let Some(w_idx) = warm_fire.or(shelter_idx) {
                let wid = ws.structures[w_idx].id;
                let wx = ws.structures[w_idx].x + (ws.rng.next_f32() - 0.5) * 1.8;
                let wy = ws.structures[w_idx].y + (ws.rng.next_f32() - 0.5) * 1.8;
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_PANAS_BADAN;
                s.target_struct_id = wid;
                s.target_x = wx.clamp(3.0, max_c);
                s.target_y = wy.clamp(3.0, max_c);
                s.decision_cooldown = 2.2;
                return;
            }
        }

        // 0E. Sakit / cedera
        if ws.settlers[s_idx].ailment != AILMENT_NONE || ws.settlers[s_idx].health < 68.0 {
            if let Some(c_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_clinic, 48.0, false, false, false) {
                let cid = ws.structures[c_idx].id;
                let cx = ws.structures[c_idx].x;
                let cy = ws.structures[c_idx].y;
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_RAWAT_DIRI;
                s.target_struct_id = cid;
                s.target_x = cx;
                s.target_y = cy;
                s.decision_cooldown = 2.5;
                return;
            }
            if let Some(pidx) = primary_parent_idx {
                let tx = ws.settlers[pidx].x;
                let ty = ws.settlers[pidx].y;
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_BERSOSIAL;
                s.target_x = tx;
                s.target_y = ty;
                s.decision_cooldown = 2.0;
                return;
            }
        }

        // 0F. Lapar (>= 54)
        if ws.settlers[s_idx].hunger >= 54.0 {
            let near_fire = find_nearest_structure_by_mask(ws, sx, sy, mask_fire, 20.0, false, true, false).is_some();
            if eat_from_bag(ws, s_idx, near_fire) {
                ws.settlers[s_idx].decision_cooldown = 2.0;
                return;
            }
            if let Some(r_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_storage, 38.0, true, false, false) {
                let rid = ws.structures[r_idx].id;
                let rx = ws.structures[r_idx].x;
                let ry = ws.structures[r_idx].y;
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_CARI_MAKAN;
                s.target_struct_id = rid;
                s.target_x = rx;
                s.target_y = ry;
                s.decision_cooldown = 2.2;
                return;
            }
            if let Some(pidx) = primary_parent_idx {
                let p = &ws.settlers[pidx];
                if p.total_food() > 0 || (p.gender == GENDER_PEREMPUAN && age < 3.0) {
                    let tx = p.x;
                    let ty = p.y;
                    let s = &mut ws.settlers[s_idx];
                    s.current_action = ACT_BERSOSIAL;
                    s.target_x = tx;
                    s.target_y = ty;
                    s.decision_cooldown = 2.0;
                    return;
                }
            }
            if let Some(b_idx) = find_nearest_resource_by_mask(ws, sx, sy, 1 << RES_SEMAK_BUAH, 48.0, false) {
                let bid = ws.resources[b_idx].id;
                let bx = ws.resources[b_idx].x;
                let by = ws.resources[b_idx].y;
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_CARI_MAKAN;
                s.target_node_id = bid;
                s.target_x = bx;
                s.target_y = by;
                s.decision_cooldown = 2.2;
                return;
            }
        }

        // 0G. Tidur
        if ws.settlers[s_idx].energy <= 20.0 || night_now {
            let (rx, ry) = if let Some(ri) = shelter_idx.or(fire_idx) {
                (ws.structures[ri].x, ws.structures[ri].y)
            } else {
                (anchor_x, anchor_y)
            };
            let ox = (ws.rng.next_f32() - 0.5) * 2.2;
            let oy = (ws.rng.next_f32() - 0.5) * 2.2;
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_TIDUR;
            s.target_x = (rx + ox).clamp(3.0, max_c);
            s.target_y = (ry + oy).clamp(3.0, max_c);
            s.decision_cooldown = 2.8;
            return;
        }

        let ox = (ws.rng.next_f32() - 0.5) * 3.2;
        let oy = (ws.rng.next_f32() - 0.5) * 3.2;
        let s = &mut ws.settlers[s_idx];
        s.current_action = ACT_BERSOSIAL;
        s.target_x = (anchor_x + ox).clamp(3.0, max_c);
        s.target_y = (anchor_y + oy).clamp(3.0, max_c);
        s.decision_cooldown = 2.8;
        return;
    }

    // ==================== 1A. ELAK KEBAKARAN PADANG ====================
    let wf_pos = ws
        .wildfires
        .iter()
        .find(|f| {
            let dx = f.x - sx;
            let dy = f.y - sy;
            dx * dx + dy * dy < 36.0
        })
        .map(|f| (f.x, f.y));
    if let Some((wfx, wfy)) = wf_pos {
        let dx = sx - wfx;
        let dy = sy - wfy;
        let d = (dx * dx + dy * dy).sqrt().max(0.5);
        let s = &mut ws.settlers[s_idx];
        s.current_action = ACT_LARI;
        s.target_x = (sx + (dx / d) * 12.0).clamp(3.0, max_c);
        s.target_y = (sy + (dy / d) * 12.0).clamp(3.0, max_c);
        s.decision_cooldown = 2.0;
        return;
    }

    // ==================== 1B. PERTAHANAN PEMANGSA ====================
    let mut predator_near_kid: Option<usize> = None;
    if !ws.settlers[s_idx].children_ids.is_empty() {
        let child_count = ws.settlers[s_idx].children_ids.len();
        for ci in 0..child_count {
            let cid = ws.settlers[s_idx].children_ids[ci];
            if let Some(&kidx) = ws.settler_id_to_idx.get(&cid) {
                if kidx < ws.settlers.len()
                    && ws.settlers[kidx].is_alive
                    && ws.settlers[kidx].age_years < 12.0
                {
                    let kx = ws.settlers[kidx].x;
                    let ky = ws.settlers[kidx].y;
                    let d2 = (kx - sx) * (kx - sx) + (ky - sy) * (ky - sy);
                    if d2 <= 1024.0 {
                        if let Some(pidx) = find_nearest_wildlife(ws, kx, ky, true, 15.0, false) {
                            predator_near_kid = Some(pidx);
                            break;
                        }
                    }
                }
            }
        }
    }

    let near_pred = predator_near_kid.or_else(|| find_nearest_wildlife(ws, sx, sy, true, 12.0, false));
    if let Some(pidx) = near_pred {
        let pred_id = ws.wildlife[pidx].id;
        let px = ws.wildlife[pidx].x;
        let py = ws.wildlife[pidx].y;
        let can_defend = {
            let s = &ws.settlers[s_idx];
            s.age_years >= adult_age
                && s.health >= 35.0
                && s.pregnancy_timer < 0.0
                && (predator_near_kid.is_some()
                    || is_armed_for_defense(s)
                    || s.is_chief
                    || s.has_trait(TRAIT_BERANI))
                && (!s.has_trait(TRAIT_PENAKUT) || predator_near_kid.is_some())
        };
        if can_defend {
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_LINDUNG;
            s.target_wildlife_id = pred_id;
            s.target_x = px;
            s.target_y = py;
            s.decision_cooldown = 1.5;
            return;
        }
        let dx = sx - px;
        let dy = sy - py;
        let d = (dx * dx + dy * dy).sqrt().max(0.5);
        let s = &mut ws.settlers[s_idx];
        s.current_action = ACT_LARI;
        s.target_x = (sx + (dx / d) * 14.0).clamp(3.0, max_c);
        s.target_y = (sy + (dy / d) * 14.0).clamp(3.0, max_c);
        s.decision_cooldown = 1.8;
        return;
    }

    // ==================== 2. TENAGA / MALAM ====================
    if ws.settlers[s_idx].energy <= 12.0
        || (night_now
            && ws.settlers[s_idx].energy < 65.0
            && ws.settlers[s_idx].thirst < 75.0
            && ws.settlers[s_idx].hunger < 75.0)
    {
        let rest_idx = find_nearest_structure_by_mask(ws, sx, sy, mask_shelter_way, 38.0, false, false, false)
            .or_else(|| find_nearest_structure_by_mask(ws, sx, sy, mask_fire, 35.0, false, false, false));
        let (tx, ty) = if let Some(ri) = rest_idx {
            let ox = (ws.rng.next_f32() - 0.5) * 2.2;
            let oy = (ws.rng.next_f32() - 0.5) * 2.2;
            (
                (ws.structures[ri].x + ox).clamp(3.0, max_c),
                (ws.structures[ri].y + oy).clamp(3.0, max_c),
            )
        } else {
            (sx, sy)
        };
        let s = &mut ws.settlers[s_idx];
        s.current_action = ACT_TIDUR;
        s.target_x = tx;
        s.target_y = ty;
        s.decision_cooldown = 3.0;
        return;
    }

    // ==================== 3. DAHAGA KRITIKAL (>= 60) ====================
    if ws.settlers[s_idx].thirst >= 60.0 {
        if ws.settlers[s_idx].drink_from_flask() {
            let s = &mut ws.settlers[s_idx];
            s.thirst = (s.thirst - 45.0).max(0.0);
            s.decision_cooldown = 2.0;
            return;
        }
        if let Some(w_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_well, 30.0, false, false, false) {
            let wid = ws.structures[w_idx].id;
            let wx = ws.structures[w_idx].x;
            let wy = ws.structures[w_idx].y;
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_CARI_AIR;
            s.target_struct_id = wid;
            s.target_x = wx;
            s.target_y = wy;
            s.decision_cooldown = 2.5;
            return;
        }
        let (wx, wy) = find_nearest_water_bank(ws, sx, sy);
        let s = &mut ws.settlers[s_idx];
        s.current_action = ACT_CARI_AIR;
        s.target_x = wx;
        s.target_y = wy;
        s.decision_cooldown = 2.5;
        return;
    }

    // ==================== 4. KESEJUKAN EKSTREM (< 30) ====================
    if ws.settlers[s_idx].body_temp < 30.0 {
        if let Some(f_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_fire, 45.0, false, true, false) {
            let fid = ws.structures[f_idx].id;
            let fx = ws.structures[f_idx].x + (ws.rng.next_f32() - 0.5) * 2.5;
            let fy = ws.structures[f_idx].y + (ws.rng.next_f32() - 0.5) * 2.5;
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_PANAS_BADAN;
            s.target_struct_id = fid;
            s.target_x = fx.clamp(3.0, max_c);
            s.target_y = fy.clamp(3.0, max_c);
            s.decision_cooldown = 2.5;
            return;
        }
        if economy::try_build_structure(ws, s_idx, STRUCT_UNGGUN_API) {
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_BINA;
            s.target_x = sx;
            s.target_y = sy;
            s.decision_cooldown = 3.0;
            return;
        }
    }

    // ==================== 5. SAKIT / CEDERA ====================
    if ws.settlers[s_idx].ailment != AILMENT_NONE || ws.settlers[s_idx].health < 65.0 {
        if ws.settlers[s_idx].remove_item(ITEM_HERBA, 1) {
            let s = &mut ws.settlers[s_idx];
            s.health = (s.health + 30.0).min(100.0);
            s.ailment = AILMENT_NONE;
            s.ailment_severity = 0.0;
            s.decision_cooldown = 2.5;
            return;
        }
        if let Some(c_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_clinic, 45.0, false, false, false) {
            let cid = ws.structures[c_idx].id;
            let cx = ws.structures[c_idx].x + (ws.rng.next_f32() - 0.5) * 1.6;
            let cy = ws.structures[c_idx].y + (ws.rng.next_f32() - 0.5) * 1.6;
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_RAWAT_DIRI;
            s.target_struct_id = cid;
            s.target_x = cx.clamp(3.0, max_c);
            s.target_y = cy.clamp(3.0, max_c);
            s.decision_cooldown = 2.8;
            return;
        }
        if let Some(h_idx) = find_nearest_resource_by_mask(ws, sx, sy, 1 << RES_HERBA, 60.0, false) {
            let hid = ws.resources[h_idx].id;
            let hx = ws.resources[h_idx].x;
            let hy = ws.resources[h_idx].y;
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_RAWAT_DIRI;
            s.target_node_id = hid;
            s.target_x = hx;
            s.target_y = hy;
            s.decision_cooldown = 2.5;
            return;
        }
    }

    // ==================== 5A. NALURI IBU BAPA (JAGA ANAK < 8 THN) ====================
    if !ws.settlers[s_idx].children_ids.is_empty()
        && ws.settlers[s_idx].health > 40.0
        && ws.settlers[s_idx].thirst < 80.0
        && ws.settlers[s_idx].hunger < 80.0
    {
        let mut needy_child_idx: Option<usize> = None;
        let mut best_urgency = -1.0f32;
        let child_count = ws.settlers[s_idx].children_ids.len();
        for ci in 0..child_count {
            let cid = ws.settlers[s_idx].children_ids[ci];
            if let Some(&kidx) = ws.settler_id_to_idx.get(&cid) {
                if kidx < ws.settlers.len() {
                    let c = &ws.settlers[kidx];
                    if !c.is_alive || c.age_years >= 8.0 {
                        continue;
                    }
                    let d2 = (c.x - sx) * (c.x - sx) + (c.y - sy) * (c.y - sy);
                    if d2 > 1764.0 {
                        continue;
                    }
                    let mut urgency = 0.0f32;
                    if c.ailment != AILMENT_NONE || c.health < 70.0 {
                        urgency += 95.0;
                    }
                    if c.thirst >= 48.0 {
                        urgency += c.thirst;
                    }
                    if c.hunger >= 48.0 {
                        urgency += c.hunger;
                    }
                    if c.body_temp < 32.0 {
                        urgency += 45.0;
                    }
                    if urgency > best_urgency {
                        best_urgency = urgency;
                        needy_child_idx = Some(kidx);
                    }
                }
            }
        }

        if let Some(kidx) = needy_child_idx {
            let (kid_id, kx, ky, kid_age, child_sick, child_thirsty, child_hungry, child_cold) = {
                let c = &ws.settlers[kidx];
                (
                    c.id,
                    c.x,
                    c.y,
                    c.age_years,
                    c.ailment != AILMENT_NONE || c.health < 70.0,
                    c.thirst >= 48.0,
                    c.hunger >= 48.0,
                    c.body_temp < 32.0,
                )
            };

            if child_sick {
                if ws.settlers[s_idx].count_item(ITEM_HERBA) > 0 {
                    let s = &mut ws.settlers[s_idx];
                    s.current_action = ACT_RAWAT_RAKAN;
                    s.target_settler_id = kid_id;
                    s.target_x = kx;
                    s.target_y = ky;
                    s.decision_cooldown = 2.0;
                    return;
                }
                if let Some(h_idx) = find_nearest_resource_by_mask(ws, sx, sy, 1 << RES_HERBA, 55.0, false) {
                    let hid = ws.resources[h_idx].id;
                    let hx = ws.resources[h_idx].x;
                    let hy = ws.resources[h_idx].y;
                    let s = &mut ws.settlers[s_idx];
                    s.current_action = ACT_KUTIP_SUMBER;
                    s.target_node_id = hid;
                    s.target_x = hx;
                    s.target_y = hy;
                    s.decision_cooldown = 2.2;
                    return;
                }
            }

            if child_thirsty || child_hungry || child_cold {
                let can_feed = !child_hungry
                    || ws.settlers[s_idx].total_food() > 0
                    || (ws.settlers[s_idx].gender == GENDER_PEREMPUAN && kid_age < 3.0);
                if can_feed {
                    let s = &mut ws.settlers[s_idx];
                    s.current_action = ACT_JAGA_ANAK;
                    s.target_settler_id = kid_id;
                    s.target_x = kx;
                    s.target_y = ky;
                    s.decision_cooldown = 2.0;
                    return;
                }
                if let Some(r_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_storage, 40.0, true, false, false) {
                    let rid = ws.structures[r_idx].id;
                    let rx = ws.structures[r_idx].x;
                    let ry = ws.structures[r_idx].y;
                    let s = &mut ws.settlers[s_idx];
                    s.current_action = ACT_CARI_MAKAN;
                    s.target_struct_id = rid;
                    s.target_x = rx;
                    s.target_y = ry;
                    s.decision_cooldown = 2.0;
                    return;
                }
                if let Some(b_idx) = find_nearest_resource_by_mask(ws, sx, sy, 1 << RES_SEMAK_BUAH, 55.0, false) {
                    let bid = ws.resources[b_idx].id;
                    let bx = ws.resources[b_idx].x;
                    let by = ws.resources[b_idx].y;
                    let s = &mut ws.settlers[s_idx];
                    s.current_action = ACT_CARI_MAKAN;
                    s.target_node_id = bid;
                    s.target_x = bx;
                    s.target_y = by;
                    s.decision_cooldown = 2.0;
                    return;
                }
            }
        }
    }

    // ==================== 5B. NALURI MENOLONG (CAREGIVER O(1)) ====================
    {
        let (is_caregiver, my_id, my_spouse) = {
            let s = &ws.settlers[s_idx];
            let ok = s.count_item(ITEM_HERBA) > 0
                && (!s.children_ids.is_empty()
                    || s.has_trait(TRAIT_PENYAYANG)
                    || s.has_trait(TRAIT_PEMURAH)
                    || s.spouse_id > 0);
            (ok, s.id, s.spouse_id)
        };
        if is_caregiver {
            let mut best_p: Option<(i32, f32, f32)> = None;
            let mut best_score = f32::MAX;
            let settlers = &ws.settlers;
            ws.settler_grid.for_each_in_radius(sx, sy, 32.0, |oidx| {
                let o = &settlers[oidx];
                if !o.is_alive || o.id == my_id || o.village_id != vid {
                    return true;
                }
                if o.ailment == AILMENT_NONE && o.health >= 60.0 {
                    return true;
                }
                let d2 = (o.x - sx) * (o.x - sx) + (o.y - sy) * (o.y - sy);
                if d2 > 1024.0 {
                    return true;
                }
                let prio = if o.id == my_spouse {
                    100.0
                } else if o.age_years < 10.0 {
                    200.0
                } else {
                    300.0
                };
                let sc = prio + d2.sqrt();
                if sc < best_score {
                    best_score = sc;
                    best_p = Some((o.id, o.x, o.y));
                }
                true
            });
            if let Some((pid, px, py)) = best_p {
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_RAWAT_RAKAN;
                s.target_settler_id = pid;
                s.target_x = px;
                s.target_y = py;
                s.decision_cooldown = 2.2;
                return;
            }
        }
    }

    // ==================== 6. LAPAR (>= 62) ====================
    if ws.settlers[s_idx].hunger >= 62.0 {
        let near_fire = find_nearest_structure_by_mask(ws, sx, sy, mask_fire, 20.0, false, true, false).is_some();
        if eat_from_bag(ws, s_idx, near_fire) {
            ws.settlers[s_idx].decision_cooldown = 2.0;
            return;
        }
        if let Some(f_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_farm, 35.0, false, false, true) {
            let fid = ws.structures[f_idx].id;
            let fx = ws.structures[f_idx].x;
            let fy = ws.structures[f_idx].y;
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_TANAM_TUAI;
            s.target_struct_id = fid;
            s.target_x = fx;
            s.target_y = fy;
            s.decision_cooldown = 2.5;
            return;
        }
        if let Some(r_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_storage, 44.0, true, false, false) {
            let rid = ws.structures[r_idx].id;
            let rx = ws.structures[r_idx].x;
            let ry = ws.structures[r_idx].y;
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_CARI_MAKAN;
            s.target_struct_id = rid;
            s.target_x = rx;
            s.target_y = ry;
            s.decision_cooldown = 2.5;
            return;
        }
        let berry_idx = find_nearest_resource_by_mask(ws, sx, sy, 1 << RES_SEMAK_BUAH, 65.0, false);
        let can_hunt = ws.settlers[s_idx].age_years >= adult_age
            && is_armed_for_hunt(&ws.settlers[s_idx])
            && ws.settlers[s_idx].pregnancy_timer < 0.0;
        let prey_idx = if can_hunt {
            find_nearest_wildlife(ws, sx, sy, false, 45.0, true)
        } else {
            None
        };
        if let Some(pidx) = prey_idx {
            if berry_idx.is_none() || ws.rng.next_i32(100) < 55 {
                let wid = ws.wildlife[pidx].id;
                let wx = ws.wildlife[pidx].x;
                let wy = ws.wildlife[pidx].y;
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_MEMBURU;
                s.target_wildlife_id = wid;
                s.target_x = wx;
                s.target_y = wy;
                s.decision_cooldown = 2.5;
                return;
            }
        }
        if let Some(b_idx) = berry_idx {
            let bid = ws.resources[b_idx].id;
            let bx = ws.resources[b_idx].x;
            let by = ws.resources[b_idx].y;
            let s = &mut ws.settlers[s_idx];
            s.current_action = ACT_CARI_MAKAN;
            s.target_node_id = bid;
            s.target_x = bx;
            s.target_y = by;
            s.decision_cooldown = 2.5;
            return;
        }
    }

    // ==================== 6B. PESTA UNGGUN API ====================
    if ws.settlers[s_idx].hunger < 72.0 && ws.settlers[s_idx].thirst < 72.0 {
        let fest_pos = ws
            .villages
            .iter()
            .find(|v| v.id == vid && v.festival_timer > 0.0)
            .map(|v| (v.center_x, v.center_y));
        if let Some((vx, vy)) = fest_pos {
            if let Some(ven_idx) = find_nearest_structure_by_mask(ws, vx, vy, mask_festival, 38.0, false, false, false) {
                let ven_id = ws.structures[ven_idx].id;
                let ox = (ws.rng.next_f32() - 0.5) * 4.8;
                let oy = (ws.rng.next_f32() - 0.5) * 4.8;
                let tx = (ws.structures[ven_idx].x + ox).clamp(3.0, max_c);
                let ty = (ws.structures[ven_idx].y + oy).clamp(3.0, max_c);
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_BERPESTA;
                s.target_struct_id = ven_id;
                s.target_x = tx;
                s.target_y = ty;
                s.decision_cooldown = 3.5;
                return;
            }
        }
    }

    // ==================== 7. ZON SELESA (WEIGHTED BOUNDED RATIONALITY) ====================
    // Pilihan diskret: (weight, action_kind, extra_arg)
    // 1=craft, 2=build, 3=farm, 4=gather, 5=social, 6=grave, 7=expedition(known only!), 8=den(known only!), 9=wander
    let mut choices: [(i32, u8, i32); 10] = [(0, 0, 0); 10];
    let mut c_len = 0usize;

    let iq_i = ws.settlers[s_idx].iq as i32;
    let cur_i = ws.settlers[s_idx].curiosity as i32;

    // A. Craft berasaskan MaterialTag
    let near_ws = find_nearest_structure_by_mask(ws, sx, sy, mask_workshop, 18.0, false, false, false).is_some();
    let mut craft_opts: [usize; 12] = [0; 12];
    let mut craft_n = 0usize;
    for law in &craft::CRAFT_LAWS {
        if ws.settlers[s_idx].count_item(law.output) == 0
            && craft::can_craft_by_tags(&ws.settlers[s_idx], law, near_ws)
        {
            craft_opts[craft_n] = law.output;
            craft_n += 1;
        }
    }
    if craft_n > 0 {
        let pick_item = craft_opts[ws.rng.next_usize(craft_n)];
        let w = (26 + if near_ws { 22 } else { 0 } + iq_i / 2 + cur_i / 3).max(10);
        choices[c_len] = (w, 1, pick_item as i32);
        c_len += 1;
    }

    // B. Bina / Naik taraf struktur organik (TIADA kunci minStage!)
    let mut build_opts: [u8; 24] = [0; 24];
    let mut build_n = 0usize;
    for law in &craft::STRUCTURE_LAWS {
        if craft::can_build_organic(&ws.settlers[s_idx], law)
            && economy::can_village_use_more_of(ws, vid, law.output)
        {
            build_opts[build_n] = law.output;
            build_n += 1;
        }
    }
    if build_n > 0 {
        let pick_st = build_opts[ws.rng.next_usize(build_n)];
        let w = (38 + iq_i / 2).max(15);
        choices[c_len] = (w, 2, pick_st as i32);
        c_len += 1;
    }

    // C. Jaga / Tuai kebun
    if let Some(f_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_farm, 30.0, false, false, false) {
        if ws.structures[f_idx].crop_progress >= 95.0 || ws.settlers[s_idx].count_item(ITEM_CANGKUL) > 0 {
            choices[c_len] = (30, 3, f_idx as i32);
            c_len += 1;
        }
    }

    // D. Kumpul bahan alam
    let gather_w = if ws.settlers[s_idx].has_trait(TRAIT_RAJIN) {
        50
    } else if ws.settlers[s_idx].has_trait(TRAIT_PEMALAS) {
        15
    } else {
        34
    };
    choices[c_len] = (gather_w, 4, 0);
    c_len += 1;

    // E. Bersosial & barter di hub
    if let Some(h_idx) = find_nearest_structure_by_mask(ws, sx, sy, mask_hub, 48.0, false, false, false) {
        let hub_t = ws.structures[h_idx].struct_type;
        let hub_bonus = if hub_t != STRUCT_UNGGUN_API { 10 } else { 0 };
        let base_s = if ws.settlers[s_idx].has_trait(TRAIT_PEMURAH)
            || ws.settlers[s_idx].has_trait(TRAIT_PENYAYANG)
            || ws.settlers[s_idx].is_chief
        {
            38
        } else {
            22
        };
        choices[c_len] = (base_s + hub_bonus, 5, h_idx as i32);
        c_len += 1;
    }

    // E2. Ziarah pusara
    if ws.settlers[s_idx].morale < 88.0 {
        if let Some(g_idx) = find_nearest_structure_by_mask(ws, sx, sy, 1 << STRUCT_BATU_NISAN, 32.0, false, false, false) {
            let zw = if ws.settlers[s_idx].has_trait(TRAIT_PENYAYANG) { 14 } else { 7 };
            choices[c_len] = (zw, 6, g_idx as i32);
            c_len += 1;
        }
    }

    // E3. Ekspedisi ke Tapak Misteri YANG SUDAH DIKESAN (TIADA GPS ghaib & TIADA daging percuma!)
    let vbit = village_bit(vid);
    let active_explorers = ws
        .settlers
        .iter()
        .filter(|x| x.is_alive && x.current_action == ACT_EKSPEDISI)
        .count();
    if active_explorers < 3
        && age >= adult_age
        && !ws.settlers[s_idx].is_chief
        && ws.settlers[s_idx].pregnancy_timer < 0.0
        && ws.settlers[s_idx].health > 75.0
        && ws.settlers[s_idx].hunger < 50.0
        && ws.settlers[s_idx].thirst < 50.0
        && ws.settlers[s_idx].energy > 55.0
        && ws.settlers[s_idx].total_food() >= 1
    {
        let has_boat = has_river_transport(ws, &ws.settlers[s_idx]);
        let mut best_site: Option<usize> = None;
        let mut best_d2 = f32::MAX;
        for (idx, site) in ws.mystery_sites.iter().enumerate() {
            if site.discovered || (site.known_by_villages_mask & vbit) == 0 {
                continue;
            }
            if !economy::can_reach(ws, sx, sy, site.x, site.y, has_boat) {
                continue;
            }
            let d2 = (site.x - sx) * (site.x - sx) + (site.y - sy) * (site.y - sy);
            if d2 < best_d2 {
                best_d2 = d2;
                best_site = Some(idx);
            }
        }
        if let Some(site_idx) = best_site {
            let exp_w = if ws.settlers[s_idx].has_trait(TRAIT_INGIN_TAHU)
                || ws.settlers[s_idx].has_trait(TRAIT_BERANI)
                || iq_i >= 64
            {
                34
            } else {
                14
            };
            choices[c_len] = (exp_w, 7, site_idx as i32);
            c_len += 1;
        }
    }

    // E4. Bersihkan Sarang Pemangsa YANG SUDAH DIKESAN (TIADA GPS ghaib & TIADA makanan percuma!)
    let well_armed = ws.settlers[s_idx].count_item(ITEM_SENJATA_BESI) > 0
        || ws.settlers[s_idx].count_item(ITEM_ALAT_GANGSA) > 0
        || ws.settlers[s_idx].count_item(ITEM_LEMBING) > 0
        || ws.settlers[s_idx].count_item(ITEM_KAPAK_BATU) > 0;
    let active_raiders = ws
        .settlers
        .iter()
        .filter(|x| x.is_alive && x.current_action == ACT_SERANG_SARANG)
        .count();
    if well_armed
        && active_raiders < 2
        && age >= adult_age
        && ws.settlers[s_idx].pregnancy_timer < 0.0
        && ws.settlers[s_idx].health > 75.0
        && (ws.settlers[s_idx].has_trait(TRAIT_BERANI)
            || ws.settlers[s_idx].count_item(ITEM_SENJATA_BESI) > 0
            || ws.settlers[s_idx].count_item(ITEM_ALAT_GANGSA) > 0)
    {
        let has_boat = has_river_transport(ws, &ws.settlers[s_idx]);
        let mut best_den: Option<usize> = None;
        let mut best_d2 = 130.0 * 130.0;
        for (idx, den) in ws.predator_dens.iter().enumerate() {
            if (den.discovered_mask & vbit) == 0 {
                continue;
            }
            if !economy::can_reach(ws, sx, sy, den.x, den.y, has_boat) {
                continue;
            }
            let d2 = (den.x - sx) * (den.x - sx) + (den.y - sy) * (den.y - sy);
            if d2 < best_d2 {
                best_d2 = d2;
                best_den = Some(idx);
            }
        }
        if let Some(den_idx) = best_den {
            choices[c_len] = (22, 8, den_idx as i32);
            c_len += 1;
        }
    }

    // F. Merantau / Meneroka (sumber sebenar penemuan tapak misteri & sarang pemangsa!)
    let explore_w = (12 + cur_i / 3 + if ws.settlers[s_idx].has_trait(TRAIT_INGIN_TAHU) { 12 } else { 0 }).max(8);
    choices[c_len] = (explore_w, 9, 0);
    c_len += 1;

    let total_w: i32 = choices[..c_len].iter().map(|&(w, _, _)| w).sum();
    let mut roll = ws.rng.next_i32(total_w.max(1));
    let mut picked_kind = 9u8;
    let mut picked_arg = 0i32;
    for &(w, kind, arg) in &choices[..c_len] {
        roll -= w;
        if roll < 0 {
            picked_kind = kind;
            picked_arg = arg;
            break;
        }
    }

    match picked_kind {
        1 => {
            if economy::try_craft_item(ws, s_idx, picked_arg as usize, near_ws) {
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_CIPTA_ALAT;
                s.decision_cooldown = 3.0;
            } else {
                wander_organic(ws, s_idx);
                ws.settlers[s_idx].decision_cooldown = 2.0;
            }
        }
        2 => {
            if economy::try_build_structure(ws, s_idx, picked_arg as u8) {
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_BINA;
                s.decision_cooldown = 3.5;
            } else {
                wander_organic(ws, s_idx);
                ws.settlers[s_idx].decision_cooldown = 2.0;
            }
        }
        3 => {
            let f_idx = picked_arg as usize;
            if f_idx < ws.structures.len() {
                let fid = ws.structures[f_idx].id;
                let fx = ws.structures[f_idx].x;
                let fy = ws.structures[f_idx].y;
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_TANAM_TUAI;
                s.target_struct_id = fid;
                s.target_x = fx;
                s.target_y = fy;
                s.decision_cooldown = 2.8;
            }
        }
        4 => {
            let (res_mask, search_dist) = pick_desired_resource_mask(ws, &ws.settlers[s_idx]);
            let has_boat = has_river_transport(ws, &ws.settlers[s_idx]);
            if let Some(n_idx) = find_nearest_resource_by_mask(ws, sx, sy, res_mask, search_dist, has_boat) {
                let nid = ws.resources[n_idx].id;
                let nt = ws.resources[n_idx].res_type;
                let nx = ws.resources[n_idx].x;
                let ny = ws.resources[n_idx].y;
                let s = &mut ws.settlers[s_idx];
                s.current_action = if nt == RES_POKOK_BALAK {
                    ACT_TEBANG_KAYU
                } else {
                    ACT_KUTIP_SUMBER
                };
                s.target_node_id = nid;
                s.target_x = nx;
                s.target_y = ny;
            } else {
                wander_organic(ws, s_idx);
            }
            ws.settlers[s_idx].decision_cooldown = 2.5;
        }
        5 => {
            let h_idx = picked_arg as usize;
            if h_idx < ws.structures.len() {
                let hid = ws.structures[h_idx].id;
                let ht = ws.structures[h_idx].struct_type;
                let ox = (ws.rng.next_f32() - 0.5) * 4.2;
                let oy = (ws.rng.next_f32() - 0.5) * 4.2;
                let tx = (ws.structures[h_idx].x + ox).clamp(3.0, max_c);
                let ty = (ws.structures[h_idx].y + oy).clamp(3.0, max_c);
                let s = &mut ws.settlers[s_idx];
                s.current_action = if ht == STRUCT_PASAR_BARTER {
                    ACT_BARTER
                } else {
                    ACT_BERSOSIAL
                };
                s.target_struct_id = hid;
                s.target_x = tx;
                s.target_y = ty;
                s.decision_cooldown = 3.0;
            }
        }
        6 => {
            let g_idx = picked_arg as usize;
            if g_idx < ws.structures.len() {
                let gid = ws.structures[g_idx].id;
                let gx = ws.structures[g_idx].x;
                let gy = ws.structures[g_idx].y;
                let s = &mut ws.settlers[s_idx];
                s.current_action = ACT_ZIARAH;
                s.target_struct_id = gid;
                s.target_x = gx;
                s.target_y = gy;
                s.decision_cooldown = 3.2;
            }
        }
        7 => {
            let site_idx = picked_arg as usize;
            if site_idx < ws.mystery_sites.len() {
                let sid = ws.mystery_sites[site_idx].id;
                let mx = ws.mystery_sites[site_idx].x;
                let my = ws.mystery_sites[site_idx].y;
                let s = &mut ws.settlers[s_idx];
                s.expedition_site_id = sid;
                s.current_action = ACT_EKSPEDISI;
                s.target_x = mx;
                s.target_y = my;
                s.decision_cooldown = 6.0;
            }
        }
        8 => {
            let den_idx = picked_arg as usize;
            if den_idx < ws.predator_dens.len() {
                let did = ws.predator_dens[den_idx].id;
                let dx = ws.predator_dens[den_idx].x;
                let dy = ws.predator_dens[den_idx].y;
                let s = &mut ws.settlers[s_idx];
                s.target_den_id = did;
                s.current_action = ACT_SERANG_SARANG;
                s.target_x = dx;
                s.target_y = dy;
                s.decision_cooldown = 5.0;
            }
        }
        _ => {
            wander_organic(ws, s_idx);
            ws.settlers[s_idx].decision_cooldown = 3.0;
        }
    }
}

/// Kemaskini 7 meter badan, pemikiran berjadual, pergerakan fizikal, aksi tiba & kematian penduduk.
fn step_settlers(ws: &mut WorldState, dt: f32) {
    let sc = ws.settlers.len();
    if sc == 0 {
        return;
    }

    // 1. Bajet pemikiran per tick (O(1) pusingan berjadual)
    let think_budget = match sc {
        n if n > 450 => 30,
        n if n > 200 => 22,
        n if n > 90 => 16,
        _ => 12,
    }
    .min(sc);

    for _ in 0..think_budget {
        if ws.brain_cursor >= ws.settlers.len() {
            ws.brain_cursor = 0;
        }
        let idx = ws.brain_cursor;
        ws.brain_cursor += 1;
        if ws.settlers[idx].is_alive && ws.settlers[idx].decision_cooldown <= 0.0 {
            think_settler(ws, idx);
        }
    }

    // 2. Kira aura bangunan O(1) dengan kitar semula cache (jimat 50-75% carian SpatialGrid & sifar alokasi!)
    ws.aura_tick_counter = ws.aura_tick_counter.wrapping_add(1);
    let mut auras = std::mem::take(&mut ws.cached_settler_auras);
    let aura_interval = if ws.headless_mode { 4u32 } else { 2u32 };
    if auras.len() != ws.settlers.len() || (ws.aura_tick_counter % aura_interval) == 0 {
        compute_all_settler_auras(ws, &mut auras);
    }
    let chiefs: Vec<(i32, i32, f32, f32)> = ws
        .settlers
        .iter()
        .filter(|s| s.is_alive && s.is_chief)
        .map(|s| (s.id, s.village_id, s.x, s.y))
        .collect();

    let days_per_year = ws.config.days_per_year.max(1) as f32;
    let year_delta = dt / (60.0 * days_per_year);
    let old_age_pace = (12.0 / days_per_year).clamp(1.0, 2.0);
    let weather = ws.current_weather;
    let n_grid = ws.config.grid_size;
    let max_coord = (n_grid as f32 - 3.0).max(3.0);
    let max_idx = n_grid.saturating_sub(1) as i32;

    let mut arrived_indices: Vec<usize> = Vec::with_capacity(64);
    let mut dead_indices: Vec<usize> = Vec::new();
    let mut moved_any = false;

    for i in 0..ws.settlers.len() {
        if !ws.settlers[i].is_alive {
            continue;
        }
        let aura = if i < auras.len() { auras[i] } else { 0 };

        // 7 meter badan + metabolisme kanak-kanak
        let (age, sx, sy, vid, s_id, parent_ids) = {
            let s = &mut ws.settlers[i];
            s.age_years += year_delta;
            if s.decision_cooldown > 0.0 {
                s.decision_cooldown = (s.decision_cooldown - dt).max(0.0);
            }
            let child_scale = if s.age_years < 4.0 {
                0.48
            } else if s.age_years < 10.0 {
                0.68
            } else {
                1.0
            };
            let thirst_rate = if weather == WEATHER_KEMARAU_TERIK {
                0.90
            } else {
                0.54
            } * child_scale;
            let hunger_rate = if s.current_action == ACT_TIDUR {
                0.20
            } else {
                0.40
            } * child_scale;
            s.thirst = (s.thirst + thirst_rate * dt).clamp(0.0, 100.0);
            s.hunger = (s.hunger + hunger_rate * dt).clamp(0.0, 100.0);
            (s.age_years, s.x, s.y, s.village_id, s.id, s.parent_ids)
        };

        // Penjagaan pasif bayi (< 3 thn) jika dekat ibu bapa (tolak tenaga/dahaga ibu bapa sebenar!)
        let mut nearby_parent_warm = false;
        if age < 8.0 {
            for pid in parent_ids {
                if pid > 0 {
                    if let Some(&pidx) = ws.settler_id_to_idx.get(&pid) {
                        if pidx < ws.settlers.len() && pidx != i && ws.settlers[pidx].is_alive {
                            let dx = ws.settlers[pidx].x - sx;
                            let dy = ws.settlers[pidx].y - sy;
                            if dx * dx + dy * dy <= 42.25 {
                                if ws.settlers[pidx].body_temp >= 34.0 {
                                    nearby_parent_warm = true;
                                }
                                if age < 3.0
                                    && ws.settlers[pidx].hunger < 84.0
                                    && ws.settlers[pidx].thirst < 84.0
                                {
                                    if ws.settlers[i].thirst > 22.0 {
                                        ws.settlers[i].thirst =
                                            (ws.settlers[i].thirst - 9.5 * dt).max(10.0);
                                        ws.settlers[pidx].thirst =
                                            (ws.settlers[pidx].thirst + 0.14 * dt).min(96.0);
                                    }
                                    if ws.settlers[i].hunger > 22.0 {
                                        ws.settlers[i].hunger =
                                            (ws.settlers[i].hunger - 8.5 * dt).max(10.0);
                                        ws.settlers[pidx].hunger =
                                            (ws.settlers[pidx].hunger + 0.12 * dt).min(96.0);
                                    }
                                }
                                break;
                            }
                        }
                    }
                }
            }
        }

        let chief_nearby = chiefs.iter().any(|&(cid, cvid, cx, cy)| {
            cvid == vid && cid != s_id && ((cx - sx) * (cx - sx) + (cy - sy) * (cy - sy)) <= 196.0
        });

        let infect_roll = ws.rng.next_f32() < 0.004 * dt;
        let old_age_roll = ws.rng.next_f32() < 0.0005 * old_age_pace * dt;
        let mut clinic_cured_event = false;
        let mut cured_ailment = AILMENT_NONE;

        {
            let s = &mut ws.settlers[i];
            let near_luxury = (aura & AURA_LUXURY) != 0;
            let near_stone = (aura & AURA_STONE) != 0;
            let near_shelter = (aura & AURA_SHELTER) != 0;
            let near_fire = (aura & AURA_FIRE) != 0;
            let near_hall = (aura & AURA_HALL) != 0;
            let in_clinic = (aura & AURA_CLINIC) != 0;

            if near_luxury {
                s.morale = (s.morale + 0.35 * dt).min(100.0);
            }
            if s.current_action == ACT_TIDUR {
                let rest_gain = if near_luxury {
                    6.5
                } else if near_stone {
                    5.5
                } else if near_shelter {
                    4.2
                } else {
                    2.6
                };
                s.energy = (s.energy + rest_gain * dt).min(100.0);
            } else {
                s.energy = (s.energy - 0.35 * dt).max(0.0);
            }

            let has_coat = s.count_item(ITEM_PAKAIAN_KULIT) > 0;
            let target_temp = if near_fire {
                56.0
            } else if near_luxury {
                54.0
            } else if near_stone {
                52.0
            } else if nearby_parent_warm {
                48.0
            } else if weather == WEATHER_MALAM_DINGIN && !has_coat {
                18.0
            } else if weather == WEATHER_HUJAN && !has_coat {
                26.0
            } else if weather == WEATHER_KEMARAU_TERIK {
                74.0
            } else {
                50.0
            };
            s.body_temp += (target_temp - s.body_temp) * 0.08 * dt;

            if chief_nearby {
                s.morale = (s.morale + 0.45 * dt).min(100.0);
            }
            if near_hall {
                s.morale = (s.morale + 0.55 * dt).min(100.0);
            }
            if in_clinic && (s.ailment != AILMENT_NONE || s.health < 95.0) {
                s.health = (s.health + 2.4 * dt).min(100.0);
                if s.ailment != AILMENT_NONE {
                    s.ailment_severity -= 6.5 * dt;
                    if s.ailment_severity <= 0.0 {
                        cured_ailment = s.ailment;
                        s.ailment = AILMENT_NONE;
                        s.ailment_severity = 0.0;
                        clinic_cured_event = true;
                    }
                }
            }

            let mut health_drain = 0.0f32;
            if s.ailment != AILMENT_NONE {
                match s.ailment {
                    AILMENT_LUKA_BERDARAH => {
                        health_drain += 0.85;
                        s.cause_of_death_code = DEATH_AILMENT_BLEED;
                        if infect_roll {
                            s.ailment = AILMENT_JANGKITAN;
                        }
                    }
                    AILMENT_JANGKITAN => {
                        health_drain += 0.65;
                        s.cause_of_death_code = DEATH_AILMENT_INFECT;
                    }
                    AILMENT_BISA_ULAR => {
                        health_drain += 1.25;
                        s.cause_of_death_code = DEATH_AILMENT_VENOM;
                    }
                    _ => {}
                }
                if s.hunger < 45.0 && s.thirst < 45.0 && s.current_action == ACT_TIDUR {
                    s.ailment_severity -= 1.5 * dt;
                    if s.ailment_severity <= 0.0 {
                        s.ailment = AILMENT_NONE;
                        s.ailment_severity = 0.0;
                    }
                }
            }

            if s.thirst >= 98.0 {
                health_drain += 2.6;
                s.cause_of_death_code = DEATH_THIRST;
            }
            if s.hunger >= 98.0 {
                health_drain += 1.8;
                s.cause_of_death_code = DEATH_STARVATION;
            }
            if s.body_temp < 16.0 {
                health_drain += 1.4;
                s.cause_of_death_code = DEATH_HYPOTHERMIA;
            }
            if s.age_years > 68.0 && old_age_roll {
                health_drain += 100.0;
                s.cause_of_death_code = DEATH_OLD_AGE;
            }

            if health_drain > 0.0 {
                s.health = (s.health - health_drain * dt).max(0.0);
            } else if s.thirst < 55.0 && s.hunger < 55.0 && (30.0..=72.0).contains(&s.body_temp) {
                s.health = (s.health + 0.58 * dt).min(100.0);
            }

            if s.hunger < 45.0 && s.thirst < 45.0 && s.health > 75.0 {
                s.morale = (s.morale + 0.3 * dt).min(100.0);
                s.curiosity = (s.curiosity + 0.25 * dt).min(100.0);
            } else if s.hunger > 75.0 || s.thirst > 75.0 {
                s.morale = (s.morale - 0.5 * dt).max(0.0);
            }

            if s.health <= 0.0 {
                s.is_alive = false;
                dead_indices.push(i);
                continue;
            }
        }

        if clinic_cured_event {
            ws.push_event(
                SIM_EV_SETTLER_HEALED,
                4,
                s_id,
                -1,
                cured_ailment as i32,
                1,
                sx,
                sy,
            );
        }

        // Kemaskini sasaran dinamik (kejar anak/pesakit/pemangsa/buruan)
        let act = ws.settlers[i].current_action;
        if act == ACT_JAGA_ANAK || act == ACT_RAWAT_RAKAN {
            let tid = ws.settlers[i].target_settler_id;
            if let Some(&tidx) = ws.settler_id_to_idx.get(&tid) {
                if tidx < ws.settlers.len() && ws.settlers[tidx].is_alive {
                    ws.settlers[i].target_x = ws.settlers[tidx].x;
                    ws.settlers[i].target_y = ws.settlers[tidx].y;
                }
            }
        } else if act == ACT_LINDUNG || act == ACT_MEMBURU {
            let wid = ws.settlers[i].target_wildlife_id;
            if let Some(w) = ws.wildlife.iter().find(|x| x.id == wid && x.health > 0.0) {
                ws.settlers[i].target_x = w.x;
                ws.settlers[i].target_y = w.y;
            }
        }

        // Bekalan perjalanan fizikal (makan/minum daripada beg & kendi sebenar SAHAJA — TIADA sihir hilangkan dahaga!)
        if matches!(act, ACT_HIJRAH | ACT_EKSPEDISI | ACT_SERANG_SARANG | ACT_KARAVAN) {
            if ws.settlers[i].hunger >= 68.0 {
                eat_from_bag(ws, i, false);
            }
            if ws.settlers[i].thirst >= 70.0 && ws.settlers[i].drink_from_flask() {
                ws.settlers[i].thirst = (ws.settlers[i].thirst - 45.0).max(10.0);
            }
            // Singgah Pondok Singgah yang betul-betul wujud
            if ws.settlers[i].energy < 70.0 || ws.settlers[i].hunger > 55.0 {
                let near_way = find_nearest_structure_by_mask(
                    ws,
                    sx,
                    sy,
                    1 << STRUCT_PONDOK_SINGGAH,
                    4.5,
                    false,
                    false,
                    false,
                )
                .is_some();
                if near_way {
                    ws.settlers[i].energy = (ws.settlers[i].energy + 12.0 * dt).min(100.0);
                }
            }
        }

        // Pergerakan fizikal + laluan jambatan/perahu + denai
        let (x, y, tx, ty, has_boat, base_spd, arrive_r) = {
            let s = &ws.settlers[i];
            let spd = match s.current_action {
                ACT_LARI => 6.8,
                ACT_LINDUNG => 5.9,
                ACT_EKSPEDISI => 5.2,
                ACT_SERANG_SARANG => 5.4,
                ACT_HIJRAH => 4.9,
                ACT_JAGA_ANAK => 4.8,
                _ if s.ailment != AILMENT_NONE => 2.4,
                _ if s.pregnancy_timer >= 0.0 => 2.9,
                _ if weather == WEATHER_HUJAN => 2.8,
                _ => 4.0,
            };
            let arr = match s.current_action {
                ACT_LINDUNG | ACT_SERANG_SARANG => 2.6,
                ACT_EKSPEDISI => 2.2,
                ACT_JAGA_ANAK | ACT_RAWAT_RAKAN => 2.4,
                _ => 0.7,
            };
            (
                s.x,
                s.y,
                s.target_x,
                s.target_y,
                has_river_transport(ws, s),
                spd,
                arr,
            )
        };

        let my_side = ws.get_river_side(x, y);
        let tgt_side = ws.get_river_side(tx, ty);
        let mut nav_x = tx;
        let mut nav_y = ty;
        let mut blocked_river = false;

        if my_side != 0 && tgt_side != 0 && my_side != tgt_side && !has_boat {
            if let Some(&(bx, ny, sy_b)) = ws
                .completed_bridge_crossings
                .iter()
                .min_by(|a, b| {
                    let sa = (a.0 - x).abs() + (a.0 - tx).abs();
                    let sb = (b.0 - x).abs() + (b.0 - tx).abs();
                    sa.partial_cmp(&sb).unwrap_or(std::cmp::Ordering::Equal)
                })
            {
                let entry_y = if my_side < 0 { ny } else { sy_b };
                let exit_y = if my_side < 0 { sy_b } else { ny };
                nav_x = bx;
                nav_y = if (x - bx).abs() > 1.8 { entry_y } else { exit_y };
            } else {
                blocked_river = true;
            }
        }

        if blocked_river {
            let s = &mut ws.settlers[i];
            s.target_node_id = -1;
            s.target_struct_id = -1;
            s.target_wildlife_id = -1;
            s.target_settler_id = -1;
            if s.current_action == ACT_HIJRAH {
                s.migration_target_x = -1.0;
                s.migration_target_y = -1.0;
            }
            s.target_x = s.x;
            s.target_y = s.y;
            s.current_action = ACT_IDLE;
            s.decision_cooldown = 0.6;
            continue;
        }

        let dx = nav_x - x;
        let dy = nav_y - y;
        let nav_dist = (dx * dx + dy * dy).sqrt();
        let final_dist = ((tx - x) * (tx - x) + (ty - y) * (ty - y)).sqrt();

        if final_dist > arrive_r && nav_dist > 0.25 && act != ACT_TIDUR {
            let on_water = ws.is_water(x, y);
            let on_bridge = on_water && economy::is_on_completed_bridge(ws, x, y);
            let move_spd = if on_water && !on_bridge && has_boat {
                6.4
            } else if on_bridge {
                4.6
            } else if on_water {
                1.8
            } else {
                base_spd
            };

            let step_d = nav_dist.min(move_spd * dt);
            let nx = (x + (dx / nav_dist) * step_d).clamp(2.0, max_coord);
            let ny = (y + (dy / nav_dist) * step_d).clamp(2.0, max_coord);
            let mid_blocked = if step_d > 2.2 && !has_boat {
                let mx = (x + nx) * 0.5;
                let my = (y + ny) * 0.5;
                ws.is_water(mx, my) && !economy::is_on_completed_bridge(ws, mx, my)
            } else {
                false
            };
            let can_step = !mid_blocked
                && (!ws.is_water(nx, ny)
                    || economy::is_on_completed_bridge(ws, nx, ny)
                    || has_boat);

            if can_step {
                ws.settlers[i].x = nx;
                ws.settlers[i].y = ny;
                if !ws.headless_mode {
                    ws.settlers[i].anim_phase += dt * 7.0;
                }
                moved_any = true;

                let gx = (nx as i32).clamp(0, max_idx) as usize;
                let gy = (ny as i32).clamp(0, max_idx) as usize;
                let tidx = gy * n_grid + gx;
                if tidx < ws.terrain.len()
                    && ws.terrain[tidx] == 0
                    && tidx < ws.footpaths.len()
                    && ws.footpaths[tidx] < 95
                    && ws.rng.next_i32(6) == 0
                {
                    let prev_fp = ws.footpaths[tidx];
                    ws.footpaths[tidx] = prev_fp + 1;
                    if prev_fp == 1 {
                        ws.footpath_non_zero_count += 1;
                    }
                    ws.footpath_rev = ws.footpath_rev.wrapping_add(1);
                }
                // Imbasan penglihatan organik untuk mengesan tapak misteri & sarang pemangsa
                if ws.rng.next_i32(4) == 0 {
                    scan_organic_sight(ws, i);
                }
            } else if !ws.is_water(nx, y) {
                ws.settlers[i].x = nx;
                if !ws.headless_mode {
                    ws.settlers[i].anim_phase += dt * 5.0;
                }
                moved_any = true;
            } else if !ws.is_water(x, ny) {
                ws.settlers[i].y = ny;
                if !ws.headless_mode {
                    ws.settlers[i].anim_phase += dt * 5.0;
                }
                moved_any = true;
            } else if act == ACT_CARI_AIR {
                arrived_indices.push(i);
            } else {
                let s = &mut ws.settlers[i];
                s.target_x = s.x;
                s.target_y = s.y;
                s.current_action = ACT_IDLE;
                s.decision_cooldown = 0.6;
            }
        } else {
            arrived_indices.push(i);
        }
    }

    ws.cached_settler_auras = auras;
    if moved_any && (!ws.headless_mode || (ws.aura_tick_counter & 1) == 0 || !dead_indices.is_empty()) {
        ws.rebuild_settler_grid();
    }

    // 3. Jalankan aksi tiba untuk setiap settler yang sampai ke sasaran
    for s_idx in arrived_indices {
        if s_idx < ws.settlers.len() && ws.settlers[s_idx].is_alive {
            execute_arrival_action(ws, s_idx, dt);
        }
    }

    // 4. Urus kematian & batu nisan
    if !dead_indices.is_empty() {
        process_deaths(ws);
    }
}

fn execute_arrival_action(ws: &mut WorldState, s_idx: usize, dt: f32) {
    let act = ws.settlers[s_idx].current_action;
    let (s_id, sx, sy, vid) = {
        let s = &ws.settlers[s_idx];
        (s.id, s.x, s.y, s.village_id)
    };

    match act {
        ACT_EKSPEDISI => {
            let sid = ws.settlers[s_idx].expedition_site_id;
            let mut found_reward: Option<(i32, u8, f32, f32)> = None;
            for site in &mut ws.mystery_sites {
                if site.id == sid && !site.discovered {
                    site.discovered = true;
                    site.discovered_year = ws.current_year;
                    site.known_by_villages_mask |= village_bit(vid);
                    found_reward = Some((site.id, site.site_type, site.x, site.y));
                    break;
                }
            }
            if let Some((site_id, s_type, mx, my)) = found_reward {
                match s_type {
                    0 => {
                        // GUA_PURBA
                        let s = &mut ws.settlers[s_idx];
                        s.iq = (s.iq.saturating_add(10)).min(99);
                        s.learn_craft(ITEM_ALAT_GANGSA);
                        s.learn_craft(ITEM_PERAHU_KAYU);
                    }
                    1 => {
                        // MATA_AIR_PANAS (Fasa R7: pulih fizikal di kolam & dedahkan nod herba liar di tepi mata air tanpa hadiah beg ghaib)
                        {
                            let s = &mut ws.settlers[s_idx];
                            s.health = 100.0;
                            s.ailment = AILMENT_NONE;
                            s.ailment_severity = 0.0;
                            s.refill_flask();
                        }
                        let (hx, hy) = economy::find_nearest_dry_spot(ws, mx + 1.8, my + 1.2, 8);
                        let rid = ws.allocate_id();
                        ws.resources.push(ResourceState {
                            id: rid,
                            res_type: RES_HERBA,
                            x: hx,
                            y: hy,
                            amount: 5,
                            max_amount: 5,
                            regrow_timer: 0.0,
                        });
                        ws.rebuild_resource_grid();
                    }
                    2 => {
                        // BATU_MONOLIT
                        let s = &mut ws.settlers[s_idx];
                        s.iq = (s.iq.saturating_add(12)).min(99);
                        s.curiosity = 100.0;
                    }
                    _ => {
                        // LOMBONG_LAMA (Fasa R7: bongkar urat bijih fizikal untuk dilombong tanpa hadiah bijih terus ke beg)
                        let (ox, oy) = economy::find_nearest_dry_spot(ws, mx + 2.0, my + 1.5, 8);
                        let rid = ws.allocate_id();
                        ws.resources.push(ResourceState {
                            id: rid,
                            res_type: RES_BIJIH_LOGAM,
                            x: ox,
                            y: oy,
                            amount: 10,
                            max_amount: 10,
                            regrow_timer: 0.0,
                        });
                        ws.rebuild_resource_grid();
                    }
                }
                ws.settlers[s_idx].morale = 100.0;
                broadcast_respect(ws, s_id, vid, 16.0);
                ws.push_event(
                    SIM_EV_MYSTERY_DISCOVERED,
                    9,
                    s_id,
                    site_id,
                    s_type as i32,
                    0,
                    mx,
                    my,
                );
            }
            let (hx, hy) = ws
                .villages
                .iter()
                .find(|v| v.id == vid)
                .map(|v| (v.center_x, v.center_y))
                .unwrap_or((sx, sy));
            let s = &mut ws.settlers[s_idx];
            s.expedition_site_id = -1;
            s.target_x = hx;
            s.target_y = hy;
            s.current_action = ACT_MERANTAU;
            s.decision_cooldown = 2.5;
        }

        ACT_SERANG_SARANG => {
            let did = ws.settlers[s_idx].target_den_id;
            let den_pos = ws.predator_dens.iter().position(|d| d.id == did);
            if let Some(d_idx) = den_pos {
                let dx = ws.predator_dens[d_idx].x - sx;
                let dy = ws.predator_dens[d_idx].y - sy;
                if dx * dx + dy * dy <= 10.24 {
                    let dmg = {
                        let s = &ws.settlers[s_idx];
                        if s.count_item(ITEM_SENJATA_BESI) > 0 {
                            88.0
                        } else if s.count_item(ITEM_ALAT_GANGSA) > 0 {
                            65.0
                        } else if s.count_item(ITEM_LEMBING) > 0 {
                            45.0
                        } else {
                            32.0
                        }
                    };
                    ws.predator_dens[d_idx].hp -= dmg;
                    if ws.rng.next_i32(100) < 30 {
                        ws.settlers[s_idx].health = (ws.settlers[s_idx].health - 8.0).max(15.0);
                    }
                    if ws.predator_dens[d_idx].hp <= 0.0 {
                        let den = ws.predator_dens.swap_remove(d_idx);
                        {
                            let s = &mut ws.settlers[s_idx];
                            s.add_item(ITEM_DAGING_MENTAH, 2);
                            s.add_item(ITEM_KULIT, 2);
                            s.add_item(ITEM_TULANG, 2);
                            s.hunts_completed = s.hunts_completed.saturating_add(1);
                            s.target_den_id = -1;
                            s.current_action = ACT_IDLE;
                            s.decision_cooldown = 1.5;
                        }
                        broadcast_respect(ws, s_id, vid, 14.0);
                        ws.push_event(
                            SIM_EV_DEN_DESTROYED,
                            8,
                            s_id,
                            den.id,
                            vid,
                            0,
                            den.x,
                            den.y,
                        );
                    }
                } else {
                    ws.settlers[s_idx].target_den_id = -1;
                    ws.settlers[s_idx].current_action = ACT_IDLE;
                    ws.settlers[s_idx].decision_cooldown = 0.0;
                }
            } else {
                ws.settlers[s_idx].target_den_id = -1;
                ws.settlers[s_idx].current_action = ACT_IDLE;
                ws.settlers[s_idx].decision_cooldown = 0.0;
            }
        }

        ACT_HIJRAH => {
            // 100% Unscripted: TIADA unggun api / pondok percuma! Jika ada bahan di beg, bina secara sah; jika tiada, kumpul dulu.
            ws.settlers[s_idx].migration_target_x = -1.0;
            ws.settlers[s_idx].migration_target_y = -1.0;
            if economy::village_structure_count(ws, vid, STRUCT_UNGGUN_API) == 0 {
                let _ = economy::try_build_structure(ws, s_idx, STRUCT_UNGGUN_API);
            }
            if economy::village_house_count(ws, vid) == 0 {
                let _ = economy::try_build_structure(ws, s_idx, STRUCT_PONDOK_DAUN);
            }
            let s = &mut ws.settlers[s_idx];
            s.morale = (s.morale + 15.0).min(100.0);
            s.current_action = ACT_IDLE;
            s.decision_cooldown = 0.0;
        }

        ACT_BERPESTA => {
            ws.settlers[s_idx].morale = (ws.settlers[s_idx].morale + 3.2 * dt).min(100.0);
            ws.settlers[s_idx].anim_phase += dt * 9.0;
            let mut friend_id: Option<i32> = None;
            let settlers = &ws.settlers;
            ws.settler_grid.for_each_in_radius(sx, sy, 6.0, |oidx| {
                let o = &settlers[oidx];
                if o.is_alive && o.id != s_id && o.village_id == vid {
                    let dx = o.x - sx;
                    let dy = o.y - sy;
                    if dx * dx + dy * dy < 36.0 {
                        friend_id = Some(o.id);
                        return false;
                    }
                }
                true
            });
            if let Some(fid) = friend_id {
                ws.settlers[s_idx].adjust_affinity(fid, 1.2 * dt);
            }
            let fest_active = ws
                .villages
                .iter()
                .any(|v| v.id == vid && v.festival_timer > 0.0);
            if !fest_active {
                ws.settlers[s_idx].current_action = ACT_IDLE;
                ws.settlers[s_idx].decision_cooldown = 0.0;
            }
        }

        ACT_ZIARAH => {
            let s = &mut ws.settlers[s_idx];
            s.morale = (s.morale + 14.0).min(100.0);
            s.current_action = ACT_IDLE;
            s.decision_cooldown = 2.0;
        }

        ACT_KARAVAN => {
            crate::social::handle_caravan_arrival(ws, s_idx);
        }

        ACT_SERBU => {
            crate::social::handle_raid_arrival(ws, s_idx);
        }

        ACT_JAGA_ANAK => {
            let tid = ws.settlers[s_idx].target_settler_id;
            if let Some(&kidx) = ws.settler_id_to_idx.get(&tid) {
                if kidx < ws.settlers.len() && kidx != s_idx && ws.settlers[kidx].is_alive {
                    let dx = ws.settlers[kidx].x - sx;
                    let dy = ws.settlers[kidx].y - sy;
                    if dx * dx + dy * dy <= 10.24 {
                        let mut cared = false;
                        if ws.settlers[kidx].thirst >= 32.0 {
                            ws.settlers[kidx].thirst = (ws.settlers[kidx].thirst - 68.0).max(0.0);
                            cared = true;
                        }
                        if ws.settlers[kidx].hunger >= 32.0 {
                            let kid_age = ws.settlers[kidx].age_years;
                            let is_mother = ws.settlers[s_idx].gender == GENDER_PEREMPUAN;
                            if ws.settlers[s_idx].remove_item(ITEM_DAGING_SALAI, 1) {
                                ws.settlers[kidx].hunger = (ws.settlers[kidx].hunger - 68.0).max(0.0);
                                cared = true;
                            } else if ws.settlers[s_idx].remove_item(ITEM_BUAH, 1) {
                                ws.settlers[kidx].hunger = (ws.settlers[kidx].hunger - 52.0).max(0.0);
                                ws.settlers[kidx].thirst = (ws.settlers[kidx].thirst - 14.0).max(0.0);
                                cared = true;
                            } else if ws.settlers[s_idx].remove_item(ITEM_DAGING_MENTAH, 1) {
                                ws.settlers[kidx].hunger = (ws.settlers[kidx].hunger - 48.0).max(0.0);
                                cared = true;
                            } else if is_mother && kid_age < 3.0 {
                                ws.settlers[kidx].hunger = (ws.settlers[kidx].hunger - 55.0).max(0.0);
                                ws.settlers[s_idx].hunger = (ws.settlers[s_idx].hunger + 7.0).min(95.0);
                                cared = true;
                            }
                        }
                        if (ws.settlers[kidx].ailment != AILMENT_NONE || ws.settlers[kidx].health < 75.0)
                            && ws.settlers[s_idx].remove_item(ITEM_HERBA, 1)
                        {
                            ws.settlers[kidx].health = (ws.settlers[kidx].health + 42.0).min(100.0);
                            ws.settlers[kidx].ailment = AILMENT_NONE;
                            ws.settlers[kidx].ailment_severity = 0.0;
                            ws.settlers[s_idx].heals_given =
                                ws.settlers[s_idx].heals_given.saturating_add(1);
                            cared = true;
                        }
                        if ws.settlers[kidx].body_temp < 36.0 {
                            ws.settlers[kidx].body_temp = 48.0;
                            cared = true;
                        }
                        if cared {
                            ws.settlers[kidx].morale = (ws.settlers[kidx].morale + 10.0).min(100.0);
                            ws.settlers[kidx].adjust_affinity(s_id, 8.0);
                        }
                        ws.settlers[s_idx].current_action = ACT_IDLE;
                        ws.settlers[s_idx].decision_cooldown = 1.2;
                    } else {
                        ws.settlers[s_idx].target_x = ws.settlers[kidx].x;
                        ws.settlers[s_idx].target_y = ws.settlers[kidx].y;
                    }
                    return;
                }
            }
            ws.settlers[s_idx].current_action = ACT_IDLE;
            ws.settlers[s_idx].decision_cooldown = 0.0;
        }

        ACT_LINDUNG => {
            let wid = ws.settlers[s_idx].target_wildlife_id;
            if let Some(w_idx) = ws.wildlife.iter().position(|w| w.id == wid && w.health > 0.0) {
                let px = ws.wildlife[w_idx].x;
                let py = ws.wildlife[w_idx].y;
                let d2 = (px - sx) * (px - sx) + (py - sy) * (py - sy);
                if d2 <= 9.0 {
                    let (dmg, counter_chance) = {
                        let s = &ws.settlers[s_idx];
                        let w_dmg = if s.count_item(ITEM_SENJATA_BESI) > 0 {
                            105.0
                        } else if s.count_item(ITEM_ALAT_GANGSA) > 0 {
                            82.0
                        } else if s.count_item(ITEM_LEMBING) > 0 {
                            58.0
                        } else if s.count_item(ITEM_KAPAK_BATU) > 0 {
                            48.0
                        } else if s.count_item(ITEM_OBOR_API) > 0 {
                            46.0
                        } else if s.count_item(ITEM_PISAU_BATU) > 0 || s.count_item(ITEM_TUKUL_BATU) > 0 {
                            36.0
                        } else {
                            24.0
                        };
                        let brave = if s.has_trait(TRAIT_BERANI) { 12.0 } else { 0.0 };
                        let cc = if s.count_item(ITEM_LEMBING) > 0 || s.count_item(ITEM_OBOR_API) > 0 {
                            22
                        } else {
                            45
                        };
                        (w_dmg + brave, cc)
                    };

                    let max_c = (ws.config.grid_size as f32 - 5.0).max(5.0);
                    let pdx = px - sx;
                    let pdy = py - sy;
                    let pd = (pdx * pdx + pdy * pdy).sqrt().max(0.5);
                    ws.wildlife[w_idx].health -= dmg;
                    ws.wildlife[w_idx].target_x = (px + (pdx / pd) * 24.0).clamp(4.0, max_c);
                    ws.wildlife[w_idx].target_y = (py + (pdy / pd) * 24.0).clamp(4.0, max_c);
                    ws.wildlife[w_idx].ai_timer = 5.0;

                    if ws.rng.next_i32(100) < counter_chance {
                        ws.settlers[s_idx].health = (ws.settlers[s_idx].health - 9.0).max(10.0);
                    }

                    if ws.wildlife[w_idx].health <= 0.0 {
                        let pred = ws.wildlife.swap_remove(w_idx);
                        ws.rebuild_wildlife_grid();
                        {
                            let s = &mut ws.settlers[s_idx];
                            s.add_item(ITEM_DAGING_MENTAH, 2);
                            s.add_item(ITEM_KULIT, 2);
                            s.add_item(ITEM_TULANG, 2);
                            s.hunts_completed = s.hunts_completed.saturating_add(1);
                        }
                        broadcast_respect(ws, s_id, vid, 12.0);
                        ws.push_event(
                            SIM_EV_PREDATOR_SLAIN,
                            7,
                            s_id,
                            pred.id,
                            pred.kind as i32,
                            0,
                            sx,
                            sy,
                        );
                    } else {
                        broadcast_respect(ws, s_id, vid, 5.0);
                        ws.push_event(
                            SIM_EV_PREDATOR_REPELLED,
                            6,
                            s_id,
                            wid,
                            WILD_PEMANGSA_MALAM as i32,
                            0,
                            sx,
                            sy,
                        );
                    }
                    ws.settlers[s_idx].current_action = ACT_IDLE;
                    ws.settlers[s_idx].decision_cooldown = 1.2;
                } else {
                    ws.settlers[s_idx].target_x = px;
                    ws.settlers[s_idx].target_y = py;
                }
            } else {
                ws.settlers[s_idx].current_action = ACT_IDLE;
                ws.settlers[s_idx].decision_cooldown = 0.0;
            }
        }

        ACT_RAWAT_RAKAN => {
            let tid = ws.settlers[s_idx].target_settler_id;
            if let Some(&pidx) = ws.settler_id_to_idx.get(&tid) {
                if pidx < ws.settlers.len() && pidx != s_idx && ws.settlers[pidx].is_alive {
                    let dx = ws.settlers[pidx].x - sx;
                    let dy = ws.settlers[pidx].y - sy;
                    if dx * dx + dy * dy <= 9.0 {
                        if ws.settlers[s_idx].remove_item(ITEM_HERBA, 1) {
                            let cured = ws.settlers[pidx].ailment;
                            ws.settlers[pidx].health = (ws.settlers[pidx].health + 40.0).min(100.0);
                            ws.settlers[pidx].ailment = AILMENT_NONE;
                            ws.settlers[pidx].ailment_severity = 0.0;
                            if ws.settlers[pidx].age_years < 8.0 && ws.settlers[pidx].thirst > 45.0 {
                                ws.settlers[pidx].thirst = (ws.settlers[pidx].thirst - 45.0).max(0.0);
                            }
                            ws.settlers[pidx].adjust_respect(s_id, 14.0);
                            ws.settlers[pidx].adjust_affinity(s_id, 15.0);
                            ws.settlers[s_idx].heals_given =
                                ws.settlers[s_idx].heals_given.saturating_add(1);
                            broadcast_respect(ws, s_id, vid, 4.0);
                            ws.push_event(
                                SIM_EV_SETTLER_HEALED,
                                5,
                                s_id,
                                tid,
                                cured as i32,
                                0,
                                sx,
                                sy,
                            );
                        }
                        ws.settlers[s_idx].current_action = ACT_IDLE;
                        ws.settlers[s_idx].decision_cooldown = 0.0;
                    } else {
                        ws.settlers[s_idx].target_x = ws.settlers[pidx].x;
                        ws.settlers[s_idx].target_y = ws.settlers[pidx].y;
                    }
                    return;
                }
            }
            ws.settlers[s_idx].current_action = ACT_IDLE;
            ws.settlers[s_idx].decision_cooldown = 0.0;
        }

        ACT_TANAM_TUAI => {
            let fid = ws.settlers[s_idx].target_struct_id;
            if let Some(f_idx) = ws
                .structures
                .iter()
                .position(|st| st.id == fid && st.struct_type == STRUCT_PETAK_TANAMAN)
            {
                if ws.structures[f_idx].crop_progress >= 95.0 {
                    ws.structures[f_idx].crop_progress = 10.0;
                    let yield_qty = if ws.settlers[s_idx].count_item(ITEM_CANGKUL) > 0 {
                        4
                    } else {
                        2
                    };
                    ws.settlers[s_idx].add_item(ITEM_BUAH, yield_qty);
                    ws.settlers[s_idx].add_item(ITEM_BENIH, 1);
                    let fx = ws.structures[f_idx].x;
                    let fy = ws.structures[f_idx].y;
                    broadcast_respect(ws, s_id, vid, 3.0);
                    ws.push_event(
                        SIM_EV_CROP_HARVESTED,
                        4,
                        s_id,
                        fid,
                        yield_qty as i32,
                        0,
                        fx,
                        fy,
                    );
                } else {
                    ws.structures[f_idx].crop_progress =
                        (ws.structures[f_idx].crop_progress + 18.0).min(100.0);
                }
            }
            ws.settlers[s_idx].current_action = ACT_IDLE;
            ws.settlers[s_idx].decision_cooldown = 0.0;
        }

        ACT_CARI_AIR => {
            ws.settlers[s_idx].thirst = (ws.settlers[s_idx].thirst - 35.0 * dt).max(0.0);
            ws.settlers[s_idx].refill_flask();
            if !ws.settlers[s_idx].children_ids.is_empty() {
                let c_len = ws.settlers[s_idx].children_ids.len();
                for ci in 0..c_len {
                    let cid = ws.settlers[s_idx].children_ids[ci];
                    if let Some(&kidx) = ws.settler_id_to_idx.get(&cid) {
                        if kidx < ws.settlers.len()
                            && ws.settlers[kidx].is_alive
                            && ws.settlers[kidx].age_years < 8.0
                        {
                            let dx = ws.settlers[kidx].x - sx;
                            let dy = ws.settlers[kidx].y - sy;
                            if dx * dx + dy * dy <= 72.25 {
                                ws.settlers[kidx].thirst =
                                    (ws.settlers[kidx].thirst - 35.0 * dt).max(0.0);
                            }
                        }
                    }
                }
            }
            if ws.settlers[s_idx].thirst <= 10.0 {
                ws.settlers[s_idx].decision_cooldown = 0.0;
                ws.settlers[s_idx].current_action = ACT_IDLE;
            }
        }

        ACT_CARI_MAKAN => {
            let sid = ws.settlers[s_idx].target_struct_id;
            if sid > 0 {
                if let Some(r_idx) = ws.structures.iter().position(|st| st.id == sid) {
                    if ws.structures[r_idx].stored_food > 0 {
                        ws.structures[r_idx].stored_food -= 1;
                        let s = &mut ws.settlers[s_idx];
                        if s.hunger < 45.0 && !s.children_ids.is_empty() {
                            s.add_item(ITEM_DAGING_SALAI, 1);
                        } else {
                            s.hunger = (s.hunger - 50.0).max(0.0);
                        }
                        s.decision_cooldown = 0.0;
                        s.current_action = ACT_IDLE;
                        return;
                    }
                }
            }
            let nid = ws.settlers[s_idx].target_node_id;
            if let Some(n_idx) = ws.resources.iter().position(|r| r.id == nid && r.amount > 0) {
                ws.resources[n_idx].amount -= 1;
                if ws.resources[n_idx].amount <= 0
                    && ws.resources[n_idx].res_type == RES_SEMAK_BUAH
                {
                    ws.resources.swap_remove(n_idx);
                    ws.rebuild_resource_grid();
                }
                ws.settlers[s_idx].add_item(ITEM_BUAH, 1);
                if ws.settlers[s_idx].hunger > 45.0 {
                    ws.settlers[s_idx].remove_item(ITEM_BUAH, 1);
                    ws.settlers[s_idx].hunger = (ws.settlers[s_idx].hunger - 35.0).max(0.0);
                }
                if ws.settlers[s_idx].ailment == AILMENT_NONE && ws.rng.next_i32(1000) < 4 {
                    ws.settlers[s_idx].ailment = AILMENT_BISA_ULAR;
                    ws.settlers[s_idx].ailment_severity = 60.0;
                    ws.push_event(SIM_EV_SNAKE_BITE, 6, s_id, -1, 0, 0, sx, sy);
                }
            }
            ws.settlers[s_idx].decision_cooldown = 0.0;
            ws.settlers[s_idx].current_action = ACT_IDLE;
        }

        ACT_TEBANG_KAYU | ACT_KUTIP_SUMBER | ACT_RAWAT_DIRI => {
            if act == ACT_RAWAT_DIRI && ws.settlers[s_idx].target_struct_id > 0 {
                if ws.settlers[s_idx].ailment == AILMENT_NONE && ws.settlers[s_idx].health >= 90.0 {
                    ws.settlers[s_idx].decision_cooldown = 0.0;
                    ws.settlers[s_idx].current_action = ACT_IDLE;
                }
                return;
            }
            let nid = ws.settlers[s_idx].target_node_id;
            if let Some(n_idx) = ws.resources.iter().position(|r| r.id == nid && r.amount > 0) {
                let _ = economy::harvest_resource_node(ws, s_idx, n_idx);
            }
            if ws.settlers[s_idx].fail_counter >= 5 {
                ws.settlers[s_idx].fail_counter = 0;
            }
            ws.settlers[s_idx].decision_cooldown = 0.0;
            ws.settlers[s_idx].current_action = ACT_IDLE;
        }

        ACT_MEMBURU => {
            let wid = ws.settlers[s_idx].target_wildlife_id;
            if let Some(w_idx) = ws.wildlife.iter().position(|w| w.id == wid && w.health > 0.0) {
                let wx = ws.wildlife[w_idx].x;
                let wy = ws.wildlife[w_idx].y;
                let d2 = (wx - sx) * (wx - sx) + (wy - sy) * (wy - sy);
                if d2 < 4.84 {
                    let rate = {
                        let s = &ws.settlers[s_idx];
                        if s.count_item(ITEM_SENJATA_BESI) > 0 {
                            96
                        } else if s.count_item(ITEM_ALAT_GANGSA) > 0 {
                            90
                        } else if s.count_item(ITEM_LEMBING) > 0 {
                            75
                        } else {
                            35
                        }
                    };
                    if ws.rng.next_i32(100) < rate {
                        let prey = ws.wildlife.swap_remove(w_idx);
                        ws.rebuild_wildlife_grid();
                        {
                            let s = &mut ws.settlers[s_idx];
                            s.add_item(ITEM_DAGING_MENTAH, 2);
                            s.add_item(ITEM_KULIT, 1);
                            s.add_item(ITEM_TULANG, 1);
                            s.hunts_completed = s.hunts_completed.saturating_add(1);
                        }
                        broadcast_respect(ws, s_id, vid, 5.0);
                        ws.push_event(
                            SIM_EV_PREY_HUNTED,
                            5,
                            s_id,
                            prey.id,
                            prey.kind as i32,
                            0,
                            sx,
                            sy,
                        );
                    } else {
                        let is_boar = ws.wildlife[w_idx].kind == WILD_BABI_HUTAN;
                        let bleed = is_boar && ws.rng.next_i32(100) < 40;
                        let s = &mut ws.settlers[s_idx];
                        s.health = (s.health - 10.0).max(5.0);
                        if bleed {
                            s.ailment = AILMENT_LUKA_BERDARAH;
                            s.ailment_severity = 50.0;
                        }
                    }
                    ws.settlers[s_idx].decision_cooldown = 0.0;
                    ws.settlers[s_idx].current_action = ACT_IDLE;
                } else {
                    ws.settlers[s_idx].target_x = wx;
                    ws.settlers[s_idx].target_y = wy;
                }
            } else {
                ws.settlers[s_idx].decision_cooldown = 0.0;
                ws.settlers[s_idx].current_action = ACT_IDLE;
            }
        }

        ACT_BERSOSIAL | ACT_PANAS_BADAN | ACT_BARTER => {
            let sid = ws.settlers[s_idx].target_struct_id;
            let mut hub_type = STRUCT_UNGGUN_API;
            if sid > 0 {
                if let Some(f_idx) = ws.structures.iter().position(|st| st.id == sid) {
                    hub_type = ws.structures[f_idx].struct_type;
                    if hub_type == STRUCT_UNGGUN_API
                        && ws.structures[f_idx].fuel < 60.0
                        && ws.settlers[s_idx].remove_item(ITEM_RANTING, 1)
                    {
                        ws.structures[f_idx].fuel = (ws.structures[f_idx].fuel + 45.0).min(100.0);
                    }
                }
            }

            // Cari 1 rakan berdekatan O(1) melalui SpatialGrid untuk kongsi ilmu & maklumat penerokaan
            let mut neighbor_idx: Option<usize> = None;
            let settlers = &ws.settlers;
            ws.settler_grid.for_each_in_radius(sx, sy, 5.5, |oidx| {
                let o = &settlers[oidx];
                if o.is_alive && o.id != s_id {
                    let dx = o.x - sx;
                    let dy = o.y - sy;
                    if dx * dx + dy * dy < 30.25 {
                        neighbor_idx = Some(oidx);
                        return false;
                    }
                }
                true
            });

            if let Some(oidx) = neighbor_idx {
                let _ = crate::social::try_barter(ws, s_idx, oidx);
                let learn_chance = match hub_type {
                    STRUCT_MENARA_ILMU => 42,
                    STRUCT_BALAI_AGUNG | STRUCT_ISTANA_DIRAJA => 28,
                    _ => 12,
                };
                let other_crafts = ws.settlers[oidx].known_crafts_mask;
                let missing = other_crafts & !ws.settlers[s_idx].known_crafts_mask;
                if missing != 0 && ws.rng.next_i32(100) < learn_chance {
                    let learned_item = missing.trailing_zeros() as usize;
                    if learned_item < ITEM_COUNT {
                        let other_id = ws.settlers[oidx].id;
                        ws.settlers[s_idx].learn_craft(learned_item);
                        ws.settlers[s_idx].adjust_respect(other_id, 6.0);
                        ws.push_event(
                            SIM_EV_CRAFT_LEARNED,
                            3,
                            s_id,
                            other_id,
                            learned_item as i32,
                            0,
                            sx,
                            sy,
                        );
                    }
                }

                // Sebar maklumat Tapak Misteri & Sarang Pemangsa antara kampung secara organik!
                let other_vid = ws.settlers[oidx].village_id;
                if other_vid != vid {
                    let b1 = village_bit(vid);
                    let b2 = village_bit(other_vid);
                    for site in &mut ws.mystery_sites {
                        if (site.known_by_villages_mask & (b1 | b2)) != 0 {
                            site.known_by_villages_mask |= b1 | b2;
                        }
                    }
                    for den in &mut ws.predator_dens {
                        if (den.discovered_mask & (b1 | b2)) != 0 {
                            den.discovered_mask |= b1 | b2;
                        }
                    }
                }
            }

            // Simpan lebihan daging/buah sebenar ke stor (Jelapang / Rak Salai)
            let storage_mask: u32 = (1 << STRUCT_JELAPANG) | (1 << STRUCT_RAK_SALAI);
            if let Some(st_idx) = find_nearest_structure_by_mask(ws, sx, sy, storage_mask, 16.0, false, false, false) {
                let add_amt = if ws.structures[st_idx].struct_type == STRUCT_JELAPANG {
                    3
                } else {
                    2
                };
                if ws.settlers[s_idx].count_item(ITEM_DAGING_MENTAH) > 1
                    && ws.settlers[s_idx].remove_item(ITEM_DAGING_MENTAH, 1)
                {
                    ws.structures[st_idx].stored_food += add_amt;
                    broadcast_respect(ws, s_id, vid, 3.0);
                } else if ws.settlers[s_idx].count_item(ITEM_BUAH) > 3
                    && ws.settlers[s_idx].remove_item(ITEM_BUAH, 2)
                {
                    ws.structures[st_idx].stored_food += add_amt;
                }
            }

            ws.settlers[s_idx].morale = (ws.settlers[s_idx].morale + 1.5 * dt).min(100.0);
        }

        _ => {
            if ws.settlers[s_idx].decision_cooldown <= 0.0 {
                ws.settlers[s_idx].current_action = ACT_IDLE;
            }
        }
    }
}

fn process_deaths(ws: &mut WorldState) {
    let mut dead_settlers: Vec<SettlerState> = Vec::new();
    let mut i = 0usize;
    while i < ws.settlers.len() {
        if !ws.settlers[i].is_alive {
            dead_settlers.push(ws.settlers.swap_remove(i));
        } else {
            i += 1;
        }
    }
    if dead_settlers.is_empty() {
        return;
    }

    ws.rebuild_settler_index();
    ws.rebuild_settler_grid();

    for dead in &dead_settlers {
        crate::social::handle_inheritance(ws, dead);
        let dead_id = dead.id;
        let vid = dead.village_id;
        let cause_code = dead.cause_of_death_code;
        let dx = dead.x;
        let dy = dead.y;
        let was_chief = dead.is_chief;
        let spouse_id = dead.spouse_id;
        ws.total_deaths += 1;
        ws.recent_deaths_decade += 1;

        if was_chief {
            for m in &mut ws.settlers {
                if m.is_alive && m.village_id == vid {
                    m.morale = (m.morale - 20.0).max(10.0);
                }
            }
            for v in &mut ws.villages {
                if v.chief_id == dead_id {
                    v.chief_id = -1;
                }
            }
        }
        if spouse_id > 0 {
            if let Some(&sp_idx) = ws.settler_id_to_idx.get(&spouse_id) {
                if sp_idx < ws.settlers.len() && ws.settlers[sp_idx].is_alive {
                    ws.settlers[sp_idx].spouse_id = -1;
                    ws.settlers[sp_idx].morale = (ws.settlers[sp_idx].morale - 25.0).max(5.0);
                }
            }
        }

        let (tx, ty) = economy::find_nearest_dry_spot(ws, dx, dy, 12);
        let tomb_id = ws.allocate_id();
        ws.structures.push(StructureState {
            id: tomb_id,
            struct_type: STRUCT_BATU_NISAN,
            x: tx,
            y: ty,
            durability: 100.0,
            fuel: 0.0,
            stored_food: 0,
            crop_progress: 0.0,
            owner_id: dead_id,
            village_id: vid,
        });
        ws.push_event(
            SIM_EV_SETTLER_DIED,
            8,
            dead_id,
            tomb_id,
            cause_code as i32,
            vid,
            dx,
            dy,
        );
    }
    ws.prune_excess_gravestones();
    ws.rebuild_structure_grid();
}

/// AI & pergerakan haiwan liar + serangan pemangsa malam (O(1) SpatialGrid).
fn step_wildlife(ws: &mut WorldState, dt: f32) {
    let wc = ws.wildlife.len();
    if wc == 0 {
        return;
    }

    let night_now = ws.is_night();
    let max_c = (ws.config.grid_size as f32 - 3.0).max(3.0);
    let adult_age = ws.config.adult_age as f32;
    let mut moved_any = false;

    for i in 0..wc {
        ws.wildlife[i].ai_timer -= dt;
        let is_pred = ws.wildlife[i].kind == WILD_PEMANGSA_MALAM;
        let wx = ws.wildlife[i].x;
        let wy = ws.wildlife[i].y;

        if ws.wildlife[i].ai_timer <= 0.0 {
            ws.wildlife[i].ai_timer = 2.0 + ws.rng.next_f32() * 4.0;
            if is_pred && ws.wildlife[i].health < 55.0 {
                // Pemangsa cedera melarikan diri daripada manusia terdekat
                let mut threat_xy: Option<(f32, f32)> = None;
                let mut best_d2 = 900.0f32;
                let settlers = &ws.settlers;
                ws.settler_grid.for_each_in_radius(wx, wy, 30.0, |sidx| {
                    let s = &settlers[sidx];
                    if s.is_alive {
                        let d2 = (s.x - wx) * (s.x - wx) + (s.y - wy) * (s.y - wy);
                        if d2 < best_d2 {
                            best_d2 = d2;
                            threat_xy = Some((s.x, s.y));
                        }
                    }
                    true
                });
                if let Some((tx, ty)) = threat_xy {
                    let dx = wx - tx;
                    let dy = wy - ty;
                    let d = (dx * dx + dy * dy).sqrt().max(0.5);
                    ws.wildlife[i].target_x = (wx + (dx / d) * 20.0).clamp(4.0, max_c);
                    ws.wildlife[i].target_y = (wy + (dy / d) * 20.0).clamp(4.0, max_c);
                }
            } else if is_pred && night_now {
                // Pemangsa cari mangsa bersendirian jauh daripada unggun api & kubu
                let mut victim_xy: Option<(f32, f32)> = None;
                let settlers = &ws.settlers;
                let structures = &ws.structures;
                ws.settler_grid.for_each_in_radius(wx, wy, 20.0, |sidx| {
                    let s = &settlers[sidx];
                    if !s.is_alive {
                        return true;
                    }
                    let d2 = (s.x - wx) * (s.x - wx) + (s.y - wy) * (s.y - wy);
                    if d2 >= 400.0 {
                        return true;
                    }
                    let mut protected = false;
                    ws.structure_grid.for_each_in_radius(s.x, s.y, 22.0, |st_idx| {
                        let st = &structures[st_idx];
                        let sdx = st.x - s.x;
                        let sdy = st.y - s.y;
                        let sd2 = sdx * sdx + sdy * sdy;
                        match st.struct_type {
                            STRUCT_UNGGUN_API if st.fuel > 5.0 && sd2 <= 64.0 => {
                                protected = true;
                                return false;
                            }
                            STRUCT_PAGAR_KAYU if sd2 <= 100.0 => {
                                protected = true;
                                return false;
                            }
                            STRUCT_MENARA_KAWAL | STRUCT_KOTA_KUBU if sd2 <= 484.0 => {
                                protected = true;
                                return false;
                            }
                            _ => {}
                        }
                        true
                    });
                    if !protected {
                        victim_xy = Some((s.x, s.y));
                        return false;
                    }
                    true
                });
                if let Some((vx, vy)) = victim_xy {
                    ws.wildlife[i].target_x = vx;
                    ws.wildlife[i].target_y = vy;
                } else {
                    ws.wildlife[i].target_x = (wx + (ws.rng.next_f32() - 0.5) * 20.0).clamp(4.0, max_c);
                    ws.wildlife[i].target_y = (wy + (ws.rng.next_f32() - 0.5) * 20.0).clamp(4.0, max_c);
                }
            } else {
                // Haiwan buruan menjauhi manusia yang terlalu dekat
                let mut near_human: Option<(f32, f32)> = None;
                if !is_pred {
                    let settlers = &ws.settlers;
                    ws.settler_grid.for_each_in_radius(wx, wy, 7.0, |sidx| {
                        let s = &settlers[sidx];
                        if s.is_alive && (s.x - wx) * (s.x - wx) + (s.y - wy) * (s.y - wy) < 49.0 {
                            near_human = Some((s.x, s.y));
                            return false;
                        }
                        true
                    });
                }
                if let Some((hx, hy)) = near_human {
                    let dx = wx - hx;
                    let dy = wy - hy;
                    let d = (dx * dx + dy * dy).sqrt().max(0.5);
                    ws.wildlife[i].target_x = (wx + (dx / d) * 14.0).clamp(4.0, max_c);
                    ws.wildlife[i].target_y = (wy + (dy / d) * 14.0).clamp(4.0, max_c);
                } else {
                    ws.wildlife[i].target_x = (wx + (ws.rng.next_f32() - 0.5) * 16.0).clamp(4.0, max_c);
                    ws.wildlife[i].target_y = (wy + (ws.rng.next_f32() - 0.5) * 16.0).clamp(4.0, max_c);
                }
            }
        }

        // Pergerakan fizikal haiwan (pemangsa dihalang oleh Pagar, Menara Kawalan & Kota Kubu)
        let dx = ws.wildlife[i].target_x - wx;
        let dy = ws.wildlife[i].target_y - wy;
        let dist = (dx * dx + dy * dy).sqrt();
        if dist > 0.5 {
            let spd = if is_pred { 3.8 } else { 2.6 };
            let step = dist.min(spd * dt);
            let nx = (wx + (dx / dist) * step).clamp(2.0, max_c);
            let ny = (wy + (dy / dist) * step).clamp(2.0, max_c);
            if !ws.is_water(nx, ny) {
                let mut blocked = false;
                if is_pred {
                    let structures = &ws.structures;
                    ws.structure_grid.for_each_in_radius(nx, ny, 12.2, |st_idx| {
                        let st = &structures[st_idx];
                        let r2 = match st.struct_type {
                            STRUCT_PAGAR_KAYU => 10.24,
                            STRUCT_MENARA_KAWAL => 36.0,
                            STRUCT_KOTA_KUBU => 144.0,
                            _ => 0.0,
                        };
                        if r2 > 0.0 {
                            let sdx = st.x - nx;
                            let sdy = st.y - ny;
                            if sdx * sdx + sdy * sdy <= r2 {
                                blocked = true;
                                return false;
                            }
                        }
                        true
                    });
                }
                if !blocked {
                    ws.wildlife[i].x = nx;
                    ws.wildlife[i].y = ny;
                    moved_any = true;
                }
            }
        }
    }

    if moved_any {
        ws.rebuild_wildlife_grid();
    }

    // Serangan pemangsa malam pada jarak dekat
    if night_now {
        let mut attacked: Vec<(usize, f32, f32, i32)> = Vec::new();
        for w in &ws.wildlife {
            if w.kind != WILD_PEMANGSA_MALAM || w.health <= 0.0 {
                continue;
            }
            let mut hit_idx: Option<usize> = None;
            let settlers = &ws.settlers;
            ws.settler_grid.for_each_in_radius(w.x, w.y, 1.7, |sidx| {
                let s = &settlers[sidx];
                if s.is_alive && (s.x - w.x) * (s.x - w.x) + (s.y - w.y) * (s.y - w.y) < 2.56 {
                    hit_idx = Some(sidx);
                    return false;
                }
                true
            });
            if let Some(v_idx) = hit_idx {
                attacked.push((v_idx, ws.settlers[v_idx].x, ws.settlers[v_idx].y, ws.settlers[v_idx].village_id));
            }
        }

        for (v_idx, vx, vy, v_vid) in attacked {
            {
                let v = &mut ws.settlers[v_idx];
                v.health = (v.health - 15.0 * dt).max(0.0);
                if v.ailment == AILMENT_NONE {
                    v.ailment = AILMENT_LUKA_BERDARAH;
                    v.ailment_severity = 65.0;
                }
                v.cause_of_death_code = DEATH_PREDATOR;
            }
            // Sedarkan orang dewasa sekampung berdekatan untuk terus datang melindungi
            let mut wake_indices: Vec<usize> = Vec::new();
            let settlers = &ws.settlers;
            ws.settler_grid.for_each_in_radius(vx, vy, 18.0, |aidx| {
                let a = &settlers[aidx];
                if a.is_alive && aidx != v_idx && a.age_years >= adult_age && a.village_id == v_vid {
                    let dx = a.x - vx;
                    let dy = a.y - vy;
                    if dx * dx + dy * dy <= 324.0 {
                        wake_indices.push(aidx);
                    }
                }
                true
            });
            for aidx in wake_indices {
                ws.settlers[aidx].decision_cooldown = 0.0;
            }
        }
    }
}

fn step_predator_dens(ws: &mut WorldState, dt: f32) {
    if ws.predator_dens.is_empty() || ws.config.wildlife_preset == WILDLIFE_PRESET_JINAK {
        return;
    }
    let max_preds = match ws.config.wildlife_preset {
        WILDLIFE_PRESET_GANAS => 14usize,
        WILDLIFE_PRESET_SEIMBANG => 7usize,
        _ => 0usize,
    };
    let mut cur_preds = ws
        .wildlife
        .iter()
        .filter(|w| w.kind == WILD_PEMANGSA_MALAM && w.health > 0.0)
        .count();
    let mut spawned = false;

    for idx in 0..ws.predator_dens.len() {
        ws.predator_dens[idx].spawn_cooldown -= dt;
        if ws.predator_dens[idx].spawn_cooldown <= 0.0 {
            ws.predator_dens[idx].spawn_cooldown = 95.0 + ws.rng.next_f32() * 65.0;
            if cur_preds < max_preds {
                let dx = ws.predator_dens[idx].x;
                let dy = ws.predator_dens[idx].y;
                let wid = ws.allocate_id();
                ws.wildlife.push(WildlifeState {
                    id: wid,
                    kind: WILD_PEMANGSA_MALAM,
                    x: dx,
                    y: dy,
                    target_x: dx,
                    target_y: dy,
                    health: 100.0,
                    hunger: 20.0,
                    ai_timer: 1.0,
                });
                cur_preds += 1;
                spawned = true;
            }
        }
    }
    if spawned {
        ws.rebuild_wildlife_grid();
    }
}
