# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class tw.drill.roster.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class tw.drill.roster.**$$serializer { *; }
