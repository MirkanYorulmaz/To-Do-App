#!/usr/bin/env bash
# Installiert App und Tests selbst, damit die Screenshots nach dem Lauf erhalten bleiben.
set -uo pipefail
PKG=io.github.mirkanyorulmaz.todo
./gradlew --build-cache installDebug installDebugAndroidTest || exit 1
adb shell settings put system time_12_24 24
adb logcat -c
adb shell am instrument -w -e class "$PKG.AppTest${ONLY_TEST:+#$ONLY_TEST}" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee result.txt
adb pull "/sdcard/Android/data/$PKG/files/shots" shots
if ! grep -q '^OK (' result.txt; then
  adb logcat -d -s AndroidRuntime:E TestRunner:E AppWidgetHostView:W | tail -80
  exit 1
fi
