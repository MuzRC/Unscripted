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

const SETTLER_INT_STRIDE: usize = 26;
const SETTLER_FLOAT_STRIDE: usize = 19;
const EVENT_INT_STRIDE: usize = 8;
const EVENT_FLOAT_STRIDE: usize = 2;

#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeEngineVersion(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jint {
    7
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
            migration_target_x: floats[fo + 17],
            migration_target_y: floats[fo + 18],
            caravan_target_village_id: ints[io + 22],
            expedition_site_id: ints[io + 23],
            target_den_id: ints[io + 24],
            current_action: ints[io + 10].clamp(0, 25) as u8,
            decision_cooldown: floats[fo + 16],
            fail_counter: 0,
            target_node_id: ints[io + 15],
            target_struct_id: ints[io + 16],
            target_wildlife_id: ints[io + 17],
            target_settler_id: ints[io + 18],
            village_id: ints[io + 11],
            is_alive: (flags & 1) != 0,
            cause_of_death_code: ints[io + 21].clamp(0, 10) as u8,
            spouse_id: ints[io + 12],
            parent_ids: [ints[io + 13], ints[io + 14]],
            children_ids: Vec::new(),
            respect: Vec::new(),
            affinity: Vec::new(),
            hunts_completed: (packed_stats & 0x3FF) as u16,
            crafts_created: ((packed_stats >> 10) & 0x3FF) as u16,
            heals_given: ((packed_stats >> 20) & 0x3FF) as u16,
            flask_water: if inventory[ITEM_KENDI_AIR] > 0 {
                ints[io + 25].clamp(0, FLASK_MAX_WATER as i32) as u8
            } else {
                0
            },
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

    ws.prune_excess_gravestones();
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


// ============================================================================
// FASA R5: Penyelarasan Penuh Dua Hala (Sync Meta/Relations + Pull Full State)
// ============================================================================

/// Segerak metadata dunia tambahan ke Rust (kelahiran/kematian, bitmask penemuan, dinasti, activeEvent & mod headless).
/// metaInts (min 10):
///   [0]=totalBirths, [1]=totalDeaths, [2]=recentDeathsDecade, [3]=firstCraftsMask, [4]=firstStructsMask,
///   [5]=dynastyClanId, [6]=stageDeclineYears, [7]=lastEvaluatedYear, [8]=activeEventType(-1 tiada), [9]=headless(0/1)
/// metaFloats (min 4):
///   [0]=activeEventRemainingSec, [1]=activeEventMaxDurationSec, [2]=activeEventX, [3]=activeEventY
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeSyncWorldMeta(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    meta_ints_arr: JIntArray<'_>,
    meta_floats_arr: JFloatArray<'_>,
) -> jboolean {
    let i_len = env.get_array_length(&meta_ints_arr).unwrap_or(0) as usize;
    let f_len = env.get_array_length(&meta_floats_arr).unwrap_or(0) as usize;
    if i_len < 10 || f_len < 4 {
        return 0;
    }
    let mut mi = vec![0i32; i_len];
    let mut mf = vec![0f32; f_len];
    if env.get_int_array_region(&meta_ints_arr, 0, &mut mi).is_err()
        || env.get_float_array_region(&meta_floats_arr, 0, &mut mf).is_err()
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

    ws.total_births = mi[0].max(0);
    ws.total_deaths = mi[1].max(0);
    ws.recent_deaths_decade = mi[2].max(0);
    ws.first_discoveries_crafts_mask = mi[3] as u32;
    ws.first_discoveries_structs_mask = mi[4] as u32;
    ws.dynasty_clan_id = mi[5];
    ws.stage_decline_years = mi[6].max(0);
    ws.last_evaluated_year = mi[7].max(1);
    ws.headless_mode = mi[9] != 0;
    ws.active_event = if mi[8] >= 0 && mi[8] < EVENT_COUNT as i32 && mf[0] > 0.0 {
        Some(ActiveEventState {
            event_type: mi[8] as u8,
            remaining_sec: mf[0],
            max_duration_sec: mf[1].max(mf[0]),
            epicentre_x: mf[2],
            epicentre_y: mf[3],
        })
    } else {
        None
    };
    1
}

