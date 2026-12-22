# MQTT WoL — Master / Slave

An Android application (Kotlin + Jetpack Compose) that enables **reliable remote Wake-on-LAN (WoL)** over the internet using **MQTT** and a two-device **Master / Slave** architecture — with no router port forwarding, dynamic DNS, or VPN required.

---

## Why This Project Exists

Standard Wake-on-LAN works by broadcasting a UDP **Magic Packet** on a local area network (LAN). Because UDP broadcasts cannot traverse the internet, home NAT, or carrier CGNAT, waking a desktop PC from 4G/5G or an external Wi-Fi network normally requires exposing router ports or maintaining a VPN server.

**MQTT WoL** solves this with a single Android APK that operates in two selectable roles:

- **Master (Remote Control):** Runs on your everyday phone (4G/5G or any external Wi-Fi). It only stores friendly **PC names** — no MAC addresses or local IPs required. It publishes wake/status/power commands over MQTT and displays real-time PC state, boot times, and Slave telemetry.
- **Slave (Local LAN Bridge):** Runs 24/7 on a dedicated spare Android phone or tablet left on your home/office Wi-Fi. It subscribes to MQTT commands, maps each PC name to its local **MAC / IP / Broadcast / WoL port**, emits Magic Packets on the LAN, monitors whether each PC is actually online, and reports changes and device presence back to the Master.

---

## Architecture

```mermaid
flowchart LR
    Master["Master Device (4G / 5G / Remote Wi-Fi)"]
    Broker["MQTT Broker (TCP / TLS)"]
    Slave["Slave Device (Home / Office Wi-Fi, 24/7 Service)"]
    PC["Target PC (Ethernet, WoL Enabled)"]
    Agent["Optional Local PC Agent (HTTP Webhook)"]

    Master -->|"JSON cmd (+ optional HMAC)"| Broker
    Broker -->|"Subscribe commandTopic"| Slave
    Slave -->|"UDP Magic Packet (port 9)"| PC
    Slave -->|"ICMP / TCP Online Probes"| PC
    Slave -.->|"POST /shutdown, /reboot, /sleep"| Agent
    Slave -->|"Status, ACKs & Retained Presence (LWT)"| Broker
    Broker -->|"Subscribe statusTopic & presence/+"| Master
```

Both devices communicate exclusively through an MQTT broker (public brokers like EMQX/Mosquitto/HiveMQ or your own private TLS broker).

---

## Screenshots

*(Captured from live devices with personal PC names, Slave model names, MAC addresses, IP addresses, broker hostnames, and MQTT topics redacted.)*

### Master Mode

| Master Dashboard (Hero Wake & Live Presence) | PC Boot Statistics & Remote Power Control | Wake Schedules (AlarmManager) |
| :---: | :---: | :---: |
| <img src="docs/screenshots/master_dashboard.png" width="260" alt="Master Dashboard" /> | <img src="docs/screenshots/master_stats.png" width="260" alt="PC Statistics and Remote Power Control" /> | <img src="docs/screenshots/master_schedules.png" width="260" alt="Wake Schedules" /> |

### Slave Mode & Settings

| Slave Landscape Dashboard (3-Column AMOLED) | Hardware Volume Button Shortcut (Screen Off) |
| :---: | :---: |
| <img src="docs/screenshots/slave_dashboard.png" width="440" alt="Slave Landscape Dashboard" /> | <img src="docs/screenshots/slave_volume_shortcut.png" width="440" alt="Volume Button Shortcut" /> |

| Color Themes (6 Dark / AMOLED Palettes) | Filterable Event Log Viewer (100 Entries) |
| :---: | :---: |
| <img src="docs/screenshots/settings_themes.png" width="440" alt="Color Themes Settings" /> | <img src="docs/screenshots/log_viewer.png" width="440" alt="Filterable Log Viewer" /> |

<p align="center">
  <img src="docs/screenshots/settings_language.png" width="520" alt="Language Settings (6 Languages)" /><br />
  <sub>Settings — Language Selection (Português, English, Español, Français, Deutsch, Italiano)</sub>
