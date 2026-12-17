pub mod brain;
pub mod craft;
pub mod economy;
pub mod legacy_bridge;
pub mod social;
pub mod spatial;
pub mod types;
pub mod world;

pub use legacy_bridge::*;

use jni::objects::{JByteArray, JClass, JFloatArray, JIntArray};
use jni::sys::{jboolean, jdouble, jfloat, jint, jlong};
use jni::JNIEnv;
use std::sync::Mutex;

use crate::types::*;
use crate::world::WorldState;

pub static WORLD_STATE: Mutex<Option<WorldState>> = Mutex::new(None);

const SETTLER_INT_STRIDE: usize = 21;
const SETTLER_FLOAT_STRIDE: usize = 17;
const EVENT_INT_STRIDE: usize = 8;
const EVENT_FLOAT_STRIDE: usize = 2;

#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeEngineVersion(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jint {
    4
}

/// Inisialisasi penuh WorldState (Fasa R1) daripada konfigurasi, jam dunia, terrain, bioma & denai.
/// headerInts (min 15 elemen):
///   [0]=gridSize, [1]=maxSettlers, [2]=terrainPreset, [3]=weatherPreset, [4]=wildlifePreset,
///   [5]=daysPerYear, [6]=adultAge, [7]=currentYear, [8]=currentDay, [9]=currentSeason,
///   [10]=currentWeather, [11]=temperatureC, [12]=civStage, [13]=dynastyNumber, [14]=dynastyStartYear,
///   [15]=eventCooldownDays, [16]=nextEntityId
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeInitWorldState(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    header_ints_arr: JIntArray<'_>,
    seed: jlong,
    total_sim_seconds: jdouble,
    terrain_arr: JByteArray<'_>,
    biomes_arr: JByteArray<'_>,
    footpaths_arr: JByteArray<'_>,
) -> jboolean {
    let h_len = match env.get_array_length(&header_ints_arr) {
        Ok(l) if l >= 17 => l as usize,
        _ => return 0,
    };
    let mut h = vec![0i32; h_len];
    if env.get_int_array_region(&header_ints_arr, 0, &mut h).is_err() {
        return 0;
    }
    let grid_size = if h[0] > 0 { h[0] as usize } else { return 0 };
    let expected_tiles = grid_size * grid_size;

    let t_len = match env.get_array_length(&terrain_arr) {
        Ok(l) if (l as usize) >= expected_tiles => l as usize,
        _ => return 0,
    };
    let mut terrain = vec![0i8; t_len];
    if env.get_byte_array_region(&terrain_arr, 0, &mut terrain).is_err() {
        return 0;
    }

    let b_len = env.get_array_length(&biomes_arr).unwrap_or(0).max(0) as usize;
    let mut biomes = vec![0i8; b_len.max(expected_tiles)];
    if b_len > 0 && env.get_byte_array_region(&biomes_arr, 0, &mut biomes[..b_len]).is_err() {
        return 0;
    }

    let f_len = env.get_array_length(&footpaths_arr).unwrap_or(0).max(0) as usize;
    let mut footpaths = vec![0i8; f_len.max(expected_tiles)];
    if f_len > 0
        && env
            .get_byte_array_region(&footpaths_arr, 0, &mut footpaths[..f_len])
            .is_err()
    {
        return 0;
    }

    let cfg = SimConfig {
        seed: seed as u64,
        grid_size,
        max_settlers: h[1].max(16) as usize,
        terrain_preset: h[2].clamp(0, 10) as u8,
        weather_preset: h[3].clamp(0, 10) as u8,
        wildlife_preset: h[4].clamp(0, 10) as u8,
        days_per_year: h[5].max(1),
        adult_age: h[6].max(8),
    };

    let ws = WorldState::new(
        cfg,
        total_sim_seconds,
        h[7],
        h[8],
        h[9].clamp(0, 3) as u8,
        h[10].clamp(0, 4) as u8,
        h[11],
        h[12].clamp(0, 9) as u8,
        h[13],
        h[14],
        h[15],
        h[16],
        terrain,
        biomes,
        footpaths,
    );

    if let Ok(mut guard) = WORLD_STATE.lock() {
        *guard = Some(ws);
        1
    } else {
        0
    }
}

