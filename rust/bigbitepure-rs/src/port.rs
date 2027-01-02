//! The Rust port of `app/src/main/java/com/fishbot/vision/BigBitePure.kt`.
//!
//! Port dari `BigBiteDetector.scan`: satu pass RGBA_8888 dengan downscale 4x,
//! tutup morfologi 2 iterasi, lalu cari komponen paling "kotak" di luar zona
//! HUD. Konstanta tuning disalin dari `control/BigBiteTuning.kt`; kalau tuning
//! diubah, rekaman kasus harus direkam ulang (`rust-anything record`).
//!
//! `ByteArray` belum bisa lewat wire Java, jadi `scan` menerima isi buffer
//! sebagai base64. Jalur JNI memakai [`Scanner::scan`] langsung di atas slice
//! byte tanpa salinan dan tanpa decode.

#![forbid(unsafe_code)]

/// Downscale per sumbu (`BigBiteTuning.SAMPLE_STEP`).
pub const SAMPLE_STEP: i32 = 4;
const MIN_RED: i32 = 190;
const MIN_SATURATION: f32 = 0.45;
const MAX_SATURATION: f32 = 0.80;
const MIN_HUE_Q_NUM: i32 = 83;
const MAX_HUE_Q_NUM: i32 = 367;
const HUE_Q_DEN: i32 = 1_000;
const CLOSE_ITERATIONS: i32 = 2;
const MAX_MEDIAN_HUE: i32 = 20;
const MIN_WIDTH_FRAC_OF_HEIGHT: f32 = 0.11;
const MAX_WIDTH_FRAC_OF_HEIGHT: f32 = 0.21;
const MIN_ASPECT: f32 = 0.85;
const MAX_ASPECT: f32 = 1.18;
const MIN_EXTENT: f32 = 0.40;
const RING_MIN_RED: i32 = 150;
const RING_MIN_GREEN: i32 = 190;
const RING_MIN_BLUE: i32 = 210;
const RING_MIN_BLUE_RED: i32 = 30;
const RING_MIN_GREEN_RED: i32 = 20;
const MIN_RING_EXTENT: f32 = 0.08;
const MIN_RING_TEMPLATE_SCORE: f32 = 0.18;
const RING_OUTER_LUMA_MIN: f32 = 150.0;
const RING_CONTRAST_MIN: f32 = 25.0;
const RING_BRIGHT_SAMPLE_MIN: i32 = 3;
const RING_SAMPLE_COUNT: i32 = 12;
const FISH_TEMPLATE_WIDTH_FRAC: f32 = 0.759;
const FISH_TEMPLATE_HEIGHT_FRAC: f32 = 0.50;
const TEMPLATE_SEARCH_FRAC: f32 = 0.10;
const TEMPLATE_SAMPLE_MIN_WIDTH: i32 = 24;
const MIN_TEMPLATE_SCORE: f32 = 0.55;
const FISH_TEMPLATE_BYTES: &[u8] =
    include_bytes!("../../../app/src/main/resources/big_bite_fish.gray");

/// Zona HUD yang tidak boleh di-tap (`BigBiteTuning.EXCLUSION_ZONES`).
const ZONES: [(f32, f32, f32, f32); 7] = [
    (0.000, 0.000, 0.375, 0.156),
    (0.000, 0.156, 0.297, 0.715),
    (0.741, 0.000, 1.000, 0.128),
    (0.9375, 0.128, 1.000, 0.368),
    (0.753, 0.389, 1.000, 0.542),
    (0.241, 0.757, 0.753, 1.000),
    (0.869, 0.715, 1.000, 1.000),
];

/// Jumlah nilai tetap sebelum daftar excluded (`BigBitePure.FIELD_COUNT`).
const FIELD_COUNT: usize = 11;
/// Panjang satu blok excluded (`BigBitePure.EXCLUDED_STRIDE`).
const EXCLUDED_STRIDE: usize = 5;
/// Batas jumlah zona HUD yang dilaporkan per frame.
const MAX_EXCLUDED: usize = 16;

