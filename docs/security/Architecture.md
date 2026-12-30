# Following a scan

Open the QRForge Android project. Source paths below start in app/src/main/java/dev/sourav/qrlinko/security.

```mermaid
flowchart TD
    Photo[Camera or gallery] --> ML[ML Kit]
    ML --> Session[ScanSession]
    Manual[ScanTools] --> Session
    Share[SharedLink] --> Session
    Session --> Report[SecurityReport]
    Report --> Store[SecurityStore on IO]
    Store --> Engine[SecurityEngine]
    Engine --> Web[Web and Domain]
    Engine --> Payment
    Engine --> Wifi
    Engine --> Assessment
    Assessment --> History[Minimal history]
    Assessment --> Report
    Report --> Consent{Check online?}
    Consent -->|Approved| Inspector
    Inspector -->|Each hop| Engine
    Report --> Confirm{Open?}
    Confirm -->|Approved| Recheck[Check current rules]
    Recheck -->|Still allowed| External[New Android intent]
```

Studio remains the tab owner. MainActivity receives ACTION_SEND text/plain through its standard activity instance. SharedLink accepts one link in surrounding prose or the entire text if no link is recognized. Multiple web links in one message are ambiguous and ignored. File shares and background clipboard access are outside this flow. ScanSession is a lifecycle ViewModel. Compose observes its state directly. The report loads on entry and survives rotation by reassessing in-memory content. The session does not restore raw scans after process death.

SecurityStore serializes operations on Dispatchers.IO and keeps separate private preferences. A new report records at most 100 recent entries, newest first. Reopening the current result normally skips recording. Entries contain milliseconds, type, label and registrable domain only. There is no stored URL, SSID, payment ID, raw text, online chain or certificate. History reflects the offline assessment at scan time. Deletion does not modify Saved, the user-managed collection of generated codes. Saved can contain sensitive payloads when deliberately saved. Wi-Fi is excluded. Preferences have no extra encryption.

SecurityReport presents findings and passes only an approved Action and target to a new intent. It rechecks the original text against current rules on confirmation. A changed assessment must be reopened. No inbound Android intent extras are forwarded. Clipboard copy and Recreate are explicit full-content operations. DesignDialog, rendering, PNG/SVG export and image sharing remain separate.
