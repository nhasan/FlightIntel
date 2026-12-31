# Building the FlightIntel data files

FlightIntel downloads its offline data as five SQLite databases. They are
rebuilt for each 28-day FAA cycle. `build_data.sh` downloads the sources, builds
the databases and checks them. Publishing them to users is a separate, explicit step.

| Name | Contents | Source | Loader |
|---|---|---|---|
| `fadds` | Airports, runways, frequencies, navaids, landing systems, weather stations | FAA 28-day subscription | `load_nasr.py` (CSV) or `load_fadds.pl` (text) |
| `dtpp` | Index of instrument procedures | FAA d-TPP metafile | `load_dtpp_metadata.pl` |
| `dcs` | Index of Chart Supplement pages | FAA Chart Supplement XML | `load_dafd_metadata.pl` |
| `dof` | Obstacles | FAA daily obstacle file | `load_dof.pl` |
| `library` | Index of documents in the Library | `library_data.csv` and local PDFs | `load_library.pl` |

## Before the first build

1. Install the packages on Ubuntu:

   ```
   sudo apt install curl unzip python3 libdbi-perl libdbd-sqlite3-perl \
       libtext-autoformat-perl libtext-csv-perl libjson-perl libwww-perl pigz
   ```

   `pigz` is optional and only speeds up compression. To publish, also install
   the [Google Cloud CLI](https://docs.cloud.google.com/sdk/docs/install-sdk#deb).

2. Choose the data directory. The default is `tool/data`, which Git ignores.
   In a worktree, point to an existing one with an absolute path:

   ```
   export FLIGHTINTEL_DATA=/path/to/FlightIntel/tool/data
   ```

3. Make sure the directory has these files from earlier builds:

   - `database/fadds_prev.db`, the last airport database. It supplies the time
     zones, and the `fadds` build fails without it.
   - `database/<name>_<previous cycle>.db.gz`, which the checks compare against.
   - `library/<category>/<file>.pdf.gz` for each row in `library_data.csv`.

4. To publish, put the bucket's service account key at
   `~/.config/flightintel/data-key.json`. Without it, `gcloud`'s own login is
   used. Never print, copy or commit the key.

## Steps for each cycle

Run the commands from `tool/`. The examples use the 21 January 2027 cycle,
written as `270121`.

### 1. Check the cycle names

```
./data_cycle.py 270121
```

This prints the cycle's FAA names. Nothing needs editing between cycles. The
Chart Supplement comes out every other cycle, so its date can be 28 days
earlier than the others.

`build_data.sh` builds the **next** cycle by default. Give `--cycle YYMMDD` to
be certain, because "next" moves on when a cycle starts at 0901Z.

### 2. Update the library, if needed

Put new PDFs in `data/library/<category>/` and edit `library_data.csv`. The
build compresses the PDFs in place and records their sizes. A new category
also needs a line in `load_library.pl`.

### 3. Build and check

```
./build_data.sh --cycle 270121
```

The five data sets build in parallel:

1. **Download** the source into the data directory. Existing downloads are reused.
2. **Load** it into a new SQLite database. For `fadds` this means:
   1. Load the FAA records.
   2. Add weather stations from aviationweather.gov.
   3. Add ATC phone numbers from `atc_phones.csv`.
   4. Copy time zones from `fadds_prev.db`, then look up new airports online.
   5. Save the result as the new `fadds_prev.db`.
3. **Compress** it to `database/<name>_270121.db.gz`.

`check_data.py` then checks all five. A successful run ends with "Nothing was
published". A data set that is already built is skipped unless its loader or
configuration has changed.

The airport data comes from the CSV files from the 21 January 2027 cycle and
from the text files before that. `--format csv` or `--format txt` overrides the
default. Pass the same option on every run for that cycle, or the next run
rebuilds `fadds` in the default format.

If a build fails, read `logs/270121/<name>.log` in the data directory, fix the
cause and run the same command again. Use `--serial` to see the full output of one data
set at a time.

### 4. Review the checks

| Mark | Meaning | What to do |
|---|---|---|
| `•` | Information | Nothing |
| `!` | A large difference from the previous cycle, or an old obstacle file | Find the reason in the FAA source |
| `✘` | An error, such as a wrong date or missing table | Fix it. It can't be accepted |

Never loosen a check to get a cycle through. Accept the differences only after
looking into each one:

```
./build_data.sh --cycle 270121 --accept-changes
```

The acceptance applies to that run only and covers every `!` line, including new ones.

To compare the CSV and text versions of the airport data, uncompress one build
of each and run:

```
./compare_nasr.py text.db csv.db
```

The first CSV cycle shows large drops in navaids, landing systems and markers.
The CSV files leave out decommissioned records.

### 5. Refresh the obstacles

The obstacle file is updated daily, and the check flags one dated more than two
weeks before the cycle starts. Within those two weeks, download it again:

```
./build_data.sh --cycle 270121 --refresh dof
```

`--refresh` also accepts `fadds`, `dtpp` and `dcs`, for a source that the FAA
has reissued. It can be repeated.

### 6. Try it in the app

Open the new databases in a debug build on an emulator or test device with
disposable data. Check an airport's details, frequencies, runways and
procedures, and the obstacle map.

### 7. Preview the publication

```
./publish_data.py 270121 --data "${FLIGHTINTEL_DATA:-data}" --dry-run
```

This lists the uploads, the editions kept in the manifest and the files to
delete. It changes nothing. It doesn't run the checks, so finish step 4 first.

### 8. Publish

Publishing affects all users and needs explicit approval for the exact cycle.
Finish any loader changes first. The app won't offer a corrected copy to
anyone who has already installed that edition.

```
./build_data.sh --cycle 270121 --publish
```

Add `--accept-changes` if the reviewed differences are still listed. The script
checks the data again, shows the plan and asks before it does the following:

1. Uploads the new files and verifies them.
2. Replaces the manifest, which is how the app finds the new edition.
3. Deletes editions that have ended, and documents unlisted for six months.

If an upload fails, the manifest is left alone and users keep the current data.
Fix the cause and run the command again. Files already uploaded are skipped.
Always publish this way, never by copying files to the bucket.

### 9. Confirm it is live

Look for "Cycle 270121 is live". A warning about an older cached copy can take
an hour to clear. Then open **Downloads** in the app and check that the new
edition is offered with the right dates.

## When the FAA changes a format

- **CSV:** `load_nasr.py` stops on a missing column, malformed row or unknown
  code. Compare the `*_CSV_DATA_STRUCTURE.csv` files with an earlier cycle
  and update the loader.
- **Text:** the build stops when a record layout differs from
  `fadds_layouts.sha256`. Compare the `Layout_Data` files with an earlier cycle
  and check the offsets in `load_fadds.pl`. Only then run
  `./check_data.py --update-layouts <directory>`.

Keep the tables and value formats in `nasr_schema.sql`, because released
versions of the app read them. After changing anything in `tool/`, run these
from the repository root:

```
python3 -m unittest discover tool/t
prove tool/t
```

## Files in the data directory

| Path | Contents |
|---|---|
| `FADDS/`, `d-TPP/`, `d-CS/`, `DOF/` | Downloaded sources by cycle |
| `library/` | Compressed PDFs by category |
| `database/` | Finished databases and `fadds_prev.db` |
| `logs/<cycle>/` | A log for each data set |
| `stamps/` | The loader version behind each database |
