#![allow(dead_code)]

use std::collections::VecDeque;

use crate::craft;
use crate::types::*;
use crate::world::WorldState;

/// Kemaskini kitaran struktur fizikal (unggun api, kebun, semaian pokok matang, binaan runtuh — sifar sihir).
pub fn step_structures(ws: &mut WorldState, dt: f32) {
    if dt <= 0.0 || ws.structures.is_empty() {
        return;
    }

    let weather = ws.current_weather;
    let season = ws.current_season;
    let mut matured_trees: Vec<(f32, f32)> = Vec::new();
    let mut collapsed_events: Vec<(i32, u8, f32, f32)> = Vec::new();
    let mut struct_removed = false;
    let mut bridge_changed = false;

    let crop_rate = match season {
        SEASON_SUBUR => 1.8f32,
        SEASON_MONSUN => 1.4f32,
        SEASON_KEMARAU => 0.35f32,
        _ => 0.7f32,
    };
    let sapling_rate = match season {
        SEASON_MONSUN => 0.115f32,
        SEASON_SUBUR => 0.095f32,
        SEASON_DINGIN => 0.050f32,
        _ => 0.025f32,
    };

    let mut i = 0usize;
    while i < ws.structures.len() {
        let st_type = ws.structures[i].struct_type;
        let sx = ws.structures[i].x;
        let sy = ws.structures[i].y;
        let biome = ws.get_biome_at(sx, sy);

        let mut remove_now = false;
        {
            let st = &mut ws.structures[i];
            match st_type {
                STRUCT_UNGGUN_API => {
                    let rain_drain = if weather == WEATHER_HUJAN { 4.2 } else { 0.55 };
                    st.fuel = (st.fuel - rain_drain * dt).max(0.0);
                    if st.fuel <= 0.0 {
                        st.durability -= 2.0 * dt;
                    }
                }
                STRUCT_PONDOK_DAUN => {
                    let storm_drain = if weather == WEATHER_HUJAN { 0.55 } else { 0.08 };
                    st.durability -= storm_drain * dt;
                }
                STRUCT_PETAK_TANAMAN => {
                    let biome_boost = if biome == BIOME_LEMBAH_SUBUR { 1.4 } else { 1.0 };
                    st.crop_progress = (st.crop_progress + crop_rate * biome_boost * dt).min(100.0);
                }
                STRUCT_SEMAIAN_POKOK => {
                    st.crop_progress = (st.crop_progress + sapling_rate * dt).min(100.0);
                    if st.crop_progress >= 100.0 {
                        matured_trees.push((sx, sy));
                        remove_now = true;
                    }
                }
                _ => {}
            }

            if !remove_now && st.durability <= 0.0 && st_type != STRUCT_BATU_NISAN {
                collapsed_events.push((st.id, st_type, sx, sy));
                if st_type == STRUCT_JAMBATAN_KAYU {
                    bridge_changed = true;
                }
                remove_now = true;
            }
        }

        if remove_now {
            ws.structures.swap_remove(i);
            struct_removed = true;
        } else {
            i += 1;
        }
    }

    if !matured_trees.is_empty() {
        for (tx, ty) in matured_trees {
            let rid = ws.allocate_id();
            ws.resources.push(ResourceState {
                id: rid,
                res_type: RES_POKOK_BALAK,
                x: tx,
                y: ty,
                amount: 5,
                max_amount: 5,
                regrow_timer: 0.0,
            });
            ws.push_event(SIM_EV_SAPLING_MATURED, 4, rid, -1, 0, 0, tx, ty);
        }
        ws.rebuild_resource_grid();
    }

    for (sid, st_type, cx, cy) in collapsed_events {
        ws.push_event(
            SIM_EV_STRUCT_COLLAPSED,
            4,
            sid,
            -1,
            st_type as i32,
            0,
            cx,
            cy,
        );
    }

    if struct_removed {
        ws.rebuild_structure_grid();
    }
    if bridge_changed {
        rebuild_bridge_connectivity(ws);
    }
}

/// Kemaskini ekosistem sumber alam sebenar (tiada penjanaan barang percuma ke beg; hanya pemulihan organik di peta).
pub fn step_resources(ws: &mut WorldState, dt: f32) {
    if dt <= 0.0 {
        return;
    }

    let regrow_rate = if ws.current_season == SEASON_KEMARAU {
        0.011f32
    } else {
        0.038f32
    };
    let mut changed = false;
    let mut berry_count = 0usize;
    let mut sample_berry: Option<(f32, f32)> = None;

    let mut i = 0usize;
    while i < ws.resources.len() {
        let r_type = ws.resources[i].res_type;
        if r_type == RES_POKOK_BALAK || r_type == RES_SEMAK_BUAH {
            if ws.resources[i].amount <= 0 {
                ws.resources.swap_remove(i);
                changed = true;
                continue;
            }
            if r_type == RES_SEMAK_BUAH {
                berry_count += 1;
                if sample_berry.is_none() {
                    sample_berry = Some((ws.resources[i].x, ws.resources[i].y));
                }
            }
            i += 1;
            continue;
        }

        let node = &mut ws.resources[i];
        if node.amount < node.max_amount {
            node.regrow_timer += regrow_rate * dt;
            if node.regrow_timer >= 1.0 {
                let add = node.regrow_timer as i16;
                node.regrow_timer -= add as f32;
                node.amount = (node.amount + add).min(node.max_amount);
            }
        }
        i += 1;
    }

    // Pembiakan organik semak buah liar di musim subur/monsun (tunas bercambah di sekitar semak sedia ada)
    let berry_floor = (ws.config.grid_size / 6).clamp(16, 70);
    if (ws.current_season == SEASON_SUBUR || ws.current_season == SEASON_MONSUN)
        && berry_count < berry_floor
        && ws.rng.next_f32() < 0.004 * dt
    {
        let n = ws.config.grid_size as f32;
        let max_c = (n - 6.0).max(6.0);
        let (bx, by) = if let Some((sx, sy)) = sample_berry {
            let ang = ws.rng.next_f32() * 6.2831853;
            let dist = 6.0 + ws.rng.next_f32() * 12.0;
            (
                (sx + ang.cos() * dist).clamp(5.0, max_c),
                (sy + ang.sin() * dist).clamp(5.0, max_c),
            )
        } else {
            (
                5.0 + ws.rng.next_f32() * (max_c - 5.0).max(1.0),
                5.0 + ws.rng.next_f32() * (max_c - 5.0).max(1.0),
            )
        };
        if !ws.is_water(bx, by) {
            let rid = ws.allocate_id();
            ws.resources.push(ResourceState {
                id: rid,
                res_type: RES_SEMAK_BUAH,
                x: bx,
                y: by,
                amount: 4,
                max_amount: 4,
                regrow_timer: 0.0,
            });
            changed = true;
        }
    }

    if changed {
        ws.rebuild_resource_grid();
    }
}

