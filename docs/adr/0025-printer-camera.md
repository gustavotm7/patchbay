# 0025 — The printer's camera, with the printer's key

Status: Accepted · Date: 2026-12-24

## Context

An H2D (and other X, P2S and H models) offers its camera as RTSPS on port 322 while "LAN Only Liveview" is on, with the user and access code that Patchbay already has from pairing. Every
integration we looked at switches certificate checks off for it. Invariant 5 forbids that.

## Decision

- The stream is opened only from the address of the paired printer and only if it shows the key pinned at pairing. The host in the printer's own report is ignored; its port and path are used.
- Any other key ends the connection before the access code is sent, and the page says so. It does not mark the printer itself as changed: the camera may turn out to have a key of its own.
- `StreamLease` carries the key. An encrypted lease can't be made without one; the Windows client and the socket factory given to Android's player both refuse to play it in the open.
- It is a camera, so it sits behind the same lock as the others (invariant 6), blocks screenshots while it plays, and is opened only by a tap. No recording.

## What we don't know

We found no source that says whether port 322 shows the same certificate as port 8883. If a real H2D shows another one, watching will be refused with "presented a different key". Then the fix is
a fingerprint shown and pinned for the camera as well, never skipping the check.
