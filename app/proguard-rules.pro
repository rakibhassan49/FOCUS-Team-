# Preserve annotations, generics, and Kotlin metadata required by Firestore, Moshi, and Room
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keep class kotlin.Metadata { *; }

# Keep all Firestore data models and their fields/constructors/getters/setters
-keepclassmembers class com.example.data.model.** { *; }
-keep class com.example.data.model.** { *; }

# Keep Moshi reflection data classes (Bima Manual TOC & links JSON)
-keep class com.example.domain.school.RawTocJsonItem { *; }
-keep class com.example.domain.school.RawLinkJsonItem { *; }
-keepclassmembers class com.example.domain.school.RawTocJsonItem { *; }
-keepclassmembers class com.example.domain.school.RawLinkJsonItem { *; }

# Keep Room Database, Entities, and DAOs
-keep class com.example.data.local.** { *; }
-keepclassmembers class com.example.data.local.** { *; }

# Keep Android manifest components (Application, Activity, Services, Receivers, Widgets)
-keep public class * extends android.app.Application
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.appwidget.AppWidgetProvider

# Keep Google Play Services / Firebase / OkHttp / Coroutines safely
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.errorprone.annotations.**
