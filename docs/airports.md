# Airports

The Airports screen is FlightIntel's version of the Chart Supplement (the old
Airport/Facility Directory). It covers more than 5,000 US public airports.

## Nearby and Favorites

![The Nearby tab](images/airports-nearby.webp#only-light){ .screenshot }
![The Nearby tab](images/airports-nearby-dark.webp#only-dark){ .screenshot }

The **Nearby** tab lists the airports within your nearby radius, closest first.
Each shows its city and use, field elevation, CTAF or tower frequency and fuel,
and the distance and magnetic course to it. Set the radius, 10, 30 or 50 NM, in
[Settings](settings.md).

The **Favorites** tab lists the airports you've marked as favorites.

To find an airport anywhere, tap the search icon. See
[Searching for an airport](getting-started.md#searching-for-an-airport).

## Airport details

Tap an airport to open its details. The header shows its name, code, city,
status, distance from the city center, field elevation and traffic pattern
altitude (TPA). The code shows in blue if the airport has a control tower and
in magenta if it doesn't, as on a sectional chart. When the airport doesn't
publish a TPA, FlightIntel shows 1,000 ft above field elevation, marked
**(est.)**.

Tap the heart to add the airport to your favorites. Tap the map icon to open
the airport in your maps app.

![The top of an airport's details](images/airport-details.webp#only-light){ .screenshot }
![The top of an airport's details](images/airport-details-dark.webp#only-dark){ .screenshot }

The details are grouped into sections. Tap a row such as **More...** or
**Instrument procedures** to open more detail.

### Communications

The frequencies you're most likely to need, such as CTAF, UNICOM, ATIS, tower
and ground. Tap **More...** for every frequency, ATC operating hours, and phone
numbers for the airport and its ATC facilities. Tap a phone number to call it.

### Runways and Helipads

Each runway's length, width and surface. Tap a runway for its full details,
such as its dimensions, surface, gradient, and each end's magnetic heading,
elevation, traffic pattern, markings, lights, displaced threshold, glideslope
and arresting devices. To also see the declared distances (TORA, TODA, ASDA
and LDA), touchdown zone elevation, threshold crossing height, LAHSO distance
and centerline and touchdown zone lights, turn on **Show extra runway data** in
[Settings](settings.md).

### Weather Stations

The nearest weather stations, each with its type, distance and phone number,
and its current flight category, visibility, winds and sky condition. For the airport's own station, FlightIntel also
works out the wind on each runway, such as `Rwy 27: 8 knots right x-wind, 6
knots gust factor`. Tap a station for its full [weather](weather.md).

### Remarks

The most important remarks, such as those about noise abatement or the pattern.
The rest are under **Additional remarks**, in Other Details.

### Home Airport

The distance from your home airport, with the initial and final bearings. If
you haven't set one, tap **Tap here to set home airport**.

### Nearby Facilities

Lists of what's around the airport:

- **Airports:** other airports nearby
- **FSS outlets:** Flight Service Station outlets and their frequencies
- **Navaids:** VORs and NDBs, with the radial and distance from each. Tap a
  navaid for its details and NOTAMs.
- **Obstacles:** the [Obstacles](obstacles.md) map and list, centered on the
  airport

### Airport Info

- **View NOTAMs:** the airport's current NOTAMs, including FDC NOTAMs
- **View D-ATIS:** the digital ATIS, at airports that have one. Large airports
  can have separate arrival and departure ATIS.

### AeroNav Digital Products

- **d-CS page:** the airport's page in the Chart Supplement, as a PDF
- **Instrument procedures:** the airport's approaches, departures and arrivals.
  See [Terminal procedures](charts-library.md#terminal-procedures).

### Charts

- **Sectional VFR**, **Low-altitude IFR** and **High-altitude IFR:** the charts
  around the airport, from VFRMap
- **Class B airspace:** for airports within 50 NM of a Class B airport, the FAA's
  enhanced Class B airspace graphic

### Airport Operations

How the airport is used: public or private, the control tower and its radar,
airspace class, CTAF, UNICOM, beacon, lighting schedule, wind indicator,
segmented circle, landing fee, customs and international entry, and military
use.

### Airport Services

Fuel types, airframe and power plant repair, and oxygen. Tap **Other
services** for the rest.

### Other Details

- **Ownership and contact:** the owner and manager, with their addresses and
  phone numbers
- **Aircraft operations:** the number of based aircraft by type, and annual
  operations
- **Additional remarks:** every remark the FAA lists for the airport
- **Attendance:** when the airport is attended
- **Sunrise and sunset:** today's morning civil twilight, sunrise, sunset and
  evening civil twilight, in UTC and local time. It also says whether it's
  day or night right now, both for logging flight time and for carrying
  passengers.

## NOTAMs

NOTAMs open from an airport's or a navaid's details. FlightIntel shows the
current list, grouped by category, with the time it was last updated.