/// Hidup/matikan mod headless (abaikan peristiwa importance < 5 semasa offline catch-up).
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeSetHeadlessMode(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    enabled: jboolean,
) -> jboolean {
    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };
    ws.headless_mode = enabled != 0;
    1
}

/// Segerak hubungan respect (kind=0) & affinity (kind=1) daripada Kotlin ke Rust.
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeSyncRelations(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    count: jint,
    owner_ids_arr: JIntArray<'_>,
    target_ids_arr: JIntArray<'_>,
    values_arr: JFloatArray<'_>,
    kinds_arr: JByteArray<'_>,
) -> jboolean {
    let n = count.max(0) as usize;
    let mut guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_mut() {
        Some(w) => w,
        None => return 0,
    };
    for s in &mut ws.settlers {
        s.respect.clear();
        s.affinity.clear();
    }
    if n == 0 {
        return 1;
    }

    let mut owners = vec![0i32; n];
    let mut targets = vec![0i32; n];
    let mut vals = vec![0f32; n];
    let mut kinds = vec![0i8; n];
    if env.get_int_array_region(&owner_ids_arr, 0, &mut owners).is_err()
        || env.get_int_array_region(&target_ids_arr, 0, &mut targets).is_err()
        || env.get_float_array_region(&values_arr, 0, &mut vals).is_err()
        || env.get_byte_array_region(&kinds_arr, 0, &mut kinds).is_err()
    {
        return 0;
    }

    for i in 0..n {
        if let Some(&idx) = ws.settler_id_to_idx.get(&owners[i]) {
            if idx < ws.settlers.len() {
                let s = &mut ws.settlers[idx];
                if kinds[i] == 0 {
                    if s.respect.len() < 96 {
                        s.respect.push((targets[i], vals[i].clamp(0.0, 100.0)));
                    }
                } else if s.affinity.len() < 96 {
                    s.affinity.push((targets[i], vals[i].clamp(-100.0, 100.0)));
                }
            }
        }
    }
    1
}

/// Dapatkan saiz tepat semua penimbal sebelum menarik keadaan penuh daripada Rust.
/// outInts (min 12):
///   [0]=settlers, [1]=resources, [2]=structures, [3]=wildlife, [4]=villages, [5]=wildfires,
///   [6]=sites, [7]=dens, [8]=kingdoms, [9]=footpathNonZero, [10]=bridgeIds, [11]=relationEntries
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeGetPullCounts(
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

    let fp_nz = ws.footpath_non_zero_count;
    let rel_cnt: usize = ws
        .settlers
        .iter()
        .map(|s| s.respect.len() + s.affinity.len())
        .sum();
    let counts: [i32; 12] = [
        ws.settlers.len() as i32,
        ws.resources.len() as i32,
        ws.structures.len() as i32,
        ws.wildlife.len() as i32,
        ws.villages.len() as i32,
        ws.wildfires.len() as i32,
        ws.mystery_sites.len() as i32,
        ws.predator_dens.len() as i32,
        ws.kingdoms.len() as i32,
        fp_nz,
        ws.completed_bridge_ids.len() as i32,
        rel_cnt as i32,
    ];
    if env.set_int_array_region(&out_ints_arr, 0, &counts).is_ok() {
        1
    } else {
        0
    }
}

