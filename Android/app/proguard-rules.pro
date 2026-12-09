# org.json 通过反射拿字段，保留
-keep class org.json.** { *; }
# Coil 3 的 okhttp 网络层
-keep class coil3.** { *; }
-dontwarn coil3.**
-dontwarn okhttp3.**
-dontwarn okio.**
# 序列化到 SQLite 的模型不需要混淆保留（无反射），但保留行号方便排查
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Supabase / EncryptedSharedPreferences(Tink)：Tink 引用了编译期 errorprone 注解，运行期不存在
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi
# kotlinx.serialization：SupabaseAuth 的 UserSession 序列化走反射生成的 serializer，按库自带规则即可
-keepclassmembers class io.github.jan.supabase.** { *; }
-keepclassmembers class com.galnook.data.EncryptedSessionManager { *; }
