# Checked against recordings of real devices

Simulators only know what we thought of. Other projects publish what real devices said; reading those finds the rest. Checked on 2026-12-24. The recordings stay with their projects: nothing is
downloaded by the build, and what they taught is in ordinary tests with made-up values.

| Devices | Recordings | Result |
|---|---|---|
| ecobee3, ecobee3 lite, EB-STATE5/501, with and without room sensors | Home Assistant, `tests/components/homekit_controller/fixtures` (Apache-2.0) | **Found:** room sensors have accessory numbers beyond 32 bits, so the whole list was refused; old sensors report motion only; names end in "Occupancy". All four are read now, with each sensor's temperature |
| 14 Bambu printers, the H2D included | ha-bambulab, `pybambu/mock_data` | **Found:** left and right nozzle swapped; the wrong AMS slot shown as in use with more than one AMS or an external spool; AMS HT misnamed; reports exactly as deep as our limit. All 14 are read as that project reads them |
| 90 Kasa devices | python-kasa, `tests/fixtures/iot` | All 51 single plugs and switches are read; strips and bulbs are refused as intended |
| Lepro LampUX ceiling light, Lampux bedside lamp | make-all/tuya-local, `devices/rgbcw_lightbulb*.yaml` (descriptions, not recordings) | Tuya devices, with the two layouts and ranges Patchbay has |
| 1,820 Tuya device types | make-all/tuya-local, `devices/*.yaml` | **Found:** a fireplace, two alarms and an energy meter would have been taken for lights and written to. With the stricter rule none is; a device that isn't clearly a light stays read-only |
| LG webOS | aiowebostv, its tests | Both volume formats are read |

To run them again, give the folders to `RecordingsTest` and `HapCodecTest`:

```bash
PATCHBAY_BAMBU_RECORDINGS=… PATCHBAY_KASA_RECORDINGS=… PATCHBAY_HAP_FIXTURES=… ./gradlew -Ppatchbay.jvmOnly=true :core:jvmTest --tests '*Recordings*' --tests '*HapCodec*'
```