/// Segerak senarai penuh Settler padat ke WorldState Rust + bina semula SpatialGrid & indeks ID.
/// ints stride = 20:
///   [0]=id, [1]=gender, [2]=generation, [3]=iq, [4]=traitsMask, [5]=knownCraftsMask,
///   [6]=knownStructsMask, [7]=equippedTool, [8]=ailment, [9]=flags(bit0=isAlive,bit1=traitsLocked,bit2=isChief),
///   [10]=currentAction, [11]=villageId, [12]=spouseId, [13]=parent0, [14]=parent1,
///   [15]=targetNodeId, [16]=targetStructId, [17]=targetWildlifeId, [18]=targetSettlerId,
///   [19]=packedStats (hunts | (crafts<<10) | (heals<<20))
/// floats stride = 17:
///   [0]=ageYears, [1]=x, [2]=y, [3]=targetX, [4]=targetY, [5]=animPhase,
///   [6]=thirst, [7]=hunger, [8]=energy, [9]=bodyTemp, [10]=health, [11]=morale,
///   [12]=curiosity, [13]=ailmentSeverity, [14]=pregnancyTimer, [15]=childhoodScore, [16]=decisionCooldown
/// invInts stride = 29 (bilangan setiap ItemType 0..28)
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeSyncSettlers(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    count: jint,
    ints_arr: JIntArray<'_>,
    floats_arr: JFloatArray<'_>,
    inv_arr: JIntArray<'_>,
) -> jboolean {
    if count < 0 {
        return 0;
    }
    let n = count as usize;
    let mut ints = vec![0i32; n * SETTLER_INT_STRIDE];
    let mut floats = vec![0f32; n * SETTLER_FLOAT_STRIDE];
    let mut invs = vec![0i32; n * ITEM_COUNT];

    if n > 0 {
        if env.get_int_array_region(&ints_arr, 0, &mut ints).is_err()
            || env.get_float_array_region(&floats_arr, 0, &mut floats).is_err()
            || env.get_int_array_region(&inv_arr, 0, &mut invs).is_err()
        {
            return 0;
        }
    }

    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };

    ws.settlers.clear();
    ws.settlers.reserve(n);

    for i in 0..n {
        let io = i * SETTLER_INT_STRIDE;
        let fo = i * SETTLER_FLOAT_STRIDE;
        let vo = i * ITEM_COUNT;

        let mut inventory = [0u16; ITEM_COUNT];
        for k in 0..ITEM_COUNT {
            inventory[k] = invs[vo + k].clamp(0, u16::MAX as i32) as u16;
        }
        let flags = ints[io + 9];
        let packed_stats = ints[io + 19] as u32;

        let raw_clan = ints[io + 20];
        ws.settlers.push(SettlerState {
            id: ints[io],
            clan_id: if raw_clan != 0 { raw_clan } else { ints[io] },
            gender: ints[io + 1].clamp(0, 1) as u8,
            generation: ints[io + 2].clamp(1, u16::MAX as i32) as u16,
            age_years: floats[fo],
            iq: ints[io + 3].clamp(1, 100) as u8,
            traits_mask: ints[io + 4] as u32,
            known_crafts_mask: ints[io + 5] as u32,
            known_structs_mask: ints[io + 6] as u32,
            inventory,
            equipped_tool: ints[io + 7].clamp(-1, 127) as i8,
            x: floats[fo + 1],
            y: floats[fo + 2],
            target_x: floats[fo + 3],
            target_y: floats[fo + 4],
            anim_phase: floats[fo + 5],
            thirst: floats[fo + 6],
            hunger: floats[fo + 7],
            energy: floats[fo + 8],
            body_temp: floats[fo + 9],
            health: floats[fo + 10],
            morale: floats[fo + 11],
            curiosity: floats[fo + 12],
            ailment: ints[io + 8].clamp(0, 3) as u8,
            ailment_severity: floats[fo + 13],
            pregnancy_timer: floats[fo + 14],
            traits_locked: (flags & 2) != 0,
            childhood_upbringing_score: floats[fo + 15],
            is_chief: (flags & 4) != 0,
            migration_target_x: -1.0,
            migration_target_y: -1.0,
            caravan_target_village_id: -1,
            expedition_site_id: -1,
            target_den_id: -1,
            current_action: ints[io + 10].clamp(0, 25) as u8,
            decision_cooldown: floats[fo + 16],
            fail_counter: 0,
            target_node_id: ints[io + 15],
            target_struct_id: ints[io + 16],
            target_wildlife_id: ints[io + 17],
            target_settler_id: ints[io + 18],
            village_id: ints[io + 11],
            is_alive: (flags & 1) != 0,
            cause_of_death_code: DEATH_UNKNOWN,
            spouse_id: ints[io + 12],
            parent_ids: [ints[io + 13], ints[io + 14]],
            children_ids: Vec::new(),
            respect: Vec::new(),
            affinity: Vec::new(),
            hunts_completed: (packed_stats & 0x3FF) as u16,
            crafts_created: ((packed_stats >> 10) & 0x3FF) as u16,
            heals_given: ((packed_stats >> 20) & 0x3FF) as u16,
        });
    }

    ws.rebuild_settler_index();
    // Bina semula senarai children_ids secara automatik daripada parent_ids supaya naluri ibu bapa aktif penuh
    let pairs: Vec<(i32, i32)> = ws
        .settlers
        .iter()
        .flat_map(|c| {
            let cid = c.id;
            c.parent_ids.into_iter().filter(|&p| p > 0).map(move |p| (p, cid))
        })
        .collect();
    for (pid, cid) in pairs {
        if let Some(&pidx) = ws.settler_id_to_idx.get(&pid) {
            if pidx < ws.settlers.len() {
                ws.settlers[pidx].children_ids.push(cid);
            }
        }
    }
    ws.rebuild_settler_grid();
    1
}

