#![allow(dead_code)]

pub const ITEM_COUNT: usize = 29;
pub const FLASK_MAX_WATER: u8 = 3;
pub const RESOURCE_COUNT: usize = 10;
pub const STRUCT_COUNT: usize = 25;
pub const ACTION_COUNT: usize = 26;
pub const TRAIT_COUNT: usize = 9;
pub const SEASON_COUNT: usize = 4;
pub const WEATHER_COUNT: usize = 5;
pub const EVENT_COUNT: usize = 9;
pub const STAGE_COUNT: usize = 10;
pub const BIOME_COUNT: usize = 4;
pub const AILMENT_COUNT: usize = 4;
pub const WILDLIFE_COUNT: usize = 4;
pub const MYSTERY_COUNT: usize = 4;

// Gender ordinals (Entities.kt)
pub const GENDER_LELAKI: u8 = 0;
pub const GENDER_PEREMPUAN: u8 = 1;

// Trait bit indices (Entities.kt)
pub const TRAIT_RAJIN: u8 = 0;
pub const TRAIT_PEMURAH: u8 = 1;
pub const TRAIT_PENYAYANG: u8 = 2;
pub const TRAIT_BERANI: u8 = 3;
pub const TRAIT_PEMALAS: u8 = 4;
pub const TRAIT_TAMAK: u8 = 5;
pub const TRAIT_PENAKUT: u8 = 6;
pub const TRAIT_AGRESIF: u8 = 7;
pub const TRAIT_INGIN_TAHU: u8 = 8;

// Ailment ordinals
pub const AILMENT_NONE: u8 = 0;
pub const AILMENT_LUKA_BERDARAH: u8 = 1;
pub const AILMENT_JANGKITAN: u8 = 2;
pub const AILMENT_BISA_ULAR: u8 = 3;

// Season ordinals
pub const SEASON_SUBUR: u8 = 0;
pub const SEASON_KEMARAU: u8 = 1;
pub const SEASON_MONSUN: u8 = 2;
pub const SEASON_DINGIN: u8 = 3;

// Weather ordinals
pub const WEATHER_CERAH: u8 = 0;
pub const WEATHER_BERANGIN: u8 = 1;
pub const WEATHER_HUJAN: u8 = 2;
pub const WEATHER_KEMARAU_TERIK: u8 = 3;
pub const WEATHER_MALAM_DINGIN: u8 = 4;

// WeatherPreset ordinals (WorldConfig.kt)
pub const WEATHER_PRESET_TROPIKA: u8 = 0;
pub const WEATHER_PRESET_BERMUSIM: u8 = 1;
pub const WEATHER_PRESET_EKSTREM: u8 = 2;

// WildlifePreset ordinals
pub const WILDLIFE_PRESET_JINAK: u8 = 0;
pub const WILDLIFE_PRESET_SEIMBANG: u8 = 1;
pub const WILDLIFE_PRESET_GANAS: u8 = 2;

// Biome ordinals
pub const BIOME_LEMBAH_SUBUR: u8 = 0;
pub const BIOME_BUKIT_BERBATU: u8 = 1;
pub const BIOME_HUTAN_RIMBA: u8 = 2;
pub const BIOME_PADANG_BURUAN: u8 = 3;

// CivStage ordinals (0..9)
pub const STAGE_NOMAD: u8 = 0;
pub const STAGE_KAMPUNG: u8 = 1;
pub const STAGE_TUKANG: u8 = 2;
pub const STAGE_PEKAN: u8 = 3;
pub const STAGE_PERSEKUTUAN: u8 = 4;
pub const STAGE_ZAMAN_GANGSA: u8 = 5;
pub const STAGE_KERAJAAN_BERDAULAT: u8 = 6;
pub const STAGE_ZAMAN_BESI: u8 = 7;
pub const STAGE_EMPAYAR_NUSANTARA: u8 = 8;
pub const STAGE_ERA_DINASTI: u8 = 9;

