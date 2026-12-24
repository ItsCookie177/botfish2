//! JNI tangan sendiri untuk vision Rust: `FrameVisionPure.analyze` dan
//! `BigBitePure.scan`.
//!
//! Bedanya dengan binding rust-anything: tidak ada JSON. `IntArray` dibaca
//! lewat `GetPrimitiveArrayCritical`, `ByteBuffer` langsung lewat alamat
//! direct buffer (tanpa salin), hasilnya ditulis ke `double[]` baru. Biaya per
//! panggilan jatuh dari ~1,6 ms ke mikrodetik.

use bigbitepure_rs::port::Scanner;
use framevisionpure_rs::port::core_api;
use jni::JNIEnv;
use jni::objects::{JByteBuffer, JClass, JDoubleArray, JIntArray, ReleaseMode};
use jni::sys::{jdouble, jdoubleArray, jint};
use std::sync::{Mutex, OnceLock};

/// `com.fishbot.vision.FrameVisionNative.analyze(IntArray, Int, Int, DoubleArray, Int, Int, DoubleArray)`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_fishbot_vision_FrameVisionNative_analyze<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    argb: JIntArray<'local>,
    width: jint,
    height: jint,
    button_roi: JDoubleArray<'local>,
    last_non_orange: jint,
    previous_state: jint,
    cal: JDoubleArray<'local>,
) -> jdoubleArray {
    match analyze(
        &mut env,
        &argb,
        width,
        height,
        &button_roi,
        last_non_orange,
        previous_state,
        &cal,
    ) {
        Ok(values) => to_double_array(&mut env, &values),
        // Sama seperti adapter Kotlin: `require` melempar IllegalArgumentException.
        Err(message) => {
            throw(&mut env, "java/lang/IllegalArgumentException", &message);
            std::ptr::null_mut()
        }
    }
}

/// `com.fishbot.vision.BarDetectNative.readBarNative(IntArray, Int, Int, Double...)`.
/// Pengganti `FrameVisionNative.analyze` penuh untuk `readBar` di MINIGAME:
/// hanya membaca track minigame, tanpa deteksi panel/HUD.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_fishbot_vision_BarDetectNative_readBarNative<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    argb: JIntArray<'local>,
    width: jint,
    height: jint,
    bar_left: jdouble,
    bar_top: jdouble,
    bar_right: jdouble,
    bar_bottom: jdouble,
    column_inset: jdouble,
    box_luma_margin: jdouble,
    box_green_margin: jdouble,
    fish_luma_margin: jdouble,
    fish_green_margin: jdouble,
    min_box_span_ratio: jdouble,
    min_box_confidence: jdouble,
) -> jdoubleArray {
    match read_bar(
        &mut env,
        &argb,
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
    ) {
        Ok(values) => to_double_array(&mut env, &values),
        Err(message) => {
            throw(&mut env, "java/lang/IllegalArgumentException", &message);
            std::ptr::null_mut()
        }
    }
}

