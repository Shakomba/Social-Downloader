# ── OkHttp3 ──────────────────────────────────────────────────────────────────
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }

# ── Jsoup ─────────────────────────────────────────────────────────────────────
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# ── Coil ──────────────────────────────────────────────────────────────────────
-dontwarn coil.**

# ── Kotlin ────────────────────────────────────────────────────────────────────
-keep class kotlin.Metadata { *; }
-keepclassmembers class **$WhenMappings { <fields>; }
-dontwarn kotlin.**
-dontnote kotlin.**

# ── Kotlin Coroutines ─────────────────────────────────────────────────────────
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembernames class kotlinx.** { volatile <fields>; }

# ── Jetpack Compose ───────────────────────────────────────────────────────────
-dontwarn androidx.compose.**

# ── AndroidX / Lifecycle ──────────────────────────────────────────────────────
-keep class * extends androidx.lifecycle.ViewModel { *; }
-keep class androidx.core.splashscreen.** { *; }

# ── App — keep extractors, sealed/data classes used at runtime ────────────────
-keep class com.socialdownloader.extractors.** { *; }
-keep class com.socialdownloader.downloader.DownloadProgress { *; }
-keep class com.socialdownloader.downloader.DownloadProgress$* { *; }
-keep class com.socialdownloader.ui.DownloadState { *; }
-keep class com.socialdownloader.ui.DownloadState$* { *; }

# ── Strip debug logs from release ─────────────────────────────────────────────
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
