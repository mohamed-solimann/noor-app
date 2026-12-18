# Only the minified build that the instrumented tests run against uses this file: the tests name
# the app's classes, so R8 must not rename them away. The bundle that goes to Play does not read
# this file, so it is shrunk, optimized and obfuscated in full.
-keep class com.soliman.noor.** { *; }