/// Port of `scan` (`app/src/main/java/com/fishbot/vision/BigBitePure.kt:26`).
pub fn scan(
    bytes_base64: String,
    pixel_stride: i64,
    row_stride: i64,
    width: i64,
    height: i64,
) -> Result<Vec<f64>, String> {
    let bytes = decode_base64(&bytes_base64)?;
    Scanner::new().scan(&bytes, pixel_stride, row_stride, width, height)
}

/// State yang dipakai ulang antar frame di jalur JNI (buffer turunan 4x).
#[derive(Default)]
pub struct Scanner {
    gw: i32,
    gh: i32,
    mask: Vec<u8>,
    tmp: Vec<u8>,
    closed: Vec<u8>,
    hue: Vec<i32>,
    hue_samples: Vec<i32>,
    queue: Vec<i32>,
    excluded: Vec<f64>,
}

impl Scanner {
    pub fn new() -> Self {
        Self::default()
    }

    /// Satu frame. `bytes` adalah isi `ByteBuffer` RGBA_8888 mentah.
    pub fn scan(
        &mut self,
        bytes: &[u8],
        pixel_stride: i64,
        row_stride: i64,
        width: i64,
        height: i64,
    ) -> Result<Vec<f64>, String> {
        let pixel_stride = pixel_stride as i32;
        let row_stride = row_stride as i32;
        let width = width as i32;
        let height = height as i32;
        if pixel_stride <= 0 || row_stride <= 0 || width <= 0 || height <= 0 {
            return Err("IllegalArgumentException: ukuran buffer tidak valid".to_string());
        }
        let needed =
            (height as i64 - 1) * row_stride as i64 + (width as i64 - 1) * pixel_stride as i64 + 3;
        if needed > bytes.len() as i64 {
            return Err("IllegalArgumentException: buffer terlalu kecil".to_string());
        }

        let step = SAMPLE_STEP;
        let cols = (width + step - 1) / step;
        let rows = (height + step - 1) / step;
        self.ensure_buffers(cols, rows);
        self.excluded.clear();

        let mut count = 0;
        for gy in 0..rows {
            let row_base = gy * step * row_stride;
            for gx in 0..cols {
                let p = row_base + gx * step * pixel_stride;
                let r = bytes[p as usize] as i32;
                let g = bytes[(p + 1) as usize] as i32;
                let b = bytes[(p + 2) as usize] as i32;
                let d = r - b;
                let min_sat = ((MIN_SATURATION * 100.0) as i32) * r;
                let max_sat = ((MAX_SATURATION * 100.0) as i32) * r;
                let q = (g - b) * HUE_Q_DEN;
                let orange = r >= MIN_RED
                    && g >= b
                    && d > 0
                    && d * 100 >= min_sat
                    && d * 100 <= max_sat
                    && q >= MIN_HUE_Q_NUM * d
                    && q <= MAX_HUE_Q_NUM * d;
                let pale_blue_ring = r >= RING_MIN_RED
                    && g >= RING_MIN_GREEN
                    && b >= RING_MIN_BLUE
                    && b - r >= RING_MIN_BLUE_RED
                    && g - r >= RING_MIN_GREEN_RED;
                let ok = orange || pale_blue_ring;
                let i = (gy * cols + gx) as usize;
                self.mask[i] = ok as u8;
                if ok {
                    self.hue[i] = if orange { 60 * (g - b) / d } else { 100 };
                    count += 1;
                }
            }
        }
        if count == 0 {
            return Ok(vec![0.0; FIELD_COUNT]);
        }

        // Tutup morfologi: `dilate` ke `tmp`, lalu `erode` ke `closed`.
        // Iterasi berikutnya memakai `closed` sebagai sumber.
        for iteration in 0..CLOSE_ITERATIONS {
            if iteration == 0 {
                dilate(&self.mask, &mut self.tmp, cols, rows);
            } else {
                let closed = std::mem::take(&mut self.closed);
                dilate(&closed, &mut self.tmp, cols, rows);
                self.closed = closed;
            }
            erode(&self.tmp, &mut self.closed, cols, rows);
        }

        let mut best: Option<[f64; 10]> = None;
        let mut best_aspect_error = f32::MAX;
        let mut best_area = 0;
        let mut i = 0;
        while i < self.closed.len() {
            if self.closed[i] == 0 {
                i += 1;
                continue;
            }
            self.closed[i] = 0;
            let mut head = 0usize;
            let mut tail = 0usize;
            self.queue[tail] = i as i32;
            tail += 1;
            let mut min_gx = i as i32 % cols;
            let mut max_gx = min_gx;
            let mut min_gy = i as i32 / cols;
            let mut max_gy = min_gy;
            let mut area = 0;
            let mut sum_r = 0;
            let mut sum_g = 0;
            let mut sum_b = 0;
            let mut hue_count = 0;
            while head < tail {
                let cell = self.queue[head] as usize;
                head += 1;
                let cx = cell as i32 % cols;
                let cy = cell as i32 / cols;
                if cx < min_gx {
                    min_gx = cx;
                }
                if cx > max_gx {
                    max_gx = cx;
                }
                if cy < min_gy {
                    min_gy = cy;
                }
                if cy > max_gy {
                    max_gy = cy;
                }
                area += 1;
                self.hue_samples[hue_count] = self.hue[cell];
                hue_count += 1;
                let p = cy * step * row_stride + cx * step * pixel_stride;
                sum_r += bytes[p as usize] as i32;
                sum_g += bytes[(p + 1) as usize] as i32;
                sum_b += bytes[(p + 2) as usize] as i32;
                if cx > 0 {
                    tail = self.enqueue(cell as i32 - 1, tail);
                }
                if cx + 1 < cols {
                    tail = self.enqueue(cell as i32 + 1, tail);
                }
                if cy > 0 {
                    tail = self.enqueue(cell as i32 - cols, tail);
                }
                if cy + 1 < rows {
                    tail = self.enqueue(cell as i32 + cols, tail);
                }
            }

            let width_px = (max_gx - min_gx + 1) * step;
            let height_px = (max_gy - min_gy + 1) * step;
            if (width_px as f32) < height as f32 * MIN_WIDTH_FRAC_OF_HEIGHT
                || (width_px as f32) > height as f32 * MAX_WIDTH_FRAC_OF_HEIGHT
            {
                i += 1;
                continue;
            }
            let aspect = width_px as f32 / height_px as f32;
            if aspect < MIN_ASPECT || aspect > MAX_ASPECT {
                i += 1;
                continue;
            }
            let bbox_area = (max_gx - min_gx + 1) * (max_gy - min_gy + 1);
            let extent = area as f32 / bbox_area as f32;
            let is_pale_blue_ring = self.hue_samples[hue_count / 2] >= 100;
            if extent
                < if is_pale_blue_ring {
                    MIN_RING_EXTENT
                } else {
                    MIN_EXTENT
                }
            {
                i += 1;
                continue;
            }

            self.hue_samples[..hue_count].sort_unstable();
            let median_hue = self.hue_samples[hue_count / 2];
            if median_hue > MAX_MEDIAN_HUE && !is_pale_blue_ring {
                i += 1;
                continue;
            }

            let center_x = (min_gx * step) as f32 + width_px as f32 / 2.0;
            let center_y = (min_gy * step) as f32 + height_px as f32 / 2.0;
            let zone = zone_at(center_x / width as f32, center_y / height as f32);
            if zone != 0 {
                if self.excluded.len() / EXCLUDED_STRIDE < MAX_EXCLUDED {
                    self.excluded.push(zone as f64);
                    self.excluded.push((center_x / width as f32) as f64);
                    self.excluded.push((center_y / height as f32) as f64);
                    self.excluded.push(width_px as f64);
                    self.excluded.push(height_px as f64);
                }
                i += 1;
                continue;
            }

            let probe = FishProbe {
                bytes,
                pixel_stride,
                row_stride,
                frame_width: width,
                frame_height: height,
                center_x,
                center_y,
                width_px,
                height_px,
            };
            if is_pale_blue_ring && !has_blue_ring_face(&probe) {
                i += 1;
                continue;
            }
            let min_template_score = if is_pale_blue_ring {
                MIN_RING_TEMPLATE_SCORE
            } else {
                MIN_TEMPLATE_SCORE
            };
            if template_score(&probe) < min_template_score {
                i += 1;
                continue;
            }

            let aspect_error = (1.0f32 - aspect).abs();
            let area_px = area * step * step;
            if aspect_error < best_aspect_error - 0.01
                || ((aspect_error - best_aspect_error).abs() <= 0.01 && area_px > best_area)
            {
                best_aspect_error = aspect_error;
                best_area = area_px;
                best = Some([
                    center_x as f64,
                    center_y as f64,
                    width_px as f64,
                    height_px as f64,
                    area_px as f64,
                    median_hue as f64,
                    (sum_r / area) as f64,
                    (sum_g / area) as f64,
                    (sum_b / area) as f64,
                    zone as f64,
                ]);
            }
            i += 1;
        }

        let mut out = vec![0.0; FIELD_COUNT + self.excluded.len()];
        if let Some(fields) = best {
            out[0] = 1.0;
            out[1..10].copy_from_slice(&fields[..9]);
        }
        out[10] = (self.excluded.len() / EXCLUDED_STRIDE) as f64;
        for (index, value) in self.excluded.iter().enumerate() {
            out[FIELD_COUNT + index] = *value;
        }
        Ok(out)
    }

