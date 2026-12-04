use jni::objects::{JByteArray, JClass, JFloatArray, JIntArray};
use jni::sys::{jboolean, jbyte, jfloat, jint};
use jni::JNIEnv;
use std::cell::RefCell;
use std::sync::Mutex;

const CELL_SHIFT: usize = 4; // 16x16 petak setiap sel Spatial Hash Grid

struct TerrainCache {
    grid_size: usize,
    tiles: Vec<jbyte>,
    river_min_y: Vec<i32>,
    river_max_y: Vec<i32>,
}

static TERRAIN: Mutex<Option<TerrainCache>> = Mutex::new(None);

struct ScratchBuffers {
    grid_heads: Vec<i32>,
    grid_next: Vec<i32>,

    sx: Vec<f32>,
    sy: Vec<f32>,
    st_x: Vec<f32>,
    st_y: Vec<f32>,
    st_type: Vec<i32>,
    st_fuel: Vec<f32>,
    out_flags: Vec<i32>,

    br_x: Vec<f32>,
    br_y: Vec<f32>,
    cr_x: Vec<f32>,
    cr_ny: Vec<f32>,
    cr_sy: Vec<f32>,

    s_tx: Vec<f32>,
    s_ty: Vec<f32>,
    s_spd: Vec<f32>,
    s_arr: Vec<f32>,
    s_flags: Vec<i32>,
    s_anim: Vec<f32>,
    s_status: Vec<jbyte>,

    wl_x: Vec<f32>,
    wl_y: Vec<f32>,
    wl_tx: Vec<f32>,
    wl_ty: Vec<f32>,
    wl_pred: Vec<jbyte>,
    def_x: Vec<f32>,
    def_y: Vec<f32>,
    def_r2: Vec<f32>,

    npc_x: Vec<f32>,
    npc_y: Vec<f32>,
    npc_tx: Vec<f32>,
    npc_ty: Vec<f32>,
    npc_hx: Vec<f32>,
    npc_hy: Vec<f32>,
    npc_state: Vec<jbyte>,
    npc_timer: Vec<f32>,
    npc_phase: Vec<f32>,
    out_helped: Vec<i32>,
}

impl ScratchBuffers {
    fn new() -> Self {
        Self {
            grid_heads: vec![-1; 4096],
            grid_next: Vec::with_capacity(2048),

            sx: Vec::with_capacity(1024),
            sy: Vec::with_capacity(1024),
            st_x: Vec::with_capacity(2048),
            st_y: Vec::with_capacity(2048),
            st_type: Vec::with_capacity(2048),
            st_fuel: Vec::with_capacity(2048),
            out_flags: Vec::with_capacity(1024),

            br_x: Vec::with_capacity(128),
            br_y: Vec::with_capacity(128),
            cr_x: Vec::with_capacity(16),
            cr_ny: Vec::with_capacity(16),
            cr_sy: Vec::with_capacity(16),

            s_tx: Vec::with_capacity(1024),
            s_ty: Vec::with_capacity(1024),
            s_spd: Vec::with_capacity(1024),
            s_arr: Vec::with_capacity(1024),
            s_flags: Vec::with_capacity(1024),
            s_anim: Vec::with_capacity(1024),
            s_status: Vec::with_capacity(1024),

            wl_x: Vec::with_capacity(128),
            wl_y: Vec::with_capacity(128),
            wl_tx: Vec::with_capacity(128),
            wl_ty: Vec::with_capacity(128),
            wl_pred: Vec::with_capacity(128),
            def_x: Vec::with_capacity(1024),
            def_y: Vec::with_capacity(1024),
            def_r2: Vec::with_capacity(1024),

            npc_x: Vec::with_capacity(10000),
            npc_y: Vec::with_capacity(10000),
            npc_tx: Vec::with_capacity(10000),
            npc_ty: Vec::with_capacity(10000),
            npc_hx: Vec::with_capacity(10000),
            npc_hy: Vec::with_capacity(10000),
            npc_state: Vec::with_capacity(10000),
            npc_timer: Vec::with_capacity(10000),
            npc_phase: Vec::with_capacity(10000),
            out_helped: Vec::with_capacity(10000),
        }
    }
}

