# Read this first

Patchbay is a local-only home control app (Android + Windows). Nothing in it talks to the internet or to any vendor cloud.
Nothing in it has run on a real device yet. The next hour that matters is yours, with one Windows laptop and the devices you own.

## 1. Install (Windows, no installer, nothing to set up)

- Download `patchbay-windows-portable` from the latest green CI run on `ci/verification-bootstrap` (the link is in `docs/STATUS.md`, "Get the builds").
- Right-click the zip → Properties → **Unblock**, extract it, start `Patchbay\Patchbay.exe`. Its data stays in `PatchbayData` next to it; delete the folder to remove every trace.
- Settings → About shows the version and commit (for example `0.1.312 (a1b2c3d)`). Quote it when you report back.

## 2. The ten steps (45 minutes)

`docs/HARDWARE_TEST.md`, section **First contact**: scan, a Govee light, a Kasa plug, the LG TV, a Chromecast or Google TV, the Bambu printer,
a scene, a restart, then Settings → Diagnostics → Copy diagnostics. Skip what you don't own; don't debug, a "no" is a result. Send back the
diagnostics and one line per step (pass, fail, skipped). The rest of `HARDWARE_TEST.md` is reference for later.

## 3. Decisions only you can make

| | Decision | Where it is explained | Takes |
|---|---|---|---|
| O1 | Personal tool or product? Decide first; the rest follows | `docs/reviews/2026-12-07-review.md` §5.3 | 5 min |
| O2 | Continue, hybrid or Home Assistant, **after** the ten steps (four of F3 to F7 pass: continue; one or none: look at Home Assistant) | `HARDWARE_TEST.md`, end of First contact | after the test |
| O3 | The repository is public and lists the devices in your home. Make it private, or move the device notes out | review §5.3 | 2 min |
| O4 | Accept or reject ADRs 0001 to 0006, confirm or reject 0013 to 0018, and the Cast part of 0019 (accept a renewed Cast key only when the device proves it with its own certificate) | `docs/adr/README.md`, `docs/adr/0019-review-fixes-2026-12.md` | 20 min |
| O5 | No new features until the ten steps are done | review §5.3 | none |
| E4 | One fixed debug key for Android test builds, so an update doesn't wipe your data. It is a signing key stored as a CI secret; off until you add it | `docs/RELEASE.md`, "Optional: one debug key" | 10 min |
| P4 | Merge `ci/verification-bootstrap` into `main`, or make it the default branch, so new sessions and visitors see the current code and rules | review §4.4 | 2 min |

## 4. If you want more

- What works and how it was checked: `docs/STATUS.md`. Why it is built this way: `CLAUDE.md` (the privacy rules) and `docs/adr/` (0001 to 0019).
- If something fails: `docs/TROUBLESHOOTING.md`, then send the step number and what you saw.
- Continuing in a new Claude session: `docs/HANDOFF.md`.

## Decisions taken (2026-11-12)

- Parsers are tested with tens of thousands of random and damaged inputs each (not mutation testing); Jazzer is a possible later addition. `CLAUDE.md` says so.
- The Windows app lock is a PIN; Windows Hello is a possible later addition. `CLAUDE.md` says so.
