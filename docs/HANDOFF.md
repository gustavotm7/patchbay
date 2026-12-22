# Handoff — continue Patchbay in a new Claude session

Written 2026-11-05 at the end of the first long session; the "Current state" section below was refreshed on 2026-12-08 and the dated sections after it are history. Read this first,
then `docs/STATUS.md`.

## Current state (2026-12-08)

- **Start with `docs/READ_FIRST.md`** (owner) or this file (a new session). Branch `ci/verification-bootstrap` holds everything; `main` is the
  2026-11-05 baseline and is still the default branch (review finding P4: only the owner can merge it or switch the default).
- **CI is green on all 8 jobs** at `b6d41e7` (run 121, 2026-12-21): the 2026-12-07 review (`5c4bf7d`) and its fixes (ADR 0019) are pushed.
  The new checks passed on their first CI run: interop, the packaged `Patchbay.exe` started on Windows (`tools/launch-smoke.sh`), the
  compiled-code check of the Windows app (12,697 classes) and the Android build with signature checks on. The `verification-bootstrap`
  run regenerated the same checksums, keys and keyring as committed (only formatting differs), so the committed metadata covers every task CI runs.
- **The test build is `0.1.121 (b6d41e7)`**; its links are in `docs/STATUS.md` ("Get the builds") and work until 2027-03-21. Give the owner
  only the `patchbay-windows-portable` link.
- **Nothing has run on a real device.** Next is the owner's ten-step first contact (`docs/HARDWARE_TEST.md`, top section), then the
  decision gate it describes. Features stay frozen until then (review O5). Waiting on the owner: O1 to O5, the Cast part of ADR 0019, the
  optional CI debug key (E4, `docs/RELEASE.md`), merging to `main` (P4). All listed in `docs/READ_FIRST.md`.
