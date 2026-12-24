# Keep kotlinx.serialization models and serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.weravens.resoswitch.data.model.**$$serializer { *; }
-keepclassmembers class com.weravens.resoswitch.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.weravens.resoswitch.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.weravens.resoswitch.data.model.** { *; }

# Keep libsu classes
-keep class com.topjohnwu.superuser.** { *; }
