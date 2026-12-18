#!/usr/bin/env bash
# The instrumented tests against the same R8 configuration as the bundle. Every call is bounded so
# one test that waits forever cannot swallow the whole run: a timeout is a failure, and a failure
# is reported, never hidden.
set -uo pipefail
out=shots
mkdir -p "$out"
PKG=com.soliman.masira
failed=()

minified=$(ls app/build/outputs/apk/minified/*.apk 2>/dev/null | head -1)
testapk=$(ls app/build/outputs/apk/androidTest/minified/*.apk 2>/dev/null | head -1)
echo "minified APK: ${minified:-missing}"
echo "test APK:     ${testapk:-missing}"
ls -l app/build/outputs/apk/minified app/build/outputs/apk/androidTest/minified 2>/dev/null || true
if [ -z "$minified" ] || [ -z "$testapk" ]; then
  echo "FAIL: the minified APK or its test APK was not built"
  exit 1
fi

adb install -r "$minified" || { echo "FAIL: the minified APK would not install"; exit 1; }
adb shell pm grant "$PKG" android.permission.ACCESS_FINE_LOCATION >/dev/null 2>&1 || true
adb shell pm grant "$PKG" android.permission.ACCESS_COARSE_LOCATION >/dev/null 2>&1 || true
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell pm grant "$PKG" android.permission.RECORD_AUDIO >/dev/null 2>&1 || true
adb install -r "$testapk" || { echo "FAIL: the test APK would not install"; exit 1; }
adb shell am force-stop "$PKG"

run() {
  cls=$1
  echo "----- $cls -----"
  adb shell am force-stop "$PKG" >/dev/null 2>&1 || true
  adb logcat -c >/dev/null 2>&1 || true
  timeout 180 adb shell am instrument -w -e class "com.soliman.noor.$cls" \
    "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "$out/$cls.txt"
  # A crashed process tells the log the reason, not the instrumentation output.
  adb logcat -d -b crash > "$out/$cls-crash.txt" 2>/dev/null || true
  adb logcat -d > "$out/$cls-logcat.txt" 2>/dev/null || true
  if grep -qF "OK (" "$out/$cls.txt"; then
    echo "PASS: $cls"
  else
    echo "FAIL: $cls"
    grep -m3 -E "FATAL EXCEPTION|Caused by|shortMsg|AssertionError|Exception" "$out/$cls-crash.txt" "$out/$cls.txt" 2>/dev/null || true
    failed+=("$cls")
  fi
  adb shell am force-stop "$PKG" >/dev/null 2>&1 || true
}

# A single test can be asked for while diagnosing one failure: TESTS=AdhanShotTest.
wanted() {
  [ -z "${TESTS:-}" ] && return 0
  case ",$TESTS," in *",$1,"*) return 0;; esac
  return 1
}

# The adhan and its alarm path, the notification and the ten-minute warning, and the audio on the
# alarm stream with the media volume at zero.
adb shell cmd audio set-ringer-mode silent >/dev/null 2>&1 || true
adb shell settings put global zen_mode 1 >/dev/null 2>&1 || true
adb shell cmd media_session volume --stream 3 --set 0 >/dev/null 2>&1 || true
wanted AdhanShotTest && run AdhanShotTest
wanted SalatAudioTest && run SalatAudioTest
wanted SalatNotificationTest && run SalatNotificationTest
adb shell cmd audio set-ringer-mode normal >/dev/null 2>&1 || true
adb shell settings put global zen_mode 0 >/dev/null 2>&1 || true

# The app itself: identity, the Quran reader and its search, the reading position, the adhkar,
# the reminders' schedule, the widgets and the day rolling over.
wanted AppIdentityTest && run AppIdentityTest
wanted QuranShotTest && run QuranShotTest
wanted SurahSearchTest && run SurahSearchTest
wanted ReadResetTest && run ReadResetTest
wanted MidnightRolloverTest && run MidnightRolloverTest
wanted WidgetShotTest && run WidgetShotTest
wanted RingWidgetShotTest && run RingWidgetShotTest
wanted MyAdhkarTest && run MyAdhkarTest
wanted AdhkarShotTest && run AdhkarShotTest
wanted SalatScheduleTest && run SalatScheduleTest
wanted FollowUpTest && run FollowUpTest
wanted AboutTest && run AboutTest

adb shell dumpsys notification --noredact > "$out/minified-notifications.txt" || true
adb logcat -d > "$out/minified-logcat.txt" || true

echo "===== what failed ====="
if [ ${#failed[@]} -eq 0 ]; then
  echo "every test passed"
  exit 0
fi
printf 'failed: %s\n' "${failed[@]}"
exit 1