/// Tarik metadata jam dunia, cuaca, era, dinasti, penemuan & peristiwa aktif daripada Rust.
/// outInts (min 21), outDoubles (min 1), outFloats (min 5).
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativePullWorldMeta(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    out_ints_arr: JIntArray<'_>,
    out_doubles_arr: jni::objects::JDoubleArray<'_>,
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

    let (ev_type, ev_rem, ev_max, ev_x, ev_y) = match &ws.active_event {
        Some(ev) => (
            ev.event_type as i32,
            ev.remaining_sec,
            ev.max_duration_sec,
            ev.epicentre_x,
            ev.epicentre_y,
        ),
        None => (-1, 0.0, 0.0, -1.0, -1.0),
    };

    let ints: [i32; 21] = [
        ws.current_year,
        ws.current_day,
        ws.current_season as i32,
        ws.current_weather as i32,
        ws.temperature_c,
        ws.civ_stage as i32,
        ws.dynasty_number,
        ws.dynasty_clan_id,
        ws.dynasty_start_year,
        ws.event_cooldown_days,
        ws.next_entity_id,
        ws.total_births,
        ws.total_deaths,
        ws.recent_deaths_decade,
        ws.first_discoveries_crafts_mask as i32,
        ws.first_discoveries_structs_mask as i32,
        ws.stage_decline_years,
        ws.last_evaluated_year,
        ev_type,
        ws.events.len() as i32,
        if ws.headless_mode { 1 } else { 0 },
    ];
    let doubles: [f64; 1] = [ws.total_sim_seconds];
    let floats: [f32; 5] = [ws.time_of_day, ev_rem, ev_max, ev_x, ev_y];

    if env.set_int_array_region(&out_ints_arr, 0, &ints).is_err()
        || env.set_double_array_region(&out_doubles_arr, 0, &doubles).is_err()
        || env.set_float_array_region(&out_floats_arr, 0, &floats).is_err()
    {
        return 0;
    }
    1
}

