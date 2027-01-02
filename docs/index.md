# FlightIntel User Guide

FlightIntel brings airport information, weather, notices, charts and flight
tools together on Android phones and tablets. It's free to use, with no
account, ads or analytics. This guide covers **version 27.01.01**. To check
your version, open the menu and tap **About**.

[Set up FlightIntel](getting-started.md) · [See what's new](#whats-new) ·
[Find a task](#find-a-task)

<span id="get-the-app"></span>

[![Get it on Google Play](images/google-play-badge.png){ .play-badge .off-glb }](https://play.google.com/store/apps/details?id=com.nadmm.airports)

!!! warning "Check official sources before flight"
    FlightIntel is an informational aid. Reports and maps can be incomplete
    or out of date. Check official sources and obtain a briefing before
    flight. Never use FlightIntel for primary navigation.

## Start with an airport

![Nearby airports with runway lengths, frequencies and favorite buttons](images/airports-nearby.webp#only-light){ .screenshot }
![Nearby airports with runway lengths, frequencies and favorite buttons](images/airports-nearby-dark.webp#only-dark){ .screenshot }

On your first visit, [install the databases](getting-started.md#2-download-the-data).
Then try a familiar airport or follow along with San Francisco International.

1. In **Airports**, tap **Search** and enter `KSFO`. Tap **San Francisco Intl**
   to open [Airport Details](airports.md#airport-details). You can search
   without granting location access.
2. Look at **Communications**. If a cell shows a count, tap it to see all
   the frequencies. Expand [D-ATIS](airports.md#d-atis) where available.
3. Tap a runway to compare its two ends. Return to the airport and open
   [NOTAMs](airports.md#notams) to check published changes.
4. Open [nearby TFRs](tfrs.md#nearby-tfrs) to see restrictions around the
   airport. Compare the list and map, then open an entry to read its text.
5. Under [Weather stations](airports.md#weather-stations), choose a station
   to see the observation and forecast. Tap the heart on the airport or
   station to save it for your next visit.

Before you lose connectivity, [check what is saved](downloads.md#prepare-for-offline-use).
The database downloads include indexes for procedures, Chart Supplement
pages and books. Save the PDFs you need separately.

## What's new in 27.01.01 { #whats-new }

- **Returning to an airport?** Check [which NOTAMs changed](airports.md#changes-since-the-last-visit)
  since your last visit. Open [nearby TFRs](tfrs.md#nearby-tfrs) from the
  airport and [preview a later time](tfrs.md#times).
- **Looking at a map?** Tap an [airport](airports.md#airport-map) or
  [weather station](weather.md#map) to open its card. Airport symbols now
  show [runway layouts](airports.md#runway-symbols) and use FAA identifiers.
- **Comparing forecasts?** Follow the [TAF timeline](weather.md#taf) to
  see when conditions are expected to change. Compare
  [winds at different altitudes](weather.md#winds-aloft) for the same time.
- **Preparing for offline use?** Browse [chart volumes by region](charts-library.md#charts)
  and check the [On device tab in Library](charts-library.md#books-on-your-device)
  for saved books and the space they use.

## <span id="whats-in-the-app"></span>Find a task

Open the menu at the top left of a main screen to change sections.

| I want to… | Open |
|---|---|
| Set up the app or recover a missing permission | [Getting started](getting-started.md) |
| Update a database or check storage | [Downloads and offline use](downloads.md) |
| Read runway symbols and frequency labels | [Airport map](airports.md#airport-map) |
| Find airports, navaids or obstacles near another field | [Nearby facilities](airports.md#nearby-facilities) |
| Check closures, outages and recent changes | [NOTAMs](airports.md#notams) |
| Compare a station’s observation, forecast and winds aloft | [Weather reports](weather.md#a-stations-weather) |
| Switch chart layers and forecast times | [Weather charts](weather.md#weather-charts) |
| Find obstacles and compare heights | [Obstacles](obstacles.md) |
| Preview restrictions at a particular time | [TFRs](tfrs.md#times) |
| Save a procedure, a regional volume or a book | [Charts and library](charts-library.md) |
| Take notes, time a leg or use a calculator | [Flight tools](tools.md) |
| Create, import or reset a checklist | [Checklists](checklists.md) |
| Choose a home airport, display time or search radius | [Settings](settings.md) |
| Check data sources and what the app shares | [Data and privacy](data-privacy.md) |

## Where the data comes from

The FAA supplies the airport directory, charts, obstacles and notices.
Weather reports come from the Aviation Weather Center. For the full list
of providers, map credits and details of network requests, see
[Data and privacy](data-privacy.md#data-sources).

## Getting help

Open **About** for the guide, license, privacy information and ways to
contact the developer. Tap the version card to copy the version and build
number. When [reporting a problem](https://github.com/nhasan/FlightIntel/issues),
include those numbers, the screen you were using and the steps that led to
the problem. If a report looks stale, include its station or airport ID,
timestamp and time zone. Remove personal information from screenshots.
