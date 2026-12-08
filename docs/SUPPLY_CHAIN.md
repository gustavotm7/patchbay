# Supply chain

## What protects the build

1. **Pinned versions.** `gradle/libs.versions.toml` only; no dynamic versions or ranges.
2. **Content-filtered repositories** (`settings.gradle.kts`). Google's repository may only serve
   `androidx.*`, `com.android.*` and `com.google.*`. Everything else comes from Maven Central (and the
   Gradle Plugin Portal for plugins). Project-level repositories fail the build.
3. **Dependency verification: checksums and signatures** (ADR 0019).
   - `gradle/verification-metadata.xml` holds SHA-256 checksums for every artifact and POM (1,427). Gradle checks them
     strictly on every build; a mismatch or an unknown artifact fails it.
   - Signatures are checked too. Where a publisher signs (about 70 keys: JetBrains, Google's AndroidX and Android tools,
     Square/Block, Zetetic, JNA, the SQLite JDBC driver and others), the artifact must carry a valid signature from a
     key listed under `<trusted-key>` for its group, **and** match its checksum. Tested both ways: a wrong checksum
     fails even with a good signature, and an untrusted or missing key fails even with the right checksum.
   - Unsigned artifacts (older AndroidX releases, the CycloneDX plugin, a few small libraries; marked
     `reason="Artifact is not signed"`) are covered by their checksum alone. One ASM parent POM (`org.ow2:ow2:1.5.1`)
     is signed by a key no key server has; that key is listed under `<ignored-keys>` and the POM's checksum covers it.
   - Keys come only from `gradle/verification-keyring.keys` (committed, readable). Key servers are disabled, so a
     build never contacts one and a signature from an unknown key fails rather than being trusted on the spot.
   - `tools/check-policy.sh` (rule VER001) fails if signatures are switched off, key servers are switched on or the
     keyring is missing, and VER002 if any build file, workflow or script makes verification lenient or off.
   - What it buys: reviewing a dependency update means reading the new `<trusted-key>` lines (a new signer is
     rare and stands out) rather than hundreds of new hashes. What it doesn't: the keys themselves were taken
     from keyserver.ubuntu.com on 2026-12-08, trust on first use like the checksums. Each owner was read from
     the key and matches the groups it is trusted for (Google's signing authority for AndroidX, JetBrains, Kotlin,
     Ktor, Block, Apache, Eclipse, JUnit maintainers), but no fingerprint was compared with a publisher's own page.
4. **Wrapper.** `gradle-wrapper.properties` pins the distribution SHA-256, and CI runs
   `gradle/actions/wrapper-validation` on the wrapper jar.
5. **CI actions pinned by commit SHA**, with read-only `permissions`.
6. **WiX** is fetched by CI with a pinned SHA-256 (the Compose plugin's own download is disabled).
7. **SBOM.** CycloneDX JSON for the runtime classpaths, uploaded by the `sbom` job.
8. **Reproducibility.** Archive tasks use fixed timestamps and ordering. The APK excludes AGP's encrypted
   dependency-info block. Phase 1 adds a "build twice, compare" CI job.

## Bootstrapping the metadata (history: Phase 0)

The Phase 0 sandbox couldn't reach Google Maven (`dl.google.com`, `maven.google.com`). The committed
metadata therefore covers only the JVM-only graph: `core`, `simulators`, `hub`, all Gradle plugins except
AGP, and CycloneDX. The `android`, `screens` and `windows` CI jobs **will fail verification** until it's
bootstrapped:

1. GitHub → Actions → **verification-bootstrap** → Run workflow.
2. Download the `verification-metadata` artifact.
3. Review the diff. Look for unexpected groups, and only `androidx.*`/`com.android.*`/`com.google.*` from
   Google. Then commit it.

The same procedure applies whenever a dependency changes. The workflow now also writes the keyring (it turns one key
server on for that run only and off again). Locally, if the key server is reachable:

1. In `gradle/verification-metadata.xml`, replace `<key-servers enabled="false"/>` with
   `<key-servers><key-server uri="https://keyserver.ubuntu.com"/></key-servers>`.
2. Run the command below, then put `<key-servers enabled="false"/>` back and delete `gradle/verification-keyring.gpg`.
3. Review both diffs: new `<trusted-key>` entries (who signs it, for which groups) and new checksums.

```bash
./gradlew --write-verification-metadata pgp,sha256 --export-keys help <the tasks that resolve the new dependency>
```

```bash
git diff gradle/verification-metadata.xml gradle/verification-keyring.keys
```

## Adding a dependency (checklist)

- [ ] Is it really needed? Prefer the platform, or ~50 lines of our own code.
- [ ] Maintained (recent release, responsive issues), licence compatible.
- [ ] Inspect for network behaviour (telemetry, update checks, analytics). Must be "No" for runtime deps.
- [ ] Entry in `docs/DEPENDENCIES.md`.
- [ ] Version in the catalog; metadata regenerated and reviewed.
- [ ] `tools/check-policy.sh` still passes (banned-SDK rules).
