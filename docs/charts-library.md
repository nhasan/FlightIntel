# Charts and library

FlightIntel downloads the FAA's terminal procedures, Chart Supplement pages
and handbooks so you can read them offline. They're PDFs and open in your
device's PDF viewer, so you'll need one installed, such as Google Drive's.

Once downloaded, a chart or book stays on your device. Opening it again opens
the saved copy, with no download.

## Terminal procedures

Open an airport's details and tap **Instrument procedures**, under
[AeroNav Digital Products](airports.md#aeronav-digital-products).

![An airport's instrument procedures](images/procedures.webp#only-light){ .screenshot }
![An airport's instrument procedures](images/procedures-dark.webp#only-dark){ .screenshot }

The top of the screen shows the airport, then the procedures' **Cycle**, the
date the cycle is **Valid** until, and the **Volume** of the Terminal
Procedures Publication the airport is in, such as *SW-2*.

The procedures are grouped by type:

- Airport Diagram (APD)
- Minimums (MIN): takeoff and alternate minimums, and diverse vector areas
- Terminal Arrivals (STAR)
- Approach Procedures (IAP)
- Departure Procedures (DP)
- Obstacle Departures (DPO)
- LAHSO Operations (LAH)
- Hot Spots (HOT)

At the bottom, **Legends & General Information** has the front matter of the
publication: its legends, abbreviations and general information.

Each procedure has a checkbox, checked once it's on your device. A procedure
that's new or changed in this cycle is marked *Added* or *Changed*. One marked
*Deleted* is no longer published and can't be opened.

- Tap a procedure to download it and open it, or to open it if it's already
  downloaded.
- Tap **Download All** to download all of the airport's procedures you don't
  have yet. FlightIntel says how many it's downloading, and they download in
  the background while you carry on.
- Tap **Delete All** and confirm to delete the airport's downloaded
  procedures.

When the cycle has expired, the screen says *WARNING: This chart cycle has
expired*, and opening a chart warns that it has expired. Download the new data
from **Downloads** to get the new cycle.

## Chart Supplement pages

Open an airport's details and tap **d-CS page**, under
[AeroNav Digital Products](airports.md#aeronav-digital-products), to download
and open the airport's page in the Chart Supplement.

## Charts

![The Charts screen](images/charts-download.webp#only-light){ .screenshot }
![The Charts screen](images/charts-download-dark.webp#only-dark){ .screenshot }

The **Charts** screen in the menu downloads all the terminal procedures in a
volume at once, so you have every chart for an area before you lose your
connection. The title shows the AeroNav cycle, such as *AeroNav Cycle 2612*,
and below it, when the cycle expires.

The screen also shows whether a download can start:

- *Connected to an unmetered network*, such as Wi-Fi: it can.
- *Connected to a metered network*, such as mobile data: it can't, unless you
  turn on **Use mobile data freely** in [Settings](settings.md#miscellaneous).
- *Not connected to the internet*, or *Chart cycle has expired*: it can't.

Under **Select Charts Volume**, each volume shows how many charts it has. Its
checkbox is checked once all of them are on your device.

- **To download a volume,** tap it. FlightIntel asks you to confirm, saying
  how many charts it still needs, such as *Do you want to download 543 charts
  for EC-1 volume?* A progress bar on the row fills as the charts come in.
- **To stop,** tap the volume again and confirm, or press Back. Stay on the
  screen while a volume downloads: leaving it stops the download too. The
  charts already downloaded are kept, and tapping the volume again picks up
  where it stopped.
- **To delete a volume's charts,** tap a volume whose charts are all
  downloaded, and confirm.

Each volume is about 150 to 250 MB. The charts of a cycle are deleted
automatically when the cycle ends.

## Library

![The Library screen](images/library.webp#only-light){ .screenshot }
![The Library screen](images/library-dark.webp#only-dark){ .screenshot }

The **Library** has FAA publications, one tab per category: **Handbooks**,
**Manuals**, **Periodicals**, **Safety** and **Regulations**. Each book shows
its title and FAA number, the year of its edition, and its size. A *new* icon
next to the year marks a new edition. The top of the screen says whether
you're on a network FlightIntel can download on, as on the Charts screen.

- **To read a book,** tap it. If it isn't downloaded yet, a spinner shows on
  the row while it downloads, then it opens. Its checkbox is checked once
  it's on your device.
- **To delete a downloaded book,** press and hold it, then tap **Delete**.

Books download one at a time; tapping another while one is downloading says
*Please wait, another download is in progress*. As with charts, they download
only on Wi-Fi or another unmetered network, unless **Use mobile data freely**
is on.
