use jni::objects::{JByteArray, JClass, JFloatArray, JIntArray};
use jni::sys::{jboolean, jbyte, jfloat, jint};
use jni::JNIEnv;
use std::cell::RefCell;
use std::sync::Mutex;

struct TerrainCache {
    grid_size: usize,
    tiles: Vec<jbyte>,
}

static TERRAIN: Mutex<Option<TerrainCache>> = Mutex::new(None);

struct ScratchBuffers {
    sx: Vec<f32>,
    sy: Vec<f32>,
    st_x: Vec<f32>,
    st_y: Vec<f32>,
    st_type: Vec<i32>,
    st_fuel: Vec<f32>,
    out_flags: Vec<i32>,

    br_x: Vec<f32>,
    br_y: Vec<f32>,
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
            sx: Vec::with_capacity(512),
            sy: Vec::with_capacity(512),
            st_x: Vec::with_capacity(512),
            st_y: Vec::with_capacity(512),
            st_type: Vec::with_capacity(512),
            st_fuel: Vec::with_capacity(512),
            out_flags: Vec::with_capacity(512),

            br_x: Vec::with_capacity(64),
            br_y: Vec::with_capacity(64),
            npc_x: Vec::with_capacity(5000),
            npc_y: Vec::with_capacity(5000),
            npc_tx: Vec::with_capacity(5000),
            npc_ty: Vec::with_capacity(5000),
            npc_hx: Vec::with_capacity(5000),
            npc_hy: Vec::with_capacity(5000),
            npc_state: Vec::with_capacity(5000),
            npc_timer: Vec::with_capacity(5000),
            npc_phase: Vec::with_capacity(5000),
            out_helped: Vec::with_capacity(5000),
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

/// Semakan kesihatan pustaka natif Rust.
#[no_mangle]
pub extern "system" fn Java_com_muzrc_unscripted_engine_NativeSimBridge_nativePing(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jint {
    1
}

/// Simpan peta rupa bumi sekali dalam memori natif Rust supaya tidak perlu disalin setiap frame.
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
    if let Ok(mut guard) = TERRAIN.lock() {
        *guard = Some(TerrainCache {
            grid_size: grid_size as usize,
            tiles,
        });
        1
    } else {
        0
    }
}

/// Kira aura bangunan berdekatan bagi semua settler dalam 1 panggilan natif (tanpa sqrt/alokasi GC).
/// Kod st_type: 1=RUMAH_AGAM, 2=RUMAH_BATU, 3=PONDOK, 4=UNGGUN_API, 5=BALAI_AGUNG, 6=RUMAH_UBAT
/// Bitmask out_flags:
///   bit 0 (1):  nearLuxuryHouse (<= 6.5)
///   bit 1 (2):  nearStoneHouse  (<= 5.5)
///   bit 2 (4):  nearShelter     (<= 5.0)
///   bit 3 (8):  nearLitFire     (<= 8.0 & fuel > 5.0)
///   bit 4 (16): nearGrandHall   (<= 24.0)
///   bit 5 (32): inClinic        (<= 5.5)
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
            || env.get_int_array_region(&st_type_arr, 0, &mut buf.st_type).is_err()
            || env.get_float_array_region(&st_fuel_arr, 0, &mut buf.st_fuel).is_err()
        {
            return 0;
        }

        let ScratchBuffers {
            sx,
            sy,
            st_x,
            st_y,
            st_type,
            st_fuel,
            out_flags,
            ..
        } = &mut *buf;

        const R2_LUXURY: f32 = 6.5 * 6.5;
        const R2_STONE: f32 = 5.5 * 5.5;
        const R2_SHELTER: f32 = 5.0 * 5.0;
        const R2_FIRE: f32 = 8.0 * 8.0;
        const R2_HALL: f32 = 24.0 * 24.0;
        const R2_CLINIC: f32 = 5.5 * 5.5;

        for i in 0..sc {
            let x = sx[i];
            let y = sy[i];
            let mut flags: i32 = 0;

            for j in 0..stc {
                let dx = st_x[j] - x;
                let dy = st_y[j] - y;
                let d2 = dx * dx + dy * dy;
                if d2 > R2_HALL {
                    continue;
                }
                match st_type[j] {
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
                        if st_fuel[j] > 5.0 && d2 <= R2_FIRE {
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

/// Gerakkan semua NPC Warga Kampung secara natif di Rust (pergerakan, elak air, lintas jambatan, tidur malam & tanda ketibaan bantu).
/// Mengembalikan bilangan NPC yang baru tiba untuk membantu ekonomi (>= 0), atau -1 jika gagal/fallback.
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
                    // Jangan masuk air — patah balik ke rumah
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
