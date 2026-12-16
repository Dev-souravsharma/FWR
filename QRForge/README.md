# QRForge 1.0 · Custom QR designer

One offline workflow for Android 8 and later. The app starts in the designer. There is no scanner screen, history, account, paywall, ad SDK or backend in this branch.

## Create a design

1. Pick a content type and enter the details. The initial example.com sample cannot be exported. Swipe the content row to see all ten formats. Switching formats clears the input fields.
2. Start from one of six quick styles or choose your own ink, gradient end and background. Hex values accept six digits. Choose dark ink on a light background.
3. In Shapes, select a pattern and a corner marker. Each row scrolls horizontally. In Logo, use the system picker to insert an image. PNG with a transparent background works best.
4. Save the 2048 × 2048 PNG, export SVG, or share a PNG. SVG keeps the QR shapes as vectors and embeds any logo as a raster image. Undo covers color and shape edits. Reset style also removes the logo.

The QR stores the supplied content. Design choices can change the encoded image, but QRForge does not host redirects or track scans. Anyone with the QR can read the payload, including Wi-Fi credentials. Check UPI details independently before sharing. The app holds the draft in memory, writes exports to the selected destination and creates temporary PNGs for sharing. Copies more than a day old are cleared on the next share.

## Implementation and checks

- Payload.kt validates the fields. Artwork.kt creates a QRose matrix with high error correction, a four-module quiet zone and independent corner shapes. A 4.5:1 minimum luminance contrast is an editor rule.
- Engine.kt renders the same SVG for the preview and export. ZXing Core only checks generated bitmaps in memory. An export requires a matching decode at preview and full size. This is a software check, not a print guarantee.
- MainActivity.kt contains the Compose editor. No camera permissions are needed.

Open QRForge in Android Studio with JDK 21 and Android SDK 37. From the QRForge folder, run the following.

```sh
chmod +x gradlew
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is under app/build/outputs/apk/debug/. The application ID is dev.sourav.qrforge. A debug key may differ from other previews. Use a separate test device if preserving an older installation matters.

Before publication, check compact screens, rotation, font scaling, dark mode, picker cancellation, Wi-Fi and payment encoding, sharing to another app and printing an SVG with an embedded logo. Scan the result on a second device. Sign a release bundle using the owner's upload key.
