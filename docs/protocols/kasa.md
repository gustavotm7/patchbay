# TP-Link Kasa plugs and switches

Tier **L** (local) on older firmware; newer firmware is **LS-with-account** and is not supported yet.

## Transport

- **Legacy protocol:** JSON on TCP 9999 and UDP 9999.
  - TCP frame: 4-byte big-endian length, then the JSON obfuscated with an XOR autokey stream, initial key 171
    (each output byte becomes the next key byte). UDP datagrams carry the same stream with no length prefix.
  - This is obfuscation, not encryption, and there is no authentication. Anyone on the LAN can switch the plug.
- **Discovery:** UDP broadcast of the scrambled `{"system":{"get_sysinfo":{}}}` to 255.255.255.255:9999. Every plug answers
  the sender's address and port with its sysinfo.
- **KLAP (newer firmware):** HTTP on port 80 with a handshake keyed from the owner's TP-Link **cloud account** credentials.
  Plugs that have only ever been set up this way don't answer on 9999. Supporting KLAP means storing a hash of the
  TP-Link login on the device. That touches invariant 3 and needs an ADR; until then such plugs are not found by the Kasa
  adapter and show up in the census as unidentified or "TP-Link".

## Messages used

| Purpose | Request | Reply |
|---|---|---|
| Identity and state | `{"system":{"get_sysinfo":{}}}` | `{"system":{"get_sysinfo":{"err_code":0,"model":…,"type":"IOT.SMARTPLUGSWITCH","alias":…,"relay_state":0|1,"deviceId":…,"sw_ver":…}}}` |
| Switch | `{"system":{"set_relay_state":{"state":0|1}}}` | `{"system":{"set_relay_state":{"err_code":0}}}` |
| Switch one outlet of a strip | the same with `"context":{"child_ids":["<id>"]}` in front | the same |
| Dim | `{"smartlife.iot.dimmer":{"set_brightness":{"brightness":1-100}}}` | `{"smartlife.iot.dimmer":{"set_brightness":{"err_code":0}}}` |
| Power now (plugs whose `feature` has `ENE`) | `{"emeter":{"get_realtime":{}}}`, with the same `context` for an outlet | `power_mw` and `total_wh` on newer plugs, `power` (W) and `total` (kWh) on the first ones |

Power is asked for every 10 seconds and right after switching, never from a plug that doesn't measure, and no more after two failures in a row.
A strip or double plug has no `relay_state`; it lists its outlets in `children` (`id`, `alias`, `state`). A dimmer adds `brightness`, which it keeps while off.

## Scope

- Accepted: plugs, switches, dimmers and strips (`type` = `IOT.SMARTPLUGSWITCH`). Each outlet of a strip (at most 8) is its own plug, known by its
  place in the strip; its tiles share one answer. A dimmer is a light with power and brightness.
- Skipped: bulbs and light strips (a different message set). They answer discovery and are ignored, not treated as malformed.
- Not used: energy history by day and month, schedules, countdown rules, cloud binding, firmware update, Wi-Fi settings.

## Trust

- The device address is the network source address; the `deviceId` in the payload is only an identifier (40 hex characters,
  or the MAC as a fallback).
- Parser: replies are size-capped at 4096 bytes, JSON-bounded, `relay_state` must be the integer 0 or 1, and text fields
  are length-bounded. Out-of-spec replies are rejected, never clamped.

## Sources

- Public reverse-engineering write-ups of the 9999 protocol (the XOR autokey scheme) and the `python-kasa` documentation,
  which describes legacy versus KLAP devices and notes that KLAP devices need TP-Link account credentials. No code was copied.
