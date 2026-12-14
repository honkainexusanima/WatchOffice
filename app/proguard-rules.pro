# 四大组件由 Manifest 注册，R8 默认保留；此处显式双保险
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider

# 保留 Kotlin 元数据 / 注解 / 内部类信息
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
