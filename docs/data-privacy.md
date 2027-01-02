# Data and privacy

Open **About** in the main menu to read the data credits, disclaimer,
privacy notice and license on your device. You can read the notices
offline. Following a provider link opens a website.

## Data sources

| What you see | Source |
|---|---|
| Airports, runways, frequencies and facilities | FAA National Flight Data Center, [28-day NASR subscription](https://www.faa.gov/air_traffic/flight_info/aeronav/aero_data/NASR_Subscription/) |
| Chart Supplement, terminal procedures and Digital Obstacle File | [FAA Aeronautical Information Services](https://www.faa.gov/air_traffic/flight_info/aeronav/) |
| Observations, forecasts and weather graphics | National Weather Service [Aviation Weather Center](https://aviationweather.gov/) |
| Winds Aloft | NOAA GFS via [Open-Meteo](https://open-meteo.com), CC BY 4.0 |
| NOTAMs | [FAA NOTAM Management Service](https://nms.aim.faa.gov/) |
| Temporary flight restrictions | [FAA TFRs](https://tfr.faa.gov/) |
| Background maps | © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) |
| Online sectional and IFR charts | [VFRmap](https://vfrmap.com/) |
| Time zones | [GeoNames](https://www.geonames.org/) |
| Weather symbols | WMO international weather symbols from the OGC MetOcean DWG's [WorldWeatherSymbols](https://github.com/OGCMetOceanDWG/WorldWeatherSymbols), adapted for FlightIntel, CC BY 4.0 |

FlightIntel is independent of the FAA and other government agencies. Check
official sources before flight.

## Keeping the data current

Database dates, saved files and report timestamps answer different questions.

- **Which edition is installed?** Check **Effective** and **Expires** in
  [Downloads](downloads.md). An upcoming database doesn't become active
  until its effective time.
- **Can I read this document offline?** Open the actual PDF. A current
  index can list files you haven't downloaded. See
  [Charts and library](charts-library.md).
- **How old is this report?** Compare the observation or issue time with
  the time FlightIntel fetched it. A successful refresh can return the
  same report. Check for a saved-data warning if a request fails.

## Privacy

### Location and network requests

FlightIntel uses your device's location to find nearby airports, weather
stations and obstacles. It calculates distances and directions on your
device. It can also sort the nationwide TFR feed by distance on the device.
You can [search for an airport](getting-started.md#searching-for-an-airport)
or station without giving FlightIntel location access.

Servers can see your IP address and what you request. Which location
appears in a request depends on what you open.

| When you open… | What the request can reveal |
|---|---|
| NOTAMs or D-ATIS | The location identifier sent to `api.flightintel.com`, which also supplies TFR data |
| METAR, TAF or PIREP | Station identifiers sent to the Aviation Weather Center. A list update can include several nearby stations. |
| Winds Aloft | The selected weather station's coordinates sent to Open-Meteo |
| Online sectional or IFR charts | The selected airport's coordinates sent to VFRmap |
| A map | The area you are viewing, which may be near your device |

### Notifications

FlightIntel uses Google's Firebase Cloud Messaging for occasional app and
data updates. Firebase assigns the app a messaging token. You can allow or
silence messages in Android's notification settings for FlightIntel. You
can check **Downloads** for updates even when notifications are off.

### Information stored on the device

FlightIntel stores preferences, favorites, checklists and recent searches on
the device. Android may include them in backups or transfers to a new device.
Use **Clear all** on an empty airport or station search screen to remove
that screen's search history. Clearing airport history leaves station history
and favorites intact.

When you choose **Share**, Android lets you pick the receiving app. Check
the report, checklist or Scratch Pad page before sending it. A shared
Scratch Pad image includes the entire page, even the part outside the screen.

The app has no accounts, ads or analytics. You don't need to provide a
name or email address to use it.

## License

FlightIntel is free software under the [GNU General Public License](https://www.gnu.org/licenses/),
version 3 or later. The source code is on
[GitHub](https://github.com/nhasan/FlightIntel).
