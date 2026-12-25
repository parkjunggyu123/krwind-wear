# KR-WIND Wear — R8/ProGuard rules (release build has minify disabled; kept for completeness).

# Keep Kotlin metadata
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keep class com.krwind.wear.data.** { *; }
