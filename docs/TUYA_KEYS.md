# Getting a Tuya local key (for Lepro and other Tuya-based bulbs)

Patchbay never contacts Tuya (ADR 0007). The one thing it can't learn from the bulb is its **local key**, which Tuya only hands out through its
cloud. You fetch it once, yourself, outside Patchbay, then type it in. These steps are from community guides and change over time; if a screen
differs, the tool named below (`tinytuya`) has maintained instructions.

## First: can your light work with Patchbay?

- Set up in the **LampUX**, **Smart Life** or **Tuya** app: it should, with the key below (LampUX lights move to Smart Life first). Press **Scan** in Patchbay; it appears as "Tuya device".
- Set up in the newer **Lepro** app: no. Those lights only listen to Lepro's cloud, and Patchbay never uses a vendor cloud.

## What you need

The **local key**, exactly 16 characters, one for each light. If Patchbay found the light by itself, that is all. To add one by address you also need its
**device ID** (20 to 24 letters and numbers) and its IP address. Protocols 3.3, 3.4 and 3.5 all work; Patchbay finds out which.

## The short way: one QR code, one paste

**Try one light first.** Scan in Patchbay before anything else: if the light shows up as "Tuya device", it speaks the right protocol.

1. **Move the light to the Smart Life app** (or Tuya Smart), with a real account, not a guest one. Remove it from LampUX, reset it, add it to Smart Life. It loses its LampUX
   schedules, and leaves Google Home until Smart Life is linked there. No source was found saying the sign-in below accepts LampUX accounts.
2. **Get the keys** on a computer with a tool that signs in by QR code. No developer account. Any tool works that gives a JSON list with `id`, `key` or `local_key`, and `name`: for example
   [tuya-local-key](https://github.com/vineetchoudhary/tuya-local-key) (`--json`), or the `devices.json` from tinytuya below. You sign in to Tuya on your own computer; Patchbay is not involved.
3. **Copy the whole list** and get it onto the phone's clipboard. Then in Patchbay: **Scan → Paste keys**. Every light that was found is paired and gets the name it has in the list.

The keys are cleared from the clipboard once every one has been used. Delete any file a tool leaves behind: it holds the keys.

## The longer way: tinytuya and a developer account

Checked against tinytuya's own instructions on 2026-12-23. Not yet tried on Lepro lights. **Do one light first**, start to finish, before moving the rest.

1. **Scan in Patchbay before anything else.** If the light appears as "Tuya device", it speaks the right protocol. If not, stop here.
2. **Move that light to the Smart Life app.** Tuya's website links Smart Life and Tuya Smart accounts; no source was found saying it accepts LampUX ones. Make a real account
   (a guest account gets deleted), remove the light from LampUX, reset it and add it to Smart Life. This drops it from LampUX, with its schedules there, and from Google Home
   until Smart Life is linked in Google Home. Do it *before* fetching the key: adding a light again changes its key.
3. **Make a project** at https://iot.tuya.com: create a developer account, then Cloud → Create Cloud Project, with the data center for your region. Under **Service API**, check that
   **IoT Core** and **Authorization** are there. The IoT Core trial is free and runs out after a month; the keys keep working.
4. **Link the account:** the project → Devices → Link Tuya App Account → Add App Account, then scan the QR code with Smart Life (Me tab, scan button at the top right). No devices
   listed? The project is in the wrong data center.
5. **On a computer with Python:** `python -m pip install tinytuya`, then `python -m tinytuya wizard`. It asks for the project's Access ID, Access Secret and region, and prints each
   light with its **key**.
6. The wizard leaves `devices.json`, `tinytuya.json` and `tuya-raw.json` in that folder, with the keys and the secret in them. Delete them when done, and don't send them to anyone.

## One light at a time

Tap the "Tuya device" tile → type or paste its local key. Patchbay reads the light and recognises its type.

If the scan doesn't show it: Home → Missing a device? → **Add by address** → "Tuya bulb" → choose **Bulb (standard)** → the IP and the device ID → Add → open it → **Pair** → paste
the local key. If power isn't detected, try **Bulb (older)**. Neither choice is risky: Patchbay only writes power, brightness, colour
temperature and colour data points.

## If it doesn't work

- "didn't accept the local key": the key or device ID is wrong, or the bulb was re-added to the app after you fetched them.
- Only one connection works at a time on many bulbs; close other apps or integrations talking to the same bulb.


## Robot vacuum (Lefant LS1 and similar): read-only "learn" mode

A vacuum's start/pause/dock data points differ per model and firmware, and a wrong write moves a motor, so Patchbay does not guess them.
Add it as **Robot vacuum or other (read-only: shows its data points)**: Add by address, the vacuum's LAN IP, its device ID (for the Lefant LS1 the
"serial number" in the app is the Tuya device ID, e.g. `ebf0123456789abcd0fasi`), then Pair with the local key (steps above). Patchbay lists every data point
the vacuum reports (status, battery, mode, ...) and sends it nothing. Press **Copy data points** and send them to me together with what the vacuum was doing
(docked, cleaning, paused); with that I build the real start/pause/dock profile.
Patchbay finds out which protocol the device speaks (3.3, 3.4 or 3.5) when you pair, by trying each. If pairing says the device "answered the connection but not with the protocol and local key you gave", the local key is the usual cause: it changes whenever the device is removed from the Tuya app and added again, so fetch it again.
