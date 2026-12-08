# Design screenshots (goldens)

These PNGs are rendered by `ui/src/desktopTest/.../ScreenshotTest.kt` from the deterministic demo home.

**What the live app has, and what only the demo shows** (review E6, 2026-12-07):

| Screens | What they show |
|---|---|
| `live_*`, `network_*`, `automations_*`, `activity_*`, `settings_*` | The live app as it is: device tiles grouped by room, the Network screen, automations, Activity, Settings |
| `light_*`, `thermostat_phone_*`, `printer_phone_*` | Device panels; the live app shows the same controls for devices it supports |
| `home_*`, `thermostat_desktop_*`, `printer_desktop_*` | **The demo home only.** The floor plan, the vendor guess from the MAC address ("Espressif (OUI)") and the cloud-only list (Kidde, ThinQ, the eufy lock) exist only for sample data so far. The screens say so in a line under the title |

**Last re-recorded 2026-12-08** locally (the Network screen's supported list, and the demo note on the `home_*`, `thermostat_desktop_*` and `printer_desktop_*` screens); before that **2026-11-12** from the CI render of commit `e7c1fde` (34 PNGs: light, dark and night, phone and desktop, including the live tile screens the Network screen and Settings), after the devices-first layout, the Automations screen and the motion pass (ADR 0009). The
`:ui:desktopTest` run in CI compares every render with these and fails on drift (ADR 0006).

When you change the UI on purpose, re-record and review the images before committing them. In CI, run the
`verification-bootstrap` workflow and decode the PNGs from its log (see `docs/HANDOFF.md`), or locally:

```bash
./gradlew :ui:recordScreens
```


