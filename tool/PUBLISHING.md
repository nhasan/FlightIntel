# Publish a FlightIntel data cycle

Run both commands from the repository root. Start with [setup](#setup) on a
new machine. If books changed, [update the Library](README.md#library-updates)
before building. If a loader changed, [test it](README.md#testing-loader-changes)
before publishing. The airport job reads FAA NASR CSV and fills in
[two details from AIXM](README.md#airport-and-navaid-details) automatically.

## 1. Preview the next cycle

Refresh obstacles and preview the next cycle close to publication.

```bash
./tool/build_data.sh --refresh dof --preview
```

This refreshes the daily obstacle file, builds or reuses all five databases,
checks them and reads the production bucket. **The preview makes no changes
to the bucket.** To target a specific effective date, add `--cycle YYMMDD`.

- **Date and checks.** Confirm `DATA_CYCLE` is the intended FAA effective
  date. Check the obstacle date and the previous editions used for comparison.
  Look for **All checks passed**. [Resolve any warnings or errors](#if-checks-stop-the-preview).
- **Uploads and retained editions.** Expect five databases for a new cycle
  and any new Library PDFs. If publishing ahead, verify that current editions
  stay available. A retry may need fewer uploads.
- **Deletions.** Review every file marked `-`. Only expired databases and
  PDFs unlisted for at least 183 days qualify. Even a plan with zero uploads
  can change the manifest or delete files.

## 2. Publish the approved plan

Get explicit approval for the exact cycle and plan. Run one publisher at a
time. Keep the same files and data directory. **Copy the command printed by
the preview.** It pins the date even if the next cycle changes at 09:01 UTC.

This example publishes the cycle effective 21 January 2027.

```bash
./tool/build_data.sh --cycle 270121 --publish
```

The publisher rechecks the files and shows a fresh plan. Type `y` only if
the cycle, warnings and plan match what you reviewed. Press Enter to cancel
if anything changed, then preview again.

When the script confirms your cycle is live, refresh **Downloads** on a
test device. Check all five dates and download the editions with disposable
test data. An upcoming cycle should leave the current data active until
09:01 UTC on its effective date.
If the publisher reports a cached copy, allow up to an hour and check again.

## If checks stop the preview

- **Old obstacles.** If the file predates the cycle by more than 14 days,
  wait for a newer file and repeat step 1 with the same `--cycle` date.
- **Other `!` warnings.** Check each difference against the source and
  restore missing comparison archives where possible. Only after review,
  rerun the preview with the same date and `--accept-changes`, for example
  `./tool/build_data.sh --cycle 270121 --preview --accept-changes`.
  This accepts **every warning on that run**. Add the flag separately to
  the publish command if the same warnings remain. Stop on a new warning.
- **`✘` errors.** Fix the cause and preview again. Errors always block
  publication. See [source checks and logs](README.md#source-checks).

## If publication fails

Keep the original compressed files. To review a retry, run
`./tool/build_data.sh --cycle 270121 --preview` with your date and **omit
`--refresh`**. Review the new plan before repeating step 2.

| What happened | What to do |
| --- | --- |
| A live file differs or a retained PDF is missing | Stop. Restore the original bytes or use a new filename for a revised book. Investigate missing bucket objects with the maintainer. |
| The bucket changed or an upload failed before **Publishing the manifest** | Fix the cause and preview the retry. The publisher reuses matching uploads. |
| The failure occurred during or after **Publishing the manifest** | The cycle may be live. Check Downloads first. A cleanup failure leaves the published manifest in place. |

Never sync the bucket or edit `database/manifest.xml` by hand.

## Setup

1. On Ubuntu, use Python 3.11 or newer and install the build dependencies.
   `pigz` is optional.

   ```bash
   sudo apt install python3 curl unzip libdbi-perl libdbd-sqlite3-perl \
       libtext-autoformat-perl libtext-csv-perl libjson-perl libxml-twig-perl libwww-perl
   ```

2. Populate [the local data directory](README.md#local-files) with the last
   published archives, the airport time zone cache and the Library PDFs.
   The default is `tool/data/`. No environment variable is required.
3. Install the [Google Cloud CLI](https://docs.cloud.google.com/sdk/docs/install-sdk#deb)
   for preview and publication. The publisher uses
   `~/.config/flightintel/data-key.json` when present, otherwise the active
   `gcloud` login. Verify the account has access to `gs://flightintel`.
   Keep credentials outside the repository and logs.
