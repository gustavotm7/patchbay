# Plan: from "works in my home" to a Play Store beta with real people

Written 2026-12-23. The earlier plan is `docs/archive/PLAN-2026-11.md`.
Starting point: the owner reports that everything tried so far worked and that it now needs iterations. Which devices, and whether on Windows
or the phone, isn't recorded yet (question 1 below).

## The bet

> Someone who has never met us installs Patchbay on their Android phone and controls one of their own devices **within five minutes, without help**.

If that holds for most testers, the MVP works. Everything in this plan either makes it more likely or measures it. Everything else waits.

## Where the app stands (evaluation, 2026-12-23)

| Area | Now | Why |
|---|---|---|
| Device engine and privacy | Strong | Nine systems, checked against independent implementations; LAN-only enforced in code and in the compiled app |
| Build and tests | Strong | 558 tests, nine CI jobs, signed dependencies, both apps started in CI |
| Phone app for the owner | Good | Clear tiles, fast switching, honest states |
| Phone app for a stranger | **Was weak, being fixed** | See "Found and fixed" |
| Device coverage for strangers | **The main product risk** | Newer TP-Link plugs (KLAP) and Tuya without a developer account don't work; many homes will own neither a Govee light nor an LG TV |
| Ready for a store | Not yet | No signed build, store listing, privacy policy, licence notices or support address |

### Found and fixed on 2026-12-23 (milestone 1)

- Android's Back button left the app from any page. It now closes the page, the pairing step or the tab first.
- The network permission was demanded at launch with no reason given, and a refusal left the app silently finding nothing. It is now asked for
  when you tap **Find my devices**, and a refusal or missing Wi-Fi is explained with a way out.
- Pairing opened at the top of the list, out of sight if you tapped a tile further down, and couldn't be cancelled while waiting.
- An orange warning named every brand you *don't* own, after every scan. Those hints moved under **Missing a device?**
- The text cursor was black on a black background; times needed a colon that number keyboards don't have; "Anna's lamp" wasn't an allowed name.
- The phone talked about a "tray", mDNS and files in our docs folder; alerts had a blank icon in the status bar.
- Testers can now send the diagnostics report through the share sheet.
- The desktop app showed the demo's name and its fixed 19:30 clock over the real home.
- Code: one name rule instead of six, one text field instead of fourteen, one copy each of pairing, headers and copy buttons, and 394 inline
  package names turned into imports.
- CI had only ever started the debug build. It now starts the minified release build too, which is what people install.

### Everyday polish (milestone 1b, 2026-12-23)

- **Speed:** drag a lit tile to dim it; switch off one room; choose when the lock asks again; a widget and a Quick Settings tile.
- **Changing your mind:** scenes and automations can be edited; automations are made in three steps without typing sunset formulas; a device is named and
  placed as soon as it is found or paired; the town is picked from a list.
- **Feedback:** messages at the bottom with Try again or Undo, for a failed command, all off and removal.
- **Less clutter:** three tabs instead of five, settings as short pages that say how they are set, a volume slider, buttons that repeat while held.
- **Finish:** landscape, tablet and double-size text; screen reader labels and actions; the demo is the real app.

### While the owner is away (milestone 1c, done 2026-12-24; ADR 0023)

The owner can't test for a while and asked for as much improvement as possible, in line with the original goal: one app that controls this home directly, instantly and
privately. So this list has only what can be proven without the real devices, ordered by how often it would be felt.

| # | What | Why it matters in this home | Proven by |
|---|---|---|---|
| A | **Right the moment you open it.** Ask every device again at once when the app comes to the front, Wi-Fi returns, or the phone or laptop slept | A device that stopped answering was retried after up to 60 seconds, so the app said "Offline" when you had just walked in | Simulator tests with real waiting times |
| B | **Quiet when it should be.** Off Wi-Fi: no alerts, no searching, no wall of warnings. Devices that drop together are one message. Slower polling in the background | One alert for each device whenever you left home; every device polled every 5 seconds all day | Simulator tests, alert counts |
| C | **Whole rooms of lights.** A room page (on, off, brightness, white for every light), many devices placed at once, scenes that switch every light at the same time | Many Lepro lights; rooms could only be switched off, and scenes went light by light | Behaviour tests, renders, timing test |
| D | **Hard to break.** Every simulator at once, dropping, moving and lying; plus a critical re-read of this week's changes | Nothing here has had real wear yet | A chaos test in CI |
| E | **Finish.** Open-source licences in About, records brought up to date, one build to install | One install instead of five | CI |

