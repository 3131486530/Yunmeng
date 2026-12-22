# Yunmeng R8 rules

# Kotlin metadata / reflection safety nets
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions, SourceFile, LineNumberTable
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# kotlinx.serialization
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.Yunmeng.love.**$$serializer { *; }
-if @kotlinx.serialization.Serializable class com.Yunmeng.love.**
-keepclassmembers class com.Yunmeng.love.<1> {
    static <1>$Companion Companion;
}

# Room
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Hilt / Dagger generated components
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# OkHttp platform hooks referenced reflectively
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Jsoup optional charset detectors
-dontwarn org.jsoup.**