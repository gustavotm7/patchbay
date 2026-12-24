# Architecture Decision Records

One file per decision: `NNNN-short-title.md`. Status is one of **Proposed**, **Accepted**, **Superseded by NNNN**.
Any change that weakens a privacy invariant (CLAUDE.md) needs an ADR **and** the owner's explicit approval.

| # | Decision | Status |
|---|---|---|
| [0001](0001-kmp-architecture.md) | Kotlin Multiplatform end-to-end, module layout, manual DI | Proposed |
| [0002](0002-peer-sync-channel.md) | Peer-sync channel: Noise (XXpsk3 pairing, KK sessions) | Proposed |
| [0003](0003-encrypted-database.md) | Encrypted DB: SQLDelight + SQLCipher (Android) / sqlite-jdbc-crypt (desktop) | Proposed |
| [0004](0004-typeface.md) | Typeface: IBM Plex Sans + IBM Plex Mono | Proposed |
| [0005](0005-device-trust-tofu.md) | Device trust: TOFU with SPKI pinning, outside platform trust stores | Proposed |
| [0006](0006-screenshot-testing.md) | Screenshot tests with `ImageComposeScene` instead of Roborazzi | Proposed |

Template:

```markdown
# NNNN — Title
Status: Proposed · Date: YYYY-MM-DD
## Context
## Decision
## Alternatives considered
## Consequences
## Verification / follow-ups
```
| [0007](0007-tuya-local-keys.md) | Tuya-based devices: user-supplied local keys, no Tuya contact (Lepro, Lefant) | Accepted |
| [0008](0008-camera-playback-guarded-sockets.md) | In-app camera playback with NetGuard-backed sockets (Media3 RTSP) | Accepted |
| [0009](0009-visual-direction-v2.md) | Visual direction v2: modern, dark-first, rounded (owner-directed) | Accepted |
| [0010](0010-homekit-thermostat-own-crypto.md) | HomeKit (HAP) thermostats: local pairing, own Curve25519, no new dependency | Accepted |
| [0011](0011-android-background-watching.md) | Android: opt-in background watching and alerts (foreground service, notifications) | Accepted |
| [0012](0012-windows-camera-video-ffmpeg-pipe.md) | Windows camera video: guarded RTSP client + piped ffmpeg decoder | Accepted |
| [0013](0013-encrypted-backup.md) | Encrypted backup: one line of text, a passphrase, AES-GCM | Accepted |
| [0014](0014-device-triggered-automations.md) | Device-triggered automations: events from report changes, no chaining | Accepted |
| [0015](0015-tuya-34-35-version-detection.md) | Tuya local protocols 3.4 and 3.5; the version is found out at pairing | Accepted |
| [0016](0016-camera-video-h265-and-decoder-probing.md) | Camera video: H.265 support and a small decoder probe (found by checking against ffmpeg) | Accepted |
| [0017](0017-automation-conditions.md) | Automation conditions: a daily window (after dark, between times) and home or away | Accepted |
| [0018](0018-review-follow-ups.md) | Follow-ups from the independent review: what was fixed and what is still open | Accepted |
| [0019](0019-review-fixes-2026-12.md) | Fixes from the 2026-12-07 review: cold-cache builds, build identity, ffmpeg beside the app, Cast device authentication, compiled-code check | Accepted (Cast part Proposed) |
| [0020](0020-first-use-on-android.md) | First use on Android: the network permission is asked for when it is needed, pairing over the screen, one shared set of UI pieces | Accepted |
| [0021](0021-lock-choice-and-shortcuts.md) | The owner chooses when the lock asks again; a widget and a Quick Settings tile run up to four chosen shortcuts | Accepted |
| [0022](0022-screenshots-and-tuya-discovery.md) | Screenshots are the owner's choice, never of codes and cameras; Tuya devices are found by their broadcasts | Accepted |
| [0023](0023-coming-and-going.md) | When devices are asked and announced: opening the app, leaving home, sleeping, many at once | Accepted |
| [0024](0024-sensors-and-timers.md) | Room sensors and temperatures as triggers; "turn off in" | Accepted |
