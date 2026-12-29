//! The Rust port of `app/src/main/java/com/fishbot/vision/BigBitePure.kt`.
//!
//! Port dari `BigBiteDetector.scan`: downscale 2x, cari blob biru dongker
//! berbentuk belah ketupat (lubang ikan ditutup lewat flood-fill dari luar
//! bbox), lalu validasi bingkai emas di empat sisi miring. Tidak ada template
//! ikan. Konstanta tuning disalin dari `control/BigBiteTuning.kt`.
//!
//! `ByteArray` belum bisa lewat wire Java, jadi `scan` menerima isi buffer
//! sebagai base64. Jalur JNI memakai [`Scanner::scan`] langsung di atas slice
//! byte tanpa salinan dan tanpa decode.

#![forbid(unsafe_code)]

/// Downscale per sumbu (`BigBiteTuning.SAMPLE_STEP`).
pub const SAMPLE_STEP: i32 = 2;

const NAVY_MAX_R: i32 = 60;
const NAVY_MAX_G: i32 = 75;
const NAVY_MIN_B: i32 = 30;
const NAVY_MAX_B: i32 = 125;
const NAVY_MIN_B_MINUS_R: i32 = 15;
const NAVY_MIN_B_MINUS_G: i32 = 10;

const GOLD_MIN_R: i32 = 150;
const GOLD_MIN_G: i32 = 90;
const GOLD_MAX_G: i32 = 245;
const GOLD_MIN_B: i32 = 20;
const GOLD_MAX_B: i32 = 165;
const GOLD_MIN_R_MINUS_G: i32 = 10;
const GOLD_MIN_G_MINUS_B: i32 = 20;
const GOLD_MIN_R_MINUS_B: i32 = 55;
const GOLD_MAX_OUT_FRAC: f32 = 0.20;
const GOLD_INWARD_FRAC: f32 = 0.03;
const GOLD_MIN_SIDE_HITS: i32 = 4;
const GOLD_SAMPLE_T: [f32; 5] = [0.25, 0.375, 0.5, 0.625, 0.75];

const MIN_DIAMOND_FRAC_OF_HEIGHT: f32 = 0.15;
const MAX_DIAMOND_FRAC_OF_HEIGHT: f32 = 0.34;
const MIN_ASPECT: f32 = 0.82;
const MAX_ASPECT: f32 = 1.22;
const MIN_DIAMOND_EXTENT: f32 = 0.38;
const MAX_DIAMOND_EXTENT: f32 = 0.62;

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