// ResourceType ordinals (0..9)
pub const RES_POKOK_BALAK: u8 = 0;
pub const RES_RANTING: u8 = 1;
pub const RES_SEMAK_BUAH: u8 = 2;
pub const RES_BATU_TAJAM: u8 = 3;
pub const RES_BATU_BULAT: u8 = 4;
pub const RES_TANAH_LIAT: u8 = 5;
pub const RES_ROTAN: u8 = 6;
pub const RES_HERBA: u8 = 7;
pub const RES_RUMPUT_KERING: u8 = 8;
pub const RES_BIJIH_LOGAM: u8 = 9;

// ItemType ordinals (0..28)
pub const ITEM_KAYU: usize = 0;
pub const ITEM_RANTING: usize = 1;
pub const ITEM_DEDAUN: usize = 2;
pub const ITEM_ROTAN: usize = 3;
pub const ITEM_RUMPUT_KERING: usize = 4;
pub const ITEM_BUAH: usize = 5;
pub const ITEM_DAGING_MENTAH: usize = 6;
pub const ITEM_DAGING_SALAI: usize = 7;
pub const ITEM_HERBA: usize = 8;
pub const ITEM_BATU_TAJAM: usize = 9;
pub const ITEM_BATU_BULAT: usize = 10;
pub const ITEM_TANAH_LIAT: usize = 11;
pub const ITEM_KULIT: usize = 12;
pub const ITEM_TULANG: usize = 13;
pub const ITEM_BENIH: usize = 14;
pub const ITEM_ANAK_POKOK: usize = 15;
pub const ITEM_KAPAK_BATU: usize = 16;
pub const ITEM_LEMBING: usize = 17;
pub const ITEM_PISAU_BATU: usize = 18;
pub const ITEM_TUKUL_BATU: usize = 19;
pub const ITEM_OBOR_API: usize = 20;
pub const ITEM_PERIUK_TANAH: usize = 21;
pub const ITEM_KENDI_AIR: usize = 22;
pub const ITEM_PAKAIAN_KULIT: usize = 23;
pub const ITEM_CANGKUL: usize = 24;
pub const ITEM_BIJIH_LOGAM: usize = 25;
pub const ITEM_ALAT_GANGSA: usize = 26;
pub const ITEM_PERAHU_KAYU: usize = 27;
pub const ITEM_SENJATA_BESI: usize = 28;

// StructureType ordinals (0..24)
pub const STRUCT_UNGGUN_API: u8 = 0;
pub const STRUCT_PONDOK_DAUN: u8 = 1;
pub const STRUCT_PONDOK_KEKAL: u8 = 2;
pub const STRUCT_RAK_SALAI: u8 = 3;
pub const STRUCT_PERIGI: u8 = 4;
pub const STRUCT_PETAK_TANAMAN: u8 = 5;
pub const STRUCT_SEMAIAN_POKOK: u8 = 6;
pub const STRUCT_PAGAR_KAYU: u8 = 7;
pub const STRUCT_JAMBATAN_KAYU: u8 = 8;
pub const STRUCT_BENGKEL_TUKANG: u8 = 9;
pub const STRUCT_BATU_NISAN: u8 = 10;
pub const STRUCT_RUMAH_BATU: u8 = 11;
pub const STRUCT_RUMAH_AGAM: u8 = 12;
pub const STRUCT_JELAPANG: u8 = 13;
pub const STRUCT_RUMAH_UBAT: u8 = 14;
pub const STRUCT_PASAR_BARTER: u8 = 15;
pub const STRUCT_MENARA_KAWAL: u8 = 16;
pub const STRUCT_BALAI_AGUNG: u8 = 17;
pub const STRUCT_JETI_KAYU: u8 = 18;
pub const STRUCT_PONDOK_SINGGAH: u8 = 19;
pub const STRUCT_RELAU_GANGSA: u8 = 20;
pub const STRUCT_ISTANA_DIRAJA: u8 = 21;
pub const STRUCT_KOTA_KUBU: u8 = 22;
pub const STRUCT_MENARA_ILMU: u8 = 23;
pub const STRUCT_MONUMEN_DINASTI: u8 = 24;