/// Kira semula kesambungan Jambatan Kayu merentas sungai (BFS komponen bersambung Utara <-> Selatan).
pub fn rebuild_bridge_connectivity(ws: &mut WorldState) {
    ws.completed_bridge_ids.clear();
    ws.completed_bridge_crossings.clear();
    ws.has_any_jetty = false;

    let mut bridge_indices: Vec<usize> = Vec::new();
    for (idx, st) in ws.structures.iter().enumerate() {
        if st.struct_type == STRUCT_JAMBATAN_KAYU {
            bridge_indices.push(idx);
        } else if st.struct_type == STRUCT_JETI_KAYU {
            ws.has_any_jetty = true;
        }
    }
    if bridge_indices.is_empty() {
        return;
    }

    let n = ws.config.grid_size;
    let max_idx = n.saturating_sub(1) as i32;
    let max_coord = (n as f32 - 2.0).max(1.0);
    let b_len = bridge_indices.len();
    let mut visited = vec![false; b_len];
    let mut queue: VecDeque<usize> = VecDeque::new();
    let mut comp: Vec<usize> = Vec::new();

    for start_bi in 0..b_len {
        if visited[start_bi] {
            continue;
        }
        comp.clear();
        visited[start_bi] = true;
        queue.push_back(start_bi);

        while let Some(cur_bi) = queue.pop_front() {
            comp.push(cur_bi);
            let cur_st = &ws.structures[bridge_indices[cur_bi]];
            for other_bi in 0..b_len {
                if visited[other_bi] {
                    continue;
                }
                let o_st = &ws.structures[bridge_indices[other_bi]];
                let dx = o_st.x - cur_st.x;
                let dy = o_st.y - cur_st.y;
                if dx * dx + dy * dy <= 1.85 * 1.85 {
                    visited[other_bi] = true;
                    queue.push_back(other_bi);
                }
            }
        }

        let mut touches_north = false;
        let mut touches_south = false;
        let mut sum_x = 0.0f32;

        for &bi in &comp {
            let seg = &ws.structures[bridge_indices[bi]];
            sum_x += seg.x;
            let gx = (seg.x as i32).clamp(0, max_idx) as usize;
            if gx < ws.river_min_y.len() {
                let ny_probe = (seg.y - 1.6).clamp(1.0, max_coord);
                if seg.y <= (ws.river_min_y[gx] as f32) + 1.35
                    || (ws.is_dry_land(seg.x, ny_probe) && ws.get_river_side(seg.x, ny_probe) < 0)
                {
                    touches_north = true;
                }
                let sy_probe = (seg.y + 1.6).clamp(1.0, max_coord);
                if seg.y >= (ws.river_max_y[gx] as f32) - 0.85
                    || (ws.is_dry_land(seg.x, sy_probe) && ws.get_river_side(seg.x, sy_probe) > 0)
                {
                    touches_south = true;
                }
            }
        }

        if touches_north && touches_south && !comp.is_empty() {
            for &bi in &comp {
                ws.completed_bridge_ids.push(ws.structures[bridge_indices[bi]].id);
            }
            let avg_x = (sum_x / comp.len() as f32).clamp(4.0, (n as f32 - 5.0).max(4.0));
            let gx = (avg_x as i32).clamp(0, max_idx) as usize;
            if gx < ws.river_min_y.len() {
                let north_y = (ws.river_min_y[gx] as f32 - 1.4).clamp(3.0, (n as f32 - 4.0).max(3.0));
                let south_y = (ws.river_max_y[gx] as f32 + 2.0).clamp(3.0, (n as f32 - 4.0).max(3.0));
                ws.completed_bridge_crossings.push((avg_x, north_y, south_y));
            }
        }
    }
}

#[inline]
pub fn is_bridge_segment_completed(ws: &WorldState, struct_id: i32) -> bool {
    ws.completed_bridge_ids.contains(&struct_id)
}

pub fn is_on_completed_bridge(ws: &WorldState, x: f32, y: f32) -> bool {
    if ws.completed_bridge_ids.is_empty() {
        return false;
    }
    let mut found = false;
    let structures = &ws.structures;
    let completed = &ws.completed_bridge_ids;
    ws.structure_grid.for_each_in_radius(x, y, 2.3, |idx| {
        let st = &structures[idx];
        if st.struct_type == STRUCT_JAMBATAN_KAYU && completed.contains(&st.id) {
            let dx = st.x - x;
            let dy = st.y - y;
            if dx * dx + dy * dy <= 4.6225 {
                found = true;
                return false;
            }
        }
        true
    });
    found
}