Found and fixed on the way: a coloured Tuya light could not be dimmed and jumped to full brightness when its colour changed; a widget tap after a night asleep could switch a light the wrong way;
a restarted Chromecast connection could be closed by the one before it, and dropped ones were left open; a forged broadcast could move a working light to a wrong address.

Left alone on purpose: peer sync, ESPHome and newer TP-Link plugs (large, and nothing here needs them yet), anything that needs a new permission, a dependency or a privacy
decision, and the key helper (it signs in to Tuya).

### Second round (milestone 1d, done 2026-12-24; ADR 0024)

| # | What | Why it matters in this home | Proven by |
|---|---|---|---|
| F | **The other half of the chaos test:** LG TV, ecobee, Google TV remote, cameras, Govee | The first half found real bugs in the systems it covered | The same rules: everything recovers, nothing leaks |
| G | **Automations from the thermostat and its room sensors:** someone or nobody in a room, warmer or colder than | The ecobee and its sensor could only be read, not used | Simulator and behaviour tests |
| H | **Turn off in 15, 30 or 60 minutes** for a light, plug, TV or room | The most common thing a phone is reached for at night | Clock-driven tests |
| I | Records, CI, one build | | CI |

The most useful step wasn't planned: reading what **real devices** said, from recordings other projects publish (`docs/protocols/recordings.md`). It showed that an ecobee with a room sensor would not have
worked at all, and that an H2D would have shown its nozzles swapped and the wrong filament in use. Do this first for every new system.

### Third round (milestone 1e, done 2026-12-24)

| # | What | Why it matters in this home |
|---|---|---|
| J | **What Patchbay sends and expects, compared with the reference clients** for LG TVs, Cast and Google TV | Four faults with TVs and speakers that no simulator showed (`docs/protocols/recordings.md`) |
| K | **Backup as a file, restore from the first screen** | Every new build means uninstalling the last one, until there is a fixed debug key (`docs/RELEASE.md`, E4) |
| L | **TP-Link strips and dimmers** | "Smart outlets" often come in twos, threes and sixes |

### Fourth round (milestone 1f, done 2026-12-24)

| # | What | Why it matters in this home |
|---|---|---|
| N | **The phone as a full LG remote:** arrows, OK, Back, Home, the TV's apps, and what is in front | Several LG TVs; volume and inputs alone never replaced the remote |
| O | **Watch the print** from the H2D's own camera (ADR 0025) | The one thing the Bambu app was still needed for at home |
| P | **Watts** for TP-Link plugs that measure | "Is it still on, and doing something?" |

### Fifth round (milestone 1g, done 2026-12-26): a dress rehearsal

`DressRehearsalTest` drives the real phone screens over the real engine against fourteen simulated devices like this home's: find, pair, name, place, paste keys, use, restart, and an evening
of mistakes. Parts that had all passed their own tests did not fit together. A critical re-read of rounds three and four added the last three rows:

| Found | Now |
|---|---|
| After a search, "Set up" asked for the rooms of devices that weren't paired yet | Pairing first, one device after the other, each with its name and room; rooms for the rest afterwards |
| A refused key was reported for "Tuya device 3" | By the light's name in the pasted list, and apart from the good news |
| Two TVs were "LG webOS TV" and "LG webOS TV 2" | Their model, and "Bedroom TV" once you pick the room |
| Errors read like log lines ("TLS to 192.168.1.20:3001 failed") | Advice; the original stays in the report |
| The thermostat showed a dead "Cool to" while heating | Only what applies |
| Mute, a new app or a new input on a TV showed only after up to five seconds | At once; the next reading confirms it |
| Several taps after a dropped connection opened one connection each to a TV | They share one |
| A backup interrupted halfway could leave an empty file that looks like a backup | The file is finished or removed |

Run it with `PATCHBAY_REHEARSAL=<folder>` for a picture of every step.

## Scope of the MVP

**In:** the Android phone app; Govee lights, TP-Link Kasa plugs, LG TVs, Chromecast and Google TV, Bambu printers, ecobee; rooms, scenes, all off,
favourites, simple automations, app lock, backup, diagnostics.