/// Tarik semua SettlerState padat daripada Rust ke Kotlin.
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativePullSettlers(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    out_ints_arr: JIntArray<'_>,
    out_floats_arr: JFloatArray<'_>,
    out_inv_arr: JIntArray<'_>,
) -> jint {
    let guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return -1,
    };
    let ws = match guard.as_ref() {
        Some(w) => w,
        None => return -1,
    };

    let cap_i = (env.get_array_length(&out_ints_arr).unwrap_or(0).max(0) as usize) / SETTLER_INT_STRIDE;
    let cap_f = (env.get_array_length(&out_floats_arr).unwrap_or(0).max(0) as usize) / SETTLER_FLOAT_STRIDE;
    let cap_v = (env.get_array_length(&out_inv_arr).unwrap_or(0).max(0) as usize) / ITEM_COUNT;
    let take = ws.settlers.len().min(cap_i).min(cap_f).min(cap_v);
    if take == 0 {
        return 0;
    }

    let mut ints = vec![0i32; take * SETTLER_INT_STRIDE];
    let mut floats = vec![0f32; take * SETTLER_FLOAT_STRIDE];
    let mut invs = vec![0i32; take * ITEM_COUNT];

    for i in 0..take {
        let s = &ws.settlers[i];
        let io = i * SETTLER_INT_STRIDE;
        let fo = i * SETTLER_FLOAT_STRIDE;
        let vo = i * ITEM_COUNT;

        let mut flags = 0i32;
        if s.is_alive {
            flags |= 1;
        }
        if s.traits_locked {
            flags |= 2;
        }
        if s.is_chief {
            flags |= 4;
        }
        let packed_stats = (s.hunts_completed.min(1023) as i32)
            | ((s.crafts_created.min(1023) as i32) << 10)
            | ((s.heals_given.min(1023) as i32) << 20);

        ints[io] = s.id;
        ints[io + 1] = s.gender as i32;
        ints[io + 2] = s.generation as i32;
        ints[io + 3] = s.iq as i32;
        ints[io + 4] = s.traits_mask as i32;
        ints[io + 5] = s.known_crafts_mask as i32;
        ints[io + 6] = s.known_structs_mask as i32;
        ints[io + 7] = s.equipped_tool as i32;
        ints[io + 8] = s.ailment as i32;
        ints[io + 9] = flags;
        ints[io + 10] = s.current_action as i32;
        ints[io + 11] = s.village_id;
        ints[io + 12] = s.spouse_id;
        ints[io + 13] = s.parent_ids[0];
        ints[io + 14] = s.parent_ids[1];
        ints[io + 15] = s.target_node_id;
        ints[io + 16] = s.target_struct_id;
        ints[io + 17] = s.target_wildlife_id;
        ints[io + 18] = s.target_settler_id;
        ints[io + 19] = packed_stats;
        ints[io + 20] = s.clan_id;
        ints[io + 21] = s.cause_of_death_code as i32;
        ints[io + 22] = s.caravan_target_village_id;
        ints[io + 23] = s.expedition_site_id;
        ints[io + 24] = s.target_den_id;
        ints[io + 25] = s.flask_water as i32;

        floats[fo] = s.age_years;
        floats[fo + 1] = s.x;
        floats[fo + 2] = s.y;
        floats[fo + 3] = s.target_x;
        floats[fo + 4] = s.target_y;
        floats[fo + 5] = s.anim_phase;
        floats[fo + 6] = s.thirst;
        floats[fo + 7] = s.hunger;
        floats[fo + 8] = s.energy;
        floats[fo + 9] = s.body_temp;
        floats[fo + 10] = s.health;
        floats[fo + 11] = s.morale;
        floats[fo + 12] = s.curiosity;
        floats[fo + 13] = s.ailment_severity;
        floats[fo + 14] = s.pregnancy_timer;
        floats[fo + 15] = s.childhood_upbringing_score;
        floats[fo + 16] = s.decision_cooldown;
        floats[fo + 17] = s.migration_target_x;
        floats[fo + 18] = s.migration_target_y;

        for k in 0..ITEM_COUNT {
            invs[vo + k] = s.inventory[k] as i32;
        }
    }

    if env.set_int_array_region(&out_ints_arr, 0, &ints).is_err()
        || env.set_float_array_region(&out_floats_arr, 0, &floats).is_err()
        || env.set_int_array_region(&out_inv_arr, 0, &invs).is_err()
    {
        return -1;
    }
    take as jint
}

/// Tarik semua hubungan respect (kind=0) & affinity (kind=1) daripada Rust ke Kotlin.
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativePullRelations(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    out_owners_arr: JIntArray<'_>,
    out_targets_arr: JIntArray<'_>,
    out_values_arr: JFloatArray<'_>,
    out_kinds_arr: JByteArray<'_>,
) -> jint {
    let guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return -1,
    };
    let ws = match guard.as_ref() {
        Some(w) => w,
        None => return -1,
    };

    let cap = env
        .get_array_length(&out_owners_arr)
        .unwrap_or(0)
        .max(0) as usize;
    if cap == 0 {
        return 0;
    }

    let mut owners = Vec::with_capacity(cap.min(2048));
    let mut targets = Vec::with_capacity(cap.min(2048));
    let mut values = Vec::with_capacity(cap.min(2048));
    let mut kinds = Vec::with_capacity(cap.min(2048));

    'done: for s in &ws.settlers {
        if !s.is_alive {
            continue;
        }
        for &(tid, val) in &s.respect {
            if owners.len() >= cap {
                break 'done;
            }
            owners.push(s.id);
            targets.push(tid);
            values.push(val);
            kinds.push(0i8);
        }
        for &(tid, val) in &s.affinity {
            if owners.len() >= cap {
                break 'done;
            }
            owners.push(s.id);
            targets.push(tid);
            values.push(val);
            kinds.push(1i8);
        }
    }

    let written = owners.len();
    if written > 0
        && (env.set_int_array_region(&out_owners_arr, 0, &owners).is_err()
            || env.set_int_array_region(&out_targets_arr, 0, &targets).is_err()
            || env.set_float_array_region(&out_values_arr, 0, &values).is_err()
            || env.set_byte_array_region(&out_kinds_arr, 0, &kinds).is_err())
    {
        return -1;
    }
    written as jint
}