</p>

---

## Core Features

### Master Mode
- **One-Tap Wake Hero Cockpit & Multi-PC Management:** Trigger individual PCs, use **Wake All** broadcast, and switch seamlessly between a responsive Portrait dashboard and a 3-column Landscape AMOLED cockpit.
- **Single Shared MQTT Connection (`SharedMqttHub`):** `MasterScreen` and the optional background `WolMasterService` (push-only, zero polling) share one MQTT connection to prevent duplicate clients and redundant alerts.
- **Live Slave Presence & Telemetry:** Real-time Online/Offline status powered by **MQTT Last Will & Testament (LWT)** and retained presence messages, including battery percentage, charging indicator, low-battery eco throttle state, and Wi-Fi SSID.
- **Multi-Slave Routing:** Monitor multiple Slave devices simultaneously and optionally bind each Master PC to a specific `targetSlaveId` (or leave blank to target any active Slave).
- **Boot & Uptime Statistics (`PcStatsDialog`):** Tracks last boot duration (seconds from wake request to confirmed online), ping latency (ms), wake success rate, total wake count, and last seen online timestamp.
- **Optional Remote Power Control:** Trigger **Sleep**, **Reboot**, or **Shutdown** (with confirmation dialog) via a Slave-side local HTTP webhook.
- **Scheduled Wakes (`AlarmManager`):** Create, edit, toggle, and delete repeating (weekday/weekend/custom days) or one-shot wake schedules. One-shot schedules automatically disable after firing; repeating alarms and active background services are restored after device reboot or app update (`BootCompletedReceiver`). Includes an Android 12+ exact alarm permission helper.
- **Quick Entry Points:**
  - **Per-PC Home Screen Widgets** (`WolWidgetConfigActivity`) — bind each widget instance to a specific PC or follow the default PC automatically.
  - **Pinned Launcher Shortcuts & Deep Links** (`wol://wake?pcName=<name>`).
  - **Android Quick Settings Tile** (`WolQuickSettingsTileService`) for 1-tap Wake from the notification shade (Android 7+).

### Slave Mode
- **24/7 Foreground Service (`WolSlaveService`):** Keeps MQTT listening active with `PARTIAL_WAKE_LOCK`, `WifiLock`, and a **transient `MulticastLock`** acquired only during Magic Packet dispatch and network scans to save battery.
- **Multi-Probe Online Verification (`verifyPcOnlineConfirmed`):** Confirms PC power state using multiple probes (system ICMP `ping` with forced timeout cleanup, `InetAddress.isReachable`, and TCP connects on custom `checkPort` or default ports `445, 135, 80, 22, 3389`) to minimize false positives. Runs rapid burst checks immediately after sending a Magic Packet.
- **Battery Telemetry & Eco Throttling:** Publishes a retained presence heartbeat every 60 seconds with battery % and Wi-Fi SSID. Automatically slows periodic PC probing when battery drops to `<= 15%` and unplugged.
- **Local Subnet Network Scanner (`NetworkScannerDialog`):** Scans the actual interface subnet prefix (capped for very large subnets) to auto-fill PC IP and hostname, reading `/proc/net/arp` with an `ip neigh show` fallback. Displays an informational notice on Android 10+ where SELinux restricts MAC address access.
- **Auto-Launch Companion App:** Automatically opens a chosen installed app (e.g., Moonlight, Parsec, AnyDesk, RDP) and posts a notification when a PC transitions from Offline → Online after a Magic Packet.
- **Screen-Off Hardware Volume Shortcut:** Press `Volume +`, `Volume -`, or either key while the screen is **off** to wake selected PCs and open the app immediately (`VolumeWakeCoordinator` + optional `WolVolumeAccessibilityService` + silent `AudioTrack`/`MediaSession` fallback, with active-call protection).

