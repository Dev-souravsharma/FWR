# Coverage and limitations

QR Linko cannot guarantee that a website, QR code, payment recipient or Wi-Fi network is safe. False positives and missed scams are possible. No online threat service is used. The threat asset is deliberately empty pending a verified source and redistribution license. The public suffix list identifies domain boundaries, not reputations or registrations.

- Heuristics use a small hand-maintained brand and shortener list. Domain normalization depends on Android IDN behavior. Shared hosting, legitimate lookalikes, short links and encoded login pages need human review.
- Only standard HTTPS hosts with a public IPv4 answer qualify for inspection. No HTTP, nonstandard ports, IP literals, proxies, JavaScript, HTML redirects, content scans or GET fallback. Servers can return misleading headers. TLS checking uses platform defaults without an extra revocation service. See NetworkSecurity.md for boundaries.
- External applications and the clipboard are outside this protection. Browser redirects may bypass a block on a later destination. Manually copying, recreating or sharing codes can reveal full contents. Familiar-domain settings never relax blocking.
- UPI requires lowercase upi://pay, pa, pn and INR cu. am is optional. Extensions outside Payment.kt, ambiguous plus encoding, repeated fields and extra encoded separators are rejected. Some valid merchant and signed QR codes therefore cannot launch. Reported details are claims only. No signatures, banking status or recipient identity are verified.
- Wi-Fi support covers common WIFI fields with escaped delimiters. Enterprise and vendor-specific formats may be rejected. Encryption is claimed by the code and cannot be authenticated offline. Connection is manual in Android Settings.
- Private preferences are local and unencrypted. The most recent report exists in memory. Raw scans are lost after process death. Saved is a separate user-directed collection. History has no raw payload replay.
