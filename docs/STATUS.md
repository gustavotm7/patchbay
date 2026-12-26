# Status — where things stand

> Continuing in a new session? Start with `docs/HANDOFF.md`: it has a copy-paste prompt and the next steps.

Last updated: 2026-12-24. Work branch: **`ci/verification-bootstrap`** (ahead of `main`).
`main` holds the Phase 0 baseline. No pull request is open (the author's GitHub token can't create one): open one from the compare page when you want a reviewed baseline.

## Now (2026-12-23): towards a Play Store beta

The owner reports that everything tried so far worked. `docs/PLAN.md` is the plan from here: seven milestones to a closed test with real people.
Milestones 1 and 1b, the first five minutes on Android and everyday polish, are done (ADRs 0020 and 0021; the plan lists what changed). The owner's phone test has begun (2026-12-23): the printer, Google speakers and Kasa plugs were found, the rest not. Searches now ask three times and Govee lights and LG TVs can be added by address (HARDWARE_TEST FD1.x). Tuya lights are now found by their broadcasts, LG TVs also by the casting search, and screenshots can be allowed in Settings (ADR 0022). While the owner is away (2026-12-24, milestone 1c in the plan, ADR 0023): the app catches up at once when opened, stays quiet away from home, controls a room's lights as one and places many devices in rooms together. The owner's lights are Lepro, set up in LampUX, so they should be Tuya (not confirmed); the TVs are LG. Next: whether the others now appear, and the rest of the ten steps.
Rows below that say "not yet tried" are from before that report and will be updated from its results.

## Latest review (2026-12-07)

`docs/reviews/2026-12-07-review.md` looks at the project as engineering, as a project and as an investment. In short: the core is strong, but no device had been tried after 32 days.
Its plan is a 45-minute "first contact" pass (10 steps, Windows portable), and a continue, hybrid or park decision from the result. The build below is the one to use for it.
Start with `docs/READ_FIRST.md`: what to install, the ten steps (`docs/HARDWARE_TEST.md`, "First contact") and the decisions only the owner can make.

### Fixed since (2026-12-08; ADR 0019)

Pushed on 2026-12-21 (GitHub refused the push until then). CI run 121 (`50884431925`, on `b6d41e7`) is green on all 8 jobs, the new ones included. On 2026-12-22 a ninth job was added that starts the Android app on an emulator (E3, below).

| Finding | What changed | Checked how |
|---|---|---|
| E1 cold build | JVM-only builds no longer list Google Maven; the parent POMs a cold build needs are in the verification metadata (SHA-1 cross-checked); CI's JVM job runs with no cache | Clean-cache builds here: the JVM-only build, and dependency resolution for the full one |
| E2 build identity | Version `0.1.<run>` and the short commit in About, the diagnostics header and the first log line; Android `versionCode` is the run number | `BuildInfoTest`, a CI-style local build |
| E3 does it start? | The Windows job starts the packaged `Patchbay.exe` in portable mode and waits for the `ready` line (`tools/launch-smoke.sh`) | Passes in CI on Windows: `0.1.121 (b6d41e7)`, Windows DPAPI key, ready with 9 adapters, still running after 15 s, no errors |
| E3 on Android | The job "Android app starts" installs the debug APK on an API 37 emulator with an AOSP image (no Google services, like a phone without Play), starts it from its launcher activity and checks it with `tools/android-smoke.sh`: ready, Android Keystore protecting the key, the session log named as agreed with no errors, Android asking for the local network permission (declined), no crash, same process in front after 15 s | Green in CI at `113411f` (run 124); the script also against a stand-in adb in twelve planted cases |
| E4 Android updates | An optional fixed debug key for CI builds, off until you add two secrets (`docs/RELEASE.md`) | Gradle configuration only; no Android SDK here |
| E5, E8 untrue text | Network screen and docs corrected | Golden re-recorded |
| E6 demo honesty | Since 2026-12-23 the demo is the real app on pretend devices (ADR 0021) | Behaviour tests |
| F-H1 Cast key renewal | Device authentication at pairing pins the device certificate; a renewed TLS key is accepted only when the device signs it with that certificate (**Proposed**, needs your OK) | 16 new tests, including an impostor and a bad signature |
| F-H2 compiled code | `tools/check-bytecode.py` reads every class that ships (hub, whole Windows app folder) for sockets, DNS, programs, code loading, TLS overrides and links | Self-test (planted classes); 4 611 and 12 697 classes here |
| F-M7 interop in CI | A CI job runs the independent clients (HAP-python, tinytuya, python-kasa, pychromecast, androidtvremote2, paho-mqtt, govee-local-api, bscpylgtv, ffmpeg), hash-locked | All pass here |
| F-M8 ffmpeg | Taken only from beside Patchbay, never `PATH`; its SHA-256 in diagnostics | Tests |
| P1 first contact | Ten steps at the top of `docs/HARDWARE_TEST.md` | Each step checked against the app's labels |
| P5 expiry | Build artefacts kept 90 days | From the next CI run |
| F-M10 signed dependencies | Signatures checked as well as checksums, keys only from a committed keyring, key servers off; policy rules VER001 and VER002 | Planted failures (wrong checksum, untrusted key, missing key) all fail; cold-cache builds here |