/// Segerak entiti dunia (sumber, struktur, haiwan, kampung, kebakaran) ke WorldState Rust + bina SpatialGrid.
/// resInts stride 4: [id, resType, amount, maxAmount], resFloats stride 3: [x, y, regrowTimer]
/// stInts stride 5: [id, structType, storedFood, ownerId, villageId], stFloats stride 5: [x, y, durability, fuel, cropProgress]
/// wlInts stride 2: [id, kind], wlFloats stride 7: [x, y, targetX, targetY, health, hunger, aiTimer]
/// vilInts stride 4: [id, foundedYear, chiefId, kingdomId], vilFloats stride 3: [centerX, centerY, festivalTimer]
/// fireInts stride 1: [id], fireFloats stride 4: [x, y, intensity, lifeSec]
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeSyncWorldEntities(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    res_count: jint,
    res_ints_arr: JIntArray<'_>,
    res_floats_arr: JFloatArray<'_>,
    st_count: jint,
    st_ints_arr: JIntArray<'_>,
    st_floats_arr: JFloatArray<'_>,
    wl_count: jint,
    wl_ints_arr: JIntArray<'_>,
    wl_floats_arr: JFloatArray<'_>,
    vil_count: jint,
    vil_ints_arr: JIntArray<'_>,
    vil_floats_arr: JFloatArray<'_>,
    fire_count: jint,
    fire_ints_arr: JIntArray<'_>,
    fire_floats_arr: JFloatArray<'_>,
) -> jboolean {
    let rc = res_count.max(0) as usize;
    let sc = st_count.max(0) as usize;
    let wc = wl_count.max(0) as usize;
    let vc = vil_count.max(0) as usize;
    let fc = fire_count.max(0) as usize;

    let mut r_i = vec![0i32; rc * 4];
    let mut r_f = vec![0f32; rc * 3];
    if rc > 0
        && (env.get_int_array_region(&res_ints_arr, 0, &mut r_i).is_err()
            || env.get_float_array_region(&res_floats_arr, 0, &mut r_f).is_err())
    {
        return 0;
    }

    let mut s_i = vec![0i32; sc * 5];
    let mut s_f = vec![0f32; sc * 5];
    if sc > 0
        && (env.get_int_array_region(&st_ints_arr, 0, &mut s_i).is_err()
            || env.get_float_array_region(&st_floats_arr, 0, &mut s_f).is_err())
    {
        return 0;
    }

    let mut w_i = vec![0i32; wc * 2];
    let mut w_f = vec![0f32; wc * 7];
    if wc > 0
        && (env.get_int_array_region(&wl_ints_arr, 0, &mut w_i).is_err()
            || env.get_float_array_region(&wl_floats_arr, 0, &mut w_f).is_err())
    {
        return 0;
    }

    let mut v_i = vec![0i32; vc * 4];
    let mut v_f = vec![0f32; vc * 3];
    if vc > 0
        && (env.get_int_array_region(&vil_ints_arr, 0, &mut v_i).is_err()
            || env.get_float_array_region(&vil_floats_arr, 0, &mut v_f).is_err())
    {
        return 0;
    }

    let mut f_i = vec![0i32; fc];
    let mut f_f = vec![0f32; fc * 4];
    if fc > 0
        && (env.get_int_array_region(&fire_ints_arr, 0, &mut f_i).is_err()
            || env.get_float_array_region(&fire_floats_arr, 0, &mut f_f).is_err())
    {
        return 0;
    }

    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };

    ws.resources.clear();
    ws.resources.reserve(rc);
    for i in 0..rc {
        ws.resources.push(ResourceState {
            id: r_i[i * 4],
            res_type: r_i[i * 4 + 1].clamp(0, 9) as u8,
            amount: r_i[i * 4 + 2].clamp(0, i16::MAX as i32) as i16,
            max_amount: r_i[i * 4 + 3].clamp(1, i16::MAX as i32) as i16,
            x: r_f[i * 3],
            y: r_f[i * 3 + 1],
            regrow_timer: r_f[i * 3 + 2],
        });
    }

    ws.structures.clear();
    ws.structures.reserve(sc);
    for i in 0..sc {
        ws.structures.push(StructureState {
            id: s_i[i * 5],
            struct_type: s_i[i * 5 + 1].clamp(0, 24) as u8,
            stored_food: s_i[i * 5 + 2],
            owner_id: s_i[i * 5 + 3],
            village_id: s_i[i * 5 + 4],
            x: s_f[i * 5],
            y: s_f[i * 5 + 1],
            durability: s_f[i * 5 + 2],
            fuel: s_f[i * 5 + 3],
            crop_progress: s_f[i * 5 + 4],
        });
    }

    ws.wildlife.clear();
    ws.wildlife.reserve(wc);
    for i in 0..wc {
        ws.wildlife.push(WildlifeState {
            id: w_i[i * 2],
            kind: w_i[i * 2 + 1].clamp(0, 3) as u8,
            x: w_f[i * 7],
            y: w_f[i * 7 + 1],
            target_x: w_f[i * 7 + 2],
            target_y: w_f[i * 7 + 3],
            health: w_f[i * 7 + 4],
            hunger: w_f[i * 7 + 5],
            ai_timer: w_f[i * 7 + 6],
        });
    }

    ws.villages.clear();
    ws.villages.reserve(vc);
    for i in 0..vc {
        ws.villages.push(VillageState {
            id: v_i[i * 4],
            founded_year: v_i[i * 4 + 1],
            chief_id: v_i[i * 4 + 2],
            kingdom_id: v_i[i * 4 + 3],
            center_x: v_f[i * 3],
            center_y: v_f[i * 3 + 1],
            festival_timer: v_f[i * 3 + 2],
        });
    }

    ws.wildfires.clear();
    ws.wildfires.reserve(fc);
    for i in 0..fc {
        ws.wildfires.push(FireSpotState {
            id: f_i[i],
            x: f_f[i * 4],
            y: f_f[i * 4 + 1],
            intensity: f_f[i * 4 + 2],
            life_sec: f_f[i * 4 + 3],
        });
    }

    ws.rebuild_resource_grid();
    ws.rebuild_structure_grid();
    ws.rebuild_wildlife_grid();
    crate::economy::rebuild_bridge_connectivity(ws);
    1
}

