# Only the minified build that the instrumented tests run against uses this file. Two things are
# kept here, and neither is in the bundle that goes to Play, which does not read this file.
#
# 1. The app's own classes, because the tests address them by name.
-keep class com.soliman.noor.** { *; }
#
# 2. What the instrumentation runner itself needs. The runner and the test code call into libraries
# the app never touches, so R8 drops those classes from the app and the runner dies with
# NoClassDefFoundError before a single test runs: androidx.tracing.Trace was the first, kotlin.LazyKt
# the second. Keeping the libraries whole here ends that game of whack-a-mole; the app's own code
# and everything it calls is still shrunk, optimized and obfuscated in this variant.
-keep class androidx.test.** { *; }
-keep class androidx.tracing.** { *; }
-keep class androidx.compose.ui.test.** { *; }
-keep class androidx.compose.ui.test.junit4.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.** { *; }
-keep class org.junit.** { *; }
-keep class org.hamcrest.** { *; }
-keep class junit.** { *; }
-dontwarn **