/// State yang dipakai ulang antar frame di jalur JNI (buffer turunan 2x).
#[derive(Default)]
pub struct Scanner {
    gw: i32,
    gh: i32,
    mask: Vec<u8>,
    mark: Vec<i32>,
    mark_gen: i32,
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
                let p = (row_base + gx * step * pixel_stride) as usize;
                let r = bytes[p] as i32;
                let g = bytes[p + 1] as i32;
                let b = bytes[p + 2] as i32;
                let ok = is_navy(r, g, b);
                let i = (gy * cols + gx) as usize;
                self.mask[i] = ok as u8;
                if ok {
                    count += 1;
                }
            }
        }
        if count == 0 {
            return Ok(vec![0.0; FIELD_COUNT]);
        }

        let min_size = height as f32 * MIN_DIAMOND_FRAC_OF_HEIGHT;
        let max_size = height as f32 * MAX_DIAMOND_FRAC_OF_HEIGHT;
        let mut best: Option<[f64; 10]> = None;
        let mut best_aspect_error = f32::MAX;
        let mut best_area = 0i32;

        for gy in 0..rows {
            for gx in 0..cols {
                let start = gy * cols + gx;
                if self.mask[start as usize] == 0 {
                    continue;
                }
                self.mask[start as usize] = 0;
                let mut head = 0usize;
                let mut tail = 0usize;
                self.queue[tail] = start;
                tail += 1;
                let mut min_gx = gx;
                let mut max_gx = gx;
                let mut min_gy = gy;
                let mut max_gy = gy;
                let mut area = 0i32;
                let mut sum_r = 0i32;
                let mut sum_g = 0i32;
                let mut sum_b = 0i32;
                while head < tail {
                    let cell = self.queue[head];
                    head += 1;
                    let cx = cell % cols;
                    let cy = cell / cols;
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
                    let p = (cy * step * row_stride + cx * step * pixel_stride) as usize;
                    sum_r += bytes[p] as i32;
                    sum_g += bytes[p + 1] as i32;
                    sum_b += bytes[p + 2] as i32;
                    if cx > 0 {
                        let n = cell - 1;
                        if self.mask[n as usize] != 0 {
                            self.mask[n as usize] = 0;
                            self.queue[tail] = n;
                            tail += 1;
                        }
                    }
                    if cx + 1 < cols {
                        let n = cell + 1;
                        if self.mask[n as usize] != 0 {
                            self.mask[n as usize] = 0;
                            self.queue[tail] = n;
                            tail += 1;
                        }
                    }
                    if cy > 0 {
                        let n = cell - cols;
                        if self.mask[n as usize] != 0 {
                            self.mask[n as usize] = 0;
                            self.queue[tail] = n;
                            tail += 1;
                        }
                    }
                    if cy + 1 < rows {
                        let n = cell + cols;
                        if self.mask[n as usize] != 0 {
                            self.mask[n as usize] = 0;
                            self.queue[tail] = n;
                            tail += 1;
                        }
                    }
                }

                let width_px = (max_gx - min_gx + 1) * step;
                let height_px = (max_gy - min_gy + 1) * step;
                if (width_px as f32) < min_size
                    || (width_px as f32) > max_size
                    || (height_px as f32) < min_size
                    || (height_px as f32) > max_size
                {
                    continue;
                }
                let aspect = width_px as f32 / height_px as f32;
                if !(MIN_ASPECT..=MAX_ASPECT).contains(&aspect) {
                    continue;
                }

                // Tutup lubang ikan dengan flood-fill dari tepi bbox.
                self.mark_gen += 2;
                if self.mark_gen > i32::MAX - 4 {
                    self.mark.fill(0);
                    self.mark_gen = 2;
                }
                let comp_stamp = self.mark_gen;
                let out_stamp = self.mark_gen + 1;
                for k in 0..tail {
                    let cell = self.queue[k] as usize;
                    self.mark[cell] = comp_stamp;
                }
                let mut out_head = 0usize;
                let mut out_tail = 0usize;
                for x in min_gx..=max_gx {
                    let top = min_gy * cols + x;
                    if self.mark[top as usize] != comp_stamp
                        && self.mark[top as usize] != out_stamp
                    {
                        self.mark[top as usize] = out_stamp;
                        self.queue[out_tail] = top;
                        out_tail += 1;
                    }
                    let bottom = max_gy * cols + x;
                    if self.mark[bottom as usize] != comp_stamp
                        && self.mark[bottom as usize] != out_stamp
                    {
                        self.mark[bottom as usize] = out_stamp;
                        self.queue[out_tail] = bottom;
                        out_tail += 1;
                    }
                }
                for y in min_gy..=max_gy {
                    let left = y * cols + min_gx;
                    if self.mark[left as usize] != comp_stamp
                        && self.mark[left as usize] != out_stamp
                    {
                        self.mark[left as usize] = out_stamp;
                        self.queue[out_tail] = left;
                        out_tail += 1;
                    }
                    let right = y * cols + max_gx;
                    if self.mark[right as usize] != comp_stamp
                        && self.mark[right as usize] != out_stamp
                    {
                        self.mark[right as usize] = out_stamp;
                        self.queue[out_tail] = right;
                        out_tail += 1;
                    }
                }
                while out_head < out_tail {
                    let cell = self.queue[out_head];
                    out_head += 1;
                    let cx = cell % cols;
                    let cy = cell / cols;
                    if cx > min_gx {
                        let n = cell - 1;
                        if self.mark[n as usize] != comp_stamp
                            && self.mark[n as usize] != out_stamp
                        {
                            self.mark[n as usize] = out_stamp;
                            self.queue[out_tail] = n;
                            out_tail += 1;
                        }
                    }
                    if cx < max_gx {
                        let n = cell + 1;
                        if self.mark[n as usize] != comp_stamp
                            && self.mark[n as usize] != out_stamp
                        {
                            self.mark[n as usize] = out_stamp;
                            self.queue[out_tail] = n;
                            out_tail += 1;
                        }
                    }
                    if cy > min_gy {
                        let n = cell - cols;
                        if self.mark[n as usize] != comp_stamp
                            && self.mark[n as usize] != out_stamp
                        {
                            self.mark[n as usize] = out_stamp;
                            self.queue[out_tail] = n;
                            out_tail += 1;
                        }
                    }
                    if cy < max_gy {
                        let n = cell + cols;
                        if self.mark[n as usize] != comp_stamp
                            && self.mark[n as usize] != out_stamp
                        {
                            self.mark[n as usize] = out_stamp;
                            self.queue[out_tail] = n;
                            out_tail += 1;
                        }
                    }
                }

                let bbox_cells = (max_gx - min_gx + 1) * (max_gy - min_gy + 1);
                let filled_cells = bbox_cells - out_tail as i32;
                let extent = filled_cells as f32 / bbox_cells as f32;
                if !(MIN_DIAMOND_EXTENT..=MAX_DIAMOND_EXTENT).contains(&extent) {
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
                    continue;
                }

                if !has_gold_frame(
                    bytes,
                    pixel_stride,
                    row_stride,
                    width,
                    height,
                    center_x,
                    center_y,
                    width_px,
                    height_px,
                ) {
                    continue;
                }

                let aspect_error = (1.0f32 - aspect).abs();
                let area_px = filled_cells * step * step;
                if aspect_error < best_aspect_error - 0.01
                    || ((aspect_error - best_aspect_error).abs() <= 0.01 && area_px > best_area)
                {
                    best_aspect_error = aspect_error;
                    best_area = area_px;
                    let avg_r = sum_r / area;
                    let avg_g = sum_g / area;
                    let avg_b = sum_b / area;
                    best = Some([
                        center_x as f64,
                        center_y as f64,
                        width_px as f64,
                        height_px as f64,
                        area_px as f64,
                        blue_hue(avg_r, avg_g, avg_b) as f64,
                        avg_r as f64,
                        avg_g as f64,
                        avg_b as f64,
                        0.0,
                    ]);
                }
            }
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

    fn ensure_buffers(&mut self, cols: i32, rows: i32) {
        let size = (cols * rows) as usize;
        if cols == self.gw && rows == self.gh && size == self.mask.len() {
            return;
        }
        self.gw = cols;
        self.gh = rows;
        self.mask = vec![0; size];
        self.mark = vec![0; size];
        self.queue = vec![0; size];
        self.mark_gen = 0;
    }
}