thread_local! {
    static SCRATCH: RefCell<ScratchBuffers> = RefCell::new(ScratchBuffers::new());
}

#[inline]
fn is_water(grid_size: usize, tiles: &[jbyte], x: f32, y: f32) -> bool {
    if grid_size == 0 || tiles.is_empty() {
        return false;
    }
    let max_idx = (grid_size - 1) as i32;
    let gx = (x as i32).clamp(0, max_idx) as usize;
    let gy = (y as i32).clamp(0, max_idx) as usize;
    let idx = gy * grid_size + gx;
    idx < tiles.len() && tiles[idx] == 1
}

#[inline]
fn get_river_side(terrain: &TerrainCache, x: f32, y: f32) -> i32 {
    let n = terrain.grid_size;
    if n == 0 || terrain.tiles.is_empty() {
        return 0;
    }
    let gx = (x as i32).clamp(0, (n - 1) as i32) as usize;
    if gx >= terrain.river_min_y.len() {
        return 0;
    }
    if is_water(n, &terrain.tiles, x, y) {
        return 0;
    }
    if y < terrain.river_min_y[gx] as f32 {
        -1
    } else if y > terrain.river_max_y[gx] as f32 {
        1
    } else {
        0
    }
}

#[inline]
fn is_on_bridge(x: f32, y: f32, br_x: &[f32], br_y: &[f32]) -> bool {
    const BRIDGE_R2: f32 = 2.15 * 2.15;
    for i in 0..br_x.len() {
        let dx = br_x[i] - x;
        let dy = br_y[i] - y;
        if dx * dx + dy * dy <= BRIDGE_R2 {
            return true;
        }
    }
    false
}

#[inline]
fn build_spatial_grid(
    grid_heads: &mut Vec<i32>,
    grid_next: &mut Vec<i32>,
    cols: usize,
    px: &[f32],
    py: &[f32],
    count: usize,
) {
    let total_cells = cols * cols;
    if grid_heads.len() < total_cells {
        grid_heads.resize(total_cells, -1);
    }
    for h in &mut grid_heads[..total_cells] {
        *h = -1;
    }
    grid_next.resize(count, -1);
    let max_c = (cols - 1) as i32;
    for j in 0..count {
        let cx = ((px[j] as i32) >> CELL_SHIFT).clamp(0, max_c) as usize;
        let cy = ((py[j] as i32) >> CELL_SHIFT).clamp(0, max_c) as usize;
        let cell = cy * cols + cx;
        grid_next[j] = grid_heads[cell];
        grid_heads[cell] = j as i32;
    }
}

#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativePing(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jint {
    1
}

