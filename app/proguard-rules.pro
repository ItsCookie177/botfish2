# Shizuku/libsu are driven by reflection and Binder lookups.
-keep class rikka.shizuku.** { *; }
-keep class com.topjohnwu.superuser.** { *; }
-keep class com.fishbot.input.** { *; }

# HiddenApiBypass uses reflection over hidden Android APIs.
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn org.lsposed.hiddenapibypass.**

# Strip debug logging from release builds. Errors/warnings stay.
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
