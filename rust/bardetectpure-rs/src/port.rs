//! The Rust port of `app/src/main/java/com/fishbot/vision/BarDetectPure.kt`.
//!
//! Replace each `unimplemented!` with the port of the source function. Return `Err` where
//! the source throws or raises: the caller gets an error there too. After changing a
//! signature, run `rust-anything refresh` to regenerate the bindings. `rust-anything diff` checks
//! behavior against what the source recorded.

#![forbid(unsafe_code)]

/// Port of `readBar` (`app/src/main/java/com/fishbot/vision/BarDetectPure.kt:14`).
///
/// Semua aritmatika float dihitung di `f32` seperti Kotlin, lalu dilebarkan ke
/// `f64` saat keluar. Operasi `Int` memakai `wrapping_*` karena JVM membungkus
/// overflow, dan akses `argb` di luar batas mengembalikan error seperti
/// `ArrayIndexOutOfBoundsException`.
#[allow(clippy::too_many_arguments)] // Signature mengikuti adapter Kotlin; binding JNI dibuat dari sini.
pub fn read_bar(
    argb: Vec<i64>,
    width: i64,
    height: i64,
    bar_left: f64,
    bar_top: f64,
    bar_right: f64,
    bar_bottom: f64,
    column_inset: f64,
    box_luma_margin: f64,
    box_green_margin: f64,
    fish_luma_margin: f64,
    fish_green_margin: f64,
    min_box_span_ratio: f64,
    min_box_confidence: f64,
) -> Result<Vec<f64>, String> {
    let pixels: Vec<i32> = argb.into_iter().map(|v| v as i32).collect();
    read_bar_slice(
        &pixels,
        width,
        height,
        bar_left,
        bar_top,
        bar_right,
        bar_bottom,
        column_inset,
        box_luma_margin,
        box_green_margin,
        fish_luma_margin,
        fish_green_margin,
        min_box_span_ratio,
        min_box_confidence,
    )
}

/// Inti [`read_bar`] di atas slice `i32` asli `IntArray` Kotlin, dipakai jalur
/// JNI supaya piksel tidak disalin ke `i64`. Modul terpisah agar harness
/// rust-anything tidak menganggapnya export tambahan.
pub mod core_api {
    #[allow(clippy::too_many_arguments)]
    pub fn read_bar_i32(
        argb: &[i32],
        width: i64,
        height: i64,
        bar_left: f64,
        bar_top: f64,
        bar_right: f64,
        bar_bottom: f64,
        column_inset: f64,
        box_luma_margin: f64,
        box_green_margin: f64,
        fish_luma_margin: f64,
        fish_green_margin: f64,
        min_box_span_ratio: f64,
        min_box_confidence: f64,
    ) -> Result<Vec<f64>, String> {
        super::read_bar_slice(
            argb,
            width,
            height,
            bar_left,
            bar_top,
            bar_right,
            bar_bottom,
            column_inset,
            box_luma_margin,
            box_green_margin,
            fish_luma_margin,
            fish_green_margin,
            min_box_span_ratio,
            min_box_confidence,
        )
    }
}

