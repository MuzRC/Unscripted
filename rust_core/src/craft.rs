#![allow(dead_code)]

use crate::types::*;

// Bitmask sifat bahan fizikal (MaterialTag — menggantikan resipi kaku)
pub const TAG_NONE: u16 = 0;
pub const TAG_TAJAM: u16 = 1 << 0;
pub const TAG_PANJANG: u16 = 1 << 1;
pub const TAG_MENGIKAT: u16 = 1 << 2;
pub const TAG_MUDAH_TERBAKAR: u16 = 1 << 3;
pub const TAG_PERCIKAN: u16 = 1 << 4;
pub const TAG_MELINDUNG: u16 = 1 << 5;
pub const TAG_BERAT_TUMPUL: u16 = 1 << 6;
pub const TAG_BOLEH_BENTUK: u16 = 1 << 7;
pub const TAG_PERUBATAN: u16 = 1 << 8;
pub const TAG_MAKANAN: u16 = 1 << 9;
pub const TAG_KULIT_TEBAT: u16 = 1 << 10;
pub const TAG_LOGAM: u16 = 1 << 11;

// Bahan mentah yang sah digunakan untuk penggantian berasaskan MaterialTag (tidak pernah korbankan alat siap)
const RAW_MATERIAL_INDICES: [usize; 17] = [
    ITEM_KAYU,
    ITEM_RANTING,
    ITEM_DEDAUN,
    ITEM_ROTAN,
    ITEM_RUMPUT_KERING,
    ITEM_BUAH,
    ITEM_DAGING_MENTAH,
    ITEM_DAGING_SALAI,
    ITEM_HERBA,
    ITEM_BATU_TAJAM,
    ITEM_BATU_BULAT,
    ITEM_TANAH_LIAT,
    ITEM_KULIT,
    ITEM_TULANG,
    ITEM_BENIH,
    ITEM_ANAK_POKOK,
    ITEM_BIJIH_LOGAM,
];

#[inline]
pub fn item_tags(item_idx: usize) -> u16 {
    match item_idx {
        ITEM_BATU_TAJAM => TAG_TAJAM | TAG_PERCIKAN,
        ITEM_BATU_BULAT => TAG_BERAT_TUMPUL,
        ITEM_KAYU => TAG_PANJANG | TAG_MUDAH_TERBAKAR,
        ITEM_RANTING => TAG_MUDAH_TERBAKAR,
        ITEM_ROTAN => TAG_MENGIKAT,
        ITEM_DEDAUN => TAG_MELINDUNG,
        ITEM_RUMPUT_KERING => TAG_MUDAH_TERBAKAR,
        ITEM_TANAH_LIAT => TAG_BOLEH_BENTUK,
        ITEM_HERBA => TAG_PERUBATAN,
        ITEM_KULIT => TAG_KULIT_TEBAT | TAG_MELINDUNG,
        ITEM_TULANG => TAG_TAJAM,
        ITEM_BIJIH_LOGAM => TAG_LOGAM | TAG_BERAT_TUMPUL,
        ITEM_BUAH | ITEM_DAGING_MENTAH | ITEM_DAGING_SALAI => TAG_MAKANAN,
        _ => TAG_NONE,
    }
}

#[derive(Clone, Copy, Debug)]
pub struct MaterialReq {
    pub preferred_item: usize,
    pub fallback_tag: u16,
    pub qty: u16,
}

#[derive(Clone, Copy, Debug)]
pub struct CraftLawDef {
    pub output: usize,
    pub min_iq: u8,
    pub req_count: usize,
    pub reqs: [MaterialReq; 3],
}

#[derive(Clone, Copy, Debug)]
pub struct StructureLawDef {
    pub output: u8,
    pub min_iq: u8,
    pub req_count: usize,
    pub reqs: [MaterialReq; 3],
}

const EMPTY_REQ: MaterialReq = MaterialReq {
    preferred_item: 0,
    fallback_tag: TAG_NONE,
    qty: 0,
};

