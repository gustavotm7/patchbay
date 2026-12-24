# Checked against recordings of real devices

Simulators only know what we thought of. Other projects publish what real devices said; reading those finds the rest. Checked on 2026-12-24. The recordings stay with their projects: nothing is
downloaded by the build, and what they taught is in ordinary tests with made-up values.

| Devices | Recordings | Result |
|---|---|---|
| ecobee3, ecobee3 lite, EB-STATE5/501, with and without room sensors | Home Assistant, `tests/components/homekit_controller/fixtures` (Apache-2.0) | **Found:** room sensors have accessory numbers beyond 32 bits, so the whole list was refused; old sensors report motion only; names end in "Occupancy". All four are read now, with each sensor's temperature |
| 14 Bambu printers, the H2D included | ha-bambulab, `pybambu/mock_data` | **Found:** left and right nozzle swapped; the wrong AMS slot shown as in use with more than one AMS or an external spool; AMS HT misnamed; reports exactly as deep as our limit. All 14 are read as that project reads them |
| 95 Kasa devices | python-kasa, `tests/fixtures/iot` | All 65 plugs, switches, dimmers and strips are read, each outlet, brightness and power reading included; the 30 bulbs are refused as intended |
| Lepro LampUX ceiling light, Lampux bedside lamp | make-all/tuya-local, `devices/rgbcw_lightbulb*.yaml` (descriptions, not recordings) | Tuya devices, with the two layouts and ranges Patchbay has |
| 1,820 Tuya device types | make-all/tuya-local, `devices/*.yaml` | **Found:** a fireplace, two alarms and an energy meter would have been taken for lights and written to. With the stricter rule none is; a device that isn't clearly a light stays read-only |
| LG webOS | aiowebostv, its client and tests | **Found:** a set may accept a known key without repeating it (Patchbay then never reconnected), and may hang up instead of answering when it is switched off (Patchbay called that a failure). Both volume formats are read |
| Chromecast, Nest speakers | pychromecast, its client | **Found:** updates carry only what changed (the title vanished after a pause), and an app's goodbye is not the device's (Patchbay dropped the whole connection). A second message within a quarter of a second was lost, usually "now playing" |
| LG remote keys and apps | aiowebostv | Written from it: the key connection, its message format, the app list and the 8 MB it allows for one message |
| Bambu camera | ha-bambulab, its camera and 14 recordings | The address and login; it switches certificate checks off, Patchbay does not (ADR 0025) |
| Google TV remote | androidtvremote2, its client | The same messages |

To run them again, give the folders to `RecordingsTest` and `HapCodecTest`:

```bash
PATCHBAY_BAMBU_RECORDINGS=… PATCHBAY_KASA_RECORDINGS=… PATCHBAY_HAP_FIXTURES=… ./gradlew -Ppatchbay.jvmOnly=true :core:jvmTest --tests '*Recordings*' --tests '*HapCodec*'
```
