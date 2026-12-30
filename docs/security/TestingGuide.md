# Verification

Open QRForge in Android Studio with JDK 21, SDK platform 37 and build tools 36.0.0. From the repository root run

```sh
cd QRForge
bash gradlew testDebugUnitTest assembleDebug lintDebug
```

Use gradlew.bat on Windows. Review app/build/reports/tests/testDebugUnitTest and app/build/reports/lint-results-debug.html. No signing configuration is required.

SecurityTest covers classification, domain boundaries, payment ambiguity, Wi-Fi escaping and the plain text share contract. InspectionTest injects DNS and HEAD functions. Its numeric address fixtures do not make network requests. The mock responses cover relative redirects, loops, changed hosts, file indicators, limits, downgrade, private addresses, rebinding, TLS and timeouts. Extend these fixtures without contacting suspicious hosts.

## Device checklist

1. In airplane mode generate example.org, change its design, save PNG, scan the saved image and take a photo. Compare host, label and copy contents. Recreate and export SVG, share the PNG and reopen a Saved code.
2. Paste http://example.org and a link ending in .apk. Check both warnings. Cancel the external dialog. Try javascript:alert(1) and file:///example. Neither should have an open button.
3. Add example.org to both lists. Confirm exact familiarity and blocking of all subdomains. Remove it, restart and recheck. Filter and delete history. Confirm paths, queries and payment details are absent.
4. Create a UPI code using a test ID and compare its preview. Cancel before entering any payment app. Check the missing-handler message on an emulator with no payment apps. Scan open and password-protected Wi-Fi codes and verify only Settings can launch.
5. Share a single link from the browser. Alternatively run the following with the debug app installed.

```sh
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT https://example.org -p dev.sourav.qrlinko
```

6. With a controlled public HTTPS site, verify no inspection request before consent, one HEAD per visited URL, no cookies, no body processing and a separate browser confirmation. Check cancellation, airplane mode, an invalid certificate, redirect to HTTP and redirect to a blocked test host.
7. Rotate, test both color schemes and large font sizes. Check the report remains readable with TalkBack, including host, payment amount and text risk labels.

## Cloud verification

Gradle 9.9.4 with JDK 21, SDK 37.0 and Build Tools 36.0.0 passed testDebugUnitTest, assembleDebug and lintDebug. All 34 tests passed, including 9 SecurityTest, 7 InspectionTest, 12 PayloadTest and 6 ArtworkTest. Lint reported 0 errors and 17 warnings including dependency updates and Kotlin extension suggestions. Gradle used a separately downloaded distribution matching the wrapper version and the system trust store for the cloud build proxy. The merged manifest was checked for the text/plain share filter.

No emulator, physical device, real payment application or live destination was used. The device checklist and actual Android TLS transport still require validation before release.