const fn req_tag(preferred_item: usize, fallback_tag: u16, qty: u16) -> MaterialReq {
    MaterialReq {
        preferred_item,
        fallback_tag,
        qty,
    }
}

const fn req_exact(item: usize, qty: u16) -> MaterialReq {
    MaterialReq {
        preferred_item: item,
        fallback_tag: TAG_NONE,
        qty,
    }
}

/// 12 Undang-undang kraf berasaskan MaterialTag (boleh guna bahan pengganti semula jadi seperti Tulang/Batu Tajam).
pub const CRAFT_LAWS: [CraftLawDef; 12] = [
    CraftLawDef {
        output: ITEM_KAPAK_BATU,
        min_iq: 35,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_TAJAM, TAG_TAJAM, 1),
            req_tag(ITEM_KAYU, TAG_PANJANG, 1),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
        ],
    },
    CraftLawDef {
        output: ITEM_LEMBING,
        min_iq: 40,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_TAJAM, TAG_TAJAM, 1),
            req_tag(ITEM_KAYU, TAG_PANJANG, 2),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
        ],
    },
    CraftLawDef {
        output: ITEM_PISAU_BATU,
        min_iq: 30,
        req_count: 2,
        reqs: [
            req_tag(ITEM_BATU_TAJAM, TAG_TAJAM, 1),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
            EMPTY_REQ,
        ],
    },
    CraftLawDef {
        output: ITEM_TUKUL_BATU,
        min_iq: 45,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 1),
            req_tag(ITEM_KAYU, TAG_PANJANG, 1),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
        ],
    },
    CraftLawDef {
        output: ITEM_CANGKUL,
        min_iq: 48,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_TAJAM, TAG_TAJAM, 1),
            req_tag(ITEM_KAYU, TAG_PANJANG, 1),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
        ],
    },
    CraftLawDef {
        output: ITEM_OBOR_API,
        min_iq: 40,
        req_count: 2,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 1),
            req_tag(ITEM_RUMPUT_KERING, TAG_MUDAH_TERBAKAR, 1),
            EMPTY_REQ,
        ],
    },
    CraftLawDef {
        output: ITEM_PERIUK_TANAH,
        min_iq: 65,
        req_count: 1,
        reqs: [req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 2), EMPTY_REQ, EMPTY_REQ],
    },
    CraftLawDef {
        output: ITEM_KENDI_AIR,
        min_iq: 60,
        req_count: 2,
        reqs: [
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 2),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
            EMPTY_REQ,
        ],
    },
    CraftLawDef {
        output: ITEM_PAKAIAN_KULIT,
        min_iq: 50,
        req_count: 2,
        reqs: [
            req_tag(ITEM_KULIT, TAG_KULIT_TEBAT, 2),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
            EMPTY_REQ,
        ],
    },
    CraftLawDef {
        output: ITEM_PERAHU_KAYU,
        min_iq: 52,
        req_count: 2,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 3),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 2),
            EMPTY_REQ,
        ],
    },
    CraftLawDef {
        output: ITEM_ALAT_GANGSA,
        min_iq: 68,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BIJIH_LOGAM, TAG_LOGAM, 2),
            req_tag(ITEM_KAYU, TAG_PANJANG, 1),
            req_tag(ITEM_RANTING, TAG_MUDAH_TERBAKAR, 1),
        ],
    },
    CraftLawDef {
        output: ITEM_SENJATA_BESI,
        min_iq: 74,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BIJIH_LOGAM, TAG_LOGAM, 3),
            req_tag(ITEM_KAYU, TAG_PANJANG, 1),
            req_tag(ITEM_RANTING, TAG_MUDAH_TERBAKAR, 2),
        ],
    },
];