### Cross-Cutting UX & Diagnostics
- **QR Code & Text Sync (`QrSyncDialog`):** Transfers broker host, port, TLS (`useSsl`), topics, and HMAC `sharedSecret` between devices. Optional checkboxes allow including MQTT credentials and full Slave PC definitions (MAC/IP/ports/webhook/auto-launch).
- **Full JSON Backup & Restore:** Copy a complete configuration backup (MQTT, timing, Master PCs, Slave PCs, schedules) to the clipboard and restore it in Settings.
- **Themes & Display Controls:** 6 dark/AMOLED themes (`Cyber Cyan`, `Emerald Matrix`, `Sunset Amber`, `Electric Purple`, `Crimson Red`, `Midnight OLED`), **Keep Screen On**, Orientation lock (`Auto` / `Portrait` / `Landscape`), and Full-Screen mode.
- **Localization:** Full UI localization in **6 languages** (Português, English, Español, Français, Deutsch, Italiano) with instant runtime switching.
- **100-Entry Event Log Viewer (`LogViewerDialog`):** Filterable by level (`INFO`, `SUCCESS`, `WARN`, `ERROR`) with one-tap clipboard export.
- **Safety Confirmations:** Confirmation dialogs before deleting PCs, deleting schedules, or sending remote power commands.

---

## Security & Privacy

- **Unique Default Topic Namespace:** On fresh installation, the app generates unique random topics (`wol/<8-char-id>/command` and `wol/<8-char-id>/status`) instead of sharing generic global topics on public brokers.
- **TLS / SSL Support:** Supports encrypted MQTT connections (`ssl://`, typically port `8883`).
- **HMAC-SHA256 Command Signing (Optional):** When a `sharedSecret` is configured, every outgoing command is signed with `HMAC-SHA256(secret, "$action|$pcName|$timestamp")`. The Slave verifies the signature in constant time (`MessageDigest.isEqual`) and rejects unsigned, tampered, or expired commands (`|now - timestamp| > 300s`).
- **Deep Link Token Protection (Optional):** Protect browsable `wol://wake` links with a required `&token=<secret>` query parameter.
- **Keystore-Backed Credential Storage:** `password`, `sharedSecret`, and `deepLinkToken` are encrypted with `AndroidKeyStore` (`AES-256-GCM`) inside a dedicated `mqtt_wol_secure_prefs` file, explicitly excluded from Android Auto Backup and Device Transfer (`backup_rules.xml` / `data_extraction_rules.xml`).
- **Masked Secret Inputs:** Password and HMAC secret fields use `PasswordVisualTransformation` with visibility toggles.

---

## MQTT Protocol Reference

### Topics
| Topic | Direction | Purpose |
| :--- | :--- | :--- |
| `<commandTopic>` | Master → Slave | Wake, check status, ping, and remote power commands |
| `<statusTopic>` | Slave → Master | PC online/offline reports, Wake/Power ACKs, PONG replies |
| `<statusTopic>/presence/<slaveId>` | Slave → Master | Retained Slave online/offline state (LWT) + battery/Wi-Fi telemetry |

### Command Payloads (Master → Slave)
Example `wake` command (optional `targetSlaveId` and `sig` omitted when unused):
```json
{
  "action": "wake",
  "cmd": "wake",
  "type": "WAKE_COMMAND",
  "sender": "master",
  "role": "master",
  "pcName": "PC Gamer",
  "targetPc": "PC Gamer",
  "senderId": "wol_client_a1b2c3",
  "targetSlaveId": "Home",
  "timestamp": 1734800000000,
  "sig": "<hmac-sha256-hex>"
}
```
Supported `action` values:
- `wake` — send Magic Packet to matching PC (exact name → normalized name → substring → MAC → single-PC fallback)
- `check_status` — immediately verify and report status for `pcName` (or all PCs if empty)
- `ping` — respond with `PONG` containing IP, interface, battery %, and Wi-Fi SSID
- `shutdown` / `reboot` / `sleep` — forward to the configured local HTTP webhook on the Slave

Signature canonical string:
```text
"$action|$pcName|$timestamp"
```

