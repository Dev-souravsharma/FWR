#!/usr/bin/env bash
# Run on a disposable GitHub-hosted Linux runner, from QRForge.
set -euo pipefail
temp=$(mktemp -d)
adb="$ANDROID_HOME/platform-tools/adb"
emulator="$ANDROID_HOME/emulator/emulator"
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
image="system-images;android-35;google_apis;x86_64"
export ANDROID_SERIAL=emulator-5554
trap '"$adb" emu kill >/dev/null 2>&1 || true; rm -rf "$temp"' EXIT
"$tools/sdkmanager" "emulator" "platform-tools" "$image"
sudo chgrp "$(id -gn)" /dev/kvm
sudo chmod g+rw /dev/kvm
echo no | "$tools/avdmanager" create avd --force -n linko -k "$image"
keytool -genkeypair -keystore "$temp/test.jks" -alias smoke -keyalg RSA \
  -storepass android -keypass android -dname "CN=Ephemeral CI" -validity 2
"$ANDROID_HOME/build-tools/36.0.0/apksigner" sign --ks "$temp/test.jks" \
  --ks-pass pass:android --out "$temp/test.apk" app/build/outputs/apk/release/app-release-unsigned.apk
"$adb" start-server
"$emulator" -avd linko -port 5554 -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect > "$temp/boot.log" 2>&1 &
timeout 300 bash -c 'until [[ $("$1" shell getprop sys.boot_completed 2>/dev/null | tr -d "\r") == 1 ]]; do sleep 3; done' _ "$adb" || { tail -60 "$temp/boot.log"; exit 1; }
"$adb" shell input keyevent 82
"$adb" install "$temp/test.apk"
app=dev.sourav.qrlinko
"$adb" shell am start -W -n "$app/.MainActivity" -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT https://example.org
for attempt in {1..12}; do
  sleep 2
  "$adb" shell uiautomator dump /sdcard/report.xml >/dev/null || continue
  "$adb" exec-out cat /sdcard/report.xml > "$temp/report.xml"
  if grep -q 'Offline assessment' "$temp/report.xml" && grep -q 'Destination · example.org' "$temp/report.xml"; then
    echo "Optimized APK opened a shared link in the offline security report."
    exit 0
  fi
done
"$adb" logcat -b crash -d
exit 1
