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

# OkHttp platform hooks referenced reflectively
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Jsoup optional charset detectors
-dontwarn org.jsoup.**

# Room：KSP 生成实现由 aar 内 consumer rules 覆盖，这里补齐实体与查询方法注解
-keep @androidx.room.Entity class * { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# 崩溃留证需要可读的方法名与行号，避免堆栈被内联/裁剪后无法定位
-keep class com.Yunmeng.love.core.crash.CrashArchive { *; }
-keepnames class com.Yunmeng.love.**.*ViewModel