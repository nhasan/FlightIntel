# Downloads and offline use

Open **Downloads** from the main menu to check the databases on your
device. You can see **Installed data** even when you're offline. To get
current files, connect to the internet and pull down from the top of the
screen.

## What gets installed

![Downloads showing cycle dates, installed file sizes and the three Index only labels](images/downloads.webp#only-light){ .screenshot }
![Downloads showing cycle dates, installed file sizes and the three Index only labels](images/downloads-dark.webp#only-dark){ .screenshot }

The top card shows the status of your databases. Look for the **Effective**
and **Expires** dates. If the dates differ, expand the relevant group to
check each edition. **Last checked** tells you when the app checked for
updates. It doesn't tell you when a file took effect.

Two databases contain the information you browse directly.

- **National Airspace System** stores airport details, runways, frequencies,
  navaids and the station directory. You can search airports and weather
  stations offline. The directory doesn't include live weather.
- **Obstacles** stores obstacle locations, types and heights. The map
  background is downloaded separately as you move around the map.

Three entries say **Index only**. They tell FlightIntel which publications
exist and where to find them. You still need to save the individual files.

- **Instrument Procedures** lists charts at each airport. Open
  [Instrument procedures](charts-library.md#terminal-procedures) for a single
  airport or [Charts](charts-library.md#charts) for a regional volume.
- **Chart Supplement** lists airport pages. Open the
  [Chart Supplement](charts-library.md#chart-supplement-pages) from the
  airport to download a page.
- **Documents Library** lists titles and editions. Use
  [Library](charts-library.md#library) to download each book.

The size under an installed database is the space the database uses on
the device. It excludes saved PDFs. An available download shows the
compressed transfer size, which can be smaller.

## Install or update a cycle

1. Open **Downloads**. On the first visit look under **Available data**.
   Later visits show **Available updates**. The app reuses the last
   successful check for ten minutes. Pull down to check again sooner.
2. Compare dates with the installed edition. A future edition can be
   downloaded early. It becomes active only when its effective time arrives.
3. Tap the download icon for one file, or **Download all** to queue the
   available files. With just one file, look for **Download database**.
4. On a metered connection, review the estimated size and tap **Download**
   to proceed. Database downloads always ask, even with
   [Use mobile data](settings.md#data-usage) turned on.
5. Wait for installation to finish and check **Installed data**. At first
   setup, tap **Continue**. On later visits use Back to return to the
   screen you came from.

You can rotate the device during a transfer. Tablets may show available and
installed files side by side. **Stop** ends the transfer. If you leave
during a download, confirm **Stop and leave**. Completed files stay installed.
Use the retry action to finish the files that didn't install.

## Prepare for offline use

Before disconnecting, check the actual files you plan to open.

1. Find your airport in **Airports**. Check the database dates, then open
   the procedure list and save the charts you need. Look for a check mark
   beside each saved procedure.
2. Open your Chart Supplement page separately. Confirm a PDF viewer can
   open the file on this device.
3. In **Library**, open **On device**. Tap a saved title to check that it
   opens. The download icon alone saves the file without opening it.
4. Check the report time on any weather or notices you've viewed. A saved
   report can remain on screen when a refresh fails. Maps may show only
   previously loaded tiles.

!!! example "All databases current, but a chart won't open offline"
    The current Instrument Procedures index can list an approach even if
    its PDF hasn't been saved. Reconnect, open that airport's procedure
    list and tap the approach. Check the saved copy for the current cycle.

## Recover missing data

- **Update check failed.** Check your connection and try again. The app
  keeps the last successful list and any readable installed data.
- **Data needs repair.** Use **Download again** for the affected database.
  If you came from an airport, the requested file appears first. Check
  whether the offered edition is already effective or is a preload.
- **Expired data.** Download a current edition. FlightIntel removes an
  expired database only after it can open a current replacement of the
  same type. A future or unreadable file can't replace it yet.
- **Short on storage.** Check [saved chart volumes](charts-library.md#check-storage-and-remove-a-volume)
  and [downloaded books](charts-library.md#books-on-your-device) first.
  You can remove files you no longer need without repeating setup.

**Delete all data** in the Downloads overflow menu removes the installed
databases after confirmation. It keeps your favorites, checklists, settings
and saved PDFs. You'll need to download the databases again to use screens
that depend on them.