// ActionType ordinals (0..25)
pub const ACT_IDLE: u8 = 0;
pub const ACT_CARI_AIR: u8 = 1;
pub const ACT_CARI_MAKAN: u8 = 2;
pub const ACT_TEBANG_KAYU: u8 = 3;
pub const ACT_KUTIP_SUMBER: u8 = 4;
pub const ACT_MEMBURU: u8 = 5;
pub const ACT_CIPTA_ALAT: u8 = 6;
pub const ACT_BINA: u8 = 7;
pub const ACT_TIDUR: u8 = 8;
pub const ACT_PANAS_BADAN: u8 = 9;
pub const ACT_RAWAT_DIRI: u8 = 10;
pub const ACT_RAWAT_RAKAN: u8 = 11;
pub const ACT_TANAM_TUAI: u8 = 12;
pub const ACT_BARTER: u8 = 13;
pub const ACT_KARAVAN: u8 = 14;
pub const ACT_BERPESTA: u8 = 15;
pub const ACT_ZIARAH: u8 = 16;
pub const ACT_HIJRAH: u8 = 17;
pub const ACT_SERBU: u8 = 18;
pub const ACT_BERSOSIAL: u8 = 19;
pub const ACT_MERANTAU: u8 = 20;
pub const ACT_JAGA_ANAK: u8 = 21;
pub const ACT_LINDUNG: u8 = 22;
pub const ACT_LARI: u8 = 23;
pub const ACT_EKSPEDISI: u8 = 24;
pub const ACT_SERANG_SARANG: u8 = 25;

// WildlifeKind ordinals (0..3)
pub const WILD_ARNAB: u8 = 0;
pub const WILD_RUSA: u8 = 1;
pub const WILD_BABI_HUTAN: u8 = 2;
pub const WILD_PEMANGSA_MALAM: u8 = 3;

// WorldEventType ordinals (0..8)
pub const EVENT_BANJIR_KILAT: u8 = 0;
pub const EVENT_RIBUT_TAUFAN: u8 = 1;
pub const EVENT_GEMPA_BUMI: u8 = 2;
pub const EVENT_SERANGAN_BELALANG: u8 = 3;
pub const EVENT_MUSIM_BUAH: u8 = 4;
pub const EVENT_HUJAN_METEOR: u8 = 5;
pub const EVENT_PENGEMBARA_BIJAK: u8 = 6;
pub const EVENT_HUJAN_PENAWAR: u8 = 7;
pub const EVENT_NOMAD_ASING: u8 = 8;

// Cause of death numeric codes
pub const DEATH_UNKNOWN: u8 = 0;
pub const DEATH_STARVATION: u8 = 1;
pub const DEATH_THIRST: u8 = 2;
pub const DEATH_HYPOTHERMIA: u8 = 3;
pub const DEATH_OLD_AGE: u8 = 4;
pub const DEATH_WILDFIRE: u8 = 5;
pub const DEATH_PREDATOR: u8 = 6;
pub const DEATH_AILMENT_BLEED: u8 = 7;
pub const DEATH_AILMENT_INFECT: u8 = 8;
pub const DEATH_AILMENT_VENOM: u8 = 9;
pub const DEATH_COMBAT: u8 = 10;

