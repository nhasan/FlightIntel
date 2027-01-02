# Airports

Open **Airports** to find a field near you, look up a destination or
compare airports on a map. The downloaded airport data covers public and
private airports, heliports, seaplane bases and other landing facilities.
You can search it offline. Weather reports, [NOTAMs](#notams),
[TFRs](tfrs.md) and [D-ATIS](#d-atis) have their own update times.

## Nearby and Favorites

![Airport cards and filters on the Nearby list](images/airports-nearby.webp#only-light){ .screenshot }
![Airport cards and filters on the Nearby list](images/airports-nearby-dark.webp#only-dark){ .screenshot }

The Airports screen opens on **List**. Choose **Nearby** or **Favorites**,
then tap **Map** to see the same airports plotted. Nearby and Favorites
each keep their own filters, sort order, list position and map view.

- **Nearby** lists airports around your device, closest first. Change
  **Nearby radius** in [Settings](settings.md#location-settings). The
  default is 30 nautical miles (NM). FlightIntel can start with the last
  known position and [updates the list](getting-started.md#how-the-nearby-lists-update)
  after about 500 meters of movement.
- **Favorites** starts in airport name order and includes saved airports
  at any distance. If FlightIntel already has location access, it can
  show distances and courses here too. Favorites and
  [Search](#airport-search) work without location.

Tap a card to open [Airport Details](#airport-details). Tap its heart to
add or remove a favorite without opening the airport. If you remove one
from the list or map by mistake, tap **Undo**. Once you have favorites,
Airports starts there unless you turn on **Always show nearby** in
[Settings](settings.md#startup-settings).

### Filter and sort

To compare runways at public airports with fuel listed, tap
**Public** and **Fuel**, then on **List** open **Sort airports** and choose
**Longest runway**. The longest published runway comes first. Helipads
don't count toward runway length. Airports without runway lengths come last.

Add **Towered** to require a tower on site. The count shows how many
airports match out of the total. Tap a checked filter to remove it.
Clearing filters keeps your sort order. You can also sort by **Airport
name** or **Identifier**, or return to **Nearest first** on Nearby.

### Read an airport card

- The code is the ICAO identifier when available, otherwise the FAA
  identifier. Blue means towered and magenta means non-towered. The
  subtitle includes the city and state, facility type where applicable,
  and use. Look for **Military** or **Joint use** badges.
- *8.2 NM ESE · 103° M* gives distance, direction and initial magnetic
  course from the reference point. Elevation is in feet above mean sea
  level (MSL).
- Look for Tower and Ground (sometimes **TWR** and **GND**) at towered
  fields. Other cards show CTAF or, when absent, UNICOM. **ATIS** can
  appear on either. **Multiple** means a service has several channels.
  Open the airport and check [Communications](#communications) for the
  assignments.
- The bottom line gives the longest runway's ID and length in feet and
  the fuel types listed. A heliport can show its largest pad and dimensions.
  At a non-operational field, the status replaces these facts and the
  frequencies.

**RP** lists published right-traffic ends at public fields with no tower
or a part-time tower. It can include shorter runways. For example, if the
card shows *Rwy 09/27* and *RP 18*, the right-traffic entry refers to
runway 18 on another strip at the same airport.

## Airport map

![Nearby airports with runway patterns and FAA labels](images/airports-map.webp#only-light){ .screenshot }
![Nearby airports with runway patterns and FAA labels](images/airports-map-dark.webp#only-dark){ .screenshot }

Tap **Map** or swipe left from the list. The dashed circle marks the
nearby search radius. On Favorites the map fits the matching saved
airports. Drag to pan, pinch or double-tap to zoom, and tap **List** to
return. After moving the map, use the lower-right location or fit button
to bring the search area or favorites back into view.

Tap a symbol or any line of its label to see the airport card. Tap the
card to open details. Back returns to the card. To see another airport
under the same symbol, close the card and tap the spot again.

Open **Airport symbols** at the lower right for illustrated examples.
The airport data comes from your device. New background tiles need a
connection.

### Runway symbols

The map shows runway patterns north up. Blue and magenta have the same
tower meanings as on the cards. A dark gray symbol indicates unknown
tower status. The legend also identifies foreign airports outside a US
flight information region.

- A **filled circle** normally represents a hard runway of 1,500 to 8,069 ft
  with up to two plotted runways. White bars show the layout where
  headings are available.
- **Outlined runways** appear when a hard runway reaches 8,070 ft or
  the pattern has at least three plotted runways.
- An **open ring** can indicate a soft, short or unknown runway. A double
  ring marks a military or joint-use field in this group. The legend
  shows separate symbols for private fields, heliports, ultralight parks,
  seaplane bases, mixed land and water runways and closed facilities.
- **Ticks** on a circle indicate listed fuel. Some symbols omit the ticks,
  so check the card for fuel types. A **hollow star** above the symbol
  indicates a beacon scheduled from sunset to sunrise.

The bars show relative lengths. FlightIntel resizes compact or large
patterns, spaces parallels evenly and uses a schematic layout when runway
coordinates are missing. Paved fields omit separate grass strips. Tap
the card for published dimensions.

### Read a map label

Map labels use FAA identifiers. For example, **SJC** on the map can open
a **KSJC** card. Zoom in for the name, frequencies and right-traffic ends
as space allows.

In `285  *L  72`, **285** is field elevation in feet MSL and **72** means
a longest runway of about 7,200 ft. **L** indicates sunset-to-sunrise
lighting. **\*L** means runway lights are listed and the hours or
limitations need checking. A dash means the figure isn't shown.

**CT** identifies the tower frequency. A star **beside that frequency**
marks a part-time tower. A circled **C** marks CTAF, including when it
shares a tower frequency. An unmarked advisory frequency is UNICOM.
You may also see ATIS or an on-field weather frequency. **Pvt** marks
private use.

## Airport search

1. Tap the magnifying glass on **List** or **Map** and enter at least three
   characters. Try `SJC`, `KSJC` or `San Jose`. When available, tap the
   microphone in an empty field for voice search.
2. Choose from up to 50 suggestions. Exact FAA and ICAO matches come first,
   then identifiers beginning with your entry, then name and city matches.
   Tap the heart to change a favorite without leaving search.
3. To compare all matches, use **View full results** or the keyboard's
   **Search** key. You get full airport cards, initially in **Relevance**
   order, with the same filters as the list. Swipe down to reveal the
   controls again. Nationwide search results omit distance and course.

Clear the field to see up to five recent searches and airport selections.
Tap a search to run it again or an airport to open it directly. Remove
one entry or tap **Clear all** to clear just the airport history.

## Airport details

### The header

![Airport Details with quick links and primary frequencies](images/airport-details.webp#only-light){ .screenshot }
![Airport Details with quick links and primary frequencies](images/airport-details-dark.webp#only-dark){ .screenshot }

Tap an airport card or search suggestion. The header identifies the field,
its use, tower and operating status. Tap the heart to change a favorite
or the map icon to open the airport's coordinates in your maps app.

**Elevation** and traffic pattern altitude (**TPA**) are both in feet MSL.
FlightIntel adds the published pattern height to field elevation. When
that height is unavailable, **TPA (est.)** uses 1,000 ft above the field.

- **NOTAMs** opens the [full list](#notams) at the top.
- **Charts** jumps down to [Charts & publications](#charts-publications).
- **TFRs** appears with a count when there are
  [restrictions within 50 NM](tfrs.md#nearby-tfrs).

Pull down starting at the top to refresh weather, NOTAMs and nearby TFRs
together. This includes D-ATIS while expanded. Check saved-data warnings
and use **Retry** beside the affected section to check just that source.

The **Airport data expired** warning refers to the downloaded airport
database. Its 28-day cycle dates appear at the bottom. Use
[Downloads](downloads.md#install-or-update-a-cycle) to update it.

### Switch airports

Tap the magnifying glass in Airport Details for **Switch airport**.
Choose a different airport to replace the one you're viewing. Choosing
the same airport or backing out leaves your page as it was.

You can also switch while comparing frequencies, contacts, procedures,
chart layers or nearby weather and obstacles. The picker shows which
page will open at the new field. On airport NOTAMs and Nearby TFRs,
tap the title and arrow to switch. The magnifying glass there searches
the notices.

To keep the first airport in your Back history, open **Nearby facilities**
and choose **Airports**. Tap a neighbor or use regular search there.

### Communications

![Frequencies grouped by service in Communications](images/airport-communications.webp#only-light){ .screenshot }
![Frequencies grouped by service in Communications](images/airport-communications-dark.webp#only-dark){ .screenshot }

The **Communications** card in Airport Details shows Tower, Ground, ATIS,
CTAF and UNICOM where published. A single frequency appears directly.
When you see a count such as **2 freqs**, tap it for the channels and
their published assignments. Tap another count to switch services or the
same count to close the list.

Tap **All frequencies** to open **Frequencies**. At a busy airport, check
each frequency's assigned runway, sector, arrival or departure. A shared
channel may list several uses.

- **Local frequencies** includes airport channels and their uses. Look
  for **ATC hours** by service and season.
- **Approach and departure** and **Center frequencies** show the facilities
  serving the airport and published assignments, including altitude
  ranges where available.
- Look for **Emergency** and **Remarks**. Expand **Airspace and radar**,
  **Additional frequencies** or **UHF** for the remaining channels.

### Contacts

![Airport and air traffic control phone numbers on Contacts](images/airport-atc.webp#only-light){ .screenshot }
![Airport and air traffic control phone numbers on Contacts](images/airport-atc-dark.webp#only-dark){ .screenshot }

Tap **Contacts** or swipe from **Frequencies** when both tabs are
available. At fields without primary frequencies the Communications
shortcut can take you straight to **Contacts**. You can also use
**Airport information** → **Services** → **All contacts**.

- **Airport contacts** lists the manager and owner. See **Ownership and
  contact** in Airport Details for mailing addresses.
- **Air traffic control** groups offices by facility and distinguishes
  duty and business numbers where published.
- **Clearance delivery** keeps any conditions with the applicable phone
  number.
- **Flight service** lists the assigned station's phone numbers. Expand
  **Regional and national contacts** for additional numbers.

Tap a dialable row to open the phone app. An entry with no single number
to dial stays readable. To compare numbers at another airport, tap
**Switch airport** while on Contacts.

### Runways and helipads

![Runway dimensions and wind information in Airport Details](images/airport-runways-weather.webp#only-light){ .screenshot }
![Runway dimensions and wind information in Airport Details](images/airport-runways-weather-dark.webp#only-dark){ .screenshot }

Runways and helipads have separate groups, each longest first.
The runway icon follows the magnetic heading when available. Longer
runways have longer icons. Read the row for both end identifiers,
right-traffic ends (**RP**), dimensions, surface and condition.

**Read the wind line.** FlightIntel uses a current directional wind from
the airport's own METAR. The heading shows the station and observation
age. A row such as *Rwy 31 · 6 kt left crosswind* identifies the end with
a headwind component and which side the crosswind comes from. When gusts
are reported, the displayed gust factor is half the difference between
gust and sustained speeds, rounded to whole knots.

Saved reports, observations over three hours old and winds without a
usable direction don't supply runway winds. A nearby station's report
can't fill in for the airport's own. Helipads have no wind calculation.

Tap a helipad for its surface, markings, lighting and applicable remarks.
Tap a runway to compare both ends.

### Runway details

![Runway details with values for each end](images/runway-details.webp#only-light){ .screenshot }
![Runway details with values for each end](images/runway-details-dark.webp#only-dark){ .screenshot }

- **Wind components** compares headwind or tailwind and crosswind for
  each end when the on-field observation is usable.
- **Runway ends** compares magnetic heading, elevation, traffic pattern,
  gradient, displaced threshold, markings and arresting devices.
- **Approach aids and lighting** includes visual glide slope, approach
  lights, runway end identifier lights (REIL), RVR equipment, centerline
  and touchdown lights.
- **Declared distances** shows TORA, TODA, ASDA and LDA where published.
  Look here too for threshold crossing height, touchdown zone elevation
  and LAHSO distance. Tap the information icon for the definitions.
  A dash means a value is missing for that end.
- **Obstructions** lists the object, height, distance, offset, marking,
  lighting and clearance slope when supplied. **Remarks** keeps notes
  with the runway, individual end or airport lighting.

**Landing system.** Under **Approach aids and lighting**, tap a linked
system for the desired end. The summary can include the identifier,
category, class, localizer frequency, magnetic course, glide slope angle
and DME channel. Localizer course width marked *(est.)* is an estimate.

The equipment sections show database status and effective dates for the
localizer, glide slope, DME and marker beacons where available. Amber
flags restrictions or VFR-only status and red flags shutdowns. These
are database entries. Tap **View airport NOTAMs** for the airport's
notice list.

### Key NOTAMs

Look near the runway and weather sections for **Key NOTAMs**. It summarizes
runway field conditions and selected closures and outages affecting the
runways, aerodrome or navaids. Active notices appear first, followed by
those due to apply within 24 hours.
{ #airport-info }

For a field condition report, the summary can include the runway, condition
codes, surface condition and reported braking action. **Observed** gives
the age of the observation. For a scheduled notice, *Active for 2 h* means
two hours **remain** in the current window.

Tap a summary to jump to the notice in the full list. Its group opens
and the notice is highlighted briefly. If the notice has expired or
disappeared, the list stays available.

The section disappears after a successful check with no key notices.
Other notices can still be present. Tap **NOTAMs** in the header for
[all subjects](#notams), including taxiways and procedures.

### Weather stations

Airport Details shows up to three of the closest stations within your
nearby radius. **On-site** marks the airport's own station or one at the
same position. Other distances and courses start at the airport.

Look for the station ID, type, frequencies and, when a METAR is available,
the [weather symbol and summary](weather.md#read-a-station-card).
Tap the phone number to open the dialer, the heart to change a **Weather**
favorite or the card to open the [station reports](weather.md#metar).

Tap **Nearby weather** for the full list and map, even when the preview
already fits all stations. To compare conditions around another airport,
tap the title and arrow on Nearby Weather. To change only the reporting
station, use **Switch station** on the station report.

On a metered connection with **Use mobile data** off, the preview uses
saved weather only. Opening a station can still fetch its reports.
See [Using mobile data](weather.md#using-mobile-data).

### Remarks

The main **Remarks** card includes operational notes, such as traffic
pattern or noise abatement remarks. For more, expand **Additional remarks**
under **Airport information**. Runway and lighting notes stay with the
landing area. Attendance and contact notes appear with their own entries.

### Charts & publications

![Charts, publications and nearby facilities in Airport Details](images/airport-info.webp#only-light){ .screenshot }
![Charts, publications and nearby facilities in Airport Details](images/airport-info-dark.webp#only-dark){ .screenshot }

Tap **Charts** in the header to reach this section directly.
{ #aeronav-digital-products }

- **Chart Supplement** opens the airport's [PDF page or pages](charts-library.md#chart-supplement-pages).
- **Instrument procedures** lists available approaches, departures,
  arrivals and diagrams. See [Terminal procedures](charts-library.md#terminal-procedures).
- **VFR & IFR charts**{ #charts } opens
  [Airport Charts](charts-library.md#airport-charts) centered on the airport.
- Look for an airspace graphic for each Class B area with a listed
  airport within 50 NM.

A missing index can offer **Downloads**. **No page for this airport** or
**None available** means the corresponding publication isn't listed.

### Nearby facilities

![Nearby Navaids measured from the selected airport](images/nearby-navaids.webp#only-light){ .screenshot }
![Nearby Navaids measured from the selected airport](images/nearby-navaids-dark.webp#only-dark){ .screenshot }

These searches use the selected airport's coordinates and work without
device location. **Nearby radius** in Settings applies to airports,
navaids and FSS outlets.

- **Airports** opens the usual filters and **List** and **Map** tabs.
  The reference airport stays marked on the map and is excluded from
  the list and count. Tap its symbol to bring up its card.
- **Navaids** opens nearest first. Sort by **Identifier**, **Name** or
  **Type**, or tap **Map**. The center dot marks the airport. Zoom in
  for tuning, name and Morse code. Tap overlapping symbols again to
  cycle through the stations.
- **Obstacles** opens the [obstacle map and list](obstacles.md) centered
  on the airport. The area visible on that map determines the list.
- Expand **FSS outlets** for Flight Service Station outlets, closest first.
  Each row gives the radio call, channels and location. Outlets less than
  1 NM away are **On-site**. Look for receive (**R**) and transmit (**T**)
  suffixes and any associated navaid frequency. A row with an arrow opens
  that navaid directly.

### Navaid details

![Navaid Details with tuning and facility information](images/navaid-details.webp#only-light){ .screenshot }
![Navaid Details with tuning and facility information](images/navaid-details-dark.webp#only-dark){ .screenshot }

Tap a navaid card on the list or map. Check the identifier, type and name,
especially when stations share an identifier. The card can include Morse
code, frequency in MHz or kHz, and a channel.

The **From** row gives the distance, direction and initial magnetic
course from the airport to the station. **Radial to** runs the other way.
For a VOR, VOR/DME, VORTAC or TACAN, a label such as *ABC R-123* gives
the radial from the station toward the airport, using the station's
published variation.

Look under **Facility information** for class, service volumes, hours,
power and voice features. Review the communications, associated outlets,
remarks and any limitations. Tap **View NOTAMs** for
[notices about this equipment](#notams).

## Airport information

Expand each group separately in Airport Details. Back from a linked
screen returns to your place with the same groups open.

### Airport operations

**Operations** includes the airport's use, distance from the city center,
FAA code, time zone, activation date, airspace, tower and radar details.
Look here for the wind indicator, segmented circle, beacon, lighting
schedules and landing fee. Magnetic variation shows the published year
when available. A calculated value is marked *(actual)*.

Scroll to **Attendance** within Operations for seasons, days, hours and
exceptions. **Not listed** means no schedule or remarks were provided.
An explicit **Unattended** entry has a different meaning. These are
published schedules, with no live staffing check.

### Airport services

Expand **Services** for fuel, airframe and powerplant repair, storage,
oxygen and additional services. **None listed** means no entry was found
for the service.

The FAA and flight service entries include the region, air route traffic
control center, NOTAM facility, NOTAM D availability and assigned flight
service station when supplied. Tap the NOTAM facility to open this
airport's notices, or **All contacts** for the phone directory.

### Other details

- Expand **Ownership and contact** to select a manager's or owner's
  name and mailing address. Tap a dialable phone number to open the
  phone app.
- Expand **Additional remarks** to read the remaining notes. With ten
  or more, tap **Find** and enter a phrase. The count is the number of
  matching remarks. Closing Find or collapsing the group clears the search.

### Sunrise and sunset

![Sunrise, sunset and night windows in local time and UTC](images/sunrise-sunset.webp#only-light){ .screenshot }
![Sunrise, sunset and night windows in local time and UTC](images/sunrise-sunset-dark.webp#only-dark){ .screenshot }

Expand **Sunrise and sunset** to compare the current time, civil dawn,
sunrise, sunset and civil dusk in airport local time and UTC. The
preferred time zone comes first. **⁻¹** and **⁺¹** mark the previous
and following day relative to the airport date above the table.

FlightIntel calculates the times offline. If the airport time zone is
unavailable, it shows UTC alone. At high latitudes you may see continuous
daylight, the sun below the horizon all day or a missing twilight event.

**Night flying** shows separate time windows. The app uses civil dusk to
civil dawn for **Flight logging**. For **Passenger night currency** it
uses one hour after sunset to one hour before the following sunrise.
Look for the next change beside each window. The app calculates times
only and can't determine pilot currency.

### Home airport

**Home airport** shows the distance, direction and initial magnetic
bearing from your home airport to this field. A final bearing appears
when it differs by at least 10°. At home you'll see **This is your home
airport**.

Tap **Set home airport** or **Change home** to open
[Settings](settings.md#home-airport). Return to the airport to see the
updated comparison.

## NOTAMs

![Airport NOTAMs grouped by subject with time and filter controls](images/notams.webp#only-light){ .screenshot }
![Airport NOTAMs grouped by subject with time and filter controls](images/notams-dark.webp#only-dark){ .screenshot }

Tap **NOTAMs** at the top of Airport Details, or tap a
[key notice](#key-notams) to start there. On **Navaid Details**, use
**View NOTAMs**. The navaid list matches the selected radio and its
components. For example, a VOR/DME can show separate VOR and DME outages.
For airport landing systems, use the airport list.

The title identifies the airport or navaid. Below it, check how long ago
FlightIntel fetched the notices. It reuses a download for 15 minutes.
To check sooner, pull down starting at the top of the list.

If a refresh fails, FlightIntel keeps the last readable notices on screen.
It can also load a saved copy less than 24 hours old. Look for **Saved
NOTAMs from** and the original time on the list and map. Tap **Retry**
to make another request.

### Finding the ones that matter

Tap a subject heading to fold or reopen its notices. Within each group,
active closures and outages come first. FDC notices appear with their
subject, such as **Procedures and charts** for an approach amendment.

To check for runway closures two hours from now, combine a time preview
with the status and subject filters.

1. Tap **+2h**, then **Active**.
2. Tap **Closures & outages**. This keeps notices marked **Closure** or
   **Out of service**.
3. If there's more than one subject, open **Subject** and choose
   **Runways**. Swipe the row sideways if needed.
4. Tap **Search** to narrow the results further, for example to a runway
   number. Search checks the identifier, subject, original text, expanded
   wording and ICAO text. Both `RWY` and `runway` can find a runway notice.

Each count reflects the other choices. **Upcoming** shows notices due
to start or resume later. **All** in the status row removes the status
limit. Swipe down anywhere in the list to bring hidden controls back.

**To widen the results**, choose **All** in the Subject menu to remove
only the subject. **Clear filters** keeps the search and preview.
**Now** keeps the other choices. To start over, tap **All** in the
status row while it's already selected. That clears the search and
filters, returns to Now and opens folded groups.

### Preview a time

**+2h** and **+6h** capture a fixed instant. If you tap **+2h** at
14:00 UTC, the preview stays at 16:00 UTC until you change it. Tap
**+2h** again to move it to two hours from the current time.

Tap **Custom** to choose or type a date and enter a future time in
24-hour format. Check the zone shown, then tap **Preview**. Choose
another time if a clock change skips or repeats that hour.

The preview recalculates the downloaded notices. It can't include
notices published later. The selected time follows you onto the map
and stays fixed through refreshes. The fetch age still uses the live
clock. Tap **Now** on the list to resume live timing.

To compare another airport at the same instant, tap the airport NOTAM
title and arrow to **Switch airport**. This opens the new list at the top
with the same preview and clears the previous search and filters.

### Changes since the last visit

**New** means the previous list didn't include that identifier.
**Modified** means the same identifier now has different content, such
as changed text, dates, schedule or geographic limits. A new update
timestamp alone doesn't count. Select both to see either kind of change.
The buttons appear when there are matching changes or a selection to clear.

The first successful visit establishes the comparison for next time.
FlightIntel compares the whole list before applying your filters.
Refreshing keeps the comparison with the previous visit. Reading the
Key NOTAMs preview or opening a map leaves that history alone. Each
airport and navaid has its own history, which expires after 30 days
without a visit.

### Reading a notice

The card identifies the notice and, where available, the runway or taxiway
and ICAO number. **Unverified** flags information awaiting confirmation.
Read the date range below the text for the full effective period and
look for separate issue, update and observation times.

- **Starts in** gives the time to the effective start. **Ends in** or
  **Est. end in** counts down to final expiration. An estimated end also
  carries *est.* beside the date.
- **Active for** gives the time left in a scheduled window. **Next in**
  counts down to the next one. A window can end well before the notice
  expires. Countdown badges appear for intervals under 10 days.
- **Check schedule** means FlightIntel couldn't interpret the schedule.
  A notice with that warning can appear under **Active** throughout its
  effective period. Read the original schedule for the applicable times.

Choose **UTC** or **Local** under [Display time](settings.md#display-time).
For an airport, Local uses its time zone when known. Navaid NOTAMs and
airports without a known zone use the device's local time. The published
schedule keeps its original UTC clock times.

### Plain language and the ICAO format

![Runway closure NOTAM with Raw selected](images/notam-details.webp#only-light){ .screenshot }
![Runway closure NOTAM with Raw selected](images/notam-details-dark.webp#only-dark){ .screenshot }

FlightIntel expands familiar contractions by default. For example,
*RWY 06 CLSD* reads *RUNWAY 06 CLOSED*. Use the buttons on each card to
compare versions.

- **Raw** shows the original wording. Tap again for plain language.
- **ICAO** adds the international message, including its Q-line and
  lettered items, when supplied.
- **Q-line** shows additional limits such as flight levels, flight rules
  or radius when available.

These choices are independent for each notice. They follow the notice
between the list and its map. Tap **Copy** or **Share** to use the
original wording with the identifier and effective period, even while
reading the expanded text.

### On the map

![A single NOTAM with its location marked in red](images/notam-map.webp#only-light){ .screenshot }
![A single NOTAM with its location marked in red](images/notam-map-dark.webp#only-dark){ .screenshot }

Tap **Map** on a notice to see its points, route, circle or area in red.
The button appears when FlightIntel can identify the notice uniquely
and draw its location. Notices with missing or duplicate identifiers
remain readable without a map link or change badge.

- Obstacle heights are in feet MSL, with height above ground (AGL) in
  parentheses.
- A blue dot marks an airport or navaid used as a reference. A dashed
  line gives the distance and magnetic direction from that point, for
  example *8.6 NM N*. The reference can differ from the airport whose
  notices you opened.

Tap **View notice**, a red symbol, height label, route or shaded area to
read the notice over the map. Swipe the panel down to return to the
same map view. The lower-right controls include the legend and **Fit
NOTAM and references**. Back from the map returns to your place in the
list and briefly highlights the notice.

## D-ATIS

![An expanded D-ATIS report in Airport Details](images/datis.webp#only-light){ .screenshot }
![An expanded D-ATIS report in Airport Details](images/datis-dark.webp#only-dark){ .screenshot }

At supported airports, expand **D-ATIS** below the frequencies in the
**Communications** card. FlightIntel loads the digital ATIS when you open
the section. Look for a combined report or separate arrival and departure
reports. On a wide screen the two reports can appear side by side.

Each report shows the information letter, its phonetic name and the
**Issued** time when available. **Fetched** beside the airport code
tells you when FlightIntel received the reports. The times follow
[Display time](settings.md#display-time), with **Local** using the
device's zone.

The plain-language view expands contractions and decodes weather groups.
Tap **Raw** on either report to see the original. The other report keeps
its own setting. **Copy** and **Share** use the original report with its
line breaks in either view.

FlightIntel reuses D-ATIS for five minutes. Tap the refresh icon in the
section to check just D-ATIS, or leave it expanded and pull down at the
top of Airport Details to refresh all reports. If an update fails, check
the **Saved** time and tap **Retry**. A successful check can also report
that no D-ATIS messages are available.
