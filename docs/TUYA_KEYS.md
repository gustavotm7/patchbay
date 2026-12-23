# Getting a Tuya local key (for Lepro and other Tuya-based bulbs)

Patchbay never contacts Tuya (ADR 0007). The one thing it can't learn from the bulb is its **local key**, which Tuya only hands out through its
cloud. You fetch it once, yourself, outside Patchbay, then type it in. These steps are from community guides and change over time; if a screen
differs, the tool named below (`tinytuya`) has maintained instructions.

## First: can your light work with Patchbay?

- Set up in the **LampUX**, **Smart Life** or **Tuya** app: yes, with the key below. Press **Scan** in Patchbay; it appears as "Tuya device".
- Set up in the newer **Lepro** app: no. Those lights only listen to Lepro's cloud, and Patchbay never uses a vendor cloud.

## What you need

The **local key**, exactly 16 characters, one for each light. If Patchbay found the light by itself, that is all. To add one by address you also need its
**device ID** (20 to 24 letters and numbers) and its IP address. Protocols 3.3, 3.4 and 3.5 all work; Patchbay finds out which.

## Option A: tinytuya wizard (most common)

1. Set the bulb up in its app (LampUX or Smart Life) as normal.
2. Make a free account at the Tuya IoT Platform (iot.tuya.com), create a **Cloud project**, and link your app account to it (the project's
   "Devices" tab → "Link App Account" → scan the QR code with the app).
3. On any computer with Python: `pip install tinytuya`, then `python -m tinytuya wizard`. It asks for the project's Access ID and Secret and
   writes `devices.json` with each device's **id**, **key** (the local key) and **ip**. Run `python -m tinytuya scan` to see each device's
   protocol **version** on your network.
4. Keep the Access Secret private; delete the cloud project afterwards if you like. The local key stays valid until you remove the bulb from
   the app and add it again (then it changes, and you repeat this).

## Then, in Patchbay

Tap the "Tuya device" tile → paste the local key. Patchbay reads the light and recognises its type.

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
