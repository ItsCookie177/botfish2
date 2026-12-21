//! The Rust port of `app/src/main/java/com/fishbot/vision/FrameVisionPure.kt`.
//!
//! Semua aritmatika float dihitung di `f32` seperti Kotlin, lalu dilebarkan ke
//! `f64` saat keluar. Operasi `Int` memakai `wrapping_*` karena JVM membungkus
//! overflow.

#![forbid(unsafe_code)]

const IDLE: i32 = 0;
const CASTING: i32 = 1;
const WAITING: i32 = 2;
const MINIGAME: i32 = 4;
const RESULT: i32 = 5;

/// `PanelKind`: NONE = 0, RESULT = 1, PROFILE = 2.
const PANEL_NONE: i32 = 0;
const PANEL_RESULT: i32 = 1;
const PANEL_PROFILE: i32 = 2;

/// Enam titik di dalam tombol aksi, sama dengan `Calibration.Default.statePoints`.
const STATE_POINTS: [(f32, f32); 6] = [
    (0.8875, 0.8125),
    (0.96875, 0.8125),
    (0.925, 0.7569),
    (0.925, 0.9375),
    (0.9, 0.9236),
    (0.95625, 0.9236),
];

/// `Calibration.Default.popupCreamPoints`, di luar teks dan gambar popup.
const CREAM_POINTS: [(f32, f32); 13] = [
    (0.06, 0.06),
    (0.94, 0.06),
    (0.06, 0.2),
    (0.94, 0.2),
    (0.06, 0.5),
    (0.94, 0.5),
    (0.06, 0.8),
    (0.94, 0.8),
    (0.06, 0.88),
    (0.2, 0.88),
    (0.5, 0.88),
    (0.8, 0.88),
    (0.94, 0.88),
];

/// Kalibrasi yang ikut dikirim, layout sama dengan `cal` di adapter Kotlin.
struct Cal {
    idle: (i32, i32, i32),
    waiting: (i32, i32, i32),
    minigame: (i32, i32, i32),
    bite: (i32, i32, i32),
    bite_tolerance: f32,
    state_tolerance: f32,
    popup: [f32; 4],
    cream_min_hits: i32,
    cream: (i32, i32, i32),
    cream_tolerance: f32,
    bar_track: [f32; 4],
    bar_column_inset: f32,
    box_luma_margin: f32,
    box_green_margin: f32,
    fish_luma_margin: f32,
    fish_green_margin: f32,
    min_box_span_ratio: f32,
    min_box_confidence: f32,
    legacy_profile_header_left: [f32; 4],
    legacy_profile_header_right: [f32; 4],
    legacy_profile_header: (i32, i32, i32),
    legacy_profile_header_tolerance: f32,
    legacy_profile_header_min_hits: i32,
    profile_blue: (i32, i32, i32),
    profile_blue_tolerance: f32,
    profile_blue_alt: (i32, i32, i32),
    profile_blue_alt_tolerance: f32,
    profile_tan: (i32, i32, i32),
    profile_tan_tolerance: f32,
}

// Cascade panel profil baru; nilai sama dengan `Detector.kt`.
const PROFILE_DOWNSCALE: i32 = 4;
const MIN_BLUE_DOWN_PIXELS: i32 = 15;
const MIN_BLUE_REFINE_PIXELS: i32 = 5;
const PROFILE_MIN_BLUE_WIDTH: f32 = 0.30;
const PROFILE_MAX_BLUE_WIDTH: f32 = 0.75;
const PROFILE_MIN_BLUE_HEIGHT: f32 = 0.06;
const PROFILE_MAX_BLUE_HEIGHT: f32 = 0.14;
const PROFILE_MIN_BLUE_ASPECT: f32 = 6.0;
const PROFILE_MIN_BLUE_CENTER_Y: f32 = 0.50;
const PROFILE_MAX_BLUE_CENTER_Y: f32 = 0.99;
const PROFILE_MIN_BLUE_DOWN_FILL: f32 = 0.55;
const PROFILE_MIN_BLUE_FILL: f32 = 0.60;
const MIN_TAN_PIXELS: i32 = 15;
const MIN_UPPER_TAN_PIXELS: i32 = 40;

#[derive(Clone, Copy)]
struct Component {
    pixels: i32,
    left: i32,
    top: i32,
    right: i32,
    bottom: i32,
}

impl Component {
    fn width(self) -> i32 {
        self.right.wrapping_sub(self.left).wrapping_add(1)
    }

    fn height(self) -> i32 {
        self.bottom.wrapping_sub(self.top).wrapping_add(1)
    }

    fn fill(self) -> f32 {
        self.pixels as f32 / (self.width().wrapping_mul(self.height())) as f32
    }
}

#[derive(Clone, Copy)]
struct PixelRect {
    left: i32,
    top: i32,
    right: i32,
    bottom: i32,
}

impl PixelRect {
    fn width(self) -> i32 {
        self.right.wrapping_sub(self.left).wrapping_add(1)
    }

    fn height(self) -> i32 {
        self.bottom.wrapping_sub(self.top).wrapping_add(1)
    }
}

struct Frame<'a> {
    width: i32,
    height: i32,
    argb: &'a [i32],
}

impl Frame<'_> {
    fn pixel(&self, x: i32, y: i32) -> Result<i32, String> {
        let index = y.wrapping_mul(self.width).wrapping_add(x);
        if index < 0 || index as usize >= self.argb.len() {
            return Err(format!(
                "ArrayIndexOutOfBoundsException: Index {index} out of bounds for length {}",
                self.argb.len()
            ));
        }
        Ok(self.argb[index as usize])
    }
}