fn is_navy(r: i32, g: i32, b: i32) -> bool {
    r <= NAVY_MAX_R
        && g <= NAVY_MAX_G
        && (NAVY_MIN_B..=NAVY_MAX_B).contains(&b)
        && b - r >= NAVY_MIN_B_MINUS_R
        && b - g >= NAVY_MIN_B_MINUS_G
}

fn is_gold(r: i32, g: i32, b: i32) -> bool {
    r >= GOLD_MIN_R
        && (GOLD_MIN_G..=GOLD_MAX_G).contains(&g)
        && (GOLD_MIN_B..=GOLD_MAX_B).contains(&b)
        && r - g >= GOLD_MIN_R_MINUS_G
        && g - b >= GOLD_MIN_G_MINUS_B
        && r - b >= GOLD_MIN_R_MINUS_B
}

#[allow(clippy::too_many_arguments)]
fn has_gold_frame(
    bytes: &[u8],
    pixel_stride: i32,
    row_stride: i32,
    width: i32,
    height: i32,
    center_x: f32,
    center_y: f32,
    width_px: i32,
    height_px: i32,
) -> bool {
    let rx = width_px as f32 * 0.5;
    let ry = height_px as f32 * 0.5;
    let min_r = rx.min(ry);
    if min_r < 4.0 {
        return false;
    }
    let max_out = 4i32.max((GOLD_MAX_OUT_FRAC * min_r) as i32);
    let inward = 2i32.max((GOLD_INWARD_FRAC * min_r) as i32);
    for side in 0..4 {
        let sx = if side == 0 || side == 1 { 1.0f32 } else { -1.0 };
        let sy = if side == 0 || side == 3 { -1.0f32 } else { 1.0 };
        let mut hits = 0;
        for &t in &GOLD_SAMPLE_T {
            let dx = t * rx;
            let dy = (1.0 - t) * ry;
            let denom = (dx * dx + dy * dy).sqrt().max(1.0);
            let mut found = false;
            let mut ni = -inward;
            while ni <= max_out && !found {
                let n = 1.0 + ni as f32 / denom;
                let x = (center_x + sx * t * rx * n).round() as i32;
                let y = (center_y + sy * (1.0 - t) * ry * n).round() as i32;
                if x >= 0 && y >= 0 && x < width && y < height {
                    let p = y * row_stride + x * pixel_stride;
                    let r = bytes[p as usize] as i32;
                    let g = bytes[(p + 1) as usize] as i32;
                    let b = bytes[(p + 2) as usize] as i32;
                    if is_gold(r, g, b) {
                        found = true;
                    }
                }
                ni += 1;
            }
            if found {
                hits += 1;
            }
        }
        if hits < GOLD_MIN_SIDE_HITS {
            return false;
        }
    }
    true
}

