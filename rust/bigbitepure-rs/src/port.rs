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
                let ok = r >= MIN_RED
                    && g >= b
                    && d > 0
                    && d * 100 >= min_sat
                    && d * 100 <= max_sat
                    && q >= MIN_HUE_Q_NUM * d
                    && q <= MAX_HUE_Q_NUM * d;
                let i = (gy * cols + gx) as usize;
                self.mask[i] = ok as u8;
                if ok {
                    self.hue[i] = 60 * (g - b) / d;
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
            if extent < MIN_EXTENT {
                i += 1;
                continue;
            }

            self.hue_samples[..hue_count].sort_unstable();
            let median_hue = self.hue_samples[hue_count / 2];
            if median_hue > MAX_MEDIAN_HUE {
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

#[cfg(test)]
mod tests {
    use super::*;

    fn base64_rgba(width: i32, height: i32, blobs: &[(i32, i32, i32, i32)]) -> String {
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
        base64_encode(&bytes)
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
