# QR Linko Android builds

[Run QR Linko APK and AAB](https://github.com/Dev-souravsharma/FWR/actions/workflows/qr-linko.yml) from Dashboard or release/1.0.0. Dashboard builds the current release/1.0.0 branch. Pushes that change QRForge or this workflow on release/1.0.0 build that commit automatically. Keep the two workflow copies in sync. Update the branch filters and checkout ref for a new release branch.

CI uses JDK 21, Gradle 9.4.1 (independent of the project wrapper), SDK 37 and the app's existing version code. Increment versionCode in QRForge/app/build.gradle.kts before each new Play upload. CI runs release unit tests and creates both release formats. It never submits a release to Google Play.

## Enable signed downloads

FWR is public. Without these secrets the job checks both unsigned outputs and skips uploads. Partial configuration fails. Add all five as [Actions repository secrets](https://github.com/Dev-souravsharma/FWR/settings/secrets/actions). Only allow trusted collaborators to edit workflows.

| Secret | Value |
| --- | --- |
| ANDROID_KEYSTORE_BASE64 | Single-line Base64 of your Android upload keystore |
| ANDROID_KEYSTORE_PASSWORD | Keystore password |
| ANDROID_KEY_ALIAS | Upload key alias |
| ANDROID_KEY_PASSWORD | Private key password |
| ARTIFACT_PASSWORD | Separate high-entropy single-line password for the encrypted archive |

Use your existing upload key for a registered app. For a first release, create an upload key in Android Studio via Build → Generate Signed Bundle / APK → Android App Bundle → Create new. Back it up securely. Never commit credentials or put them in logs.

On macOS, replace the example path and copy the encoded keystore directly to the clipboard. Paste it into the secret field and clear the clipboard afterwards.

```sh
base64 < "$HOME/keys/upload.jks" | tr -d '\n' | pbcopy
```

## Retrieve the files

Run the workflow again after configuring secrets. Download the QR-Linko artifact within seven days and unzip it. In that folder, run these commands with GnuPG installed. Enter ARTIFACT_PASSWORD at the prompt.

```sh
gpg --output QR-Linko.tar --decrypt QR-Linko.tar.gpg
tar -xf QR-Linko.tar
```

Upload QR-Linko.aab to Play Console. QR-Linko.apk is for direct testing. If Google Play uses a different app signing key, the APK cannot update an existing Play installation in place.