fn blue_hue(r: i32, g: i32, b: i32) -> i32 {
    let max_c = r.max(g.max(b));
    let min_c = r.min(g.min(b));
    let delta = max_c - min_c;
    if delta <= 0 {
        return 0;
    }
    let h = if max_c == r {
        60.0 * (((g - b) as f32 / delta as f32) % 6.0)
    } else if max_c == g {
        60.0 * (((b - r) as f32 / delta as f32) + 2.0)
    } else {
        60.0 * (((r - g) as f32 / delta as f32) + 4.0)
    };
    ((h % 360.0 + 360.0) % 360.0) as i32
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

#[cfg(test)]
mod tests {
    use super::*;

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

    fn diamond_frame(
        width: i32,
        height: i32,
        cx: i32,
        cy: i32,
        inner_r: f32,
        with_gold: bool,
        with_fish: bool,
    ) -> Vec<u8> {
        let stride = width * 4;
        let mut bytes = vec![0u8; (stride * height) as usize];
        for y in 0..height {
            for x in 0..width {
                let dx = (x - cx) as f32;
                let dy = (y - cy) as f32;
                let mut rgb = (40u8, 128u8, 165u8);
                let d = dx.abs() / inner_r + dy.abs() / inner_r;
                let fish = with_fish && dx.abs() < inner_r * 0.35 && dy.abs() < inner_r * 0.35;
                if d <= 1.0 && !fish {
                    rgb = (12, 27, 63);
                } else if with_gold && d > 1.0 && d <= 1.12 {
                    rgb = (250, 207, 98);
                }
                let p = (y * stride + x * 4) as usize;
                bytes[p] = rgb.0;
                bytes[p + 1] = rgb.1;
                bytes[p + 2] = rgb.2;
                bytes[p + 3] = 255;
            }
        }
        bytes
    }

    #[test]
    fn base64_round_trip() {
        let bytes: Vec<u8> = (0..=255).collect();
        assert_eq!(decode_base64(&base64_encode(&bytes)).unwrap(), bytes);
        assert_eq!(decode_base64("").unwrap(), Vec::<u8>::new());
        assert!(decode_base64("bukan base64!").is_err());
    }

    #[test]
    fn no_diamond_returns_zeros() {
        let bytes = diamond_frame(400, 180, 200, 90, 22.0, false, false);
        let got = scan(base64_encode(&bytes), 4, 400 * 4, 400, 180).unwrap();
        assert_eq!(got.len(), FIELD_COUNT);
        assert!(got.iter().all(|v| *v == 0.0));
    }

    #[test]
    fn navy_diamond_with_gold_frame_is_found() {
        let bytes = diamond_frame(400, 180, 200, 90, 22.0, true, true);
        let got = scan(base64_encode(&bytes), 4, 400 * 4, 400, 180).unwrap();
        assert_eq!(got[0], 1.0);
        assert!((got[1] - 200.0).abs() <= 4.0);
        assert!((got[2] - 90.0).abs() <= 4.0);
        assert!(got[3] >= 30.0 && got[3] <= 55.0);
        assert!(got[4] >= 30.0 && got[4] <= 55.0);
        assert_eq!(got[10], 0.0);
    }

    #[test]
    fn diamond_without_gold_frame_is_rejected() {
        let bytes = diamond_frame(400, 180, 200, 90, 22.0, false, true);
        let got = scan(base64_encode(&bytes), 4, 400 * 4, 400, 180).unwrap();
        assert_eq!(got[0], 0.0);
    }

    #[test]
    fn excluded_diamond_is_reported_not_returned() {
        let bytes = diamond_frame(400, 180, 60, 90, 22.0, true, true);
        let got = scan(base64_encode(&bytes), 4, 400 * 4, 400, 180).unwrap();
        assert_eq!(got[0], 0.0);
        assert_eq!(got[10], 1.0);
        assert_eq!(got[11], 2.0);
    }

    #[test]
    fn tiny_buffer_is_an_error() {
        let bytes = diamond_frame(400, 180, 200, 90, 22.0, false, false);
        assert!(scan(base64_encode(&bytes), 4, 400 * 4, 400, 180).is_ok());
        let err = Scanner::new()
            .scan(&[0u8; 8], 4, 400 * 4, 400, 180)
            .unwrap_err();
        assert!(err.starts_with("IllegalArgumentException: "));
    }
}