Still open: the owner decisions in `docs/READ_FIRST.md`, and reading the APK in the compiled-code check.

## Independent review (2026-11-18)

An independent review of the whole project is in `docs/reviews/2026-11-18-opus-review.md` (ratings, ranked findings, the ten things most likely to break on real hardware). Decisions and
what was fixed since: `docs/adr/0018-review-follow-ups.md`. Everything it left open (Cast key renewal, the compiled-code check, the CI interop job, signed dependency verification) was done on
2026-12-08 (above). Its advice is to freeze features until the hardware pass is done.

## Works today

| Area | State | Verified how |
|---|---|---|
| CI | **9 jobs:** policy (with the compiled-code self-test), JVM tests (cold cache, compiled-code check), screenshots (including the UI behaviour tests), Android APK (R8 + lint + permission allowlist), Android app started on an emulator (debug and minified release, and a backup saved, restored after a reinstall), Windows MSI and portable zip (compiled-code check, the app started), desktop start-up, interop, SBOM. All 9 green at `64efc95` (run 153) | GitHub Actions on `ci/verification-bootstrap` |
| Dependency verification | Strict checksums for every artifact, plus publisher signatures against a committed keyring (ADR 0019); covers Android/Compose/AGP 9.4.1 | Every build |
| Demo home | The real screens on pretend devices that answer to every control; nothing touches the network | Behaviour tests and renders (`docs/design/screens/`) |
| **NetGuard** | LAN-only TCP/UDP/multicast; no DNS, no proxies; non-LAN inbound dropped | 18 unit tests (policy + sockets) |
| **Session log** | `patchbay_<platform>_<YYYYMMDD-HHMMSS>.log`, redacted, size-rotated, retention | 8 tests |
| **Govee LAN** | Discover, power, brightness, colour temperature, RGB; strict parser; anti-spoofing; pacing and back-off | 10 codec tests + 8 contract tests vs simulator + 2 LanHome tests |
| **Live control in the apps** | Phone: "This network" tab. Desktop: Inventory section. Scan → list → light panel (2D brightness × K pad, hue strip) | Compiles in CI. **Not yet tried on your real lights** |
| Bootstrap | paths → wrapped key → encrypted DB → NetGuard → logger → adapters | `BootstrapTest` |
| **Encrypted storage** | SQLDelight; desktop: sqlite-jdbc-crypt (SQLCipher 4) + DPAPI; Android: SQLCipher + Keystore (StrongBox if present). Discovered devices persist and are polled at startup without a scan. If storage can't open, the session runs in memory: never plaintext, never a crash | Desktop: storage, persistence and fallback tests. Android: CI build only |
| **Network census** | mDNS/DNS-SD (legacy-unicast queries, no port 5353 binding) + SSDP M-SEARCH on every scan; "Everything else that answered" list with local-control hints | Strict DNS/SSDP codecs (30 000 random and damaged inputs) + loopback census test |
| **Exposure report** | Local / cloud-only / unidentified counts; "Copy report" exports Markdown with suggested OpenWrt firewall rules (text only, never applied) | `ExposureReportTest` |
| **Device TLS pinning** | TOFU with SPKI SHA-256 pins (ADR 0005), ready for webOS/Cast/Bambu adapters | Loopback TLS tests: first use, match, changed key → TrustChanged |
| **LG webOS TV** | Pinned WSS on 3001 only; pairing = fingerprint in Patchbay + accept on the TV; volume, mute, inputs, media keys, arrows, OK, Back and Home, the TV's apps, what is in front, power off, power on (Wake-on-LAN) | 7 SSAP codec tests + 6 contract tests vs a simulated TV (incl. impostor → TrustChanged). CI green at `a6c3f3c`. **Not yet tried on your TV** (HARDWARE_TEST T1.x) |
| **Bambu H2D** | Pinned MQTT/TLS 8883 + access code; dual-nozzle/bed/chamber temps, job progress, AMS swatches, HMS; its camera over RTSPS with the printer's pinned key (ADR 0025); pause/resume/stop + chamber lights only | 9 codec tests + 5 contract tests vs a simulated H2D (incl. wrong code, impostor). **Not yet tried on your printer** (HARDWARE_TEST B1.x) |
| **App lock** | Windows: PIN (PBKDF2 in encrypted DB), locks at start and after unfocus. Android: BiometricPrompt (biometric or device PIN), auto-lock after 1 min in background | AppLock/PinHash tests |
| **TP-Link Kasa** | Legacy local protocol (TCP/UDP 9999): discover, power on/off, state; strips with one tile for each outlet, dimmers as lights, power in watts for plugs that measure it. KLAP-only firmware isn't found | 10 codec tests (incl. 25 000 random and damaged inputs) + 7 contract tests vs a simulated plug. **Not yet tried on your plugs** (HARDWARE_TEST K1.x) |
| **eufy cameras (RTSP)** | Add by address, RTSP login pairing, Digest/Basic status check; video in the app (Android through Media3, Windows through a local ffmpeg: see the two camera rows below) | 8 codec tests + RFC 2617 digest vector + 12 contract tests vs a simulated camera. **Not yet tried on your cameras** (HARDWARE_TEST E1.x) |
| **Camera playback (Android)** | Watch button plays the RTSP stream in the camera panel through Media3, TCP only, over a NetGuard-backed SocketFactory (ADR 0008). Windows: see "Camera video on Windows" | 3 `GuardedSocketFactory` tests (public IPs, hostnames, unresolved addresses refused; LAN counted) + 3 stream-lease tests. APK builds in CI, no new permissions. **Not yet tried on a real camera** (E1.7) |
| **Sensors, timers, real recordings** | ecobee room sensors: presence and temperature, on the thermostat's page and as triggers; "turn off in" for a light, plug, TV or room; the readers for ecobee, Bambu and Kasa checked against recordings of real devices | `SensorsAndTimersTest` (3), `HapCodecTest`, `BambuReportTest`, `RecordingsTest` (with a folder of recordings), the second half of `ChaosTest`. **Not yet tried on your devices** (HARDWARE_TEST FD1.13 to FD1.16) |
| **Coming and going, rooms** | Opening the app asks everything again at once; off Wi-Fi nothing is asked or announced; slower polling in the background; devices that drop together are one message; a room's lights as one (page, scene, widget); rooms suggested from names | `ComingAndGoingTest` (6), `RoomLightsTest` (3), `ChaosTest`, `RoomGuessTest`, UI behaviour tests. **Not yet tried on real devices** (HARDWARE_TEST FD1.9 to FD1.12) |
| **Tuya lights (Lepro LampUX and others)** | Local protocols 3.3, 3.4 and 3.5 (pairing tries each and remembers the one that answers; ADR 0015), found by their broadcasts or added by address (ADR 0022), user-supplied local key (never sent anywhere), allowlisted data points: power, brightness, colour temperature, colour. The vacuum's controls are not built | 12 codec tests (independent frame vector, 25 000 random and damaged inputs) + 7 3.4/3.5 codec tests against vectors from the tinytuya library, each damaged byte rejected, 25 000 random and damaged inputs + 13 contract tests vs a simulated bulb (3.3) + 9 for 3.4 and 3.5 + 6 for the reply habits tinytuya documents (an empty ack before data, "device22" devices read by data point number); tinytuya 3.4 and 3.5 clients pass against our simulators (`docs/protocols/interop.md`). **Not yet tried on your bulbs** (HARDWARE_TEST U1.x) |
| **Visual redesign (v2)** | Dark-first modern look: rounded cards, pill controls, inverse emphasis, tile home (tap toggles lights and plugs), phone bottom tabs (Devices, Network, Demo), restyled desktop rail, edge-to-edge insets on Android. ADR 0009 | 29 screenshot goldens (light, dark, night; phone and desktop; live tiles) compared in CI; contrast tests on every palette. **Not yet seen on a real phone** |
| **Settings and navigation** | Desktop sections: Devices, Network, Demo home, Settings. Phone tabs: Devices, Network, Demo, Settings. Settings: appearance (System, Dark, Light, Night, saved), lock now, where data lives (portable or installed), about | Screenshot goldens (32). **Portable Windows zip** keeps data beside the exe |
| **Rooms and scenes** | Tiles group by room (a room exists while it has devices); a Room picker on each device page; scenes saved from the current state of lights and plugs, run in one tap. Scenes can never hold a TV, printer, camera or lock command | 3 simulator tests incl. restart persistence; goldens. **Not yet tried on your devices** (HARDWARE_TEST S1.x) |
| **Cast / Google TV** | Cast v2 over pinned TLS 8009; found via the mDNS census; volume, mute, play, pause, stop, current app and now-playing. No casting and no app launching (the Google TV remote keys are the separate row below) | 8 codec tests (hand-built protobuf vector, 25 000 random and damaged inputs) + 9 contract tests vs a simulated Chromecast (pinning, impostor, bad frames, back-off). **Not yet tried on a real device** (HARDWARE_TEST C1.x) |
| **Attention, removal, activity** | Changed security keys now reach the UI as a loud alert and stop all contact (they were silently shown as "No reply" before). Needs-attention card, Offline notice instead of dead controls, Remove device, All off, Activity history (bounded, encrypted, Copy as CSV) | Simulator tests: impostor key through LanHome, remove and re-pair, restart persistence, CSV escaping. **Not yet tried on your devices** (HARDWARE_TEST N1.x) |
| **Tray mode and automations** | Windows: keep running in the tray when the window is closed (locks when hidden; menu: Open, All off, Lock now, Quit). Automations run a scene at a time on chosen days while Patchbay is open or in the tray; no catch-up for missed times | Clock-driven simulator tests (exact minute, once only, weekdays, disabled, deleted scene, restart). **Not yet tried on Windows** (HARDWARE_TEST R1.x). Android doesn't run in the background yet |
| **Adaptive lighting and away mode** | Adaptive: white colour follows a day curve for lights you choose; stops when you change a light, resumes after off and on. Away: all off, optional evening presence imitation (18:00 to 23:00, off at 23:00). Both run only while Patchbay is open or in the tray | Curve tests; clock-driven simulator tests (override, off-and-on, colour mode untouched, imitation schedule). **Not yet tried on real lights** (HARDWARE_TEST D1.x) |
| **Names, favourites, sun automations, notifications** | Rename a device; Favourites row; automations at sunrise or sunset ± up to 3 h from a home location you type (NOAA maths, checked against published times); Windows tray notifications for a changed key or a device going offline (once per device per hour) | Simulator tests incl. exact sunset minute; sun-time reference tests. **Not yet tried on real devices** (HARDWARE_TEST F1.x) |
| **Google TV remote** | Android TV Remote v2: pairing with the 6-character code (client certificate generated and stored encrypted, TV key pinned on first use), then remote keys: d-pad, OK, back, home, play/pause, volume, mute, power. Message formats taken from the reference projects (MIT and Apache-2.0). Shows as a separate tile from Cast | 9 codec tests (hand-built messages, key-code table, 25 000 random and damaged inputs) + certificate tests (platform parses and verifies it) + 9 contract tests vs a simulated TV with independent protobuf and hash code. **Not yet tried on a real TV** (HARDWARE_TEST A1.x) |
| Add by address | Network screen panel: Bambu printer (IP + serial), RTSP camera (IP + name) | Bambu contract tests; UI compiles in CI |
| Pairing UI | Inline panel: fingerprint → Trust/Cancel, on-device prompt, masked code entry; "Pair" on devices that need it | Compiles in CI |
| Adapter registry | Adding a system = factory + adapter + simulator + contract tests (`docs/ADDING_AN_ADAPTER.md`) | Used by Bootstrap |
| **ecobee over HomeKit** | HAP over IP: pair with the setup code (SRP-6a), fingerprint shown (TOFU), pair-verify each session, encrypted frames. Temperature, humidity, mode, setpoints, occupancy sensors; thermostat scenes. Own X25519/Ed25519 (no new dependency, ADR 0010). Removing it also unpairs it from the thermostat | RFC 7748/8032/7539 vectors, aiohomekit HKDF/TLV vectors, JDK cross-checks, 10 contract tests vs a simulator whose crypto is the JDK's. **Not yet tried on your ecobee** (HARDWARE_TEST E2.x); `/pair-setup` path and method value unconfirmed against a real one |
| **Print finished alerts** | "Printer: finished/failed after 2 h 14 min" in Activity plus a notification | `PrintAlertTest` vs the simulated H2D |
| **Scenes: thermostat and TV volume** | A scene can restore thermostat mode and setpoints, and TV/speaker volume and mute (never power, input or playback) | `ThermostatSceneTest`, `TvSceneTest` |
| **Android background watching** | Opt-in foreground service keeps polling and automations running with the screen off; alerts as notifications (lock-screen text generic); new permissions POST_NOTIFICATIONS, FOREGROUND_SERVICE(+SPECIAL_USE) (ADR 0011) | Builds in CI, permission allowlist updated. **Not yet tried on a phone** (HARDWARE_TEST N2.x) |
| **Camera video on Windows** | Guarded RTSP client (Digest/Basic, interleaved RTP, H.264 and H.265 depacketizers) feeds a local ffmpeg you place next to Patchbay.exe (ADR 0012, 0016). Decoder started for the codec the camera sends; first picture about a second after the stream starts | RTP/SDP/MJPEG tests (25 000 random and damaged inputs, both codecs), real RTP from ffmpeg's packetizer pinned as vectors (`RealPacketizerTest`), 9 stream tests vs the simulated camera, pipeline and decoder-command tests; end to end with the real ffmpeg against ffmpeg-packetized streams (`docs/protocols/interop.md`). **Not yet tried on a real camera** (HARDWARE_TEST C2.x) |