#[inline]
pub fn can_reach(
    ws: &WorldState,
    from_x: f32,
    from_y: f32,
    to_x: f32,
    to_y: f32,
    has_boat: bool,
) -> bool {
    let s1 = ws.get_river_side(from_x, from_y);
    let s2 = ws.get_river_side(to_x, to_y);
    if s1 == 0 || s2 == 0 || s1 == s2 {
        return true;
    }
    !ws.completed_bridge_crossings.is_empty() || has_boat || ws.has_any_jetty
}

pub fn find_nearest_dry_spot(ws: &WorldState, x: f32, y: f32, max_radius: i32) -> (f32, f32) {
    let n = ws.config.grid_size as i32;
    if n < 8 {
        return (x, y);
    }
    let max_c = (n - 4) as f32;
    let cx = x.clamp(3.0, max_c);
    let cy = y.clamp(3.0, max_c);
    let preferred_side = ws.get_river_side(cx, cy);
    let n_u = ws.config.grid_size;

    let is_clean_dry = |tx: i32, ty: i32, require_margin: bool| -> bool {
        if tx < 3 || tx > n - 4 || ty < 3 || ty > n - 4 {
            return false;
        }
        let idx = (ty as usize) * n_u + (tx as usize);
        if idx >= ws.terrain.len() || ws.terrain[idx] == 1 {
            return false;
        }
        if !require_margin {
            return true;
        }
        ws.terrain[((ty - 1) as usize) * n_u + (tx as usize)] != 1
            && ws.terrain[((ty + 1) as usize) * n_u + (tx as usize)] != 1
            && ws.terrain[(ty as usize) * n_u + ((tx - 1) as usize)] != 1
            && ws.terrain[(ty as usize) * n_u + ((tx + 1) as usize)] != 1
    };

    let ix = cx as i32;
    let iy = cy as i32;
    if is_clean_dry(ix, iy, true) {
        return (cx, cy);
    }

    let mut best_x = cx;
    let mut best_y = cy;
    let mut best_d2 = f32::MAX;

    for require_margin in [true, false] {
        for r in 1..=max_radius {
            for dy in -r..=r {
                for dx in -r..=r {
                    if dx.abs() != r && dy.abs() != r {
                        continue;
                    }
                    let tx = ix + dx;
                    let ty = iy + dy;
                    if !is_clean_dry(tx, ty, require_margin) {
                        continue;
                    }
                    let side = ws.get_river_side(tx as f32, ty as f32);
                    if preferred_side != 0 && side != 0 && side != preferred_side && r < max_radius - 4
                    {
                        continue;
                    }
                    let d2 = (dx * dx + dy * dy) as f32;
                    if d2 < best_d2 {
                        best_d2 = d2;
                        best_x = (tx as f32 + 0.5).clamp(3.0, max_c);
                        best_y = (ty as f32 + 0.5).clamp(3.0, max_c);
                    }
                }
            }
            if best_d2 < f32::MAX {
                return (best_x, best_y);
            }
        }
    }
    (best_x, best_y)
}

pub fn village_population(ws: &WorldState, village_id: i32) -> usize {
    ws.settlers
        .iter()
        .filter(|s| s.is_alive && s.village_id == village_id)
        .count()
}

pub fn village_structure_count(ws: &WorldState, village_id: i32, struct_type: u8) -> usize {
    ws.structures
        .iter()
        .filter(|st| st.village_id == village_id && st.struct_type == struct_type)
        .count()
}

pub fn village_house_count(ws: &WorldState, village_id: i32) -> usize {
    ws.structures
        .iter()
        .filter(|st| {
            st.village_id == village_id
                && matches!(
                    st.struct_type,
                    STRUCT_PONDOK_DAUN | STRUCT_PONDOK_KEKAL | STRUCT_RUMAH_BATU | STRUCT_RUMAH_AGAM
                )
        })
        .count()
}

pub fn count_resources_near(ws: &WorldState, x: f32, y: f32, res_type: u8, radius: f32) -> usize {
    let r2 = radius * radius;
    let mut count = 0usize;
    let resources = &ws.resources;
    ws.resource_grid.for_each_in_radius(x, y, radius, |idx| {
        let r = &resources[idx];
        if r.amount > 0 && r.res_type == res_type {
            let dx = r.x - x;
            let dy = r.y - y;
            if dx * dx + dy * dy <= r2 {
                count += 1;
            }
        }
        true
    });
    count
}

pub fn find_upgradeable_house(
    ws: &WorldState,
    from_x: f32,
    from_y: f32,
    target_type: u8,
    max_dist: f32,
) -> Option<usize> {
    let (pref_from, alt_from): (u8, Option<u8>) = match target_type {
        STRUCT_PONDOK_KEKAL => (STRUCT_PONDOK_DAUN, None),
        STRUCT_RUMAH_BATU => (STRUCT_PONDOK_KEKAL, Some(STRUCT_PONDOK_DAUN)),
        STRUCT_RUMAH_AGAM => (STRUCT_RUMAH_BATU, Some(STRUCT_PONDOK_KEKAL)),
        _ => return None,
    };

    let max_d2 = max_dist * max_dist;
    let mut best_idx: Option<usize> = None;
    let mut best_score = f32::MAX;
    let structures = &ws.structures;

    ws.structure_grid
        .for_each_in_radius(from_x, from_y, max_dist, |idx| {
            let st = &structures[idx];
            let matches_tier = st.struct_type == pref_from || alt_from == Some(st.struct_type);
            if !matches_tier {
                return true;
            }
            let dx = st.x - from_x;
            let dy = st.y - from_y;
            let d2 = dx * dx + dy * dy;
            if d2 > max_d2 {
                return true;
            }
            if !can_reach(ws, from_x, from_y, st.x, st.y, false) {
                return true;
            }
            let tier_bias = if st.struct_type == pref_from { 0.0 } else { 18.0 };
            let score = tier_bias + d2.sqrt();
            if score < best_score {
                best_score = score;
                best_idx = Some(idx);
            }
            true
        });

    best_idx
}

