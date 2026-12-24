# 0022 — Screenshots as the owner's choice, and hearing Tuya devices announce themselves

Status: Accepted (screenshots: approved by the owner by name, 2026-12-23; listening: follows ADR 0007 and invariant 1) · Date: 2026-12-23

## Context

The first phone test ran into both. The owner couldn't show what was on screen, because the whole app blocked screenshots. And the owner's Lepro lights were not found:
Tuya devices were only ever added by typing an address and a device id, although they broadcast both every few seconds.

## Decisions

**Screenshots.** Settings → Screenshots → "Allow screenshots", off by default, Android only, kept in the encrypted settings and not in backups. `FLAG_SECURE` is set before the
first frame and stays whenever the switch is off **or** something secret is on screen: a pairing sheet, any masked field (codes, keys, the backup passphrase), a camera page.
Masked fields mark themselves, so a new one cannot be forgotten. The recents thumbnail stays blank on Android 13 and later whatever the choice; on older versions it follows the switch.
Invariant 6 asks for this on secret screens, which is unchanged.

**Hearing Tuya devices.** During a search only, Patchbay listens for eight seconds on UDP 6666, 6667 and 7000 and asks three times on port 7000 (some protocol 3.5 devices only
answer). The announcements are sealed with a key every Tuya app has, so they prove nothing: the sender's address is used, never the one written inside, and the local key is still
needed. Nothing goes to Tuya. This replaces ADR 0007's "only appears once the user adds a device".

**What a found device is.** Announcements don't say. Pairing reads it first and treats it as a light only if its data points clearly are one (`TuyaProfiles.recognise`). A plug's switch and
a vacuum's start button share a number with an old bulb's power, so anything unclear stays read-only.

**Newer Lepro lights** (the "Lepro" app rather than LampUX) are run through Lepro's own cloud; the one community integration signs in there. They stay out under invariant 3.

## Consequences

- With the switch on, an app that records the screen can see rooms, devices and addresses. The switch says so.
- A search takes about eight seconds instead of five.
- On Windows the firewall must allow the three ports for lights to be found; adding by address still works without.
- Not yet checked on real Lepro lights.

## Added 2026-12-24: keys for all lights at once

Typing sixteen characters per light was too much work. A list the owner copies (`id`, `key` or `local_key`, `name`) now pairs every waiting Tuya device in one go, four at a time.
The text is untrusted: size and count are bounded, everything else in it is ignored, and errors never repeat it. The clipboard is read only when **Paste keys** is pressed and cleared once every
key has been used. Getting the list still happens outside Patchbay (ADR 0007): the app has no sign-in and names no Tuya host.
