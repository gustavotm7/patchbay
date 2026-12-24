# 0024 — Room sensors and temperatures start automations; things turn themselves off

Status: Accepted (extends ADR 0014 and 0017; local only, no new permission or dependency) · Date: 2026-12-24

## Decisions

- **Four new triggers,** offered only for devices that report them: someone or nobody in a room (an ecobee room sensor or the thermostat itself), and warmer or colder than a limit between 5 and 35 °C
  (the thermostat's own thermometer or a room sensor's). The saved form gained two optional fields; an older version drops such an automation rather than misreading it.
- **A limit counts once per crossing.** After it is passed, the temperature must go back half a degree before it counts again. A first reading is where things stand, not a crossing, so
  opening Patchbay in a warm house starts nothing. Coming home to a house that got warm meanwhile does.
- **A presence reading is news only if it follows another one.** After more than ten minutes away or asleep the next reading is a fresh start (ADR 0023).
- **The 30-second rule of ADR 0014 doesn't apply to these.** It keeps a scene's own changes from starting more scenes; a scene doesn't put people in rooms or warm them in seconds. The cap of six
  runs in ten minutes still does.
- **"Turn off in" 15, 30 or 60 minutes** for a light, plug, TV or a room's lights. Saved, so closing Patchbay in between is fine, but like automations it needs Patchbay to be running when the time
  comes; the screen says so. Up to 30 minutes late it still happens, later it is dropped and Activity says so. Switching the device off from Patchbay ends its timer.

## Consequences

- With one of these automations on, background polling stays at its normal pace (ADR 0023).
- Room sensors report "nobody" long after the last person left; that is the sensor, and the editor says so.
- A timer on a phone that isn't watching in the background runs only while Patchbay is open. Scheduling with Android would run without the app, but the database is locked with the phone.
