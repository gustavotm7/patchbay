# Installing and signing builds

CI (`ci.yml`) produces, per run:

- `patchbay-android` artifact:
  - `app-android-debug.apk` — debug-signed, for quick testing.
  - `app-android-release-unsigned.apk` — R8-minified release, **unsigned**.
  - R8 mapping file and Lint report.
- `patchbay-windows-msi` artifact: `Patchbay-0.1.0.msi` (per-user, no auto-updater).
- `sbom` artifact: CycloneDX JSON.
- `design-screens` artifact: screenshot renders.

## Optional: one debug key for every CI build (your decision, off by default)

Every CI run signs `app-android-debug.apk` with a new throwaway key. Android refuses to update an app signed with a different key, so each
new test build means uninstalling the last one, which deletes Patchbay's encrypted database and its key (review E4). If you want test
builds to update each other, give CI a **debug-only** key. It is not your release key and must never become one: anyone with access to
the repository's Actions secrets could sign an update that inherits the app's data.

```bash
keytool -genkeypair -keystore patchbay-debug.jks -storetype PKCS12 -alias patchbay-debug -keyalg EC -groupname secp256r1 -validity 3650 -dname "CN=Patchbay debug"
```

```bash
base64 -w0 patchbay-debug.jks
```

In GitHub, Settings → Secrets and variables → Actions, add `PATCHBAY_DEBUG_KEYSTORE_B64` (the base64 text) and
`PATCHBAY_DEBUG_KEYSTORE_PASSWORD` (the password you chose, used for the store and the key). The next run signs the debug APK with it.
The first build signed this way still needs one uninstall; after that, builds update in place. Delete the two secrets to turn it off.

## Sign the Android release with your own key (once)

Your release key never goes into the repo or CI. On your own machine:

```bash
keytool -genkeypair -v -keystore ~/patchbay-release.jks -alias patchbay -keyalg EC -groupname secp256r1 -validity 10000
```

```bash
zipalign -p -f 4 app-android-release-unsigned.apk app-android-release-aligned.apk
```

```bash
apksigner sign --ks ~/patchbay-release.jks --ks-key-alias patchbay --out patchbay.apk app-android-release-aligned.apk
```

```bash
apksigner verify --print-certs patchbay.apk
```

Install with `adb install patchbay.apk`. On GrapheneOS you can also allow installs from your file manager.
Keep the keystore safe: Android refuses updates signed with a different key.

## Windows

Run the MSI. It installs per-user (no admin prompt) to `%LOCALAPPDATA%\Patchbay`. There's no updater; install
new versions over the top (the stable `upgradeUuid` replaces the old install).

The MSI isn't code-signed in Phase 0, so SmartScreen will warn. Signing with your own certificate is
optional, and a Phase 1 question.

Optional defence in depth on top of NetGuard (elevated PowerShell). Block rules override Allow rules in
Windows Firewall, so use two Block rules rather than an Allow + Block pair. The first stops Patchbay
reaching the internet (the `Internet` keyword means every address outside your local subnet and
intranet):

```powershell
New-NetFirewallRule -DisplayName "Patchbay: no internet" -Direction Outbound -Program "$env:LOCALAPPDATA\Patchbay\Patchbay.exe" -RemoteAddress Internet -Action Block
```

The second blocks Patchbay entirely on networks marked Public (cafés, hotels):

```powershell
New-NetFirewallRule -DisplayName "Patchbay: nothing on public networks" -Direction Outbound -Program "$env:LOCALAPPDATA\Patchbay\Patchbay.exe" -Profile Public -Action Block
```

If you use camera video, ffmpeg never needs the network at all (Patchbay feeds it the video through a pipe), so block it outright. Patchbay
only runs the `ffmpeg.exe` beside `Patchbay.exe` or in its data folder, never one from PATH; Settings → Diagnostics shows its SHA-256 so
you can compare it with the checksum its publisher gives. Adjust the path for the portable build:

```powershell
New-NetFirewallRule -DisplayName "Patchbay ffmpeg: no network" -Direction Outbound -Program "$env:LOCALAPPDATA\Patchbay\ffmpeg.exe" -Action Block
```

These haven't been tested against a real install yet (no hardware in Phase 0). Phase 1 `HARDWARE_TEST.md`
includes a check, and the bundled JRE's executable path may need adjusting.
