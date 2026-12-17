#![allow(dead_code)]

use std::collections::HashMap;

use crate::spatial::SpatialGrid;
use crate::types::*;

const MAX_EVENT_QUEUE: usize = 2048;
pub const MAX_MAP_GRAVESTONES: usize = 120;

pub struct WorldState {
    pub config: SimConfig,
    pub rng: FastRng,
    pub terrain: Vec<i8>,
    pub biomes: Vec<i8>,
    pub footpaths: Vec<i8>,
    pub river_min_y: Vec<i32>,
    pub river_max_y: Vec<i32>,

    pub settlers: Vec<SettlerState>,
    pub settler_id_to_idx: HashMap<i32, usize>,
    pub resources: Vec<ResourceState>,
    pub structures: Vec<StructureState>,
    pub wildlife: Vec<WildlifeState>,
    pub villages: Vec<VillageState>,
    pub kingdoms: Vec<KingdomState>,
    pub mystery_sites: Vec<MysterySiteState>,
    pub predator_dens: Vec<PredatorDenState>,
    pub wildfires: Vec<FireSpotState>,

    pub settler_grid: SpatialGrid,
    pub resource_grid: SpatialGrid,
    pub structure_grid: SpatialGrid,
    pub wildlife_grid: SpatialGrid,

    pub total_sim_seconds: f64,
    pub current_year: i32,
    pub current_day: i32,
    pub time_of_day: f32,
    pub current_season: u8,
    pub current_weather: u8,
    pub temperature_c: i32,
    pub civ_stage: u8,
    pub dynasty_number: i32,
    pub dynasty_start_year: i32,
    pub active_event: Option<ActiveEventState>,
    pub event_cooldown_days: i32,
    pub event_pulse_accum: f32,
    pub next_entity_id: i32,
    pub total_births: i32,
    pub total_deaths: i32,
    pub recent_deaths_decade: i32,

    pub completed_bridge_ids: Vec<i32>,
    pub completed_bridge_crossings: Vec<(f32, f32, f32)>,
    pub has_any_jetty: bool,
    pub first_discoveries_crafts_mask: u32,
    pub first_discoveries_structs_mask: u32,
    pub brain_cursor: usize,
    pub social_pulse_accum: f32,
    pub last_barter_sim_sec: HashMap<i32, f64>,
    pub last_evaluated_year: i32,
    pub dynasty_clan_id: i32,
    pub stage_decline_years: i32,
    pub headless_mode: bool,

    // Fasa R8: Cache prestasi tinggi (sifar alokasi setiap tick + kiraan denai O(1))
    pub cached_settler_auras: Vec<u8>,
    pub aura_tick_counter: u32,
    pub struct_rev: u32,
    pub footpath_non_zero_count: i32,
    pub footpath_rev: u32,
    pub cached_village_house_flags: [u8; 64],
    pub cached_village_edu_bonus: [i32; 64],
    pub village_cache_struct_rev: u32,

    pub events: Vec<SimEventRecord>,
}

impl WorldState {
    pub fn new(
        config: SimConfig,
        total_sim_seconds: f64,
        current_year: i32,
        current_day: i32,
        current_season: u8,
        current_weather: u8,
        temperature_c: i32,
        civ_stage: u8,
        dynasty_number: i32,
        dynasty_start_year: i32,
        event_cooldown_days: i32,
        next_entity_id: i32,
        terrain: Vec<i8>,
        biomes: Vec<i8>,
        footpaths: Vec<i8>,
    ) -> Self {
        let grid_size = config.grid_size;
        let rng = FastRng::new(config.seed ^ 0x9E37_79B9_7F4A_7C15);
        let fp_nz = footpaths.iter().filter(|&&v| v > 1).count() as i32;
        let mut ws = Self {
            config,
            rng,
            terrain,
            biomes,
            footpaths,
            river_min_y: vec![(grid_size / 2) as i32; grid_size],
            river_max_y: vec![(grid_size / 2) as i32; grid_size],
            settlers: Vec::with_capacity(256),
            settler_id_to_idx: HashMap::with_capacity(256),
            resources: Vec::with_capacity(1024),
            structures: Vec::with_capacity(256),
            wildlife: Vec::with_capacity(64),
            villages: Vec::with_capacity(16),
            kingdoms: Vec::with_capacity(8),
            mystery_sites: Vec::with_capacity(8),
            predator_dens: Vec::with_capacity(8),
            wildfires: Vec::with_capacity(16),
            settler_grid: SpatialGrid::new(grid_size),
            resource_grid: SpatialGrid::new(grid_size),
            structure_grid: SpatialGrid::new(grid_size),
            wildlife_grid: SpatialGrid::new(grid_size),
            total_sim_seconds,
            current_year: current_year.max(1),
            current_day: current_day.max(1),
            time_of_day: ((total_sim_seconds % 60.0) / 60.0) as f32,
            current_season,
            current_weather,
            temperature_c,
            civ_stage,
            dynasty_number,
            dynasty_start_year,
            active_event: None,
            event_cooldown_days,
            event_pulse_accum: 0.0,
            next_entity_id: next_entity_id.max(1),
            total_births: 0,
            total_deaths: 0,
            recent_deaths_decade: 0,
            completed_bridge_ids: Vec::with_capacity(64),
            completed_bridge_crossings: Vec::with_capacity(8),
            has_any_jetty: false,
            first_discoveries_crafts_mask: 0,
            first_discoveries_structs_mask: 0,
            brain_cursor: 0,
            social_pulse_accum: 0.0,
            last_barter_sim_sec: HashMap::with_capacity(128),
            last_evaluated_year: current_year.max(1),
            dynasty_clan_id: 0,
            stage_decline_years: 0,
            headless_mode: false,
            cached_settler_auras: Vec::with_capacity(256),
            aura_tick_counter: 0,
            struct_rev: 1,
            footpath_non_zero_count: fp_nz,
            footpath_rev: 1,
            cached_village_house_flags: [0u8; 64],
            cached_village_edu_bonus: [0i32; 64],
            village_cache_struct_rev: 0,
            events: Vec::with_capacity(128),
        };
        ws.compute_river_bounds();
        ws
    }

