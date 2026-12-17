#![allow(dead_code)]

pub const CELL_SHIFT: usize = 4; // 16x16 petak setiap sel Spatial Hash Grid

#[derive(Clone, Debug)]
pub struct SpatialGrid {
    cols: usize,
    heads: Vec<i32>,
    next: Vec<i32>,
}

impl SpatialGrid {
    pub fn new(grid_size: usize) -> Self {
        let cols = ((grid_size + 15) >> CELL_SHIFT).max(16);
        Self {
            cols,
            heads: vec![-1; cols * cols],
            next: Vec::with_capacity(512),
        }
    }

    pub fn cols(&self) -> usize {
        self.cols
    }

    pub fn resize_for_grid(&mut self, grid_size: usize) {
        let cols = ((grid_size + 15) >> CELL_SHIFT).max(16);
        self.cols = cols;
        let total = cols * cols;
        if self.heads.len() < total {
            self.heads.resize(total, -1);
        }
    }

    pub fn rebuild<F>(&mut self, count: usize, mut get_xy: F)
    where
        F: FnMut(usize) -> Option<(f32, f32)>,
    {
        let total_cells = self.cols * self.cols;
        if self.heads.len() < total_cells {
            self.heads.resize(total_cells, -1);
        }
        for h in &mut self.heads[..total_cells] {
            *h = -1;
        }
        self.next.resize(count, -1);
        let max_c = (self.cols - 1) as i32;
        for idx in 0..count {
            if let Some((x, y)) = get_xy(idx) {
                let cx = ((x as i32) >> CELL_SHIFT).clamp(0, max_c) as usize;
                let cy = ((y as i32) >> CELL_SHIFT).clamp(0, max_c) as usize;
                let cell = cy * self.cols + cx;
                self.next[idx] = self.heads[cell];
                self.heads[cell] = idx as i32;
            } else {
                self.next[idx] = -1;
            }
        }
    }

    #[inline]
    pub fn for_each_in_radius<F>(&self, x: f32, y: f32, radius: f32, mut visit: F)
    where
        F: FnMut(usize) -> bool,
    {
        if self.cols == 0 || self.heads.is_empty() {
            return;
        }
        let max_c = (self.cols - 1) as i32;
        let min_cx = ((((x - radius).floor()) as i32) >> CELL_SHIFT).clamp(0, max_c) as usize;
        let max_cx = ((((x + radius).ceil()) as i32) >> CELL_SHIFT).clamp(0, max_c) as usize;
        let min_cy = ((((y - radius).floor()) as i32) >> CELL_SHIFT).clamp(0, max_c) as usize;
        let max_cy = ((((y + radius).ceil()) as i32) >> CELL_SHIFT).clamp(0, max_c) as usize;

        for gy in min_cy..=max_cy {
            let row_off = gy * self.cols;
            for gx in min_cx..=max_cx {
                let mut cur = self.heads[row_off + gx];
                while cur >= 0 {
                    let idx = cur as usize;
                    if !visit(idx) {
                        return;
                    }
                    cur = self.next[idx];
                }
            }
        }
    }
}