/// Tarik semua entiti dunia (sumber, struktur, haiwan, kampung, kebakaran, tapak misteri, sarang & kerajaan).
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativePullWorldEntities(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    res_ints_arr: JIntArray<'_>,
    res_floats_arr: JFloatArray<'_>,
    st_ints_arr: JIntArray<'_>,
    st_floats_arr: JFloatArray<'_>,
    wl_ints_arr: JIntArray<'_>,
    wl_floats_arr: JFloatArray<'_>,
    vil_ints_arr: JIntArray<'_>,
    vil_floats_arr: JFloatArray<'_>,
    fire_ints_arr: JIntArray<'_>,
    fire_floats_arr: JFloatArray<'_>,
    site_ints_arr: JIntArray<'_>,
    site_masks_arr: JIntArray<'_>,
    site_floats_arr: JFloatArray<'_>,
    den_ints_arr: JIntArray<'_>,
    den_floats_arr: JFloatArray<'_>,
    king_ints_arr: JIntArray<'_>,
) -> jboolean {
    let guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_ref() {
        Some(w) => w,
        None => return 0,
    };

    let rc = ws.resources.len();
    if rc > 0 {
        let mut r_i = vec![0i32; rc * 4];
        let mut r_f = vec![0f32; rc * 3];
        for (i, r) in ws.resources.iter().enumerate() {
            r_i[i * 4] = r.id;
            r_i[i * 4 + 1] = r.res_type as i32;
            r_i[i * 4 + 2] = r.amount as i32;
            r_i[i * 4 + 3] = r.max_amount as i32;
            r_f[i * 3] = r.x;
            r_f[i * 3 + 1] = r.y;
            r_f[i * 3 + 2] = r.regrow_timer;
        }
        if env.set_int_array_region(&res_ints_arr, 0, &r_i).is_err()
            || env.set_float_array_region(&res_floats_arr, 0, &r_f).is_err()
        {
            return 0;
        }
    }

    let sc = ws.structures.len();
    if sc > 0 {
        let mut s_i = vec![0i32; sc * 5];
        let mut s_f = vec![0f32; sc * 5];
        for (i, st) in ws.structures.iter().enumerate() {
            s_i[i * 5] = st.id;
            s_i[i * 5 + 1] = st.struct_type as i32;
            s_i[i * 5 + 2] = st.stored_food;
            s_i[i * 5 + 3] = st.owner_id;
            s_i[i * 5 + 4] = st.village_id;
            s_f[i * 5] = st.x;
            s_f[i * 5 + 1] = st.y;
            s_f[i * 5 + 2] = st.durability;
            s_f[i * 5 + 3] = st.fuel;
            s_f[i * 5 + 4] = st.crop_progress;
        }
        if env.set_int_array_region(&st_ints_arr, 0, &s_i).is_err()
            || env.set_float_array_region(&st_floats_arr, 0, &s_f).is_err()
        {
            return 0;
        }
    }

    let wc = ws.wildlife.len();
    if wc > 0 {
        let mut w_i = vec![0i32; wc * 2];
        let mut w_f = vec![0f32; wc * 7];
        for (i, w) in ws.wildlife.iter().enumerate() {
            w_i[i * 2] = w.id;
            w_i[i * 2 + 1] = w.kind as i32;
            w_f[i * 7] = w.x;
            w_f[i * 7 + 1] = w.y;
            w_f[i * 7 + 2] = w.target_x;
            w_f[i * 7 + 3] = w.target_y;
            w_f[i * 7 + 4] = w.health;
            w_f[i * 7 + 5] = w.hunger;
            w_f[i * 7 + 6] = w.ai_timer;
        }
        if env.set_int_array_region(&wl_ints_arr, 0, &w_i).is_err()
            || env.set_float_array_region(&wl_floats_arr, 0, &w_f).is_err()
        {
            return 0;
        }
    }

    let vc = ws.villages.len();
    if vc > 0 {
        let mut v_i = vec![0i32; vc * 4];
        let mut v_f = vec![0f32; vc * 3];
        for (i, v) in ws.villages.iter().enumerate() {
            v_i[i * 4] = v.id;
            v_i[i * 4 + 1] = v.founded_year;
            v_i[i * 4 + 2] = v.chief_id;
            v_i[i * 4 + 3] = v.kingdom_id;
            v_f[i * 3] = v.center_x;
            v_f[i * 3 + 1] = v.center_y;
            v_f[i * 3 + 2] = v.festival_timer;
        }
        if env.set_int_array_region(&vil_ints_arr, 0, &v_i).is_err()
            || env.set_float_array_region(&vil_floats_arr, 0, &v_f).is_err()
        {
            return 0;
        }
    }

    let fc = ws.wildfires.len();
    if fc > 0 {
        let mut f_i = vec![0i32; fc];
        let mut f_f = vec![0f32; fc * 4];
        for (i, f) in ws.wildfires.iter().enumerate() {
            f_i[i] = f.id;
            f_f[i * 4] = f.x;
            f_f[i * 4 + 1] = f.y;
            f_f[i * 4 + 2] = f.intensity;
            f_f[i * 4 + 3] = f.life_sec;
        }
        if env.set_int_array_region(&fire_ints_arr, 0, &f_i).is_err()
            || env.set_float_array_region(&fire_floats_arr, 0, &f_f).is_err()
        {
            return 0;
        }
    }

    let msc = ws.mystery_sites.len();
    if msc > 0 {
        let mut si = vec![0i32; msc * 4];
        let mut sm = vec![0i32; msc];
        let mut sf = vec![0f32; msc * 2];
        for (i, ms) in ws.mystery_sites.iter().enumerate() {
            si[i * 4] = ms.id;
            si[i * 4 + 1] = ms.site_type as i32;
            si[i * 4 + 2] = if ms.discovered { 1 } else { 0 };
            si[i * 4 + 3] = ms.discovered_year;
            sm[i] = ms.known_by_villages_mask as i32;
            sf[i * 2] = ms.x;
            sf[i * 2 + 1] = ms.y;
        }
        if env.set_int_array_region(&site_ints_arr, 0, &si).is_err()
            || env.set_int_array_region(&site_masks_arr, 0, &sm).is_err()
            || env.set_float_array_region(&site_floats_arr, 0, &sf).is_err()
        {
            return 0;
        }
    }

    let dc = ws.predator_dens.len();
    if dc > 0 {
        let mut di = vec![0i32; dc * 2];
        let mut df = vec![0f32; dc * 4];
        for (i, d) in ws.predator_dens.iter().enumerate() {
            di[i * 2] = d.id;
            di[i * 2 + 1] = d.discovered_mask as i32;
            df[i * 4] = d.x;
            df[i * 4 + 1] = d.y;
            df[i * 4 + 2] = d.hp;
            df[i * 4 + 3] = d.spawn_cooldown;
        }
        if env.set_int_array_region(&den_ints_arr, 0, &di).is_err()
            || env.set_float_array_region(&den_floats_arr, 0, &df).is_err()
        {
            return 0;
        }
    }

    let kc = ws.kingdoms.len();
    if kc > 0 {
        let mut ki = vec![0i32; kc * 3];
        for (i, k) in ws.kingdoms.iter().enumerate() {
            ki[i * 3] = k.id;
            ki[i * 3 + 1] = k.capital_village_id;
            ki[i * 3 + 2] = k.founded_year;
        }
        if env.set_int_array_region(&king_ints_arr, 0, &ki).is_err() {
            return 0;
        }
    }
    1
}

