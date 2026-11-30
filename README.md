# Calendar Ring Clock

[![Build](https://github.com/giang17/calendar-ring-clock-app/actions/workflows/build.yml/badge.svg)](https://github.com/giang17/calendar-ring-clock-app/actions/workflows/build.yml)

A 24-hour ring clock for Wear OS and Android phones that shows your day from your calendar: appointments
as arcs around the dial, your shift, and the legs of a trip — walking, bus, tram, train — with the next
step in the centre ("GET OFF 14:31 · CENTRAL STATION").

| Watch | Trip | Watch face | Widget | Phone |
|---|---|---|---|---|
| ![Ring, 12 hours](docs/screenshots/watch-1-ring-12h.png) | ![During a trip](docs/screenshots/watch-2-trip-1h.png) | ![Watch face](docs/screenshots/watch-3-watchface.png) | ![Widget Coming up](docs/screenshots/watch-5-widget-coming-up.png) | ![Phone](docs/screenshots/phone-1-day.png) |

The screenshots show a made-up day (debug builds only: start the app with `--ez showcase true`).

## Features

- **Watch app:** the ring of your day (12 h or 24 h), turn the crown to look ahead, appointments and the
  next step of a trip in the centre.
- **Watch face** (Watch Face Format) with the rings of your day and the next step of a trip.
- **Complications** for any watch face: next appointment, time left of your shift, next step of a trip.
- **Widget "Coming up"**: what is running now, then the next appointments (Wear OS 7 or later).
- **Live Update** during a trip: the next step stays on the watch, and it vibrates one minute before you
  have to get off (on Wear OS 6 an ordinary ongoing notification).
- **Phone app:** the same clock and the list of your day; it reads the phone's calendars and sends them
  to your watch.
- **Trips** saved to the calendar from Google Maps, DB Navigator or the VRS app (entries in English or
  German) or from vrs.de (German) appear with their legs. Times are those saved in the calendar; delays are not shown.
- **Shifts:** mark one calendar as your duty roster.
- Languages: English, German, Vietnamese, Chinese (simplified), Japanese.

## Privacy

The apps have **no internet permission**. The phone app reads the calendars of your phone and sends the
next days only to your own watch, through the Wearable Data Layer of Google Play services. Without the
phone app, the watch reads the calendar extract of the watch itself (about 24 hours). The app changes
nothing in your calendars, except when you tap "SYNC" to turn on syncing for a calendar that Android does
not sync yet.

## Requirements

- Phone with **Android 16** or later and Google Play services.
- Watch with **Wear OS 6** or later (tested on Wear OS 6 and 7, Pixel Watch 5). The widget needs Wear OS 7.
- To build: **Android Studio** 2026.2 or later with its bundled JDK, Android SDK with platform 37.
  Gradle wants a Java 25 toolchain for its daemon and downloads one if needed.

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

Tests of the core modules: `./gradlew :clockface:testDebugUnitTest :calendar:testDebugUnitTest`.

**Build the phone app and the watch app on the same machine** (or with the same signing key). Phone
and watch only talk to each other through the Data Layer if both apps have the same package name and
the same signature. For a release build, create your own keystore and sign both apps with it.

## Install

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
| `phone` | phone app |
| `watchface` | watch face in the Watch Face Format (XML generated by `watchface/tools/watchface.py`) |

Comments in the code are in German; new comments may be in English.

## Contributing

Bug reports, ideas, new trip sources and pull requests are welcome, see [CONTRIBUTING.md](CONTRIBUTING.md).
To get trips from another journey planner app shown, open a
[New trip source](https://github.com/giang17/calendar-ring-clock-app/issues/new?template=trip_source.yml)
issue with an anonymised calendar entry.

## License

Copyright © 2026 Giang Ng.

This program is free software: you can redistribute it and/or modify it under the terms of the GNU
General Public License as published by the Free Software Foundation, version 3 of the License, or (at
your option) any later version. See [LICENSE](LICENSE).

The font Antonio is licensed under the SIL Open Font License 1.1 (`clockface/OFL-Antonio.txt`,
`watchface/OFL-Antonio.txt`).
