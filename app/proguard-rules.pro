# PrayTimer release keeps minification off in v1 (see app/build.gradle.kts).
# Rules below are ready for when shrinking is enabled: keep JNA/UniFFI entry points.
-keep class id.praytimer.app.uniffi.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
