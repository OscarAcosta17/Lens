# OpenCV
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**

# Biometric & Play Services
-keep class androidx.biometric.** { *; }
-dontwarn com.google.android.gms.**

# ML Kit Text Recognition (on-device)
-keep class com.google.mlkit.vision.text.** { *; }
-dontwarn com.google.mlkit.**
