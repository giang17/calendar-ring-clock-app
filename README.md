# Calendar Ring Clock

![Calendar Ring Clock — your day as a ring on your wrist and your phone. “Nothing is ours, except time.” — Seneca](docs/screenshots/banner.png)

<p>
<a href="https://github.com/giang17/calendar-ring-clock-app/actions/workflows/build.yml"><img src="https://github.com/giang17/calendar-ring-clock-app/actions/workflows/build.yml/badge.svg" alt="Build"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue" alt="License: GPL-3.0"></a>
<img src="https://img.shields.io/badge/Wear%20OS-6%2B-4285F4?logo=wearos&logoColor=white" alt="Wear OS 6+">
<img src="https://img.shields.io/badge/Android-16%2B-3DDC84?logo=android&logoColor=white" alt="Android 16+">
<a href="https://github.com/sponsors/giang17"><img src="https://img.shields.io/badge/sponsor-%E2%9D%A4-db61a2?logo=githubsponsors&logoColor=white" alt="Sponsor"></a>
</p>

A 24-hour ring clock for **Wear OS** and **Android** that shows your day from your calendar:
appointments as arcs around the dial, your shift, and the legs of a trip — walking, bus, tram, train —
with the next step in the centre (“GET OFF 14:31 · CENTRAL STATION”). No account and no internet
permission: the phone app sends your calendar only to your own watch.

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/watch-1-ring-12h-round.png" width="160" alt="Ring of the day, 12 hours"><br><sub>Your day as a ring</sub></td>
    <td align="center"><img src="docs/screenshots/watch-2-trip-1h-round.png" width="160" alt="During a trip, 1 hour"><br><sub>On a trip: the next step</sub></td>
    <td align="center"><img src="docs/screenshots/watch-7-spiral-5-days-round.png" width="160" alt="Spiral of five days"><br><sub>Swipe left: five days as a spiral</sub></td>
    <td align="center"><img src="docs/screenshots/watch-3-watchface-round.png" width="160" alt="Watch face"><br><sub>Watch face</sub></td>
    <td align="center"><img src="docs/screenshots/watch-5-widget-coming-up-round.png" width="160" alt="Widget Coming up"><br><sub>Widget “Coming up”</sub></td>
  </tr>
</table>
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/phone-1-day.png" width="230" alt="Phone: day"><br><sub>Phone: clock and list of the day</sub></td>
    <td align="center"><img src="docs/screenshots/phone-2-trip.png" width="230" alt="Phone: trip"><br><sub>Trip with all legs</sub></td>
    <td align="center"><img src="docs/screenshots/phone-3-settings.png" width="230" alt="Phone: settings"><br><sub>Choose calendars, mark your shift</sub></td>
  </tr>
</table>
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/phone-4-landscape-spiral.png" width="720" alt="Phone in landscape: spiral of five days next to the list of the day"><br><sub>Five days as a spiral: one turn per day, yesterday inside. The colours follow your wallpaper.</sub></td>
  </tr>
</table>

<sub>The screenshots show a made-up day (debug builds only: start the app with <code>--ez showcase true</code>).</sub>

## Get involved

The project is open source and contributions are welcome — you don't need to write code to help.

