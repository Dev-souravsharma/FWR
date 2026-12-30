# QR Linko

Scan. Create. Connect.

Application ID and namespace: `dev.sourav.qrlinko`. Previous installations use a different app ID and retain separate local data.

Native Kotlin and Jetpack Compose QR utility for Android 8.0 and newer.

## Run in Android Studio

1. Open the project folder containing settings.gradle.kts.
2. Use Android Studio Otter 2 Feature Drop or newer with the bundled JDK 21 or JDK 17. Install Android SDK Platform 37 and Build Tools 36.0.0 in SDK Manager.
3. Allow Gradle sync to finish. The first sync requires internet access to Google Maven, Maven Central, and Gradle.
4. Select the app configuration and an API 26+ device or emulator. Press Run. A physical device with a camera app is recommended for photo tests.

On macOS or Linux run `chmod +x gradlew` if extraction lost executable permissions. Run `./gradlew testDebugUnitTest compileDebugKotlin` or on Windows `gradlew.bat testDebugUnitTest compileDebugKotlin`.

## Device checks

- Create a Website code for example.com. Switch ink and rounded dots, export with Save PNG, then select it in Scan → Choose image. Expect https://example.com.
- Select Share and open the PNG on a second device. Use Scan → Take a photo and confirm the same URL. Scanning uses the system camera and a bundled ML Kit model, with no live camera overlay.
- Keep a code, restart, reopen it from Saved and delete it. Saved stores content only, with a limit of 50 entries. Wi-Fi payloads are excluded. Entries use private preferences without additional encryption. Shared images may remain in the app cache. Treat exported QR images like their original contents.
- Verify payment recipients independently. UPI codes encode a payment request and do not verify accounts or process transactions.
- Try a blank field, a malformed website and an out-of-range latitude. Try airplane mode after installation.

## Source guide

Payload.kt formats and validates input. Engine.kt uses QRose 1.3.1 matrix encoding, Android Canvas and ML Kit. MainActivity.kt manages Compose screens, document export and sharing. PayloadTest.kt contains the JVM tests.

Static codes only. No backend, subscriptions or analytics. The scanner reads the first QR with a text result. For best results use a clear image of a single code.


## Optional design editor

Generate a code or reopen a saved one. The original ink options and rounded dots work as before. Choose **Edit design** to preview extra colors, gradients, patterns, corner shapes and a logo. **Cancel** discards the draft. **Apply** updates the preview used by **Save PNG** and **Share**. **Restore original** brings back the basic controls. SVG export is available inside the editor.

Saved entries still retain only the content. Export the design as PNG or SVG to keep its appearance. Apply commits the current preview immediately. A failed preview scan shows a warning. Save PNG, Share and Save SVG check the full-size image against the original content before exporting. Check a physical print with another device before distributing it.

## Scam and phishing protection

Open **Scan** to check a link, view security history or manage domains. Photo scans and plain text shares use the same offline rules. Only a separately confirmed HTTPS header check contacts destinations for inspection. Results cannot guarantee safety. Review the [security guide](../docs/security/README.md) before enabling this in a release.

## Optimized Android releases

Version 1.1.0 proposes version code 2. Confirm it exceeds every code already used in Play Console before merging. Debug builds retain the default unminified configuration. Release builds use R8 and resource shrinking.

Run from QRForge with the CI toolchain:

```sh
gradle :app:testDebugUnitTest :app:testReleaseUnitTest :app:assembleRelease :app:bundleRelease
```

The feature branch checks the mapping, reports uncompressed DEX sizes and smoke-tests the optimized APK with a temporary key on an API 35 emulator. Unit tests alone do not exercise optimized bytecode. Only production uses the upload key and packages encrypted downloads. Keep mapping.txt from the encrypted archive with its exact APK, AAB and Git commit for crash retracing before the 7-day artifact expiry.

Before rollout, test camera and gallery scans, UPI and Wi-Fi previews, link checks, QR design, PNG and SVG export and reopening saved codes on a release build. Inspect the uploaded bundle in Play Console’s App bundle explorer for the actual DEX optimization, shrinking and obfuscation metrics. CI byte counts cannot establish compliance.
