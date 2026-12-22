# 0019 — Fixes from the 2026-12-07 review: build trust, Cast device authentication, compiled-code check, signed dependencies

Status: Accepted, except the Cast trust change, which is **Proposed** until the owner approves it (it changes when a new device key is accepted; invariant 5) · Date: 2026-12-08

## Context

`docs/reviews/2026-12-07-review.md` found that the documented build failed from an empty cache (E1), builds carried no identity (E2), the Network
screen and the docs said things that were no longer true (E5, E8), and five items from the 2026-11-18 review were still open: Cast leaf pinning
(F-H1), a compiled-code network check (F-H2), ffmpeg taken from `PATH` (F-M8), signature-based dependency verification (F-M10) and a CI interop
job (F-M7). This ADR records what was decided for each. Finding numbers are the reviews'.

## Decisions

### Builds verify from an empty cache, anywhere (E1)

- A JVM-only build (`-Ppatchbay.jvmOnly=true`) no longer lists Google's Maven repository at all. When Google Maven is blocked (some networks and
  sandboxes do), Gradle used to fall back to a different path through Maven Central and needed parent POMs and BOMs nobody had listed.
- The parent POMs and BOMs that a cold build needs were added to `gradle/verification-metadata.xml` (12 for the JVM-only path, 4 for the full build
  on such networks). Each file's SHA-1 was cross-checked against the `.sha1` file Maven Central publishes; their entries say so in `origin`.
  `--write-verification-metadata` does not add parent metadata that is already cached, which is how these were missed.
- CI's JVM job runs with the Gradle cache disabled, so every run proves the cold path.
- Build artefacts are kept 90 days, not 30, so a test build doesn't expire in the middle of a hardware pass (P5).

### Every build says which build it is (E2)

- The root build sets the version to `0.1.<CI run number>` and records the short commit; a local build is `0.1.0-dev (local)`. `core` generates
  `BuildInfo` (version, commit, label) from them, refusing anything but plain version characters, since they end up inside a Kotlin string.
- About, the diagnostics header and the first log line show `BuildInfo.LABEL` (for example "0.1.312 (a1b2c3d)"). It survives log redaction (tested).
- The Android `versionCode` is the run number, so every CI build can update the previous one. The MSI version is `0.1.<run>` (MSI needs three numbers).

### ffmpeg only from beside Patchbay, and diagnostics say which one (F-M8)

- The decoder is looked for in Patchbay's own folder and its `ffmpeg` subfolder only, never on `PATH`. A program on `PATH` may be anything; one
  the owner put beside Patchbay is a decision they made.
- Diagnostics show its SHA-256 (in groups of 8 so redaction keeps it), so the owner can compare it with the one the download page publishes.
  `docs/RELEASE.md` gives a firewall rule that blocks ffmpeg from the network. ADR 0012's wording about `PATH` refers here.

### Cast: a renewed TLS key is checked, not alarmed on (F-H1) — Proposed

- Cast receivers present a short-lived TLS certificate; the device-authentication exchange exists so a sender can tie it to the device's
  long-lived device certificate. With only the TLS key pinned, a renewal would look exactly like an impostor.
- At pairing Patchbay also asks the device to authenticate (a nonce, then a signature over the nonce and the TLS certificate it presented) and
  pins the device certificate's key next to the TLS key. When a later TLS key differs, the new key is accepted only if, on that connection,
  the device signs it with the pinned device certificate. Anything else, a missing answer included, is the same loud, sticky TrustChanged
  as before. Devices that don't authenticate at pairing keep the old behaviour. Details: `docs/protocols/cast.md`.
- Google's certificate chain is still not checked: the pins are the trust anchor.
- **Why Proposed:** it changes when Patchbay accepts a key it hasn't seen. It is not a weakening: an impostor would need the device
  certificate's private key, which stays inside the device. The owner approves or rejects it. Hardware check C1.9 shows whether real devices
  renew their key, and C1.10 that a different device is still refused. Rejecting it means removing `renewedKey()` from `CastAdapter`; pairing
  data stays compatible either way.

### A check of the compiled code, not only the sources (F-H2)