/// `NormRect.toPixels(frameWidth, frameHeight)`.
fn to_pixels(rect: [f32; 4], fw: i32, fh: i32) -> PixelRect {
    let wmax = fw.wrapping_sub(1);
    let hmax = fh.wrapping_sub(1);
    let fx = wmax as f32;
    let fy = hmax as f32;
    let left = (rect[0] * fx) as i32;
    let left = left.clamp(0, wmax);
    let top = ((rect[1] * fy) as i32).clamp(0, hmax);
    let right = ((rect[2] * fx) as i32).clamp(left, wmax);
    let bottom = ((rect[3] * fy) as i32).clamp(top, hmax);
    PixelRect {
        left,
        top,
        right,
        bottom,
    }
}

/// `(v + 0.5f).floor()`: `Float.roundToInt()` membulatkan setengah ke atas,
/// bukan menjauhi nol seperti `f32::round`, dan melempar error untuk NaN.
fn round_to_int(v: f32) -> Result<i32, String> {
    if v.is_nan() {
        return Err("IllegalArgumentException: Cannot round NaN value.".to_string());
    }
    Ok((v + 0.5f32).floor() as i32)
}

/// `(argb ushr 16) and 0xFF`, `(argb ushr 8) and 0xFF`, `argb and 0xFF`.
fn rgb(argb: i32) -> (i32, i32, i32) {
    let u = argb as u32;
    (
        ((u >> 16) & 0xFF) as i32,
        ((u >> 8) & 0xFF) as i32,
        (u & 0xFF) as i32,
    )
}

fn distance_sq(argb: i32, reference: (i32, i32, i32)) -> f32 {
    let (r, g, b) = rgb(argb);
    let dr = (r - reference.0) as f32;
    let dg = (g - reference.1) as f32;
    let db = (b - reference.2) as f32;
    dr * dr + dg * dg + db * db
}

fn luma(argb: i32) -> f32 {
    let (r, g, b) = rgb(argb);
    0.299f32 * r as f32 + 0.587f32 * g as f32 + 0.114f32 * b as f32
}

fn green_excess(argb: i32) -> f32 {
    let (r, g, b) = rgb(argb);
    g as f32 - (r + b) as f32 * 0.5f32
}

/// `FloatArray.sortedArray()` lalu ambil elemen tengah.
fn median(values: &[f32]) -> f32 {
    let mut sorted = values.to_vec();
    sorted.sort_by(|a, b| a.total_cmp(b));
    sorted[sorted.len() / 2]
}

/// `hasColorNear`: satu piksel cocok di 3x3 sudah cukup.
fn has_color_near(
    frame: &Frame<'_>,
    x: i32,
    y: i32,
    reference: (i32, i32, i32),
    tolerance: f32,
) -> Result<bool, String> {
    let limit = tolerance * tolerance;
    for dy in -1..=1 {
        for dx in -1..=1 {
            let px = x.wrapping_add(dx).clamp(0, frame.width - 1);
            let py = y.wrapping_add(dy).clamp(0, frame.height - 1);
            if distance_sq(frame.pixel(px, py)?, reference) <= limit {
                return Ok(true);
            }
        }
    }
    Ok(false)
}

/// 3x3 grid di dalam ROI tombol, di-inset 15% supaya border terlewat.
fn grid_points(rect: [f32; 4]) -> Vec<(f32, f32)> {
    let inset_x = (rect[2] - rect[0]) * 0.15f32;
    let inset_y = (rect[3] - rect[1]) * 0.15f32;
    let left = rect[0] + inset_x;
    let right = rect[2] - inset_x;
    let top = rect[1] + inset_y;
    let bottom = rect[3] - inset_y;
    let mut points = Vec::with_capacity(9);
    for iy in 0..3 {
        for ix in 0..3 {
            points.push((
                left + (right - left) * ix as f32 / 2f32,
                top + (bottom - top) * iy as f32 / 2f32,
            ));
        }
    }
    points
}

fn point_color(frame: &Frame<'_>, point: (f32, f32)) -> Result<(i32, i32), String> {
    let x = round_to_int(point.0 * (frame.width.wrapping_sub(1)) as f32)?;
    let y = round_to_int(point.1 * (frame.height.wrapping_sub(1)) as f32)?;
    Ok((x, y))
}

/// `hasCreamPopupBody`: grid krem di dalam ROI popup, border diabaikan.
fn has_cream_popup_body(frame: &Frame<'_>, cal: &Cal) -> Result<bool, String> {
    let roi = to_pixels(cal.popup, frame.width, frame.height);
    let mut hits = 0;
    for point in CREAM_POINTS {
        let x = roi
            .left
            .wrapping_add(round_to_int(point.0 * roi.width().wrapping_sub(1) as f32)?);
        let y = roi
            .top
            .wrapping_add(round_to_int(point.1 * roi.height().wrapping_sub(1) as f32)?);
        if has_color_near(frame, x, y, cal.cream, cal.cream_tolerance)? {
            hits += 1;
        }
    }
    Ok(hits >= cal.cream_min_hits)
}

/// `colorGridHits`: grid 3x3 di dalam ROI, sampling sama dengan Kotlin.
fn color_grid_hits(
    frame: &Frame<'_>,
    roi: [f32; 4],
    reference: (i32, i32, i32),
    tolerance: f32,
) -> Result<i32, String> {
    let wmax = frame.width.wrapping_sub(1) as f32;
    let hmax = frame.height.wrapping_sub(1) as f32;
    let left = round_to_int(roi[0] * wmax)?;
    let top = round_to_int(roi[1] * hmax)?;
    let right = round_to_int(roi[2] * wmax)?;
    let bottom = round_to_int(roi[3] * hmax)?;
    let mut hits = 0;
    for iy in 0..3 {
        let y = top.wrapping_add(round_to_int((bottom.wrapping_sub(top) * iy) as f32 / 2f32)?);
        for ix in 0..3 {
            let x = left.wrapping_add(round_to_int((right.wrapping_sub(left) * ix) as f32 / 2f32)?);
            if has_color_near(frame, x, y, reference, tolerance)? {
                hits += 1;
            }
        }
    }
    Ok(hits)
}