    fn enqueue(&mut self, cell: i32, tail: usize) -> usize {
        if self.closed[cell as usize] != 0 {
            self.closed[cell as usize] = 0;
            self.queue[tail] = cell;
            return tail + 1;
        }
        tail
    }

    fn ensure_buffers(&mut self, cols: i32, rows: i32) {
        let size = (cols * rows) as usize;
        if cols == self.gw && rows == self.gh && size == self.mask.len() {
            return;
        }
        self.gw = cols;
        self.gh = rows;
        self.mask = vec![0; size];
        self.tmp = vec![0; size];
        self.closed = vec![0; size];
        self.hue = vec![0; size];
        self.hue_samples = vec![0; size];
        self.queue = vec![0; size];
    }
}

/// 1-based zone number, 0 when the point is outside every zone.
fn zone_at(x: f32, y: f32) -> i32 {
    for (index, (left, top, right, bottom)) in ZONES.iter().enumerate() {
        if x >= *left && x <= *right && y >= *top && y <= *bottom {
            return index as i32 + 1;
        }
    }
    0
}

fn dilate(src: &[u8], dst: &mut [u8], gw: i32, gh: i32) {
    for y in 0..gh {
        for x in 0..gw {
            let mut any = false;
            'outer: for dy in -1..=1 {
                let yy = y + dy;
                if yy < 0 || yy >= gh {
                    continue;
                }
                for dx in -1..=1 {
                    let xx = x + dx;
                    if xx >= 0 && xx < gw && src[(yy * gw + xx) as usize] != 0 {
                        any = true;
                        break 'outer;
                    }
                }
            }
            dst[(y * gw + x) as usize] = any as u8;
        }
    }
}

