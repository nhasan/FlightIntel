# FlightIntel data tools

**[Publish a new cycle](PUBLISHING.md)** covers setup, preview, approval and
verification. For a local build and checks only, run this from the repository root.

```bash
./tool/build_data.sh
```

The build uses NASR CSV and defaults to the next 28-day cycle. Use
`--cycle current` or a date such as `--cycle 270121` for another edition.
[data_cycle.py](data_cycle.py)
derives all FAA filenames and dates. Run `./tool/data_cycle.py next` to see
them without building.

## Data sources

The five jobs run in parallel. The build reuses completed archives until
a loader or configuration changes, a refresh is requested or new PDFs arrive.

| Database | Source and contents | Loader |
| --- | --- | --- |
| `fadds` | FAA NASR CSV for airports, runways, frequencies, navaids and landing systems | [load_nasr.py](load_nasr.py) |
| `dtpp` | FAA d-TPP XML for the 28-day instrument procedure index | [load_dtpp_metadata.pl](load_dtpp_metadata.pl) |
| `dcs` | FAA Chart Supplement XML for the 56-day page index | [load_dafd_metadata.pl](load_dafd_metadata.pl) |
| `dof` | FAA daily obstacle file | [load_dof.pl](load_dof.pl) |
| `library` | [Library catalog](library_data.csv) and local PDFs | [load_library.pl](load_library.pl) |

The airport job adds [weather stations](load_wx_stations.pl) from aviationweather.gov
and [ATC phone numbers](atc_phones.csv). FlightIntel displays the station names
from `wxs.STATION_NAME`. The loader keeps the feed's capitalization, including
abbreviations such as AFB and JNGB. The job reuses cached time zones, looks
up missing ones with GeoNames and saves the updated cache.

## Local files

All commands use the Git-ignored `tool/data/` beside the scripts. Each
checkout has its own directory. To share one, optionally set
`FLIGHTINTEL_DATA` to its absolute path. Relative overrides resolve from `tool/`.

| Path under `tool/data/` | What belongs here |
| --- | --- |
| `database/<name>_YYMMDD.db.gz` | Keep the last published archive for each database. Checks use the newest earlier local edition of each type. |
| `database/fadds_prev.db` | Airport time zone cache. On a fresh checkout, decompress a known-good earlier airport archive into this file. |
| `library/<category>/` | Original compressed `.pdf.gz` files for all cataloged books. |
| `FADDS/`, `d-TPP/`, `d-CS/`, `DOF/` | Downloaded sources by cycle. |
| `logs/<cycle>/`, `stamps/` | Job logs and records of successful builds. |

## Library updates

Edit [library_data.csv](library_data.csv) and put new PDFs in their category
directory. Add any new category to [load_library.pl](load_library.pl).
Use a new filename for a revision. The build compresses PDFs in place and
records their sizes. Preserve unchanged compressed files byte for byte
because published editions still reference them.

## Source checks

Read `tool/data/logs/<cycle>/<name>.log` for a failed job. Add `--serial`
to see full output. If the FAA reissues a source, add `--refresh fadds`,
`--refresh dtpp`, `--refresh dcs` or `--refresh dof` to the build. Repeat
the option for multiple sources. Preview the new files before publication.

- The NASR subscription ZIP in `FADDS/<cycle>/` must contain one dated
  `CSV_Data/DD_Mmm_YYYY_CSV.zip`. The loader ignores change reports and
  older extractions. Retry an incomplete download with `--refresh fadds`.
- Check unexpected columns or codes against the FAA's
  `*_CSV_DATA_STRUCTURE.csv` files and update the loader and tests as needed.
  Each named runway end needs exactly one row. Check coordinate hemispheres,
  airport effective dates, time zones and runway headings.
- The airport map uses the physical ends in `APT_RWY_END`. The four
  coordinate columns at the end of `runways` store degrees, with both
  values null for an end without a complete position. Displaced thresholds
  remain separate for localizer course width calculations.
- NASR supplies NDB classes and separate service volumes. Unpublished
  classes and center frequency charting status stay blank. Some tower and
  satellite channels lack `R`, `T`, `X` or `FM` suffixes. Preserve the
  supplied values. The responsible ARTCC determines the office contact.
- Check both chart validity intervals, the obstacle date, count and heights,
  and the presence and compressed size of each cataloged PDF.

## Testing loader changes

Preserve the [airport database schema](nasr_schema.sql) and the value
formats released apps use. Add regression tests and run both suites.

```bash
python3 -m unittest discover tool/t
prove tool/t
```

Before publishing a loader change, use disposable data in a debug build.
Check Airport Details, attendance, satellite frequency restrictions, both
runway ends, procedures and the obstacle map.