/// 24 Undang-undang binaan organik (TIADA sekatan minStage! Terbuka terus ikut IQ/ilmu + bahan fizikal sebenar).
pub const STRUCTURE_LAWS: [StructureLawDef; 24] = [
    StructureLawDef {
        output: STRUCT_UNGGUN_API,
        min_iq: 30,
        req_count: 2,
        reqs: [
            req_tag(ITEM_RANTING, TAG_MUDAH_TERBAKAR, 2),
            req_tag(ITEM_BATU_TAJAM, TAG_PERCIKAN, 1),
            EMPTY_REQ,
        ],
    },
    StructureLawDef {
        output: STRUCT_PONDOK_DAUN,
        min_iq: 35,
        req_count: 3,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 2),
            req_tag(ITEM_DEDAUN, TAG_MELINDUNG, 2),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
        ],
    },
    StructureLawDef {
        output: STRUCT_PONDOK_KEKAL,
        min_iq: 55,
        req_count: 3,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 4),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 2),
            req_tag(ITEM_DEDAUN, TAG_MELINDUNG, 2),
        ],
    },
    StructureLawDef {
        output: STRUCT_RAK_SALAI,
        min_iq: 48,
        req_count: 2,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 2),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
            EMPTY_REQ,
        ],
    },
    StructureLawDef {
        output: STRUCT_PETAK_TANAMAN,
        min_iq: 44,
        req_count: 2,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 1),
            req_exact(ITEM_BENIH, 1),
            EMPTY_REQ,
        ],
    },
    StructureLawDef {
        output: STRUCT_PAGAR_KAYU,
        min_iq: 38,
        req_count: 2,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 2),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
            EMPTY_REQ,
        ],
    },
    StructureLawDef {
        output: STRUCT_SEMAIAN_POKOK,
        min_iq: 52,
        req_count: 1,
        reqs: [req_exact(ITEM_ANAK_POKOK, 1), EMPTY_REQ, EMPTY_REQ],
    },
    StructureLawDef {
        output: STRUCT_JAMBATAN_KAYU,
        min_iq: 48,
        req_count: 2,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 2),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
            EMPTY_REQ,
        ],
    },
    StructureLawDef {
        output: STRUCT_BENGKEL_TUKANG,
        min_iq: 58,
        req_count: 3,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 3),
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 2),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 2),
        ],
    },
    StructureLawDef {
        output: STRUCT_PERIGI,
        min_iq: 68,
        req_count: 2,
        reqs: [
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 3),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 2),
            EMPTY_REQ,
        ],
    },
    StructureLawDef {
        output: STRUCT_JELAPANG,
        min_iq: 60,
        req_count: 3,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 5),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 3),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 2),
        ],
    },
    StructureLawDef {
        output: STRUCT_RUMAH_BATU,
        min_iq: 62,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 4),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 3),
            req_tag(ITEM_KAYU, TAG_PANJANG, 3),
        ],
    },
    StructureLawDef {
        output: STRUCT_RUMAH_AGAM,
        min_iq: 74,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 4),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 3),
            req_tag(ITEM_KAYU, TAG_PANJANG, 4),
        ],
    },
    StructureLawDef {
        output: STRUCT_PASAR_BARTER,
        min_iq: 64,
        req_count: 3,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 4),
            req_tag(ITEM_DEDAUN, TAG_MELINDUNG, 2),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 2),
        ],
    },
    StructureLawDef {
        output: STRUCT_RUMAH_UBAT,
        min_iq: 66,
        req_count: 3,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 3),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 2),
            req_tag(ITEM_HERBA, TAG_PERUBATAN, 3),
        ],
    },
    StructureLawDef {
        output: STRUCT_MENARA_KAWAL,
        min_iq: 68,
        req_count: 3,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 5),
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 3),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 2),
        ],
    },
    StructureLawDef {
        output: STRUCT_BALAI_AGUNG,
        min_iq: 75,
        req_count: 3,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 6),
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 4),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 4),
        ],
    },
    StructureLawDef {
        output: STRUCT_JETI_KAYU,
        min_iq: 50,
        req_count: 2,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 3),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 2),
            EMPTY_REQ,
        ],
    },
    StructureLawDef {
        output: STRUCT_PONDOK_SINGGAH,
        min_iq: 46,
        req_count: 3,
        reqs: [
            req_tag(ITEM_KAYU, TAG_PANJANG, 2),
            req_tag(ITEM_DEDAUN, TAG_MELINDUNG, 2),
            req_tag(ITEM_ROTAN, TAG_MENGIKAT, 1),
        ],
    },
    StructureLawDef {
        output: STRUCT_RELAU_GANGSA,
        min_iq: 66,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 4),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 3),
            req_tag(ITEM_BIJIH_LOGAM, TAG_LOGAM, 2),
        ],
    },
    StructureLawDef {
        output: STRUCT_ISTANA_DIRAJA,
        min_iq: 72,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 6),
            req_tag(ITEM_KAYU, TAG_PANJANG, 6),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 4),
        ],
    },
    StructureLawDef {
        output: STRUCT_KOTA_KUBU,
        min_iq: 70,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 6),
            req_tag(ITEM_KAYU, TAG_PANJANG, 4),
            req_tag(ITEM_BIJIH_LOGAM, TAG_LOGAM, 2),
        ],
    },
    StructureLawDef {
        output: STRUCT_MENARA_ILMU,
        min_iq: 78,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 5),
            req_tag(ITEM_KAYU, TAG_PANJANG, 5),
            req_tag(ITEM_TANAH_LIAT, TAG_BOLEH_BENTUK, 4),
        ],
    },
    StructureLawDef {
        output: STRUCT_MONUMEN_DINASTI,
        min_iq: 76,
        req_count: 3,
        reqs: [
            req_tag(ITEM_BATU_BULAT, TAG_BERAT_TUMPUL, 6),
            req_tag(ITEM_BIJIH_LOGAM, TAG_LOGAM, 3),
            req_tag(ITEM_KAYU, TAG_PANJANG, 4),
        ],
    },
];

