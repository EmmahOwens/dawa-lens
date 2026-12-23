-keepattributes SourceFile,LineNumberTable,Signature,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-renamesourcefileattribute SourceFile

# Rust JNI entry class
-keep class com.dawainnovation.lens.NativeSearchPlugin { *; }

# ML Kit
-keep class com.google.mlkit.** { *; }

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.dawainnovation.lens.**$$serializer { *; }
-keepclassmembers class com.dawainnovation.lens.** {
    *** Companion;
}

# SQLCipher
-keep class net.zetetic.** { *; }
-keep class net.sqlcipher.** { *; }

# MapLibre
-keep class org.maplibre.android.** { *; }

# ONNX Runtime Android (Edge HTR)
-keep class ai.onnxruntime.** { *; }

# CameraX
-keep class androidx.camera.** { *; }
-keep interface androidx.camera.** { *; }