fn is_legacy_profile_panel(frame: &Frame<'_>, cal: &Cal) -> Result<bool, String> {
    let left = color_grid_hits(
        frame,
        cal.legacy_profile_header_left,
        cal.legacy_profile_header,
        cal.legacy_profile_header_tolerance,
    )?;
    if left < cal.legacy_profile_header_min_hits {
        return Ok(false);
    }
    let right = color_grid_hits(
        frame,
        cal.legacy_profile_header_right,
        cal.legacy_profile_header,
        cal.legacy_profile_header_tolerance,
    )?;
    Ok(right >= cal.legacy_profile_header_min_hits)
}

fn components(mask: &[bool], width: i32, height: i32, min_pixels: i32) -> Vec<Component> {
    let width_usize = width as usize;
    let height_usize = height as usize;
    let mut seen = vec![false; mask.len()];
    let mut stack: Vec<i32> = Vec::new();
    let mut result: Vec<Component> = Vec::new();
    for y in 0..height {
        for x in 0..width {
            let start = y * width + x;
            if !mask[start as usize] || seen[start as usize] {
                continue;
            }
            stack.clear();
            stack.push(start);
            seen[start as usize] = true;
            let mut count = 0i32;
            let mut min_x = x;
            let mut max_x = x;
            let mut min_y = y;
            let mut max_y = y;
            while let Some(index) = stack.pop() {
                count += 1;
                let cy = index / width;
                let cx = index - cy * width;
                if cx < min_x {
                    min_x = cx;
                }
                if cx > max_x {
                    max_x = cx;
                }
                if cy < min_y {
                    min_y = cy;
                }
                if cy > max_y {
                    max_y = cy;
                }
                if cx > 0 {
                    let next = index - 1;
                    if mask[next as usize] && !seen[next as usize] {
                        seen[next as usize] = true;
                        stack.push(next);
                    }
                }
                if cx + 1 < width {
                    let next = index + 1;
                    if mask[next as usize] && !seen[next as usize] {
                        seen[next as usize] = true;
                        stack.push(next);
                    }
                }
                if cy > 0 {
                    let next = index - width;
                    if mask[next as usize] && !seen[next as usize] {
                        seen[next as usize] = true;
                        stack.push(next);
                    }
                }
                if cy + 1 < height {
                    let next = index + width;
                    if mask[next as usize] && !seen[next as usize] {
                        seen[next as usize] = true;
                        stack.push(next);
                    }
                }
            }
            if count >= min_pixels {
                result.push(Component {
                    pixels: count,
                    left: min_x,
                    top: min_y,
                    right: max_x,
                    bottom: max_y,
                });
            }
        }
    }
    let _ = (width_usize, height_usize);
    result.sort_by(|a, b| b.pixels.cmp(&a.pixels));
    result
}

fn color_components(
    frame: &Frame<'_>,
    left: i32,
    top: i32,
    right: i32,
    bottom: i32,
    reference: (i32, i32, i32),
    limit: f32,
    min_pixels: i32,
    alt: Option<((i32, i32, i32), f32)>,
) -> Result<Vec<Component>, String> {
    let x0 = left.clamp(0, frame.width - 1);
    let y0 = top.clamp(0, frame.height - 1);
    let x1 = right.clamp(0, frame.width - 1);
    let y1 = bottom.clamp(0, frame.height - 1);
    if x0 > x1 || y0 > y1 {
        return Ok(Vec::new());
    }
    let rw = x1 - x0 + 1;
    let rh = y1 - y0 + 1;
    let mut mask = vec![false; (rw * rh) as usize];
    for yy in 0..rh {
        let row = ((y0 + yy) * frame.width + x0) as usize;
        for xx in 0..rw {
            let argb = frame.argb[row + xx as usize];
            let alt_hit =
                alt.is_some_and(|(alt_color, alt_limit)| distance_sq(argb, alt_color) <= alt_limit);
            if distance_sq(argb, reference) <= limit || alt_hit {
                mask[(yy * rw + xx) as usize] = true;
            }
        }
    }
    Ok(components(&mask, rw, rh, min_pixels)
        .into_iter()
        .map(|c| Component {
            pixels: c.pixels,
            left: x0 + c.left,
            top: y0 + c.top,
            right: x0 + c.right,
            bottom: y0 + c.bottom,
        })
        .collect())
}

fn find_profile_lainnya(
    frame: &Frame<'_>,
    blue: &Component,
    cal: &Cal,
) -> Result<Option<Component>, String> {
    let height = blue.height() as f32;
    let limit = cal.profile_tan_tolerance * cal.profile_tan_tolerance;
    let components = color_components(
        frame,
        blue.right.wrapping_add((0.02f32 * height) as i32),
        blue.top.wrapping_sub((0.35f32 * height) as i32),
        blue.right.wrapping_add((3.4f32 * height) as i32),
        blue.bottom.wrapping_add((0.35f32 * height) as i32),
        cal.profile_tan,
        limit,
        MIN_TAN_PIXELS,
        None,
    )?;
    let blue_center_y = (blue.top + blue.bottom) as f32 * 0.5f32;
    for component in components {
        if (component.width() as f32) < 2.0f32 * height
            || (component.width() as f32) > 3.1f32 * height
        {
            continue;
        }
        if (component.height() as f32) < 0.78f32 * height
            || (component.height() as f32) > 1.30f32 * height
        {
            continue;
        }
        let gap = component.left.wrapping_sub(blue.right) as f32;
        if gap < 0.05f32 * height || gap > 0.45f32 * height {
            continue;
        }
        let center_y = (component.top + component.bottom) as f32 * 0.5f32;
        if (center_y - blue_center_y).abs() > 0.18f32 * height {
            continue;
        }
        return Ok(Some(component));
    }
    Ok(None)
}

