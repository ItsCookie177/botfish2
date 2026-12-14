//! JNI tangan sendiri untuk `FrameVisionPure.analyze`.
//!
//! Bedanya dengan binding rust-anything: tidak ada JSON. `IntArray` dibaca
//! lewat `GetPrimitiveArrayCritical` (tanpa salin), hasilnya ditulis ke
//! `double[]` baru. Biaya per panggilan jatuh dari ~1,6 ms ke mikrodetik.

use framevisionpure_rs::port::core_api;
use jni::JNIEnv;
use jni::objects::{JClass, JDoubleArray, JIntArray, ReleaseMode};
use jni::sys::{jdoubleArray, jint};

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
        Ok(values) => match env.new_double_array(values.len() as i32) {
            Ok(out) => match env.set_double_array_region(&out, 0, &values) {
                Ok(()) => out.into_raw(),
                Err(err) => {
                    let _ = env.throw_new("java/lang/IllegalStateException", format!("JNI: {err}"));
                    std::ptr::null_mut()
                }
            },
            Err(err) => {
                let _ = env.throw_new("java/lang/IllegalStateException", format!("JNI: {err}"));
                std::ptr::null_mut()
            }
        },
        // Sama seperti adapter Kotlin: `require` melempar IllegalArgumentException.
        Err(message) => {
            let text = message
                .strip_prefix("IllegalArgumentException: ")
                .unwrap_or(&message);
            let _ = env.throw_new("java/lang/IllegalArgumentException", text);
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

fn copy_doubles(env: &mut JNIEnv<'_>, array: &JDoubleArray<'_>) -> Result<Vec<f64>, String> {
    let len = env
        .get_array_length(array)
        .map_err(|err| format!("JNI: {err}"))? as usize;
    let mut values = vec![0.0; len];
    env.get_double_array_region(array, 0, &mut values)
        .map_err(|err| format!("JNI: {err}"))?;
    Ok(values)
}
