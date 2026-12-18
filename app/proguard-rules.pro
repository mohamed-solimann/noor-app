# Masira 3.9.29 — R8 is on for the Play bundle from this version.
#
# Nothing in this app uses reflection: the rules below exist because the platform, not our code,
# builds these classes and calls into them by a name that only survives in a file R8 cannot see.

# The manifest names every one of these; the system instantiates them from that name.
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider
-keep public class * extends android.app.Application
-keep public class * extends android.app.backup.BackupAgentHelper

# The home-screen widgets are inflated in the launcher's process and their RemoteViews call back
# into these classes; the platform also reads their public methods.
-keep class * extends android.appwidget.AppWidgetProvider { *; }

# Parcelables are read back by the framework through their CREATOR field.
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# The settings file stores enums by name.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Compose and Kotlin read these at runtime.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,RuntimeVisibleAnnotations,AnnotationDefault

# The app's own entry points and the pieces the manifest, the widgets and the alarms address.
-keep class com.soliman.noor.SplashActivity { *; }
-keep class com.soliman.noor.MainActivity { *; }
-keep class com.soliman.noor.AdhanService { *; }
-keep class com.soliman.noor.AdhanReceiver { *; }
-keep class com.soliman.noor.SalatReceiver { *; }
-keep class com.soliman.noor.PrayerWidgetProvider { *; }
-keep class com.soliman.noor.NextPrayerWidgetProvider { *; }
-keep class com.soliman.noor.NextRingWidgetProvider { *; }

# Warnings that are not ours to fix: the platform ships classes the libraries only name.
-dontwarn org.jetbrains.annotations.**
-dontwarn kotlinx.coroutines.**

# Compose 1.6 with lifecycle 2.8: androidx.lifecycle.compose.LocalLifecycleOwner aliases the Compose
# UI one through a reflective lookup of androidx.compose.ui.platform.AndroidCompositionLocals_androidKt.
# R8 renamed that class, the lookup found nothing, and every read of LocalLifecycleOwner threw
# "CompositionLocal LocalLifecycleOwner not present" — which is exactly how 3.9.29 crashed on the
# release build while the debug build was fine. These keep the lookup's target intact.
-keep class androidx.compose.ui.platform.AndroidCompositionLocals_androidKt { *; }
-keep class androidx.compose.ui.platform.CompositionLocalsKt { *; }
-keep class androidx.lifecycle.compose.** { *; }