    #[inline]
    pub fn allocate_id(&mut self) -> i32 {
        let id = self.next_entity_id;
        self.next_entity_id = self.next_entity_id.saturating_add(1);
        id
    }

    pub fn compute_river_bounds(&mut self) {
        let n = self.config.grid_size;
        let half = (n / 2) as i32;
        self.river_min_y.resize(n, half);
        self.river_max_y.resize(n, half);
        if n == 0 || self.terrain.len() < n * n {
            return;
        }
        for gx in 0..n {
            let mut min_y = n as i32;
            let mut max_y = -1i32;
            for gy in 0..n {
                if self.terrain[gy * n + gx] == 1 {
                    let yi = gy as i32;
                    if yi < min_y {
                        min_y = yi;
                    }
                    if yi > max_y {
                        max_y = yi;
                    }
                }
            }
            if max_y >= min_y {
                self.river_min_y[gx] = min_y;
                self.river_max_y[gx] = max_y;
            } else {
                self.river_min_y[gx] = half;
                self.river_max_y[gx] = half;
            }
        }
    }

    pub fn rebuild_settler_index(&mut self) {
        self.settler_id_to_idx.clear();
        for (idx, s) in self.settlers.iter().enumerate() {
            if s.is_alive {
                self.settler_id_to_idx.insert(s.id, idx);
            }
        }
    }

    pub fn rebuild_settler_grid(&mut self) {
        let settlers = &self.settlers;
        self.settler_grid.rebuild(settlers.len(), |i| {
            let s = &settlers[i];
            if s.is_alive {
                Some((s.x, s.y))
            } else {
                None
            }
        });
    }

    pub fn rebuild_resource_grid(&mut self) {
        let resources = &self.resources;
        self.resource_grid.rebuild(resources.len(), |i| {
            let r = &resources[i];
            if r.amount > 0 {
                Some((r.x, r.y))
            } else {
                None
            }
        });
    }

    pub fn rebuild_structure_grid(&mut self) {
        self.struct_rev = self.struct_rev.wrapping_add(1);
        let structures = &self.structures;
        self.structure_grid
            .rebuild(structures.len(), |i| Some((structures[i].x, structures[i].y)));
    }

    /// Kekalkan maksimum MAX_MAP_GRAVESTONES batu nisan fizikal paling baharu atas peta (rekod Tawarikh kekal penuh!).
    pub fn prune_excess_gravestones(&mut self) -> bool {
        let mut tomb_ids: Vec<i32> = Vec::new();
        for st in &self.structures {
            if st.struct_type == STRUCT_BATU_NISAN {
                tomb_ids.push(st.id);
            }
        }
        if tomb_ids.len() <= MAX_MAP_GRAVESTONES {
            return false;
        }
        tomb_ids.sort_unstable_by(|a, b| b.cmp(a));
        let cutoff_id = tomb_ids[MAX_MAP_GRAVESTONES - 1];
        let mut kept = 0usize;
        self.structures.retain(|st| {
            if st.struct_type != STRUCT_BATU_NISAN {
                return true;
            }
            if st.id >= cutoff_id && kept < MAX_MAP_GRAVESTONES {
                kept += 1;
                true
            } else {
                false
            }
        });
        self.struct_rev = self.struct_rev.wrapping_add(1);
        true
    }

