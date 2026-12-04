# ChessShovel ProGuard rules

# Keep JavascriptInterface methods — stripped by default
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep service lifecycle classes
-keep class com.chessshovel.android.service.** { *; }
-keep class com.chessshovel.android.overlay.** { *; }

# DataStore
-keep class androidx.datastore.** { *; }

# Kotlin coroutines
-keepnames class kotlinx.coroutines.** { *; }

# Compose
-keep class androidx.compose.** { *; }