pub fn find_craft_law(item_idx: usize) -> Option<&'static CraftLawDef> {
    CRAFT_LAWS.iter().find(|l| l.output == item_idx)
}

pub fn find_structure_law(struct_type: u8) -> Option<&'static StructureLawDef> {
    STRUCTURE_LAWS.iter().find(|l| l.output == struct_type)
}

/// Cuba tolak bahan pada salinan inventori di stack (sifar alokasi, elak kiraan berganda untuk item bertag ganda).
fn try_deduct_reqs(
    inv: &[u16; ITEM_COUNT],
    reqs: &[MaterialReq],
) -> Option<[u16; ITEM_COUNT]> {
    let mut temp = *inv;
    for req in reqs {
        let mut need = req.qty;
        if need == 0 {
            continue;
        }
        // 1. Utamakan bahan utama (preferred_item) terlebih dahulu
        if req.preferred_item < ITEM_COUNT && temp[req.preferred_item] > 0 {
            let take = need.min(temp[req.preferred_item]);
            temp[req.preferred_item] -= take;
            need -= take;
        }
        // 2. Jika masih kurang & dibenarkan penggantian MaterialTag, cari bahan mentah lain yang memiliki tag sepadan
        if need > 0 && req.fallback_tag != TAG_NONE {
            for &raw_idx in &RAW_MATERIAL_INDICES {
                if raw_idx == req.preferred_item || temp[raw_idx] == 0 {
                    continue;
                }
                if (item_tags(raw_idx) & req.fallback_tag) != 0 {
                    let take = need.min(temp[raw_idx]);
                    temp[raw_idx] -= take;
                    need -= take;
                    if need == 0 {
                        break;
                    }
                }
            }
        }
        if need > 0 {
            return None;
        }
    }
    Some(temp)
}

pub fn can_craft_by_tags(settler: &SettlerState, law: &CraftLawDef, near_workshop: bool) -> bool {
    let effective_iq = if near_workshop {
        law.min_iq.saturating_sub(12).max(20)
    } else {
        law.min_iq
    };
    if settler.iq < effective_iq && !settler.has_craft(law.output) {
        return false;
    }
    try_deduct_reqs(&settler.inventory, &law.reqs[..law.req_count]).is_some()
}

