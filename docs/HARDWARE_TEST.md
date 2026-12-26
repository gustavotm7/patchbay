# Hardware test checklist

Run these on your real phone and laptop. Each phase appends a section. Report failures with the step number
and the **diagnostics report**: Settings → Diagnostics → **Copy diagnostics** (press **Read it first** to see what it holds).
Press it right after the step that failed, while the problem is still fresh, and paste it with the step number. It has the app version,
which system and device is which (kinds and masked ids, no names), whether each device answers and how recently, the *shape* of what each
device reports (data point numbers and types, report field names, message kinds, which pairing variant worked), counters, the last few
problems each system hit, and the redacted log tail. It never contains passwords, codes, keys, the names you gave things, readings, or full
addresses. If you spot anything in it you would rather not share, tell me and I will remove it at the source.

## First contact — do this first (45 minutes)

Everything after this section is reference for later. Do these ten steps first, in one sitting. **Now: on your phone** (`docs/PLAN.md`, milestone 2; use the `patchbay-android` build, and the share button for step 10). They were first written for the portable Windows build
(`patchbay-windows-portable` from the latest green CI run; Settings → About shows its version and commit). Skip anything you don't own.
Don't debug: a "no" is a result. Then copy the diagnostics once (step 10) and send them back with one line per step: pass, fail or skipped.