- **Open engineering items:**
  - Signature-based dependency verification (F-M10) is done (ADR 0019, `docs/SUPPLY_CHAIN.md`). The Android job is the one part whose
    signatures were checked by a script (every signed artifact's key present and trusted) rather than by a real build. If it fails with
    "Dependency verification failed", run the `verification-bootstrap` workflow, review the new `<trusted-key>` lines and commit; never
    make verification lenient (`tools/check-policy.sh` VER002 fails on that anyway). In a sandbox, a cold build can hit Maven Central's
    rate limit (HTTP 429, "Repository MavenRepo is disabled"); that is the network, not verification: wait and run it again.
  - Done 2026-12-22: the Android app is started on an API 37 AOSP emulator in CI (job "Android app starts", `tools/android-smoke.sh`). It
    takes about 2 minutes (the emulator boots in about 30 seconds). To change the script without an emulator, test it against a stand-in
    adb (the `ADB` variable picks the program); the twelve cases it was checked with are listed in its commit messages.
  - Known flakes: the SBOM job has twice failed to download a Gradle plugin (a rerun was green both times), and the desktop start check
    once took a blank screenshot; it now looks for up to 40 seconds and says when the first picture came.
  - The compiled-code check doesn't read the APK (dex). The shared `core` and `ui` code it contains is checked on the JVM and Windows side.
- Every adapter is tested against a simulator written here, and most protocols also against independent reference code, now in CI too
  (`tools/interop/ci.sh`, job "Interop"). Those checks have found real bugs before; keep them passing when a protocol changes.
- Local builds: `gradle -Ppatchbay.jvmOnly=true :core:jvmTest :simulators:jvmTest :hub:build` (about 1.5 minutes, 493 tests).
  The 2026-12-08 sandbox also reached Google Maven, so `:ui:desktopTest` and `:ui:recordScreens` ran locally; without the Android SDK the
  Android app still only builds in CI. A docs-only push does not start the `ci` workflow; touch a comment in `.github/workflows/ci.yml` to force one.

## State at the end of the first session (07:4x UTC, 2026-11-05; history)

- Work branch `ci/verification-bootstrap` holds everything. The last commits are the Android app lock (androidx.biometric added,
  verification metadata bootstrapped) and permission-allowlist updates.
- **CI: all 7 jobs green at `3750824`** (the latest; includes the first Windows test fixes, portable Windows build, Settings screen). Since `898e727` it adds: camera playback (Android), Tuya bulbs, Cast research, and the v2 dark-first redesign with 29 re-recorded goldens. Download links are in `docs/STATUS.md` ("Get the builds"). (`5df65a6` failed once in the SBOM job on a transient plugin-resolution error; a re-run was green.) That run's APK/MSI artifacts are the MVP
  builds to install.
- Next for the MVP: the owner tests on real devices (`docs/HARDWARE_TEST.md`: G1, T1, B1, L1, plus K1 Kasa and E1 eufy), then fix what breaks.
- Waiting on the owner: Lepro LampUX and Lefant vacuum model numbers + approval of ADR 0007 (`docs/protocols/tuya.md`).

## Update 2026-11-08 ("premium, go build all")

Built since the last test build: print-finished alerts (Bambu), the ecobee over HomeKit (own Curve25519/SRP/HKDF in `core/.../adapter/homekit/`, ADR 0010),
thermostat and TV volume in scenes, Android background watching with notifications (ADR 0011, adds POST_NOTIFICATIONS and a foreground service), and Windows
camera video through a guarded RTSP client + a user-supplied ffmpeg (ADR 0012). New hardware checks: E2.x (ecobee), N2.x (Android background), S2.x (scenes), C2.x (camera video).
Unverified assumptions to check first on real hardware: the ecobee `/pair-setup` path and plain PairSetup method, the 1 degree minimum setpoint gap, whether ecobee sensors appear as extra accessories,
and which codec the eufy stream uses (H.264 and H.265 are both played). Not built: ESPHome, the Lefant vacuum's controls, HomeKit event subscriptions (polling every 5 s instead), Android start-at-boot.

## Update 2026-11-17 (max effort, "keep developing, except real devices")

The pre-hardware plan in `docs/PLAN.md` was executed: Wycheproof vectors for the hand-written curves, device-moves and self-healing, HomeKit desk-check, the diagnostics report,
LanHome split into parts, encrypted backup (ADR 0013), and 44 headless UI behaviour tests. A new restore test found a real start-up crash (a saved device that needs pairing); fixed.
**First hardware pass:** run `docs/HARDWARE_TEST.md` and after each device press Settings → Diagnostics → Copy diagnostics and send it with the failing step.
W3.3 interop is done (`docs/protocols/interop.md`, `tools/interop/`). Still open: the owner decisions in PLAN W5 (Home Assistant or continue; keep hand-written crypto or adopt a library).
Known gaps: each scan runs several separate mDNS censuses (harmless, wasteful).

**Later the same day, from the backlog:** device-triggered automations (ADR 0014). Automations → New → When: Device runs a scene when a light or plug turns on or off, a print finishes or fails,
or a TV or streamer starts or stops playing. Events come from comparing consecutive reports (`EventDetector`); the first report after start is never an event; automations never start each other
(30-second window); reports from a device with a changed key start nothing. Hardware checks are `docs/HARDWARE_TEST.md` AU1.x. Not built from the backlog: automation conditions (only after
sunset, only when away), HomeKit event subscriptions, Android widgets and tiles.

## Paste this to start a new session

> Continue the Patchbay project in https://github.com/gustavotm7/patchbay. Work on the branch
> `ci/verification-bootstrap` (it's ahead of `main`). First read `CLAUDE.md` (rules and privacy invariants),
> then `docs/HANDOFF.md` and `docs/STATUS.md`. Check that the latest CI run on that branch is green before
> changing anything. Then continue with "Next steps" in HANDOFF.md, item 1 first. Commit small, push often,
> and wait for CI after each push.

## Where things are

- **Repo:** `gustavotm7/patchbay`
  - Branch `ci/verification-bootstrap`: all work so far, ~50 commits.
  - `main`: Phase 0 baseline only. No PR is open; open one when you want to review or merge.
- **CI** (GitHub Actions `ci`, 7 jobs): every push to the branch ran green up to `560fc88` (Bambu).
  `441b015` (Windows PIN lock) is green too. If a later commit is red, the
  likely cause is the new UI in `ui/.../screens/Lock.kt` or `app-windows/.../Main.kt`; read the job log and
  fix.
- **Installable builds:** Actions → ci → latest green run → Artifacts `patchbay-android` (APK) and
  `patchbay-windows-msi`.

## What works (simulator-tested; not yet tried on real devices)

| Device / feature | Code | Tests |
|---|---|---|
| Govee lights (LAN UDP) | `core/.../adapter/govee/` | codec + contract + LanHome + persistence |
| LG webOS TV (pinned WSS 3001, pairing, volume/mute/inputs/media, power off + Wake-on-LAN on) | `core/.../adapter/webos/` | SSAP codec + 7 contract tests |
| Bambu H2D (pinned MQTT/TLS 8883 + access code; monitor, pause/resume/stop, lights) | `core/.../adapter/bambu/` | codec + 5 contract tests |
| Network census (mDNS + SSDP) and exposure report with router-rule suggestions | `core/.../discovery/`, `core/.../home/ExposureReport.kt` | codec + loopback tests |
| NetGuard (LAN-only sockets), TOFU TLS pinning, redacted session log | `core/.../net/`, `core/.../log/` | unit + loopback TLS tests |
| Encrypted storage (SQLCipher / sqlite-jdbc-crypt; Keystore / DPAPI key) | `core/.../store/`, `app-android/.../AndroidStorage.kt` | desktop tests; Android builds in CI |
| App lock: Windows PIN (PBKDF2 hash in the encrypted DB, auto-lock on unfocus) | `core/.../lock/`, `app-windows/.../DesktopLock.kt`, `ui/.../Lock.kt` | logic tests; UI builds in CI |
| UI: Control Room design system, demo home, live network screen, light / TV / printer panels, pairing panel | `ui/` | CI screenshot job (25 renders) |

## Priority: MVP first (owner's direction, 2026-11-05)

Don't add features yet. The MVP is: **the owner's real Govee lights, LG TV and Bambu H2D work end to end on the
phone and the laptop**, with scan, encrypted storage and app lock. Everything else (Cast, eufy, ESPHome,
ecobee, Phase 2) waits until the MVP is solid on real hardware.

MVP checklist:
- [x] Govee, LG webOS and Bambu adapters plus pairing UI (simulator-tested; CI green at `560fc88`)
- [x] Encrypted storage, census, exposure report
- [x] Windows PIN lock (CI green at `441b015`)
- [x] Android app lock: BiometricPrompt (strong biometric or device PIN), auto-lock after 1 min in background (`AndroidLock.kt`)
- [ ] Owner runs `docs/HARDWARE_TEST.md` G1.x / T1.x / B1.x on real devices; fix what breaks (step 2)
- [x] Bambu manual add ("Add by address"); test it only if SSDP discovery fails on the real H2D (B1.8)
- [ ] Merge `ci/verification-bootstrap` → `main` via a PR once the above are green

Keep it easy to build on: every new system follows `docs/ADDING_AN_ADAPTER.md`, and the UI renders from
capabilities, so most additions need no new screens.

## Next steps (in order)

1. ~~Android app lock~~ done (see the checklist). The original plan, kept for reference:
   1. Add `androidx.biometric:biometric` (stable) to `gradle/libs.versions.toml` and `app-android`.
   2. Make `MainActivity` a `FragmentActivity`.
   3. Implement `LockController` with `BiometricPrompt` (`BIOMETRIC_STRONG or DEVICE_CREDENTIAL`). Keep an
      `AppLock` in `PatchbayApplication`; call `onBackground`/`onForeground` from the activity's `onStop`/`onStart`.
   4. Wrap `PhoneApp` in `LockGate`.

   **New dependency → refresh checksums:** push to the branch; the `verification-bootstrap` workflow prints
   the new metadata (gzip+base64 between `PB-METADATA-BEGIN/END`) in its job log. Decode it, diff it, and
   commit `gradle/verification-metadata.xml`. Also add a `docs/DEPENDENCIES.md` row.
2. **Fix whatever the owner's hardware tests reveal.** Firmware differences are the main risk: webOS power
   and volume shapes, Bambu discovery, Govee model quirks. Ask for the session log
   (`%LOCALAPPDATA%\Patchbay\logs\` on Windows) and add the failing case to the simulator *first*, then fix.
3. ~~Bambu manual add~~ done ("Add by address" on the network screen; HARDWARE_TEST B1.8).
4. ~~Remember the TV's MAC across restarts~~ done: it's learned at pairing and stored encrypted with the client key. TVs paired before this change learn it on the first connection of each session.

**After the MVP:**

5. **eufy RTSP cameras**: status adapter done (HARDWARE_TEST E1.x). Still to do: in-app viewing, which needs a player and ADR 0008 (proposed: guarded sockets) (Media3 on Android; desktop TBD). TP-Link Kasa plugs are done too (K1.x). Tuya: ADR 0007 accepted; the bulb adapter (Lepro, protocol 3.3) is built (HARDWARE_TEST U1.x, key steps in `docs/TUYA_KEYS.md`). The Lefant vacuum needs its model + data-point list; protocol 3.4/3.5 is a follow-up if the bulbs use it.
6. ~~Cast / Google TV~~ adapter built (HARDWARE_TEST C1.x); the Android TV Remote v2 part (remote keys) is still open.
7. ~~Rooms for live devices~~ done (grouped tiles, Room picker; S1.x), scenes done (lights and plugs only). Next: the floor-plan editor, Jazzer fuzzing in CI, then
   Phase 2 (ecobee HAP, scenes, automations, ledger, widgets, tray/command bar, peer sync).

## How to work in the cloud sandbox

- Google Maven and `downloads.gradle.org` were blocked in most sessions (not on 2026-12-08), and there is no Android SDK, so **the Android app only
  compiles in CI**. JVM code builds locally with Gradle 9.8.2 from GitHub's mirror (sha256 `21bd5da2…9607`):

  ```bash
  curl -sSL -o g.zip https://github.com/gradle/gradle-distributions/releases/download/v9.8.2/gradle-9.8.2-bin.zip && sha256sum g.zip
  ```

  ```bash
  unzip -q g.zip && ./gradle-9.8.2/bin/gradle -Ppatchbay.jvmOnly=true :core:jvmTest :simulators:jvmTest :hub:build
  ```

- CI status and logs are readable without a token through the public GitHub API:

  ```bash
  curl -s "https://api.github.com/repos/gustavotm7/patchbay/actions/runs?head_sha=<sha>"
  ```

  For a job's log, use `…/actions/jobs/<id>/logs`.
- Screenshots: the bootstrap workflow also prints all PNGs (a tarball between `PB-SCREENS-BEGIN/END`), so you
  can decode and look at them. The 25 goldens are committed in `docs/design/screens/` (recorded 2026-11-06); CI fails on drift. To re-record after an intentional UI
  change: push to a `ci/verification-bootstrap*` branch, decode the PNGs from the `export-screens` job log, check the sha256 the job prints, review the images, commit them.
  Note `ci` ignores docs-only pushes, so touch a non-doc file (or the workflow) to get CI to check a docs-only change.
- Gotchas we hit:
  - Kotlin KDoc containing `/*` (e.g. `font/*.ttf`) opens a nested comment.
  - `fun test() = runBlocking { … }` is silently skipped by JUnit; write `: Unit =`.
  - Keep JVM-only code out of `commonMain` (it goes in `jvmShared`).
  - Tests opening raw sockets belong in `simulators/` (policy NET001).
  - Load test keystores by file path, not as classpath resources.

## Decisions already made

- `applicationId` is `dev.patchbay`.
- Native Windows title bar.
- Whole-app `FLAG_SECURE` for now.
- The eufy lock stays read-only (no lock/unlock command) until an ADR approves one.

**Deferred by you:** ADRs 0001–0006 approval and the repo licence.

**Still needed from you:** the MY DEVICES details (brief §12), eufy camera and lock models, and results from
`docs/HARDWARE_TEST.md` on your real lights, TV and printer.

## Notes on the two unbuilt Phase 1 adapters (2026-11-08)

- ~~Google TV remote keys~~ built (see STATUS, HARDWARE_TEST A1.x). What it needed, for reference: a generated client certificate (the JDK has no public API for X.509 creation: a small hand-written DER builder or BouncyCastle with a dependency entry), the pairing handshake (code shown on the TV, hash over both public keys), and protobuf messages for key presses. Get the exact `.proto` field numbers from the reference projects before writing code; do not write them from memory.
- **ESPHome native API:** plaintext framing is simple, but most devices use Noise (`Noise_NNpsk0_25519_ChaChaPoly_SHA256`): X25519 and ChaCha20-Poly1305 are in the JDK; check Android's minimum API for both. Entity list and state messages need the reference `api.proto`.
- Both can only be properly verified against real devices; a simulator built from the same reading would share any mistake.
