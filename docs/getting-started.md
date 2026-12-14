# Getting started

## Install the app

FlightIntel runs on Android 11 and later. Install it from
[Google Play](https://play.google.com/store/apps/details?id=com.nadmm.airports).

[![Get it on Google Play](images/google-play-badge.png){ .play-badge .off-glb }](https://play.google.com/store/apps/details?id=com.nadmm.airports)

## First launch

The first time you open FlightIntel, it takes you through three steps.

### 1. Accept the disclaimer

FlightIntel shows a disclaimer explaining that its data is for reference only.
Tap **I Agree** to continue. If you tap **I Disagree**, the app closes, and it
shows the disclaimer again the next time you open it.

### 2. Download the data

FlightIntel keeps the FAA's data on your device, so the airport details,
procedures and obstacles work without a connection. Until the data is
installed, opening the app takes you straight to the **Downloads** screen with
the message *Please download the required database*.

![The Downloads screen](images/downloads.webp#only-light){ .screenshot }
![The Downloads screen](images/downloads-dark.webp#only-dark){ .screenshot }

The screen has two lists:

- **Currently installed:** the data on your device, each with the dates it's
  effective. Data past its end date is marked **(Expired)**.
- **Available for download:** newer data you don't have yet, each with its
  dates and size.

Tap **Download All** to download and install everything available, one file
after another. Each file's row shows how much of it has downloaded. When
they're all in, FlightIntel says *Data installation completed successfully*
and deletes any data that has expired. The data comes in five parts:

| Part | What it's for |
|---|---|
| National Airspace System (FAA) | Airports, runways, frequencies, navaids, weather stations and the rest of the airport details |
| AeroNav d-TPP (FAA) | The list of each airport's terminal procedures. The charts themselves download when you open them. |
| AeroNav d-CS (FAA) | The index of the Chart Supplement's pages |
| Obstacle Data (DOF) | The obstacles on the [Obstacles](obstacles.md) screen |
| Documents Library | The list of books in the [Library](charts-library.md#library) |

The downloads are large, so use Wi-Fi if you can. On mobile data, FlightIntel
asks before it starts.

### Keeping the data current

The FAA publishes new data every 28 days. When a new cycle is out, open
**Downloads** from the menu: the new data shows under **Available for
download**. FlightIntel checks for new data when you open the screen, unless
it checked in the last 10 minutes.

While your data is out of date, each airport's details show an expired
warning under the airport's name.

To free up space, tap **Delete All** and confirm. FlightIntel deletes all the
installed data, and asks you to download it again the next time you open the
app.

### 3. Allow location and notifications

The first time a screen needs your location, such as the Nearby list of
airports, Android asks whether FlightIntel may use it. Allowing either precise
or approximate location is enough. Your location stays on your device; see
[Data and privacy](data-privacy.md#privacy).

If you don't allow it, the Nearby lists say why they're empty, and a bar at
the bottom offers a way to fix it:

- **Allow** asks again, while Android still lets the app ask.
- **Settings** opens FlightIntel's page in Android's settings, once Android
  stops asking. Turn on the location permission there.
- **Turn on** appears when location is turned off on your device, and opens
  the setting to turn it on.

Without your location you can still search for airports, use favorites, and
use everything else in the app.

On Android 13 and later, the first time you open the Airports or Weather
screen, FlightIntel also asks once whether it may send you messages about the app and its data, such as when
new data is available. Tap **Continue** to see Android's permission request,
or **Not now** to skip it. You can turn the messages off at any time in
[Settings](settings.md#miscellaneous).

## Finding your way around

Tap the menu button at the top left, or swipe in from the left edge, to open
the navigation drawer. It lists every part of the app, followed by
**Settings**, **Downloads** and **About**. The screen you're on is
highlighted.

![The drawer open over the Airports screen](images/navigation-drawer.webp#only-light){ .screenshot }
![The drawer open over the Airports screen](images/navigation-drawer-dark.webp#only-dark){ .screenshot }

FlightIntel opens on the Airports screen. To open on the Weather screen
instead, change **Home screen** in [Settings](settings.md#startup-settings).

The Airports and Weather screens each have two tabs. Swipe between them or tap
their names:

- **Nearby** lists what's around your current location, closest first. It
  follows you as you move; see
  [How the Nearby lists update](#how-the-nearby-lists-update).
- **Favorites** lists the airports or weather stations you've marked as
  favorites.

When you have favorites, these screens open on the Favorites tab, and
otherwise on Nearby. To always open on Nearby, turn on **Always show nearby**
in [Settings](settings.md#startup-settings).

Screens that open from another, such as an airport's details, have a back
arrow at the top left instead of the menu button.

### Pull to refresh

On screens that show live data, such as weather, NOTAMs, D-ATIS and TFRs, pull
down from the top of the screen to fetch the latest. A spinner shows while it
loads.

### Phone numbers

A phone number with a phone icon next to it can be tapped. FlightIntel opens
your device's dialer with the number filled in; it never places a call by
itself. Phone numbers can't be tapped on a tablet without phone service.

## How the Nearby lists update

While a Nearby list is on screen, FlightIntel follows your location, checking
it every few seconds. Each time you've moved more than about 500 meters, it
finds what's nearby again: the list is rebuilt in order of the new distances,
and it goes back to the top. So in flight, the list keeps up with you, and
the distance and course to each airport or station stay current.

FlightIntel stops following your location when you leave the screen or switch
to another app, to save battery. It starts again when you come back.

How far around you the lists look is the **Nearby radius**, 10, 30 or 50 NM,
in [Settings](settings.md#location-settings). How precise the location is
depends on **Use GPS for location**.

## Searching for an airport

![Search results for San Jose](images/search-results.webp#only-light){ .screenshot }
![Search results for San Jose](images/search-results-dark.webp#only-dark){ .screenshot }

Tap the search icon at the top of the Airports screen, or of an airport's
details, and type one of these, then tap the search key on the keyboard:

- An FAA or ICAO code, such as `SJC` or `KSJC`. The code has to match in full.
- Part of the airport's name, such as `Mineta`
- Part of the city's name, such as `San Jose`

The results list every airport that matches, private ones included, in
alphabetical order. Tap one to open its details. Tap the back arrow at the
left of the search box to close it.

### Suggestions as you type

![Airports suggested for KSJ](images/search-suggestions.webp#only-light){ .screenshot }
![Airports suggested for KSJ](images/search-suggestions-dark.webp#only-dark){ .screenshot }

From the third character you type, matching airports are listed below the
search box, with their code and city. Here a code only has to start with what
you've typed, so `KSJ` finds KSJC. Codes that match in full come first, then
codes that start with what you've typed, then airports whose name has it or
whose city starts with it. Tap one to open its details straight away, or
carry on typing and tap the search key for the full results.

### Recent searches

![Recent searches](images/search-recent.webp#only-light){ .screenshot }
![Recent searches](images/search-recent-dark.webp#only-dark){ .screenshot }

With nothing typed, the search box lists your last 5 searches, newest first.
A search you typed runs again when you tap it, and an airport you picked from
the suggestions opens. Searching again for one moves it back to the top.
**Clear recent searches**, at the end of the list, clears them.

## Favorites

To make an airport a favorite, tap the heart at the right of its name at the
top of its details. Weather stations have the same heart at the top of their
weather. A filled heart means it's a favorite; tap it again to remove it.

Favorite airports are listed in alphabetical order. Favorite weather stations
are listed with their latest weather, like the Nearby list.

## Set your home airport

Set your home airport's FAA or ICAO code in
[Settings](settings.md#home-airport). Then:

- Each airport's details show the distance and bearing to it from home.
- Your home airport's own details say *This is your home airport*.
- [Clocks](tools.md#clocks) shows the time at your home airport, with its time
  zone.