/// Tarik ID segmen jambatan lengkap dan indeks jarang denai kaki (footpaths > 1) daripada Rust.
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativePullBridgeAndFootpaths(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    out_bridge_ids_arr: JIntArray<'_>,
    out_fp_idx_arr: JIntArray<'_>,
    out_fp_val_arr: JByteArray<'_>,
) -> jboolean {
    let guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_ref() {
        Some(w) => w,
        None => return 0,
    };

    let b_cap = env.get_array_length(&out_bridge_ids_arr).unwrap_or(0).max(0) as usize;
    let b_take = ws.completed_bridge_ids.len().min(b_cap);
    if b_take > 0
        && env
            .set_int_array_region(&out_bridge_ids_arr, 0, &ws.completed_bridge_ids[..b_take])
            .is_err()
    {
        return 0;
    }

    let fp_cap = env.get_array_length(&out_fp_idx_arr).unwrap_or(0).max(0) as usize;
    let mut fp_idx = Vec::with_capacity(fp_cap.min(2048));
    let mut fp_val = Vec::with_capacity(fp_cap.min(2048));
    for (i, &val) in ws.footpaths.iter().enumerate() {
        if val > 1 {
            if fp_idx.len() >= fp_cap {
                break;
            }
            fp_idx.push(i as i32);
            fp_val.push(val);
        }
    }
    if !fp_idx.is_empty()
        && (env.set_int_array_region(&out_fp_idx_arr, 0, &fp_idx).is_err()
            || env.set_byte_array_region(&out_fp_val_arr, 0, &fp_val).is_err())
    {
        return 0;
    }
    1
}


