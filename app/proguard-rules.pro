# OpenCV
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**

# Biometric & Play Services
-keep class androidx.biometric.** { *; }
-dontwarn com.google.android.gms.**

# ML Kit + Firebase Components + DataTransport (R8 full mode reflection & JNI safety)
-keep class com.google.mlkit.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
    public java.util.List getComponents();
}
-keep class com.google.firebase.components.** { *; }
-keep class * implements com.google.android.datatransport.runtime.backends.BackendFactory {
    public <init>();
}
-keep class com.google.android.gms.internal.mlkit_vision_text_bundled_common.** { *; }
-keep class com.google.android.libraries.vision.visionkit.pipeline.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.firebase.**