#[allow(clippy::too_many_arguments)]
fn read_bar_slice(
    argb: &[i32],
    width: i64,
    height: i64,
    bar_left: f64,
    bar_top: f64,
    bar_right: f64,
    bar_bottom: f64,
    column_inset: f64,
    box_luma_margin: f64,
    box_green_margin: f64,
    fish_luma_margin: f64,
    fish_green_margin: f64,
    min_box_span_ratio: f64,
    min_box_confidence: f64,
) -> Result<Vec<f64>, String> {
    // Frame(width, height, argb) di Kotlin.
    let w = width as i32;
    let h = height as i32;
    if w <= 0 || h <= 0 {
        return Err("IllegalArgumentException: frame size harus > 0".to_string());
    }
    let needed = w.wrapping_mul(h);
    if (argb.len() as i64) < needed as i64 {
        return Err("IllegalArgumentException: buffer terlalu kecil".to_string());
    }

    let pixel = |x: i32, y: i32| -> Result<i32, String> {
        let index = y.wrapping_mul(w).wrapping_add(x);
        if index < 0 || index as usize >= argb.len() {
            return Err(format!(
                "ArrayIndexOutOfBoundsException: Index {index} out of bounds for length {}",
                argb.len()
            ));
        }
        Ok(argb[index as usize])
    };

    // NormRect.toPixels(frameWidth, frameHeight).
    let fw = (w - 1) as f32;
    let fh = (h - 1) as f32;
    let roi_left = (((bar_left as f32) * fw) as i32).clamp(0, w - 1);
    let roi_top = (((bar_top as f32) * fh) as i32).clamp(0, h - 1);
    let roi_right = (((bar_right as f32) * fw) as i32).clamp(roi_left, w - 1);
    let roi_bottom = (((bar_bottom as f32) * fh) as i32).clamp(roi_top, h - 1);
    let roi_width = roi_right.wrapping_sub(roi_left).wrapping_add(1);
    let rows = roi_bottom.wrapping_sub(roi_top).wrapping_add(1);

    // Kolom border dilewati supaya tint di tepi tidak menggeser rata-rata baris.
    let col_inset = ((roi_width as f32) * (column_inset as f32)) as i32;
    let left = roi_left.wrapping_add(col_inset);
    let right = roi_right.wrapping_sub(col_inset);
    if right <= left {
        return Ok(Vec::new());
    }
    if rows < 0 {
        return Err(format!("NegativeArraySizeException: {rows}"));
    }
    if rows == 0 {
        return Ok(Vec::new());
    }
    let rows_usize = rows as usize;

    let columns = right.wrapping_sub(left).wrapping_add(1) as f32;
    let mut row_luma = vec![0f32; rows_usize];
    let mut row_green = vec![0f32; rows_usize];
    for i in 0..rows_usize {
        let y = roi_top.wrapping_add(i as i32);
        let mut sum_l = 0f32;
        let mut sum_g = 0f32;
        let mut x = left;
        loop {
            let color = pixel(x, y)?;
            sum_l += luma(color);
            sum_g += green_excess(color);
            if x == right {
                break;
            }
            x = x.wrapping_add(1);
        }
        row_luma[i] = sum_l / columns;
        row_green[i] = sum_g / columns;
    }
    let median_l = median(&row_luma);
    let median_g = median(&row_green);

    let box_flags: Vec<bool> = (0..rows_usize)
        .map(|i| {
            row_luma[i] > median_l + box_luma_margin as f32
                && row_green[i] > median_g + box_green_margin as f32
        })
        .collect();
    let fish_flags: Vec<bool> = (0..rows_usize)
        .map(|i| {
            row_luma[i] < median_l - fish_luma_margin as f32
                && row_green[i] < median_g - fish_green_margin as f32
        })
        .collect();

    let Some(box_first) = box_flags.iter().position(|&f| f) else {
        return Ok(Vec::new());
    };
    let box_last = box_flags.iter().rposition(|&f| f).unwrap_or(box_first);
    let box_span = (box_last - box_first + 1) as i32;
    if (box_span as f32) < (rows as f32) * (min_box_span_ratio as f32) {
        return Ok(Vec::new());
    }
    let box_hits = box_flags.iter().filter(|&&f| f).count();
    let box_confidence = box_hits as f32 / box_span as f32;
    if box_confidence < min_box_confidence as f32 {
        return Ok(Vec::new());
    }

    // Ikan adalah satu gumpalan gelap; box boleh membungkusnya, jadi box tetap
    // memakai rentang penuh sedangkan ikan memakai run terpanjang.
    let mut fish_start = -1i32;
    let mut fish_len = 0i32;
    let mut run_start = -1i32;
    // Sentinel `false` di ujung menutup run terakhir.
    for (i, flag) in fish_flags
        .iter()
        .copied()
        .enumerate()
        .chain(std::iter::once((rows_usize, false)))
    {
        if flag {
            if run_start < 0 {
                run_start = i as i32;
            }
        } else if run_start >= 0 {
            let len = i as i32 - run_start;
            if len > fish_len {
                fish_len = len;
                fish_start = run_start;
            }
            run_start = -1;
        }
    }

    let box_top = roi_top.wrapping_add(box_first as i32);
    let box_bottom = roi_top.wrapping_add(box_last as i32);
    let fish_y = if fish_len > 0 {
        roi_top
            .wrapping_add(fish_start)
            .wrapping_add((fish_len - 1) / 2)
    } else {
        -1
    };
    let fish_confidence = if fish_len > 0 { 1f32 } else { 0f32 };
    Ok(vec![
        box_top as f64,
        box_bottom as f64,
        fish_y as f64,
        box_confidence as f64,
        fish_confidence as f64,
    ])
}

