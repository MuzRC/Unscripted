# Peraturan R8 / ProGuard untuk Unscripted
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Kekalkan semua Enum dalam pakej engine & ui (digunakan oleh valueOf / entries untuk .sav)
-keepclassmembers enum com.muzrc.unscripted.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Kekalkan FileProvider & komponen AndroidX
-keep class androidx.core.content.FileProvider { *; }
-keep class com.muzrc.unscripted.BuildConfig { *; }

# Elak amaran tidak perlu
-dontwarn kotlin.**
-dontwarn kotlinx.**

# Kekalkan Jambatan JNI Natif Rust supaya R8 tidak menukar nama kaedah native
-keep class com.muzrc.unscripted.engine.NativeSimBridge { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
