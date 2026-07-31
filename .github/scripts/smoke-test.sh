#!/usr/bin/env bash
# Installs the debug APK on the running emulator, launches the main activity and
# fails if the app is not alive afterwards or logged a fatal exception.
# Runs inside reactivecircus/android-emulator-runner (adb already on PATH).
set -euo pipefail

APP_ID="${APP_ID:-com.jarret.retrofork}"
MAIN_ACTIVITY="${MAIN_ACTIVITY:-com.swordfish.lemuroid.app.mobile.feature.main.MainActivity}"

apk="$(find lemuroid-app/build/outputs/apk/freeDynamic/debug -name '*.apk' | head -n 1)"
if [ -z "$apk" ]; then
  echo "No debug APK found."
  exit 1
fi
echo "Installing $apk"

adb logcat -c
adb install -r -g "$apk"

adb shell am start -W -n "$APP_ID/$MAIN_ACTIVITY"

# Give the app a moment to get past onCreate and settle.
sleep 20

adb logcat -d > smoke-logcat.txt || true

status=0

if ! adb shell pidof "$APP_ID" > /dev/null 2>&1; then
  echo "FAIL: $APP_ID is not running 20s after launch."
  status=1
fi

if grep -Eq "FATAL EXCEPTION|beginning of crash" smoke-logcat.txt; then
  echo "FAIL: fatal exception in logcat."
  grep -E -A 40 "FATAL EXCEPTION" smoke-logcat.txt | tee smoke-crash.txt || true
  status=1
fi

if [ "$status" -eq 0 ]; then
  echo "PASS: $APP_ID launched and is still alive."
fi

exit "$status"