    /// Cache rumah & bonus ilmu per kampung O(1) — hanya dikira semula bila struktur berubah.
    pub fn ensure_village_structure_cache(&mut self) {
        if self.village_cache_struct_rev == self.struct_rev {
            return;
        }
        self.cached_village_house_flags.fill(0);
        self.cached_village_edu_bonus.fill(0);
        for st in &self.structures {
            let slot = (st.village_id.max(0) as usize) & 63;
            match st.struct_type {
                STRUCT_RUMAH_AGAM | STRUCT_RUMAH_BATU => {
                    self.cached_village_house_flags[slot] |= 3;
                }
                STRUCT_PONDOK_KEKAL | STRUCT_PONDOK_DAUN => {
                    self.cached_village_house_flags[slot] |= 1;
                }
                STRUCT_MENARA_ILMU => {
                    self.cached_village_edu_bonus[slot] =
                        self.cached_village_edu_bonus[slot].max(8);
                }
                STRUCT_ISTANA_DIRAJA => {
                    self.cached_village_edu_bonus[slot] =
                        self.cached_village_edu_bonus[slot].max(6);
                }
                STRUCT_BALAI_AGUNG => {
                    self.cached_village_edu_bonus[slot] =
                        self.cached_village_edu_bonus[slot].max(4);
                }
                _ => {}
            }
        }
        self.village_cache_struct_rev = self.struct_rev;
    }

    pub fn rebuild_wildlife_grid(&mut self) {
        let wildlife = &self.wildlife;
        self.wildlife_grid.rebuild(wildlife.len(), |i| {
            let w = &wildlife[i];
            if w.health > 0.0 {
                Some((w.x, w.y))
            } else {
                None
            }
        });
    }

    pub fn rebuild_all_grids(&mut self) {
        self.rebuild_settler_index();
        self.rebuild_settler_grid();
        self.rebuild_resource_grid();
        self.rebuild_structure_grid();
        self.rebuild_wildlife_grid();
    }

    #[inline]
    pub fn is_water(&self, x: f32, y: f32) -> bool {
        let n = self.config.grid_size;
        if n == 0 || self.terrain.is_empty() {
            return false;
        }
        let max_idx = (n - 1) as i32;
        let gx = (x as i32).clamp(0, max_idx) as usize;
        let gy = (y as i32).clamp(0, max_idx) as usize;
        let idx = gy * n + gx;
        idx < self.terrain.len() && self.terrain[idx] == 1
    }

    #[inline]
    pub fn is_dry_land(&self, x: f32, y: f32) -> bool {
        !self.is_water(x, y)
    }

    #[inline]
    pub fn get_river_side(&self, x: f32, y: f32) -> i32 {
        let n = self.config.grid_size;
        if n == 0 || self.terrain.is_empty() {
            return 0;
        }
        if self.is_water(x, y) {
            return 0;
        }
        let gx = (x as i32).clamp(0, (n - 1) as i32) as usize;
        if gx >= self.river_min_y.len() {
            return 0;
        }
        if y < self.river_min_y[gx] as f32 {
            -1
        } else if y > self.river_max_y[gx] as f32 {
            1
        } else {
            0
        }
    }

    #[inline]
    pub fn get_biome_at(&self, x: f32, y: f32) -> u8 {
        let n = self.config.grid_size;
        if n == 0 || self.biomes.is_empty() {
            return BIOME_LEMBAH_SUBUR;
        }
        let max_idx = (n - 1) as i32;
        let gx = (x as i32).clamp(0, max_idx) as usize;
        let gy = (y as i32).clamp(0, max_idx) as usize;
        let idx = gy * n + gx;
        if idx < self.biomes.len() {
            (self.biomes[idx] as u8).min(3)
        } else {
            BIOME_LEMBAH_SUBUR
        }
    }

    #[inline]
    pub fn is_night(&self) -> bool {
        self.time_of_day >= 0.72 || self.time_of_day < 0.20
    }

    pub fn push_event(
        &mut self,
        code: i32,
        importance: i32,
        actor_id: i32,
        target_id: i32,
        extra1: i32,
        extra2: i32,
        x: f32,
        y: f32,
    ) {
        if self.headless_mode && importance < 5 {
            return;
        }
        if self.events.len() >= MAX_EVENT_QUEUE {
            self.events.remove(0);
        }
        self.events.push(SimEventRecord {
            year: self.current_year,
            day: self.current_day,
            code,
            importance,
            actor_id,
            target_id,
            extra1,
            extra2,
            x,
            y,
        });
    }

