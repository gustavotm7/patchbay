# Handoff — continue Patchbay in a new Claude session

Read this, then `docs/PLAN.md` (what we are doing and why) and `docs/STATUS.md` (what works). History: `docs/archive/HANDOFF-2026-11.md`.

## Current state (2026-12-26)

- **Goal:** a Play Store closed test with real people. `docs/PLAN.md` has the milestones; milestones 1 and 1b to 1g (first five minutes, everyday polish, five rounds of work while the owner was away) are done. **Next is
  milestone 2: the owner's ten steps on a phone** (`docs/HARDWARE_TEST.md`), then fixing what it finds.
- First phone test (2026-12-23): printer, Google speakers and Kasa plugs found; Lepro lights and LG TVs not. Fixes are in (HARDWARE_TEST FD1.x, ADR 0022) but not confirmed. The Lepro lights use the LampUX app, so they should be Tuya; the owner tries one light first (`docs/TUYA_KEYS.md`). One paste now sets up all lights; the owner also has a small QR sign-in helper that is not in the repository (it signs in to Tuya, so adding it needs their approval).
- Branch `ci/verification-bootstrap` holds everything; `main` is the 2026-11-05 baseline and still the default branch (only the owner can change that).
- **Android code compiles only in CI.** Push to a trial branch first (`try/android-start` exists for this), and fast-forward the work branch when all nine jobs are green.
- `tools/android-smoke.sh` starts the debug and the minified release app on an emulator. `tools/android-backup-smoke.sh` saves a backup, reinstalls and restores it. Test changes to it against a stand-in adb (`ADB=...`); its commits list the cases.
- Before pushing, run the compiled-code check as well as `tools/check-policy.sh`: build the jars (`:core:jvmJar :simulators:jvmJar :ui:desktopJar :app-windows:jar`), then
  `python3 -I tools/check-bytecode.py <the jars>`. It sees what the source check cannot, and CI fails on it.
- Known flakes: the SBOM job sometimes fails to download a Gradle plugin (a rerun is green); the desktop start check once took a blank screenshot and now waits up to 40 s.
- Dependency verification needs signatures as well as checksums (`docs/SUPPLY_CHAIN.md`). Never make it lenient; for a new signer run the `verification-bootstrap` workflow.
  "Repository MavenRepo is disabled" with HTTP 429 is Maven Central's rate limit, not verification: wait and rerun.
- Shared UI pieces live in `ui/.../designsystem/Inputs.kt` and `ui/.../screens/Common.kt`: use them instead of a new text field, copy button, header or pairing flow.
  Every message goes through `LocalNotices` (`Notices.kt`): never a text next to a button. `Setup` holds pairing, naming and placing for a screen.
  Screens are tested through `show { }`, which provides the message bar; `DemoLiveHome` is a working pretend home for renders and the demo.
  Adapters wait with `Pace.pause`, never `delay`, between two questions to a device (ADR 0023). A shell tells the home `setConnected` and `setInFront`.
  What the Android shell provides to the shared UI: `LocalBackHandler`, `LocalLanAccess`, `LocalCameraPlayer`, `LocalSecrets`, `LocalBackupFiles`.

- `DressRehearsalTest` is the whole first evening through the real screens; extend it when a flow changes, and look at its pictures (`PATCHBAY_REHEARSAL=<folder>`).
  What a person reads when something fails goes through `forPeople()`; adapters may keep short technical messages for the report.
- Before building or changing a reader for a device, look for recordings of real ones (`docs/protocols/recordings.md`). Two serious bugs hid behind simulators that shared our assumptions.

## Paste this to start a new session

> Continue the Patchbay project in https://github.com/gustavotm7/patchbay. Work on the branch
> `ci/verification-bootstrap` (it's ahead of `main`). First read `CLAUDE.md` (rules and privacy invariants),
> then `docs/HANDOFF.md` and `docs/STATUS.md`. Check that the latest CI run on that branch is green before
> changing anything. Then continue with the next open milestone in `docs/PLAN.md`. Commit small, push often,
> and wait for CI after each push.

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
