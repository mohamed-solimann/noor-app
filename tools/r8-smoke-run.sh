#!/usr/bin/env bash
# The release APK — shrunk, optimized and obfuscated exactly as the bundle Play receives — walked
# the way a person walks it. This runs in its own emulator boot so its evidence is uploaded before
# the slower instrumented suite starts.
set -uo pipefail
out=shots
mkdir -p "$out"
PKG=com.soliman.masira
release=$(ls app/build/outputs/apk/release/*.apk 2>/dev/null | head -1)
echo "release APK: ${release:-missing}"
ls -l app/build/outputs/apk/release 2>/dev/null || true
if [ -z "$release" ]; then echo "FAIL: the release APK was not built"; exit 1; fi
adb install -r "$release" || { echo "FAIL: the release APK would not install"; exit 1; }
adb shell pm grant "$PKG" android.permission.ACCESS_FINE_LOCATION >/dev/null 2>&1 || true
adb shell pm grant "$PKG" android.permission.ACCESS_COARSE_LOCATION >/dev/null 2>&1 || true
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell pm grant "$PKG" android.permission.RECORD_AUDIO >/dev/null 2>&1 || true
timeout 420 python3 tools/r8_smoke.py "$out"
status=$?
adb exec-out screencap -p > "$out/06-release-final.png" || true
adb logcat -d > "$out/release-logcat.txt" || true
adb shell pm uninstall "$PKG" >/dev/null 2>&1 || true
echo "smoke exit: $status"
exit $status
