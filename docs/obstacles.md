# Obstacles

Use **Obstacles** to find towers, buildings, wind turbines and other entries
in the FAA's Digital Obstacle File. Choose where to measure from when you
open the screen.

- **Around you** — Open **Obstacles** under **Flight information** in the
  menu. Tap **Use location** if prompted. FlightIntel can start with the
  device's last known position while it waits for a new one.
- **Around an airport** — Open the [airport's details](airports.md#nearby-facilities)
  and tap **Obstacles** under **Nearby facilities**. The title includes the
  airport ID. This works without device location. Use **Switch airport** to
  move to another field and keep your tab, zoom, filters and list order.

The area visible on **Map** determines which entries appear on **List**.
The **Nearby radius** setting has no effect here. Panning changes the area
you see. Distances and magnetic bearings still start at your device or the
selected airport.

## Map

![Obstacle symbols and height labels around an airport](images/obstacles-map.webp#only-light){ .screenshot }
![Obstacle symbols and height labels around an airport](images/obstacles-map-dark.webp#only-dark){ .screenshot }

<span id="moving-around"></span>

The map opens wide enough to show a 5 NM radius around the blue dot. Drag
to look around. Pinch, double-tap or use **+** and **−** to zoom. The scale
at the lower right shows nautical miles, switching to feet at close range.

<span id="following-your-position"></span>

When the map follows your device, the dot moves with each new position.
FlightIntel updates distances and bearings after about 50 meters of movement.
Drag to stop following while the dot continues to move. Tap **Recenter on
my location** at the lower right to resume following and restore the initial
zoom. On an airport map, the fit button recenters on the named airport.

Tap the **ⓘ** button for the **Obstacle map legend**.

- The dot at the base of a symbol marks the obstacle's position. A taller
  symbol means at least 1,000 ft above ground level (AGL).
- Rays at the tip indicate lighting. Two symbols side by side represent a
  group of obstacles in one entry.
- **Red** marks obstacles at least 100 ft AGL within 1 NM of your device or
  the selected airport. Their AGL heights also appear in red on **List**.

A label of *370' (292')* means the top is **370 ft above mean sea level
(MSL)** and the obstacle stands **292 ft above the ground**. The map labels
the ten tallest entries over 100 ft AGL and all red obstacles. The tallest
entry in view gets a larger symbol and label.

### Obstacle details

![An obstacle selected on the map with its FAA accuracy information](images/obstacle-details.webp#only-light){ .screenshot }
![An obstacle selected on the map with its FAA accuracy information](images/obstacle-details-dark.webp#only-dark){ .screenshot }

Tap a symbol or its height label to open the details at the bottom of the
map. The selected symbol turns blue with a white outline. The map can shift
temporarily to keep it above the panel.

The panel shows the type, distance, magnetic bearing, AGL height, MSL
elevation, lighting and marking. For a group, the type includes the number
of obstacles in that entry.

Under **FAA accuracy**, position and height have separate values. For example,
*Position ±100 ft · Height ±20 ft* gives the horizontal accuracy first, then
the vertical accuracy. A value can be unknown. An *Unverified* entry means
the FAA hasn't checked the position and height.

Swipe the panel down, tap outside it or press Back to close it and restore
your map view.

## List

![Obstacle cards with distance, bearing, height, elevation and lighting](images/obstacles-list.webp#only-light){ .screenshot }
![Obstacle cards with distance, bearing, height, elevation and lighting](images/obstacles-list-dark.webp#only-dark){ .screenshot }

Where symbols crowd together, the map favors the tallest in each spot.
**List** includes every matching entry in the area, even those hidden
behind another symbol. Here's how to pick out one of several nearby towers.

1. Move or zoom the map to the area you want, then tap **List**.
2. Open **Sort obstacles** in the toolbar and choose **Nearest first**.
   Read *5.4 NM NNW · 330° M* as a distance of 5.4 nautical miles to the
   north-northwest, on a magnetic bearing of 330°.
3. Compare each tower's height, lighting and markings. Tap a card to return
   to **Map** with that exact obstacle selected and its details open.
4. Close the details and tap **List** to return to your place.

The initial order is **Tallest first (AGL)**. To find the entry whose top
is highest above sea level, choose **Highest elevation (MSL)**. A shorter
tower on higher ground can come first in that order.

Changing the sort starts the list at the top. It leaves map labels and
highlights unchanged.

## Filters

![The Height menu showing minimum heights and matching counts](images/obstacles-filter.webp#only-light){ .screenshot }
![The Height menu showing minimum heights and matching counts](images/obstacles-filter-dark.webp#only-dark){ .screenshot }

The three filters above the tabs apply to both **Map** and **List**.
FlightIntel remembers them for your next visit.

- **Height** sets a minimum of 50, 200 or 500 ft AGL.
- **Lighting** offers **Lighted** and **Unlit**. **Unlit** includes entries
  with missing lighting information. Their cards say *Unknown lighting*.
- **Type** limits the results to one type, such as **Tower**.

For example, select **200 ft+ AGL** and **Lighted**, then open **Type**.
The count beside each type includes only lighted obstacles at least 200 ft
AGL in the current map area. A title such as *39 of 682 in view* means
39 entries match out of 682 in that area.

Open a filter and choose **All** to clear just that filter. If you see
*No obstacles match the filters*, tap **Clear filters** on either tab to
remove all three. Changing a filter returns the list to the top.

## <span id="without-a-connection"></span>Missing obstacles or map detail

- *No obstacles in view* means the downloaded file has no entries in this
  area. Zoom out or move the map. The file may omit new or unreported
  obstacles.
- If FlightIntel can't load the data, tap **Retry** or open **Downloads**
  from the message. Check the highlighted **Obstacles** download, then
  return to the map or list.
- The downloaded obstacles work offline. With *Offline · Map detail may be
  limited*, previously loaded OpenStreetMap areas can still appear. Missing
  background detail loads when the connection returns.