/// Jalankan N langkah persekitaran Rust dalam 1 panggilan JNI (jam, musim, cuaca, kebakaran & peristiwa organik).
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeStepEnvironment(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    dt: jfloat,
    steps: jint,
) -> jboolean {
    if dt <= 0.0 || steps <= 0 {
        return 0;
    }
    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };
    for _ in 0..steps {
        ws.step_environment(dt);
    }
    1
}

/// Baca ringkasan keadaan WorldState dalam Rust untuk audit & pengesahan Fasa R1.
/// outInts (min 16):
///   [0]=currentYear, [1]=currentDay, [2]=currentSeason, [3]=currentWeather, [4]=temperatureC,
///   [5]=civStage, [6]=dynastyNumber, [7]=settlerCount, [8]=resourceCount, [9]=structureCount,
///   [10]=wildlifeCount, [11]=villageCount, [12]=wildfireCount, [13]=activeEventType(-1 tiada),
///   [14]=queuedEventsCount, [15]=gridCols
/// outFloats (min 4):
///   [0]=timeOfDay, [1]=activeEventRemainingSec, [2]=activeEventX, [3]=activeEventY
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeGetWorldSummary(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    out_ints_arr: JIntArray<'_>,
    out_floats_arr: JFloatArray<'_>,
) -> jboolean {
    let guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_ref() {
        Some(w) => w,
        None => return 0,
    };

    let (ev_type, ev_rem, ev_x, ev_y) = match &ws.active_event {
        Some(ev) => (ev.event_type as i32, ev.remaining_sec, ev.epicentre_x, ev.epicentre_y),
        None => (-1, 0.0, -1.0, -1.0),
    };

    let ints: [i32; 16] = [
        ws.current_year,
        ws.current_day,
        ws.current_season as i32,
        ws.current_weather as i32,
        ws.temperature_c,
        ws.civ_stage as i32,
        ws.dynasty_number,
        ws.settlers.len() as i32,
        ws.resources.len() as i32,
        ws.structures.len() as i32,
        ws.wildlife.len() as i32,
        ws.villages.len() as i32,
        ws.wildfires.len() as i32,
        ev_type,
        ws.events.len() as i32,
        ws.settler_grid.cols() as i32,
    ];
    let floats: [f32; 4] = [ws.time_of_day, ev_rem, ev_x, ev_y];

    if env.set_int_array_region(&out_ints_arr, 0, &ints).is_err()
        || env.set_float_array_region(&out_floats_arr, 0, &floats).is_err()
    {
        return 0;
    }
    1
}

