# Settings

Open the menu on any main screen and tap **Settings**. Each change is
saved immediately. Tap Back to return to the screen you were using. On a
tablet, the same controls may appear in two columns.

## Home airport

![Settings with the home airport picker, startup choices, time, location and data usage](images/settings.webp#only-light){ .screenshot }
![Settings with the home airport picker, startup choices, time, location and data usage](images/settings-dark.webp#only-dark){ .screenshot }

Your **home airport** gives you a reference point in [Airport Details](airports.md#home-airport)
and a time zone in [Clocks](tools.md#current-time). Your **home screen**
is the part of the app you see at startup. You can change either one
independently.

1. Tap **Choose home airport** or the airport already shown.
2. Enter at least three characters of a code, airport name or city.
   For example, enter `PAO` or `KPAO` and check the name and city.
3. Tap the airport to save it and return to Settings. If an ICAO code
   is available, FlightIntel saves it even if you searched by FAA code.
   Back cancels the search.

The picker uses the installed airport database and keeps your regular
search history separate. Tap the **×** on the saved airport to clear it.
**Undo** restores the previous choice after setting, changing or clearing it.

You can also open Settings from the **Home airport** section of an airport's
details. If that airport is offered as a suggestion, tap **Set as home**
or **Choose another**. Return to the details to check the distance and
bearing from home.

## Startup settings

- **Home screen** opens **Airports** by default. Select **Weather** to
  start with stations instead.
- **Always show nearby** is off by default. With it off, each screen opens
  on **Favorites** if it has saved entries, otherwise on **Nearby**. Turn
  it on to start on **Nearby** even when you have favorites.

These choices apply the next time the screen opens. They leave your current
list and saved favorites intact.

## Display time

Choose **Local** or **UTC**. The clocks under the selector show the same
instant in both time zones. New installations default to Local. If you
previously chose UTC, the app keeps that choice.

**Local** usually means your device's time zone. Airport NOTAMs use the
airport's time zone when available. For example, if you're in New York
viewing San Francisco, the local times on a KSFO NOTAM can differ from the
device time on a weather report. Check the zone printed beside the time.
**UTC** uses a common reference, sometimes written with a trailing **Z**.

For ranges that cross a daylight saving change, compare the zone labels
as well as the clock times. Two identical readings can represent different
instants. An age such as *15 min ago* stays the same when you change zones.

## Location settings

- **Use GPS** is on by default. It asks Android for a high-accuracy
  position. Turn it off to balance accuracy and battery use. This setting
  can't grant location permission or turn on the device's location service.
- **Nearby radius** sets a distance of **10**, **30** or **50 NM**. The
  default is **30 NM**. It controls nearby airports and weather stations,
  as well as searches for nearby facilities from an airport.

Changing the radius doesn't change your favorites. [Obstacles](obstacles.md)
uses the visible map area. [Nearby TFRs](tfrs.md#nearby-tfrs) uses its own
50 NM radius. If Nearby is waiting for a position, see
[location access](getting-started.md#3-allow-location-and-notifications).

## <span id="miscellaneous"></span>Data usage

**Use mobile data** is off by default. It applies to connections Android
marks as metered. Turning it on allows weather list updates, chart volumes
and Library books over those connections.

With it off, a list can show a saved observation while a station's own
report can still refresh. You can also open an individual procedure. A bulk
download from Instrument Procedures asks before using a metered connection.
[Database downloads](downloads.md) always ask.

To manage app messages, open FlightIntel's **Notifications** in Android
settings. See [Data and privacy](data-privacy.md#notifications) for details.

## Airport details

To find declared distances, lighting and threshold data, open an airport
and tap its [runway](airports.md#runway-details). Published details appear
automatically. There is no longer a separate **Show extra runway data**
switch.
