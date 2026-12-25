# Keep line numbers so crash reports in Play Console are readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Planning engine and table reader: plain Java, no reflection, but keep them intact for safety.
-keep class com.bluefirebeetle.transportplanner.engine.** { *; }

# ML Kit / Play services ship their own rules; silence warnings from optional parts.
-dontwarn com.google.android.gms.**
-dontwarn com.google.mlkit.**