- 🚌 **Your journey planner is missing?** Open a [New trip source](https://github.com/giang17/calendar-ring-clock-app/issues/new?template=trip_source.yml) issue with an anonymised calendar entry. That is all it takes to get a reader written.
- 🐞 **Found a bug?** [Report it](https://github.com/giang17/calendar-ring-clock-app/issues/new?template=bug_report.yml) with your watch and Wear OS version.
- 💡 **An idea?** [Suggest a feature](https://github.com/giang17/calendar-ring-clock-app/issues/new?template=feature_request.yml).
- 🧑‍💻 **Want to code?** Read [CONTRIBUTING.md](CONTRIBUTING.md) and look for [good first issues](https://github.com/giang17/calendar-ring-clock-app/issues?q=is%3Aopen+label%3A%22good+first+issue%22).
- 🌍 **Speak another language?** Translations are welcome (see [CONTRIBUTING.md](CONTRIBUTING.md#translations)).
- ❤️ **Like it?** Star the repo or [sponsor](https://github.com/sponsors/giang17) the work.

## Trip sources

Trips saved to the calendar by these apps appear with their legs:

| App | Languages of the entry |
|---|---|
| Google Maps | English, German |
| DB Navigator | English, German |
| VRS app | English, German |
| vrs.de (.ics download) | English, German |

Your app or language is not listed? [Open a New trip source issue](https://github.com/giang17/calendar-ring-clock-app/issues/new?template=trip_source.yml).

## Features

- **Watch app:** the ring of your day (tap to switch 24 h, 12 h, 1 h), turn the crown to look ahead,
  appointments and the next step of a trip in the centre, otherwise today's all-day events, in the
  colours of your watch's colour theme.
  Swipe left for the **spiral**: one turn per day from yesterday to three days ahead, so you see the rhythm
  of your shifts at a glance; all-day events such as holidays run as thin lines beneath their day;
  tap to zoom in on three days, then on a single day in four turns of six hours; turn the crown to move it
  a day back or ahead.
  Swipe up for **coming up**: what is running now, the next appointments and the all-day events of today
  and tomorrow, as in the widget; turn the crown to scroll.
- **Watch face** (Watch Face Format) with the rings of your day and the next step of a trip (otherwise
  today's all-day events), on black;
  pick the colour of the frame in the watch face editor.
- **Complications** for any watch face: next appointment, time left of your shift, next step of a trip,
  today's all-day events.
- **Widget "Coming up"**: what is running now, then the next appointments, in the colours of your watch's
  colour theme (Wear OS 7 or later).
- **Live Update** during a trip: the next step stays on the watch, and it vibrates one minute before you
  have to get off (on Wear OS 6 an ordinary ongoing notification). Without a paired watch, the phone app
  shows it instead.
- **Phone app:** the same clock and the list of your day (tap the clock to switch 24 h, 12 h, 1 h; swipe
  to look ahead; SPIRAL shows five days as a spiral: tap the time in the centre to zoom between five days, three
  days and a single day in four turns of six hours, − and + move it a day back or ahead), in
  the colours of your wallpaper; in landscape, the settings open next to the clock. It
  reads the phone's calendars and sends them to your watch.
- **Phone widget** for the home screen: the clock alone when small, with the next appointments when
  wider or larger, in the colours of your wallpaper. It is redrawn every 15 minutes and after each calendar change, so it shows no time
  of day.
- **Trips** saved to the calendar by a journey planner appear with their legs (see [Trip sources](#trip-sources)).
  Times are those saved in the calendar; delays are not shown.
- **Shifts:** mark one calendar as your duty roster.
- Languages: English, German, Vietnamese, Chinese (simplified), Japanese.

## Privacy

The apps have **no internet permission**. The phone app reads the calendars of your phone and sends the
next days only to your own watch, through the Wearable Data Layer of Google Play services. Without the
phone app, the watch reads the calendar extract of the watch itself (about 24 hours). The app changes
nothing in your calendars, except when you tap "SYNC" to turn on syncing for a calendar that Android does
not sync yet.

Appointments and settings are left out of Android's backup and are not copied to a new device. On a new
phone you choose the calendars again.

## Requirements

- Phone with **Android 16** or later and Google Play services.
- Watch with **Wear OS 6** or later (tested on Wear OS 6 and 7, Pixel Watch 5). The widget needs Wear OS 7.
- To build: **Android Studio** 2026.2 or later with its bundled JDK, Android SDK with platform 37.
  Gradle wants a Java 25 toolchain for its daemon and downloads one if needed.

## Install from a release

Download the APKs from the [latest release](https://github.com/giang17/calendar-ring-clock-app/releases/latest):

| File | Install on |
|---|---|
| `calendar-ring-clock-<version>-phone.apk` | phone |
| `calendar-ring-clock-<version>-watch.apk` | watch |
| `calendar-ring-clock-<version>-watchface.apk` | watch (optional) |

**Phone:** open the APK on the phone and allow the installation, or use
`adb install -r calendar-ring-clock-<version>-phone.apk`. To get updates automatically, add this
repository to [Obtainium](https://github.com/ImranR98/Obtainium).

**Watch:** Wear OS has no installer for APK files. Install the watch app (and the watch face) with
`adb` over Wi-Fi as described in [Install your own build](#install-your-own-build), or with an app on the
phone that installs APKs on a Wear OS watch.

Phone app and watch app must come from the **same source** (both from releases, or both built by
you): they need the same signature to talk to each other. To switch, uninstall both first.
Every release lists the SHA-256 of its signing certificate and can be verified with
`sha256sum -c` and `gh attestation verify`.

## Build

```bash
git clone https://github.com/giang17/calendar-ring-clock-app.git
cd calendar-ring-clock-app
./gradlew assembleDebug
```

Or open the folder in Android Studio and build there. The APKs:

| Module | APK | Install on |
|---|---|---|
| `phone` | `phone/build/outputs/apk/debug/phone-debug.apk` | phone |
| `app` | `app/build/outputs/apk/debug/app-debug.apk` | watch |
| `watchface` | `watchface/build/outputs/apk/debug/watchface-debug.apk` | watch (optional) |

Tests of the core modules: `./gradlew :clockface:testDebugUnitTest :calendar:testDebugUnitTest :shared:testDebugUnitTest`.

**Build the phone app and the watch app on the same machine** (or with the same signing key). Phone
and watch only talk to each other through the Data Layer if both apps have the same package name and
the same signature. For a release build, create your own keystore and sign both apps with it.

## Install your own build

You need `adb` (Android SDK platform tools).

**Phone:** turn on developer options and USB debugging, connect the phone, then

```bash
adb install -r phone/build/outputs/apk/debug/phone-debug.apk
```

**Watch:** on the watch, turn on developer options (Settings → System → About, tap the build number
seven times), then Developer options → Wireless debugging. The watch and your computer must be in the same
Wi-Fi network. Pair once with the code shown on the watch ("Pair new device"), then connect:

```bash
adb pair <watch-ip>:<pairing-port>
adb connect <watch-ip>:<port>
adb -s <watch-ip>:<port> install -r app/build/outputs/apk/debug/app-debug.apk
adb -s <watch-ip>:<port> install -r watchface/build/outputs/apk/debug/watchface-debug.apk
```

Open the app on the phone and allow access to the calendar, choose your calendars, then open the app on
the watch. The watch face appears in the watch face picker of the watch ("Calendar Ring Clock").

## Project layout

| Folder | Content |
|---|---|
| `clockface` | core: geometry and drawing of the clock, knows nothing about calendars |
| `calendar` | appointments, trips (readers per provider), upcoming entries; unit tests |
| `shared` | shared by watch and phone: repository, Data Layer, calendar sources |
| `app` | Wear OS app: clock, complications, widget, Live Update |
| `phone` | phone app and home screen widget |
| `watchface` | watch face in the Watch Face Format (XML generated by `watchface/tools/watchface.py`) |

Comments in the code are in German; new comments may be in English.

## License

Copyright © 2026 Giang Ng.

This program is free software: you can redistribute it and/or modify it under the terms of the GNU
General Public License as published by the Free Software Foundation, version 3 of the License, or (at
your option) any later version. See [LICENSE](LICENSE).

The font Antonio is licensed under the SIL Open Font License 1.1 (`clockface/OFL-Antonio.txt`,
`watchface/OFL-Antonio.txt`).
