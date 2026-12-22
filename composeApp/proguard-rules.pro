# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.gursoft.wordbee.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.gursoft.wordbee.**$$serializer { *; }
