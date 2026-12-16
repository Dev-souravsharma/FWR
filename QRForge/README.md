# QRForge Studio

This branch is an Android preview. It opens with local tools unlocked, no advertisements and no active checkout. It does not require a cloud account. The original app ID is unchanged. Use a test device or emulator with a backup of any important codes before installing a debug build.

## Run and test

Open the QRForge folder in Android Studio with JDK 21, Android SDK 37 and compatible build tools. The Java and Kotlin bytecode targets are both 17. Android 8.0 is the minimum. Run the following in this directory.

```sh
chmod +x gradlew
./gradlew testDebugUnitTest assembleDebug
node --test service/server.test.mjs
```

Node 24 is needed only for the optional service and its tests. The debug APK is written to app/build/outputs/apk/debug/. Use the existing wrapper and Google and Maven Central repositories.

## Explore the app

| Screen | What to try |
| --- | --- |
| Create | Generate a website, contact card or UPI code. Style it with a logo, patterns, gradient or caption. Compare the regular PNG, 4096 px PNG, styled PDF and plain vector SVG. Undo and redo cover design options, excluding base ink and rounded corners. |
| Health Doctor | Scroll below the preview or select a result from an image. Compare decoding under dimming, blur, occlusion, tilt and downsampling. Contrast is a sampled image range. Auto fix regenerates the selected payload in plain black and white. A physical print test is still essential. |
| Scan | Try live scanning, a camera photo, a gallery image with multiple codes, or Android Share from a screenshot. Pick a result and compare with a saved reference. UPI fields pa, pn and am mean payee address, name and amount. Check payment recipients independently. |
| Saved | Add folder names and hashtags to the search field on each saved entry. Search across both labels and content. Ordinary entries are local preferences without extra encryption. Wi-Fi is excluded. |
| Tools → Business card | Combine contact details, employer, job title and website, then export a vCard or QR. |
| Tools → Business posters | Add the store, UPI ID, optional phone, menu, review, WhatsApp and a logo. Choose a caption, palette and A4, A5 or counter format. Test every QR and proofread the actual printout. |
| Tools → Sticker sheets | Use UTF-8 CSV with no header and up to 60 rows. The first column is the payload, the second an optional short caption. Quote embedded commas. The output has 12 stickers per A4 page. |
| Tools → Encrypted QR | Create a message with a passphrase, then scan the code with QRForge. Share the passphrase independently. QFS1 uses PBKDF2-HMAC-SHA256, 600000 iterations, a random 16-byte salt and AES-256-GCM. |
| Tools → Vault | Enter content directly and authenticate for each save and reveal. Android Keystore protects the key. Enrollment changes, uninstalling or clearing data may prevent recovery. The vault does not move existing Saved entries. |
| Tools → Transfer | Choose up to 8192 bytes. Advance manually or play frames. The recipient scans one frame per action and saves the verified binary with a suitable file extension. Frames can arrive in any order. SHA-256 detects corruption. Frames are public and do not authenticate a sender. |
| Tools → Widget | Select a saved public code as default, optionally another for night. Pin a widget. All instances use the same copies. Android may delay the 6 am and 6 pm local changes. Clear widget copies separately. |

Live scanning and transfer reception use Google Play services and may need its scanner module downloaded initially. Camera and gallery decoding use bundled ML Kit. The app never opens a scanned link automatically. Shared images can remain in the app cache. Exported files and public widgets expose their content. Saved entries retain payloads, not design projects.

## Optional online workspace

Run one service per trusted owner. The workspace token grants full administrative access to that instance. Do not distribute it with an APK. Use an isolated test database.

```sh
cd service
export QR_ADMIN="$(openssl rand -hex 32)"
export QR_DB="$HOME/qrforge-preview.sqlite"
node server.mjs
```

The service binds to 127.0.0.1 on PORT (default 8080). Put it behind an HTTPS reverse proxy with request limits and restricted administrative access. Enter the HTTPS origin without a path and the workspace token in Tools → Online tools. Credentials remain in the current screen's memory. Publishing returns a public QR. Reenter credentials to edit, view the inbox or retrieve analytics. Keep the domain and database stable for printed codes.

- Link supports a default HTTPS destination and optional device, weekend, time and expiry rules. Expiry wins, followed by weekend, before/after noon in India, device, then default. The server uses the browser user agent.
- Capsule withholds the message until the UTC release time. The title is public immediately. This is scheduled access, with plaintext stored in SQLite.
- Menu shows plain text. Lost accepts finder messages. Event accepts unverified self check-ins. The owner sees up to 100 recent submissions per code. Optional QR_LOST_WEBHOOK accepts an HTTPS endpoint for open and message events with the opaque code ID and time. Delivery is best effort, throttled per event and code to once per minute.
- Analytics count page requests by UTC day, including repeats and automated previews. No unique visitor estimates. The dashboard displays up to 30 active days.
- Delete a code and its history using an authenticated DELETE to /admin/{id}. Plan retention and restrict database access before collecting personal data.
- Optional AI backgrounds require QR_ART_URL, QR_ART_MODEL and QR_ART_KEY for a compatible HTTPS image service returning data[0].b64_json, plus QR_ART_CREDITS for a cumulative workspace limit. The limit defaults to zero. Provider charges are separate. Only the prompt is sent for generation. The app composites the QR locally.

This service has no multi-tenant accounts or hosted business subscription provisioning. Use test data until access controls, abuse protection, privacy disclosures, backups and retention are reviewed.

## Play testing

Keep VERIFIER empty in Billing.kt for the unlocked preview. To test Pro, configure pro_monthly and pro_yearly as subscriptions with one base plan each, and pro_lifetime as a one-time product. Grant the server service account the required Play Developer API access for dev.sourav.qrforge. Set QR_PLAY_ACCOUNT to the absolute path of the server-side service account JSON, outside the repository. Set VERIFIER in the Android test build to the HTTPS /play/verify endpoint. Use a Play internal test track and license testers.

Test canceled checkout, pending purchases, renewal, expiry, grace period, revocation, acknowledgement retry, restore and unavailable connectivity. Pro requires successful online verification after launch. The sample verifier checks purchase state but does not bind purchases to user accounts. Add account binding, replay protection, monitoring and lifecycle notifications before commercial rollout. The hosted workspace has separate access. No live keys, deployment or Play listings are included.
