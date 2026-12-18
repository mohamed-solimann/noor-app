# Applied to the instrumentation test APK only. The test code is not shipped, so there is nothing
# to gain from shrinking it, and a shrunk test APK is a test that can fail for the wrong reason.
-keep class ** { *; }
-dontwarn **
