# yt-dlp wrapper: parses JSON with Jackson and unpacks Python with commons-compress, partly via reflection.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.compress.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.brotli.**
-dontwarn org.tukaani.**
-dontwarn com.github.luben.**
-dontwarn org.objectweb.asm.**
-dontwarn java.beans.**

# Spotify auth library: parcelables and activities passed between apps by intent.
-keep class com.spotify.sdk.android.auth.** { *; }
