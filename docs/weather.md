# Weather

The Weather screen shows the current conditions and forecasts from the
Aviation Weather Center, for the weather stations near you and your favorite
ones.

## Nearby and Favorites

![The Nearby tab](images/weather-nearby.webp#only-light){ .screenshot }
![The Nearby tab](images/weather-nearby-dark.webp#only-dark){ .screenshot }

The **Nearby** tab lists the weather stations within your nearby radius,
closest first, leaving out stations the FAA lists as out of service. The
**Favorites** tab lists your favorite stations. Each row shows:

- A weather symbol, then the station's name, with its code at the right
- Its city and state, its type (such as ASOS or AWOS-3P), and its distance and
  direction from you
- Its frequency, and its phone number, which you can tap to dial the station
  and hear its current conditions
- The wind, temperature and dew point in °F, and altimeter setting, such as
  *4KT/110°, 58°F/53°F, 29.87" Hg*. Gusts show as in a METAR, such as
  *12G20KT*, and no wind as *calm*.
- The flight category, any weather, the visibility, and the ceiling or sky
  condition, such as *MVFR, light rain, 4 SM, Ceiling 2,500 ft*
- How long ago the METAR was observed, such as *5 min. ago*

The list follows you as you move and is rebuilt every 500 meters or so; see
[How the Nearby lists update](getting-started.md#how-the-nearby-lists-update).
Pull down to fetch the latest METARs.

### The weather symbol

The symbol next to each station's name is like the station model on a weather
map:

- **A circle** shows the sky cover: empty for clear, then filled a quarter,
  half, three quarters or all the way for few, scattered, broken or overcast
- **A square** means an automated station reports no clouds below 12,000 ft
  (CLR)
- **A wind barb** shows the wind's direction and speed
- **Its color** is the flight category:

| Category | Color | Ceiling and visibility |
|---|---|---|
| VFR | Green | Ceiling above 3,000 ft and visibility over 5 SM |
| MVFR | Blue | Ceiling 1,000 to 3,000 ft, or visibility 3 to 5 SM |
| IFR | Red | Ceiling 500 to below 1,000 ft, or visibility 1 to below 3 SM |
| LIFR | Magenta | Ceiling below 500 ft, or visibility below 1 SM |

A gray symbol means the flight category isn't known. A station whose weather
hasn't been fetched yet says *Wx not fetched*.

You can also reach a station's weather from the
[Weather Stations](airports.md#weather-stations) section of an airport's
details.

## A station's weather

Tap a station to open its weather. The header shows the station's code and
name, its flight category from its latest METAR, its type and city, its
elevation, and its phone number, which you can tap to dial. Tap the heart to
add the station to your favorites.

The tabs below the header hold the reports and forecasts: **METAR**, **TAF**,
**PIREP**, **Winds Aloft**, **GFA**, **Area Forecast**, **AIRMET/SIGMET**,
**Prog Charts** and **Icing**. Swipe between them, or tap a tab's name. The
first four are for the station; the rest are charts and forecasts for the
country or a region.

On any tab, pull down to fetch the latest.

### METAR

![The METAR tab](images/weather-metar.webp#only-light){ .screenshot }
![The METAR tab](images/weather-metar-dark.webp#only-dark){ .screenshot }

How long ago the latest observation was made, its raw text, and then the
report decoded into sections:

- **Winds:** the direction and speed with a wind barb, or *Winds are calm*.
  When it's gusting, FlightIntel suggests adding half the gust factor to your
  approach speed, such as *Add 5 kt to your normal approach speed*. Wind
  shifts are noted.
- **Visibility**, such as *10+ statute miles horizontal*
- **Weather:** each weather phenomenon, such as light rain or mist, and
  lightning
- **Sky Condition:** each cloud layer with its height above ground, such as
  *Scattered clouds at 4,000 ft AGL*, and the ceiling
- **Temperature:** the temperature and dew point in °C and °F, the relative
  humidity, the density altitude, and the 6-hour and 24-hour highs and lows
  when the station reports them
- **Pressure:** the altimeter setting, sea level pressure and pressure
  altitude, and whether the pressure is rising or falling rapidly
- **Precipitation:** the 1-hour and 3-hour precipitation and the snow depth,
  when reported
- **Remarks:** the remarks decoded, such as *Station needs maintenance*

When there's no usable METAR, the tab lists the likely reasons, such as
*Station has not updated the METAR for more than 3 hours* or *Station is
currently out of service*.

### TAF

![A TAF from the nearest station that issues one](images/weather-taf.webp#only-light){ .screenshot }
![A TAF from the nearest station that issues one](images/weather-taf-dark.webp#only-dark){ .screenshot }

The terminal forecast. If the station doesn't issue a TAF, FlightIntel uses
the nearest station within 25 NM that does, and says so, such as *From KSJC -
San Jose Intl Arpt, the nearest station with a TAF*. If there's none, it says
so.

The tab shows how long ago the TAF was issued, and its raw text with each
change group (FM, BECMG and TEMPO) on its own line. Then:

- **The forecast as a whole:** its type (*Normal*, *Amendment* or
  *Correction*), when it was issued, and the times it's valid from and to
- **Each period:** headed with its change group and times, and an icon in the
  color of the flight category forecast for it. Below are its probability, the
  time a BECMG change is complete, and the forecast winds (with gusts, or
  *Variable at* a speed), visibility, weather, clouds, wind shear, icing and
  turbulence.

### PIREP

![A PIREP near Denver](images/weather-pirep.webp#only-light){ .screenshot }
![A PIREP near Denver](images/weather-pirep-dark.webp#only-dark){ .screenshot }

The pilot reports within 50 statute miles of the station. Each report shows
its distance and direction from the station and how long ago it was made, its
raw text, and then decoded: its type (routine or urgent), the time, the
reporting aircraft with its type spelled out, such as *Boeing, 737-700*, its
altitude, and the sky condition, weather, visibility,
temperature, winds, turbulence and icing it reported. With none, the tab says
*No PIREPs reported in the vicinity*.

### Winds Aloft

![The Winds Aloft tab](images/weather-winds-aloft.webp#only-light){ .screenshot }
![The Winds Aloft tab](images/weather-winds-aloft-dark.webp#only-dark){ .screenshot }

The winds and temperatures over the station at the altitudes of the FAA's old
winds and temperatures aloft (FB) forecast: 3,000, 6,000, 9,000, 12,000,
18,000, 24,000, 30,000, 34,000 and 39,000 ft MSL. There's a table for now and
for 6, 12 and 24 hours ahead, each headed with its time, such as *In 6 hours,
Nov 29, 11:00 UTC*.

Each row gives the wind's direction, in degrees true as in the FB forecast,
and its speed in knots, and the temperature in °C. Also as in the FB
forecast:

- A wind under 5 knots shows as *Light and variable*.
- There's no wind within 1,500 ft of the station's elevation, and no
  temperature at 3,000 ft or within 2,500 ft of the station's elevation.

The forecast comes from the NOAA GFS model, via Open-Meteo.com, for the
station's location; FlightIntel sends Open-Meteo that location to get it. The
top of the tab says how long ago it was fetched.

### GFA

![The GFA tab](images/weather-gfa.webp#only-light){ .screenshot }
![The GFA tab](images/weather-gfa-dark.webp#only-dark){ .screenshot }

The Aviation Weather Center's Graphical Forecasts for Aviation. Pick a
forecast from the menu at the top, clouds or surface conditions 3 to 18 hours
ahead, then tap a region: the continental US, or one of its eight parts, such
as Northeast or Southwest. A spinner shows on the row while the chart
downloads, then it opens in the [image viewer](#the-image-viewer).

### Area Forecast

The text area forecasts, which are issued only for Alaska now. Tap a region,
such as Southcentral Alaska, to read its forecast. Outside Alaska, use the GFA
tab.

### AIRMET/SIGMET

Maps of the SIGMETs in effect now. Tap a category: all active SIGMETs,
convective SIGMETs and outlooks, or icing, IFR or turbulence SIGMETs.

### Prog Charts

The current surface analysis, and the surface prognosis charts for 6, 12, 18,
24, 30, 36, 48 and 60 hours and 3 and 4 days ahead. Tap one to open it.

### Icing

The current icing analysis and the icing forecasts. Pick a period from the
menu at the top, current or 1 to 18 hours ahead, then tap an altitude, from
1,000 ft MSL to FL270, or **Max in Column** for the worst icing at any
altitude.

## The image viewer

![A GFA chart in the image viewer](images/image-viewer.webp#only-light){ .screenshot }
![A GFA chart in the image viewer](images/image-viewer-dark.webp#only-dark){ .screenshot }

Charts open full screen, with their name and the forecast you picked at the
top. The chart fits the screen to start with. Then:

- Pinch to zoom in and out.
- Drag to move around a zoomed chart, and flick it to keep it moving.
- Double-tap to zoom in on a spot, and double-tap again to zoom back out.

## How fresh the weather is

FlightIntel keeps what it fetches for a while, so moving between screens
doesn't fetch the same report again:

| Report | Kept for |
|---|---|
| METARs, TAFs and winds aloft | 30 minutes |
| GFA, area forecasts, AIRMET/SIGMET and icing charts | 30 minutes |
| PIREPs | 1 hour |
| Prog charts | 3 hours |

After that, FlightIntel fetches it again the next time you look. Pull down on
any tab to fetch the latest right away.

## Using mobile data

On mobile data, the Nearby and Favorites lists, and the Weather Stations on an
airport's details, show the weather FlightIntel already has instead of
fetching it, to save your data. A station without saved weather says *Wx not
fetched*. To have them fetch the latest on mobile data too, turn on **Use
mobile data freely** in [Settings](settings.md#miscellaneous). A station's own
weather screen fetches on mobile data either way.
