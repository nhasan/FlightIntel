# Weather

The Weather screen shows the current conditions and forecasts from the
Aviation Weather Center, for the weather stations near you and your favorite ones.

## Nearby and Favorites

![The Nearby tab](images/weather-nearby.webp#only-light){ .screenshot }
![The Nearby tab](images/weather-nearby-dark.webp#only-dark){ .screenshot }

The **Nearby** tab lists the stations around you, closest first. The
**Favorites** tab lists your favorite stations. Each station shows its type,
distance and phone number, and its latest METAR at a glance: wind,
temperature and dew point, altimeter setting, flight category, visibility and
sky condition, with how long ago it was observed.

Next to each station's name is a symbol like the station model on a weather
map: a circle filled in to show the sky cover, colored by flight category,
with a wind barb when there's wind. A square means an automated station
reports clear skies below 12,000 ft.

The flight categories and their colors:

| Category | Color | Ceiling and visibility |
|---|---|---|
| VFR | Green | Ceiling above 3,000 ft and visibility over 5 SM |
| MVFR | Blue | Ceiling 1,000 to 3,000 ft, or visibility 3 to 5 SM |
| IFR | Red | Ceiling 500 to below 1,000 ft, or visibility 1 to below 3 SM |
| LIFR | Magenta | Ceiling below 500 ft, or visibility below 1 SM |

Pull down on a list to fetch the latest weather.

You can also reach a station's weather from the **Weather Stations** section
of an [airport's details](airports.md#weather-stations).

## A station's weather

Tap a station to open its weather. The header shows the station's name, type
(such as ASOS or AWOS), flight category, elevation and phone number. Tap the
phone number to call it and hear the current conditions. Tap the heart to add
the station to your favorites.

The tabs across the top hold the reports and forecasts. Swipe between them.

![The METAR tab](images/weather-metar.webp#only-light){ .screenshot }
![The METAR tab](images/weather-metar-dark.webp#only-dark){ .screenshot }

### METAR

The latest observation, decoded: winds, visibility, weather, sky condition and
ceiling, temperature and dew point, relative humidity, altimeter setting and
sea level pressure. FlightIntel also works out the pressure altitude and
density altitude. The raw report is shown too.

If the station hasn't reported for more than 3 hours, or is out of service,
FlightIntel says so.

### TAF

The terminal forecast, decoded period by period: its type (such as from,
becoming or probability), when it's valid, winds, visibility, weather, clouds,
wind shear, icing and turbulence. Amended and corrected TAFs are marked.

### PIREP

Pilot reports in the vicinity of the station, with the aircraft type,
altitude, sky condition, weather, turbulence and icing reported.

### Winds aloft

![The Winds Aloft tab](images/weather-winds-aloft.webp#only-light){ .screenshot }
![The Winds Aloft tab](images/weather-winds-aloft-dark.webp#only-dark){ .screenshot }

The winds and temperatures over the station from 3,000 ft up to FL390, at the
same altitudes as the FAA's old winds and temperatures aloft (FB) forecast.
FlightIntel shows the forecast for now and for 6, 12 and 24 hours ahead, each
labeled with its time, and says how long ago it was fetched.

The forecast comes from the NOAA GFS model, via Open-Meteo.com, for the
station's location. FlightIntel sends Open-Meteo that location to get it.

### GFA

The Aviation Weather Center's Graphical Forecasts for Aviation. Pick a region
(the continental US or one of its parts) and a forecast, such as clouds,
surface conditions, or icing and turbulence.

### Area Forecast

The text area forecasts for Alaska. Outside Alaska, use the GFA tab.

### AIRMET/SIGMET

Maps of the active SIGMETs and AIRMETs. Pick a category: all SIGMETs,
convective SIGMETs and outlooks, or icing, IFR or turbulence SIGMETs.

### Prog Charts

The current surface analysis and the surface prognosis charts, from 6 hours
out to 4 days.

### Icing

The current icing analysis and the icing forecast. Pick the forecast period
and the altitude, or **Max in Column** for the worst icing at any altitude.

## Charts and images

Tap a chart or graphic to see it full screen, where you can pinch to zoom.
FlightIntel keeps the charts it has fetched, so it can show them again without
a connection. Reports show when they were fetched.

## Using mobile data

On mobile data, the Nearby and Favorites lists show the weather FlightIntel
already has instead of fetching it again, to save your data. To have them
fetch the latest weather on mobile data too, turn on **Use mobile data
freely** in [Settings](settings.md). The same setting lets you download
[charts and library books](charts-library.md) on mobile data.