- `tools/check-bytecode.py` reads the constant pool of every class in what ships: the hub's distribution in the JVM job, and the whole Windows
  app folder in the Windows job (every jar, the bundled runtime's `jrt-fs.jar` included). It looks for calls that open sockets, resolve names,
  start programs, load code, replace TLS checks or hand a link to the browser (`Desktop.browse`, Compose's `UriHandler` and text links).
- Our own classes may make them only where `check-policy.sh` allows the source to: NetGuard's package, the ffmpeg launcher, the pinned-TLS
  package and the loopback simulators that the desktop app ships for its demo home. Our classes may hold no internet URL strings and may never
  open a link.
- A third-party class may make one only if `tools/bytecode-allowlist.txt` lists that call for its jar, with a reason. Today that is resource
  reading inside jars, native-library lookup (`uname`, `ldconfig` on Linux), class lookups by constant name, and Compose's own link handling
  (reachable only if our code created a link, which the rule above forbids). A dependency update that starts using a new one fails CI until
  someone reviews it. Checked locally against the hub (4,611 classes) and the Linux build of the desktop app (12,697 classes); the Windows build
  differs only in Skiko's native runtime jar.
- `--self-test` plants one class per rule (and a damaged class file) and runs in the policy job. Like the grep, it is a tripwire, not a proof:
  native code and names computed at run time are out of its reach.
- Not covered yet: the Android APK (dex, not class files). Its shared code is the same `core` and `ui` that the JVM and Windows checks read.

### Dependencies are checked by signature as well as by checksum (F-M10)

- `verify-signatures` is on. Where a publisher signs its artifacts, Gradle requires a valid signature from a key listed for that group
  **and** the recorded SHA-256; tested both ways (a wrong checksum with a good signature fails; the right checksum with an untrusted or
  missing key fails). Unsigned artifacts keep their checksum alone.
- Keys come only from the committed `gradle/verification-keyring.keys`; key servers are disabled in the metadata, so builds never contact
  one. The `verification-bootstrap` workflow turns one server on for its own run to fetch a new signer's key, then off again.
- The keys (71 trusted) were fetched from keyserver.ubuntu.com on 2026-12-08. Each owner was read from the key and matches the groups it
  is trusted for (Google's signing authority for AndroidX and Android tools, JetBrains, Kotlin, Ktor, Block, Apache, Eclipse and JUnit
  maintainers). That is still trust on first use: no fingerprint was compared with a publisher's own page.
- The 281 signatures the generator hadn't fetched (mostly Android-only artifacts resolved inside tasks) were fetched separately and checked:
  every one is from a key in the keyring that is trusted for that artifact, and 279 verified with gpg against the cached files (the other
  two are the Android `aapt2` tool, which isn't built here; CI checks it).
- One key (`991EFB94DB91127D`, ASM's parent POM `org.ow2:ow2:1.5.1`) is on no key server; it is listed as ignored, so that POM relies on
  its checksum.
- `tools/check-policy.sh` VER001 fails if signatures or metadata checks are switched off, key servers are on or the keyring is missing;
  VER002 fails if a build file, workflow or script makes verification lenient or off. Both are in its self-test.
- What it buys: a dependency update is reviewed by reading new `<trusted-key>` lines (who signs, for which groups) instead of hundreds of
  new hashes, and a re-signed artifact from a new key can't slip in with a fresh checksum.

### The apps are started in CI, not only built (E3)

- Windows: the Windows job starts the packaged `Patchbay.exe` in portable mode (`tools/launch-smoke.sh`) and waits for `ready`.
- Android (added 2026-12-22): a job installs the debug APK on an API 37 emulator with an AOSP image, which has no Google services, as on
  a phone without Play (`tools/android-smoke.sh`, `reactivecircus/android-emulator-runner` pinned by SHA). It checks `ready`, the Android
  Keystore, the session log's name and errors, that Android asks for the local network permission at first start (the script declines,
  as someone who says no would), crash and not-responding reports, and that the same process is in front afterwards. The runner downloads
  the emulator and the image from Google; the app only sees the emulator's private network.

### Docs and the app say what is true (E5, E8)

- The Network screen lists what is supported now (Cast, Google TV and ecobee included) and that ESPHome is not.
- CLAUDE.md no longer claims the network rule is "proven", that parsers are "mutation-tested" or that presence is detected; the Android manifest
  comment no longer claims presence detection either. ADR 0018's open list is corrected (the RTSP Basic downgrade, F-M9, was fixed in `e3481df`).

## Still open

- Reading the APK's dex in the compiled-code check.
- Owner decisions: approve or reject this ADR's Cast section, signing a fixed debug key in CI (E4), and the review's O1 to O5.

## Consequences

- A cold JVM build downloads everything on every CI run (a few minutes longer).
- A Cast device paired before this change has no device certificate pinned; pairing it again pins one.
- Each dependency update may need a reviewed line in `tools/bytecode-allowlist.txt`, and a new signer a reviewed `<trusted-key>`.
- Every cold build also downloads a signature file per artifact (about twice the requests to the repositories).
