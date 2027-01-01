# FlightIntel data tools

**[Publish a new data cycle](PUBLISHING.md)** covers first-time setup, the
local build, checks, a read-only preview, publication and recovery.

From the repository root, build and check the next 28-day cycle locally with

```bash
./tool/build_data.sh
```

To rebuild a specific edition, use its six-digit effective date, for example
`./tool/build_data.sh --cycle 270121`. Both commands use **NASR CSV** and
`tool/data/` by default. Neither publishes anything.

## Sources and loaders

The five jobs run in parallel. Use `--serial` to see one log at a time.

| Database | Contents | Source | Loader |
| --- | --- | --- | --- |
| `fadds` | Airports, runways, frequencies, navaids, landing systems and weather stations | FAA 28-day NASR subscription, CSV files | [load_nasr.py](load_nasr.py) |
| `dtpp` | Instrument procedure index | FAA d-TPP metafile | [load_dtpp_metadata.pl](load_dtpp_metadata.pl) |
| `dcs` | Chart Supplement page index | FAA Chart Supplement XML | [load_dafd_metadata.pl](load_dafd_metadata.pl) |
| `dof` | Obstacles | FAA daily obstacle file | [load_dof.pl](load_dof.pl) |
| `library` | Documents in the Library | [library_data.csv](library_data.csv) and local PDFs | [load_library.pl](load_library.pl) |

The airport loader reads the single dated `CSV_Data/DD_Mmm_YYYY_CSV.zip`
inside the downloaded subscription in `FADDS/<cycle>/`. It ignores the
two-date change report and earlier extractions, including after a refresh.
It reads columns by name and uses [nasr_schema.sql](nasr_schema.sql) to preserve the
tables and value formats that released apps read. If the FAA changes a
column or code, check the supplied `*_CSV_DATA_STRUCTURE.csv` files and
update the loader and its tests. The build stops on CSV errors.

The airport job then adds weather stations from aviationweather.gov and
phone numbers from [atc_phones.csv](atc_phones.csv). It copies known time
zones from `database/fadds_prev.db`, looks up missing ones with GeoNames
and saves the updated database as the next time zone cache.

## Where the files go

The build, checker and publisher use the Git-ignored `data/` beside the
scripts, even when launched from a different directory. Each worktree has
its own data by default. To share an existing cache, see the
[optional directory override and required inputs](PUBLISHING.md#setup).

| Path under `tool/data/` | Contents |
| --- | --- |
| `FADDS/`, `d-TPP/`, `d-CS/`, `DOF/` | Downloaded sources by cycle |
| `library/` | Compressed PDFs by category |
| `database/` | Finished `<name>_<cycle>.db.gz` archives and `fadds_prev.db` |
| `logs/<cycle>/` | A log for each job |
| `stamps/` | Fingerprints of the loaders and configuration for completed builds |

## Reviewing the first CSV cycle

Compare each warning with the FAA source for the same cycle. In the
January 2027 data, CSV omits decommissioned navaids, landing system
components and markers. Some radar fields are also absent. Check these
differences before accepting a change in the number of populated fields.

- Only the NDB class is supplied. Other navaid classes remain blank.
  Voice capability and the VOR and DME service volumes remain separate.
- CSV lacks the charted status of center frequencies and omits some
  `R`, `T`, `X` and `FM` suffixes on tower and satellite channels. Keep
  the frequency as published. An absent qualifier does not establish
  direction, modulation or charted status.
- Check Communications for radar, military operations and airspace
  remarks. Check a satellite frequency at the airport it serves. For
  example, in cycle `270121` the outage note on 127.2 belongs at AKH.

The airport's responsible ARTCC supplies both the ID and name in the
existing `BOUNDARY_ARTCC_*` columns. The CSV contains only the responsible
center. Check Services and ATC contacts for airports where this changes
the center. FlightIntel looks up the office phone by center ID.

While the FAA still supplies legacy files, you can compare both loaders
on the same subscription. First [build the CSV cycle](PUBLISHING.md#2-build-locally).
Then use the same date for this optional local comparison. The comparison
extracts text files and layouts from that subscription into
`tool/data/comparison/<cycle>/` and writes its database under `tool/data/comparison/`.
It leaves the CSV archive, build stamps and time zone cache in place.

```bash
cycle=270121
./tool/build_data.sh --cycle "$cycle" --format txt
gzip -dc "tool/data/database/fadds_$cycle.db.gz" > "tool/data/comparison/csv_$cycle.db"
./tool/compare_nasr.py "tool/data/comparison/fadds_$cycle.db" "tool/data/comparison/csv_$cycle.db"
```

The text loader checks [layout hashes](fadds_layouts.sha256). If those
change, compare `Layout_Data/` with the previous subscription and verify
the offsets in [load_fadds.pl](load_fadds.pl) before running
`./tool/check_data.py --update-layouts "tool/data/comparison/$cycle"`.
CSV builds skip this legacy check. Always return to the
[normal build and checks](PUBLISHING.md#2-build-locally) before previewing
a publication.