fn find_profile_upper_pair(
    frame: &Frame<'_>,
    blue: &Component,
    lainnya: &Component,
    cal: &Cal,
) -> Result<Option<(Component, Component)>, String> {
    let height = blue.height() as f32;
    let content_width = lainnya.right.wrapping_sub(blue.left).wrapping_add(1) as f32;
    let limit = cal.profile_tan_tolerance * cal.profile_tan_tolerance;
    let components = color_components(
        frame,
        blue.left.wrapping_sub((0.15f32 * height) as i32),
        blue.top.wrapping_sub((2.2f32 * height) as i32),
        lainnya.right.wrapping_add((0.15f32 * height) as i32),
        blue.top.wrapping_sub((0.02f32 * height) as i32),
        cal.profile_tan,
        limit,
        MIN_UPPER_TAN_PIXELS,
        None,
    )?;
    let left_min = blue.left as f32 - 0.15f32 * height;
    let right_max = lainnya.right as f32 + 0.15f32 * height;
    let mut candidates: Vec<Component> = Vec::new();
    for component in components {
        let vertical_gap = blue.top.wrapping_sub(component.bottom) as f32;
        let w = component.width() as f32;
        let h = component.height() as f32;
        if w < 0.32f32 * content_width
            || w > 0.53f32 * content_width
            || h < 0.65f32 * height
            || h > 1.30f32 * height
            || component.bottom >= blue.top
            || (component.left as f32) < left_min
            || (component.left as f32) > right_max
            || (component.right as f32) < left_min
            || (component.right as f32) > right_max
            || vertical_gap < 0.04f32 * height
            || vertical_gap > 2.1f32 * height
        {
            continue;
        }
        candidates.push(component);
    }
    for left_button in &candidates {
        for right_button in &candidates {
            if std::ptr::eq(left_button, right_button) || left_button.left >= right_button.left {
                continue;
            }
            let gap = right_button
                .left
                .wrapping_sub(left_button.right)
                .wrapping_sub(1) as f32;
            if gap < 0.05f32 * height || gap > 0.45f32 * height {
                continue;
            }
            if (left_button.top - right_button.top).abs() as f32 > 0.20f32 * height
                || (left_button.bottom - right_button.bottom).abs() as f32 > 0.20f32 * height
                || (left_button.left as f32 - blue.left as f32).abs() > 0.12f32 * height
                || (right_button.right as f32 - lainnya.right as f32).abs() > 0.12f32 * height
            {
                continue;
            }
            return Ok(Some((*left_button, *right_button)));
        }
    }
    Ok(None)
}

fn detect_profile(frame: &Frame<'_>, cal: &Cal) -> Result<bool, String> {
    let w = frame.width;
    let h = frame.height;
    let stride = PROFILE_DOWNSCALE;
    let dw = w / stride;
    let dh = h / stride;
    if dw <= 0 || dh <= 0 {
        return Ok(false);
    }
    let blue_limit = cal.profile_blue_tolerance * cal.profile_blue_tolerance;
    let alt_limit = cal.profile_blue_alt_tolerance * cal.profile_blue_alt_tolerance;
    let mut down_mask = vec![false; (dw * dh) as usize];
    for yy in 0..dh {
        let sy = yy * stride;
        for xx in 0..dw {
            let sx = xx * stride;
            let px = frame.pixel(sx, sy)?;
            if distance_sq(px, cal.profile_blue) <= blue_limit
                || distance_sq(px, cal.profile_blue_alt) <= alt_limit
            {
                down_mask[(yy * dw + xx) as usize] = true;
            }
        }
    }
    for comp in components(&down_mask, dw, dh, MIN_BLUE_DOWN_PIXELS) {
        let mapped_left = comp.left * stride;
        let mapped_top = comp.top * stride;
        let mapped_right = comp.right * stride + stride - 1;
        let mapped_bottom = comp.bottom * stride + stride - 1;
        let mapped_width = mapped_right - mapped_left + 1;
        let mapped_height = mapped_bottom - mapped_top + 1;
        let aspect = mapped_width as f32 / mapped_height as f32;
        if (mapped_width as f32) < PROFILE_MIN_BLUE_WIDTH * w as f32
            || (mapped_width as f32) > PROFILE_MAX_BLUE_WIDTH * w as f32
            || (mapped_height as f32) < PROFILE_MIN_BLUE_HEIGHT * h as f32
            || (mapped_height as f32) > PROFILE_MAX_BLUE_HEIGHT * h as f32
            || aspect < PROFILE_MIN_BLUE_ASPECT
        {
            continue;
        }
        let mapped_center_y = (mapped_top + mapped_bottom) as f32 / 2f32;
        if mapped_center_y < PROFILE_MIN_BLUE_CENTER_Y * h as f32
            || mapped_center_y > PROFILE_MAX_BLUE_CENTER_Y * h as f32
        {
            continue;
        }
        if comp.fill() < PROFILE_MIN_BLUE_DOWN_FILL {
            continue;
        }
        let refine_left = 0.max(mapped_left - stride);
        let refine_top = 0.max(mapped_top - stride);
        let refine_right = (w - 1).min(mapped_right + stride);
        let refine_bottom = (h - 1).min(mapped_bottom + stride);
        let refined = color_components(
            frame,
            refine_left,
            refine_top,
            refine_right,
            refine_bottom,
            cal.profile_blue,
            blue_limit,
            MIN_BLUE_REFINE_PIXELS,
            Some((cal.profile_blue_alt, alt_limit)),
        )?;
        for blue in refined {
            let blue_aspect = blue.width() as f32 / blue.height() as f32;
            if (blue.width() as f32) < PROFILE_MIN_BLUE_WIDTH * w as f32
                || (blue.width() as f32) > PROFILE_MAX_BLUE_WIDTH * w as f32
                || (blue.height() as f32) < PROFILE_MIN_BLUE_HEIGHT * h as f32
                || (blue.height() as f32) > PROFILE_MAX_BLUE_HEIGHT * h as f32
                || blue_aspect < PROFILE_MIN_BLUE_ASPECT
                || blue.fill() < PROFILE_MIN_BLUE_FILL
            {
                continue;
            }
            let anchor_center_y = (blue.top + blue.bottom) as f32 / 2f32;
            if anchor_center_y < PROFILE_MIN_BLUE_CENTER_Y * h as f32
                || anchor_center_y > PROFILE_MAX_BLUE_CENTER_Y * h as f32
            {
                continue;
            }
            let Some(lainnya) = find_profile_lainnya(frame, &blue, cal)? else {
                continue;
            };
            if find_profile_upper_pair(frame, &blue, &lainnya, cal)?.is_none() {
                continue;
            }
            return Ok(true);
        }
    }
    Ok(false)
}