/// Keperluan binaan berskala populasi & persekitaran (gantikan had keras kaku supaya kampung berkembang organik).
pub fn can_village_use_more_of(ws: &WorldState, village_id: i32, struct_type: u8) -> bool {
    let pop = village_population(ws, village_id).max(1);
    let existing = village_structure_count(ws, village_id, struct_type);
    let houses = village_house_count(ws, village_id);
    let desired_houses = (pop / 2 + 1).clamp(2, 32);

    let (vx, vy) = ws
        .villages
        .iter()
        .find(|v| v.id == village_id)
        .map(|v| (v.center_x, v.center_y))
        .unwrap_or((ws.config.grid_size as f32 * 0.5, ws.config.grid_size as f32 * 0.5));

    match struct_type {
        STRUCT_UNGGUN_API => existing < (pop / 16 + 1).clamp(1, 4),
        STRUCT_PONDOK_DAUN => houses < desired_houses.min(8),
        STRUCT_PONDOK_KEKAL | STRUCT_RUMAH_BATU | STRUCT_RUMAH_AGAM => {
            find_upgradeable_house(ws, vx, vy, struct_type, 36.0).is_some()
                || houses < desired_houses
        }
        STRUCT_PETAK_TANAMAN => existing < (pop / 5 + 1).clamp(2, 12),
        STRUCT_RAK_SALAI => existing < (pop / 12 + 1).clamp(1, 5),
        STRUCT_JELAPANG => existing < (pop / 24 + 1).clamp(1, 3),
        STRUCT_PERIGI => existing < (pop / 22 + 1).clamp(1, 3),
        STRUCT_BENGKEL_TUKANG
        | STRUCT_RELAU_GANGSA
        | STRUCT_RUMAH_UBAT
        | STRUCT_PASAR_BARTER => existing < (pop / 30 + 1).clamp(1, 2),
        STRUCT_MENARA_KAWAL | STRUCT_KOTA_KUBU => existing < (pop / 18 + 1).clamp(1, 4),
        STRUCT_BALAI_AGUNG | STRUCT_ISTANA_DIRAJA | STRUCT_MENARA_ILMU => existing < 1,
        STRUCT_JETI_KAYU => existing < 1 && find_nearest_jetty_spot(ws, village_id).is_some(),
        STRUCT_PONDOK_SINGGAH => existing < 1 && find_waystation_spot(ws, village_id).is_some(),
        STRUCT_MONUMEN_DINASTI => existing < ws.dynasty_number.clamp(1, 3) as usize,
        STRUCT_SEMAIAN_POKOK => {
            let local_trees = count_resources_near(ws, vx, vy, RES_POKOK_BALAK, 42.0);
            let sapling_need = if local_trees < 10 { 10 } else { 4 };
            existing < sapling_need
        }
        STRUCT_JAMBATAN_KAYU => find_next_bridge_segment_spot(ws, vx, vy, village_id).is_some(),
        STRUCT_PAGAR_KAYU => existing < (pop + 14).clamp(16, 48),
        _ => existing < 4,
    }
}

pub fn find_nearest_jetty_spot(ws: &WorldState, village_id: i32) -> Option<(f32, f32)> {
    let v = ws.villages.iter().find(|v| v.id == village_id)?;
    let n = ws.config.grid_size;
    if n < 16 {
        return None;
    }
    let v_side = ws.get_river_side(v.center_x, v.center_y);
    let cx = (v.center_x as i32).clamp(8, (n as i32) - 9);
    let mut best: Option<(f32, f32)> = None;
    let mut best_d2 = 42.0 * 42.0;

    let min_tx = (cx - 24).max(6);
    let max_tx = (cx + 24).min((n as i32) - 7);
    let mut tx = min_tx;
    while tx <= max_tx {
        let tx_u = tx as usize;
        let edge_y = if v_side < 0 {
            (ws.river_min_y[tx_u] - 1).clamp(3, (n as i32) - 4)
        } else {
            (ws.river_max_y[tx_u] + 1).clamp(3, (n as i32) - 4)
        };
        if ws.terrain[(edge_y as usize) * n + tx_u] != 1 {
            let fx = tx as f32 + 0.5;
            let fy = edge_y as f32 + 0.5;
            let mut blocked = false;
            let structures = &ws.structures;
            ws.structure_grid.for_each_in_radius(fx, fy, 3.6, |idx| {
                let st = &structures[idx];
                let dx = st.x - fx;
                let dy = st.y - fy;
                if dx * dx + dy * dy < 12.25 {
                    blocked = true;
                    return false;
                }
                true
            });
            if !blocked {
                let dx = fx - v.center_x;
                let dy = fy - v.center_y;
                let d2 = dx * dx + dy * dy;
                if d2 < best_d2 {
                    best_d2 = d2;
                    best = Some((fx, fy));
                }
            }
        }
        tx += 2;
    }
    best
}