### Status & Presence Payloads (Slave → Master)
- **Status report** (`action: "status_change"` or `"status_response"`): `pcName`, `isOnline`, `responseTimeMs`, `ip`, `mac`, `slaveId`, `slaveLabel`, battery fields.
- **Wake ACK** (`action: "wake_ack"`): `status: "OK" | "ERROR"`, `pcName`, `mac`, `message`.
- **Power ACK** (`action: "power_ack"`): `status: "OK" | "ERROR"`, `powerAction`, `pcName`, `message`.
- **Slave presence** (`action: "slave_presence"`, `retained: true`, QoS 1): `slaveOnline`, `status: "SLAVE_ONLINE" | "SLAVE_OFFLINE"`, `slaveId`, `slaveLabel`, `slaveBattery`, `isCharging`, `wifiSsid`, `isLowBatteryThrottled`.

### Optional Local PC Agent Webhook
If a Slave PC defines `remotePowerBaseUrl` (e.g., `http://192.168.1.100:8085`), the Slave issues:
- `POST <baseUrl>/shutdown`
- `POST <baseUrl>/reboot`
- `POST <baseUrl>/sleep`
- Header: `Content-Type: application/json` (and `Authorization: Bearer <remotePowerToken>` if set)
- Body: `{"action":"shutdown"}` (or `reboot` / `sleep`)

---

## Quick Setup Guide

1. **Enable WoL on your PC:**
   - Enable *Wake-on-LAN / Power On By PCI-E* in BIOS/UEFI.
   - In Windows Device Manager (or Linux `ethtool`), enable *Magic Packet* wake on the wired Ethernet adapter and disable ErP/Deep Sleep power-cut modes.
2. **Configure the Slave device** (spare Android phone/tablet on your home Wi-Fi):
   - Open the app and select **SLAVE**.
   - Add your PC(s) manually or via **Scan Network** (PC Name, MAC, local IP, broadcast IP, WoL port `9`).
   - Grant **Allow Background** (disable battery optimizations) and any OEM auto-start restrictions.
   - Optionally configure **Auto-launch App** and the **Screen-Off Volume Button Shortcut**.
   - Open **QR Sync → Generate QR** (check *"Include MQTT credentials"* if using a private broker).
3. **Configure the Master device** (your main phone):
   - Open the app and select **MASTER**.
   - Open **QR Sync → Scan QR / Paste** and scan the Slave's QR code to sync broker, topics, TLS, HMAC secret, and PC names.
   - Tap **Ping Slave** to verify round-trip connectivity, then tap **Wake**!

> **Note on sideloading on Android / Samsung One UI:**
> - If an older copy signed with a different keystore is already installed, uninstall it first (back up your settings/QR first).
> - On Samsung devices with **Auto Blocker** enabled (One UI 6+), temporarily allow the install under *Settings → Security and privacy → Auto Blocker*.
> - If **Google Play Protect** displays *"App blocked to protect your device"* due to a new self-signed release key + accessibility permissions, tap **More details → Install anyway** (or temporarily pause Play Protect scanning during install and re-enable it afterward).

---

## Building, Testing & GitHub Releases (Windows)

### Prerequisites
- **JDK 21** (Robolectric / Android SDK 36 require Java 21; `gradlew.bat` automatically detects `%USERPROFILE%\AndroidBuild\jdk21` and overrides a JDK 17 `JAVA_HOME`).
- **Android SDK** with platform **android-36.1** (auto-detected at `%USERPROFILE%\AndroidBuild\sdk`).

### Release Signing Configuration
Keep your release keystore **outside** the repository. Configure it in either:
- **Properties file:** `%USERPROFILE%\.android\mqtt-wol-release.properties`
  ```properties
  storeFile=C:/Users/<user>/.android/mqtt-wol-release.jks
  storePassword=<password>
  keyAlias=mqttwol
  keyPassword=<password>
  ```
- **Environment variables:** `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (or override the properties file path with `MQTT_WOL_SIGNING`).

Without either, `:app:assembleRelease` produces an unsigned APK.

### Build & Test Commands
```bat
:: Run all unit & Robolectric tests
.\gradlew.bat :app:testDebugUnitTest --no-configuration-cache

:: Build signed, R8-minified release APK + copy to dist\ + generate .sha256
.\gradlew.bat :app:assembleRelease --no-configuration-cache

