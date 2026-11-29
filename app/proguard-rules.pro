# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.flexiblesoftware.kiara.**$$serializer { *; }
-keepclassmembers class com.flexiblesoftware.kiara.** {
    *** Companion;
}
-keepclasseswithmembers class com.flexiblesoftware.kiara.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# Security-Crypto / Tink / OkHttp optional JVM classes
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn com.google.crypto.tink.**
-dontwarn sun.misc.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn kotlin.jvm.functions.**
-keep class com.flexiblesoftware.kiara.data.db.** { *; }
-keep class com.flexiblesoftware.kiara.update.** { *; }
-keep class com.flexiblesoftware.kiara.data.prefs.** { *; }