pub fn find_waystation_spot(ws: &WorldState, village_id: i32) -> Option<(f32, f32)> {
    let v = ws.villages.iter().find(|v| v.id == village_id)?;
    let mut target_xy: Option<(f32, f32)> = None;

    let mut best_v_d2 = f32::MAX;
    for ov in &ws.villages {
        if ov.id == village_id {
            continue;
        }
        let dx = ov.center_x - v.center_x;
        let dy = ov.center_y - v.center_y;
        let d2 = dx * dx + dy * dy;
        if d2 >= 34.0 * 34.0 && d2 < best_v_d2 {
            best_v_d2 = d2;
            target_xy = Some(((v.center_x + ov.center_x) * 0.5, (v.center_y + ov.center_y) * 0.5));
        }
    }

    if target_xy.is_none() {
        // Hanya bina pondok singgah ke tapak misteri yang SUDAH ditemui (tiada GPS ghaib!)
        let mut best_s_d2 = f32::MAX;
        for ms in &ws.mystery_sites {
            if !ms.discovered {
                continue;
            }
            let dx = ms.x - v.center_x;
            let dy = ms.y - v.center_y;
            let d2 = dx * dx + dy * dy;
            if d2 >= 30.0 * 30.0 && d2 < best_s_d2 {
                best_s_d2 = d2;
                target_xy = Some(((v.center_x + ms.x) * 0.5, (v.center_y + ms.y) * 0.5));
            }
        }
    }

    let (tx, ty) = target_xy?;
    let (dx, dy) = find_nearest_dry_spot(ws, tx, ty, 14);
    for st in &ws.structures {
        if st.struct_type == STRUCT_PONDOK_SINGGAH {
            let sdx = st.x - dx;
            let sdy = st.y - dy;
            if sdx * sdx + sdy * sdy < 576.0 {
                return None;
            }
        }
    }
    for ov in &ws.villages {
        let vdx = ov.center_x - dx;
        let vdy = ov.center_y - dy;
        if vdx * vdx + vdy * vdy < 256.0 {
            return None;
        }
    }
    Some((dx, dy))
}

pub fn find_next_bridge_segment_spot(
    ws: &WorldState,
    from_x: f32,
    from_y: f32,
    village_id: i32,
) -> Option<((f32, f32), (f32, f32))> {
    let n = ws.config.grid_size as i32;
    if n < 26 {
        return None;
    }
    let side = ws.get_river_side(from_x, from_y);
    let eff_side = if side == 0 { 1 } else { side };
    let anchor_ref_x = ws
        .villages
        .iter()
        .find(|v| v.id == village_id)
        .or_else(|| ws.villages.first())
        .map(|v| v.center_x)
        .unwrap_or(from_x)
        .clamp(12.0, (n - 13) as f32);

    // 1. Jika ada jambatan separa siap, sambung & siapkan dahulu
    let mut best_inc_x: Option<f32> = None;
    let mut best_inc_dx = f32::MAX;
    for st in &ws.structures {
        if st.struct_type == STRUCT_JAMBATAN_KAYU && !is_bridge_segment_completed(ws, st.id) {
            let d = (st.x - anchor_ref_x).abs();
            if d < best_inc_dx {
                best_inc_dx = d;
                best_inc_x = Some(st.x);
            }
        }
    }

    if let Some(ax) = best_inc_x {
        let bx = (ax as i32).clamp(10, n - 11) as f32 + 0.5;
        let gx = (bx as i32).clamp(0, n - 1) as usize;
        let min_y = ws.river_min_y[gx] as f32;
        let max_y = ws.river_max_y[gx] as f32;
        let bank_y = if eff_side < 0 {
            (min_y - 1.3).clamp(3.0, (n - 4) as f32)
        } else {
            (max_y + 1.9).clamp(3.0, (n - 4) as f32)
        };

        let mut y_positions: Vec<f32> = Vec::with_capacity(22);
        let mut y = if eff_side < 0 { min_y + 0.5 } else { max_y + 0.5 };
        let step = if eff_side < 0 { 1.25 } else { -1.25 };
        let mut guards = 0;
        while guards < 20 && y >= min_y - 0.1 && y <= max_y + 0.9 {
            guards += 1;
            y_positions.push(y);
            y += step;
        }
        let far_end = if eff_side < 0 { max_y + 0.45 } else { min_y + 0.55 };
        if !y_positions.iter().any(|&yp| (yp - far_end).abs() < 0.7) {
            y_positions.push(far_end);
        }

        for py in y_positions {
            if ws.is_water(bx, py) {
                let occupied = ws.structures.iter().any(|st| {
                    st.struct_type == STRUCT_JAMBATAN_KAYU
                        && (st.x - bx).abs() < 1.5
                        && (st.y - py).abs() < 0.95
                });
                if !occupied {
                    return Some(((bx, py), (bx, bank_y)));
                }
            }
        }
        return None;
    }

    // 2. Jika belum ada projek separa siap, semak jika kawasan kampung ini memerlukan lintasan baharu
    let max_bridges = (ws.villages.len().max(1)).min((ws.config.grid_size / 80).clamp(2, 6));
    if ws.completed_bridge_crossings.len() >= max_bridges {
        return None;
    }
    if ws
        .completed_bridge_crossings
        .iter()
        .any(|&(cx, _, _)| (cx - anchor_ref_x).abs() <= 48.0)
    {
        return None;
    }

    let mut best_gx = (anchor_ref_x as i32).clamp(12, n - 13);
    let mut best_score = f32::MAX;
    let start_tx = (best_gx - 16).max(12);
    let end_tx = (best_gx + 16).min(n - 13);
    for tx in start_tx..=end_tx {
        if ws
            .completed_bridge_crossings
            .iter()
            .any(|&(cx, _, _)| (cx - tx as f32).abs() < 50.0)
        {
            continue;
        }
        let width = (ws.river_max_y[tx as usize] - ws.river_min_y[tx as usize] + 1) as f32;
        let score = width * 2.2 + (tx as f32 - anchor_ref_x).abs() * 0.35;
        if score < best_score {
            best_score = score;
            best_gx = tx;
        }
    }

    let bx = best_gx as f32 + 0.5;
    let min_y = ws.river_min_y[best_gx as usize] as f32;
    let max_y = ws.river_max_y[best_gx as usize] as f32;
    let first_y = if eff_side < 0 { min_y + 0.5 } else { max_y + 0.5 }.clamp(3.0, (n - 4) as f32);
    let bank_y = if eff_side < 0 {
        (min_y - 1.3).clamp(3.0, (n - 4) as f32)
    } else {
        (max_y + 1.9).clamp(3.0, (n - 4) as f32)
    };
    Some(((bx, first_y), (bx, bank_y)))
}