/// `detectPanel`: cascade profil, guard layout lama, lalu popup hasil krem.
fn detect_panel(frame: &Frame<'_>, cal: &Cal) -> Result<i32, String> {
    if detect_profile(frame, cal)? {
        return Ok(PANEL_PROFILE);
    }
    if is_legacy_profile_panel(frame, cal)? {
        return Ok(PANEL_NONE);
    }
    if !has_cream_popup_body(frame, cal)? {
        return Ok(PANEL_NONE);
    }
    Ok(PANEL_RESULT)
}

/// `isBite`: kilau oranye di tombol aksi.
fn is_bite(frame: &Frame<'_>, points: &[(f32, f32)], cal: &Cal) -> Result<bool, String> {
    let min_hits = 4.max(points.len() / 3);
    let mut hits = 0;
    for &point in points {
        let (x, y) = point_color(frame, point)?;
        if has_color_near(frame, x, y, cal.bite, cal.bite_tolerance)? {
            hits += 1;
        }
    }
    Ok(hits >= min_hits)
}

/// `classifyButton`: voting 3x3 patch per titik, lalu voting antar titik.
fn classify_button(
    frame: &Frame<'_>,
    button_roi: Option<[f32; 4]>,
    cal: &Cal,
) -> Result<Option<i32>, String> {
    let classes = [
        (IDLE, cal.idle),
        (WAITING, cal.waiting),
        (MINIGAME, cal.minigame),
    ];
    let generated;
    let points: &[(f32, f32)] = match button_roi {
        Some(rect) => {
            generated = grid_points(rect);
            &generated
        }
        None => &STATE_POINTS,
    };
    let tolerance = cal.state_tolerance * cal.state_tolerance;
    // `MutableMap` Kotlin menjaga urutan sisip: perlu untuk memilih pemenang
    // pertama saat jumlah suara seri.
    let mut votes: Vec<(i32, i32)> = Vec::new();
    for &point in points {
        let (x, y) = point_color(frame, point)?;
        let mut patch: Vec<(i32, i32)> = Vec::new();
        for dy in -1..=1 {
            for dx in -1..=1 {
                let px = x.wrapping_add(dx).clamp(0, frame.width - 1);
                let py = y.wrapping_add(dy).clamp(0, frame.height - 1);
                let color = frame.pixel(px, py)?;
                let mut best: Option<(i32, f32)> = None;
                for (state, reference) in classes {
                    let d = distance_sq(color, reference);
                    if best.is_none_or(|(_, best_d)| d < best_d) {
                        best = Some((state, d));
                    }
                }
                if let Some((state, d)) = best
                    && d <= tolerance
                {
                    bump(&mut patch, state);
                }
            }
        }
        if let Some((state, count)) = patch_first_max(&patch)
            && count >= 5
        {
            bump(&mut votes, state);
        }
    }
    let Some((winner_state, winner_count)) = votes_first_max(&votes) else {
        return Ok(None);
    };
    let runner_up = votes
        .iter()
        .filter(|(state, _)| *state != winner_state)
        .map(|(_, count)| *count)
        .max()
        .unwrap_or(0);
    let needed = match button_roi {
        None => 4,
        Some(_) => 4.max(points.len() / 3) as i32,
    };
    if winner_count >= needed && winner_count > runner_up {
        Ok(Some(winner_state))
    } else {
        Ok(None)
    }
}

fn bump(counts: &mut Vec<(i32, i32)>, key: i32) {
    if let Some(entry) = counts.iter_mut().find(|(state, _)| *state == key) {
        entry.1 += 1;
    } else {
        counts.push((key, 1));
    }
}

/// `maxByOrNull { it.value }`: pemenang pertama saat seri.
fn patch_first_max(counts: &[(i32, i32)]) -> Option<(i32, i32)> {
    let mut best: Option<(i32, i32)> = None;
    for &(state, count) in counts {
        if best.is_none_or(|(_, best_count)| count > best_count) {
            best = Some((state, count));
        }
    }
    best
}

fn votes_first_max(counts: &[(i32, i32)]) -> Option<(i32, i32)> {
    patch_first_max(counts)
}

