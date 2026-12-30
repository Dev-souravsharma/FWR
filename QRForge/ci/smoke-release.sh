#!/usr/bin/env bash
# Run on a disposable GitHub-hosted Linux runner, from QRForge.
set -euo pipefail
temp=$(mktemp -d)
adb="$ANDROID_HOME/platform-tools/adb"
emulator="$ANDROID_HOME/emulator/emulator"
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
image="system-images;android-35;google_apis;x86_64"
export ANDROID_SERIAL=emulator-5554
export ANDROID_USER_HOME="$temp/android"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
cleanup() {
  if [[ -n "${pid:-}" ]]; then
    "$adb" emu kill >/dev/null 2>&1 || true
    wait "$pid" || true
  fi
  rm -rf "$temp"
}
trap cleanup EXIT
"$tools/sdkmanager" "emulator" "platform-tools" "$image"
sudo chgrp "$(id -gn)" /dev/kvm
sudo chmod g+rw /dev/kvm
"$tools/avdmanager" create avd --force -n linko -k "$image" --device pixel_5 <<< no
"$emulator" -list-avds | grep -Fx linko
keytool -genkeypair -keystore "$temp/test.jks" -alias smoke -keyalg RSA \
  -storepass android -keypass android -dname "CN=Ephemeral CI" -validity 2
"$ANDROID_HOME/build-tools/36.0.0/apksigner" sign --ks "$temp/test.jks" \
  --ks-pass pass:android --out "$temp/test.apk" app/build/outputs/apk/release/app-release-unsigned.apk
"$adb" start-server
"$emulator" -avd linko -port 5554 -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader > "$temp/boot.log" 2>&1 &
pid=$!
for attempt in {1..100}; do
  kill -0 "$pid" || { tail -60 "$temp/boot.log"; exit 1; }
  if [[ $(timeout 5 "$adb" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]]; then
    break
  fi
  if [[ "$attempt" == 100 ]]; then tail -60 "$temp/boot.log"; exit 1; fi
  sleep 3
done
"$adb" shell input keyevent 82
"$adb" shell settings put global window_animation_scale 0
"$adb" shell settings put global transition_animation_scale 0
"$adb" shell settings put global animator_duration_scale 0
"$adb" install --no-incremental "$temp/test.apk"
# Allow system services and the launcher to settle before launching the app.
sleep 15
app=dev.sourav.qrlinko
"$adb" shell am start -W -n "$app/.MainActivity" -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT https://example.org
for attempt in {1..12}; do
  sleep 2
  "$adb" shell uiautomator dump /sdcard/report.xml >/dev/null || continue
  "$adb" exec-out cat /sdcard/report.xml > "$temp/report.xml"
  # Close only a launcher ANR. Never dismiss a QR Linko crash or ANR.
  if grep -Fq "Pixel Launcher isn't responding" "$temp/report.xml"; then
    "$adb" shell am force-stop com.google.android.apps.nexuslauncher
    continue
  fi
  if grep -q 'Offline assessment' "$temp/report.xml" && grep -q 'Destination · example.org' "$temp/report.xml"; then
    echo "Optimized APK opened a shared link in the offline security report."
    exit 0
  fi
done
grep -o 'text="[^"]*"' "$temp/report.xml" || true
"$adb" logcat -b crash -d
exit 1