// Numeric event codes returned to Kotlin for Tawarikh formatting (zero Strings in Rust!)
pub const SIM_EV_NEW_YEAR: i32 = 1;
pub const SIM_EV_WILDFIRE_STARTED: i32 = 2;
pub const SIM_EV_WILDFIRE_EXTINGUISHED: i32 = 3;
pub const SIM_EV_WORLD_EVENT_STARTED: i32 = 4;
pub const SIM_EV_WORLD_EVENT_ENDED: i32 = 5;
pub const SIM_EV_SEASON_DROUGHT_ENDED: i32 = 6;
pub const SIM_EV_CRAFT_DISCOVERED: i32 = 7;
pub const SIM_EV_STRUCT_BUILT: i32 = 8;
pub const SIM_EV_SETTLER_BORN: i32 = 9;
pub const SIM_EV_SETTLER_DIED: i32 = 10;
pub const SIM_EV_STAGE_CHANGED: i32 = 11;
pub const SIM_EV_STRUCT_UPGRADED: i32 = 12;
pub const SIM_EV_STRUCT_COLLAPSED: i32 = 13;
pub const SIM_EV_SAPLING_MATURED: i32 = 14;
pub const SIM_EV_BRIDGE_COMPLETED: i32 = 15;
pub const SIM_EV_RESOURCE_HARVESTED: i32 = 16;
pub const SIM_EV_MYSTERY_SPOTTED: i32 = 17;
pub const SIM_EV_MYSTERY_DISCOVERED: i32 = 18;
pub const SIM_EV_DEN_SPOTTED: i32 = 19;
pub const SIM_EV_DEN_DESTROYED: i32 = 20;
pub const SIM_EV_PREDATOR_SLAIN: i32 = 21;
pub const SIM_EV_PREDATOR_REPELLED: i32 = 22;
pub const SIM_EV_PREY_HUNTED: i32 = 23;
pub const SIM_EV_SETTLER_HEALED: i32 = 24;
pub const SIM_EV_SNAKE_BITE: i32 = 25;
pub const SIM_EV_CROP_HARVESTED: i32 = 26;
pub const SIM_EV_CRAFT_LEARNED: i32 = 27;
pub const SIM_EV_MARRIAGE: i32 = 28;
pub const SIM_EV_CROSS_VILLAGE_MARRIAGE: i32 = 29;
pub const SIM_EV_CHIEF_ELECTED: i32 = 30;
pub const SIM_EV_BARTER: i32 = 31;
pub const SIM_EV_MIGRATION_STARTED: i32 = 32;
pub const SIM_EV_CARAVAN_STARTED: i32 = 33;
pub const SIM_EV_CARAVAN_ARRIVED: i32 = 34;
pub const SIM_EV_INHERITANCE: i32 = 35;
pub const SIM_EV_CONTAGION: i32 = 36;
pub const SIM_EV_RAID_STARTED: i32 = 37;
pub const SIM_EV_RAID_BATTLE: i32 = 38;
pub const SIM_EV_RAID_STOLEN: i32 = 39;
pub const SIM_EV_KINGDOM_FOUNDED: i32 = 40;
pub const SIM_EV_KINGDOM_JOINED: i32 = 41;
pub const SIM_EV_CAPITAL_SHIFTED: i32 = 42;
pub const SIM_EV_FESTIVAL_STARTED: i32 = 43;
pub const SIM_EV_DYNASTY_CHANGED: i32 = 44;
pub const SIM_EV_STAGE_COLLAPSED: i32 = 45;

#[inline]
pub fn is_fireproof_structure(struct_type: u8) -> bool {
    matches!(
        struct_type,
        STRUCT_UNGGUN_API
            | STRUCT_PERIGI
            | STRUCT_BATU_NISAN
            | STRUCT_RUMAH_BATU
            | STRUCT_RUMAH_AGAM
            | STRUCT_MENARA_KAWAL
            | STRUCT_BALAI_AGUNG
            | STRUCT_RELAU_GANGSA
            | STRUCT_ISTANA_DIRAJA
            | STRUCT_KOTA_KUBU
            | STRUCT_MENARA_ILMU
            | STRUCT_MONUMEN_DINASTI
    )
}

#[derive(Clone, Debug)]
pub struct FastRng {
    state: u64,
    has_spare_gaussian: bool,
    spare_gaussian: f64,
}