:: Interactive mode (prompts for clean build, generates .sha256, offers GitHub Release)
.\gradlew.bat
```
Build outputs:
- `dist\MQTT_WoL_V<version>.apk`
- `dist\MQTT_WoL_V<version>.apk.sha256`

### Publishing a GitHub Release
`release_github.bat` bumps `versionName`/`versionCode` in `app\build.gradle.kts`, builds the release APK and `.sha256`, commits and creates an annotated git tag `v<version>`, pushes to `origin`, and creates/updates the release at:
`https://github.com/sergio-isidoro/Wake-On-Lan_APP_Master-Slave`

```bat
:: Interactive version bump + build + tag + publish
.\release_github.bat

:: Specify version and run a clean build
.\release_github.bat 1.2.0 --clean --notes "Release notes here"

:: Upload the already-built dist\APK + .sha256 without rebuilding
.\release_github.bat 1.1.0 --skip-build

:: Show all flags
.\release_github.bat --help
```

Authentication order:
1. GitHub CLI (`gh`) if installed and authenticated.
2. Fallback to GitHub REST API via PowerShell using the first available token from:
   `GITHUB_TOKEN` → `GH_TOKEN` → `.env` (`GITHUB_TOKEN=...`) → Windows Credential Manager (`git credential fill`) → interactive secure prompt.

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                      # Entry point, theme/i18n wiring, deep links, role service switch
├── WolApplication.kt                    # Notification channels
├── data/AppPreferences.kt               # Thread-safe persistence, unique topics, backups, widget map, logs
├── model/Models.kt                      # Data models (MqttConfig, MasterPc, SlavePc, WakeSchedule, etc.)
├── mqtt/
│   ├── MqttManager.kt                   # Paho MQTT client with LWT, retained, NetworkCallback & destroy()
│   ├── MqttProtocol.kt                  # Unified JSON builders/parsers, HMAC signing & multi-slave routing
│   └── SharedMqttHub.kt                 # Shared Master MQTT connection & one-shot publisher
├── receiver/
│   ├── BootCompletedReceiver.kt         # Restores alarms & background services after reboot/update
│   └── WolScheduleReceiver.kt           # AlarmManager wake trigger, exact alarm helpers & one-shot disable
├── service/
│   ├── WolMasterService.kt              # Optional 2nd-plan Master push foreground service
│   ├── WolSlaveService.kt               # 24/7 Slave foreground service, LWT presence, heartbeat & power webhooks
│   ├── WolVolumeAccessibilityService.kt # Optional screen-off hardware volume key interceptor
│   └── WolQuickSettingsTileService.kt   # Android Quick Settings 1-tap wake tile
├── ui/
│   ├── viewmodel/                       # MasterViewModel & SlaveViewModel
│   ├── theme/                           # 6 dark/AMOLED Material 3 color schemes
│   ├── MasterScreen.kt / SlaveScreen.kt # Role dashboards (Portrait & 3-column Landscape)
│   ├── InitRoleScreen.kt                # First-run role selection
│   └── *Dialog.kt / VolumeShortcutCard.kt
├── util/
│   ├── Localization.kt                  # English & Portuguese (PT-PT) string tables
│   ├── NetworkUtils.kt                  # ICMP/TCP probes, subnet scanner, ARP/ip neigh, HTTP webhooks, locks
│   ├── SecurePrefsHelper.kt             # AndroidKeyStore AES-256-GCM storage & HMAC-SHA256 helpers
│   ├── ShortcutHelper.kt                # Pinned launcher shortcuts & deep-link clipboard helper
│   ├── VolumeWakeCoordinator.kt         # Screen-off volume trigger coordination & full-screen launch
│   └── WakeOnLan.kt                     # MAC validation/cleaning & UDP Magic Packet sender
└── widget/
    ├── WolMasterWidgetProvider.kt       # Per-PC Home Screen widget provider
    └── WolWidgetConfigActivity.kt       # Per-widget target PC selector
```

---

## License

This project is provided as-is for personal and educational use. Feel free to adapt it to your own home-lab or office Wake-on-LAN setup.