/// Fasa R8: Tarik entiti dinamik ringan sahaja (haiwan liar & kebakaran padang) untuk frame 60fps tanpa tarik sumber/struktur.
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativePullDynamicEntities(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    wl_ints_arr: JIntArray<'_>,
    wl_floats_arr: JFloatArray<'_>,
    fire_ints_arr: JIntArray<'_>,
    fire_floats_arr: JFloatArray<'_>,
) -> jboolean {
    let guard = match WORLD_STATE.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let ws = match guard.as_ref() {
        Some(w) => w,
        None => return 0,
    };

    let wc = ws.wildlife.len();
    if wc > 0 {
        let mut w_i = vec![0i32; wc * 2];
        let mut w_f = vec![0f32; wc * 7];
        for (i, w) in ws.wildlife.iter().enumerate() {
            w_i[i * 2] = w.id;
            w_i[i * 2 + 1] = w.kind as i32;
            w_f[i * 7] = w.x;
            w_f[i * 7 + 1] = w.y;
            w_f[i * 7 + 2] = w.target_x;
            w_f[i * 7 + 3] = w.target_y;
            w_f[i * 7 + 4] = w.health;
            w_f[i * 7 + 5] = w.hunger;
            w_f[i * 7 + 6] = w.ai_timer;
        }
        if env.set_int_array_region(&wl_ints_arr, 0, &w_i).is_err()
            || env.set_float_array_region(&wl_floats_arr, 0, &w_f).is_err()
        {
            return 0;
        }
    }

    let fc = ws.wildfires.len();
    if fc > 0 {
        let mut f_i = vec![0i32; fc];
        let mut f_f = vec![0f32; fc * 4];
        for (i, f) in ws.wildfires.iter().enumerate() {
            f_i[i] = f.id;
            f_f[i * 4] = f.x;
            f_f[i * 4 + 1] = f.y;
            f_f[i * 4 + 2] = f.intensity;
            f_f[i * 4 + 3] = f.life_sec;
        }
        if env.set_int_array_region(&fire_ints_arr, 0, &f_i).is_err()
            || env.set_float_array_region(&fire_floats_arr, 0, &f_f).is_err()
        {
            return 0;
        }
    }
    1
}