/// Penempatan binaan organik (TIADA acuan slot koordinat tetap — dinilai ikut rupa bumi, bioma, denai & jarak binaan).
pub fn find_organic_build_spot(
    ws: &mut WorldState,
    struct_type: u8,
    village_id: i32,
    builder_x: f32,
    builder_y: f32,
) -> (f32, f32) {
    if struct_type == STRUCT_JETI_KAYU {
        if let Some(spot) = find_nearest_jetty_spot(ws, village_id) {
            return spot;
        }
    }
    if struct_type == STRUCT_PONDOK_SINGGAH {
        if let Some(spot) = find_waystation_spot(ws, village_id) {
            return spot;
        }
    }

    let (cx, cy) = ws
        .villages
        .iter()
        .find(|v| v.id == village_id)
        .map(|v| (v.center_x, v.center_y))
        .unwrap_or((builder_x, builder_y));

    let village_side = ws.get_river_side(cx, cy);
    let n = ws.config.grid_size;
    let max_c = (n as f32 - 5.0).max(5.0);

    let (min_r, max_r, min_spacing): (f32, f32, f32) = match struct_type {
        STRUCT_SEMAIAN_POKOK => (14.5, 27.0, 2.3),
        STRUCT_PAGAR_KAYU => (11.5, 16.5, 1.75),
        STRUCT_PETAK_TANAMAN => (5.0, 17.0, 2.6),
        STRUCT_UNGGUN_API | STRUCT_BALAI_AGUNG | STRUCT_PASAR_BARTER | STRUCT_PERIGI => {
            (1.2, 8.5, 2.6)
        }
        STRUCT_MENARA_KAWAL | STRUCT_KOTA_KUBU => (9.5, 17.5, 3.0),
        _ => (2.8, 15.5, 2.55),
    };

    let mut best_spot: Option<(f32, f32)> = None;
    let mut best_score = f32::NEG_INFINITY;
    let min_sp2 = min_spacing * min_spacing;

    // 44 sampel calon organik sekitar pusat kampung & pembina
    for attempt in 0..44 {
        let ang = ws.rng.next_f32() * 6.2831853;
        let dist = min_r + ws.rng.next_f32() * (max_r - min_r);
        let (origin_x, origin_y) = if attempt < 34 { (cx, cy) } else { (builder_x, builder_y) };
        let px = (origin_x + ang.cos() * dist).clamp(4.0, max_c);
        let py = (origin_y + ang.sin() * dist).clamp(4.0, max_c);

        if ws.is_water(px, py) {
            continue;
        }
        let gx = (px as i32).clamp(1, (n as i32) - 2) as usize;
        let gy = (py as i32).clamp(1, (n as i32) - 2) as usize;
        let touches_water = ws.terrain[(gy - 1) * n + gx] == 1
            || ws.terrain[(gy + 1) * n + gx] == 1
            || ws.terrain[gy * n + (gx - 1)] == 1
            || ws.terrain[gy * n + (gx + 1)] == 1;
        if touches_water {
            continue;
        }
        let side = ws.get_river_side(px, py);
        if village_side != 0 && side != 0 && side != village_side {
            continue;
        }

        // Semak anti-tindih O(1) guna SpatialGrid struktur
        let mut overlaps = false;
        let mut near_houses = 0i32;
        let mut near_fire = false;
        let structures = &ws.structures;
        ws.structure_grid.for_each_in_radius(px, py, 6.5, |idx| {
            let st = &structures[idx];
            if st.struct_type == STRUCT_BATU_NISAN {
                return true;
            }
            let dx = st.x - px;
            let dy = st.y - py;
            let d2 = dx * dx + dy * dy;
            if d2 < min_sp2 {
                overlaps = true;
                return false;
            }
            if d2 <= 36.0 {
                if matches!(
                    st.struct_type,
                    STRUCT_PONDOK_DAUN
                        | STRUCT_PONDOK_KEKAL
                        | STRUCT_RUMAH_BATU
                        | STRUCT_RUMAH_AGAM
                ) {
                    near_houses += 1;
                } else if st.struct_type == STRUCT_UNGGUN_API {
                    near_fire = true;
                }
            }
            true
        });
        if overlaps {
            continue;
        }

        let mut score = 10.0f32;
        let path_wear = if gy * n + gx < ws.footpaths.len() {
            ws.footpaths[gy * n + gx] as f32
        } else {
            0.0
        };
        let biome = ws.get_biome_at(px, py);
        let river_dist = (py - ws.river_min_y[gx] as f32)
            .abs()
            .min((py - ws.river_max_y[gx] as f32).abs());

        match struct_type {
            STRUCT_PETAK_TANAMAN => {
                if biome == BIOME_LEMBAH_SUBUR {
                    score += 18.0;
                }
                if (3.0..=15.0).contains(&river_dist) {
                    score += 12.0;
                }
            }
            STRUCT_PONDOK_DAUN | STRUCT_PONDOK_KEKAL | STRUCT_RUMAH_BATU | STRUCT_RUMAH_AGAM => {
                if near_fire {
                    score += 10.0;
                }
                score += (near_houses.min(3) as f32) * 4.5;
                if path_wear > 2.0 && path_wear < 35.0 {
                    score += 8.0;
                }
            }
            STRUCT_SEMAIAN_POKOK => {
                score += (dist - 12.0).max(0.0) * 0.6;
                if near_houses == 0 {
                    score += 8.0;
                }
            }
            STRUCT_UNGGUN_API | STRUCT_PASAR_BARTER | STRUCT_BALAI_AGUNG => {
                score += path_wear * 0.35;
                score -= dist * 0.6;
            }
            _ => {
                if path_wear > 2.0 {
                    score += 4.0;
                }
            }
        }

        if score > best_score {
            best_score = score;
            best_spot = Some((px, py));
        }
    }

    best_spot.unwrap_or_else(|| find_nearest_dry_spot(ws, cx, cy, 18))
}