    /// Langkah persekitaran tulen dalam Rust (jam, musim, cuaca, kebakaran & peristiwa organik tanpa kunci tahun).
    pub fn step_environment(&mut self, dt: f32) {
        if dt <= 0.0 {
            return;
        }
        self.update_clock_and_weather(dt);
        self.update_active_world_event(dt);
        self.update_wildfires(dt);
    }

    /// Langkah ekonomi alam & struktur fizikal (Fasa R2 — sifar sihir bahan).
    pub fn step_economy(&mut self, dt: f32) {
        if dt <= 0.0 {
            return;
        }
        crate::economy::step_structures(self, dt);
        crate::economy::step_resources(self, dt);
    }

    /// Langkah penuh otak penduduk, 7 meter badan, aksi fizikal, hidupan liar & penerokaan tanpa GPS (Fasa R3).
    pub fn step_brain(&mut self, dt: f32) {
        if dt <= 0.0 {
            return;
        }
        crate::brain::step_brain_and_wildlife(self, dt);
    }

    /// Langkah sosial, genetik IQ, politik & evolusi tamadun dua hala (Fasa R4).
    pub fn step_social(&mut self, dt: f32) {
        if dt <= 0.0 {
            return;
        }
        crate::social::step_social_continuous(self, dt);
    }

    /// Satu tick lengkap 100% Pure Micro dalam Rust: persekitaran -> ekonomi -> otak/aksi -> sosial/politik!
    pub fn step_full_tick(&mut self, dt: f32) {
        if dt <= 0.0 {
            return;
        }
        self.step_environment(dt);
        self.step_economy(dt);
        self.step_brain(dt);
        self.step_social(dt);
    }

    fn update_clock_and_weather(&mut self, dt: f32) {
        self.total_sim_seconds += dt as f64;
        let total_days = (self.total_sim_seconds / 60.0) as i32;
        self.time_of_day = ((self.total_sim_seconds % 60.0) / 60.0) as f32;

        let days_per_year = self.config.days_per_year.max(1);
        let new_year = (total_days / days_per_year) + 1;
        let new_day = (total_days % days_per_year) + 1;

        if new_day != self.current_day || new_year != self.current_year {
            self.current_day = new_day;
            if new_year != self.current_year {
                self.current_year = new_year;
                let half = (self.config.grid_size as f32) * 0.5;
                self.push_event(
                    SIM_EV_NEW_YEAR,
                    5,
                    -1,
                    -1,
                    self.current_year,
                    self.living_population() as i32,
                    half,
                    half,
                );
            }

            let prev_season = self.current_season;
            let season_len = (days_per_year / 4).max(1);
            self.current_season = match (self.current_day - 1) / season_len {
                0 => SEASON_SUBUR,
                1 => SEASON_KEMARAU,
                2 => SEASON_MONSUN,
                _ => SEASON_DINGIN,
            };

            if prev_season == SEASON_KEMARAU && self.current_season != SEASON_KEMARAU {
                let half = (self.config.grid_size as f32) * 0.5;
                self.push_event(
                    SIM_EV_SEASON_DROUGHT_ENDED,
                    6,
                    -1,
                    -1,
                    self.current_season as i32,
                    0,
                    half,
                    half,
                );
            }

            self.roll_daily_weather();
        }
    }

