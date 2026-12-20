# Keep kotlinx.serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.averyanov.svitloonline.data.model.**$$serializer { *; }
-keepclassmembers class com.averyanov.svitloonline.data.model.** { *** Companion; }
-keepclasseswithmembers class com.averyanov.svitloonline.data.model.** { kotlinx.serialization.KSerializer serializer(...); }

-dontwarn com.google.errorprone.annotations.**
