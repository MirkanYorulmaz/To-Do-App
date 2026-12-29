#!/usr/bin/env bash
# Installiert App und Tests selbst, damit die Screenshots nach dem Lauf erhalten bleiben.
set -uo pipefail
PKG=io.github.mirkanyorulmaz.todo
./gradlew --build-cache installDebug installDebugAndroidTest || exit 1
adb shell settings put system time_12_24 24
adb logcat -c
RUNNER="$PKG.test/androidx.test.runner.AndroidJUnitRunner"
BLOCKED=blockedNotificationsAreMentioned
OK=true
run() {
  adb shell am instrument -w "$@" "$RUNNER" | tee result.txt
  grep -q '^OK (' result.txt || OK=false
}
if [ "${ONLY_TEST:-}" != "$BLOCKED" ]; then
  run -e class "$PKG.AppTest${ONLY_TEST:+#$ONLY_TEST}"
fi
# Eigener Durchgang, weil Android die App beim Entziehen der Berechtigung beendet.
if [ -z "${ONLY_TEST:-}" ] || [ "$ONLY_TEST" = "$BLOCKED" ]; then
  adb shell pm revoke "$PKG" android.permission.POST_NOTIFICATIONS
  run -e blocked true -e class "$PKG.AppTest#$BLOCKED"
fi
adb pull "/sdcard/Android/data/$PKG/files/shots" shots
if ! $OK; then
  adb logcat -d -s AndroidRuntime:E TestRunner:E AppWidgetHostView:W | tail -80
  exit 1
fi