    fn roll_daily_weather(&mut self) {
        let roll = self.rng.next_i32(100);
        self.current_weather = match self.config.weather_preset {
            WEATHER_PRESET_TROPIKA => {
                if roll < 20 {
                    WEATHER_HUJAN
                } else {
                    WEATHER_CERAH
                }
            }
            WEATHER_PRESET_BERMUSIM => match self.current_season {
                SEASON_SUBUR => {
                    if roll < 25 {
                        WEATHER_HUJAN
                    } else {
                        WEATHER_CERAH
                    }
                }
                SEASON_KEMARAU => {
                    if roll < 65 {
                        WEATHER_KEMARAU_TERIK
                    } else {
                        WEATHER_BERANGIN
                    }
                }
                SEASON_MONSUN => {
                    if roll < 70 {
                        WEATHER_HUJAN
                    } else {
                        WEATHER_BERANGIN
                    }
                }
                _ => {
                    if roll < 55 {
                        WEATHER_MALAM_DINGIN
                    } else {
                        WEATHER_BERANGIN
                    }
                }
            },
            _ => match self.current_season {
                SEASON_KEMARAU => WEATHER_KEMARAU_TERIK,
                SEASON_MONSUN => WEATHER_HUJAN,
                SEASON_DINGIN => WEATHER_MALAM_DINGIN,
                _ => {
                    if roll < 40 {
                        WEATHER_HUJAN
                    } else {
                        WEATHER_BERANGIN
                    }
                }
            },
        };

        let base_temp = match self.current_weather {
            WEATHER_KEMARAU_TERIK => 38,
            WEATHER_HUJAN => 22,
            WEATHER_MALAM_DINGIN => 15,
            WEATHER_BERANGIN => 25,
            _ => 30,
        };
        self.temperature_c = if self.is_night() {
            base_temp - 6
        } else {
            base_temp
        };

        // Kebakaran padang organik (TIADA kunci currentYear >= 3; bergantung sepenuhnya pada cuaca kering & bahan api sebenar)
        if self.current_weather == WEATHER_KEMARAU_TERIK
            && self.wildfires.len() < 4
            && self.rng.next_i32(100) < 13
        {
            if let Some((fx, fy)) = self.pick_random_dry_fuel_spot() {
                let fid = self.allocate_id();
                self.wildfires.push(FireSpotState {
                    id: fid,
                    x: fx,
                    y: fy,
                    intensity: 100.0,
                    life_sec: 34.0,
                });
                self.push_event(SIM_EV_WILDFIRE_STARTED, 7, fid, -1, 0, 0, fx, fy);
            }
        } else if self.current_weather == WEATHER_HUJAN && !self.wildfires.is_empty() {
            self.wildfires.clear();
            let half = (self.config.grid_size as f32) * 0.5;
            self.push_event(SIM_EV_WILDFIRE_EXTINGUISHED, 5, -1, -1, 0, 0, half, half);
        }

        // Peristiwa organik tanpa kunci tahun (hanya berdasarkan keadaan fizikal dunia)
        if self.active_event.is_none() {
            if self.event_cooldown_days > 0 {
                self.event_cooldown_days -= 1;
            } else {
                self.try_trigger_organic_world_event();
            }
        }
    }

    fn pick_random_dry_fuel_spot(&mut self) -> Option<(f32, f32)> {
        if self.resources.is_empty() {
            return None;
        }
        let n = self.resources.len();
        let start = self.rng.next_usize(n);
        let probes = n.min(48);
        for step in 0..probes {
            let r = &self.resources[(start + step) % n];
            if r.amount > 0 && (r.res_type == RES_RUMPUT_KERING || r.res_type == RES_POKOK_BALAK) {
                return Some((r.x, r.y));
            }
        }
        None
    }

    fn living_population(&self) -> usize {
        self.settlers.iter().filter(|s| s.is_alive).count()
    }

    fn try_trigger_organic_world_event(&mut self) {
        let base_chance = match self.config.weather_preset {
            WEATHER_PRESET_EKSTREM => 15,
            WEATHER_PRESET_BERMUSIM => 10,
            _ => 8,
        };
        if self.rng.next_i32(100) >= base_chance {
            return;
        }

        let mut pool: [(u8, i32); EVENT_COUNT] = [(0, 0); EVENT_COUNT];
        let mut p_len = 0usize;

        // Calon rahmat organik (Fasa R7: peristiwa hantu pengembara dibuang daripada cabutan rawak)
        if self.current_season == SEASON_SUBUR || self.current_season == SEASON_MONSUN {
            pool[p_len] = (EVENT_MUSIM_BUAH, 24);
            p_len += 1;
        }
        pool[p_len] = (EVENT_HUJAN_METEOR, 18);
        p_len += 1;

        let sick_count = self
            .settlers
            .iter()
            .filter(|s| s.is_alive && (s.ailment != AILMENT_NONE || s.health < 70.0))
            .count();
        let heal_w = if sick_count >= 2 || self.current_season == SEASON_KEMARAU {
            26
        } else {
            12
        };
        pool[p_len] = (EVENT_HUJAN_PENAWAR, heal_w);
        p_len += 1;

        // Calon bencana organik (TIADA kunci tahun tetap — bergantung pada musim, cuaca & keadaan fizikal)
        let disaster_mult = if self.config.weather_preset == WEATHER_PRESET_EKSTREM {
            2
        } else {
            1
        };
        if self.current_weather == WEATHER_HUJAN || self.current_season == SEASON_MONSUN {
            pool[p_len] = (EVENT_BANJIR_KILAT, 16 * disaster_mult);
            p_len += 1;
        }
        if self.current_weather == WEATHER_BERANGIN || self.current_weather == WEATHER_HUJAN {
            pool[p_len] = (EVENT_RIBUT_TAUFAN, 15 * disaster_mult);
            p_len += 1;
        }
        pool[p_len] = (EVENT_GEMPA_BUMI, 9 * disaster_mult);
        p_len += 1;
        if self.current_season == SEASON_KEMARAU || self.current_weather == WEATHER_KEMARAU_TERIK {
            pool[p_len] = (EVENT_SERANGAN_BELALANG, 16 * disaster_mult);
            p_len += 1;
        }

        if p_len == 0 {
            return;
        }
        let total_w: i32 = pool[..p_len].iter().map(|&(_, w)| w).sum();
        if total_w <= 0 {
            return;
        }
        let mut roll = self.rng.next_i32(total_w);
        let mut chosen = pool[0].0;
        for &(ev_type, w) in &pool[..p_len] {
            roll -= w;
            if roll < 0 {
                chosen = ev_type;
                break;
            }
        }
        self.trigger_world_event(chosen);
    }