fn read_bar(
    env: &mut JNIEnv<'_>,
    argb: &JIntArray<'_>,
    width: jint,
    height: jint,
    bar_left: jdouble,
    bar_top: jdouble,
    bar_right: jdouble,
    bar_bottom: jdouble,
    column_inset: jdouble,
    box_luma_margin: jdouble,
    box_green_margin: jdouble,
    fish_luma_margin: jdouble,
    fish_green_margin: jdouble,
    min_box_span_ratio: jdouble,
    min_box_confidence: jdouble,
) -> Result<Vec<f64>, String> {
    let len = env
        .get_array_length(argb)
        .map_err(|err| format!("JNI: {err}"))? as usize;
    // SAFETY: guard hidup sampai `read_bar_i32` selesai, slice hanya dibaca,
    // dan `NoCopyBack` karena hasil analisis tidak menulis ke piksel.
    let guard = unsafe { env.get_array_elements_critical(argb, ReleaseMode::NoCopyBack) }
        .map_err(|err| format!("JNI: {err}"))?;
    let pixels = unsafe { std::slice::from_raw_parts(guard.as_ptr(), len) };
    bardetectpure_rs::port::core_api::read_bar_i32(
        pixels,
        width as i64,
        height as i64,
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

/// `com.fishbot.vision.BigBiteNative.scan(ByteBuffer, Int, Int, Int, Int)`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_fishbot_vision_BigBiteNative_scan<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    buffer: JByteBuffer<'local>,
    pixel_stride: jint,
    row_stride: jint,
    width: jint,
    height: jint,
) -> jdoubleArray {
    match big_bite_scan(&mut env, &buffer, pixel_stride, row_stride, width, height) {
        Ok(values) => to_double_array(&mut env, &values),
        Err(message) => {
            throw(&mut env, "java/lang/IllegalArgumentException", &message);
            std::ptr::null_mut()
        }
    }
}

fn analyze(
    env: &mut JNIEnv<'_>,
    argb: &JIntArray<'_>,
    width: jint,
    height: jint,
    button_roi: &JDoubleArray<'_>,
    last_non_orange: jint,
    previous_state: jint,
    cal: &JDoubleArray<'_>,
) -> Result<Vec<f64>, String> {
    let cal_values = copy_doubles(env, cal)?;
    let roi_values = copy_doubles(env, button_roi)?;
    let len = env
        .get_array_length(argb)
        .map_err(|err| format!("JNI: {err}"))? as usize;
    let out = {
        // SAFETY: guard hidup sampai `analyze_i32` selesai, slice hanya dibaca,
        // dan `NoCopyBack` karena hasil analisis tidak menulis ke piksel.
        let guard = unsafe { env.get_array_elements_critical(argb, ReleaseMode::NoCopyBack) }
            .map_err(|err| format!("JNI: {err}"))?;
        let pixels = unsafe { std::slice::from_raw_parts(guard.as_ptr(), len) };
        core_api::analyze_i32(
            pixels,
            width,
            height,
            &roi_values,
            last_non_orange,
            previous_state,
            &cal_values,
        )
    };
    out
}

fn big_bite_scan(
    env: &mut JNIEnv<'_>,
    buffer: &JByteBuffer<'_>,
    pixel_stride: jint,
    row_stride: jint,
    width: jint,
    height: jint,
) -> Result<Vec<f64>, String> {
    let capacity = env
        .get_direct_buffer_capacity(buffer)
        .map_err(|err| format!("JNI: {err}"))?;
    let address = env
        .get_direct_buffer_address(buffer)
        .map_err(|err| format!("JNI: {err}"))?;
    if address.is_null() {
        return Err("IllegalArgumentException: buffer bukan direct buffer".to_string());
    }
    // SAFETY: alamat dan kapasitas datang dari direct buffer yang hidup selama
    // panggilan ini; slice hanya dibaca dan tidak melewati `capacity`.
    let bytes = unsafe { std::slice::from_raw_parts(address, capacity) };
    let cell = scanner();
    let mut guard = cell
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner());
    guard.scan(
        bytes,
        pixel_stride as i64,
        row_stride as i64,
        width as i64,
        height as i64,
    )
}

/// Buffer turunan 4x dipakai ulang antar frame; umurnya tidak memengaruhi hasil.
fn scanner() -> &'static Mutex<Scanner> {
    static SCANNER: OnceLock<Mutex<Scanner>> = OnceLock::new();
    SCANNER.get_or_init(|| Mutex::new(Scanner::new()))
}

fn to_double_array(env: &mut JNIEnv<'_>, values: &[f64]) -> jdoubleArray {
    match env.new_double_array(values.len() as i32) {
        Ok(out) => match env.set_double_array_region(&out, 0, values) {
            Ok(()) => out.into_raw(),
            Err(err) => {
                throw(env, "java/lang/IllegalStateException", &format!("JNI: {err}"));
                std::ptr::null_mut()
            }
        },
        Err(err) => {
            throw(env, "java/lang/IllegalStateException", &format!("JNI: {err}"));
            std::ptr::null_mut()
        }
    }
}

fn throw(env: &mut JNIEnv<'_>, class: &str, message: &str) {
    let text = message
        .strip_prefix("IllegalArgumentException: ")
        .unwrap_or(message);
    let _ = env.throw_new(class, text);
}

fn copy_doubles(env: &mut JNIEnv<'_>, array: &JDoubleArray<'_>) -> Result<Vec<f64>, String> {
    let len = env
        .get_array_length(array)
        .map_err(|err| format!("JNI: {err}"))? as usize;
    let mut values = vec![0.0; len];
    env.get_double_array_region(array, 0, &mut values)
        .map_err(|err| format!("JNI: {err}"))?;
    Ok(values)
}
