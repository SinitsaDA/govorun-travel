# Keep JNI bridges intact
-keep class ru.sinitsada.govorun.travel.asr.TinyAsrNative {
    native <methods>;
    *;
}
-keep class ru.sinitsada.govorun.travel.translate.HyMtNative {
    native <methods>;
    *;
}

# Keep Sherpa-ONNX JNI classes intact
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Keep kotlinx.serialization generated serializers & data classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class ru.sinitsada.govorun.travel.model.**$$serializer { *; }
-keepclassmembers class ru.sinitsada.govorun.travel.model.** {
    *** Companion;
}
-keepclasseswithmembers class ru.sinitsada.govorun.travel.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class ru.sinitsada.govorun.travel.data.**$$serializer { *; }
-keepclassmembers class ru.sinitsada.govorun.travel.data.** {
    *** Companion;
}
-keepclasseswithmembers class ru.sinitsada.govorun.travel.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