/// `readBar`: box dan ikan dicari dari green-excess relatif median track.
fn read_bar(frame: &Frame<'_>, cal: &Cal) -> Result<Option<[f64; 5]>, String> {
    let roi = to_pixels(cal.bar_track, frame.width, frame.height);
    let col_inset = (roi.width() as f32 * cal.bar_column_inset) as i32;
    let left = roi.left.wrapping_add(col_inset);
    let right = roi.right.wrapping_sub(col_inset);
    if right <= left {
        return Ok(None);
    }
    let rows = roi.height();
    if rows < 0 {
        return Err(format!("NegativeArraySizeException: {rows}"));
    }
    if rows == 0 {
        return Ok(None);
    }
    let rows_usize = rows as usize;

    let columns = right.wrapping_sub(left).wrapping_add(1) as f32;
    let mut row_luma = vec![0f32; rows_usize];
    let mut row_green = vec![0f32; rows_usize];
    for i in 0..rows_usize {
        let y = roi.top.wrapping_add(i as i32);
        let mut sum_l = 0f32;
        let mut sum_g = 0f32;
        let mut x = left;
        loop {
            let color = frame.pixel(x, y)?;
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
            row_luma[i] > median_l + cal.box_luma_margin
                && row_green[i] > median_g + cal.box_green_margin
        })
        .collect();
    let fish_flags: Vec<bool> = (0..rows_usize)
        .map(|i| {
            row_luma[i] < median_l - cal.fish_luma_margin
                && row_green[i] < median_g - cal.fish_green_margin
        })
        .collect();

    let Some(box_first) = box_flags.iter().position(|&f| f) else {
        return Ok(None);
    };
    let box_last = box_flags.iter().rposition(|&f| f).unwrap_or(box_first);
    let box_span = (box_last - box_first + 1) as i32;
    if (box_span as f32) < (rows as f32) * cal.min_box_span_ratio {
        return Ok(None);
    }
    let box_hits = box_flags.iter().filter(|&&f| f).count();
    let box_confidence = box_hits as f32 / box_span as f32;
    if box_confidence < cal.min_box_confidence {
        return Ok(None);
    }

    // Ikan satu gumpalan gelap; box boleh membungkusnya, jadi box memakai
    // rentang penuh sedangkan ikan memakai run terpanjang.
    let mut fish_start = -1i32;
    let mut fish_len = 0i32;
    let mut run_start = -1i32;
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

    let box_top = roi.top.wrapping_add(box_first as i32);
    let box_bottom = roi.top.wrapping_add(box_last as i32);
    let fish_y = if fish_len > 0 {
        roi.top
            .wrapping_add(fish_start)
            .wrapping_add((fish_len - 1) / 2)
    } else {
        -1
    };
    let fish_confidence = if fish_len > 0 { 1f32 } else { 0f32 };
    Ok(Some([
        box_top as f64,
        box_bottom as f64,
        fish_y as f64,
        box_confidence as f64,
        fish_confidence as f64,
    ]))
}

/// Bangun `Cal` dari layout `cal` adapter, dengan `toFloat()`/`toInt()` Kotlin.
fn build_cal(cal: &[f64]) -> Cal {
    let c = |i: usize| cal[i] as f32;
    let color = |i: usize| (cal[i] as i32, cal[i + 1] as i32, cal[i + 2] as i32);
    Cal {
        idle: color(0),
        waiting: color(3),
        minigame: color(6),
        bite: color(9),
        bite_tolerance: c(12),
        state_tolerance: c(13),
        popup: [c(14), c(15), c(16), c(17)],
        cream_min_hits: cal[18] as i32,
        cream: color(19),
        cream_tolerance: c(22),
        bar_track: [c(23), c(24), c(25), c(26)],
        bar_column_inset: c(27),
        box_luma_margin: c(28),
        box_green_margin: c(29),
        fish_luma_margin: c(30),
        fish_green_margin: c(31),
        min_box_span_ratio: c(32),
        min_box_confidence: c(33),
        legacy_profile_header_left: [c(34), c(35), c(36), c(37)],
        legacy_profile_header_right: [c(38), c(39), c(40), c(41)],
        legacy_profile_header: color(42),
        legacy_profile_header_tolerance: c(45),
        legacy_profile_header_min_hits: cal[46] as i32,
        profile_blue: color(47),
        profile_blue_tolerance: c(50),
        profile_blue_alt: color(51),
        profile_blue_alt_tolerance: c(54),
        profile_tan: color(55),
        profile_tan_tolerance: c(58),
    }
}

/// Port dari `analyze` di adapter: satu frame, satu panggilan.
///
/// Versi `Vec<i64>` ini yang dipakai harness rust-anything. Untuk JNI, pakai
/// `core_api::analyze_i32` langsung supaya piksel tidak disalin dua kali.
pub fn analyze(
    argb: Vec<i64>,
    width: i64,
    height: i64,
    button_roi: Vec<f64>,
    last_non_orange: i64,
    previous_state: i64,
    cal: Vec<f64>,
) -> Result<Vec<f64>, String> {
    let pixels: Vec<i32> = argb.iter().map(|&v| v as i32).collect();
    core_api::analyze_i32(
        &pixels,
        width as i32,
        height as i32,
        &button_roi,
        last_non_orange as i32,
        previous_state as i32,
        &cal,
    )
}

/// Inti [`analyze`] di atas slice `i32` asli `IntArray` Kotlin, dipakai jalur
/// JNI supaya piksel tidak disalin. Modul terpisah agar harness rust-anything
/// tidak menganggapnya export tambahan.
pub mod core_api {
    use super::*;

