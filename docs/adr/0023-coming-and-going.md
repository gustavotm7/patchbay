# 0023 — Coming and going: when devices are asked, and when Patchbay stays quiet

Status: Accepted (within the owner's brief: rate limits, honest states, local only; no new permission or dependency) · Date: 2026-12-24

## Context

Every device was asked how it is every five or so seconds, forever, and one that stopped answering less and less often, up to once a minute (cameras: two). So Patchbay said "Offline" for up to a
minute after coming home, announced every device as lost when the phone left, and kept a phone that watches in the background busy all day. After hours asleep it believed last night's state.

## Decisions

- **One pace for all adapters** (`Pace`). They wait on it instead of on their own timers, so all waits can be ended at once: when the app comes to the front (three times in six seconds, because the
  first question is often lost while a phone's Wi-Fi wakes up).
- **Slower when nobody looks.** With the Android app in the background or the Windows window hidden, devices are asked every 30 seconds, unless an enabled automation waits for a device to do
  something; then nothing changes.
- **Off the network means off.** The Android shell says whether the phone is on Wi-Fi or Ethernet at all (never which one: that needs location access). While it isn't, connections are closed and nothing
  is asked, searched for, announced or sent, and an automation that comes due says it was not run. Two seconds without a network count as leaving, so moving between two access points doesn't.
- **After a gap, nothing is known.** Coming back, or a minute without a heartbeat (a sleeping laptop, an app Android had frozen), restarts every connection. Old values stay on screen marked
  "Connecting", and nothing acts on them: a widget tap waits for the device's own answer. After ten minutes or on another network, a change that happened meanwhile starts no automation; a shorter gap is a phone
  dozing while it watches, and what it missed still counts. A print that finished is always announced.
- **Offline is announced once and together.** Only for a device that answered since Patchbay joined this network, only after 15 more seconds of silence, and three or more at once are one message.
- **An answering device stays where it is.** A search that hears it from another address changes nothing, so a TV on both cable and Wi-Fi doesn't jump, and a forged announcement can't move a light away.
- **Many devices at once.** Scenes, All off and rooms talk to up to eight devices side by side, and give up on one that isn't there after its first unanswered command.

## Consequences

- In the background a change made elsewhere can take 30 seconds to appear in Activity.
- On somebody else's Wi-Fi Patchbay still asks its devices' usual addresses. Telling networks apart needs the network's name and so the location permission, which invariant 8 rules out. Devices with a
  pinned key are safe from that; Govee and older Kasa devices have none to begin with.
- Shown by `ComingAndGoingTest`, `RoomLightsTest` and `ChaosTest` (a home where everything fails at random while the phone comes and goes). Battery use on a real phone is not measured.
