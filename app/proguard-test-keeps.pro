# Only the minified build that the instrumented tests run against uses this file: the tests name
# the app's classes, so R8 must not rename them away. The bundle that goes to Play does not read
# this file, so it is shrunk, optimized and obfuscated in full.
-keep class com.soliman.noor.** { *; }

# The instrumentation runner itself calls androidx.tracing.Trace. The app never does, so R8 removed
# it from this variant and the runner died with NoClassDefFoundError before any test ran. Only this
# test variant needs it; the bundle that goes to Play is not built with this file.
-keep class androidx.tracing.** { *; }