| **Diagnostics report** | Settings → Diagnostics: copy (or read first) a redacted report: systems and devices as kinds and masked ids, the shape of what each device reports, counters, the last problems, redacted log tail. No names, secrets, readings or full addresses | `DiagnosticsSecretsTest` (every adapter paired with a known secret; no spelling of it appears), `LanHomeDiagnosticsTest`, `DiagnosticsReportTest` |
| **Self-healing and moved devices** | A device that gets a new IP is re-registered with its pairing intact after one rescan; offline for 90 s triggers a quiet, rate-limited search. Cast and Google TV devices are identified by what they announce, not by IP | `DeviceMovesTest`, `SelfHealTest` |
| **Encrypted backup** | Settings → Backup, saved to a file or copied; restored there or from the very first screen, after which Patchbay starts itself again on Android. A passphrase-encrypted one-line backup of devices, pairings, rooms, scenes, automations, settings (ADR 0013); restore replaces what it covers, after a restart | `BackupTest` (15), `BackupRoundTripTest`; panel verified in CI only |
| **Device-triggered automations** | Automations → New → When: Device. A light or plug turning on or off, a print finishing or failing, a TV or streamer starting or stopping playback runs a scene. Events come from comparing consecutive reports; the first report after start is never an event; automations never start each other (30-second window); a forgotten device leaves the automation marked and idle (ADR 0014) | `EventDetectorTest` (8), `DeviceWatcherEventsTest` (1; changed-key guard), `DeviceAutomationTest` (3; chain rule mutation-checked), `AutomationsBehaviourTest` (4, green in CI). **Not yet tried on real devices** (HARDWARE_TEST AU1.x) |
| **Automation conditions** | An automation can be limited to a window (after dark, daytime, or between two times with clock or sunrise or sunset ends) and to home or away (the Away switch); checked when it would run, for clock and device automations; Activity says why it did not run (ADR 0017) | `ConditionsTest` (14), `AutomationConditionTest` (4, both paths mutation-checked), 5 form tests (green in CI). **Not yet tried on real devices** (HARDWARE_TEST AU1.10 to AU1.13) |
| **UI behaviour tests** | 53 headless tests drive the real screens (command bar, tiles, pairing, lock, navigation, the automation form) | CI; mutation-checked once |
| **Dress rehearsal** | The first evening in a home like the owner's, through the real phone screens and engine: 14 devices found, paired in a row, named, placed, used, back after a restart; and one with every mistake | `DressRehearsalTest` (2), over loopback in CI; run 12 times in a row without a failure |
| **Start-up fix (2026-11-17)** | Restoring a saved device that needs pairing used to make the app fail while starting (paired devices since the IP-move fix; never-paired ones before that). Fixed and covered | `RestoreAfterRestartTest` |

