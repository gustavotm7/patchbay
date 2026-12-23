# 0021 — The owner chooses when the lock asks, and shortcuts outside the app

Status: Accepted (the owner approved the list of 2026-12-23, the lock choice by name) · Date: 2026-12-23

## Context

The app locked after a minute out of sight, with no way to change it, so turning on a lamp usually meant a fingerprint first. Invariant 6 asks for a
configurable auto-lock, and invariant 8 foresees widgets and tiles. Both make a phone someone else is holding, unlocked, a little more useful to them.

## Decisions

- **Ask again:** after 1 minute (default), 15 minutes, 1 hour, or **only for settings and cameras**. The app is always locked when it starts. With the last
  choice the home opens at once, and Settings (history, backup, diagnostics, network, the lock itself) and camera pages ask, after a minute away.
- An unknown or missing value means 1 minute. The choice sits behind the lock, is kept in the encrypted settings, and does not travel in a backup: it is about
  one device. On Windows a PIN must exist before any of this applies.
- **Shortcuts:** up to four, picked in Settings: a scene, one light or plug, or all off. Never a TV, printer, thermostat or camera on its own. The widget shows
  them; the Quick Settings tile does the first. `runShortcut` refuses any key that isn't in the owner's list.
- They work without the app lock, but only while the phone is unlocked; from the lock screen the tile asks for the phone's own unlock. The screen in Settings
  says so, and that their names can be read on the home screen. Nothing is on the home screen until the owner puts it there.
- Android side: the widget and its receiver are not exported; the tile service is, as it must be, but only the system can bind it. Intents are explicit and
  immutable. No new permission.
- A tap may start the app just for this. It waits up to six seconds for the device to report whether it is on, then switches it the other way, or says it
  didn't answer.
- **The floor plan is gone.** Only the old demo had it. The demo is now the real app on pretend devices; the drawing code is in git history (`ba5dddf^`).

## Consequences

- The strict behaviour is unchanged for anyone who chooses nothing.
- The FLAG_SECURE setting is unchanged: the app stays out of screenshots and recent apps whatever the lock choice is.
