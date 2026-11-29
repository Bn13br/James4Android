-keepattributes *Annotation*
-keep class javax.inject.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *

# JNI bridge to libviperlocal.so (method names are resolved by the native library)
-keep class com.llsl.viper4android.rootless.ViperNative { native <methods>; }

# JamesDSP JNI bridge (method names are looked up from libviperlocal.so)
-keepclasseswithmembernames class com.llsl.viper4android.rootless.james.JamesNative {
    native <methods>;
}

# Shizuku is called through reflection (newProcess is private): keep it intact
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn rikka.shizuku.**