pub fn consume_for_craft_by_tags(
    settler: &mut SettlerState,
    law: &CraftLawDef,
    near_workshop: bool,
) -> bool {
    let effective_iq = if near_workshop {
        law.min_iq.saturating_sub(12).max(20)
    } else {
        law.min_iq
    };
    if settler.iq < effective_iq && !settler.has_craft(law.output) {
        return false;
    }
    let Some(next_inv) = try_deduct_reqs(&settler.inventory, &law.reqs[..law.req_count]) else {
        return false;
    };
    settler.inventory = next_inv;
    settler.add_item(law.output, 1);
    settler.learn_craft(law.output);
    settler.crafts_created = settler.crafts_created.saturating_add(1);
    true
}

/// Semakan binaan organik tulen: TIADA kunci minStage — hanya IQ/ilmu + bahan fizikal sebenar!
pub fn can_build_organic(settler: &SettlerState, law: &StructureLawDef) -> bool {
    if settler.iq < law.min_iq && !settler.has_struct(law.output) {
        return false;
    }
    try_deduct_reqs(&settler.inventory, &law.reqs[..law.req_count]).is_some()
}

pub fn consume_for_structure_organic(settler: &mut SettlerState, law: &StructureLawDef) -> bool {
    if settler.iq < law.min_iq && !settler.has_struct(law.output) {
        return false;
    }
    let Some(next_inv) = try_deduct_reqs(&settler.inventory, &law.reqs[..law.req_count]) else {
        return false;
    };
    settler.inventory = next_inv;
    settler.learn_struct(law.output);
    true
}

/// Nilai Subjektif untuk sistem barter tulen (Need-Surplus Utility Swap, sifar harga tetap).
pub fn subjective_item_value(settler: &SettlerState, item_idx: usize, is_owned: bool) -> f32 {
    let base = match item_idx {
        ITEM_DAGING_SALAI => 30.0 + settler.hunger * 0.85,
        ITEM_BUAH | ITEM_DAGING_MENTAH => 18.0 + settler.hunger * 0.65,
        ITEM_HERBA => {
            if settler.ailment != AILMENT_NONE || settler.health < 70.0 {
                90.0
            } else {
                22.0
            }
        }
        ITEM_LEMBING => {
            if settler.count_item(ITEM_LEMBING) == 0 {
                78.0
            } else {
                20.0
            }
        }
        ITEM_KAPAK_BATU => {
            if settler.count_item(ITEM_KAPAK_BATU) == 0 {
                75.0
            } else {
                18.0
            }
        }
        ITEM_CANGKUL => {
            if settler.count_item(ITEM_CANGKUL) == 0 {
                65.0
            } else {
                18.0
            }
        }
        ITEM_PAKAIAN_KULIT => {
            if settler.count_item(ITEM_PAKAIAN_KULIT) == 0 && settler.body_temp < 38.0 {
                85.0
            } else {
                25.0
            }
        }
        ITEM_KENDI_AIR => {
            if settler.count_item(ITEM_KENDI_AIR) == 0 {
                60.0
            } else {
                15.0
            }
        }
        ITEM_SENJATA_BESI => {
            if settler.count_item(ITEM_SENJATA_BESI) == 0 {
                135.0
            } else {
                45.0
            }
        }
        ITEM_ALAT_GANGSA => {
            if settler.count_item(ITEM_ALAT_GANGSA) == 0 {
                110.0
            } else {
                35.0
            }
        }
        ITEM_BIJIH_LOGAM => 65.0,
        ITEM_PERAHU_KAYU => {
            if settler.count_item(ITEM_PERAHU_KAYU) == 0 {
                75.0
            } else {
                20.0
            }
        }
        _ => 15.0,
    };
    let qty = settler.count_item(item_idx);
    let surplus_discount = if is_owned && qty >= 2 { 0.48 } else { 1.0 };
    let hoarder_bias = if is_owned && settler.has_trait(TRAIT_TAMAK) && settler.hunger < 85.0 {
        2.0
    } else {
        1.0
    };
    base * surplus_discount * hoarder_bias
}