**In, but not advertised:** Tuya bulbs and RTSP cameras. Cameras need an address, and Tuya needs a key from a developer site. They stay under "Missing a device?".

**Out until the beta answers its question:** the Windows app for testers (it stays yours), peer sync, the hub, widgets, ESPHome, Matter, vacuum
controls, new automation kinds.

## Milestones

| # | Milestone | Who | Done when |
|---|---|---|---|
| 1 | **First five minutes** | Claude | Done 2026-12-23: behaviour tests, new design renders, CI |
| 1b | **Everyday polish** | Claude | Done 2026-12-23: the owner's usability list (see "Everyday polish" below), tests, CI |
| 2 | **Your phone pass** (45 minutes) | You | The ten steps in `HARDWARE_TEST.md` pass on your phone; the shared report is back |
| 3 | **Fixes from it** | Claude | Every failed step reproduced in a simulator, fixed and passed by you |
| 4 | **Ready for strangers** | Both | The list below is ticked |
| 5 | **Three friendly homes** | You | Three people you know install it while you watch and say nothing. Fix what stops them |
| 6 | **Closed test on Play**, 14 days | You invite, Claude fixes | At least 12 testers opted in throughout; one build a week |
| 7 | **Decide** | You | Compare with the measures below: open it up, narrow it, or stop |

Milestones 2, 5 and 6 need people and calendar time; they set the pace, not the coding.

### Milestone 4 checklist

- [x] A demo that is the real app with pretend devices.
- [ ] KLAP for newer TP-Link plugs, **if** milestone 2 or 5 meets one. It needs the TP-Link account's credentials typed once and used only on the LAN, so it needs an ADR and your approval.
- [ ] A welcome list "Which of these do you own?" that sets expectations before the first search.
- [x] Licences: everything shipped is credited in About with its licence text, and a test keeps the list in step with `DEPENDENCIES.md`.
- [ ] Privacy policy page, support address, store text and screenshots. The privacy form should be short: nothing is collected.
- [ ] Your signing key and an upload build (`docs/RELEASE.md`); CI already produces the bundle.
- [ ] Decide whether background watching ships in the first store build (Google reviews that service type case by case).
- [ ] TalkBack pass on a real phone (labels and actions are in and tested; nobody has listened to it yet). Large text is rendered and checked.

### Store facts that shape the schedule (checked 2026-12-23; confirm in the Play Console)

- Personal developer accounts created after 13 November 2023 need a closed test with at least 12 testers, opted in for 14 days in a row, before production.
  Invite about 20, so drop-outs don't restart the clock.
- Google asks apps to declare why they need the local network permission and why a device picker isn't enough. Finding every device at home is Patchbay's core purpose.

## How we'll know (no analytics; that is the product)

Each tester answers five questions and may share a report from Settings:

| Measure | Good enough |
|---|---|
| Controlled a device within five minutes, alone | 8 of 12 |
| Found at least one supported device on the first search | 9 of 12 |
| Still opening it in week two | 6 of 12 |
| Crashes or "it stopped working" | 0 open at the end |
| Would miss it if it went away | 5 of 12 |

Fewer than half on the first line means device coverage or onboarding is wrong: fix that before inviting anyone else.

## How we work

1. **One milestone at a time,** each with a "done when" that a person or a test can check.
2. **Real use decides what is next,** not the backlog. A report from a real home beats any idea in this file.
3. **Reproduce, then fix.** A failure on a device goes into its simulator as a failing test first.
4. **Prove it on a trial branch,** then move it to the work branch when every CI job is green. Testers only get builds CI has started.
5. **Small releases, weekly at most,** so a tester's report maps to one change.
6. **You approve** anything that touches a privacy rule, a new dependency, signing or publishing.

## Questions for you

1. Which devices worked in your test, and was it on Windows or the phone?
2. Screenshots are blocked across the whole app (your earlier choice). Testers can't send any. Block only the pairing and camera screens during the beta?
3. Who are the three friendly homes, and which devices do they own?
4. Do you already have a Play developer account, and is it personal or an organisation?
5. Still open from before: make the repository private, merge to `main`, and the Cast part of ADR 0019 (`docs/READ_FIRST.md`).