fn erode(src: &[u8], dst: &mut [u8], gw: i32, gh: i32) {
    for y in 0..gh {
        for x in 0..gw {
            let mut all = true;
            'outer: for dy in -1..=1 {
                let yy = y + dy;
                if yy < 0 || yy >= gh {
                    all = false;
                    break;
                }
                for dx in -1..=1 {
                    let xx = x + dx;
                    if xx < 0 || xx >= gw || src[(yy * gw + xx) as usize] == 0 {
                        all = false;
                        break 'outer;
                    }
                }
            }
            dst[(y * gw + x) as usize] = all as u8;
        }
    }
}

/// Base64 standar (alfabet `+/`, padding `=` opsional), sama ketat dengan
/// `java.util.Base64.getDecoder()` untuk masukan yang dipakai rekaman.
fn decode_base64(text: &str) -> Result<Vec<u8>, String> {
    let bytes = text.as_bytes();
    let mut out = Vec::with_capacity(bytes.len() / 4 * 3);
    let mut chunk = [0u8; 4];
    let mut len = 0;
    let mut padding = 0;
    for &byte in bytes {
        let value = match byte {
            b'A'..=b'Z' => byte - b'A',
            b'a'..=b'z' => byte - b'a' + 26,
            b'0'..=b'9' => byte - b'0' + 52,
            b'+' => 62,
            b'/' => 63,
            b'=' => {
                padding += 1;
                chunk[len] = 0;
                len += 1;
                if len == 4 {
                    push_chunk(&mut out, chunk, padding)?;
                    len = 0;
                    padding = 0;
                }
                continue;
            }
            _ => {
                return Err(format!(
                    "IllegalArgumentException: Illegal base64 character {byte}"
                ));
            }
        };
        if padding > 0 {
            return Err("IllegalArgumentException: Illegal base64 character 3d".to_string());
        }
        chunk[len] = value;
        len += 1;
        if len == 4 {
            push_chunk(&mut out, chunk, 0)?;
            len = 0;
        }
    }
    if len != 0 {
        return Err(
            "IllegalArgumentException: Input byte array has wrong 4-byte ending unit".to_string(),
        );
    }
    Ok(out)
}

