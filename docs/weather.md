# Weather

Choose **Weather** from the navigation menu to compare stations near you,
[find a station](#find-a-station) in the installed catalog or check your
favorites. Tap a station for its [reports and forecasts](#a-stations-weather)
and the [weather charts](#weather-charts).

## Nearby and Favorites

![Nearby weather stations on the List tab](images/weather-nearby.webp#only-light){ .screenshot }
![Nearby weather stations on the List tab](images/weather-nearby-dark.webp#only-dark){ .screenshot }

Weather opens on **List**. Choose **Nearby** or **Favorites** above the
tabs, then switch between **List** and **Map** to see the same stations
and observations. The count includes stations without reports and those
outside the part of the map you're viewing.

**Nearby** uses your device's location and the **Nearby radius** in
[Settings](settings.md). It starts with the closest stations and skips
sensors listed as out of service. FlightIntel checks which stations are in
range again when you move more than 500 meters from the last check or
change the radius. See [How the Nearby lists update](getting-started.md#how-the-nearby-lists-update).

**Favorites** starts in station name order and includes stations beyond
that radius. You can use it without location access. Distances, courses and
**Nearest first** become available when FlightIntel has your position.
Tap a heart to add or remove a station. **Undo** reverses a removal.
Weather favorites are separate from airport favorites.

Use **Sort** on **List** to change the order.

- **Nearest first** uses the distance from you or the selected airport or
  station.
- **Station name** sorts alphabetically.
- **Flight category** puts LIFR first, followed by IFR, MVFR, VFR and
  Unknown. Within a category the closest stations come first.
- **Latest observation** puts the newest observations first and stations
  without an observation time last.

Nearby and Favorites each remember their sort order, list position and map
view. FlightIntel starts on Favorites when you have any, unless you turned
on **Always show nearby** in Settings.

## Find a station

Tap the search icon on **List** or **Map** and type at least three
characters. Try `KTTN`, `TTN` or `Trenton`. Exact station and FAA codes
come first, then code prefixes and matches on station name, airport name
or city. Search uses the station catalog in the installed
[National Airspace System database](downloads.md#what-gets-installed).
It works offline without your location. Typing a search doesn't download
weather.

- Tap the station to open its **METAR**.
- Tap the heart to change your favorites without leaving the results.
- Tap the map icon beside a station with coordinates to open **Nearby
  Weather** centered there. The station ID and radius appear with the count.
  Switch to **List** to see distances from that station. **On-site** marks
  the starting point.

Back returns to your search and position in the results. With an empty
field, **Recent searches** shows up to five submitted searches and selected
stations. Tap a search to repeat it or a station to open it. Remove one
entry or tap **Clear all** to clear just the Weather history.

To start from an airport, open [Weather stations](airports.md#weather-stations)
in Airport Details. Tap a station card to read its report, or **Nearby
weather** to see the list and map for that airport. Tap the airport title
to **Switch airport**. Distances stay relative to the selected airport
even when your device is somewhere else.

## Read a station card

Each card identifies the station and lists its location, sensor type,
elevation, frequency and phone number when available. On a phone, tap the
number to open the dialer. The distance is in nautical miles (NM) with a
direction and magnetic course from the starting point.

The METAR summary gives the observation's age, flight category, visibility,
ceiling or sky condition and weather. Below that, look for wind, temperature
and dew point in °F, and the altimeter setting in inches of mercury. For
example, **12G20 kt** means 12 knots gusting to 20. **VRB** means variable
direction. The card's wind text uses the reported direction. The wind barb
on the card is adjusted for magnetic variation.

### The weather symbol

An empty circle means clear sky. A line through the circle marks a few
clouds. Increasing fill shows scattered, broken and overcast skies. An
open square marks **CLR**, clear below 12,000 ft above ground level (AGL).

The sky symbol and wind barb share the flight category color. The same
colors appear on the map and the TAF timeline. When ceiling and visibility
fall in different categories, the more restrictive one determines the
category. Visibility is in statute miles (SM).

| Category | Color | Ceiling (ft AGL) | Visibility (SM) |
|---|---|---|---|
| LIFR | Magenta | Below 500 | Below 1 |
| IFR | Red | 500 to below 1,000 | 1 to below 3 |
| MVFR | Blue | 1,000 to 3,000 | 3 to 5 |
| VFR | Green | Above 3,000 | Over 5 |

Gray means **Unknown**. If the card says **Weather not fetched** or
**No METAR available**, you can still use the station's contact details.

## Map

![Weather station plots on the Map tab](images/weather-map.webp#only-light){ .screenshot }
![Weather station plots on the Map tab](images/weather-map-dark.webp#only-dark){ .screenshot }

The dashed ring marks the search radius around your device, the airport
or the station you chose. **Favorites** fits all your stations and has no
radius ring. Drag to pan, pinch or double-tap to zoom, and use the location
or fit button to return to the starting view.

Tap a station symbol to open its card at the bottom. Tap the card to read
the reports. Back returns to the same map and card. To close the card,
swipe it down, tap outside it or press Back. Where symbols overlap, close
the card and tap the same spot again to cycle through the stations.

Tap the information button for the **Station plots** legend. Zoom in to
see more detail as space allows.

- The **center** shows sky cover. A wind barb points into the wind
  relative to true north. A half barb represents 5 kt, a full barb 10 kt
  and a flag 50 kt. A solid ring indicates calm or variable wind. The
  symbol rounds to the nearest 5 kt. Open the card for the reported speed.
- On the **left**, read from top to bottom for temperature in °F,
  visibility in SM and present weather, then dew point in °F.
- On the **right**, read the altimeter setting, ceiling and station ID. For
  example, `992` means 29.92 inHg and `015` means a ceiling of 1,500 ft AGL.
  A gust such as `G20` can appear below the ID.
- `S` marks a saved report, `!` an observation over
  three hours old and `–` a station without a report.

Moving the map doesn't change the search area or request new reports.
Use **Refresh** in the toolbar to update the selected set of stations.

## A station's weather

Tap a station to open **METAR**. Tap a tab name or swipe to the next
report. Scroll the row of tabs sideways to reach the charts.

On **METAR**, **TAF**, **PIREP** or **Winds Aloft**, tap the search icon
to **Switch weather station**. For example, open **Winds Aloft** and
choose another station to see its winds without going through METAR again.
Back takes you directly to the original results, map card or airport.

Tap **Raw METAR**, **Raw TAF** or **Raw PIREP** to expand the original
text. **Copy** and **Share** use the original report even when it's
collapsed. Decoded times follow **Display time** in [Settings](settings.md).
**Local** uses your device's time zone.

### METAR

![The decoded METAR and its observation time](images/weather-metar.webp#only-light){ .screenshot }
![The decoded METAR and its observation time](images/weather-metar-dark.webp#only-dark){ .screenshot }

The station header shows the observed flight category, favorite heart and
available contacts. When you came from Airport Details, look for **On-site**
or the distance and course from that airport. The airport stays the same
if you switch weather stations.

Start with **Observed** and the age beside it. The overview shows the
reported wind, visibility, weather, ceiling, temperature, dew point and
altimeter setting when available. Scroll for the details behind the
summary.

- **Wind details** can include the gust factor and wind shifts.
- **Sky & weather** lists the cloud layers in report order, including the
  one that sets the ceiling. If the overview has no ceiling, check here
  for other layers.
- **Temperature & humidity** shows any more precise readings in the
  remarks. The overview uses the whole degrees in the METAR body. The app
  uses the most precise readings available to calculate relative humidity
  and density altitude. This section can also include 6-hour and 24-hour
  highs and lows.
- **Pressure** can include sea level pressure, pressure altitude and the
  three-hour trend.
- **Precipitation** shows reported 1-hour, 3-hour, 6-hour and 24-hour
  totals and snow depth.
- **Remarks** can include the peak wind and additional station information.

**Fetched** at the bottom tells you when FlightIntel obtained the report.
It can be much later than the observation.

### TAF

![The TAF issuer, flight category timeline and forecast periods](images/weather-taf.webp#only-light){ .screenshot }
![The TAF issuer, flight category timeline and forecast periods](images/weather-taf-dark.webp#only-dark){ .screenshot }

Check the station ID above the forecast. If your station doesn't issue a
TAF, FlightIntel looks for the nearest issuer within 25 NM. The toolbar
keeps your selected station's ID. The report header shows the issuer,
its distance and direction from your station, its observed category,
contact details and favorite heart.

Check **Issued** and **Valid**, then use the **Flight category** timeline.
Each block's width represents its duration. The top row shows prevailing
conditions. Separate rows show temporary or probability windows so you
can see when they overlap. A marker shows the current time during the
forecast.

Tap any block, even a narrow one without a label, to jump to its card.
A past block opens **Earlier periods** automatically. You can also tap
that heading to review all the earlier cards.

- **From** corresponds to an FM group. **Becoming (BECMG)** can include a
  **Becoming by** time.
- **Temporary (TEMPO)** or a label such as **30% probability** identifies
  a separate window. **In window** means the current time falls within it.
- **In** counts down to a future period. **Now** marks the current
  prevailing period. The summary counts down to the next change or the
  end of the forecast.

Each card gives the forecast conditions for its period, including any
reported wind shear, turbulence or icing. **Raw TAF** puts change groups
on separate lines for reading.

### PIREP

![Pilot reports near the selected weather station](images/weather-pirep.webp#only-light){ .screenshot }
![Pilot reports near the selected weather station](images/weather-pirep-dark.webp#only-dark){ .screenshot }

**PIREP** searches within **50 statute miles** of the selected station,
independent of your Nearby radius. When the report has a usable position,
the card gives its distance in **nautical miles** and magnetic direction
from the station. Newest observations come first. Reports without a time
come last.

Check the summary for the number of urgent reports. Only reports marked
urgent by the source get the red **Urgent** label. AIREP and AMDAR entries
keep their own labels.

Scan the labels on each pilot report for conditions such as **Turbulence**,
**Wind shear** and **Icing**. The details give the reported layers and
heights, aircraft type, altitude, sky, weather, visibility, temperature,
wind and remarks when available. Smooth conditions, negative reports and
uncertain observations can appear in the details without a hazard label.

Each report has its own raw text and **Copy** and **Share** controls. A
successful search with no reports clears the earlier results. If a refresh fails,
FlightIntel keeps any saved results with their original fetch time and
offers **Retry**.

### Winds Aloft

![Winds Aloft forecasts by time and altitude](images/weather-winds-aloft.webp#only-light){ .screenshot }
![Winds Aloft forecasts by time and altitude](images/weather-winds-aloft-dark.webp#only-dark){ .screenshot }

Choose **Now**, **+6h**, **+12h** or **+24h** for the forecast over the
station. To compare times at one altitude, tap a row with data, such as
**9,000 ft**. Tap again to close the comparison. On a wide screen the four
times can appear side by side. Tap a row to highlight it across the table.

Read wind direction in degrees true, speed in knots and temperature in °C.
The nine altitudes are 3,000, 6,000, 9,000, 12,000, 18,000, 24,000, 30,000,
34,000 and 39,000 ft above mean sea level (MSL).

Use the station elevation above the table to interpret missing readings.

- **Light and variable** means the forecast speed is below 5 kt.
- Wind is omitted at levels less than 1,500 ft above the station.
- Temperature is omitted at 3,000 ft MSL and at levels less than 2,500 ft
  above the station. A dash can also mean the model has no reading.

FlightIntel sends the station coordinates to Open-Meteo for NOAA's GFS
forecast. Check the valid time for each column and the **Fetched** time
below the table. If a refresh fails, a saved forecast keeps its actual
times. An earlier model hour can appear as **−1h**, for example.

## Weather charts

The last four tabs show regional or national charts. Open a tab to load
the selected chart. Each tab remembers its choices while you switch tabs,
rotate the device or switch stations.

### <span id="area-forecast"></span>GFA

![Graphical Forecasts for Aviation with region, layer and time controls](images/weather-gfa.webp#only-light){ .screenshot }
![Graphical Forecasts for Aviation with region, layer and time controls](images/weather-gfa-dark.webp#only-dark){ .screenshot }

**GFA** shows the Aviation Weather Center's Graphical Forecasts for Aviation.
It starts on **Continental US**, **Clouds** and **3h**. The chart appears
below the controls or beside them on a wide screen.

To compare two forecasts for one region, try the following steps.

1. Tap **Continental US** and choose one of the nine regions, such as
   **Northeast**.
2. Choose **Clouds** or **Surface** and a forecast time from **3h** through
   **18h** in three-hour steps.
3. Tap the chart to [open it full screen](#the-image-viewer). Zoom in on
   the area you want.
4. Switch from **3h** to **6h**, or change layers. The viewer keeps the
   same part of the chart in view when the region and image size match.

Changing the region fits the new chart to the screen. You can also return
to **Continental US** from the region menu.

### <span id="airmetsigmet"></span>SIGMETs

**All** opens the national chart of active SIGMETs. Choose **Convective**
for convective SIGMETs and outlooks, or choose **Icing**, **IFR** or
**Turbulence**. A published chart can have no markings. If the image
couldn't load, FlightIntel shows a message and **Retry**.

### Prog Charts

Start with the surface **Analysis**. Select a forecast date, then an hour
if that date has more than one forecast. The time between the arrows
shows when the chart is valid, with its time zone. Use the arrows to
step through the available charts, including across dates.

FlightIntel uses the published forecast schedule. When it changes, your
selected valid time stays selected if available. Otherwise the viewer
returns to **Analysis**.

### Icing

The severity chart opens on **Analysis** at **Max in Column**. Select a
forecast **1h**, **2h**, **3h**, **6h**, **9h**, **12h**, **15h** or
**18h** ahead. Swipe the row of times to reveal more choices.

Tap the altitude between the arrows to jump to a level, or step through
levels with the arrows. The choices start at **Max in Column**, then
1,000 and 3,000 ft MSL, then every 3,000 ft through FL270. Flight levels
start at FL180. Change the time to compare the same altitude, or change
altitudes to compare layers at the same time.

## The image viewer

![A weather chart in the full-screen image viewer](images/image-viewer.webp#only-light){ .screenshot }
![A weather chart in the full-screen image viewer](images/image-viewer-dark.webp#only-dark){ .screenshot }

Tap a loaded chart or **Full screen** to enlarge it. In the tab, a sideways
swipe across the preview changes tabs. In full screen, you can pan and
zoom the chart and still use its forecast controls.

- Pinch to zoom up to 8× or use **Zoom in** and **Zoom out**.
- Double-tap a spot on the fitted chart for 3× magnification. Double-tap
  while zoomed in or tap **Fit chart** to see the whole image again.
- Drag to pan. Flick to keep moving and touch the chart to stop it.
- Use Back or **Exit full screen** to return to the fitted preview.
  Reopening full screen restores the zoom and position for that chart.

The **Fetched** time follows your local or UTC preference. The time and
legend printed on the chart stay as published.

## How fresh the weather is

**Observed** tells you when the station made a measurement. **Issued** and
**Valid** describe a forecast. **Fetched** tells you when FlightIntel got
its copy. For example, fetching a 14:00 observation at 14:25 still gives
you a 25-minute-old observation.

FlightIntel reuses recent downloads. Once the interval below has passed,
it checks again the next time you view that report or chart.

| Report or chart | Time since download |
|---|---|
| METAR | 30 minutes |
| TAF | 30 minutes or forecast expiration, whichever comes first |
| PIREP | 1 hour |
| Winds Aloft | 30 minutes or a change of model hour, whichever comes first |
| GFA, SIGMETs, Prog Charts and Icing images | 30 minutes |

Winds Aloft also checks when the model hour changes while the tab is
open. Observation ages and forecast countdowns update each minute
without downloading another report.

To check sooner, start a fresh pull down at the top of **List**, a report
or a chart preview. Leave full screen first. On **Map**, tap **Refresh**.
Refreshing a station's METAR updates just that station. The list and map
share the same observations.

If a request fails, look for a saved copy, its original time and **Retry**.
**Saved** indicates FlightIntel is using an earlier copy. **Stale** marks
a METAR observation over three hours old. Both labels can apply at once.
**Expired** on a TAF refers to its validity period.

## Using mobile data

On a metered connection with **Use mobile data** off, the station list,
station map and weather preview in Airport Details show saved observations
only. A manual list or map refresh follows the same setting. Open one
station for its reports and charts, which can use mobile data either way.

To allow updates for the entire list, turn on **Use mobile data** under
**Data usage** in [Settings](settings.md#data-usage). When offline, you
can still search the installed station catalog. Reports, charts and map
tiles are limited to the copies already on the device.
