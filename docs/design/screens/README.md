# Design screenshots (goldens)

These PNGs are rendered by `ui/src/desktopTest/.../ScreenshotTest.kt`. Every one is a screen of the live app, shown with test devices or with the demo home, which
uses the same screens (ADR 0021; the old floor-plan demo is gone).

| Screens | What they show |
|---|---|
| `live_*`, `demo_*` | The home screen: phone, desktop, landscape, tablet, and Android's largest text |
| `firstrun_*`, `nothingfound_*`, `pairing_*`, `setup_*` | Someone new: before and after the first search, pairing, naming and placing |
| `light_*`, `thermostat_*`, `printer_*`, `tv_*` | Device pages |
| `automations_*`, `automation_edit_*`, `scene_edit_*`, `activity_*`, `network_*`, `settings_*` | The other pages, some also at the largest text |
| `designsystem_*` | Colours, type and components in each theme |

**Last re-recorded 2026-12-23** locally. The `:ui:desktopTest` run in CI compares every render with these and fails on drift (ADR 0006).

When you change the UI on purpose, re-record and review the images before committing them. In CI, run the
`verification-bootstrap` workflow and decode the PNGs from its log (see `docs/HANDOFF.md`), or locally:

```bash
./gradlew :ui:recordScreens
```