impl FastRng {
    pub fn new(seed: u64) -> Self {
        Self {
            state: if seed == 0 {
                0x5E37_79B9_7F4A_7C15
            } else {
                seed
            },
            has_spare_gaussian: false,
            spare_gaussian: 0.0,
        }
    }

    #[inline]
    pub fn next_u64(&mut self) -> u64 {
        let mut x = self.state;
        x ^= x >> 12;
        x ^= x << 25;
        x ^= x >> 27;
        self.state = x;
        x.wrapping_mul(0x2545_F491_4F6C_DD1D)
    }

    #[inline]
    pub fn next_i32(&mut self, bound: i32) -> i32 {
        if bound <= 1 {
            return 0;
        }
        ((self.next_u64() >> 1) % (bound as u64)) as i32
    }

    #[inline]
    pub fn next_usize(&mut self, bound: usize) -> usize {
        if bound <= 1 {
            return 0;
        }
        ((self.next_u64() >> 1) % (bound as u64)) as usize
    }

    #[inline]
    pub fn next_f32(&mut self) -> f32 {
        ((self.next_u64() >> 40) as u32) as f32 * (1.0 / 16_777_216.0)
    }

    #[inline]
    pub fn next_bool(&mut self) -> bool {
        (self.next_u64() & 1) != 0
    }

    pub fn next_gaussian(&mut self) -> f64 {
        if self.has_spare_gaussian {
            self.has_spare_gaussian = false;
            return self.spare_gaussian;
        }
        let mut u1;
        loop {
            u1 = ((self.next_u64() >> 11) as f64) / 9_007_199_254_740_992.0;
            if u1 > 1e-12 {
                break;
            }
        }
        let u2 = ((self.next_u64() >> 11) as f64) / 9_007_199_254_740_992.0;
        let mag = (-2.0 * u1.ln()).sqrt();
        let angle = 6.283185307179586 * u2;
        self.spare_gaussian = mag * angle.sin();
        self.has_spare_gaussian = true;
        mag * angle.cos()
    }
}

#[derive(Clone, Debug)]
pub struct SimConfig {
    pub seed: u64,
    pub grid_size: usize,
    pub max_settlers: usize,
    pub terrain_preset: u8,
    pub weather_preset: u8,
    pub wildlife_preset: u8,
    pub days_per_year: i32,
    pub adult_age: i32,
}

#[derive(Clone, Debug)]
pub struct SettlerState {
    pub id: i32,
    pub clan_id: i32,
    pub gender: u8,
    pub generation: u16,
    pub age_years: f32,
    pub iq: u8,
    pub traits_mask: u32,
    pub known_crafts_mask: u32,
    pub known_structs_mask: u32,
    pub inventory: [u16; ITEM_COUNT],
    pub equipped_tool: i8,

    pub x: f32,
    pub y: f32,
    pub target_x: f32,
    pub target_y: f32,
    pub anim_phase: f32,

    // 7 internal meters (0..100)
    pub thirst: f32,
    pub hunger: f32,
    pub energy: f32,
    pub body_temp: f32,
    pub health: f32,
    pub morale: f32,
    pub curiosity: f32,

    // Medical, genetics & leadership
    pub ailment: u8,
    pub ailment_severity: f32,
    pub pregnancy_timer: f32,
    pub traits_locked: bool,
    pub childhood_upbringing_score: f32,
    pub is_chief: bool,

    // Long-range mission targets
    pub migration_target_x: f32,
    pub migration_target_y: f32,
    pub caravan_target_village_id: i32,
    pub expedition_site_id: i32,
    pub target_den_id: i32,

    // Brain state
    pub current_action: u8,
    pub decision_cooldown: f32,
    pub fail_counter: u8,
    pub target_node_id: i32,
    pub target_struct_id: i32,
    pub target_wildlife_id: i32,
    pub target_settler_id: i32,