## Get the builds

Latest build: version **0.1.153 (64efc95)**, CI run `51662373404` (all 9 jobs green; the links below are all from it). Settings → About shows that label. You need to be signed in to GitHub. The links work until **2027-03-24**.

- Android (install `app-android-debug.apk` from inside; the unsigned release one is for the store): https://github.com/gustavotm7/patchbay/actions/runs/51662373404/artifacts/17799940439
- Windows portable (no install): https://github.com/gustavotm7/patchbay/actions/runs/51662373404/artifacts/17800305460
- Windows MSI (optional installer): https://github.com/gustavotm7/patchbay/actions/runs/51662373404/artifacts/17799279324

Android test builds are each signed with a throwaway key, so a new one can't update an old one: make a backup in Settings, uninstall, install, restore (or add the fixed debug key, `docs/RELEASE.md`).

Then run the ten steps in `docs/HARDWARE_TEST.md`, "First contact"; the per-device sections after it are for later. Older notes, ideas and the Phase 0 report are in `docs/archive/`.

## Waiting on you: Lefant vacuum

ADR 0007 is accepted and the Tuya **bulb** adapter exists (Lepro). The **vacuum** has a read-only mode that lists every data point it reports (protocols 3.3, 3.4 and 3.5, and the
"device22" way of being read are handled). Its start/pause/dock commands need its model number and the data-point list from that mode, because a wrong write moves a motor; see
`docs/protocols/tuya.md` and `docs/TUYA_KEYS.md`.

