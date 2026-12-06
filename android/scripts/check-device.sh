#!/usr/bin/env bash
set -uo pipefail
cd -- "$(dirname -- "$0")/.."
mkdir -p app/build/reports/device
./gradlew :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --console=plain
result=$?
if [[ "$result" -eq 0 ]]; then
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  result=$?
fi
if [[ "$result" -eq 0 ]]; then
  adb shell am instrument -w -r -e verifyUpgrade true -e class com.oddlylabs.image.UpgradePersistenceTest com.oddlylabs.image.test/androidx.test.runner.AndroidJUnitRunner > app/build/reports/device/upgrade.txt
  cat app/build/reports/device/upgrade.txt
  if ! grep -Fq 'OK (1 test)' app/build/reports/device/upgrade.txt; then result=1; fi
fi
adb logcat -d -v threadtime > app/build/reports/device/logcat.txt
adb exec-out screencap -p > app/build/reports/device/screen.png
adb pull /sdcard/Android/data/com.oddlylabs.image/files/android-gallery.png app/build/reports/device/ > /dev/null 2>&1 || true
adb pull /sdcard/Android/data/com.oddlylabs.image/files/save-dialog.xml app/build/reports/device/ > /dev/null 2>&1 || true
adb pull /sdcard/Android/data/com.oddlylabs.image/files/save-dialog.png app/build/reports/device/ > /dev/null 2>&1 || true
exit "$result"
