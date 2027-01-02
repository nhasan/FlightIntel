# TFRs

Open **TFRs** from the menu to browse temporary flight restrictions
nationwide. To check a destination, open its
[Airport Details](airports.md#airport-details) and look for **TFRs** with
a nearby count beside **Charts**.

!!! warning
    FlightIntel may show an incomplete list of TFRs. Don't use it for flight
    planning. For the latest information, call Flight Service at 1-800-WX-BRIEF.

## The list

![TFR cards with time choices and nationwide filters](images/tfr-list.webp#only-light){ .screenshot }
![TFR cards with time choices and nationwide filters](images/tfr-list-dark.webp#only-dark){ .screenshot }

Each card gives the NOTAM number, type, name and location, followed by
the effective dates, schedule and altitude limits when available. Tap a
card to read the [full notice](#a-tfrs-details).

With location access, FlightIntel uses your device's position when you
open or refresh the nationwide list. The nearest restrictions come first.
At the same distance, active notices come first. Notices without mapped
areas come last. The order may change as a position becomes available.
Without a position, the most recently modified notices come first and
distances are omitted.

Distances in nautical miles and magnetic directions refer to the **nearest
point** of an area that hasn't expired. For example, a large restriction
can appear high on the list even if its center is far away. **Over your
location** means the position falls inside the outline. The altitude
limits appear separately.

### Nearby TFRs

**TFRs · 2 nearby**, for example, means two notices have mapped areas
within **50 NM** of the airport. This radius stays the same when you change
the nearby radius in Settings. The count includes active and upcoming
restrictions and those with uncertain schedules. A successful check with
zero matches hides the button. If the check fails, look for a warning and
**Retry**.

Tap the count to open a list such as **TFRs near KTTN**, nearest first.
Distances start at that airport, even if you're elsewhere. **Over airport**
means the outline includes the airport. The search needs the airport's
coordinates and works without device location.

To compare two airports at the same time, choose a [preview](#times), then
tap the title and arrow to **Switch airport**. The new airport opens on
the same tab at the same instant, with a fresh search and map. Back takes
you to the new airport's details.

### Filters

![State choices and the number of matching TFRs](images/tfr-filter.webp#only-light){ .screenshot }
![State choices and the number of matching TFRs](images/tfr-filter-dark.webp#only-dark){ .screenshot }

On the nationwide **List** or **Map**, tap **State**, **Type** or **Status**
to narrow the results. For example, choose a state, then open **Type** to
see how many notices of each kind match. Each count takes the other
selections and your search into account.

- **Active** shows restrictions in effect at the selected time.
- **Upcoming** includes restrictions that start later and recurring ones
  between windows.
- **All** in **Status** also includes **Check schedule**. FlightIntel
  couldn't determine the timing for these notices. See the original text.

Tap a selected menu and choose **All** to clear just that choice. FlightIntel
remembers the three nationwide choices on your next visit. They don't
apply to Nearby TFRs.

On either list, swipe down to bring the filters back. Swipe a row sideways
if controls are out of view. With multiple filters selected, or when a
filter hides all results, **Clear filters** removes the filter choices,
including changes, while keeping your search and preview.

### Search and changes since your last visit

Tap **Search** on either tab. Try part of a NOTAM number, a city, a reason
or a phrase from the instructions. Search checks the original and decoded
wording, so you can try `EMERG` or `emergency`. It ignores capitalization
and line breaks. On the map, pause after typing to fit the matches.
Closing search leaves the filters and time in place.

**Since last visit** appears when there are matching changes or you've
selected a change filter. These filters apply only to this visit.

- **New** matches a NOTAM number absent from the previous visit.
- **Modified** matches the same number with changed content, such as a
  revised boundary, schedule, altitude or instruction.
- Select both for either kind of change. Tap each again to turn it off.

The first successful visit gives FlightIntel a list to compare against.
It keeps separate histories for the nationwide list and each airport,
and forgets each after 30 days without a visit. Checking the count in
Airport Details leaves that history alone. Refreshing keeps the same
comparison until you leave. Changes in your position or the passage of
time don't mark a notice as modified.

## Times

Choose **UTC** or **Local** under **Display time** in
[Settings](settings.md#display-time). For TFRs, Local uses the device's
time zone, including when you open them from an airport in another zone.

1. Tap **+2h** or **+6h** to preview that many hours from now. The time
   stays fixed. Tap the same choice again to recalculate from now.
2. For a specific time, tap **Custom**, choose or type a date, enter a
   future time on the 24-hour clock in the zone shown and tap **Preview**.
   Choose another time if the clock skips or repeats that hour.
3. Read the preview time above the results. It follows you into the map
   and details. Return to the list or overview map and tap **Now** for
   live timing with the same filters.

The preview uses the notices already downloaded. More may be published
later. **Starts in** counts down to the next window. **Ends in** counts
down to the end of the current uninterrupted period, which can be earlier
than the final effective date. For intervals of 10 days or more, the
dates appear without a countdown.

In a recurring schedule, **(+1 day)** means the window ends on the next
calendar day. For **Multiple time windows**, open the notice and compare
the schedules under **Affected areas**.

## Overview map

![Matching TFR areas on the overview map](images/tfr-overview.webp#only-light){ .screenshot }
![Matching TFR areas on the overview map](images/tfr-overview-dark.webp#only-dark){ .screenshot }

Tap **Map** or swipe left from **List**. Active areas are red, upcoming
areas purple and uncertain schedules amber. Expired areas drop off the
overview. Dots mark small areas. On Nearby TFRs the dashed ring shows
the 50 NM search around the marked airport.

1. Tap a shaded area or dot to highlight it and open a summary.
2. If several notices overlap, swipe sideways **in the summary** or use its
   arrows. Each page highlights a different notice, active ones first.
3. Tap **View details** for the current notice. Back returns to the same
   map selection. Swipe the summary down to dismiss it.

**Why the timing can differ.** A notice might have an active Area A and
an upcoming Area B. The nationwide card covers the whole notice. The
nearby card covers the areas within 50 NM. Tap a point only in Area B
and the summary can say **Upcoming** even while the nationwide card says
**Active**.

Drag the map to pan, pinch or double-tap to zoom, and use the lower-right
controls for the legend and to fit the matches again. New background
tiles need a connection. Tap **List** to return to your place.

A count such as *3 of 4 mapped* means one matching notice lacks an area
FlightIntel can draw. Each notice counts once, regardless of how many
areas it has or how far you zoom in. Use **List** to see all the matches.

## A TFR's details

### Text

![TFR summary and operating restrictions on the Text tab](images/tfr-text.webp#only-light){ .screenshot }
![TFR summary and operating restrictions on the Text tab](images/tfr-text-dark.webp#only-dark){ .screenshot }

Start with **Effective** and **Altitude** for the whole TFR. When timing
differs, the summary can also show the schedule near the airport or at
the point you tapped. The full notice stays available even if one nearby
area expires while you're reading.

- **Operating restrictions** opens expanded. It groups the instructions,
  expands familiar abbreviations and keeps contact information with the
  notice.
- Tap **Affected areas** in the summary to jump to the individual cards.
  Compare each area's limits and time windows. Look for a circle's center
  and radius or an **Excluding** entry. Expand **Boundary details** for the
  sequence of points, fixes and arcs.
- **Additional information** includes the reason, authority, responsible
  facility, which notice this one replaces and the creation and modification
  times when published.
- Tap **Original text** in the summary to open **Original TFR text**.
  You can select part of the text there. **Copy** and **Share** use the
  full original with its line breaks, even with the section closed.
  Both actions are also in **More options**.

### Map

![Area labels and vertical limits on a single TFR's Map tab](images/tfr-map.webp#only-light){ .screenshot }
![Area labels and vertical limits on a single TFR's Map tab](images/tfr-map-dark.webp#only-dark){ .screenshot }

This map shows the areas of **one notice**, including areas beyond the
nearby search ring. When there are no outlines to draw, Details shows
only the text.

- Tap **Show on map** on an area card to fit its outlines. The selected
  area has darker shading and an underlined name.
- Tap a linked outline or label to return to its text. If areas overlap,
  choose one by its limits and timing. These links appear when FlightIntel
  can match a boundary to its area.
- Tap **Fit all TFR areas** to clear the highlight and see the full extent.

The [overview colors](#overview-map) apply here too, with gray for expired
areas. A thicker outline marks a surface area inside another area.
Separate labels can share one outline, as with stacked altitude blocks.
A line connects a displaced label to its area.

**SFC** means surface and **UNL** means unlimited. The map shows MSL
altitudes of 18,000 ft and above as flight levels, such as **FL180**.

## Refresh and saved data

The nationwide list, nearby results and airport counts share a download.
FlightIntel reuses it for five minutes. To check sooner, pull down starting
at the top of **List**, or tap **Refresh** on the overview **Map**.

The age beside the count always uses the live clock. If a refresh fails,
FlightIntel keeps the last readable copy when available. Check the date
and time in the warning and tap **Retry**. With no saved copy, use
**Try again**. An empty preview or a list with no matches in saved data
can't tell you whether a restriction has since been published.
