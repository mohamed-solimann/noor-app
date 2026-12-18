#!/usr/bin/env bash
# Runs the minified build on an emulator: first the release APK exactly as R8 shrank and
# obfuscated it, walked the way a person walks it, then the same R8 configuration carrying the
# instrumented tests, which check the adhan, the notifications and their timing, the Quran, the
# audio and the widgets from inside the app.
set -uo pipefail
out=shots
mkdir -p "$out"
PKG=com.soliman.masira
failed=()

grant() {
  adb shell pm grant "$PKG" android.permission.ACCESS_FINE_LOCATION >/dev/null 2>&1 || true
  adb shell pm grant "$PKG" android.permission.ACCESS_COARSE_LOCATION >/dev/null 2>&1 || true
  adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
  adb shell pm grant "$PKG" android.permission.RECORD_AUDIO >/dev/null 2>&1 || true
}

release=$(ls app/build/outputs/apk/release/*.apk 2>/dev/null | head -1)
minified=$(ls app/build/outputs/apk/minified/*.apk 2>/dev/null | head -1)
testapk=$(ls app/build/outputs/apk/androidTest/minified/*.apk 2>/dev/null | head -1)
echo "release APK:  ${release:-missing}"
echo "minified APK: ${minified:-missing}"
echo "test APK:     ${testapk:-missing}"
ls -l app/build/outputs/apk/release app/build/outputs/apk/minified app/build/outputs/apk/androidTest/minified 2>/dev/null || true

echo "===== the release APK, as R8 left it ====="
if [ -n "$release" ]; then
  adb install -r "$release" || failed+=("installing the release APK")
  grant
  adb logcat -c
  python3 tools/r8_smoke.py "$out" || failed+=("the release APK smoke run")
  adb exec-out screencap -p > "$out/06-release-final.png" || true
  adb logcat -d > "$out/release-logcat.txt" || true
  adb shell pm uninstall "$PKG" >/dev/null 2>&1 || true
else
  failed+=("the release APK was not built")
fi

echo "===== the same R8 run, with the tests inside it ====="
if [ -n "$minified" ] && [ -n "$testapk" ]; then
  adb install -r "$minified" || failed+=("installing the minified APK")
  grant
  adb install -r "$testapk" || failed+=("installing the test APK")
  adb shell am force-stop "$PKG"

  run() {
    cls=$1
    echo "----- $cls -----"
    adb shell am instrument -w -e class "com.soliman.noor.$cls" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" \
      | tee "$out/$cls.txt"
    if grep -qF "OK (" "$out/$cls.txt"; then
      echo "PASS: $cls"
    else
      echo "FAIL: $cls"
      failed+=("$cls")
    fi
  }

  # The adhan and its alarm path, the notification and the ten-minute warning, and the audio on the
  # alarm stream with the media volume at zero.
  adb shell cmd audio set-ringer-mode silent >/dev/null 2>&1 || true
  adb shell settings put global zen_mode 1 >/dev/null 2>&1 || true
  adb shell cmd media_session volume --stream 3 --set 0 >/dev/null 2>&1 || true
  run AdhanShotTest
  run SalatAudioTest
  run SalatNotificationTest
  adb shell cmd audio set-ringer-mode normal >/dev/null 2>&1 || true
  adb shell settings put global zen_mode 0 >/dev/null 2>&1 || true

  # The app itself: identity, the Quran reader and its search, the reading position, the adhkar,
  # the reminders' schedule, the widgets and the day rolling over.
  run AppIdentityTest
  run QuranShotTest
  run SurahSearchTest
  run ReadResetTest
  run MidnightRolloverTest
  run WidgetShotTest
  run RingWidgetShotTest
  run MyAdhkarTest
  run AdhkarShotTest
  run SalatScheduleTest
  run FollowUpTest
  run AboutTest

  adb shell dumpsys notification --noredact > "$out/minified-notifications.txt" || true
  adb logcat -d > "$out/minified-logcat.txt" || true
else
  failed+=("the minified APK or its test APK was not built")
fi

echo "===== what failed ====="
if [ ${#failed[@]} -eq 0 ]; then
  echo "everything passed"
  exit 0
fi
printf 'failed: %s\n' "${failed[@]}"
exit 1