    pub village_id: i32,
    pub is_alive: bool,
    pub cause_of_death_code: u8,
    pub spouse_id: i32,
    pub parent_ids: [i32; 2],
    pub children_ids: Vec<i32>,
    pub respect: Vec<(i32, f32)>,
    pub affinity: Vec<(i32, f32)>,
    pub hunts_completed: u16,
    pub crafts_created: u16,
    pub heals_given: u16,
    pub flask_water: u8,
}

impl SettlerState {
    #[inline]
    pub fn count_item(&self, item_idx: usize) -> u16 {
        if item_idx < ITEM_COUNT {
            self.inventory[item_idx]
        } else {
            0
        }
    }

    #[inline]
    pub fn add_item(&mut self, item_idx: usize, qty: u16) {
        if item_idx < ITEM_COUNT {
            self.inventory[item_idx] = self.inventory[item_idx].saturating_add(qty);
            if item_idx == ITEM_SENJATA_BESI {
                self.equipped_tool = item_idx as i8;
            } else if item_idx == ITEM_ALAT_GANGSA && self.equipped_tool != ITEM_SENJATA_BESI as i8
            {
                self.equipped_tool = item_idx as i8;
            } else if self.equipped_tool < 0
                && matches!(
                    item_idx,
                    ITEM_KAPAK_BATU
                        | ITEM_LEMBING
                        | ITEM_PISAU_BATU
                        | ITEM_OBOR_API
                        | ITEM_TUKUL_BATU
                        | ITEM_CANGKUL
                )
            {
                self.equipped_tool = item_idx as i8;
            }
        }
    }

    #[inline]
    pub fn remove_item(&mut self, item_idx: usize, qty: u16) -> bool {
        if item_idx >= ITEM_COUNT || self.inventory[item_idx] < qty {
            return false;
        }
        self.inventory[item_idx] -= qty;
        if self.inventory[item_idx] == 0 {
            if self.equipped_tool == item_idx as i8 {
                self.equipped_tool = -1;
            }
            if item_idx == ITEM_KENDI_AIR {
                self.flask_water = 0;
            }
        }
        true
    }

    #[inline]
    pub fn drink_from_flask(&mut self) -> bool {
        if self.inventory[ITEM_KENDI_AIR] > 0 && self.flask_water > 0 {
            self.flask_water -= 1;
            true
        } else {
            false
        }
    }

    #[inline]
    pub fn refill_flask(&mut self) {
        if self.inventory[ITEM_KENDI_AIR] > 0 {
            self.flask_water = FLASK_MAX_WATER;
        }
    }

    #[inline]
    pub fn total_food(&self) -> u32 {
        (self.inventory[ITEM_BUAH] as u32)
            + (self.inventory[ITEM_DAGING_MENTAH] as u32)
            + (self.inventory[ITEM_DAGING_SALAI] as u32)
    }

    #[inline]
    pub fn has_trait(&self, trait_idx: u8) -> bool {
        (self.traits_mask & (1u32 << trait_idx)) != 0
    }

    #[inline]
    pub fn set_trait(&mut self, trait_idx: u8) {
        self.traits_mask |= 1u32 << trait_idx;
    }

    #[inline]
    pub fn has_craft(&self, item_idx: usize) -> bool {
        item_idx < 32 && (self.known_crafts_mask & (1u32 << item_idx)) != 0
    }

    #[inline]
    pub fn learn_craft(&mut self, item_idx: usize) {
        if item_idx < 32 {
            self.known_crafts_mask |= 1u32 << item_idx;
        }
    }

    #[inline]
    pub fn has_struct(&self, struct_type: u8) -> bool {
        (struct_type as usize) < 32 && (self.known_structs_mask & (1u32 << struct_type)) != 0
    }

    #[inline]
    pub fn learn_struct(&mut self, struct_type: u8) {
        if (struct_type as usize) < 32 {
            self.known_structs_mask |= 1u32 << struct_type;
        }
    }

