# Règles R8 d'AURA TV. Media3, Compose et Coil fournissent leurs propres règles consommateur.

# kotlinx.serialization : la bibliothèque fournit ses règles consommateur ; on garde en plus,
# par sécurité, les sérialiseurs générés des classes stockées sur l'appareil (sources.json,
# cache chiffré, progression, Ma liste, code parental) : un renommage rendrait ces fichiers illisibles.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,InnerClasses,Signature
-keepclassmembers @kotlinx.serialization.Serializable class com.aura.tv.** {
    static ** Companion;
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.aura.tv.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.aura.tv.**$$serializer { *; }
-if @kotlinx.serialization.Serializable class com.aura.tv.**
-keepclassmembers class <1> { <fields>; }

# OkHttp : avertissements sur des plateformes TLS optionnelles absentes d'Android.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
