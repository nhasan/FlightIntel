# Airports

The Airports screen is FlightIntel's version of the Chart Supplement (the old
Airport/Facility Directory). It covers more than 5,000 US public airports,
along with the private airports, heliports and seaplane bases in the FAA's
data.

## Nearby and Favorites

![The Nearby tab](images/airports-nearby.webp#only-light){ .screenshot }
![The Nearby tab](images/airports-nearby-dark.webp#only-dark){ .screenshot }

The **Nearby** tab lists every airport within your nearby radius, closest
first. Each row shows:

- The airport's name, with its ICAO code at the right, or its FAA code if it
  has no ICAO code
- Its city, state, and whether it's public or private use
- Its field elevation, its CTAF (or UNICOM if it has no CTAF), and the fuel it
  sells. For an airport that isn't operational, its status shows here
  instead, such as *Closed Indefinitely*.
- The distance in nautical miles, the direction it lies in, and the magnetic
  course to fly to it, such as *8.2 NM ESE, initial course 103° M*

The list follows you as you move and is rebuilt every 500 meters or so; see
[How the Nearby lists update](getting-started.md#how-the-nearby-lists-update).
If there are no airports within the radius, it says *No airports found
nearby.*

The **Favorites** tab lists the airports you've marked as favorites, in
alphabetical order, without distances. Until you have some, it says *No
favorite airports selected.*

To find an airport anywhere, tap the search icon. See
[Searching for an airport](getting-started.md#searching-for-an-airport).

## Airport details

Tap an airport to open its details.

### The header

![The top of an airport's details](images/airport-details.webp#only-light){ .screenshot }
![The top of an airport's details](images/airport-details-dark.webp#only-dark){ .screenshot }

The top of the screen shows:

- The airport's name and type, such as *Airport* or *Heliport*, and its code.
  Both are in blue if the airport has a control tower and in magenta if it
  doesn't, as on a sectional chart.
- Its city and state
- Its status, such as *Operational*, and how far it is from the city center
- Its field elevation and traffic pattern altitude (TPA). When the FAA
  doesn't publish a TPA, FlightIntel shows 1,000 ft above field elevation,
  marked **(est.)**.
- An expired warning, once the data is more than 28 days past its effective
  date. See [Keeping the data current](getting-started.md#keeping-the-data-current).

At the right are two buttons. The heart adds the airport to your favorites,
and the map opens the airport in your maps app, such as Google Maps.

The details below are grouped into sections, which appear only when they have
something to show; a heliport has no Runways section, for example. Rows such
as **More...** open more detail.

Pull down to fetch the latest weather for the
[Weather Stations](#weather-stations) section.

### Communications

![All of an airport's frequencies](images/airport-communications.webp#only-light){ .screenshot }
![All of an airport's frequencies](images/airport-communications-dark.webp#only-dark){ .screenshot }
![ATC hours and phone numbers](images/airport-atc.webp#only-light){ .screenshot }
![ATC hours and phone numbers](images/airport-atc-dark.webp#only-dark){ .screenshot }

The frequencies you're most likely to need: the CTAF (or *None*), UNICOM, and
the ATIS, tower and ground frequencies when the airport has just one of each.
Tap **More...** for everything:

- **Airport Communications:** every frequency for the airport, grouped by use
  and named with its radio call, such as *Palo Alto Tower*, *NorCal
  Approach* or *Clearance Delivery*. At a busy airport, the departure
  procedures and arrivals with frequencies of their own are listed by name,
  such as *ALMDN DP* or *BRINY STAR*. Notes, such as the runways or sectors a
  frequency serves, follow it. The air route traffic control center's
  frequencies near the airport are listed with the altitudes they serve.
- **ATC Hours:** when the tower, approach and departure control operate
- **ATC Phone Numbers:** the tower, TRACON, air route traffic control center,
  FAA region and command center
- **Airport Phone Numbers:** the owner and manager
- **FSS Services:** the Flight Service Station for the airport, with its
  phone number
- **Remarks:** remarks about the airport's communications

### Runways and Helipads

![Runways with the wind on each, and the weather stations](images/airport-runways-weather.webp#only-light){ .screenshot }
![Runways with the wind on each, and the weather stations](images/airport-runways-weather-dark.webp#only-dark){ .screenshot }

Each runway has a row with:

- A runway icon drawn at the runway's heading, longer for longer runways
- Its ends, such as *13/31*, with **(RP)** if both ends have right traffic,
  or, for example, **(RP 31)** if only runway 31 has
- Its length and width, and its surface and condition

When there's a current METAR from the airport's own weather station,
FlightIntel adds the wind on each runway, using the end with a headwind, such
as *Rwy 31: 6 knots left x-wind, 4 knots gust factor*.

Helipads are listed the same way, under Helipads.

Tap a runway for its details:

![A runway's details](images/runway-details.webp#only-light){ .screenshot }
![A runway's details](images/runway-details-dark.webp#only-dark){ .screenshot }

- **The runway:** its dimensions, surface type and treatment, and edge lights
- **Each end:** its magnetic heading, elevation, traffic pattern direction,
  markings, approach lights, REIL, glideslope indicator, displaced threshold
  and arresting devices. **ILS type...** opens the end's instrument landing
  system: the localizer's frequency, identifier and course, the glideslope's
  frequency and angle, and the marker beacons. Parts the FAA lists as
  decommissioned, such as most marker beacons, aren't shown. The FAA no
  longer publishes the localizer's course width, so FlightIntel estimates it,
  marked *(est.)*: a localizer is set up to be 700 ft wide at the threshold,
  within 3° to 6°, so the width follows from the antenna's distance to the
  threshold. An LDA or SDF has no estimate.
- **Obstructions:** what stands in each end's approach, how high it is and how
  far it is from the end, and the slope needed to clear it
- **Remarks:** remarks for the runway and for each end

To also see the declared distances (TORA, TODA, ASDA and LDA), the touchdown
zone elevation, the threshold crossing height, the LAHSO distance, and the
centerline and touchdown zone lights, turn on **Show extra runway data** in
[Settings](settings.md#airport-details).

### Weather Stations

Up to five weather stations within your nearby radius, closest first. Each
shows its code and name, its frequency, its type (such as ASOS or AWOS-3P), and
either *On-site* or its distance and direction from the airport. Tap the
phone number to dial the station and hear its current conditions.

Once FlightIntel has a station's latest METAR, it adds the flight category,
any weather, the visibility, the wind and the ceiling or sky condition, such
as *VFR, 10.1 SM, winds calm, Sky clear*. A symbol shows the sky cover and
wind; see [Nearby and Favorites](weather.md#nearby-and-favorites) on the
Weather page.

Tap a station for its full [weather](weather.md). If there are more than five
stations, **More...** lists them all. If there are none, it says *No Wx
stations found nearby.*

### Remarks

The airport's most important remarks, such as those about the traffic
pattern or noise abatement. At an airport without a tower whose frequencies
aren't listed, the remarks about its communications show here too. Every
other remark is under **Additional remarks**, in Other Details.

### Home Airport

When you've set a [home airport](settings.md#home-airport): the distance from
it in nautical miles, the direction, and the initial magnetic bearing to fly
from it. When the bearing changes by 10° or more along the way, the final
bearing is shown too. On your home airport itself, it says *This is your home
airport*.

If you haven't set one, tap **Tap here to set home airport** to open
Settings. If the code you set doesn't match an airport, it says so.

### Nearby Facilities

![The navaids near an airport](images/nearby-navaids.webp#only-light){ .screenshot }
![The navaids near an airport](images/nearby-navaids-dark.webp#only-dark){ .screenshot }
![A navaid's details](images/navaid-details.webp#only-light){ .screenshot }
![A navaid's details](images/navaid-details-dark.webp#only-dark){ .screenshot }

What's around this airport, within your nearby radius:

- **Airports:** the other airports, closest first, as on the Nearby tab
- **FSS outlets:** the Flight Service Station outlets, each with its distance
  and direction, the name to call it by, such as *Oakland Radio*, and its
  frequencies. When an outlet transmits on a VOR, the VOR's frequency is
  listed with a T: listen on the VOR, and transmit on the outlet's frequency.
- **Navaids:** VORs, with the radial and distance from each to the airport,
  such as *r123/12.4NM*, and NDBs, with the magnetic course and distance to
  each, such as *045°M/8.1NM*. Each shows its identifier in Morse code. Tap
  one for its details: its class, frequency, TACAN channel, hours, power
  output, service volume, voice features, the FSS outlets on it, remarks, and
  **View NOTAMs**.

- **Obstacles:** the [Obstacles](obstacles.md) map and list, centered on the
  airport

### Airport Info

- **View NOTAMs:** the airport's current NOTAMs. See [NOTAMs](#notams).
- **View D-ATIS:** the digital ATIS, at airports that have one. See
  [D-ATIS](#d-atis).

### AeroNav Digital Products

- **d-CS page:** downloads the airport's page of the Chart Supplement and
  opens it in your PDF viewer. If the airport has no page, it says so.
- **Instrument procedures:** the airport's approaches, departures, arrivals
  and diagrams. See [Terminal procedures](charts-library.md#terminal-procedures).
  If it has none, it says *No instrument procedures available*.

### Charts

- **Sectional VFR** (named after the sectional the airport is on),
  **Low-altitude IFR** and **High-altitude IFR:** open that chart centered on
  the airport, from VFRMap, inside the app
- **Class B airspace:** for each Class B airport within 50 NM, downloads the
  FAA's enhanced Class B airspace graphic and opens it in your PDF viewer

### Airport Operations

How the airport is used and run:

- **Operation:** public or private use
- **FAA code**, **Local time zone** and **Activation date**
- **Airspace:** the class of airspace at the airport, and the hours of any
  part-time airspace, such as *CLASS C SVC 0600-0000; OTHER TIMES CLASS E*
- **Control tower**, and **Tower radar** where the tower has radar
- **Wind indicator**, **Segmented circle**, and **Beacon** with its colors
- **Airport lighting** and **Beacon lighting:** their schedules, such as
  *SS-SR* for sunset to sunrise
- **Landing fee**
- **Magnetic variation:** as published, with its year. If the FAA doesn't
  publish one, FlightIntel works out today's, marked *(actual)*.
- **International entry**, **Customs landing rights**, **Civil/military joint
  use**, **Military landing rights** and **Medical use**, when they apply

### Airport Services

- **Fuel available**, **Airframe repair** and **Power plant repair**
- **Other services:** bottled and bulk oxygen; the FAA region, air route
  traffic control center and Flight Service Station; the NOTAM facility and
  whether NOTAM D is available; and phone numbers for clearance delivery,
  Lifeguard flights, TIBS and the DC SFRA

### Other Details

![Sunrise and sunset at an airport](images/sunrise-sunset.webp#only-light){ .screenshot }
![Sunrise and sunset at an airport](images/sunrise-sunset-dark.webp#only-dark){ .screenshot }

- **Ownership and contact:** the owner and manager, with their addresses and
  phone numbers
- **Aircraft operations:** the number of based aircraft by type (single
  engine, multi engine, jet, helicopters, gliders, military and ultralights)
  and annual operations (commercial, commuter, air taxi, general aviation and
  military), with the date they were counted
- **Additional remarks:** every remark the FAA lists for the airport
- **Attendance:** the months, days and hours the airport is attended
- **Sunrise and sunset:** today's morning civil twilight, sunrise, sunset and
  evening civil twilight, in local time and UTC, and the current time in
  each. It also says whether it's day or night right now, both under FAR 1.1
  for logging flight time and under the rules for carrying passengers at
  night. In the far north, it says when the sun doesn't rise or set.

The bottom of the screen shows the dates the airport's data is effective.

## NOTAMs

![An airport's NOTAMs](images/notams.webp#only-light){ .screenshot }
![An airport's NOTAMs](images/notams-dark.webp#only-dark){ .screenshot }

**View NOTAMs**, on an airport's or a navaid's details, opens its current
NOTAMs. The title bar names the location and says how long ago the list was
fetched, such as *Mineta San Jose Intl · just now*. FlightIntel keeps a list
for 15 minutes before it fetches it again. Tap the refresh button, or pull
down, to fetch the latest at any time.

### Finding the ones that matter

NOTAMs are grouped by what they're about: **Runways**, **Taxiways and
aprons**, **Aerodrome**, **Procedures and charts**, **Navaids**,
**Airspace**, **Communications**, **Obstacles**, **Services** and **Other**.
FDC NOTAMs go in the group they're about too, such as an instrument
procedure's in **Procedures and charts**. Tap a group's heading to fold it
away, and again to open it. A navaid's screen shows its **Navaids** NOTAMs.

Two rows of chips at the top narrow the list, each with how many NOTAMs it
holds:

- **All**, **In effect** and **Upcoming:** every NOTAM, only those in
  effect now, or only those yet to start
- **The groups:** tap one to see only that group, and tap it again to see
  them all

Badges at the top of each NOTAM say what to look for first:

- **New:** it wasn't there the last time you opened this location's NOTAMs.
  FlightIntel remembers what you saw at each location for 30 days.
- **Closure** and **Out of service**, in red, and **Limited**, **Active** and
  **Work in progress:** what's become of what the NOTAM is about
- **When it applies:** **In effect**; **Ends in 18 h** when it ends within a
  day; **Permanent**; or **Starts in 2 d** for one yet to start

Then come its number, with its ICAO number in parentheses, such as
*12/020 (A1904/26)*, and *FDC* in front of an FDC NOTAM; its text; and,
below:

- **Schedule:** the times it applies, for a NOTAM that applies only at
  certain times, such as *Schedule: DLY 1500-0600*
- **Levels and limits** when they're out of the ordinary: the levels it
  covers, such as *SFC – FL030*, *IFR only* or *VFR only*, and a radius
  other than the usual 5 NM
- **When it's in effect**, such as *4 Dec 17:10Z – 30 Jan 2027 23:59Z est.*,
  with *est.* when the end time is an estimate and *permanent* when it has
  none
- **When it was issued,** and last updated

Times are in UTC. With **Show local time** turned on in
[Settings](settings.md#miscellaneous), an airport's NOTAMs show its own local
time instead, such as *13 Dec 20:56 PST*.

### Plain language and the ICAO format

![A NOTAM in plain language, with its ICAO format](images/notam-details.webp#only-light){ .screenshot }
![A NOTAM in plain language, with its ICAO format](images/notam-details-dark.webp#only-dark){ .screenshot }

**Plain language**, in the screen's menu, writes out the contractions
NOTAMs use: *NAV ILS RWY 28R U/S* reads *NAVIGATION ILS RUNWAY 28R
UNSERVICEABLE*. FlightIntel remembers your choice.

Each NOTAM has its own menu, the three dots at its top right:

- **Copy** and **Share:** the NOTAM as text, as it was issued, even when it
  shows in plain language
- **Show ICAO format:** the NOTAM as it's published internationally, with
  its Q-line and lettered items, for NOTAMs that have one. **Hide ICAO
  format** puts it away.

### On the map

![A NOTAM on the map](images/notam-map.webp#only-light){ .screenshot }
![A NOTAM on the map](images/notam-map-dark.webp#only-dark){ .screenshot }

**Show on map**, on a NOTAM that says where it is, such as an obstacle, a
drone area or an airspace, opens a map with what it covers in red: its
circle, area, route or points. An obstacle shows its height above sea level
and, in parentheses, above the ground, as on the [Obstacles](obstacles.md)
map.

When it's near the airport, the airport is on the map too, with a dashed line
to the NOTAM and its distance and direction from the airport, such as
*8.6 NM N*. When the NOTAM gives its position from another place, such as
*6.6NM NE PAO*, the line starts there instead.

## D-ATIS

![An airport's D-ATIS](images/datis.webp#only-light){ .screenshot }
![An airport's D-ATIS](images/datis-dark.webp#only-dark){ .screenshot }

**View D-ATIS** shows the airport's digital ATIS: which information is
current, such as *Information K is current*, when it was issued, and its text.
Airports with separate arrival and departure ATIS show both. FlightIntel keeps
it for 5 minutes; pull down to fetch the latest.