| # | Step | Pass if |
|---|---|---|
| F1 | Right-click the zip → Properties → Unblock, extract it, start `Patchbay\Patchbay.exe` | The window opens and asks you to create a PIN |
| F2 | **Find my devices** (on Android 17, allow the network permission it asks for) | Your devices appear (note which don't) |
| F3 | A Govee light: on, off, brightness | The light follows within about a second |
| F4 | A Kasa plug: on, off | The plug clicks |
| F5 | The LG TV: pair, then volume up | The TV shows a prompt; after you accept, the volume changes |
| F6 | A Chromecast or Google TV: pair (compare the fingerprint), then play something from your phone and press Pause | Playback pauses |
| F7 | The Bambu printer: pair (scan, or add by address with the access code), then open it | Temperatures and the print state show |
| F8 | Automations → **New scene** with two lights, then run it | Both change |
| F9 | Close Patchbay (if you turned on the tray icon, use its **Quit**), then start it again | Devices are still there; nothing asks to pair again |
| F10 | Settings → Diagnostics → Copy diagnostics | Paste it back with your pass/fail list |

What happens next depends on steps F3 to F7 (the review's decision gate): four or more pass, carry on and fix what failed; one or none
passes, look at Home Assistant for those devices before more work goes into adapters; in between, fix from the diagnostics and run it again.

## Phase 0 — shells install and render the demo home

No real devices are contacted in Phase 0. The apps only render simulator data.

### Android (your phone)

| # | Step | Expected |
|---|---|---|
| A0.1 | Download the `patchbay-android` artifact from the latest green CI run. Install `app-android-debug.apk` (or sign the release APK per `docs/RELEASE.md`) | Installs. GrapheneOS shows no Play Services prompt |
| A0.2 | Settings → Apps → Patchbay → Permissions | On Android 17+, only "Nearby devices" (local network) is listed, and it isn't granted yet (requesting it arrives with real discovery in Phase 1). **No location, camera, microphone or contacts** |
| A0.3 | Open the app | Demo home floor plan, "Demo" tag, exposure strip "10 local · 4 cloud-only · 1 unknown". Dark or light follows the system theme |
| A0.4 | Take a screenshot; open Recents | The screenshot is blocked or black, and the Recents thumbnail is blank (FLAG_SECURE) |
| A0.5 | Tap "Workshop" on the plan, then "H2D" | Printer panel: layer stack, 47 %, two nozzle readouts, AMS swatches, Pause / Stop… |
| A0.6 | Tap "Stop…" | It changes to "Confirm stop" with a warning line. Nothing else happens (demo) |
| A0.7 | Back, back; open Hall → Thermostat; drag the heat handle up past the cool handle in Auto | The heat handle stops 2.0 °C below cool (deadband enforced) |
| A0.8 | Enable TalkBack; swipe through the plan | Each device reads as "<name>, on/off, Local…", and readouts include units ("degrees Celsius") |
| A0.9 | Settings → Accessibility → largest font size | Text scales; nothing overlaps badly. Note any clipping with a screenshot from a non-secure screen, or a description |
| A0.10 | Airplane mode with Wi-Fi off, then reopen | The app works identically (no network needed for demo) |

### Windows (your laptop)

| # | Step | Expected |
|---|---|---|
| W0.1 | Download `patchbay-windows-msi` and run the MSI | Per-user install, no admin prompt. SmartScreen may warn (unsigned) |
| W0.2 | Start Menu → Patchbay | Window opens at 1440 × 900 with nav rail, floor plan with device names, and Workshop inspector |
| W0.3 | Press Tab repeatedly | A visible 2 dp focus ring moves through the rail items, rooms and buttons |
| W0.4 | Click Hall → Thermostat in the inspector | Thermostat panel with vertical scale and setpoints |
| W0.5 | Windows Settings → Personalisation → Colours: switch light/dark, then restart the app | The theme follows the system setting |
| W0.6 | (Optional) Resource Monitor → Network | Patchbay.exe has **no** TCP connections |
| W0.7 | Uninstall via Settings → Apps | Removes the app cleanly. No leftover service, scheduled task or updater. Your data stays in `%LOCALAPPDATA%\Patchbay` until you delete that folder |
| W0.8 | Portable zip (`patchbay-windows-portable`): right-click the zip → Properties → Unblock, extract, run `Patchbay\Patchbay.exe` | Runs with no install and no admin prompt. A `PatchbayData` folder appears beside the exe. Delete the whole `Patchbay` folder to remove everything |

### Please also tell me

- Do the screens in `docs/design/screens/` (or the `design-screens` CI artifact) match your taste? The
  Control Room direction, the Plex typeface, and the night palette specifically.
- Anything that feels like a generic AI-made app.

## Phase 1 — Govee LAN (first real-device test)

Prerequisite: in the Govee Home app, open each light → Settings → turn on **LAN Control**. Not every model has it.
Phone and laptop must be on the same Wi-Fi/VLAN as the lights. Multicast must not be blocked; "AP/client
isolation" on guest networks breaks it.

| # | Step | Expected |
|---|---|---|
| G1.1 | Android: open Patchbay → "This network" tab | On Android 17+, a "Nearby devices" permission prompt. Allow it |
| G1.2 | Tap **Scan** | Within about 2 s, each LAN-enabled Govee light appears as "Govee H…", with On/Off or % |
| G1.3 | Tap a light → toggle Power | The light switches within about 0.5 s. The list updates within 5 s |
| G1.4 | Drag on the pad (left = warm 2000 K, right = cool 9000 K, top = bright) | The light follows. Readouts show % and K |
| G1.5 | Tap the hue strip (RGB models) | The light shows that colour; the readout switches to RGB |
| G1.6 | Unplug the light, wait about 20 s | Status goes "No reply", then "Offline". Replug: it recovers by itself (polling back-off ≤ 60 s) |
| G1.7 | Windows: open Patchbay (Inventory is the start page) → Scan | Windows Firewall may ask about Patchbay. Allow **Private networks only**. The same lights appear |
| G1.8 | Run Home Assistant's Govee LAN integration on the same PC | Patchbay shows "Govee needs UDP port 4002…" (only one app per machine can listen) |
| G1.9 | Close and reopen the app; **don't** scan | Your lights are listed immediately (from the encrypted DB) and turn "On/Off" within about 5 s |
| G1.10 | After a scan, look at "Everything else that answered" | Chromecast/Google TV, the LG TV, printers and other mDNS/SSDP devices are listed with hints like "Cast: local media control". Unidentified ones are flagged ▲ |
| G1.11 | Exposure → **Copy report**, paste into a note | A Markdown report with your devices, and OpenWrt rules only for lights Patchbay controls. Nothing was changed on your router |
| G1.12 | Windows: look in `%LOCALAPPDATA%\Patchbay\data\` | `patchbay.db` (an encrypted file, opaque in a text editor) and `dek.wrapped` (DPAPI-protected). No plaintext device list anywhere |
| G1.13 | Network screen shows "Encrypted storage unavailable…" | Should **not** happen. If it does, send the log line. The app still works but saves nothing |
| G1.14 | With a VPN connected (phone or laptop), scan, and look in the VPN provider's or router's traffic view | No discovery traffic leaves your home network. Patchbay should not broadcast into the VPN |

Please report:
- Your Govee model numbers, and which ones didn't appear.
- Rough response times.
- Anything that appeared in the log: `Android/data/…` isn't accessible, so on Windows look in
  `%LOCALAPPDATA%\Patchbay\logs\`.

## Phase 1 — LG webOS TV

Prerequisite: the TV is on, on the same network, and Settings → General → Devices → External Devices →
"LG Connect Apps" (or "Mobile TV On") is enabled. Names vary by webOS version.

| # | Step | Expected |
|---|---|---|
| T1.1 | Scan | The TV appears as "LG WebOS/…", with a **Pair** button |
| T1.2 | Tap **Pair** | A "Check LG's key" panel with a fingerprint (8 groups of hex). Tap **Trust** |
| T1.3 | Look at the TV | A prompt asks to allow "Patchbay". Accept with the remote. Patchbay's panel then disappears, and within about 5 s the TV shows "On" with its volume |
| T1.4 | Open the TV → volume ±1 / ±5, Mute | The TV follows immediately |
| T1.5 | Tap an input (e.g. HDMI 2) | The TV switches input |
| T1.6 | Turn off | The TV goes to standby. Patchbay shows "No reply", then "Offline" |
| T1.6b | Tap **Turn on** (with "Turn on via Wi-Fi" enabled on the TV) | The TV wakes within a few seconds and Patchbay shows "On" again |
| T1.7 | Restart Patchbay with the TV on | The TV reconnects **without** a new prompt (stored key, same pin) |
| T1.8 | (If the TV's firmware updates and its key changes) | Patchbay shows a trust warning rather than silently reconnecting. Re-pair to accept the new key |
| T1.9 | Try each control: volume, mute, input, power off. Then Settings → Diagnostics → Copy diagnostics | Every control works. Any reply like "insufficient permissions" in diagnostics means the registration needs LG's signed manifest; tell me which command |

Please report: the TV model and webOS version; whether T1.3's prompt appeared; any step that failed, with the
time it happened (for the log).

## Phase 1 — Bambu H2D

Prerequisite: LAN Only Mode + Developer Mode on (see `docs/protocols/bambu.md`), with the access code at hand.

| # | Step | Expected |
|---|---|---|
| B1.1 | Scan | "Bambu Lab H2D" appears with **Pair**. If it doesn't, check the census list for "Bambu printer: local in LAN mode", and tell me (manual add is a follow-up) |
| B1.2 | Pair → **Trust** the fingerprint → enter the 8-character access code (masked) | Pairing completes. A wrong code says "the device rejected the access code" |
| B1.3 | Open the printer during a print | Layer stack, %, layer x / total, time left; both nozzles, bed and chamber temperatures; AMS slots with real filament colours |
| B1.4 | Pause, then Resume | The printer pauses and resumes. The status tag follows within about 1 s |
| B1.5 | Chamber light toggle | Both chamber lights switch |
| B1.6 | Stop… → Confirm stop (only on a print you're willing to cancel) | The print is cancelled |
| B1.7 | Restart Patchbay | The printer reconnects without asking for the code again |
| B1.8 | Only if B1.1 failed: **Add by address** (Home → Missing a device?) → the printer's IP and serial number → Add → Pair | The printer appears with a Pair button and pairs as in B1.2 |

## Phase 1 — App lock

| # | Step | Expected |
|---|---|---|
| L1.1 | Android: open Patchbay | "Locked", then the system prompt (fingerprint/face or your PIN). Unlock → the app |
| L1.2 | Android: switch away for more than 1 min, come back | Locked again. Under a minute: still unlocked |
| L1.3 | Windows: first start | "Create a PIN (4–12 digits)", then confirm it |
| L1.4 | Windows: restart, or leave the window unfocused for more than 1 min | Enter your PIN. Three wrong attempts → a growing wait |

## Phase 1 — TP-Link Kasa plugs

Prerequisite: the plug is set up in the Kasa app and on the same Wi-Fi. Plugs on newer firmware (KLAP) don't answer the
legacy protocol and won't appear. That's expected for now; tell me the model if so.

| # | Step | Expected |
|---|---|---|
| K1.1 | Scan | Each legacy-firmware plug appears as "TP-Link <model>" (kind: plug) with its Kasa name |
| K1.2 | Open a plug → **Turn on**, then **Turn off** | The relay clicks within about 1 s. The tag follows within 5 s |
| K1.3 | Switch the plug with its physical button or the Kasa app | Patchbay shows the new state within about 5 s |
| K1.4 | Unplug it, wait about 20 s | "No reply", then "Offline". Replug: it recovers by itself |
| K1.5 | Restart Patchbay without scanning | The plug is listed immediately and shows its state within about 5 s |
| K1.6 | A plug missing from the scan | Home → **Missing a device?** shows what each system needs. In the same place use **Add by address** → "TP-Link Kasa plug" → the plug's IP. It either appears, or says it has newer firmware (needs a TP-Link login), or that nothing answered at that address |

Please report: plug models and firmware versions (Kasa app → device settings → device info), and which ones didn't appear.

## Phase 1 — Tuya bulbs (Lepro LampUX and others)

Prerequisite: the bulb's device ID, local key and IP (the protocol version, 3.3, 3.4 or 3.5, is found out when you pair): follow `docs/TUYA_KEYS.md`.

| # | Step | Expected |
|---|---|---|
| U1.1 | Home → Missing a device? → **Add by address** → "Tuya bulb" → **Bulb (standard)** → IP + device ID → Add | A "Tuya bulb-v2" entry with a Pair button |
| U1.2 | Open it → **Pair** → paste the local key | Pairing completes; within about 6 s the bulb shows its on/off state |
| U1.2a | Settings → Diagnostics → Read it first, find the bulb's block | A line "protocol spoken: 3.3", "3.4" or "3.5". Tell me which (and, if you know it, what `tinytuya scan` says) |
| U1.2b | (Only if the diagnostics line in U1.2a says "query style: by data point number") | That means the device answered "data unvalid" to the normal query and Patchbay switched to asking for data points by number; it should still show its state. Tell me anyway |
| U1.3 | Wrong key (one character off) | Within about 10 seconds: "the device didn't accept the local key", or (newer devices that simply hang up) "answered the connection but not with the protocol and local key you gave" |
| U1.4 | Toggle power, drag brightness | The bulb follows within about 1 s |
| U1.5 | Colour temperature pad: warmest and coolest ends | The bulb goes from warm to cool white. Tell me the real range if it looks different from 2700 to 6500 K |
| U1.6 | Colour: pick red, green, blue | The bulb shows them. If not, say what happens (and whether "Bulb (older)" behaves differently) |
| U1.7 | Change the bulb from its own app | Patchbay follows within about 6 s |
| U1.8 | Restart Patchbay | The bulb is listed and works without asking for the key again |
| U1.14 | Run Patchbay on the PC and the phone at the same time against one bulb for 10 minutes, once with the Smart Life app also open | No flapping between "No reply" and online, no refused connections. Tuya devices often allow only one local connection at a time |

Please report: bulb model, the protocol version the diagnostics show (and `tinytuya scan`'s, if you ran it), and which steps differed.

## Phase 1 — eufy cameras (RTSP)

Prerequisite: in the eufy app, open the camera → Settings → turn on **RTSP stream** (also called NAS/RTSP) and set a
username and password. Note the camera's IP address (your router's device list, or the eufy app's device info).
Not every model has RTSP; HomeBase-connected cameras expose it on the HomeBase's address instead.

| # | Step | Expected |
|---|---|---|
| E1.1 | Home → Missing a device? → **Add by address** → "RTSP camera (eufy)" → the camera's IP and a name → Add | A camera entry with a "Needs login" tag |
| E1.2 | Open it → **Enter login** → username, then password | Pairing completes and the tag becomes "Stream up" |
| E1.3 | Enter a wrong password | "the camera rejected the username or password" |
| E1.4 | Open `rtsp://<ip>/live0` in VLC and sign in | The camera's video plays (this checks the path and login outside Patchbay) |
| E1.5 | Unplug the camera, wait about 1 min | "No reply", then "Offline". Replug: it recovers by itself |
| E1.6 | Restart Patchbay | The camera is listed with its status and no new login prompt |
| E1.7 | Android: open the camera → **Watch** | Live video appears in the panel within a few seconds. **Stop** ends it. (Windows video is C2.x) |
| E1.8 | While watching, open Settings → Apps → Patchbay → data usage, or look at your router's client list | Traffic goes only to the camera's LAN address, over one TCP connection (video is carried inside it) |
| E1.9 | Screenshot, then Recents while video is up | Blocked or blank (whole-app screenshot blocking) |
| E1.10 | While a NAS or recorder is recording the same camera, open Patchbay for a few minutes | The recording is not interrupted and Patchbay's status polling does not make the camera refuse either side. Some cameras allow only one RTSP client |

If Watch shows a black picture or an error, tell me the camera model: a camera that only streams RTSP over UDP won't play (TCP only, ADR 0008).

Please report: camera and HomeBase models, whether the stream path was `live0`, and any error text.
If the path differs, tell me the path VLC needed.

## Phase 1 — Rooms and scenes

| # | Step | Expected |
|---|---|---|
| S1.1 | Open a light or plug (tap › on its tile) → **Name, room and removal** → New room "Living room" → Add | The device moves under a "Living room" heading on the Devices tab. Other devices stay under "Other devices" |
| S1.2 | Put a second device in the same room, a third in a new room | Tiles group under each room heading, sorted by name |
| S1.3 | Restart Patchbay | Rooms and assignments are still there |
| S1.4 | Set two lights how you like them (on, a brightness, a colour or white). Scenes → **New scene** → name it → tick them → Save | The scene appears with its device count |
| S1.5 | Change those lights, then tap **Run** | Both go back to the saved state within about a second |
| S1.6 | Switch one light off at its switch or app, run the scene | The scene still runs; tell me if it reports a problem |
| S1.7 | Restart, then run the scene | It's still there and still works |
| S1.8 | Delete the scene | It's gone for good |

Scenes only ever hold lights and plugs. A TV, printer, camera or lock can't be put in one.

## Phase 1 — Chromecast, Google TV and Cast speakers

Prerequisite: the device is on, on the same network (not a guest network), and something is set up in the Google Home app as usual.

| # | Step | Expected |
|---|---|---|
| C1.1 | Scan | Each Cast device appears as a tile (Chromecast, Google TV, speakers) named as in the Google Home app, with "Tap to pair". Network → Last scan shows "Cast and Google TV: N found" |
| C1.2 | Tap the tile → check the fingerprint → Trust | No code and no prompt on the TV. Within a few seconds the tile shows its state ("Idle", or "Playing · title") |
| C1.3 | Open it → volume −5 / +5 / mute | The device's volume follows within about a second, and the readout updates |
| C1.4 | Start a video or song from your phone to the device | The tile and panel show "Playing" with the title; progress isn't shown yet |
| C1.5 | Play / Pause / Stop in Patchbay | The video or song pauses, resumes and stops |
| C1.6 | With nothing playing, press Play | Patchbay says nothing is playing (no error on the device) |
| C1.7 | Restart Patchbay | The device reconnects without asking to pair again (same fingerprint) |
| C1.8 | (If a firmware update changes its key) | Patchbay shows a trust warning rather than silently reconnecting; re-pair to accept |
| C1.9 | Pair a Chromecast or Google TV (remove and pair again if it was paired before this build, so its device certificate is pinned too). Settings → Diagnostics → Read it first: the Cast device's block should say "device certificate pinned: true". Check again after 48 hours and after unplugging it for a minute | No "Security alert". If the device renewed its TLS key, the Diagnostics text counts it under "renewed TLS keys accepted after device authentication". Please report that count, and "device certificate pinned: false" if you see it (the device didn't answer the challenge) |
| C1.10 | (Security) While a Cast device is paired, swap it for a different Cast device on the same address (or factory-reset it) | The "Security alert" appears: a different device certificate is never accepted |

Please report: model (Chromecast gen, Google TV, speaker), whether C1.1 found it, and what a Cast device's volume and title looked like.

## Phase 1 — Attention, removal and activity

| # | Step | Expected |
|---|---|---|
| N1.1 | Unplug a paired light or plug, wait about 30 s | The Home screen shows a "Needs attention" card naming it ("No reply for a while"). Opening it says it's offline, with no controls. Plug it back in: the card and notice go away by themselves |
| N1.2 | Activity tab | "Went offline" and "Back online" lines with local times. Switching a light from Patchbay says "(from Patchbay)"; switching it at its own switch or app says "(at the device or another app)" |
| N1.3 | **Copy as CSV**, paste into a note | `time_utc,device,event` header, then one quoted line per entry, newest first |
| N1.4 | Restart Patchbay | The activity history is still there |
| N1.5 | **All off** (Scenes card) | Every light and plug that was on switches off. It says how many ("Switched off 3") or "Everything is already off" |
| N1.6 | Open a device → **Remove…** → **Confirm remove** | It disappears and its saved pairing is gone. Scan again: it comes back, and a TV, printer or Cast device asks to pair again |
| N1.7 | (Security) A paired TV, printer or Cast device whose key changes, for example after a factory reset | A red "Security alert" page replaces its controls and the Devices tab flags it first. Patchbay doesn't talk to it until you remove it and pair again, comparing the new fingerprint |

## Phase 2 — Tray mode and automations (Windows)

| # | Step | Expected |
|---|---|---|
| R1.1 | Settings → Background → turn on "Keep running in the tray…". Close the window with the X | The window disappears, a teal icon stays in the tray (check the hidden-icons arrow). The app is still running |
| R1.2 | Click the tray icon, or right-click → Open Patchbay | The window returns **locked** (enter your PIN). Devices are still listed and current |
| R1.3 | Tray menu → All off / Lock now | Lights and plugs that were on switch off; Lock now locks the window |
| R1.4 | Tray menu → Quit | The icon disappears and the process exits (Task Manager) |
| R1.5 | With the setting off, close the window | The app quits as before |
| R1.6 | Make a scene, then Automations → New: pick the scene, a time two minutes ahead, all days. Leave the window open | At that minute the scene runs once. Activity shows "Automation: …" |
| R1.7 | Repeat with the window closed to the tray | It still runs |
| R1.8 | Turn the automation's switch off, wait for its time | Nothing runs |
| R1.9 | Quit Patchbay across an automation's time, reopen | It does not run late (by design: no catch-up) |
| R1.10 | Put the laptop to sleep across an automation's time (it is due, the lid is closed, open it 3 minutes later) | The automation runs once after you wake it, and Activity says it was a few minutes late. Longer than 10 minutes late it is skipped |

## Phase 2 — Adaptive lighting and away mode

| # | Step | Expected |
|---|---|---|
| D1.1 | Open a white-tunable light that is on → **Adaptive lighting** → Follow the day | Within about 15 s the white colour moves to the day's target (about 5500 K at midday, about 3000 K at 20:00, about 2400 K at 22:00). Brightness doesn't change |
| D1.2 | Set a different white yourself | Patchbay stops adjusting that light |
| D1.3 | Switch it off and on again | Adaptive takes over again |
| D1.4 | Set it to a colour (not white) | It's left alone |
| D1.5 | Devices → **Away mode** on, with the imitation on | Everything switches off now. Activity says so |
| D1.6 | Leave it on between 18:00 and 23:00 with Patchbay open or in the tray | Your lights switch on and off at irregular times (20 to 60 minutes apart) and are off at 23:00. Activity lists each switch |
| D1.7 | Away off | The imitation stops and nothing else changes |

## Phase 2 — Names, favourites, sunrise/sunset, notifications

| # | Step | Expected |
|---|---|---|
| F1.1 | Open a device → Name → type a new name → Save | The tile, page and Activity use it. It survives a rescan and a restart |
| F1.2 | Same page → Show in Favourites | A Favourites section appears at the top of Devices with its tile; off removes it |
| F1.3 | Settings → Home location → your approximate latitude and longitude → Save | Saved. Nothing is read from your phone |
| F1.4 | Make a scene, then Automations → New → When: Sunset, offset 0 or a few minutes ahead of today's sunset | It runs at sunset plus the offset (check against a weather app, within a few minutes) |
| F1.5 | Same with Sunrise and a negative offset | It runs that many minutes before sunrise |
| F1.6 | (Windows, tray mode on, window hidden) Unplug a plug and wait about a minute | A Windows notification says the device "stopped answering". Replugging and unplugging again within an hour doesn't repeat it |
| F1.7 | (Security) A paired device whose key changes | A notification says it presented a different security key |

## Phase 2 — Google TV remote

Prerequisite: the Google TV or Android TV is on, on the same network. This is the protocol's first real-device test: tell me exactly where it stops if it does.

| # | Step | Expected |
|---|---|---|
| A1.1 | Scan | A tile named "<TV name> remote" appears (it is separate from the Cast tile for the same TV), with "Tap to pair" |
| A1.2 | Tap it → check the fingerprint → Trust | The TV shows a 6-character code (letters A–F and digits) |
| A1.3 | Type the code | Pairing completes; the tile says "Remote ready" within a few seconds |
| A1.4 | A wrong code | "That code isn't right", and the TV doesn't pair |
| A1.5 | Open it → Up / Down / Left / Right / OK | The TV's focus moves and OK selects |
| A1.6 | Back, Home, Play/Pause | They behave as on the TV's own remote |
| A1.7 | Vol −, Mute, Vol + | The TV volume follows. If a streaming stick shows no volume change, tell me which model |
| A1.8 | Power | The TV turns off or on like its power key (Wake-on-LAN isn't used) |
| A1.9 | Restart Patchbay | It reconnects without asking for a code |
| A1.10 | In the TV's settings, remove the remote | Patchbay shows it as not answering; remove it in Patchbay and pair again |

Unverified until now (the references don't say): whether the TV presents the same key on the pairing port (6467) and the remote port (6466). If A1.3 pairs but the tile never says "Remote ready", that is the first thing to check.

## Phase 2 — ecobee over HomeKit

Prerequisites: the thermostat is on this network. **If it is in Apple Home, remove it there first** (Home app → the thermostat → Remove Accessory), otherwise it refuses a second pairing and Apple Home loses it. Have the setup code ready (thermostat: Main menu → Settings → Installation settings/HomeKit, or the sticker); it may need the thermostat to be online once to show it.
This is the first real-device test of the HomeKit code: tell me exactly which step fails.

| # | Step | Expected |
|---|---|---|
| E2.1 | Scan | A thermostat tile appears (vendor ecobee), "Tap to pair". If it says "paired to another controller", remove it from Apple Home |
| E2.2 | Open it → Pair with setup code → type the code | A fingerprint is shown; Trust it. The tile shows the room temperature within seconds |
| E2.3 | A wrong code on purpose | "did not accept that setup code" and the thermostat is not paired |
| E2.4 | Compare with the thermostat's screen | Temperature, humidity, mode and setpoints agree |
| E2.5 | Change the heat setpoint with the −/+ buttons | The thermostat's screen follows within ~5 s |
| E2.6 | Switch Off / Heat / Cool / Auto | The thermostat follows; in Auto both setpoints are editable |
| E2.7 | Occupancy sensors (if you have SmartSensors) | They are listed with Occupied/Clear; tell me if none appear |
| E2.8 | Change something on the thermostat itself | Patchbay shows it within ~5 s |
| E2.9 | Restart Patchbay | It reconnects without asking for the code |
| E2.10 | Turn the thermostat's Wi-Fi off and on | Patchbay shows it offline, then back |
| E2.11 | Remove the thermostat in Patchbay ("Remove"), then check the thermostat | It no longer lists Patchbay as paired, and pairing again with the code works. If it still shows paired, tell me |

## Phase 2 — Android background watching and alerts

| # | Step | Expected |
|---|---|---|
| N2.1 | Settings → turn on "Keep watching in the background" | Android asks to allow notifications (Android 13+); a quiet "Patchbay is watching your devices" notification appears |
| N2.2 | Lock the phone, wait 5 minutes, switch a plug's schedule/automation due in that time | The automation still runs |
| N2.3 | Unplug a lamp (or switch off a Kasa plug's power at the wall) | Within a minute or two an alert "… stopped answering." appears, and its lock-screen version says only "Patchbay alert" |
| N2.4 | Start and finish a short print on the H2D (or tell me you can't) | "… print finished after …" alert |
| N2.5 | Tap an alert | Patchbay opens (behind the app lock) |
| N2.6 | Notification → Stop, then check Settings | The toggle is off and the notification is gone |
| N2.7 | Leave it on overnight | Note the battery use in Android settings and tell me; if it is high, the polling interval gets a power-saving mode |
| N2.8 | Deny the notification permission | Watching still works; no alerts. The app does not nag |
| N2.9 | Turn watching on, lock the phone, then kill the app (`adb shell am kill dev.patchbay`, or wait for Android to do it). Unlock and open Patchbay | Devices are still listed and the data is intact. If it says encrypted storage is unavailable or shows an empty home, tell me (review finding F-H6) |
| N2.10 | Make an automation due 20 minutes ahead. Lock the phone and leave it unplugged and idle. Repeat with it on a charger. Look at Activity afterwards | It ran on time, or ran late with a line that says how late. "Not run" or nothing at all means the phone slept through it (review finding F-H3); tell me which case |

## Phase 2 — Scenes with the thermostat and TV volume

| # | Step | Expected |
|---|---|---|
| S2.1 | Set the thermostat to a mode and setpoints you like, create a scene that includes it ("New scene" lists it) | The scene saves |
| S2.2 | Change the thermostat mode/setpoint, then run the scene | Mode and setpoints return to what you saved within ~5 s |
| S2.3 | Create a scene that includes a Cast/Google TV or speaker at a low volume, then raise the volume and run it | Volume (and mute) return; power, input and playback are not touched |
| S2.4 | Add the scene to an automation at a time a minute away | It runs at that minute and the Activity list records it |

## Phase 2 — Camera video on Windows

Prerequisites: RTSP is switched on for the eufy camera (eufy app → camera settings → NAS/RTSP) and the camera is added with its RTSP login. Download any recent Windows build of **ffmpeg** (the "essentials" `ffmpeg.exe` from a well-known builds site), and put just `ffmpeg.exe` next to `Patchbay.exe`. Patchbay never downloads it.
This is the first real-camera test of the RTSP video code (H.264 and H.265): tell me exactly what you see.

| # | Step | Expected |
|---|---|---|
| C2.1 | Open the camera → Watch (without ffmpeg.exe) | A message says video needs ffmpeg and where to put it |
| C2.2 | Add ffmpeg.exe, restart Patchbay, Watch | Live picture within 2 to 3 seconds (the wait for the camera's next keyframe, up to its keyframe interval, dominates); about a second of delay after that |
| C2.3 | Leave it playing for 5 minutes | The picture keeps updating; CPU use is reasonable (tell me the number from Task Manager) |
| C2.4 | Stop, Watch again | Works again |
| C2.5 | Unplug the camera while watching | Within ~10 s it says the camera stopped sending |
| C2.6 | A wrong RTSP password | The panel says the login was rejected |
| C2.7 | If the picture is blank or green | Tell me the camera model and press Copy diagnostics: the camera's block says the codec of the last stream (H.264 or H.265) and the last problems. H.265 needs an ffmpeg build with the HEVC decoder (the standard Windows builds have it) |
| C2.8 | Settings → Diagnostics → Read it first, after watching | A line "codec of the last stream: H.264" or "H.265" and "pictures decoded: N" with N growing while you watch |

## Phase 2 — Lefant LS1 vacuum (read-only)

| # | Step | Expected |
|---|---|---|
| V1.1 | Get the vacuum's local key (`docs/TUYA_KEYS.md`); Home → Missing a device? → Add by address → Tuya → "Robot vacuum or other (read-only…)" → its IP and device ID | A tile appears, "Tap to pair" |
| V1.2 | Pair with the local key | The page lists "DP 1 = …" style rows. Pairing may take a few seconds longer than for other devices (it tries each protocol version). If it says "answered the connection but not with the protocol and local key", re-fetch the local key; if that does not help, tell me and copy diagnostics (the Tuya block lists the problems seen per version) |
| V1.2a | Read the diagnostics block for the vacuum | "protocol spoken: 3.x" and "query style: normal" or "by data point number". If it is by number, the first reading takes a few seconds (it looks through the usual data point ranges once) |
| V1.3 | Copy data points while it is docked, again while it cleans, again while paused | Send me the three lists. Nothing is ever sent to the vacuum |

## Phase 2 — Command bar and quiet hours

| # | Step | Expected |
|---|---|---|
| Q1.1 | Windows: press Ctrl+K (or click "Ctrl K" at the bottom of the rail) | A search box opens over the app |
| Q1.2 | Type part of a device name, Down, Enter | The device page opens |
| Q1.3 | Type "turn" and choose "Turn on <a lamp>" | The lamp switches |
| Q1.4 | Type the name of a scene and Enter | The scene runs. Esc closes the bar without doing anything |
| Q2.1 | Settings → Quiet hours on, set it to include the current time, then switch a Kasa plug off at the wall | No alert appears; the Activity list still shows it went offline |
| Q2.2 | Set quiet hours to a window that does not include now and repeat | The alert appears |

## Phase 2 — History graphs

| # | Step | Expected |
|---|---|---|
| H1.1 | Leave Patchbay open (or watching in the background) for an hour, then open the thermostat | A small graph appears beside the indoor temperature (and humidity) once there are two samples, taken at most every 5 minutes |
| H1.2 | Restart Patchbay | The graph is still there (it is saved encrypted with the rest of your data) |
| H1.3 | Open the Bambu printer during a print | Nozzle, bed and chamber show graphs that rise as it heats |

## Phase 2 — A device changes address

| # | Step | Expected |
|---|---|---|
| M1.1 | In the router, give a paired Cast TV, the ecobee and a Kasa plug new IP addresses (or restart the router so leases change), then press Scan | Each comes back as the **same** tile (same name, room and scenes), not as a new device; the Activity list says "Found again at a new address" |
| M1.2 | Same, for the LG TV and the Bambu printer | Same result, no new pairing needed |
| M1.3 | Cameras and Tuya devices are added by address: change their address and note what you see | Expected: they stay offline until re-added (known limitation) |

## Phase 2 — ecobee pairing method (E2.1a)

| # | Step | Expected |
|---|---|---|
| E2.1a | When you pair the ecobee (E2.2), note whether it takes a while at the "pairing" step | It may take up to ~30 s: the thermostat does heavy maths. If it fails, tell me the exact message: "would not start pairing" means neither pair-setup method was accepted |

## Phase 2 — Self-healing

| # | Step | Expected |
|---|---|---|
| M2.1 | With Patchbay open, change a paired TV's or thermostat's address in the router (or restart the router) and do **not** press Scan | Within a few minutes the tile goes offline and then comes back by itself, as the same tile |
| M2.2 | Switch a device off for 10 minutes, then on again | It comes back within a minute or two of being on; no flood of network scans (the Network screen's counters should not climb quickly) |

## Phase 2 — Diagnostics report (DG1.x)

| # | Step | Expected |
|---|---|---|
| DG1.1 | Settings → Diagnostics → **Read it first** | A scrollable text. Systems (with how many devices each has), devices numbered `#1`, `#2`… with kind, masked id (`tuya-…ef12`) and masked address (`192.168.*.23`), a Network summary, Recent activity, and the log tail |
| DG1.2 | Read it for anything private | No passwords, codes, setup codes, access codes or keys; none of the names you gave devices, rooms, scenes or automations (they read `(name)`); no full IP addresses or serial numbers |
| DG1.3 | Press **Copy diagnostics**, paste it somewhere | The same text. The button says "Copied" |
| DG1.4 | Pair or use one of each device you have, then copy again | Each device's block gains its own facts. For example: ecobee shows the pairing method that worked, the accessory and service layout and the thermostat's characteristic ranges; Tuya shows data point numbers with types; Bambu shows field names; webOS shows which requests the TV answered or refused; Google TV and Cast show message kinds; RTSP shows the login method and last status |
| DG1.5 | Switch the router's Wi-Fi off for a minute, then copy | The devices show offline for N minutes, and the systems list the problems they hit (timeouts, refused connections), newest last |

## Phase 2 — Backup and restore (BK1.x)

| # | Step | Expected |
|---|---|---|
| BK1.1 | Pair at least one device that needs pairing. Settings → Backup: type a passphrase of 8 or more characters, press **Save to a file** (or **Copy**) | The button is disabled below 8 characters. "Copied" appears. Paste into a text editor: one line starting `PATCHBAY-BACKUP-1:` and nothing readable after it |
| BK1.2 | Close Patchbay and start it again | The paired device comes back by itself, paired (this also checks the start-up fix: a saved paired device used to stop the app from starting) |
| BK1.3 | Settings → Backup: type a wrong passphrase, **Restore a backup**, choose the file | "That passphrase doesn't open this backup, or the backup is damaged". Nothing changes |
| BK1.4 | Same with the right passphrase | "Restored N devices and M pairings." On Android press **Start Patchbay again**; on Windows quit it completely and start it. After restarting, devices, rooms, scenes and automations are back, and paired devices do not ask for their code |
| BK1.5 | Restore on another computer or phone (a fresh install) | Same result; devices show offline for a minute at most, then come back as the app finds them at their new addresses |
| BK1.6 | With tray mode on, restore a backup, close the window to the tray (do not quit), change a scene or favourite, then quit completely and start again | The restored data is intact (the changes made before quitting were not saved, as the message says) |

## Phase 2 — Device-triggered automations (AU1.x)

Needs a Windows or Android build that has Automations → New → When: **Device**, one scene, and a light or plug you can switch by hand (its own app or button, not Patchbay).

| # | Step | Expected |
|---|---|---|
| AU1.1 | Make a scene that switches a second light off. Automations → New → When: Device → pick the first light → "Turns on" → pick the scene → Save | The row reads "When <light> turns on · <scene>" |
| AU1.2 | Start with the first light already on. Close and reopen Patchbay | Nothing runs when Patchbay starts (an already-on light is a baseline, not an event) |
| AU1.3 | Switch the first light off, then on, with its own app or button | A few seconds after "on" the scene runs. Activity shows "Automation: …  Running scene … because <light> turns on". Switching it off did nothing |
| AU1.4 | Switch the first light off and on again within 30 seconds of AU1.3 | Nothing runs. Activity says "Not run: … right after an automation ran, and automations don't start each other" |
| AU1.5 | Wait a minute, switch it off and on again | The scene runs again |
| AU1.6 | Printer (Bambu): make a scene that turns a light on. Automation "print finishes" → that scene. Run a short print | When it finishes the light comes on once, not when Patchbay starts with a finished print showing |
| AU1.7 | TV or Google TV: "starts playing" → a scene. Start a video, pause it, resume it | It runs on the first start; a stalled or buffering video does not run it again |
| AU1.8 | Forget the first light (open it → Forget), then look at Automations | The row says "a removed device" in the attention colour and never runs |
| AU1.9 | Turn the automation's switch off and repeat AU1.3 | Nothing runs |
| AU1.10 | Automations → New → When: Device → pick a light and "Turns on" → Only: **After dark** → Save (set your home location in Settings first) | The row reads "When <light> turns on · only after dark · <scene>" |
| AU1.11 | In daylight, switch that light off and on with its own app or button | Nothing runs. Activity shows "Not run: … but it only runs after dark" |
| AU1.12 | After dark (or make a window with **Between** that includes the current time, for example 00:00 until 23:59), repeat | The scene runs |
| AU1.13 | Make an automation with **Only at home**, turn Away mode on (Automations → Away), trigger it; then turn Away mode off and trigger it again | Away: "Not run: … only runs when you are at home". Home: it runs |

## Everyday use on a phone (EV1.x, 2026-12-23)

| # | Step | Expected |
|---|---|---|
| EV1.1 | Drag sideways on a light that is on | The bar and the percentage follow; the light dims when you let go. Scrolling up and down still scrolls |
| EV1.2 | A room with something on → **Turn off**, then **Undo** | Only that room goes off, then comes back |
| EV1.3 | Settings → App lock → After 15 minutes; leave for 5 minutes and return | No fingerprint asked |
| EV1.4 | Settings → App lock → Only for settings and cameras; close Patchbay fully and open it | Lights work at once; Settings and a camera ask |
| EV1.5 | Settings → Widget and quick tile → pick a light → **Add widget**; tap it on the home screen | The light switches; the widget says so within a few seconds, also when Patchbay was closed |
| EV1.6 | **Add tile**, then tap it in Quick Settings, also from the lock screen | Works; on the lock screen it asks for the phone's own unlock first |
| EV1.7 | Edit a scene: rename it, add a device, save, run it | The old devices keep their saved levels |
| EV1.8 | Turn off a device's power at the wall, then tap its tile | A message at the bottom with **Try again** |
| EV1.9 | Remove a device, then **Undo** | It is back, still paired |
| EV1.10 | Turn the phone on its side; then set Android's text to its largest size | Nothing is cut off or unreachable |
| EV1.11 | TalkBack on: switch and dim a light from its tile | It reads the name and state; "Dimmer" and "Brighter" are in its actions |

## Finding devices (FD1.x, 2026-12-23)

The first search on a real phone found the printer, the Google speakers and the Kasa plugs, and nothing else. Searches asked once; now they ask three times.

| # | Step | Expected |
|---|---|---|
| FD1.1 | TVs on, then **Scan** | Takes about 5 seconds. LG TVs, Google TVs and the ecobee appear |
| FD1.2 | Turn on LAN Control for a Govee light, then **Scan** | The light appears |
| FD1.3 | **Missing a device?** | Names each kind that wasn't found |
| FD1.4 | Add a Govee light or an LG TV by its IP address | It appears as a tile; a later scan doesn't add it twice |
| FD1.9 | Leave home with background watching on, come back an hour later and open the app | No "stopped answering" alerts while away; within about two seconds of opening, tiles show their real state |
| FD1.10 | Put your lights in rooms with **Choose rooms**, then tap a room's name | All its lights switch, dim and change white together; a light switched off at the wall doesn't hold the others up |
| FD1.11 | Set a Lepro light to a colour, then dim it | The colour gets darker, and picking another colour keeps the brightness |
| FD1.12 | Add a room to the widget (Settings → Widget and quick tile); tap it the next morning | It switches the right way, whatever happened overnight |
| FD1.13 | Pair the ecobee (it must be out of Apple Home), with its room sensor | Its page lists each room with its temperature and whether someone is there |
| FD1.14 | Automation: when someone is in a room, run a scene; walk in after it was empty | The scene runs once, and Activity says why |
| FD1.15 | During a print with more than one filament loaded, open the printer | The slot marked IN USE and the left and right nozzle temperatures match the printer's own screen; the end time is in your own time |
| FD1.16 | On a light that is on: **Turn off in** 15 min, leave Patchbay open | It turns off then, and Activity says so |
| FD1.17 | Uninstall, install a newer build, **Restore a backup** on its first screen, choose the file, **Start Patchbay again** | Everything is back without pairing again |
| FD1.18 | Play something on a Nest speaker, pause it, let it end | Title and artist stay while paused; the tile never says "No reply" when it ends |
| FD1.19 | Turn an LG TV off from Patchbay, and on again an hour later | No error either time |
| FD1.20 | If you have a TP-Link strip, double plug or dimmer: scan | Each outlet is its own tile with the name from the Kasa app; a dimmer dims |
| FD1.21 | LG TV: pair it, open its page, press Home, the arrows and OK, then open an app | The TV follows each press at once; the tile says which app or input is in front. If there are no arrows, send the report: that TV refused them |
| FD1.22 | H2D: switch on "LAN Only Liveview" in the printer's settings, then **Watch the print** on its page | A picture within a few seconds. If it says "presented a different key", send that sentence: the camera has a key of its own and needs a small change |
| FD1.23 | A TP-Link plug that measures (KP115, KP125, HS110, EP25, HS300) with something on | Watts on the tile and its page, close to what the Kasa app says |
| FD1.24 | After the first search, tap **Pair them** | Each device in turn: what to have ready, the pairing, its name and room, then the next one. **Skip** leaves one for later |
| FD1.25 | Pick a room for a TV | The name becomes "Bedroom TV" by itself, and the line below the title says its real model |
| FD1.26 | Try to switch something that has no power | A plain sentence with what to check, never "TLS ... failed" or the like. If you see one, send a photo of it |
| FD1.6 | Lepro lights set up in the LampUX, Smart Life or Tuya app: **Scan** | Each appears as "Tuya device" within about 8 seconds; with its local key it becomes a light. Lights from the newer Lepro app don't appear |
| FD1.8 | With two or more "Tuya device" tiles waiting: copy the key list, **Paste keys** | All of them become lights with their names; the clipboard is empty afterwards |
| FD1.7 | Settings → Screenshots → allow; take one of Home, one with a pairing sheet open, one of a camera page | Home is visible; the other two are blocked or black |
| FD1.5 | If something is still missing: Settings → Something not working? → share the report | The report says how many scans were sent and answered |

## Algorithm self-check (X1)

| ID | Do this | Expect |
|---|---|---|
| X1 | On the phone, Settings → Diagnostics → Copy diagnostics, and read the "Crypto" lines | Each algorithm Patchbay uses (ChaCha20-Poly1305, AES-GCM, AES-ECB, PBKDF2, HMAC, SHA, RSA signatures, PKCS12) says "ok". Any that says MISSING explains a feature that cannot work on that phone |