/// Cuba cipta alat menggunakan sistem MaterialTag fizikal (sifar sihir bahan).
pub fn try_craft_item(
    ws: &mut WorldState,
    settler_idx: usize,
    item_idx: usize,
    near_workshop: bool,
) -> bool {
    if settler_idx >= ws.settlers.len() || !ws.settlers[settler_idx].is_alive {
        return false;
    }
    let Some(law) = craft::find_craft_law(item_idx) else {
        return false;
    };
    if !craft::consume_for_craft_by_tags(&mut ws.settlers[settler_idx], law, near_workshop) {
        return false;
    }

    // Bonus bengkel: peluang kecil hasilkan 1 lebihan daripada sisa bahan sebenar
    if near_workshop && ws.rng.next_i32(100) < 35 {
        ws.settlers[settler_idx].add_item(law.output, 1);
    }

    let s_id = ws.settlers[settler_idx].id;
    let sx = ws.settlers[settler_idx].x;
    let sy = ws.settlers[settler_idx].y;
    ws.settlers[settler_idx].morale = (ws.settlers[settler_idx].morale + 10.0).min(100.0);

    let bit = if item_idx < 32 { 1u32 << item_idx } else { 0 };
    let is_first = bit != 0 && (ws.first_discoveries_crafts_mask & bit) == 0;
    if is_first {
        ws.first_discoveries_crafts_mask |= bit;
    }

    ws.push_event(
        SIM_EV_CRAFT_DISCOVERED,
        if is_first { 8 } else { 4 },
        s_id,
        -1,
        item_idx as i32,
        if is_first { 1 } else { 0 },
        sx,
        sy,
    );
    true
}

/// Cuba bina atau naik taraf struktur secara organik (TIADA kunci minStage & TIADA bahan percuma!).
pub fn try_build_structure(ws: &mut WorldState, settler_idx: usize, struct_type: u8) -> bool {
    if settler_idx >= ws.settlers.len() || !ws.settlers[settler_idx].is_alive {
        return false;
    }
    let Some(law) = craft::find_structure_law(struct_type) else {
        return false;
    };
    if !craft::can_build_organic(&ws.settlers[settler_idx], law) {
        return false;
    }

    let s_id = ws.settlers[settler_idx].id;
    let sx = ws.settlers[settler_idx].x;
    let sy = ws.settlers[settler_idx].y;
    let vid = ws.settlers[settler_idx].village_id;

    // 1. Projek Jambatan Kayu
    if struct_type == STRUCT_JAMBATAN_KAYU {
        let Some(((seg_x, seg_y), _)) = find_next_bridge_segment_spot(ws, sx, sy, vid) else {
            return false;
        };
        if !craft::consume_for_structure_organic(&mut ws.settlers[settler_idx], law) {
            return false;
        }
        let prev_complete = ws.completed_bridge_crossings.len();
        let st_id = ws.allocate_id();
        ws.structures.push(StructureState {
            id: st_id,
            struct_type,
            x: seg_x,
            y: seg_y,
            durability: 100.0,
            fuel: 100.0,
            stored_food: 0,
            crop_progress: 0.0,
            owner_id: s_id,
            village_id: vid,
        });
        ws.rebuild_structure_grid();
        rebuild_bridge_connectivity(ws);

        if ws.completed_bridge_crossings.len() > prev_complete {
            ws.push_event(SIM_EV_BRIDGE_COMPLETED, 9, s_id, st_id, vid, 0, seg_x, seg_y);
        } else {
            ws.push_event(
                SIM_EV_STRUCT_BUILT,
                5,
                s_id,
                st_id,
                struct_type as i32,
                0,
                seg_x,
                seg_y,
            );
        }
        return true;
    }

    // 2. Naik taraf rumah sedia ada jika sesuai
    if matches!(
        struct_type,
        STRUCT_PONDOK_KEKAL | STRUCT_RUMAH_BATU | STRUCT_RUMAH_AGAM
    ) {
        let (ref_x, ref_y) = ws
            .villages
            .iter()
            .find(|v| v.id == vid)
            .map(|v| (v.center_x, v.center_y))
            .unwrap_or((sx, sy));
        if let Some(upg_idx) = find_upgradeable_house(ws, ref_x, ref_y, struct_type, 34.0) {
            if !craft::consume_for_structure_organic(&mut ws.settlers[settler_idx], law) {
                return false;
            }
            let old_type = ws.structures[upg_idx].struct_type;
            let st_id = ws.structures[upg_idx].id;
            let ux = ws.structures[upg_idx].x;
            let uy = ws.structures[upg_idx].y;
            ws.structures[upg_idx].struct_type = struct_type;
            ws.structures[upg_idx].durability = 100.0;
            ws.structures[upg_idx].owner_id = s_id;
            ws.settlers[settler_idx].morale = (ws.settlers[settler_idx].morale + 10.0).min(100.0);

            let bit = if (struct_type as usize) < 32 {
                1u32 << struct_type
            } else {
                0
            };
            let is_first = bit != 0 && (ws.first_discoveries_structs_mask & bit) == 0;
            if is_first {
                ws.first_discoveries_structs_mask |= bit;
            }
            ws.push_event(
                SIM_EV_STRUCT_UPGRADED,
                if is_first { 9 } else { 6 },
                s_id,
                st_id,
                struct_type as i32,
                old_type as i32,
                ux,
                uy,
            );
            return true;
        }
    }

    // 3. Bina struktur baharu di tapak organik
    let (px, py) = find_organic_build_spot(ws, struct_type, vid, sx, sy);
    if !craft::consume_for_structure_organic(&mut ws.settlers[settler_idx], law) {
        return false;
    }

    let st_id = ws.allocate_id();
    ws.structures.push(StructureState {
        id: st_id,
        struct_type,
        x: px,
        y: py,
        durability: 100.0,
        fuel: 100.0,
        stored_food: 0,
        crop_progress: 0.0,
        owner_id: s_id,
        village_id: vid,
    });
    ws.rebuild_structure_grid();
    if struct_type == STRUCT_JETI_KAYU {
        ws.has_any_jetty = true;
    }

    let bit = if (struct_type as usize) < 32 {
        1u32 << struct_type
    } else {
        0
    };
    let is_first = bit != 0 && (ws.first_discoveries_structs_mask & bit) == 0;
    if is_first {
        ws.first_discoveries_structs_mask |= bit;
    }

    ws.push_event(
        SIM_EV_STRUCT_BUILT,
        if is_first { 9 } else { 5 },
        s_id,
        st_id,
        struct_type as i32,
        if is_first { 1 } else { 0 },
        px,
        py,
    );
    true
}