## Not built yet (accurate as of 2026-11-17)

- **Peer sync** between the Android and Windows apps (in the brief; nothing in the code). Each device keeps its own data.
- **`hub/`** is a 12-line stub: no headless daemon yet.
- **ESPHome** (Noise NNpsk0), the **Lefant vacuum controls** (only a read-only "learn" mode exists, `docs/TUYA_KEYS.md`).
- **Windows Hello** (the Windows lock is a PIN by decision) and **Jazzer** coverage-guided fuzzing (parsers are tested with seeded random and damaged inputs; both are "possible later" in `CLAUDE.md`).
- **HomeKit event subscriptions** (the thermostat is polled every 5 s), **Android start at boot**.
- **A floor-plan editor for live devices** (rooms for live devices exist; the plan is only for the demo home), OUI vendor lookup, an opt-in port probe.
- **Everything on real hardware.** The first real-device pass has not happened: see `docs/HARDWARE_TEST.md`.

## Adding systems (eufy and later ones)

- `docs/ADDING_AN_ADAPTER.md` is the step-by-step path every new system follows.
- `docs/protocols/eufy.md`:
  - **eufy cameras:** local via RTSP once you enable it per camera (the adapter and video playback exist; see `docs/protocols/eufy.md`).
  - **HomeBase P2P:** needs a cloud login, so not in v1.
  - **eufy lock:** cloud-only unless your model has Matter, and **read-only** until an ADR approves
    lock/unlock.