fn push_chunk(out: &mut Vec<u8>, chunk: [u8; 4], padding: usize) -> Result<(), String> {
    if padding > 2 {
        return Err(
            "IllegalArgumentException: Input byte array has wrong 4-byte ending unit".to_string(),
        );
    }
    out.push((chunk[0] << 2) | (chunk[1] >> 4));
    if padding < 2 {
        out.push((chunk[1] << 4) | (chunk[2] >> 2));
    }
    if padding < 1 {
        out.push((chunk[2] << 6) | chunk[3]);
    }
    Ok(())
}

struct FishTemplate {
    width: i32,
    height: i32,
    gray: Vec<f32>,
}

impl FishTemplate {
    fn parse(bytes: &[u8]) -> Option<Self> {
        if bytes.len() < 8 {
            return None;
        }
        let width = i32::from_le_bytes([bytes[0], bytes[1], bytes[2], bytes[3]]);
        let height = i32::from_le_bytes([bytes[4], bytes[5], bytes[6], bytes[7]]);
        if width <= 0 || height <= 0 {
            return None;
        }
        let (w, h) = (width as usize, height as usize);
        if bytes.len() < 8 + w * h {
            return None;
        }
        let gray = bytes[8..8 + w * h].iter().map(|&v| v as f32).collect();
        Some(Self {
            width,
            height,
            gray,
        })
    }

    fn resized(&self, target_width: i32, target_height: i32) -> Vec<f32> {
        if target_width == self.width && target_height == self.height {
            return self.gray.clone();
        }
        let mut out = vec![0.0f32; (target_width * target_height) as usize];
        for y in 0..target_height {
            let sy = (y as f32 + 0.5) * self.height as f32 / target_height as f32 - 0.5;
            let y0 = (sy as i32).clamp(0, self.height - 1);
            let y1 = (y0 + 1).min(self.height - 1);
            let fy = (sy - y0 as f32).clamp(0.0, 1.0);
            for x in 0..target_width {
                let sx = (x as f32 + 0.5) * self.width as f32 / target_width as f32 - 0.5;
                let x0 = (sx as i32).clamp(0, self.width - 1);
                let x1 = (x0 + 1).min(self.width - 1);
                let fx = (sx - x0 as f32).clamp(0.0, 1.0);
                let top = self.gray[(y0 * self.width + x0) as usize] * (1.0 - fx)
                    + self.gray[(y0 * self.width + x1) as usize] * fx;
                let bottom = self.gray[(y1 * self.width + x0) as usize] * (1.0 - fx)
                    + self.gray[(y1 * self.width + x1) as usize] * fx;
                out[(y * target_width + x) as usize] = top * (1.0 - fy) + bottom * fy;
            }
        }
        out
    }
}

