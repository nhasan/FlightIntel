# TFRs

The TFR screen lists the temporary flight restrictions the FAA publishes on
tfr.faa.gov, across the whole country.

!!! warning
    The TFRs shown may not be a complete listing. Don't use them for flight
    planning. For the latest information, call Flight Service at 1-800-WX-BRIEF.

## The list

![The TFR list with its filters](images/tfr-list.webp#only-light){ .screenshot }
![The TFR list with its filters](images/tfr-list-dark.webp#only-dark){ .screenshot }

The title shows how many TFRs there are, such as *52 TFRs found*, or how many
the filters let through, such as *6 of 52 TFRs*. Each TFR shows:

- Its NOTAM number and name, such as *6/9913 - 261128-29 Cincinnati VIP
  Reissue*
- Where it is, such as *Cincinnati, Ohio*
- When it's in effect, such as *Nov 29, 20:00 – 23:30 UTC*, *Nov 30, 12:00
  UTC onwards*, or *Until further notice*
- Its status:
    - **Active:** in effect now
    - **Inactive:** not in effect yet
    - **Expired:** past its end time
- Its altitudes, such as *Surface up to 4,999 ft AGL*
- Its type, such as *VIP*, *Security*, *Hazards* or *Space Operations*

The TFRs that changed most recently are at the top. FlightIntel keeps the list
for 5 minutes before fetching it again; pull down to fetch the latest at any
time.

### Filters

![The State filter's choices](images/tfr-filter.webp#only-light){ .screenshot }
![The State filter's choices](images/tfr-filter-dark.webp#only-dark){ .screenshot }

The chips at the top filter the list by **State**, by air route traffic
control **Center**, and by **Type**. Tap a chip to choose from the values in
the current list, each with how many TFRs it would show, or **All**. A chip
with a choice is filled in and shows the choice; tap its × to clear it. The
filters work together: choosing a state narrows the choices offered for
center and type, for example.

FlightIntel remembers your filters for next time. When they hide every TFR,
the list says *No TFRs match the filters*.

## A TFR's details

Tap a TFR to open it. The title shows its name. It has two tabs: **Text**,
and **Map** when the TFR has areas to draw.

### Text

![A TFR's Text tab](images/tfr-text.webp#only-light){ .screenshot }
![A TFR's Text tab](images/tfr-text-dark.webp#only-dark){ .screenshot }

- **TFR Details:** its NOTAM number, type, the reason for it, its status,
  location, times and altitudes, the TFR it replaces and why, the air route
  traffic control center responsible, and the authority for it, such as *Title
  14 CFR section 91.141*
- **The affected area,** or each area by name, such as *Area A*, when there
  are several: how it's defined, such as its center and radius, or each point
  of its boundary and the arcs between them, with the fix each point is named
  from; any part cut out of it, marked *Excluding*; its altitudes; and its
  times, including a daily time window if it has one
- **Operating Restrictions:** what's restricted, and the instructions for
  pilots
- **TFR Text:** the NOTAM's own text
- When the TFR was created and last modified

### Map

![A TFR's Map tab](images/tfr-map.webp#only-light){ .screenshot }
![A TFR's Map tab](images/tfr-map-dark.webp#only-dark){ .screenshot }

A map of the TFR's areas, zoomed to fit them. At the top are its NOTAM number,
name, type, altitudes and times. Each area is outlined in red and labeled
inside with its altitudes, and with its times when they differ from the
TFR's. Areas with the same outline, such as stacked altitude blocks, share a
label, highest first. Where one area sits inside another, as with the rings of
a VIP TFR, the inner one that starts at the surface has a thicker outline.

Pinch or double-tap to zoom, and drag to look around. As on the Obstacles map,
the background needs a connection for areas you haven't seen before.

Altitudes at or above 18,000 ft MSL show as flight levels, the surface as SFC,
and no upper limit as UNL.

## Times

TFR times show in UTC. To see them in your local time instead, turn on **Show
local time** in [Settings](settings.md#miscellaneous).
