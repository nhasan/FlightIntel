# FlightIntel for Pilots

FlightIntel is a free, ad-free Android app for pilots. It keeps the FAA's
airport directory, obstacles, Chart Supplement index and terminal-procedure
catalog on the device, and adds current weather, NOTAMs, D-ATIS, temporary
flight restrictions, charts and a few cockpit tools. There are no accounts
and no analytics.

It runs on Android 11 and later.

[![Get it on Google Play](docs/images/google-play-badge.png)](https://play.google.com/store/apps/details?id=com.nadmm.airports)

The [user guide](https://nhasan.github.io/FlightIntel/) walks through each
screen. This file is the overview for the source repository.

FlightIntel is not affiliated with the FAA or any other government agency.
Its data can be incomplete or out of date. It is not for primary navigation.
Check official sources and get a briefing before you fly.

## What's in the app

The navigation drawer groups the main screens, then Settings, Downloads and
About.

### Flight information

**Airports.** Nearby and favorite airports, heliports and seaplane bases from
the FAA's National Airspace System data, on a list and a map, plus search.
An airport's details include runways and helipads, communications, services,
remarks, attendance, ownership, sunrise and sunset, and nearby airports,
navaids, obstacles, weather and flight service outlets. Charts and
publications cover the Chart Supplement, instrument procedures, a VFRmap
sectional and IFR chart, and nearby Class B graphics.

**NOTAMs and D-ATIS.** Airport and navaid NOTAMs, with plain-language text,
the original wording, ICAO text where published, filters for time and
subject, and a map for notices that have a location. Supported airports also
show digital ATIS in the details.

**Weather.** Nearby and favorite stations on a list and a map, with flight
category, sky cover and wind. A station opens on METAR, then TAF, PIREP and
winds aloft, followed by graphical area forecasts, SIGMETs, prog charts and
icing.

**Obstacles.** Towers and other obstacles from the FAA Digital Obstacle File,
on a map and in a list, around the device or around a selected airport.

**TFRs.** Current temporary flight restrictions, with the published text and
a map of each area. The list may not be complete. Do not use it for flight
planning.

**Library.** FAA handbooks and manuals, downloaded as PDFs and readable
offline.

**Charts.** Terminal procedure volumes (d-TPP) to download for offline use.
Individual airport charts download from that airport's procedures.

### Pilot tools

**Scratch Pad.** Handwritten notes on a blank page, a CRAFT clearance form
and an ATIS form. Pages can be shared as images.

**Clocks.** Local time, UTC and the home airport's time, a stopwatch with
legs, and a countdown timer.

**E6B.** Wind, time, speed and distance, fuel, altimetry, climb and descent,
and unit conversions. Results update as the inputs change.

**Checklists.** The aircraft's own checklists, with Normal and Emergency
sections, kept on the device. Lists can be imported, edited and shared as
plain text.

Airport details, procedures, obstacles and nearby weather also work from a
selected airport, without using the device location. Search and favorites
work without location.

## Data

| Data | Source |
|---|---|
| Airports, runways, communications, navaids, weather stations | FAA National Flight Data Center, 28-day NASR subscription |
| Chart Supplement index, terminal procedures, obstacles | FAA Aeronautical Information Services (d-CS, d-TPP and the Digital Obstacle File) |
| NOTAMs and D-ATIS | FAA, through the FlightIntel service |
| Weather | National Weather Service Aviation Weather Center |
| Winds aloft | NOAA GFS, via Open-Meteo |
| TFRs | FAA |
| Maps | OpenStreetMap contributors |

The FAA publishes a new airport, procedure and obstacle cycle every 28 days.
**Downloads** installs those databases on the device. Weather, NOTAMs, D-ATIS,
TFRs, charts and map tiles are requested when you open them. Location stays
on the device. Winds aloft sends the selected station's coordinates to
Open-Meteo. See the user guide's
[data and privacy](https://nhasan.github.io/FlightIntel/data-privacy/) page.

## Development and releases

`master` is the default branch on GitHub. Start development branches from
`origin/next` and open pull requests against `next`. For example, with
the GitHub CLI, run `gh pr create --base next`.

When a release is ready, merge `next` into `master` through a pull request
and keep both branches. Prepare the version and signed build on `master`.
After the production release and guide updates, rebase `next` onto the
latest `master` to pick up the release changes.

## Building

The app module is the repository root. It uses Kotlin, Jetpack Compose and
Material 3, and needs JDK 25.

```sh
./gradlew assembleDebug
./gradlew test
```

Release builds are signed only when `keystore.properties` is present. That
file stays out of Git. Without it, the release variant is left unsigned.

The user guide in `docs/` is an MkDocs site. See `docs/README.md` to preview
it. The [project wiki](https://github.com/nhasan/FlightIntel/wiki) describes
how NOTAMs move from the FAA NOTAM Management Service through the server to
the app.

## License

FlightIntel is free software, released under the GNU General Public License,
version 3 or later. See [COPYING.txt](COPYING.txt).