    fn trigger_world_event(&mut self, ev_type: u8) {
        let half = (self.config.grid_size as f32) * 0.5;
        let (ex, ey) = if !self.villages.is_empty() {
            let v_idx = self.rng.next_usize(self.villages.len());
            (self.villages[v_idx].center_x, self.villages[v_idx].center_y)
        } else {
            (half, half)
        };

        let duration = match ev_type {
            EVENT_GEMPA_BUMI => 18.0,
            EVENT_HUJAN_PENAWAR => 30.0,
            EVENT_HUJAN_METEOR => 42.0,
            EVENT_BANJIR_KILAT => 48.0,
            EVENT_RIBUT_TAUFAN => 45.0,
            EVENT_SERANGAN_BELALANG => 45.0,
            EVENT_MUSIM_BUAH => 55.0,
            _ => 26.0,
        };

        let max_c = (self.config.grid_size as f32) - 6.0;
        let mut final_x = ex;
        let mut final_y = ey;

        match ev_type {
            EVENT_BANJIR_KILAT => {
                self.current_weather = WEATHER_HUJAN;
                self.wildfires.clear();
                let n = self.config.grid_size;
                for st in &mut self.structures {
                    if st.struct_type == STRUCT_PETAK_TANAMAN {
                        st.crop_progress = (st.crop_progress * 0.72).max(0.0);
                    } else if st.struct_type == STRUCT_PONDOK_DAUN && n > 0 {
                        let gx = (st.x as i32).clamp(0, (n - 1) as i32) as usize;
                        let gy = (st.y as i32).clamp(0, (n - 1) as i32) as usize;
                        if gy * n + gx < self.terrain.len() && self.terrain[gy * n + gx] == 2 {
                            st.durability -= 26.0;
                        }
                    }
                }
            }
            EVENT_RIBUT_TAUFAN => {
                self.current_weather = WEATHER_BERANGIN;
                for st in &mut self.structures {
                    match st.struct_type {
                        STRUCT_UNGGUN_API => st.fuel = (st.fuel - 35.0).max(5.0),
                        STRUCT_PONDOK_DAUN => st.durability -= 22.0,
                        STRUCT_PAGAR_KAYU => st.durability -= 16.0,
                        _ => {}
                    }
                }
            }
            EVENT_GEMPA_BUMI => {
                final_x = (ex + (self.rng.next_f32() - 0.5) * 24.0).clamp(8.0, max_c.max(8.0));
                final_y = (ey + (self.rng.next_f32() - 0.5) * 24.0).clamp(8.0, max_c.max(8.0));
                let r2 = 28.0 * 28.0;
                for st in &mut self.structures {
                    let dx = st.x - final_x;
                    let dy = st.y - final_y;
                    if dx * dx + dy * dy <= r2 {
                        if matches!(
                            st.struct_type,
                            STRUCT_BATU_NISAN | STRUCT_PERIGI | STRUCT_UNGGUN_API
                        ) {
                            continue;
                        }
                        if is_fireproof_structure(st.struct_type) {
                            st.durability -= 6.0;
                        } else {
                            st.durability -= 26.0;
                        }
                    }
                }
                let mut added_nodes = false;
                for _ in 0..3 {
                    let rx = (final_x + (self.rng.next_f32() - 0.5) * 14.0).clamp(4.0, max_c.max(4.0));
                    let ry = (final_y + (self.rng.next_f32() - 0.5) * 14.0).clamp(4.0, max_c.max(4.0));
                    if !self.is_water(rx, ry) {
                        let r_type = if self.rng.next_bool() {
                            RES_BATU_BULAT
                        } else {
                            RES_BATU_TAJAM
                        };
                        let rid = self.allocate_id();
                        self.resources.push(ResourceState {
                            id: rid,
                            res_type: r_type,
                            x: rx,
                            y: ry,
                            amount: 5,
                            max_amount: 5,
                            regrow_timer: 0.0,
                        });
                        added_nodes = true;
                    }
                }
                if added_nodes {
                    self.rebuild_resource_grid();
                }
            }
            EVENT_SERANGAN_BELALANG => {
                for st in &mut self.structures {
                    if st.struct_type == STRUCT_PETAK_TANAMAN {
                        st.crop_progress = (st.crop_progress * 0.55).max(0.0);
                    }
                }
                for node in &mut self.resources {
                    if node.res_type == RES_SEMAK_BUAH
                        && node.amount > 1
                        && self.rng.next_i32(100) < 45
                    {
                        node.amount = (node.amount - 2).max(1);
                    }
                }
            }
            EVENT_MUSIM_BUAH => {
                for node in &mut self.resources {
                    if node.res_type == RES_SEMAK_BUAH || node.res_type == RES_HERBA {
                        node.amount = node.max_amount;
                    }
                }
                let mut added_nodes = false;
                for idx in 0..3 {
                    let bx = (ex + (self.rng.next_f32() - 0.5) * 28.0).clamp(5.0, max_c.max(5.0));
                    let by = (ey + (self.rng.next_f32() - 0.5) * 28.0).clamp(5.0, max_c.max(5.0));
                    if !self.is_water(bx, by) {
                        let r_type = if idx < 2 { RES_SEMAK_BUAH } else { RES_HERBA };
                        let rid = self.allocate_id();
                        self.resources.push(ResourceState {
                            id: rid,
                            res_type: r_type,
                            x: bx,
                            y: by,
                            amount: 4,
                            max_amount: 4,
                            regrow_timer: 0.0,
                        });
                        added_nodes = true;
                    }
                }
                if added_nodes {
                    self.rebuild_resource_grid();
                }
                for s in &mut self.settlers {
                    if s.is_alive {
                        s.morale = (s.morale + 12.0).min(100.0);
                    }
                }
            }
            EVENT_HUJAN_METEOR => {
                for s in &mut self.settlers {
                    if s.is_alive {
                        s.morale = (s.morale + 18.0).min(100.0);
                        s.curiosity = (s.curiosity + 16.0).min(100.0);
                    }
                }
                let mut added_nodes = false;
                for idx in 0..3 {
                    let mx = (ex + (self.rng.next_f32() - 0.5) * 24.0).clamp(5.0, max_c.max(5.0));
                    let my = (ey + (self.rng.next_f32() - 0.5) * 24.0).clamp(5.0, max_c.max(5.0));
                    if !self.is_water(mx, my) {
                        let r_type = if idx == 0 {
                            RES_BIJIH_LOGAM
                        } else {
                            RES_BATU_BULAT
                        };
                        let rid = self.allocate_id();
                        self.resources.push(ResourceState {
                            id: rid,
                            res_type: r_type,
                            x: mx,
                            y: my,
                            amount: 6,
                            max_amount: 6,
                            regrow_timer: 0.0,
                        });
                        added_nodes = true;
                    }
                }
                if added_nodes {
                    self.rebuild_resource_grid();
                }
            }
            EVENT_HUJAN_PENAWAR => {
                for s in &mut self.settlers {
                    if !s.is_alive {
                        continue;
                    }
                    s.health = (s.health + 28.0).min(100.0);
                    s.thirst = (s.thirst - 35.0).max(0.0);
                    s.morale = (s.morale + 16.0).min(100.0);
                    if s.ailment != AILMENT_NONE {
                        s.ailment = AILMENT_NONE;
                        s.ailment_severity = 0.0;
                    }
                }
            }
            _ => {}
        }

        self.active_event = Some(ActiveEventState {
            event_type: ev_type,
            remaining_sec: duration,
            max_duration_sec: duration,
            epicentre_x: final_x,
            epicentre_y: final_y,
        });
        self.event_cooldown_days = 9 + self.rng.next_i32(8);
        self.push_event(
            SIM_EV_WORLD_EVENT_STARTED,
            8,
            -1,
            -1,
            ev_type as i32,
            0,
            final_x,
            final_y,
        );
    }