/// Kutip/tebang bahan terus daripada nod sumber fizikal sebenar di atas peta (tolak amount nod!).
pub fn harvest_resource_node(ws: &mut WorldState, settler_idx: usize, node_idx: usize) -> bool {
    if settler_idx >= ws.settlers.len() || node_idx >= ws.resources.len() {
        return false;
    }
    if !ws.settlers[settler_idx].is_alive || ws.resources[node_idx].amount <= 0 {
        return false;
    }

    let r_type = ws.resources[node_idx].res_type;
    let has_axe = ws.settlers[settler_idx].count_item(ITEM_SENJATA_BESI) > 0
        || ws.settlers[settler_idx].count_item(ITEM_ALAT_GANGSA) > 0
        || ws.settlers[settler_idx].count_item(ITEM_KAPAK_BATU) > 0;
    let success_chance = if r_type == RES_POKOK_BALAK && !has_axe {
        35
    } else {
        85
    };

    if ws.rng.next_i32(100) >= success_chance {
        ws.settlers[settler_idx].fail_counter =
            ws.settlers[settler_idx].fail_counter.saturating_add(1);
        return false;
    }

    ws.resources[node_idx].amount -= 1;
    let rx = ws.resources[node_idx].x;
    let ry = ws.resources[node_idx].y;
    let depleted = ws.resources[node_idx].amount <= 0
        && (r_type == RES_POKOK_BALAK || r_type == RES_SEMAK_BUAH);

    let gained_item = match r_type {
        RES_POKOK_BALAK => {
            ws.settlers[settler_idx].add_item(ITEM_DEDAUN, 1);
            let sapling_chance = if ws.settlers[settler_idx].iq >= 50 { 48 } else { 24 };
            if ws.settlers[settler_idx].count_item(ITEM_ANAK_POKOK) < 4
                && ws.rng.next_i32(100) < sapling_chance
            {
                ws.settlers[settler_idx].add_item(ITEM_ANAK_POKOK, 1);
            }
            ITEM_KAYU
        }
        RES_RANTING => ITEM_RANTING,
        RES_SEMAK_BUAH => ITEM_BUAH,
        RES_BATU_TAJAM => ITEM_BATU_TAJAM,
        RES_BATU_BULAT => ITEM_BATU_BULAT,
        RES_TANAH_LIAT => ITEM_TANAH_LIAT,
        RES_ROTAN => ITEM_ROTAN,
        RES_HERBA => ITEM_HERBA,
        RES_RUMPUT_KERING => ITEM_RUMPUT_KERING,
        RES_BIJIH_LOGAM => ITEM_BIJIH_LOGAM,
        _ => ITEM_RANTING,
    };

    ws.settlers[settler_idx].add_item(gained_item, 1);
    ws.settlers[settler_idx].fail_counter = 0;

    let s_id = ws.settlers[settler_idx].id;
    let r_id = ws.resources[node_idx].id;

    if depleted {
        ws.resources.swap_remove(node_idx);
        ws.rebuild_resource_grid();
    }

    ws.push_event(
        SIM_EV_RESOURCE_HARVESTED,
        2,
        s_id,
        r_id,
        gained_item as i32,
        r_type as i32,
        rx,
        ry,
    );
    true
}