    pub fn get_respect(&self, other_id: i32) -> f32 {
        for &(id, val) in &self.respect {
            if id == other_id {
                return val;
            }
        }
        20.0
    }

    pub fn adjust_respect(&mut self, other_id: i32, delta: f32) {
        for entry in &mut self.respect {
            if entry.0 == other_id {
                entry.1 = (entry.1 + delta).clamp(0.0, 100.0);
                return;
            }
        }
        if self.respect.len() < 96 {
            self.respect.push((other_id, (20.0 + delta).clamp(0.0, 100.0)));
        }
    }

    pub fn get_affinity(&self, other_id: i32) -> f32 {
        for &(id, val) in &self.affinity {
            if id == other_id {
                return val;
            }
        }
        10.0
    }

    pub fn adjust_affinity(&mut self, other_id: i32, delta: f32) {
        for entry in &mut self.affinity {
            if entry.0 == other_id {
                entry.1 = (entry.1 + delta).clamp(-100.0, 100.0);
                return;
            }
        }
        if self.affinity.len() < 96 {
            self.affinity
                .push((other_id, (10.0 + delta).clamp(-100.0, 100.0)));
        }
    }
}

#[derive(Clone, Debug)]
pub struct ResourceState {
    pub id: i32,
    pub res_type: u8,
    pub x: f32,
    pub y: f32,
    pub amount: i16,
    pub max_amount: i16,
    pub regrow_timer: f32,
}

#[derive(Clone, Debug)]
pub struct StructureState {
    pub id: i32,
    pub struct_type: u8,
    pub x: f32,
    pub y: f32,
    pub durability: f32,
    pub fuel: f32,
    pub stored_food: i32,
    pub crop_progress: f32,
    pub owner_id: i32,
    pub village_id: i32,
}

#[derive(Clone, Debug)]
pub struct WildlifeState {
    pub id: i32,
    pub kind: u8,
    pub x: f32,
    pub y: f32,
    pub target_x: f32,
    pub target_y: f32,
    pub health: f32,
    pub hunger: f32,
    pub ai_timer: f32,
}

#[derive(Clone, Debug)]
pub struct VillageState {
    pub id: i32,
    pub center_x: f32,
    pub center_y: f32,
    pub founded_year: i32,
    pub chief_id: i32,
    pub festival_timer: f32,
    pub kingdom_id: i32,
}

#[derive(Clone, Debug)]
pub struct KingdomState {
    pub id: i32,
    pub capital_village_id: i32,
    pub founded_year: i32,
}

#[derive(Clone, Debug)]
pub struct MysterySiteState {
    pub id: i32,
    pub site_type: u8,
    pub x: f32,
    pub y: f32,
    pub discovered: bool,
    pub discovered_year: i32,
    pub known_by_villages_mask: u32,
}

#[derive(Clone, Debug)]
pub struct PredatorDenState {
    pub id: i32,
    pub x: f32,
    pub y: f32,
    pub hp: f32,
    pub spawn_cooldown: f32,
    pub discovered_mask: u32,
}

#[derive(Clone, Debug)]
pub struct FireSpotState {
    pub id: i32,
    pub x: f32,
    pub y: f32,
    pub intensity: f32,
    pub life_sec: f32,
}

#[derive(Clone, Debug)]
pub struct ActiveEventState {
    pub event_type: u8,
    pub remaining_sec: f32,
    pub max_duration_sec: f32,
    pub epicentre_x: f32,
    pub epicentre_y: f32,
}

#[derive(Clone, Copy, Debug)]
pub struct SimEventRecord {
    pub year: i32,
    pub day: i32,
    pub code: i32,
    pub importance: i32,
    pub actor_id: i32,
    pub target_id: i32,
    pub extra1: i32,
    pub extra2: i32,
    pub x: f32,
    pub y: f32,
}
