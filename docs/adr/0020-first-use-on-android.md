# 0020 — First use on Android, and one set of shared UI pieces

Status: Accepted (owner's request of 2026-12-23: focus on usability, remove redundancy) · Date: 2026-12-23

## Context

The app is going to people other than its owner (`docs/PLAN.md`). On Android 17 it can't reach the LAN without a runtime permission, which it demanded at
launch without a reason. A refusal, or being off Wi-Fi, looked the same as having no devices. The shared UI also had no idea of Android's Back.

## Decisions

- **Ask when it makes sense.** The permission is requested when the person taps "Find my devices" (or "Allow" on the notice shown if it is missing later).
  If Android no longer shows its dialog, the button opens the app's system settings page. No new permission is used.
- **Say why nothing is reachable.** The Android shell reports one of: ready, permission missing, not on Wi-Fi or Ethernet. It looks at the kind of network only,
  never its name. The notice informs; it never blocks a search, since it could be wrong about an unusual network.
- **Shell-provided behaviour through composition locals** (`LocalBackHandler`, `LocalLanAccess`), as the camera player already was. The shared UI stays free of
  Android types, needs no new dependency, and is tested on the desktop with stand-ins.
- **Pairing is a sheet over the screen that started it.** The fingerprint is still shown before anything is trusted (invariant 5); the wording is plainer.
- **One name rule** (`Names` in core): letters, digits, spaces and `- ' & .`, starting with a letter or digit so that an exported name is never a spreadsheet formula.
- **The separate "Copy log" button is gone.** The diagnostics report carries the same redacted log's tail, and one report is easier to ask a tester for.
  Sharing it goes through Android's share sheet and only when tapped (invariant 7).

## Consequences

- An existing user on Android 17 who never allowed the permission now sees why, and how to fix it.
- The emulator check fails if the permission is asked for before anything is tapped, or not asked for after.
