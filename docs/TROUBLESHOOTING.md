# Troubleshooting: a device doesn't show up

Open **Home → Missing a device?**: it shows what each system that found nothing needs. If it still doesn't work, **Settings → Something not working?** makes a redacted report to share or copy.

## Govee lights are never found (Windows)

Govee lights answer on UDP port **4002**, which Windows Firewall blocks by default for new programs.

1. In the Govee Home app, turn on **LAN Control** for each light (Settings → LAN Control). Not every model has it.
2. Make your Wi-Fi a **Private** network: Settings → Network & internet → Wi-Fi → your network → **Private network**. A new Wi-Fi is often "Public", and the firewall prompt's "Private networks" choice then doesn't apply.
3. Allow Patchbay through the firewall. The first time Patchbay listens, Windows asks; choose **Private networks**. If you dismissed it, open *Windows Security → Firewall & network protection → Allow an app through firewall* and tick Patchbay for Private. Or, in an **administrator** PowerShell, allow just that port:

   ```powershell
   New-NetFirewallRule -DisplayName "Patchbay Govee" -Direction Inbound -Protocol UDP -LocalPort 4002 -Profile Private -Action Allow
   ```
4. Scan again. If the Network tab still says none found, a VPN or a guest/"AP isolation" Wi-Fi may be in the way: the phone, PC and lights must be on the same normal network.

## Something wasn't found by the search

1. Search again with the device switched on, and the phone or PC on the same Wi-Fi (not a guest network, no VPN).
2. **Home → Missing a device?** names every kind that wasn't found and what it needs.
3. Govee lights and LG TVs can be added by their IP address there (your router's device list shows it). That works where a router doesn't pass searches on.
4. Cameras never announce themselves and are always added by address.

## A Kasa plug is missing

Use **Home → Missing a device? → Add by address → TP-Link Kasa plug** with its IP. It will appear, or say it has newer firmware (needs a TP-Link login, not supported yet), or that nothing answered at that address.

## The TV or printer shows "Tap to pair"

That's normal: tap it. The TV asks you to confirm a fingerprint and then to accept a prompt on the TV with its remote. The printer asks you to confirm a fingerprint and then for its 8-character access code (printer screen → Settings → LAN Only Mode). Cancelling is fine and leaves nothing behind.

## Cameras never appear in a scan

They don't announce themselves. Use **Add by address** (Home → Missing a device?).

## Lepro or other Tuya lights are missing

- Lights set up in the **LampUX**, **Smart Life** or **Tuya** app appear as "Tuya device" and then need their local key (`docs/TUYA_KEYS.md`). Switch them on at the wall first.
- Lights set up in the newer **Lepro** app only listen to Lepro's cloud, so Patchbay can't control them.
- On Windows the firewall must let them in, as for Govee above, on UDP ports **6666, 6667 and 7000**. Adding by address works without that.
