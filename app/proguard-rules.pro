# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Keep generic signatures and annotations needed by Retrofit & Moshi codegen
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Retrofit service & models
-keep interface com.example.data.remote.GeminiApiService { *; }
-keep class com.example.data.remote.** { *; }
-keep class com.example.billing.*Dto { *; }

# Moshi KSP-generated adapters (loaded by name via Class.forName)
-keep @com.squareup.moshi.JsonClass class *
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-keep class **JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}

# CafeBazaar Poolakey & In-App Billing AIDL
-keep class ir.cafebazaar.poolakey.** { *; }
-keep class com.android.vending.billing.** { *; }
-keep interface com.android.vending.billing.** { *; }

# Keep Room database & entities
-keep class com.example.data.local.*Entity { *; }
-keep class * extends androidx.room.RoomDatabase

# OkHttp optional TLS platform providers (not used on Android)
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
