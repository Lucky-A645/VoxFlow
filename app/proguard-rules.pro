# VoxFlow ProGuard Rules

# Keep AccessibilityService
-keep class com.voxflow.app.service.VoxFlowAccessibilityService { *; }
-keep class com.voxflow.app.service.VoiceCaptureService { *; }

# Keep OkHttp
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn kotlin.annotations.jvm.**

# Keep org.json
-keep class org.json.** { *; }

# Keep Kotlin coroutines
-keep class kotlinx.coroutines.** { *; }

# Keep our model classes
-keep class com.voxflow.app.core.** { *; }
-keep class com.voxflow.app.audio.** { *; }
-keep class com.voxflow.app.network.** { *; }
-keep class com.voxflow.app.service.** { *; }
-keep class com.voxflow.app.overlay.** { *; }

# Keep Parcelable implementations
-keep class * implements android.os.Parcelable { *; }

# Keep enum values
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}