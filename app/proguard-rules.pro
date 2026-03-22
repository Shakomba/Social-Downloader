# Add project specific ProGuard rules here.
-keep class com.socialdownloader.extractors.** { *; }
-keep class com.socialdownloader.downloader.** { *; }
-dontwarn okhttp3.**
-dontwarn org.jsoup.**