- The model already has `Capability.CameraStream` and a read-only `Capability.LockStatus`. The demo home
  shows a eufy camera and lock.

## Decisions still waiting on you (from `docs/archive/PHASE0_REPORT.md` §5)

Decided 2026-11-05:
- `applicationId` stays `dev.patchbay`.
- Windows uses the **native title bar**.
- `FLAG_SECURE` applies to the whole app unless the owner allows screenshots; codes and cameras are always covered (ADR 0022).

Deferred by you, to review later: ADRs 0001–0006 (still "Proposed") and the repo licence. The review's decision list (O1 to O5, E4, P4, the Cast part of ADR 0019) is in `docs/READ_FIRST.md`.

Still open: the MY DEVICES block (brief §12), the eufy camera and lock models, and whether you're OK
enabling RTSP.

## Notes for the next session

- Some sandboxes can't reach Google Maven or `downloads.gradle.org` (the 2026-12-08 one reached Google Maven but had no Android SDK).
  JVM-only work builds locally with Gradle 9.8.2, downloaded from `github.com/gradle/gradle-distributions` and checked against the official
  sha256, and never contacts Google Maven:

  ```bash
  gradle -Ppatchbay.jvmOnly=true :core:jvmTest :simulators:jvmTest
  ```

  Everything else is verified by CI.
- Pushing to a `ci/verification-bootstrap*` branch makes the bootstrap workflow:
  - print fresh verification metadata, gzip+base64 between `PB-METADATA-BEGIN/END`;
  - print the rendered screenshots, a tarball between `PB-SCREENS-BEGIN/END`.

  Both can be read from public job logs without a token.
- Gotcha: a test written as `fun x() = runBlocking { … assertIs(…) }` returns a value, and JUnit
  **silently skips it**. Always write `fun x(): Unit = runBlocking { … }`.