#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeSetTerrain(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    grid_size: jint,
    terrain_arr: JByteArray<'_>,
) -> jboolean {
    if grid_size <= 0 {
        return 0;
    }
    let len = match env.get_array_length(&terrain_arr) {
        Ok(l) if l > 0 => l as usize,
        _ => return 0,
    };
    let mut tiles = vec![0i8; len];
    if env.get_byte_array_region(&terrain_arr, 0, &mut tiles).is_err() {
        return 0;
    }
    let n = grid_size as usize;
    let half = (n / 2) as i32;
    let mut river_min_y = vec![half; n];
    let mut river_max_y = vec![half; n];
    if len >= n * n {
        for gx in 0..n {
            let mut min_y = n as i32;
            let mut max_y = -1i32;
            for gy in 0..n {
                if tiles[gy * n + gx] == 1 {
                    let y_i = gy as i32;
                    if y_i < min_y {
                        min_y = y_i;
                    }
                    if y_i > max_y {
                        max_y = y_i;
                    }
                }
            }
            if max_y >= min_y {
                river_min_y[gx] = min_y;
                river_max_y[gx] = max_y;
            }
        }
    }
    if let Ok(mut guard) = TERRAIN.lock() {
        *guard = Some(TerrainCache {
            grid_size: n,
            tiles,
            river_min_y,
            river_max_y,
        });
        1
    } else {
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeComputeSettlerAuras(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    settler_count: jint,
    sx_arr: JFloatArray<'_>,
    sy_arr: JFloatArray<'_>,
    struct_count: jint,
    st_x_arr: JFloatArray<'_>,
    st_y_arr: JFloatArray<'_>,
    st_type_arr: JIntArray<'_>,
    st_fuel_arr: JFloatArray<'_>,
    out_flags_arr: JIntArray<'_>,
) -> jboolean {
    if settler_count <= 0 {
        return 1;
    }
    let sc = settler_count as usize;
    let stc = if struct_count > 0 {
        struct_count as usize
    } else {
        0
    };

    let grid_dim = TERRAIN
        .lock()
        .ok()
        .and_then(|g| g.as_ref().map(|t| t.grid_size))
        .unwrap_or(512);
    let cols = ((grid_dim + 15) >> CELL_SHIFT).max(16);

    SCRATCH.with(|cell| {
        let mut buf = cell.borrow_mut();
        buf.sx.resize(sc, 0.0);
        buf.sy.resize(sc, 0.0);
        buf.out_flags.resize(sc, 0);

        if env.get_float_array_region(&sx_arr, 0, &mut buf.sx).is_err()
            || env.get_float_array_region(&sy_arr, 0, &mut buf.sy).is_err()
        {
            return 0;
        }

        if stc == 0 {
            for f in &mut buf.out_flags {
                *f = 0;
            }
            return if env
                .set_int_array_region(&out_flags_arr, 0, &buf.out_flags)
                .is_ok()
            {
                1
            } else {
                0
            };
        }

        buf.st_x.resize(stc, 0.0);
        buf.st_y.resize(stc, 0.0);
        buf.st_type.resize(stc, 0);
        buf.st_fuel.resize(stc, 0.0);

        if env.get_float_array_region(&st_x_arr, 0, &mut buf.st_x).is_err()
            || env.get_float_array_region(&st_y_arr, 0, &mut buf.st_y).is_err()
            || env
                .get_int_array_region(&st_type_arr, 0, &mut buf.st_type)
                .is_err()
            || env
                .get_float_array_region(&st_fuel_arr, 0, &mut buf.st_fuel)
                .is_err()
        {
            return 0;
        }

        let ScratchBuffers {
            grid_heads,
            grid_next,
            sx,
            sy,
            st_x,
            st_y,
            st_type,
            st_fuel,
            out_flags,
            ..
        } = &mut *buf;

        build_spatial_grid(grid_heads, grid_next, cols, st_x, st_y, stc);

        const R2_LUXURY: f32 = 6.5 * 6.5;
        const R2_STONE: f32 = 5.5 * 5.5;
        const R2_SHELTER: f32 = 5.0 * 5.0;
        const R2_FIRE: f32 = 8.0 * 8.0;
        const R2_HALL: f32 = 24.0 * 24.0;
        const R2_CLINIC: f32 = 5.5 * 5.5;
        let max_c = (cols - 1) as i32;

        for i in 0..sc {
            let x = sx[i];
            let y = sy[i];
            let cx = ((x as i32) >> CELL_SHIFT).clamp(0, max_c);
            let cy = ((y as i32) >> CELL_SHIFT).clamp(0, max_c);
            let min_cx = (cx - 2).max(0) as usize;
            let max_cx = (cx + 2).min(max_c) as usize;
            let min_cy = (cy - 2).max(0) as usize;
            let max_cy = (cy + 2).min(max_c) as usize;
            let mut flags: i32 = 0;

            for gy in min_cy..=max_cy {
                let row_off = gy * cols;
                for gx in min_cx..=max_cx {
                    let mut j = grid_heads[row_off + gx];
                    while j >= 0 {
                        let ju = j as usize;
                        let dx = st_x[ju] - x;
                        let dy = st_y[ju] - y;
                        let d2 = dx * dx + dy * dy;
                        if d2 <= R2_HALL {
                            match st_type[ju] {
                                1 => {
                                    if d2 <= R2_LUXURY {
                                        flags |= 1 | 2 | 4;
                                    }
                                }
                                2 => {
                                    if d2 <= R2_STONE {
                                        flags |= 2 | 4;
                                    }
                                }
                                3 => {
                                    if d2 <= R2_SHELTER {
                                        flags |= 4;
                                    }
                                }
                                4 => {
                                    if st_fuel[ju] > 5.0 && d2 <= R2_FIRE {
                                        flags |= 8;
                                    }
                                }
                                5 => {
                                    flags |= 16;
                                }
                                6 => {
                                    if d2 <= R2_CLINIC {
                                        flags |= 32;
                                    }
                                }
                                _ => {}
                            }
                        }
                        j = grid_next[ju];
                    }
                }
            }
            out_flags[i] = flags;
        }

        if env
            .set_int_array_region(&out_flags_arr, 0, out_flags)
            .is_ok()
        {
            1
        } else {
            0
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeStepSettlersMove(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    count: jint,
    dt: jfloat,
    grid_size: jint,
    bridge_count: jint,
    br_x_arr: JFloatArray<'_>,
    br_y_arr: JFloatArray<'_>,
    crossing_count: jint,
    cr_x_arr: JFloatArray<'_>,
    cr_ny_arr: JFloatArray<'_>,
    cr_sy_arr: JFloatArray<'_>,
    sx_arr: JFloatArray<'_>,
    sy_arr: JFloatArray<'_>,
    tx_arr: JFloatArray<'_>,
    ty_arr: JFloatArray<'_>,
    speed_arr: JFloatArray<'_>,
    arrive_arr: JFloatArray<'_>,
    flags_arr: JIntArray<'_>,
    anim_arr: JFloatArray<'_>,
    out_status_arr: JByteArray<'_>,
) -> jboolean {
    if count <= 0 {
        return 1;
    }
    let n = count as usize;
    let bc = if bridge_count > 0 {
        bridge_count as usize
    } else {
        0
    };
    let cc = if crossing_count > 0 {
        crossing_count as usize
    } else {
        0
    };

    let terrain_guard = match TERRAIN.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let terrain_ref = match terrain_guard.as_ref() {
        Some(t) if t.grid_size == (grid_size as usize) => t,
        _ => return 0,
    };

    SCRATCH.with(|cell| {
        let mut buf = cell.borrow_mut();
        buf.br_x.resize(bc, 0.0);
        buf.br_y.resize(bc, 0.0);
        buf.cr_x.resize(cc, 0.0);
        buf.cr_ny.resize(cc, 0.0);
        buf.cr_sy.resize(cc, 0.0);
        buf.sx.resize(n, 0.0);
        buf.sy.resize(n, 0.0);
        buf.s_tx.resize(n, 0.0);
        buf.s_ty.resize(n, 0.0);
        buf.s_spd.resize(n, 0.0);
        buf.s_arr.resize(n, 0.0);
        buf.s_flags.resize(n, 0);
        buf.s_anim.resize(n, 0.0);
        buf.s_status.resize(n, 0);

        if bc > 0
            && (env.get_float_array_region(&br_x_arr, 0, &mut buf.br_x).is_err()
                || env.get_float_array_region(&br_y_arr, 0, &mut buf.br_y).is_err())
        {
            return 0;
        }
        if cc > 0
            && (env.get_float_array_region(&cr_x_arr, 0, &mut buf.cr_x).is_err()
                || env.get_float_array_region(&cr_ny_arr, 0, &mut buf.cr_ny).is_err()
                || env.get_float_array_region(&cr_sy_arr, 0, &mut buf.cr_sy).is_err())
        {
            return 0;
        }
        if env.get_float_array_region(&sx_arr, 0, &mut buf.sx).is_err()
            || env.get_float_array_region(&sy_arr, 0, &mut buf.sy).is_err()
            || env.get_float_array_region(&tx_arr, 0, &mut buf.s_tx).is_err()
            || env.get_float_array_region(&ty_arr, 0, &mut buf.s_ty).is_err()
            || env.get_float_array_region(&speed_arr, 0, &mut buf.s_spd).is_err()
            || env.get_float_array_region(&arrive_arr, 0, &mut buf.s_arr).is_err()
            || env.get_int_array_region(&flags_arr, 0, &mut buf.s_flags).is_err()
            || env.get_float_array_region(&anim_arr, 0, &mut buf.s_anim).is_err()
        {
            return 0;
        }

        let ScratchBuffers {
            br_x,
            br_y,
            cr_x,
            cr_ny,
            cr_sy,
            sx,
            sy,
            s_tx,
            s_ty,
            s_spd,
            s_arr,
            s_flags,
            s_anim,
            s_status,
            ..
        } = &mut *buf;

        let gsize = terrain_ref.grid_size;
        let tiles = &terrain_ref.tiles;
        let max_coord = (grid_size as f32) - 3.0;
        let max_idx = (gsize - 1) as i32;

        for i in 0..n {
            let fl = s_flags[i];
            if (fl & 8) == 0 {
                s_status[i] = 0;
                continue;
            }
            let has_boat = (fl & 1) != 0;
            let is_sleeping = (fl & 2) != 0;
            let is_cari_air = (fl & 4) != 0;

            let x = sx[i];
            let y = sy[i];
            let tx = s_tx[i];
            let ty = s_ty[i];

            let my_side = get_river_side(terrain_ref, x, y);
            let tgt_side = get_river_side(terrain_ref, tx, ty);
            let mut nav_x = tx;
            let mut nav_y = ty;
            let mut blocked_by_river = false;

            if my_side != 0 && tgt_side != 0 && my_side != tgt_side && !has_boat {
                if cc > 0 {
                    let mut best_idx = 0usize;
                    let mut best_score = f32::MAX;
                    for k in 0..cc {
                        let score = (cr_x[k] - x).abs() + (cr_x[k] - tx).abs();
                        if score < best_score {
                            best_score = score;
                            best_idx = k;
                        }
                    }
                    let bx = cr_x[best_idx];
                    let entry_y = if my_side < 0 { cr_ny[best_idx] } else { cr_sy[best_idx] };
                    let exit_y = if my_side < 0 { cr_sy[best_idx] } else { cr_ny[best_idx] };
                    nav_x = bx;
                    nav_y = if (x - bx).abs() > 1.8 { entry_y } else { exit_y };
                } else {
                    blocked_by_river = true;
                }
            }

            if blocked_by_river {
                s_status[i] = 2;
                continue;
            }

            let dx = nav_x - x;
            let dy = nav_y - y;
            let nav_dist = (dx * dx + dy * dy).sqrt();
            let fdx = tx - x;
            let fdy = ty - y;
            let final_dist = (fdx * fdx + fdy * fdy).sqrt();

            if final_dist > s_arr[i] && nav_dist > 0.25 && !is_sleeping {
                let on_water = is_water(gsize, tiles, x, y);
                let on_bridge = on_water && is_on_bridge(x, y, br_x, br_y);
                let move_speed = if on_water && !on_bridge && has_boat {
                    6.4
                } else if on_bridge {
                    4.6
                } else if on_water {
                    1.8
                } else {
                    s_spd[i]
                };

                let step_dist = nav_dist.min(move_speed * dt);
                let nx = (x + (dx / nav_dist) * step_dist).clamp(2.0, max_coord);
                let ny = (y + (dy / nav_dist) * step_dist).clamp(2.0, max_coord);
                let can_step = !is_water(gsize, tiles, nx, ny)
                    || is_on_bridge(nx, ny, br_x, br_y)
                    || has_boat;

                if can_step {
                    sx[i] = nx;
                    sy[i] = ny;
                    s_anim[i] += dt * 7.0;
                    let gx = (nx as i32).clamp(0, max_idx) as usize;
                    let gy = (ny as i32).clamp(0, max_idx) as usize;
                    let idx = gy * gsize + gx;
                    s_status[i] = if idx < tiles.len() && tiles[idx] == 0 { 4 } else { 0 };
                } else if !is_water(gsize, tiles, nx, y) {
                    sx[i] = nx;
                    s_anim[i] += dt * 5.0;
                    s_status[i] = 0;
                } else if !is_water(gsize, tiles, x, ny) {
                    sy[i] = ny;
                    s_anim[i] += dt * 5.0;
                    s_status[i] = 0;
                } else if is_cari_air {
                    s_status[i] = 1;
                } else {
                    s_status[i] = 3;
                }
            } else {
                s_status[i] = 1;
            }
        }

        if env.set_float_array_region(&sx_arr, 0, sx).is_err()
            || env.set_float_array_region(&sy_arr, 0, sy).is_err()
            || env.set_float_array_region(&anim_arr, 0, s_anim).is_err()
            || env
                .set_byte_array_region(&out_status_arr, 0, s_status)
                .is_err()
        {
            return 0;
        }
        1
    })
}

#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeStepWildlife(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    count: jint,
    dt: jfloat,
    grid_size: jint,
    wx_arr: JFloatArray<'_>,
    wy_arr: JFloatArray<'_>,
    wtx_arr: JFloatArray<'_>,
    wty_arr: JFloatArray<'_>,
    w_pred_arr: JByteArray<'_>,
    def_count: jint,
    def_x_arr: JFloatArray<'_>,
    def_y_arr: JFloatArray<'_>,
    def_r2_arr: JFloatArray<'_>,
) -> jboolean {
    if count <= 0 {
        return 1;
    }
    let n = count as usize;
    let dc = if def_count > 0 { def_count as usize } else { 0 };

    let terrain_guard = match TERRAIN.lock() {
        Ok(g) => g,
        Err(_) => return 0,
    };
    let terrain_ref = match terrain_guard.as_ref() {
        Some(t) if t.grid_size == (grid_size as usize) => t,
        _ => return 0,
    };
    let gsize = terrain_ref.grid_size;
    let cols = ((gsize + 15) >> CELL_SHIFT).max(16);

    SCRATCH.with(|cell| {
        let mut buf = cell.borrow_mut();
        buf.wl_x.resize(n, 0.0);
        buf.wl_y.resize(n, 0.0);
        buf.wl_tx.resize(n, 0.0);
        buf.wl_ty.resize(n, 0.0);
        buf.wl_pred.resize(n, 0);
        buf.def_x.resize(dc, 0.0);
        buf.def_y.resize(dc, 0.0);
        buf.def_r2.resize(dc, 0.0);

        if env.get_float_array_region(&wx_arr, 0, &mut buf.wl_x).is_err()
            || env.get_float_array_region(&wy_arr, 0, &mut buf.wl_y).is_err()
            || env.get_float_array_region(&wtx_arr, 0, &mut buf.wl_tx).is_err()
            || env.get_float_array_region(&wty_arr, 0, &mut buf.wl_ty).is_err()
            || env
                .get_byte_array_region(&w_pred_arr, 0, &mut buf.wl_pred)
                .is_err()
        {
            return 0;
        }
        if dc > 0
            && (env.get_float_array_region(&def_x_arr, 0, &mut buf.def_x).is_err()
                || env.get_float_array_region(&def_y_arr, 0, &mut buf.def_y).is_err()
                || env
                    .get_float_array_region(&def_r2_arr, 0, &mut buf.def_r2)
                    .is_err())
        {
            return 0;
        }

        let ScratchBuffers {
            grid_heads,
            grid_next,
            wl_x,
            wl_y,
            wl_tx,
            wl_ty,
            wl_pred,
            def_x,
            def_y,
            def_r2,
            ..
        } = &mut *buf;

        if dc > 0 {
            build_spatial_grid(grid_heads, grid_next, cols, def_x, def_y, dc);
        }

        let tiles = &terrain_ref.tiles;
        let max_coord = (grid_size as f32) - 3.0;
        let max_c = (cols - 1) as i32;

        for i in 0..n {
            let dx = wl_tx[i] - wl_x[i];
            let dy = wl_ty[i] - wl_y[i];
            let dist = (dx * dx + dy * dy).sqrt();
            if dist <= 0.5 {
                continue;
            }
            let is_pred = wl_pred[i] != 0;
            let spd = if is_pred { 3.8 } else { 2.6 };
            let step = dist.min(spd * dt);
            let nx = (wl_x[i] + (dx / dist) * step).clamp(2.0, max_coord);
            let ny = (wl_y[i] + (dy / dist) * step).clamp(2.0, max_coord);

            if is_water(gsize, tiles, nx, ny) {
                continue;
            }

            let mut blocked = false;
            if is_pred && dc > 0 {
                let cx = ((nx as i32) >> CELL_SHIFT).clamp(0, max_c);
                let cy = ((ny as i32) >> CELL_SHIFT).clamp(0, max_c);
                let min_cx = (cx - 1).max(0) as usize;
                let max_cx = (cx + 1).min(max_c) as usize;
                let min_cy = (cy - 1).max(0) as usize;
                let max_cy = (cy + 1).min(max_c) as usize;
                'outer: for gy in min_cy..=max_cy {
                    let row_off = gy * cols;
                    for gx in min_cx..=max_cx {
                        let mut j = grid_heads[row_off + gx];
                        while j >= 0 {
                            let ju = j as usize;
                            let ddx = def_x[ju] - nx;
                            let ddy = def_y[ju] - ny;
                            if ddx * ddx + ddy * ddy <= def_r2[ju] {
                                blocked = true;
                                break 'outer;
                            }
                            j = grid_next[ju];
                        }
                    }
                }
            }

            if !blocked {
                wl_x[i] = nx;
                wl_y[i] = ny;
            }
        }

        if env.set_float_array_region(&wx_arr, 0, wl_x).is_err()
            || env.set_float_array_region(&wy_arr, 0, wl_y).is_err()
        {
            return 0;
        }
        1
    })
}

#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativeStepAmbientNpcs(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    count: jint,
    dt: jfloat,
    grid_size: jint,
    is_night: jboolean,
    bridge_count: jint,
    br_x_arr: JFloatArray<'_>,
    br_y_arr: JFloatArray<'_>,
    npc_x_arr: JFloatArray<'_>,
    npc_y_arr: JFloatArray<'_>,
    npc_tx_arr: JFloatArray<'_>,
    npc_ty_arr: JFloatArray<'_>,
    npc_hx_arr: JFloatArray<'_>,
    npc_hy_arr: JFloatArray<'_>,
    npc_state_arr: JByteArray<'_>,
    npc_timer_arr: JFloatArray<'_>,
    npc_phase_arr: JFloatArray<'_>,
    out_helped_arr: JIntArray<'_>,
) -> jint {
    if count <= 0 {
        return 0;
    }
    let n = count as usize;
    let bc = if bridge_count > 0 {
        bridge_count as usize
    } else {
        0
    };
    let night = is_night != 0;

    let terrain_guard = match TERRAIN.lock() {
        Ok(g) => g,
        Err(_) => return -1,
    };
    let terrain_ref = match terrain_guard.as_ref() {
        Some(t) if t.grid_size == (grid_size as usize) => t,
        _ => return -1,
    };

    SCRATCH.with(|cell| {
        let mut buf = cell.borrow_mut();
        buf.br_x.resize(bc, 0.0);
        buf.br_y.resize(bc, 0.0);
        buf.npc_x.resize(n, 0.0);
        buf.npc_y.resize(n, 0.0);
        buf.npc_tx.resize(n, 0.0);
        buf.npc_ty.resize(n, 0.0);
        buf.npc_hx.resize(n, 0.0);
        buf.npc_hy.resize(n, 0.0);
        buf.npc_state.resize(n, 0);
        buf.npc_timer.resize(n, 0.0);
        buf.npc_phase.resize(n, 0.0);
        buf.out_helped.clear();

        if bc > 0
            && (env.get_float_array_region(&br_x_arr, 0, &mut buf.br_x).is_err()
                || env.get_float_array_region(&br_y_arr, 0, &mut buf.br_y).is_err())
        {
            return -1;
        }
        if env.get_float_array_region(&npc_x_arr, 0, &mut buf.npc_x).is_err()
            || env.get_float_array_region(&npc_y_arr, 0, &mut buf.npc_y).is_err()
            || env.get_float_array_region(&npc_tx_arr, 0, &mut buf.npc_tx).is_err()
            || env.get_float_array_region(&npc_ty_arr, 0, &mut buf.npc_ty).is_err()
            || env.get_float_array_region(&npc_hx_arr, 0, &mut buf.npc_hx).is_err()
            || env.get_float_array_region(&npc_hy_arr, 0, &mut buf.npc_hy).is_err()
            || env
                .get_byte_array_region(&npc_state_arr, 0, &mut buf.npc_state)
                .is_err()
            || env
                .get_float_array_region(&npc_timer_arr, 0, &mut buf.npc_timer)
                .is_err()
            || env
                .get_float_array_region(&npc_phase_arr, 0, &mut buf.npc_phase)
                .is_err()
        {
            return -1;
        }

        let ScratchBuffers {
            br_x,
            br_y,
            npc_x,
            npc_y,
            npc_tx,
            npc_ty,
            npc_hx,
            npc_hy,
            npc_state,
            npc_timer,
            npc_phase,
            out_helped,
            ..
        } = &mut *buf;

        let step_move = 2.6 * dt;
        let flee_move = 4.4 * dt;
        let max_coord = (grid_size as f32) - 4.0;
        let tiles = &terrain_ref.tiles;
        let gsize = terrain_ref.grid_size;

        for i in 0..n {
            if npc_timer[i] > 0.0 {
                npc_timer[i] -= dt;
            }
            if npc_state[i] == 1 {
                continue;
            }

            let dx = npc_tx[i] - npc_x[i];
            let dy = npc_ty[i] - npc_y[i];
            let dist_approx = dx.abs() + dy.abs();

            if dist_approx > 0.7 {
                let spd = if npc_state[i] == 3 {
                    flee_move
                } else {
                    step_move
                };
                let inv = (spd / dist_approx).min(1.0);
                let nx = (npc_x[i] + dx * inv).clamp(3.0, max_coord);
                let ny = (npc_y[i] + dy * inv).clamp(3.0, max_coord);

                if !is_water(gsize, tiles, nx, ny) || is_on_bridge(nx, ny, br_x, br_y) {
                    npc_x[i] = nx;
                    npc_y[i] = ny;
                    npc_phase[i] += dt * 6.5;
                } else {
                    npc_tx[i] = npc_hx[i];
                    npc_ty[i] = npc_hy[i];
                }
            } else if night {
                let d_home = (npc_hx[i] - npc_x[i]).abs() + (npc_hy[i] - npc_y[i]).abs();
                if d_home <= 2.2 {
                    npc_state[i] = 1;
                    npc_timer[i] = 5.0;
                }
            } else if npc_state[i] == 2 {
                npc_state[i] = 0;
                out_helped.push(i as i32);
            }
        }

        if env.set_float_array_region(&npc_x_arr, 0, npc_x).is_err()
            || env.set_float_array_region(&npc_y_arr, 0, npc_y).is_err()
            || env.set_float_array_region(&npc_tx_arr, 0, npc_tx).is_err()
            || env.set_float_array_region(&npc_ty_arr, 0, npc_ty).is_err()
            || env
                .set_byte_array_region(&npc_state_arr, 0, npc_state)
                .is_err()
            || env
                .set_float_array_region(&npc_timer_arr, 0, npc_timer)
                .is_err()
            || env
                .set_float_array_region(&npc_phase_arr, 0, npc_phase)
                .is_err()
        {
            return -1;
        }

        let helped_count = out_helped.len();
        if helped_count > 0
            && env
                .set_int_array_region(&out_helped_arr, 0, out_helped)
                .is_err()
        {
            return -1;
        }

        helped_count as jint
    })
}
