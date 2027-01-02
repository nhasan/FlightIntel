# Getting started

## Install the app

FlightIntel runs on Android 11 and later. Install it from
[Google Play](https://play.google.com/store/apps/details?id=com.nadmm.airports).
Have an internet connection available for setup. You can look up airports
and stations from the downloaded data even when you're offline.

## First launch

### 1. Accept the disclaimer

Read the disclaimer. You can expand **Privacy** and **License** before
you decide. **I Agree** continues to setup. **I Disagree** or Back closes
the app. If you leave without accepting, the disclaimer appears next time.
You can read it again under **About**.

### 2. Download the data

FlightIntel opens **Downloads** when it needs the initial databases.
If you see **Database storage unavailable** first, check that your device
storage is accessible, then tap **Try again**. Cancel or Back exits the app.

1. Check **Available data** and the transfer size. Connect to Wi-Fi if
   you'd prefer to avoid a metered download.
2. Tap **Download all**. If Android marks your connection as metered,
   confirm the amount before starting. The app shows progress for the
   current file and the whole transfer.
3. Check **Installed data** and tap **Continue** when it appears. **Continue**
   needs at least four readable database types that have taken effect,
   including the National Airspace System. Two editions of one database
   count as one type.

If **Continue** is missing, look for a failed download, a future effective
date or an item marked for repair. Use the download or retry action for
the affected file. Completed downloads are kept.

!!! tip "Plan to read charts or books offline?"
    **Index only** means the database lists what's available. Save the
    [procedure, Chart Supplement page or book](charts-library.md)
    separately. Opening the index doesn't save the PDF.

### Keeping the data current

Open **Downloads** from the menu to check the effective dates and sizes of
your files. Pull down to check for newer editions. An upcoming cycle can
be installed ahead of time. The app continues using the current edition
until the new one takes effect. See [Downloads and offline use](downloads.md)
for individual updates, repairs and storage.

### 3. Allow location and notifications

On your first visit to **Nearby**, tap **Use location**. Android
lets you grant approximate or precise access. Either works. FlightIntel
can also show results around a specific airport without using your
device's position.

| What you see | What to do |
|---|---|
| **Allow location** | Tap to request access again after declining it. Choose the level of precision in Android. |
| **Open settings** | Open FlightIntel's app permissions in Android and allow location. Return to FlightIntel. |
| **Turn on location** | Enable the device's location service. App permission alone can't turn it on. |
| **Review settings** | Check the additional location settings Android requests. |
| **Retry** | A position isn't available. Retry the lookup or use Search on Airports or Weather. |

Prefer not to share your location with the app? **Search** and **Favorites**
still work. Try finding an airport, then opening **Nearby facilities** in
its details. That search uses the airport as its center.

On Android 13 and later, FlightIntel can ask once about notifications
on the Airports or Weather home screen. **Continue** opens Android's
permission prompt. **Not now** skips it. If you've just handled location
access, the message can appear on a later visit. You can change notification
access in [Android settings](data-privacy.md#notifications).

## Finding your way around

![The navigation drawer with Airports selected and the two groups of screens](images/navigation-drawer.webp#only-light){ .screenshot }
![The navigation drawer with Airports selected and the two groups of screens](images/navigation-drawer-dark.webp#only-dark){ .screenshot }

Tap the menu button at the top left of a main screen. The drawer
highlights your current screen. Choose a destination under **Flight
information** or **Pilot tools**. Below those groups are **Settings**,
**Downloads** and **About**.

- A new main destination replaces the one you were on. Back from a
  detail page returns to the list or map that opened it.
- From **Settings**, **Downloads** or **About**, Back returns to the
  screen where you opened the drawer.
- When you see a back arrow in place of the menu, you're in a detail
  view or a search from a particular airport or station. Return to
  the main screen to open the drawer.
- Press and hold an action icon to see its label.

On **Airports** and **Weather**, two choices work together. **Nearby**
or **Favorites** chooses the places. **List** or **Map** chooses how to
view them. For example, choose **Favorites**, then tap **Map** to see
your saved locations together. Tap a symbol for its card. Swipe the card
down or tap outside it to return to the same map view.

### Pull to refresh

Start at the top of a list or report. Pull down in one long gesture
and release. If you scrolled up from farther down the
list, lift your finger and pull again. A moving bar shows that a refresh
is in progress.

Use this on Weather, Airport Details, Downloads, NOTAMs and the TFR list.
The airport list uses installed data. To update it, open **Downloads**.
On maps and reports with a separate **Refresh** button, use that button.

### Phone numbers

Tap a callable number to open the dialer with the number filled in. You
choose whether to call. If Android can't open the dialer, FlightIntel
offers to copy the number. On a device without phone service, some
numbers are displayed for reference only.

## How the Nearby lists update

A Nearby list can start with Android's last known position while waiting
for a new one. FlightIntel updates the airport and weather station search
after about 500 meters of movement. It stops requesting updates when you
leave the screen and checks again when you return. If access is lost,
Favorites remain available without distances or courses.

Change **Nearby radius** in [Settings](settings.md#location-settings) to
search within 10, 30 or 50 nautical miles (NM). Look at the title when
you open a nearby list from an airport. The airport identifier tells you
which field the distances are measured from.

## Searching for an airport

![Full search results for San Jose, with filters and a sort menu](images/search-results.webp#only-light){ .screenshot }
![Full search results for San Jose, with filters and a sort menu](images/search-results-dark.webp#only-dark){ .screenshot }

1. On **Airports**, tap the magnifying glass. Enter at least three
   characters of an airport identifier, name or city.
2. Select a suggestion to open it immediately, or tap **View full results**
   or the keyboard search key to compare airport cards.
3. Try `San Jose`. The full results include runway and radio information.
   Use **Public**, **Towered** or **Fuel** to narrow the list. Open the
   sort menu to change the order.
4. Tap a card to open its details. Back returns to the results. To look
   for another airport from the details page, use **Switch airport**.

### Suggestions as you type

![Airport code suggestions for KSJ](images/search-suggestions.webp#only-light){ .screenshot }
![Airport code suggestions for KSJ](images/search-suggestions-dark.webp#only-dark){ .screenshot }

Try `KSJ` to see codes beginning with those letters, including `KSJC`.
Exact FAA or ICAO codes rank first, then code prefixes, airport names
and cities. The compact list shows up to 50 suggestions. Add another
letter to narrow it or use **View full results** for the complete list.

You can tap the heart beside a suggestion without opening it. When the
keyboard takes up most of the screen, hide it to see more matches.
On a wide screen, results may appear beside the search field.

### Recent searches

![Recent airports and typed searches, with individual remove buttons and Clear all](images/search-recent.webp#only-light){ .screenshot }
![Recent airports and typed searches, with individual remove buttons and Clear all](images/search-recent-dark.webp#only-dark){ .screenshot }

Clear the search field to see the five most recent searches or selections,
newest first. Tap a city or other query to run it again. Tap an airport
entry to open its details. Repeating an item moves it to the top.

Tap **×** beside an entry to remove just that one, or **Clear all** to
empty this history. Weather stations have a [separate search history](weather.md#find-a-station).
Removing a search leaves your favorites in place.

## Favorites

Tap an empty heart on an airport or station to save it. Switch to
**Favorites** on that screen to find it again. Tap a filled heart to remove
it. If you remove it from the list or map by mistake, tap **Undo**.

Airports and Weather each start on Favorites when they have saved places.
To start with nearby results instead, turn on **Always show nearby** in
[Startup settings](settings.md#startup-settings).

## Set your home airport

Open **Settings** and tap **Choose home airport**. Search for the airport,
check its name and city, then tap it. This adds a reference for distance
and bearing in [Airport Details](airports.md#home-airport) and a home time
in [Clocks](tools.md#current-time). See [Home airport](settings.md#home-airport)
to change or clear the selection.
