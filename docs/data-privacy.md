# Data and privacy

## Data sources

| Data | Source |
|---|---|
| Airports and facilities | FAA National Flight Data Center (NFDC), from its 28-day NASR subscription |
| Charts and procedures | FAA Aeronautical Information Services: the Chart Supplement, Terminal Procedures (d-TPP) and the Digital Obstacle File |
| Weather | National Weather Service Aviation Weather Center ([aviationweather.gov](https://aviationweather.gov)) |
| Winds aloft | NOAA GFS model, via [Open-Meteo.com](https://open-meteo.com) (CC BY 4.0) |
| TFRs | FAA ([tfr.faa.gov](https://tfr.faa.gov)) |
| Maps | &copy; [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) |
| Time zones | [GeoNames](https://www.geonames.org) |
| Weather symbols | WMO international weather symbols from the OGC MetOcean DWG's [WorldWeatherSymbols](https://github.com/OGCMetOceanDWG/WorldWeatherSymbols) (CC BY 4.0), adapted for the app |

FlightIntel is not affiliated with the FAA or any other government agency.
Always check official sources before flight.

## Keeping the data current

The FAA publishes new airport, procedure and obstacle data every 28 days. When
a new cycle is available, download it from **Downloads** in the menu. See
[Getting started](getting-started.md#2-download-the-data).

## Privacy

FlightIntel uses your device's location to find nearby airports, weather
stations and obstacles. Your location is processed on your device, and your
coordinates are not sent anywhere.

To show weather, charts, TFRs and maps, the app downloads data from the
sources above and from api.flightintel.com. For winds aloft, it sends
Open-Meteo the location of the weather station you are viewing. As with any
download, these servers see your IP address and what you request, such as a
nearby weather station.

If you turn on app messages, Google's Firebase Cloud Messaging gives your
device a token so the messages can reach it.

Your favorites, checklists and recent searches are kept on your device. If
your device backs up apps, Android's backup includes them.

FlightIntel has no accounts, ads or analytics, and does not collect personal
information.

## License

FlightIntel is free software, released under the
[GNU General Public License](https://www.gnu.org/licenses/), version 3 or
later. The source code is on
[GitHub](https://github.com/nhasan/FlightIntel).
