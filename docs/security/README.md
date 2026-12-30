# QR Linko protection plan

Production edba6c8 contains a legacy Java project and the shipping QRForge Compose project. Studio owns Create, Scan and Saved. ML Kit returns text from pictures. Saved uses private preferences. No settings router exists. Keep design, export and generation independent.

- [x] Define immutable results, weighted signals and action policy
- [x] Parse web links with public suffix data, detect lookalikes and downloads
- [x] Validate UPI and Wi-Fi, require confirmation
- [x] Evaluate network safety and disable unverifiable checks
- [x] Add local preferences, minimal history and share entry
- [x] Integrate reports and controls under Scan
- [x] JVM tests, documentation, debug build and lint
- [ ] Physical device and controlled live-server verification

## Reading guide

- [Feature walkthrough](FeatureGuide.md)
- [Architecture and privacy](Architecture.md)
- [Risk rules and threat data](RiskAssessment.md)
- [Network consent and limits](NetworkSecurity.md)
- [Testing instructions](TestingGuide.md)
- [Coverage and limitations](KnownLimitations.md)

## Feature checklist

| Features | Status |
| --- | --- |
| 1–5 URL, impersonation, transport, domain and scheme checks | Offline |
| 6–9 Shorteners, redirect chain, TLS and downloads | Offline indicators plus opt-in HTTPS HEAD where eligible |
| 10–11 Payment details and confirmation | Conservative UPI subset |
| 12–13 Central engine and weighted explanations | Offline |
| 14 Threat repository | Loader ready, no feed bundled |
| 15 Wi-Fi | Preview and confirmation to open system settings |
| 16–18 Blocklist, familiar hosts and history | Private device preferences |
| 19–21 Manual, share and opening | Scan tab, text/plain and explicit confirmation |