fn fish_template() -> Option<&'static FishTemplate> {
    static TEMPLATE: std::sync::OnceLock<Option<FishTemplate>> = std::sync::OnceLock::new();
    TEMPLATE
        .get_or_init(|| FishTemplate::parse(FISH_TEMPLATE_BYTES))
        .as_ref()
}

#[derive(Clone, Copy)]
struct FishProbe<'a> {
    bytes: &'a [u8],
    pixel_stride: i32,
    row_stride: i32,
    frame_width: i32,
    frame_height: i32,
    center_x: f32,
    center_y: f32,
    width_px: i32,
    height_px: i32,
}

fn luma_at(probe: &FishProbe<'_>, x: i32, y: i32) -> f32 {
    if x < 0 || y < 0 || x >= probe.frame_width || y >= probe.frame_height {
        return 0.0;
    }
    let pos = (y * probe.row_stride + x * probe.pixel_stride) as usize;
    let r = probe.bytes[pos] as f32;
    let g = probe.bytes[pos + 1] as f32;
    let b = probe.bytes[pos + 2] as f32;
    0.299 * r + 0.587 * g + 0.114 * b
}

fn has_blue_ring_face(probe: &FishProbe<'_>) -> bool {
    let outer_radius = probe.width_px as f32 * 0.45;
    let face_radius = probe.width_px as f32 * 0.30;
    let mut outer_bright = 0;
    let mut contrast = 0.0;
    for sample in 0..RING_SAMPLE_COUNT {
        let angle = sample as f32 * (2.0 * std::f32::consts::PI / RING_SAMPLE_COUNT as f32);
        let outer = luma_at(
            probe,
            (probe.center_x + angle.cos() * outer_radius) as i32,
            (probe.center_y + angle.sin() * outer_radius) as i32,
        );
        let face = luma_at(
            probe,
            (probe.center_x + angle.cos() * face_radius) as i32,
            (probe.center_y + angle.sin() * face_radius) as i32,
        );
        if outer >= RING_OUTER_LUMA_MIN {
            outer_bright += 1;
        }
        contrast += outer - face;
    }
    outer_bright >= RING_BRIGHT_SAMPLE_MIN
        && contrast / RING_SAMPLE_COUNT as f32 >= RING_CONTRAST_MIN
}

