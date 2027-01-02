# Shizuku/libsu are driven by reflection and Binder lookups.
-keep class rikka.shizuku.** { *; }
-keep class com.topjohnwu.superuser.** { *; }
-keep class com.fishbot.input.** { *; }

# HiddenApiBypass uses reflection over hidden Android APIs.
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn org.lsposed.hiddenapibypass.**

# Helper ADB dijalankan lewat app_process dengan nama class dari shell.
-keep class com.fishbot.adb.** { *; }
-dontwarn io.github.muntashirakon.adb.**
-dontwarn org.bouncycastle.**
-dontwarn android.sun.security.**
-keep class io.github.muntashirakon.adb.** { *; }
-keep class org.bouncycastle.** { *; }
-keep class android.sun.security.** { *; }

# JNI bridges: nama kelas + method native harus sama dengan symbol di
# libframevisionjni.so (FrameVisionNative, BigBiteNative, BarDetectNative).
-keep class com.fishbot.vision.FrameVisionNative { *; }
-keep class com.fishbot.vision.BigBiteNative { *; }
-keep class com.fishbot.vision.BarDetectNative { *; }

# Strip debug logging from release builds. Errors/warnings stay.
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
