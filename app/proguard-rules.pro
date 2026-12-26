# Yunmeng R8 rules
#
# 目标是「该留的留、能删的删」：full mode 下过宽的 keep 会把整类成员钉死，
# 白白丢掉内联与类合并的收益，所以这里只留真正被反射/序列化触达的东西。

# 基本属性：序列化、异常堆栈与行号可读性依赖它
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions, SourceFile, LineNumberTable
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# kotlinx.serialization：序列化器由反射按名查找，必须保名保成员
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.Yunmeng.love.**$$serializer { *; }
-if @kotlinx.serialization.Serializable class com.Yunmeng.love.**
-keepclassmembers class com.Yunmeng.love.<1> {
    static <1>$Companion Companion;
}

# Room：数据库实现由 KSP 生成并直接引用实体，实体本身不需要整类 keep，
# 只需保住 Room 注解方法与无参构造，避免 R8 把生成代码的调用点优化掉
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}

# OkHttp 平台探测与 Jsoup 可选字符集探测都是反射触达，缺类不应阻断构建
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.jsoup.**

# 崩溃留证要把堆栈写给人看：只保名字与行号，不阻止优化
-keepnames class com.Yunmeng.love.core.crash.CrashArchive { *; }
