# Flight tools

## Scratch Pad

![The Scratch Pad with notes written on it](images/scratchpad.webp#only-light){ .screenshot }
![The Scratch Pad with notes written on it](images/scratchpad-dark.webp#only-dark){ .screenshot }

A blank page for writing down clearances, frequencies and notes with your
finger. The toolbar along the top has, from the left:

- **Draw:** write with a thin pen. This is where it starts.
- **Erase:** rub out what you wrote with a wide eraser
- **Share:** send the page as an image to another app, such as messages or
  email
- **Discard:** clear the whole page at once. There's no undo.

The toolbar fades out while your finger is on the page, so it's never in the
way, and comes back when you lift it.

What you write is saved when you leave the Scratch Pad, and is still there
when you come back, even after the app has been closed. The page uses the
colors of the app's theme: dark ink on a light page, or light ink on a dark
page in dark mode.

## Clocks

The Clocks screen has three timers. Tap one to open it.

### Current Time

![The Current Time clock](images/clocks.webp#only-light){ .screenshot }
![The Current Time clock](images/clocks-dark.webp#only-dark){ .screenshot }

The time and date in UTC and in your device's time zone, with the zone's
abbreviation, such as *01:09:13 EST*. If you've set a
[home airport](settings.md#home-airport), it also shows the time and date
there, in the airport's own time zone. The clocks tick every second.

### Stop Watch

![The stop watch with two legs](images/stopwatch.webp#only-light){ .screenshot }
![The stop watch with two legs](images/stopwatch-dark.webp#only-dark){ .screenshot }

For timing legs and approaches. It counts minutes, seconds and tenths, with
hours once it passes an hour.

- **Start** starts it.
- While it runs, **Leg** records a leg without stopping it. The legs are
  listed below, newest first, each with its own time and the total time
  when it ended.
- **Pause** stops it, and the time blinks while it's paused. **Resume**
  carries on from there.
- **Reset**, shown while it's paused, clears the time and the legs.

### Countdown Timer

![Setting the countdown timer](images/countdown.webp#only-light){ .screenshot }
![Setting the countdown timer](images/countdown-dark.webp#only-dark){ .screenshot }

For timing approaches and holds. Set the time with the plus and minus buttons
for the minutes and the seconds, then tap **Start**.

- **Pause** stops it, and the time blinks while it's paused. **Resume**
  carries on from there.
- At zero, the time blinks. It doesn't make a sound, so keep an eye on it.
- **Restart** runs it again from the time you set, and **Reset** clears it so
  you can set a new time.

### While they run

The screen stays on while the stop watch or the countdown timer is running,
so it doesn't lock in the middle of an approach. They keep running when you
switch to another app or the screen turns off, and show the right time when
you come back. Pressing Back to leave the timer's screen stops it.

## E6B computer

![The E6B menu](images/e6b.webp#only-light){ .screenshot }
![The E6B menu](images/e6b-dark.webp#only-dark){ .screenshot }

The E6B screen has the calculations of a flight computer, grouped by topic. Tap
a topic, then a calculation. Fill in the values you know, and the answer
appears as soon as there's enough to work it out; it updates as you change
any value. A value out of range is flagged with the range allowed, such as
*Valid values: 1 to 360* for a direction. Some calculations have a note at
the bottom about how they work.

### Wind Calculations

![The crosswind calculator](images/e6b-crosswind.webp#only-light){ .screenshot }
![The crosswind calculator](images/e6b-crosswind-dark.webp#only-dark){ .screenshot }

- **Crosswind and Headwind:** from the wind speed and direction, the
  magnetic variation (−45 to +45) and the runway number (1 to 36), the
  headwind and crosswind components. A negative crosswind is from the left,
  and a negative headwind is a tailwind. A summary says what kind of wind it
  is, such as *Left quartering cross wind with head wind* or *Tail wind only,
  no cross wind*.
- **Find Wind Speed and Direction:** the wind, from your true airspeed,
  ground speed, heading and course
- **Find Heading and Ground Speed:** your heading, wind correction angle and
  ground speed, from the true airspeed, course and wind
- **Find Course and Ground Speed:** your course and ground speed, from the
  true airspeed, heading and wind

### Time, Speed and Distance

- **Find Flight Time:** from the ground speed and distance
- **Find Ground Speed:** from the time and distance flown
- **Find Distance Flown:** from the ground speed and time

### Fuel Calculations

- **Endurance:** how long the fuel will last, from the fuel on board and the
  burn rate
- **Total Fuel Burn:** the fuel burned, from the burn rate and flight time
- **Fuel Burn Rate:** the rate of burn, from the fuel burned and the time
- **Specific Range:** how far the fuel will take you, from the fuel, burn
  rate and ground speed
- **Fuel Weight:** the weight in pounds of fuel in gallons, for 100LL and for
  jet fuels such as Jet A, Jet A1, Jet B, JP-5 and JP-8. The weights are
  averages at 15°C (59°F), so treat the answer as an estimate.

### Altimetry

- **Standard Atmosphere:** the ISA temperature and pressure at an altitude,
  from the 1976 standard atmosphere, up to 65,620 ft
- **Pressure & Density Altitude:** from the field elevation, altimeter
  setting, temperature and dew point
- **True Airspeed:** from the indicated airspeed, altitude, altimeter setting
  and temperature
- **Mach Number:** from the true airspeed and outside air temperature
- **Outside Air Temperature:** the true air temperature, from the indicated
  air temperature, the true airspeed and the probe's recovery factor
  (usually 0.95 to 1.0)
- **True Altitude:** from the indicated altitude, the outside air
  temperature and the station's altitude

### Climb and Descent

- **Required Rate of Climb:** the minimum rate of climb for a departure
  procedure, from its climb gradient in feet per nautical mile (or percent)
  and your ground speed
- **Required Rate of Descent:** the rate of descent to cross a fix at an
  altitude, from your altitude, the crossing altitude, ground speed and
  distance to the fix. A negative rate means you have to climb.
- **Top of Descent:** how far out to start down, from your altitude, the
  altitude you want, ground speed and rate of descent

### Unit Conversions

Pick a category: **Length**, **Mass**, **Pressure**, **Speed**,
**Temperature** or **Volume**. Then pick the units to convert from and to,
such as knots to km/h or inHg to hPa, and type the value.
