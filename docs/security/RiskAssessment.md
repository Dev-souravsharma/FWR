# Interpreting findings

SecurityEngine classifies up to 8,192 characters. Unsupported schemes and malformed supported payloads have no external action. Ordinary text remains unknown. A bare dotted hostname gets HTTPS. Web.kt requires a structured URI and canonicalizes it with OkHttp. The UI highlights ASCII host and public-suffix-based registrable domain, which can differ for private hosting suffixes.

Each unique Finding contributes once. A total of 6 or higher means high risk, 1–5 suspicious. Zero means low detected risk only for ordinary web links. Zero for internationalized names, payment, network or other content means unknown. Weights are review priorities, never probabilities. Actions are a separate policy. For example a familiar host can still be blocked.

| Weight | Reasons |
| --- | --- |
| 6 | Invalid, unsupported, credentials, blocked, threat match or possible brand imitation |
| 4 | Download-like filename |
| 3 | Open or WEP network |
| 2 | HTTP, IP, known shortener, four or more subdomains, heavy encoding, redirect hint, repeated query key or lure wording |
| 1 | More than 256 characters |
| 0 | Internationalized label |

Labels distinguish directly observed features from heuristic inferences. Domain.kt applies a small Unicode and digit mapping after Punycode decoding. For brands of at least five letters, near checks a single insertion, deletion or substitution by comparing suffixes after the first mismatch. The detector also checks entire subdomain labels and hyphenated tokens. Official names and their true subdomains are exempt only from the imitation heuristic. Official regional sites, shared hosting and SSO redirects can trigger false positives. Confusables and typo variants outside these checks can evade detection.

To add a rule, define a Finding and weight, mark inferences heuristic, emit it in its analyzer, add a localized resource and exhaustive Labels.kt mapping, then add positive, negative and familiar-domain tests. Explicitly update action policy for hard blocks. Edit Rules.official and Rules.shorteners using lowercase ASCII hosts. Update OkHttp to refresh its bundled public suffix data and retest private and multi-label suffixes.

## Threat data

The shipped assets/threats.txt has no records, source, license or snapshot date. No redistributable current feed was verified. The app always warns that current reputation is unavailable. Blank lines and comments starting with # are ignored. SecurityStore reads one domain per line through normalizeDomain. Matches include subdomains and prohibit opening. No automatic feed download occurs.

Before distribution of any data, verify redistribution terms, record publisher, URL, license, attribution, retrieval date and expiry alongside the snapshot, review false positives and add freshness handling in the report. Keep unavailable or stale messaging until this is implemented. A future opt-in service could deliver signed dated snapshots independent of user scans. Never upload QR contents to refresh reputation.
