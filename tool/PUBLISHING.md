# Publish a FlightIntel data cycle

Run these commands from the **repository root** in the same Bash session.
The build writes local files. The preview reads the production bucket. Only
[step 5](#5-publish-the-approved-cycle) changes what users can download.

**First time on this machine?** Complete [setup](#setup) before starting.

## 1. Choose the effective date

```bash
./tool/data_cycle.py next
```

Confirm the printed `DATA_CYCLE` against the intended FAA effective date.
Set `cycle` to that six-digit value (`YYMMDD`). The example below is for
**21 January 2027**. Use the explicit date throughout so a change of cycle
at 09:01 UTC cannot move a later command to another edition.

```bash
cycle=270121
./tool/data_cycle.py "$cycle"
```

For this example, expect `FADDS_CYCLE=2027-01-21`, `DTPP_CYCLE=2701` and
`DCS_CYCLE=24DEC2026`. One 56-day Chart Supplement covers two 28-day cycles.

## 2. Build locally

The airport build uses FAA NASR **CSV** for every cycle. No format flag or
environment variable is needed. If CSV loading fails, fix the input or
loader before continuing.

If the Library changed, update [library_data.csv](library_data.csv) and put
each new PDF in `tool/data/library/<category>/`. Use a new filename
for a revised book. The build compresses PDFs in place. Keep the original
`.pdf.gz` bytes for unchanged books because live editions still use them.
Add any new category to [load_library.pl](load_library.pl) too.

```bash
./tool/build_data.sh --cycle "$cycle"
```

Confirm the build header shows the intended cycle and `FADDS_FORMAT  csv`.
The build produces five files under `tool/data/database/`, each named
`<name>_<cycle>.db.gz`. It reuses completed builds. A loader or configuration
change rebuilds the affected database. New PDFs also rebuild the Library index.

| Name | Check in the result |
| --- | --- |
| `fadds` | Airport effective dates, coordinates, time zones and runway headings |
| `dtpp` | Instrument procedure index and its full 28-day interval |
| `dcs` | Chart Supplement index and its full 56-day interval |
| `dof` | Obstacle source date, active record count, positions and heights |
| `library` | Each listed document and its compressed download size |

## 3. Refresh obstacles and review the checks

The obstacle source changes daily. Close to publication, refresh it even if
an earlier build succeeded. A source more than 14 days older than the cycle
start triggers a warning. If you built early, wait for newer data and rerun
this step.

```bash
./tool/build_data.sh --cycle "$cycle" --refresh dof
```

| Mark | Action |
| --- | --- |
| `•` | Check the obstacle date and which earlier local editions were used for comparison. |
| `!` | Investigate each difference against the source. Restore missing comparison files if available. |
| `✘` | Stop, fix the cause and rebuild. An error always blocks publication. |

When comparing a CSV build with an earlier text edition, expect differences
in navaid counts and classes, markers, radar fields and center frequencies. See the
[CSV comparison notes](README.md#reviewing-the-first-csv-cycle) and verify
each warning against the files for this cycle.

Expect **All checks passed** and **Nothing was published**. If every remaining
`!` is understood and acceptable, rerun without downloading again.

```bash
./tool/build_data.sh --cycle "$cycle" --accept-changes
```

Acceptance applies to **all** warnings on that run only. If the reviewed
warnings persist, append `--accept-changes` separately to the commands in
steps 4 and 5. Stop if any new warning appears. Never weaken a check to make
a cycle pass.

Before publishing a loader change, test the databases in a debug build with
disposable data. Check Airport Details, attendance, frequency restrictions
at the served airport, both ends of a runway, procedures and the obstacle
map. Users who already installed an edition may never
receive a corrected copy with the same date.

## 4. Preview the production changes

```bash
./tool/publish_data.py "$cycle" --dry-run
```

Keep `--dry-run` on this command. It validates a private copy of the databases
and reads the bucket without uploading or deleting anything. Check the plan.

- Expect five new databases on a first publication, plus any new Library PDFs.
  A retry can have fewer uploads.
- When publishing ahead, confirm the current editions stay in the manifest.
  Every PDF needed by those editions must still exist at the recorded size.
- Check every proposed deletion. Only ended databases and PDFs unlisted for
  at least 183 days qualify. The publisher tracks the first unlisted date in
  `database/unlisted.json`.

## 5. Publish the approved cycle

**Get explicit approval for the exact cycle and reviewed plan.** Run one
publisher at a time. Keep the inputs and compressed files unchanged between
preview and publication.

```bash
./tool/build_data.sh --cycle "$cycle" --publish
```

The command checks the files again and shows a fresh plan. Compare it with
the preview. At `Publish cycle 270121 to users? [y/N]`, type `y` only if the
date and changes match. Press Enter to cancel. If anything changed, return
to step 3 or 4 as appropriate.

The publisher uploads new files, verifies new and retained files, replaces
`database/manifest.xml`, then verifies the manifest before cleanup. Keep the
compressed files for retries. Never sync the bucket or edit its manifest by hand.

## 6. Verify in FlightIntel

Look for `Cycle 270121 is live` with your cycle number. On a test device,
open **Downloads** and pull down to refresh. Check all five editions and
their dates. Download them with disposable test data. A future cycle should
appear as upcoming and leave the current data active until 09:01 UTC on its
start date. If the publisher warns about a cached copy, allow up to an hour
and check again.

## If a step fails

| Symptom | Recovery |
| --- | --- |
| Build or refresh failed | Read `tool/data/logs/$cycle/<name>.log`. Fix the cause and rerun the build. A failed refresh forces a rebuild. Repeat `--refresh` if the download itself failed. Add `--serial` for full output. |
| FAA reissued a source | Rebuild with `--refresh fadds`, `--refresh dtpp`, `--refresh dcs` or `--refresh dof`. Repeat the option for multiple sources. Review the checks again. |
| Missing or ambiguous CSV archive | Inspect `CSV_Data/` inside the subscription ZIP in `tool/data/FADDS/$cycle/`. Expect one dated CSV ZIP. A two-date change report alone is insufficient. Retry with `--refresh fadds` once a complete subscription is available. |
| Missing column, malformed row, invalid hemisphere or incomplete runway | Check `tool/data/logs/$cycle/fadds.log` against the subscription's CSV files. Each named runway end needs exactly one record. If the format changed, update [load_nasr.py](load_nasr.py), add a regression test and rebuild. |
| A live file differs or a retained PDF is missing | Stop and investigate. Restore the original local bytes or use a new book filename for a revision. The publisher refuses to replace live files. Escalate missing bucket objects to the maintainer. |
| Bucket changed or an upload failed before the manifest write | Resolve the failure, preview again and review the new plan. Matching uploads can be reused. |
| Failure at or after **Publishing the manifest** | The cycle may already be live. Verify in Downloads and preview again before retrying with the same files. A cleanup failure does not roll back the manifest. |

## Setup

On Ubuntu, use Python 3.11 or newer and install the build dependencies.
`pigz` is optional.

```bash
sudo apt install python3 curl unzip libdbi-perl libdbd-sqlite3-perl \
    libtext-autoformat-perl libtext-csv-perl libjson-perl libxml-twig-perl libwww-perl
```

All three scripts use `tool/data` beside the scripts, regardless of the
working directory. Git ignores this directory. No export is needed.

To reuse data from a different checkout, optionally set `FLIGHTINTEL_DATA`
to its absolute data directory before step 1. Relative overrides resolve
from `tool/`. The Python commands also accept `--data` for a single invocation.

A fresh checkout needs these local inputs in the chosen directory.

- `database/fadds_prev.db` supplies cached airport time zones. If missing,
  decompress a known-good earlier `fadds_YYMMDD.db.gz` into that file.
- Keep the last published `database/<name>_YYMMDD.db.gz` for each type. The
  checker compares with the newest earlier local file of that type.
- Keep each cataloged `library/<category>/<filename>.pdf.gz` or supply its
  new uncompressed PDF as described in step 2.

For preview and publication, install the [Google Cloud CLI](https://docs.cloud.google.com/sdk/docs/install-sdk#deb).
The publisher uses the bucket-only service account at
`~/.config/flightintel/data-key.json` when present. Otherwise it uses the
active `gcloud` login. Confirm the intended account has access to
`gs://flightintel`. Keep credentials outside the repository and logs.

After changing the data tools, run both test suites from the repository root.

```bash
python3 -m unittest discover tool/t
prove tool/t
```