fn template_score(probe: &FishProbe<'_>) -> f32 {
    let FishProbe {
        bytes,
        pixel_stride,
        row_stride,
        frame_width,
        frame_height,
        center_x,
        center_y,
        width_px,
        height_px,
    } = *probe;
    let Some(template) = fish_template() else {
        return 0.0;
    };
    let target_width = ((width_px as f32 * FISH_TEMPLATE_WIDTH_FRAC).round() as i32).max(8);
    let target_height = ((height_px as f32 * FISH_TEMPLATE_HEIGHT_FRAC).round() as i32).max(6);
    if target_width > frame_width || target_height > frame_height {
        return 0.0;
    }
    let sample_step = if target_width >= TEMPLATE_SAMPLE_MIN_WIDTH {
        2
    } else {
        1
    };
    let xs: Vec<i32> = (0..target_width).step_by(sample_step as usize).collect();
    let ys: Vec<i32> = (0..target_height).step_by(sample_step as usize).collect();
    let count = xs.len() * ys.len();
    if count < 8 {
        return 0.0;
    }

    let scaled = template.resized(target_width, target_height);
    let mut template_values = Vec::with_capacity(count);
    let mut template_sum = 0.0f32;
    for &y in &ys {
        for &x in &xs {
            let value = scaled[(y * target_width + x) as usize];
            template_values.push(value);
            template_sum += value;
        }
    }
    let template_mean = template_sum / count as f32;
    let mut template_variance = 0.0f32;
    for value in &template_values {
        let delta = *value - template_mean;
        template_variance += delta * delta;
    }
    if template_variance <= 1e-6 {
        return 0.0;
    }
    let template_norm = template_variance.sqrt();
    for value in &mut template_values {
        *value = (*value - template_mean) / template_norm;
    }

    let mut patch = vec![0.0f32; count];
    let search_radius = ((width_px as f32 * TEMPLATE_SEARCH_FRAC).round() as i32).max(2);
    let base_x = (center_x - target_width as f32 / 2.0).round() as i32;
    let base_y = (center_y - target_height as f32 / 2.0).round() as i32;
    let mut best = -2.0f32;
    for oy in -search_radius..=search_radius {
        for ox in -search_radius..=search_radius {
            let x0 = base_x + ox;
            let y0 = base_y + oy;
            if x0 < 0
                || y0 < 0
                || x0 + target_width > frame_width
                || y0 + target_height > frame_height
            {
                continue;
            }
            let mut p = 0usize;
            let mut patch_sum = 0.0f32;
            for &y in &ys {
                let row = (y0 + y) * row_stride;
                for &x in &xs {
                    let pos = (row + (x0 + x) * pixel_stride) as usize;
                    let r = bytes[pos] as f32;
                    let g = bytes[pos + 1] as f32;
                    let b = bytes[pos + 2] as f32;
                    let luma = 0.299 * r + 0.587 * g + 0.114 * b;
                    patch[p] = luma;
                    p += 1;
                    patch_sum += luma;
                }
            }
            let patch_mean = patch_sum / count as f32;
            let mut patch_variance = 0.0f32;
            let mut dot = 0.0f32;
            for k in 0..count {
                let delta = patch[k] - patch_mean;
                patch_variance += delta * delta;
                dot += delta * template_values[k];
            }
            if patch_variance > 1e-4 {
                let current = dot / patch_variance.sqrt();
                if current > best {
                    best = current;
                }
            }
        }
    }
    best
}

#[cfg(test)]
mod tests {
    use super::*;

    fn base64_rgba(width: i32, height: i32, blobs: &[(i32, i32, i32, i32)]) -> String {
        base64_encode(&rgba_bytes(width, height, blobs, true))
    }

    fn rgba_bytes(
        width: i32,
        height: i32,
        blobs: &[(i32, i32, i32, i32)],
        with_fish: bool,
    ) -> Vec<u8> {
        let stride = width * 4;
        let mut bytes = vec![0u8; (stride * height) as usize];
        for y in 0..height {
            for x in 0..width {
                let inside = blobs
                    .iter()
                    .any(|&(x0, y0, x1, y1)| x >= x0 && x < x1 && y >= y0 && y < y1);
                let (r, g, b) = if inside { (255, 130, 70) } else { (30, 40, 30) };
                let p = (y * stride + x * 4) as usize;
                bytes[p] = r;
                bytes[p + 1] = g;
                bytes[p + 2] = b;
                bytes[p + 3] = 255;
            }
        }
        if with_fish {
            for &blob in blobs {
                paint_fish(&mut bytes, width, height, stride, blob);
            }
        }
        bytes
    }

