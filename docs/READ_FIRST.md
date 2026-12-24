# Read this first

Patchbay is a local-only home control app (Android + Windows). Nothing in it talks to the internet or to any vendor cloud.
Your first tests went well, so the goal is now a Play Store beta with real people: `docs/PLAN.md`. The next step is yours, on your phone.

## 1. Install on your phone

- Download `patchbay-android` (link in `docs/STATUS.md`, "Get the builds"), unzip it on the phone and open `app-android-debug.apk`.
- If an older test build is installed: Settings → Backup → **Save to a file**, uninstall, install the new one, then **Restore a backup** on its first screen. (From 0.1.147 on; older builds only have **Copy backup**: keep it in a note and choose **Paste it** when restoring.)
- Settings → About shows the version and commit. Quote it when you report back.

## 2. The ten steps (45 minutes)

`docs/HARDWARE_TEST.md`, section **First contact**. Skip what you don't own; don't debug, a "no" is a result. Then Settings → **Something not working?** →
**Share report**, with one line per step (pass, fail, skipped).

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

- What works and how it was checked: `docs/STATUS.md`. Why it is built this way: `CLAUDE.md` (the privacy rules) and `docs/adr/` (0001 to 0020).
- If something fails: `docs/TROUBLESHOOTING.md`, then send the step number and what you saw.
- Continuing in a new Claude session: `docs/HANDOFF.md`.

## Decisions taken (2026-11-12)

- Parsers are tested with tens of thousands of random and damaged inputs each (not mutation testing); Jazzer is a possible later addition. `CLAUDE.md` says so.
- The Windows app lock is a PIN; Windows Hello is a possible later addition. `CLAUDE.md` says so.
