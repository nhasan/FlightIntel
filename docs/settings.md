# Settings

Open **Settings** from the menu. Each setting shows its current choice
underneath, and changes take effect as soon as you make them.

## Startup settings

![The Settings screen](images/settings.webp#only-light){ .screenshot }
![The Settings screen](images/settings-dark.webp#only-dark){ .screenshot }

**Home screen**
:   Whether FlightIntel opens on the **Airports** screen, the default, or the
    **Weather** screen.

**Always show nearby**
:   When on, the Airports and Weather screens always open on the Nearby tab.
    When off, the default, they open on Favorites if you have any, and
    otherwise on Nearby.

## Home airport

**Home airport**
:   The FAA or ICAO code of your home airport, such as `PAO` or `KPAO`. The
    keyboard types capitals. Underneath, it shows *Home airport set to:*
    and the code, or *Home airport is not set*. Once it's set:

    - Each airport's details show the distance and bearing from it, under
      [Home Airport](airports.md#home-airport).
    - [Clocks](tools.md#current-time) shows the time there.

    To clear it, delete the code.

## Location settings

**Use GPS for location**
:   When on, the default, FlightIntel asks Android for an accurate location,
    from GPS. When off, it asks for a coarser location from Wi-Fi and mobile
    networks, which uses less battery but is less precise. Either way, it
    checks your location every few seconds while a screen that needs it is
    showing.

**Nearby radius**
:   How far around you the Nearby lists look: 10, 30 or 50 NM. The default is
    30 NM. It also sets how far around an airport its details look for weather
    stations, and for the airports, navaids and FSS outlets under Nearby
    Facilities. The Obstacles screen doesn't use it: it shows what's in view
    on its map.

## Airport details

**Show extra runway data**
:   When on, a runway's details also show its declared distances (TORA, TODA,
    ASDA and LDA), touchdown zone elevation, threshold crossing height, LAHSO
    distance, and centerline and touchdown zone lights. Off by default.

## NOTAMs

**Plain language**
:   Turn this on to read *RWY 06 CLSD* as *RUNWAY 06 CLOSED*. It's off by
    default. With it on, tap **Raw** on an individual [NOTAM](airports.md#notams)
    to see the original wording.

## Miscellaneous

**Enable app messages**
:   When on, the default, FlightIntel can show you occasional messages about
    the app and its data, such as when new data is available. They come
    through Google's Firebase Cloud Messaging; see
    [Data and privacy](data-privacy.md#privacy). Android also has to allow
    FlightIntel's notifications for them to show.

**Use mobile data freely**
:   Off by default. While it's off and you're on mobile data:

    - The weather lists, and the weather stations on an airport's details,
      show the weather FlightIntel already has instead of fetching it.
    - Chart volumes and library books don't download.

    Turn it on to fetch and download on mobile data as you would on Wi-Fi.
    You can still download an individual procedure on mobile data with this
    setting off. **Download all** on the procedures screen asks first when
    the connection is metered and this setting is off. **Download All** on
    the Downloads screen always asks before using mobile data.

**Show local time**
:   When on, times show in your device's time zone. When off, the default,
    they show in UTC. It applies to the times of TFRs, weather reports and
    forecasts, D-ATIS and the chart cycle; an airport's NOTAMs show in the
    airport's own time zone. The Clocks and an airport's sunrise and sunset
    show both, whatever you choose.