/// Keluarkan rekod peristiwa bernombor daripada Rust ke Kotlin (sifar alokasi String semasa simulasi).
/// Setiap peristiwa: 8 int [year, day, code, importance, actorId, targetId, extra1, extra2] + 2 float [x, y].
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeDrainEvents(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    max_events: jint,
    out_ints_arr: JIntArray<'_>,
    out_floats_arr: JFloatArray<'_>,
) -> jint {
    if max_events <= 0 {
        return 0;
    }
    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return -1,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return -1,
    };

    let take = ws.events.len().min(max_events as usize);
    if take == 0 {
        return 0;
    }

    let mut ints = vec![0i32; take * EVENT_INT_STRIDE];
    let mut floats = vec![0f32; take * EVENT_FLOAT_STRIDE];
    for (i, ev) in ws.events.drain(..take).enumerate() {
        let io = i * EVENT_INT_STRIDE;
        let fo = i * EVENT_FLOAT_STRIDE;
        ints[io] = ev.year;
        ints[io + 1] = ev.day;
        ints[io + 2] = ev.code;
        ints[io + 3] = ev.importance;
        ints[io + 4] = ev.actor_id;
        ints[io + 5] = ev.target_id;
        ints[io + 6] = ev.extra1;
        ints[io + 7] = ev.extra2;
        floats[fo] = ev.x;
        floats[fo + 1] = ev.y;
    }

    if env.set_int_array_region(&out_ints_arr, 0, &ints).is_err()
        || env.set_float_array_region(&out_floats_arr, 0, &floats).is_err()
    {
        return -1;
    }
    take as jint
}


/// Jalankan N langkah ekonomi alam & struktur dalam Rust (Fasa R2 — sifar sihir bahan).
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeStepEconomy(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    dt: jfloat,
    steps: jint,
) -> jboolean {
    if dt <= 0.0 || steps <= 0 {
        return 0;
    }
    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };
    for _ in 0..steps {
        ws.step_economy(dt);
    }
    1
}

/// Semak sama ada settler pada indeks tertentu boleh mencipta alat berasaskan MaterialTag dalam Rust.
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeCanCraftByTags(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    settler_idx: jint,
    item_ordinal: jint,
    near_workshop: jboolean,
) -> jboolean {
    if settler_idx < 0 || item_ordinal < 0 {
        return 0;
    }
    let guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_ref() {
        Some(w) => w,
        None => return 0,
    };
    let s_idx = settler_idx as usize;
    if s_idx >= ws.settlers.len() || !ws.settlers[s_idx].is_alive {
        return 0;
    }
    let Some(law) = crate::craft::find_craft_law(item_ordinal as usize) else {
        return 0;
    };
    if crate::craft::can_craft_by_tags(&ws.settlers[s_idx], law, near_workshop != 0) {
        1
    } else {
        0
    }
}

