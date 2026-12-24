# Shizuku/libsu are driven by reflection and Binder lookups.
-keep class rikka.shizuku.** { *; }
-keep class com.topjohnwu.superuser.** { *; }
-keep class com.fishbot.input.** { *; }

# HiddenApiBypass uses reflection over hidden Android APIs.
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn org.lsposed.hiddenapibypass.**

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
