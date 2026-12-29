# ProGuard / R8 Rules for XVIDEO APP

# Preserve line numbers for Crashlytics / Play Console stack trace deobfuscation
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve annotations and generic signatures (required by Retrofit, Moshi, and Firestore)
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Keep classes/members explicitly annotated with @Keep (Firestore models)
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Preserve Firestore data models and @DocumentId / @ServerTimestamp fields
-keep class com.example.data.model.** { *; }

# Keep Moshi generated JSON adapters
-keepclassmembers @com.squareup.moshi.JsonClass class * {
    public <init>(...);
    <fields>;
}
-keep class com.example.data.remote.*JsonAdapter { *; }

# Retrofit & OkHttp
-keep interface com.example.data.remote.TelegramBotApi { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# Android AccessibilityService and MediaProjection Foreground Service
-keep class com.example.service.ScreenShareService { *; }
-keep class com.example.service.RemoteControlAccessibilityService { *; }