/// Cuba cipta alat berasaskan MaterialTag dalam memori Rust (menolak bahan sebenar).
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeTryCraftItem(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    settler_idx: jint,
    item_ordinal: jint,
    near_workshop: jboolean,
) -> jboolean {
    if settler_idx < 0 || item_ordinal < 0 {
        return 0;
    }
    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };
    if crate::economy::try_craft_item(ws, settler_idx as usize, item_ordinal as usize, near_workshop != 0) {
        1
    } else {
        0
    }
}

/// Cuba bina atau naik taraf struktur secara organik dalam memori Rust (tanpa kunci minStage).
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeTryBuildStructure(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    settler_idx: jint,
    struct_ordinal: jint,
) -> jboolean {
    if settler_idx < 0 || struct_ordinal < 0 || struct_ordinal >= STRUCT_COUNT as jint {
        return 0;
    }
    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };
    if crate::economy::try_build_structure(ws, settler_idx as usize, struct_ordinal as u8) {
        1
    } else {
        0
    }
}

/// Bilangan jambatan lengkap merentas sungai yang dikira oleh teras Rust.
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeGetBridgeCrossingCount(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jint {
    let guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    match guard.as_ref() {
        Some(ws) => ws.completed_bridge_crossings.len() as jint,
        None => 0,
    }
}


/// Segerak Tapak Misteri, Sarang Pemangsa & Kerajaan ke WorldState Rust (Fasa R3 — lengkap dengan topeng kabus penglihatan).
/// siteInts stride 4: [id, siteType, discovered(0/1), discoveredYear], siteMasks stride 1: [knownByVillagesMask], siteFloats stride 2: [x, y]
/// denInts stride 2: [id, discoveredMask], denFloats stride 4: [x, y, hp, spawnCooldown]
/// kingInts stride 3: [id, capitalVillageId, foundedYear]
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeSyncSitesAndKingdoms(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    site_count: jint,
    site_ints_arr: JIntArray<'_>,
    site_masks_arr: JIntArray<'_>,
    site_floats_arr: JFloatArray<'_>,
    den_count: jint,
    den_ints_arr: JIntArray<'_>,
    den_floats_arr: JFloatArray<'_>,
    king_count: jint,
    king_ints_arr: JIntArray<'_>,
) -> jboolean {
    let sc = site_count.max(0) as usize;
    let dc = den_count.max(0) as usize;
    let kc = king_count.max(0) as usize;

    let mut si = vec![0i32; sc * 4];
    let mut sm = vec![0i32; sc];
    let mut sf = vec![0f32; sc * 2];
    if sc > 0
        && (env.get_int_array_region(&site_ints_arr, 0, &mut si).is_err()
            || env.get_int_array_region(&site_masks_arr, 0, &mut sm).is_err()
            || env.get_float_array_region(&site_floats_arr, 0, &mut sf).is_err())
    {
        return 0;
    }

    let mut di = vec![0i32; dc * 2];
    let mut df = vec![0f32; dc * 4];
    if dc > 0
        && (env.get_int_array_region(&den_ints_arr, 0, &mut di).is_err()
            || env.get_float_array_region(&den_floats_arr, 0, &mut df).is_err())
    {
        return 0;
    }

    let mut ki = vec![0i32; kc * 3];
    if kc > 0 && env.get_int_array_region(&king_ints_arr, 0, &mut ki).is_err() {
        return 0;
    }

    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };

    ws.mystery_sites.clear();
    ws.mystery_sites.reserve(sc);
    for i in 0..sc {
        let disc = si[i * 4 + 2] != 0;
        let mask = if disc {
            u32::MAX
        } else {
            sm[i] as u32
        };
        ws.mystery_sites.push(MysterySiteState {
            id: si[i * 4],
            site_type: si[i * 4 + 1].clamp(0, 3) as u8,
            x: sf[i * 2],
            y: sf[i * 2 + 1],
            discovered: disc,
            discovered_year: si[i * 4 + 3],
            known_by_villages_mask: mask,
        });
    }

    ws.predator_dens.clear();
    ws.predator_dens.reserve(dc);
    for i in 0..dc {
        ws.predator_dens.push(PredatorDenState {
            id: di[i * 2],
            x: df[i * 4],
            y: df[i * 4 + 1],
            hp: df[i * 4 + 2],
            spawn_cooldown: df[i * 4 + 3],
            discovered_mask: di[i * 2 + 1] as u32,
        });
    }

    ws.kingdoms.clear();
    ws.kingdoms.reserve(kc);
    for i in 0..kc {
        ws.kingdoms.push(KingdomState {
            id: ki[i * 3],
            capital_village_id: ki[i * 3 + 1],
            founded_year: ki[i * 3 + 2],
        });
    }

    1
}