    fn update_active_world_event(&mut self, dt: f32) {
        let mut ended: Option<(u8, f32, f32)> = None;
        let mut pulse_type: Option<u8> = None;

        if let Some(ev) = self.active_event.as_mut() {
            ev.remaining_sec -= dt;
            self.event_pulse_accum += dt;
            if self.event_pulse_accum >= 3.5 {
                self.event_pulse_accum = 0.0;
                pulse_type = Some(ev.event_type);
            }
            if ev.remaining_sec <= 0.0 {
                ended = Some((ev.event_type, ev.epicentre_x, ev.epicentre_y));
            }
        }

        if let Some(ev_t) = pulse_type {
            match ev_t {
                EVENT_RIBUT_TAUFAN => {
                    for st in &mut self.structures {
                        if st.struct_type == STRUCT_UNGGUN_API {
                            st.fuel = (st.fuel - 5.0).max(0.0);
                        } else if st.struct_type == STRUCT_PONDOK_DAUN {
                            st.durability -= 2.5;
                        }
                    }
                }
                EVENT_SERANGAN_BELALANG => {
                    for st in &mut self.structures {
                        if st.struct_type == STRUCT_PETAK_TANAMAN {
                            st.crop_progress = (st.crop_progress - 6.0).max(0.0);
                        }
                    }
                }
                EVENT_HUJAN_PENAWAR => {
                    for s in &mut self.settlers {
                        if s.is_alive {
                            s.health = (s.health + 3.0).min(100.0);
                        }
                    }
                }
                EVENT_MUSIM_BUAH => {
                    for st in &mut self.structures {
                        if st.struct_type == STRUCT_PETAK_TANAMAN {
                            st.crop_progress = (st.crop_progress + 8.0).min(100.0);
                        } else if st.struct_type == STRUCT_SEMAIAN_POKOK {
                            st.crop_progress = (st.crop_progress + 2.5).min(100.0);
                        }
                    }
                }
                _ => {}
            }
        }

        if let Some((ev_t, ex, ey)) = ended {
            self.active_event = None;
            self.push_event(SIM_EV_WORLD_EVENT_ENDED, 4, -1, -1, ev_t as i32, 0, ex, ey);
        }
    }