/// `FloatArray.sortedArray()` lalu ambil elemen tengah.
fn median(values: &[f32]) -> f32 {
    let mut sorted = values.to_vec();
    sorted.sort_by(|a, b| a.total_cmp(b));
    sorted[sorted.len() / 2]
}

fn luma(argb: i32) -> f32 {
    let r = ((argb as u32) >> 16) & 0xFF;
    let g = ((argb as u32) >> 8) & 0xFF;
    let b = (argb as u32) & 0xFF;
    0.299f32 * r as f32 + 0.587f32 * g as f32 + 0.114f32 * b as f32
}

fn green_excess(argb: i32) -> f32 {
    let r = ((argb as u32) >> 16) & 0xFF;
    let g = ((argb as u32) >> 8) & 0xFF;
    let b = (argb as u32) & 0xFF;
    g as f32 - (r + b) as f32 * 0.5f32
}

#[cfg(test)]
mod tests {
    use super::*;

    fn default_cal() -> [f64; 11] {
        [
            0.6, 0.31667, 0.6331, 0.81805, 0.25, 2.0, 15.0, 8.0, 10.0, 0.06, 0.4,
        ]
    }

    fn call(argb: Vec<i64>, w: i64, h: i64, cal: [f64; 11]) -> Result<Vec<f64>, String> {
        read_bar(
            argb, w, h, cal[0], cal[1], cal[2], cal[3], cal[4], cal[5], cal[6], cal[7], cal[8],
            cal[9], cal[10],
        )
    }

    #[test]
    fn frame_size_error() {
        let err = call(Vec::new(), 0, 10, default_cal()).unwrap_err();
        assert!(err.starts_with("IllegalArgumentException:"));
    }

    #[test]
    fn buffer_too_small_error() {
        let err = call(vec![0; 3], 10, 10, default_cal()).unwrap_err();
        assert!(err.starts_with("IllegalArgumentException:"));
    }

    #[test]
    fn empty_frame_has_no_bar() {
        let got = call(vec![0; 120 * 400], 120, 400, default_cal()).unwrap();
        assert!(got.is_empty());
    }

    #[test]
    fn i32_core_matches_vec_adapter() {
        let mut pixels = vec![0i64; 120 * 400];
        for y in 100..260 {
            for x in 72..76 {
                let color: i64 = if (130..175).contains(&y) {
                    0x468C50
                } else {
                    0x284632
                };
                pixels[y * 120 + x] = color;
            }
        }
        let expected = call(pixels.clone(), 120, 400, default_cal()).unwrap();
        let pixels32: Vec<i32> = pixels.into_iter().map(|v| v as i32).collect();
        let got = core_api::read_bar_i32(
            &pixels32,
            120,
            400,
            default_cal()[0],
            default_cal()[1],
            default_cal()[2],
            default_cal()[3],
            default_cal()[4],
            default_cal()[5],
            default_cal()[6],
            default_cal()[7],
            default_cal()[8],
            default_cal()[9],
            default_cal()[10],
        )
        .unwrap();
        assert_eq!(expected, got);
    }
}