/// Jalankan N langkah otak penduduk + 7 meter + aksi fizikal + hidupan liar dalam 1 panggilan JNI (Fasa R3).
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeStepBrain(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    dt: jfloat,
    steps: jint,
) -> jboolean {
    if dt <= 0.0 || steps <= 0 {
        return 0;
    }
    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };
    for _ in 0..steps {
        ws.step_brain(dt);
    }
    1
}

/// Baca statistik penerokaan & kelangsungan hidup daripada enjin otak Rust (Fasa R3).
/// outInts (min 6): [livingSettlers, totalDeaths, spottedSites, discoveredSites, spottedDens, activeDens]
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeGetBrainStats(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    out_ints_arr: JIntArray<'_>,
) -> jboolean {
    let guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_ref() {
        Some(w) => w,
        None => return 0,
    };

    let living = ws.settlers.iter().filter(|s| s.is_alive).count() as i32;
    let spotted_sites = ws
        .mystery_sites
        .iter()
        .filter(|s| s.known_by_villages_mask != 0)
        .count() as i32;
    let discovered_sites = ws.mystery_sites.iter().filter(|s| s.discovered).count() as i32;
    let spotted_dens = ws
        .predator_dens
        .iter()
        .filter(|d| d.discovered_mask != 0)
        .count() as i32;
    let active_dens = ws.predator_dens.len() as i32;

    let out = [
        living,
        ws.total_deaths,
        spotted_sites,
        discovered_sites,
        spotted_dens,
        active_dens,
    ];
    if env.set_int_array_region(&out_ints_arr, 0, &out).is_ok() {
        1
    } else {
        0
    }
}


/// Jalankan N langkah sosial, genetik, politik & CivStage dua hala dalam Rust (Fasa R4).
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeStepSocial(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    dt: jfloat,
    steps: jint,
) -> jboolean {
    if dt <= 0.0 || steps <= 0 {
        return 0;
    }
    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };
    for _ in 0..steps {
        ws.step_social(dt);
    }
    1
}

/// Jalankan N tick penuh 100% Pure Micro (persekitaran + ekonomi + otak/aksi + sosial/politik) dalam 1 panggilan JNI!
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeStepFullTick(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    dt: jfloat,
    steps: jint,
) -> jboolean {
    if dt <= 0.0 || steps <= 0 {
        return 0;
    }
    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };
    for _ in 0..steps {
        if ws.settlers.is_empty() {
            break;
        }
        ws.step_full_tick(dt);
    }
    1
}

/// Baca statistik sosial, politik & demografi terkini daripada Rust (Fasa R4).
/// outInts (min 10):
///   [0]=livingPop, [1]=totalBirths, [2]=totalDeaths, [3]=villageCount, [4]=kingdomCount,
///   [5]=civStage, [6]=dynastyNumber, [7]=activeFestivals, [8]=marriedCount, [9]=pregnantCount
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeGetSocialStats(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    out_ints_arr: JIntArray<'_>,
) -> jboolean {
    let guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_ref() {
        Some(w) => w,
        None => return 0,
    };

    let mut living = 0i32;
    let mut married = 0i32;
    let mut pregnant = 0i32;
    for s in &ws.settlers {
        if !s.is_alive {
            continue;
        }
        living += 1;
        if s.spouse_id > 0 {
            married += 1;
        }
        if s.pregnancy_timer >= 0.0 {
            pregnant += 1;
        }
    }
    let active_fests = ws
        .villages
        .iter()
        .filter(|v| v.festival_timer > 0.0)
        .count() as i32;

    let out = [
        living,
        ws.total_births,
        ws.total_deaths,
        ws.villages.len() as i32,
        ws.kingdoms.len() as i32,
        ws.civ_stage as i32,
        ws.dynasty_number,
        active_fests,
        married,
        pregnant,
    ];
    if env.set_int_array_region(&out_ints_arr, 0, &out).is_ok() {
        1
    } else {
        0
    }
}