    fn update_wildfires(&mut self, dt: f32) {
        if self.wildfires.is_empty() {
            return;
        }
        let weather = self.current_weather;
        let max_c = (self.config.grid_size as f32) - 5.0;
        let mut new_sparks: Vec<FireSpotState> = Vec::new();
        let mut alive_fires: Vec<FireSpotState> = Vec::with_capacity(self.wildfires.len());

        let fire_count_before = self.wildfires.len();
        let mut burned_structs: Vec<usize> = Vec::new();
        let mut burned_settlers: Vec<usize> = Vec::new();

        for idx in 0..fire_count_before {
            let mut fire = self.wildfires[idx].clone();
            fire.life_sec -= dt * if weather == WEATHER_HUJAN { 8.0 } else { 1.0 };
            if fire.life_sec <= 0.0 {
                continue;
            }

            if weather == WEATHER_KEMARAU_TERIK
                && alive_fires.len() + new_sparks.len() < 10
                && self.rng.next_f32() < 0.015 * dt
            {
                let nx = (fire.x + (self.rng.next_f32() - 0.5) * 8.0).clamp(4.0, max_c.max(4.0));
                let ny = (fire.y + (self.rng.next_f32() - 0.5) * 8.0).clamp(4.0, max_c.max(4.0));
                if !self.is_water(nx, ny) {
                    let fid = self.allocate_id();
                    new_sparks.push(FireSpotState {
                        id: fid,
                        x: nx,
                        y: ny,
                        intensity: 85.0,
                        life_sec: 22.0,
                    });
                }
            }

            let fx = fire.x;
            let fy = fire.y;
            let structures = &self.structures;
            self.structure_grid.for_each_in_radius(fx, fy, 3.6, |s_idx| {
                let st = &structures[s_idx];
                if !is_fireproof_structure(st.struct_type) {
                    let dx = st.x - fx;
                    let dy = st.y - fy;
                    if dx * dx + dy * dy < 12.25 {
                        burned_structs.push(s_idx);
                    }
                }
                true
            });

            let settlers = &self.settlers;
            self.settler_grid.for_each_in_radius(fx, fy, 2.3, |p_idx| {
                let s = &settlers[p_idx];
                if s.is_alive {
                    let dx = s.x - fx;
                    let dy = s.y - fy;
                    if dx * dx + dy * dy < 4.84 {
                        burned_settlers.push(p_idx);
                    }
                }
                true
            });

            alive_fires.push(fire);
        }

        for s_idx in burned_structs {
            if s_idx < self.structures.len() {
                self.structures[s_idx].durability -= 12.0 * dt;
            }
        }
        for p_idx in burned_settlers {
            if p_idx < self.settlers.len() && self.settlers[p_idx].is_alive {
                self.settlers[p_idx].health = (self.settlers[p_idx].health - 10.0 * dt).max(0.0);
                self.settlers[p_idx].cause_of_death_code = DEATH_WILDFIRE;
            }
        }

        alive_fires.extend(new_sparks);
        self.wildfires = alive_fires;
    }
}
