# Obstacles

The Obstacles screen shows towers, buildings, wind turbines, power lines and
other obstacles from the FAA's Digital Obstacle File, on a map and in a list.
It works without a connection, since the obstacles are part of the data you
download, although map areas you haven't seen before need a connection to
draw.

Opened from the menu, it shows the obstacles around you and follows you as
you move. To see the obstacles around an airport instead, tap **Obstacles**
under Nearby Facilities in the [airport's details](airports.md#nearby-facilities).

The title shows how many obstacles are in view and how many are drawn, such
as *Tallest 100 of 706 in view*, or *12 of 40 in view* when filters hide some.

## Map

![The Map tab](images/obstacles-map.webp#only-light){ .screenshot }
![The Map tab](images/obstacles-map-dark.webp#only-dark){ .screenshot }

The **Map** tab opens about 5 NM around you, with your position as a blue dot.
Each obstacle is drawn with the obstacle symbol from FAA charts:

- An inverted V with a dot at its base, on the obstacle's position. It's
  taller for an obstacle 1,000 ft AGL or more.
- Rays at the tip when the obstacle is lighted
- Two symbols side by side for an entry that stands for a group of obstacles

The ten tallest obstacles over 100 ft AGL in view, and any 100 ft AGL or
taller within 1 NM of you, stand out in red with their heights. As on a
sectional chart, the height above sea level comes first, with the height above
ground in parentheses, such as *1,198' (440')*. The tallest of all is drawn
larger, on a red disc, with its heights on a label of their own.

### Moving around

- Pinch or double-tap to zoom, and drag to look around. The scale bar at the
  bottom right is in nautical miles.
- The map shows up to the 100 tallest obstacles in view, so zooming out shows
  only the taller ones, and zooming in shows the shorter ones too. Where
  symbols would pile up, only the tallest in each spot is drawn; zoom in to
  see the rest.
- The map can zoom out to about 60 NM across.

### Following your position

While you move, your dot moves with you, and the map keeps it in the middle.
Dragging the map stops it following, so you can look elsewhere; your dot
still moves. Tap the location button at the top right to zoom back to 5 NM
around you and follow you again.

The distances and bearings to the obstacles update about every 50 meters you
move.

When the Obstacles screen is opened for an airport, it centers on the
airport, marked with its name, and doesn't follow you. The distances are from
the airport.

### Obstacle details

![An obstacle's details](images/obstacle-details.webp#only-light){ .screenshot }
![An obstacle's details](images/obstacle-details-dark.webp#only-dark){ .screenshot }

Tap an obstacle to see its details in a panel over the map: its type, its
heights above sea level and above ground, its lighting and marking, how
accurate its position and height are (or that the FAA hasn't verified it),
and the distance and bearing to it. The panel moves to the top of the map if
it would cover the obstacle. A hint, *Tap an obstacle to see its details*,
shows until you've tapped one, or for a little while.

### Without a connection

The map's background comes from OpenStreetMap. Without a connection, a strip
at the top says *Offline: Map detail may be missing*. The map then shows the
areas you've seen before, and areas you haven't seen at that zoom appear
blurred. The obstacles are always there. When the connection comes back, the
strip goes and the map fills in.

## List

![The List tab](images/obstacles-list.webp#only-light){ .screenshot }
![The List tab](images/obstacles-list-dark.webp#only-dark){ .screenshot }

The **List** tab shows the same obstacles as the map, those in the map's view,
tallest first. Each one shows:

- Its type, such as *Tower* or *Catenary*, with its height above ground and
  above sea level at the right
- Its marking, such as *Orange/White paint marker*, and its lighting, such as
  *Red lighting* or *Not lighted*
- The distance and magnetic heading to it, such as *5.4 NM NNW, heading 330°
  M*

The list keeps its place as the distances change. To list a different area,
move the map.

## Filters

![The Height filter's choices](images/obstacles-filter.webp#only-light){ .screenshot }
![The Height filter's choices](images/obstacles-filter-dark.webp#only-dark){ .screenshot }

The chips above the tabs filter the obstacles on both tabs. Tap one for its
choices, each with how many obstacles in view it would show:

- **Height:** only obstacles at least 50, 200 or 500 ft AGL. 50 ft drops the
  fences, signs and short poles that crowd the map; 500 ft leaves the ones
  that matter at pattern and cruise altitudes.
- **Lighting:** only lighted or only unlit obstacles. An obstacle whose
  lighting isn't known counts as unlit, since it can't be relied on to be lit.
- **Type:** only one type, such as towers or wind turbines

A chip with a choice is filled in and shows the choice. Tap its × to clear it.
FlightIntel remembers your filters for next time.

When the filters hide everything, the map says *No obstacles match the
filters*. With no obstacles at all, it says *No obstacles in view*.

!!! note
    The Digital Obstacle File doesn't list every obstacle. New ones, and those
    the FAA hasn't been told about, may be missing. Keep a lookout.
