# Moshi 依赖泛型签名与注解做反射式解析
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keep class com.squareup.moshi.** { *; }
-keep interface com.squareup.moshi.** { *; }
-dontwarn okio.**

# Moshi codegen 生成的 JsonAdapter 通过反射按命名约定查找
-keep class **JsonAdapter { <init>(...); }
-keepnames @com.squareup.moshi.JsonClass class *

# 网络层 DTO 的字段名参与 JSON 映射，不能被混淆
-keep class com.example.freemusic.data.remote.dto.** { *; }

# Retrofit 通过注解与泛型返回值构造代理
-keepattributes Exceptions
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# Room 生成的实现类通过反射按名称加载
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn androidx.room.paging.**

# Media3 的 Player.Listener 与 Service 由框架反射调用
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Hilt 生成的组件
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-dontwarn dagger.hilt.**

# 保留行号以便崩溃栈可读
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