    fn paint_fish(
        bytes: &mut [u8],
        width: i32,
        height: i32,
        stride: i32,
        blob: (i32, i32, i32, i32),
    ) {
        let Some(template) = fish_template() else {
            return;
        };
        let (x0, y0, x1, y1) = blob;
        let (bw, bh) = (x1 - x0, y1 - y0);
        let tw = ((bw as f32 * FISH_TEMPLATE_WIDTH_FRAC).round() as i32).max(8);
        let th = ((bh as f32 * FISH_TEMPLATE_HEIGHT_FRAC).round() as i32).max(6);
        let scaled = template.resized(tw, th);
        let left = x0 + (bw - tw) / 2;
        let top = y0 + (bh - th) / 2;
        for y in 0..th {
            for x in 0..tw {
                let px = left + x;
                let py = top + y;
                if px < 0 || py < 0 || px >= width || py >= height {
                    continue;
                }
                let value = scaled[(y * tw + x) as usize] as u8;
                let p = (py * stride + px * 4) as usize;
                bytes[p] = value;
                bytes[p + 1] = value;
                bytes[p + 2] = value;
            }
        }
    }

    fn base64_encode(bytes: &[u8]) -> String {
        const ALPHABET: &[u8; 64] =
            b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        let mut out = String::new();
        for chunk in bytes.chunks(3) {
            let b = [
                chunk[0],
                chunk.get(1).copied().unwrap_or(0),
                chunk.get(2).copied().unwrap_or(0),
            ];
            out.push(ALPHABET[(b[0] >> 2) as usize] as char);
            out.push(ALPHABET[(((b[0] & 0x03) << 4) | (b[1] >> 4)) as usize] as char);
            if chunk.len() > 1 {
                out.push(ALPHABET[(((b[1] & 0x0F) << 2) | (b[2] >> 6)) as usize] as char);
            } else {
                out.push('=');
            }
            if chunk.len() > 2 {
                out.push(ALPHABET[(b[2] & 0x3F) as usize] as char);
            } else {
                out.push('=');
            }
        }
        out
    }

    #[test]
    fn base64_round_trip() {
        let bytes: Vec<u8> = (0..=255).collect();
        assert_eq!(decode_base64(&base64_encode(&bytes)).unwrap(), bytes);
        assert_eq!(decode_base64("").unwrap(), Vec::<u8>::new());
        assert!(decode_base64("bukan base64!").is_err());
    }

    #[test]
    fn no_blob_returns_zeros() {
        let got = scan(base64_rgba(180, 400, &[]), 4, 720, 180, 400).unwrap();
        assert_eq!(got.len(), FIELD_COUNT);
        assert!(got.iter().all(|v| *v == 0.0));
    }

    #[test]
    fn center_blob_is_found() {
        let got = scan(
            base64_rgba(180, 400, &[(58, 170, 122, 230)]),
            4,
            720,
            180,
            400,
        )
        .unwrap();
        assert_eq!(got[0], 1.0);
        assert_eq!(&got[1..4], &[92.0, 202.0, 64.0]);
        assert_eq!(got[10], 0.0);
    }

    #[test]
    fn orange_blob_without_fish_is_rejected() {
        let got = scan(
            base64_encode(&rgba_bytes(180, 400, &[(58, 170, 122, 230)], false)),
            4,
            720,
            180,
            400,
        )
        .unwrap();
        assert_eq!(got[0], 0.0);
    }

    #[test]
    fn excluded_blob_is_reported_not_returned() {
        let got = scan(
            base64_rgba(180, 400, &[(0, 130, 62, 190)]),
            4,
            720,
            180,
            400,
        )
        .unwrap();
        assert_eq!(got[0], 0.0);
        assert_eq!(got[10], 1.0);
        assert_eq!(got[11], 2.0);
        assert!((got[12] - 0.18888889).abs() < 1e-6);
    }

    #[test]
    fn tiny_buffer_is_an_error() {
        assert!(scan(base64_rgba(180, 400, &[]), 4, 720, 180, 400).is_ok());
        let err = Scanner::new()
            .scan(&[0u8; 8], 4, 720, 180, 400)
            .unwrap_err();
        assert!(err.starts_with("IllegalArgumentException: "));
    }
}
