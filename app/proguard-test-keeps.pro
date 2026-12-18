# Only the minified build that the instrumented tests run against uses this file. The bundle that
# goes to Play does not read it.
#
# The app's own classes are kept because the tests address them by name.
-keep class com.soliman.noor.** { *; }
#
# The AndroidX libraries are kept whole because the instrumentation runner and the Compose test rule
# reach for classes the app itself never touches, and R8 drops those from the app. Each one showed
# up the same way: NoClassDefFoundError before the test body ran (androidx.tracing.Trace, then
# kotlin.LazyKt, then androidx.compose.ui.platform.InfiniteAnimationPolicy). Keeping the libraries
# here ends that. The app's own code and its resources still go through R8 in this variant, and the
# bundle that ships is a separate, fully obfuscated build that is walked by hand.
-keep class androidx.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.** { *; }
-keep class org.junit.** { *; }
-keep class org.hamcrest.** { *; }
-keep class junit.** { *; }
-dontwarn **
