# Flight tools

Open the menu and look under **Pilot tools** for **Scratch Pad**, **Clocks**,
**E6B** and [Checklists](checklists.md). These tools work offline.

## Scratch Pad

![Choosing a Scratch Pad template](images/scratchpad.webp#only-light){ .screenshot }
![Choosing a Scratch Pad template](images/scratchpad-dark.webp#only-dark){ .screenshot }

Tap the template name in the toolbar, or choose a template directly on a
wide screen. Each has its own page. You can switch between a clearance and
the ATIS without erasing either one.

- **Blank** gives you an open page.
- **Clearance** has a row for each letter of CRAFT — clearance limit, route,
  altitude and expected altitude, departure frequency and transponder code.
  There's room for notes below.
- **ATIS** has spaces for the information code, time, wind, visibility, sky
  condition, temperature, dew point, altimeter, approach and runway, and
  remarks or NOTAMs.

Select **Draw** and write with one finger. With **Erase**, touching a line
removes the entire stroke. Drag across several strokes and one **Undo**
brings them all back. Use **Redo** to reapply the change before you make
another edit.

If part of a page is offscreen, drag with **two fingers** to move it.
Putting the second finger down cancels any drawing or erasing you just
started with the first. The writing stays aligned with the form when you
rotate the device.

Tap **⋮** and choose **Clear this pad** to empty just the current page.
Tap **Undo** in the message to recover it. Each template has its own Undo
and Redo history for the current visit.

**Share** sends the entire current page as a PNG image, including anything
offscreen. If the toolbar is crowded, look for **Share** under **⋮**.
Use the menu button at the left to go to another screen.

FlightIntel keeps the screen awake while you're on the pad. It remembers
your last template and saves completed strokes when you pause writing,
switch templates or leave. If a pad fails to save, tap **Retry** while the
notes are still open. If you see *Temporary pad*, changes won't be saved.
Use **Share** to keep an image.

## Clocks

Tap or swipe between **Time**, **Stopwatch** and **Countdown**. Both timers
can run together. A dot on a tab means that timer is running.

### Time { #current-time }

![The Time tab with local and UTC clocks](images/clocks.webp#only-light){ .screenshot }
![The Time tab with local and UTC clocks](images/clocks-dark.webp#only-dark){ .screenshot }

**Time** shows the date and 24-hour time for your device's time zone and
UTC. Each clock updates every second. The dates can differ around midnight.

To put UTC first, open **Settings** from the menu, choose **UTC** under
**Display time**, then press Back. Choose **Local** to put device time
first. The same setting controls the end time shown during a countdown.

If you've set a [home airport](settings.md#home-airport), look for its
identifier beside **Home**. When the airport and device follow the same
time zone rules, they share a clock. Otherwise the airport gets a separate
clock with its own date and time zone.

FlightIntel looks up the home time zone in your downloaded airport data.
If the airport or its time zone can't be found, you can still use Local,
UTC and both timers.

### Stopwatch { #stop-watch }

![The stopwatch with a current leg and recorded splits](images/stopwatch.webp#only-light){ .screenshot }
![The stopwatch with a current leg and recorded splits](images/stopwatch-dark.webp#only-dark){ .screenshot }

1. Tap **Start**. The large digits show total elapsed time in minutes,
   seconds and tenths. Hours appear once the stopwatch reaches an hour.
2. Tap **Leg** to record a split without stopping the watch. The time for
   the new leg appears beside its number. The large digits keep counting
   the total.
3. Read completed legs newest first. **Duration** is the length of that
   leg. **Total** is the elapsed time when you tapped **Leg**. For example,
   if you mark legs at 2 minutes and 5 minutes, leg 2 shows a duration of
   3 minutes and a total of 5 minutes.
4. Tap **Pause** to hold the time. Use **Resume** to continue, or **Reset**
   to clear the stopwatch and its list of legs.

If you reset a stopwatch with recorded legs, tap **Undo** in the message
to restore the paused time and legs. Starting again dismisses Undo.

### Countdown { #countdown-timer }

![Setting a countdown with minutes, seconds and presets](images/countdown.webp#only-light){ .screenshot }
![Setting a countdown with minutes, seconds and presets](images/countdown-dark.webp#only-dark){ .screenshot }

1. Tap **Minutes** and **Seconds** to enter a duration. Each accepts
   00 through 59. For 90 seconds, enter 01 and 30, or tap **1:30**.
   Other presets are **1:00**, **2:00**, **3:00** and **5:00**.
2. Tap **Start**. Choosing a preset only fills the fields. The countdown
   shows time remaining to the tenth of a second, the original **Duration**
   and the expected finish under **Ends at**.
3. Tap **Pause** to hold the remaining time. Tap **Resume** to continue
   with a new end time, or **Reset** to return to the original duration.
4. At zero, **Time up** appears. On another Clocks tab, tap **Time up** in
   the toolbar to return to the countdown. **The countdown is silent.**
5. Tap **Restart** to run the same duration immediately. Tap **Reset** to
   edit it first. On the setup screen, **Clear** sets both fields to zero.

FlightIntel remembers the last valid duration for your next visit.

### While they run

You can switch tabs, turn off the screen, use another app, or visit
**Settings**, **Downloads** or **About** and return without stopping either
timer. While Clocks is visible, the screen stays awake from **Start** until
**Reset**, including while paused or showing **Time up**.

If you press Back to leave Clocks or switch to another main screen while a
timer is running or paused, FlightIntel asks *Leave Clocks?* Choose **Stay**
to keep timing. **Stop and leave** stops both timers and clears the stopwatch
and its legs. The countdown duration is kept. A finished countdown by itself
doesn't trigger the prompt.

## E6B computer

![The E6B catalog with a Unit conversions shortcut and calculators grouped by topic](images/e6b.webp#only-light){ .screenshot }
![The E6B catalog with a Unit conversions shortcut and calculators grouped by topic](images/e6b-dark.webp#only-dark){ .screenshot }

Tap a calculator in the list to open it. **Unit conversions** has its own
shortcut at the top. **Recently used** lists up to three different calculators,
most recent first.

To find a tool quickly, tap **Search**. Try `fuel` for the fuel group,
`TAS` for true airspeed or `TOD` for top of descent. You can combine words,
such as `wind speed`. Tap **×** in the search field to close the search.

On a phone, use the Back arrow in a tool to return to the same results and
scroll position. On a wide tablet in landscape, the list stays beside the
calculator. Closing search leaves the current calculator open.

**Entering values**

- Use the units printed beside each field. Tap a number to select it for
  replacement, or use **×** in that field to clear just that number.
- The answer appears as soon as all entries are valid and updates as you
  type. If a result turns into a dash, check for an empty field or a message
  beside a value. For example, directions accept 1 through 360. Use 360
  for north.
- Each calculator keeps its inputs as you switch tools. When you leave
  E6B for another main screen and return, FlightIntel remembers your recent
  tools and converter units. The calculators start with their defaults.
- **Reset** restores the current tool's defaults. Tap **Undo** in the
  message before editing or changing tools to get your entries back.

### Wind { #wind-calculations }

![Crosswind and headwind results with the direction of the crosswind](images/e6b-crosswind.webp#only-light){ .screenshot }
![Crosswind and headwind results with the direction of the crosswind](images/e6b-crosswind-dark.webp#only-dark){ .screenshot }

Try **Crosswind & headwind** with a magnetic wind from 260° at 15 kt and
runway 30.

1. Enter `15` for **Wind speed** and `260` for **Wind direction**.
2. Enter `0` for **Magnetic variation** because this example uses magnetic
   wind. For true wind, the calculator takes west variation as positive
   and east as negative, from −45° to +45°.
3. Enter `30` for **Runway**. This field takes the runway number from 1 to 36.
4. Read **Headwind** of 11 kt and **Crosswind** of 10 kt *From left*.
   Change the runway to `12` and the same wind gives a **Tailwind** of
   11 kt and a crosswind of 10 kt *From right*.

The other three calculators solve for different parts of the wind triangle.
Each reports **Wind correction** in degrees, marked *Left* or *Right* for
a nonzero correction.

- **Wind speed & direction** uses true airspeed, ground speed, heading
  and course. When the calculated wind is calm, its direction shows a dash.
- **Heading & ground speed** uses true airspeed, wind speed and direction,
  and course.
- **Course & ground speed** uses true airspeed, wind speed and direction,
  and heading.

### Time, speed & distance { #time-speed-and-distance }

Choose the value you want to find. Enter speeds in knots, distances in
nautical miles and times in minutes. For an hour and a half, enter `90`.

| Calculator | Example inputs | Result |
|---|---|---|
| **Flight time** | 120 kt and 180 NM | 1 h 30 min, also shown as 90 min |
| **Ground speed** | 180 NM and 90 min | 120 kt |
| **Distance flown** | 120 kt and 90 min | 180.0 NM |

### Fuel { #fuel-calculations }

The fuel fields show gallons and gallons per hour. In the first four tools,
you can also work in pounds by using pounds per hour for the rate. Time
entries are in minutes.

- **Endurance** uses total fuel and burn rate. For example, 30 gal at
  10 gal/h gives 3 h, also shown as 180 min.
- **Total fuel burn** uses burn rate and time. At 10 gal/h for 90 min,
  the result is 15 gal.
- **Fuel burn rate** uses the amount burned and elapsed time to find the
  hourly rate.
- **Specific range** uses total fuel, burn rate and ground speed to give
  a distance in NM.
- **Fuel weight** converts gallons to pounds. Choose **100LL**, **JP-5**,
  **JP-8**, **Jet A**, **Jet A1** or **Jet B**. The estimate uses average
  density at 15 °C (59 °F).

### Altimetry

- **Standard atmosphere** shows ISA temperature (°C and °F) and pressure
  (inHg and mbar) for altitudes from 0 to 65,620 ft.
- **Pressure & density altitude** uses field elevation, altimeter setting,
  temperature and dew point. You can enter a negative elevation or
  temperature. A dew point above the temperature produces a message.
- **True airspeed** uses indicated airspeed, altitude, altimeter setting
  and temperature. The estimate assumes negligible instrument, position
  and compressibility errors.
- **Mach number** uses true airspeed and outside air temperature.
- **Outside air temperature** uses indicated air temperature, probe
  recovery factor and true airspeed. The recovery factor starts at 0.95.
- **True altitude** uses indicated altitude, outside air temperature and
  the altitude of the station reporting the altimeter setting.

### Climb & descent { #climb-and-descent }

- **Required climb rate** takes a climb gradient in **ft/NM** or **%** and
  a ground speed. The result includes the equivalent gradient in the other
  unit. For example, 200 ft/NM at 120 kt gives 400 ft/min and 3.29%.
  Changing units clears the gradient and keeps the ground speed.
- **Required descent rate** uses initial altitude, crossing altitude, ground
  speed and distance to the fix. If the crossing altitude is higher, the
  result is labeled **Climb rate**.
- **Top of descent** gives a distance in NM from the initial and desired
  altitudes, ground speed and descent rate.

### Unit conversions

1. Tap **Unit conversions** at the top of the catalog. Choose **Length**,
   **Mass**, **Pressure**, **Speed**, **Temperature** or **Volume**.
2. For example, choose **Speed**, set **From** to **kt** and **To** to
   **km/h**, then enter `100` in **Value**. The **Result** is 185.2 km/h.
3. Tap **Swap** to reverse the units and use the converted value as the
   input. Swapping back uses the original measurement, avoiding rounding
   errors from the displayed result.

Changing categories clears the value. FlightIntel remembers the last pair
of units for each category. **Reset** clears the value and restores the
default units for the current category.