    /// Inti `analyze` di atas slice `i32` asli `IntArray` Kotlin.
    pub fn analyze_i32(
        argb: &[i32],
        width: i32,
        height: i32,
        button_roi: &[f64],
        last_non_orange: i32,
        previous_state: i32,
        cal: &[f64],
    ) -> Result<Vec<f64>, String> {
        if cal.len() != 63 {
            return Err("IllegalArgumentException: cal harus 63 nilai".to_string());
        }
        if !button_roi.is_empty() && button_roi.len() != 4 {
            return Err("IllegalArgumentException: buttonRoi harus 0 atau 4 nilai".to_string());
        }
        let w = width;
        let h = height;
        if w <= 0 || h <= 0 {
            return Err("IllegalArgumentException: frame size harus > 0".to_string());
        }
        let needed = w.wrapping_mul(h);
        if (argb.len() as i64) < needed as i64 {
            return Err("IllegalArgumentException: buffer terlalu kecil".to_string());
        }
        let frame = Frame {
            width: w,
            height: h,
            argb,
        };

        let calibration = build_cal(cal);
        let roi = if button_roi.is_empty() {
            None
        } else {
            Some([
                button_roi[0] as f32,
                button_roi[1] as f32,
                button_roi[2] as f32,
                button_roi[3] as f32,
            ])
        };

        let panel = detect_panel(&frame, &calibration)?;
        let base = if panel == PANEL_RESULT {
            Some(RESULT)
        } else if panel == PANEL_PROFILE {
            None
        } else {
            classify_button(&frame, roi, &calibration)?
        };
        let points_own;
        let points: &[(f32, f32)] = match roi {
            Some(rect) => {
                points_own = grid_points(rect);
                &points_own
            }
            None => &STATE_POINTS,
        };
        let orange = is_bite(&frame, points, &calibration)?;
        // Sama seperti CaptureService.onFrame: panel profil menghentikan aksi
        // bot; oranye hanya bite saat state sebelumnya WAITING.
        let raw = if panel == PANEL_RESULT {
            Some(RESULT)
        } else if panel == PANEL_PROFILE {
            None
        } else if orange && last_non_orange == WAITING {
            Some(WAITING)
        } else if orange {
            Some(CASTING)
        } else {
            base
        };
        // `CaptureService.onFrame` membaca bar saat raw atau state terkonfirmasi
        // minigame; state itu berasal dari frame-frame sebelumnya.
        let bar = if raw == Some(MINIGAME) || previous_state == MINIGAME {
            read_bar(&frame, &calibration)?
        } else {
            None
        };
        let code = raw.unwrap_or(-1) as f64;
        Ok(vec![
            code,
            if orange { 1.0 } else { 0.0 },
            bar.map_or(-1.0, |b| b[0]),
            bar.map_or(-1.0, |b| b[1]),
            bar.map_or(-1.0, |b| b[2]),
            bar.map_or(0.0, |b| b[3]),
            bar.map_or(0.0, |b| b[4]),
            panel as f64,
        ])
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// `Calibration.Default` di layout `cal` (63 nilai).
    fn default_cal() -> Vec<f64> {
        vec![
            18.0, 115.0, 215.0, 137.0, 150.0, 159.0, 49.0, 123.0, 58.0, 240.0, 145.0, 112.0, 60.0,
            90.0, 0.28625, 0.15972, 0.71375, 0.75694, 10.0, 254.0, 247.0, 229.0, 30.0, 0.6,
            0.31667, 0.6331, 0.81805, 0.25, 2.0, 15.0, 8.0, 10.0, 0.06, 0.4, 0.315, 0.085, 0.425,
            0.145, 0.575, 0.085, 0.685, 0.145, 11.0, 108.0, 208.0, 45.0, 5.0, 10.0, 102.0, 201.0,
            82.0, 107.0, 160.0, 210.0, 75.0, 220.0, 195.0, 141.0, 55.0, 85.0, 43.0, 52.0, 35.0,
        ]
    }

    fn argb(c: (i32, i32, i32)) -> i64 {
        ((0xFF << 24) | (c.0 << 16) | (c.1 << 8) | c.2) as i64
    }

    fn analyze_frame(px: Vec<i64>, w: i64, h: i64) -> Result<Vec<f64>, String> {
        analyze(px, w, h, Vec::new(), 2, -1, default_cal())
    }

    #[test]
    fn frame_size_error() {
        let err = analyze_frame(Vec::new(), 0, 10).unwrap_err();
        assert!(err.starts_with("IllegalArgumentException:"));
    }

    #[test]
    fn buffer_too_small_error() {
        let err = analyze_frame(vec![0; 3], 10, 10).unwrap_err();
        assert!(err.starts_with("IllegalArgumentException:"));
    }

    #[test]
    fn cal_length_error() {
        let err = analyze(Vec::new(), 1, 1, Vec::new(), 2, -1, Vec::new()).unwrap_err();
        assert!(err.starts_with("IllegalArgumentException:"));
    }

    #[test]
    fn blank_frame_has_no_state() {
        // Warna jauh dari ketiga warna state, jadi tidak ada yang menang.
        let got = analyze_frame(vec![argb((120, 20, 20)); 120 * 400], 120, 400).unwrap();
        assert_eq!(got, vec![-1.0, 0.0, -1.0, -1.0, -1.0, 0.0, 0.0, 0.0]);
    }

    #[test]
    fn idle_button_classifies_idle() {
        // Warnai patch 3x3 di tiap state point dengan idleColor.
        let (w, h) = (120usize, 400usize);
        let mut px = vec![argb((30, 40, 30)); w * h];
        for (nx, ny) in STATE_POINTS {
            let cx = (nx * (w - 1) as f32 + 0.5) as usize;
            let cy = (ny * (h - 1) as f32 + 0.5) as usize;
            for dy in 0..3 {
                for dx in 0..3 {
                    px[(cy - 1 + dy) * w + (cx - 1 + dx)] = argb((18, 115, 215));
                }
            }
        }
        let got = analyze_frame(px, w as i64, h as i64).unwrap();
        assert_eq!(got[0], IDLE as f64);
    }

    #[test]
    fn result_panel_detected_from_cream_body() {
        // Seluruh frame krem: body popup RESULT terbaca, tanpa header profil.
        let got = analyze_frame(vec![argb((254, 247, 229)); 400 * 180], 400, 180).unwrap();
        assert_eq!(got[0], RESULT as f64);
        assert_eq!(got[7], PANEL_RESULT as f64);
    }

    #[test]
    fn legacy_profile_layout_is_rejected() {
        let (w, h) = (400usize, 180usize);
        let cal = build_cal(&default_cal());
        let mut px = vec![argb((254, 247, 229)); w * h];
        let paint = |px: &mut Vec<i64>, roi: [f32; 4]| {
            let left = (roi[0] * w as f32) as usize;
            let top = (roi[1] * h as f32) as usize;
            let right = (roi[2] * w as f32) as usize;
            let bottom = (roi[3] * h as f32) as usize;
            for y in top..bottom {
                for x in left..right {
                    px[y * w + x] = argb((11, 108, 208));
                }
            }
        };
        paint(&mut px, cal.legacy_profile_header_left);
        paint(&mut px, cal.legacy_profile_header_right);
        let legacy = analyze_frame(px, w as i64, h as i64).unwrap();
        assert_ne!(legacy[7], PANEL_PROFILE as f64);
        assert_eq!(legacy[7], PANEL_NONE as f64);
    }

    #[test]
    fn profile_cascade_detected_from_button_anchors() {
        let (w, h) = (800usize, 360usize);
        let mut px = vec![argb((30, 25, 40)); w * h];
        let fill_rect =
            |px: &mut Vec<i64>, l: usize, t: usize, r: usize, b: usize, c: (i32, i32, i32)| {
                for y in t..=b {
                    for x in l..=r {
                        px[y * w + x] = argb(c);
                    }
                }
            };
        let border_rect = |px: &mut Vec<i64>, l: usize, t: usize, r: usize, b: usize| {
            for y in t..=b {
                for x in l..=r {
                    if y < t + 2 || y + 2 > b || x < l + 2 || x + 2 > r {
                        px[y * w + x] = argb((220, 195, 141));
                    } else {
                        px[y * w + x] = argb((250, 239, 217));
                    }
                }
            }
        };
        // Biru "Lihat profil" + tiga tombol ber-border tan.
        fill_rect(&mut px, 106, 298, 591, 334, (10, 102, 201));
        border_rect(&mut px, 600, 296, 692, 334);
        border_rect(&mut px, 106, 217, 395, 250);
        border_rect(&mut px, 403, 217, 692, 249);
        let got = analyze_frame(px, w as i64, h as i64).unwrap();
        assert_eq!(got[0], -1.0);
        assert_eq!(got[7], PANEL_PROFILE as f64);
    }

    #[test]
    fn profile_cascade_detected_with_alt_blue_and_uneven_upper_row() {
        let (w, h) = (800usize, 360usize);
        let mut px = vec![argb((30, 25, 40)); w * h];
        let fill_rect =
            |px: &mut Vec<i64>, l: usize, t: usize, r: usize, b: usize, c: (i32, i32, i32)| {
                for y in t..=b {
                    for x in l..=r {
                        px[y * w + x] = argb(c);
                    }
                }
            };
        let border_rect = |px: &mut Vec<i64>, l: usize, t: usize, r: usize, b: usize| {
            for y in t..=b {
                for x in l..=r {
                    if y < t + 2 || y + 2 > b || x < l + 2 || x + 2 > r {
                        px[y * w + x] = argb((220, 195, 141));
                    } else {
                        px[y * w + x] = argb((250, 239, 217));
                    }
                }
            }
        };
        // Biru muda "Profil privat" dengan baris atas yang agak tidak sejajar.
        fill_rect(&mut px, 172, 237, 526, 275, (107, 160, 210));
        border_rect(&mut px, 535, 241, 628, 275);
        border_rect(&mut px, 172, 197, 395, 232);
        border_rect(&mut px, 404, 204, 627, 231);
        let got = analyze_frame(px, w as i64, h as i64).unwrap();
        assert_eq!(got[0], -1.0);
        assert_eq!(got[7], PANEL_PROFILE as f64);
    }

    #[test]
    fn bright_box_is_read_as_bar() {
        // Bar sintetis: track hijau-abu, box lebih terang, ikan lebih gelap.
        let (w, h) = (120usize, 400usize);
        let roi = to_pixels([0.6, 0.31667, 0.6331, 0.81805], w as i32, h as i32);
        let rows = roi.height() as usize;
        let (left, top) = (roi.left as usize, roi.top as usize);
        let (right, bottom) = (roi.right as usize, roi.bottom as usize);
        let box_top = top + rows * 55 / 100;
        let box_bottom = top + rows * 90 / 100;
        let fish_top = top + rows * 65 / 100;
        let fish_bottom = top + rows * 80 / 100;
        let mut px = vec![argb((30, 40, 30)); w * h];
        for y in top..=bottom {
            let c = if (fish_top..=fish_bottom).contains(&y) {
                (20, 35, 25)
            } else if (box_top..=box_bottom).contains(&y) {
                (70, 140, 80)
            } else {
                (40, 70, 50)
            };
            for x in left..=right {
                px[y * w + x] = argb(c);
            }
        }
        let pixels: Vec<i32> = px.iter().map(|&v| v as i32).collect();
        let frame = Frame {
            width: w as i32,
            height: h as i32,
            argb: &pixels,
        };
        let cal = build_cal(&default_cal());
        let bar = read_bar(&frame, &cal).unwrap().expect("bar harus terbaca");
        assert_eq!(bar[0] as i32, box_top as i32);
        assert_eq!(bar[1] as i32, box_bottom as i32);
        assert_eq!(
            bar[2] as i32,
            (fish_top + (fish_bottom - fish_top) / 2) as i32
        );
    }
}
