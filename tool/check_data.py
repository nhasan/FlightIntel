#!/usr/bin/env python3

#/*
# * FlightIntel for Pilots
# *
# * Copyright 2026 Nadeem Hasan <nhasan@nadmm.com>
# *
# * This program is free software: you can redistribute it and/or modify
# * it under the terms of the GNU General Public License as published by
# * the Free Software Foundation, either version 3 of the License, or
# * (at your option) any later version.
# *
# * This program is distributed in the hope that it will be useful,
# * but WITHOUT ANY WARRANTY; without even the implied warranty of
# * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
# * GNU General Public License for more details.
# *
# * You should have received a copy of the GNU General Public License
# * along with this program.  If not, see <http://www.gnu.org/licenses/>.
# */

"""Checks a cycle's databases before they can be published.

Errors always stop a release. Differences from the previous cycle stop it until
someone has looked at them and runs again with --accept-changes.
"""

import argparse
import gzip
import hashlib
import os
import re
import shutil
import sqlite3
import sys
import tempfile
from contextlib import closing
from datetime import date, timedelta
from pathlib import Path
from zoneinfo import available_timezones

from data_cycle import Cycle

HERE = Path(__file__).resolve().parent
LAYOUT_LIST = HERE / "fadds_layouts.sha256"
NAMES = ("fadds", "dtpp", "dcs", "dof", "library")
# Record layouts that load_fadds.pl depends on.
LAYOUTS = ("apt", "Twr", "awos", "nav", "ils", "aff", "Wxl", "com")

MAX_ROW_CHANGE = 0.10
MIN_ROW_CHANGE = 25
MAX_FILL_CHANGE = 0.10
MIN_FILL_ROWS = 200
MIN_HEADING_MATCH = 0.98
MAX_MISSING_ZONES = 5


class Report:
    def __init__(self):
        self.errors, self.changes, self.notes = [], [], []


# --- Record layouts --------------------------------------------------------

def layout_digest(path):
    """Ignores line endings, trailing space and the date the FAA stamps on each issue."""
    lines = path.read_text("latin-1").splitlines()
    kept = [line.rstrip() for line in lines if "INFORMATION EFFECTIVE DATE" not in line]
    return hashlib.sha256("\n".join(kept).encode()).hexdigest()


def layout_digests(folder):
    return {name: layout_digest(Path(folder) / "Layout_Data" / f"{name}_rf.txt") for name in LAYOUTS}


def changed_layouts(folder, known=LAYOUT_LIST):
    expected = dict(reversed(line.split()) for line in Path(known).read_text().splitlines())
    return [name for name, digest in layout_digests(folder).items() if expected.get(name) != digest]


# --- Databases -------------------------------------------------------------

def rows(db, sql):
    return db.execute(sql).fetchall()


def value(db, sql):
    return db.execute(sql).fetchone()[0]


def tables(db):
    names = rows(db, "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")
    return {name: [column[1] for column in rows(db, f'PRAGMA table_info("{name}")')] for (name,) in names}


def compare(name, db, old, report):
    """Compares the row counts and how often each column has a value."""
    now, before = tables(db), tables(old)
    for table, columns in before.items():
        if table not in now:
            report.errors.append(f"{name}: table {table} is missing")
            continue
        for column in set(columns) - set(now[table]):
            report.errors.append(f"{name}: column {table}.{column} is missing")
        count, was = (value(each, f'SELECT count(*) FROM "{table}"') for each in (db, old))
        if was and not count:
            report.errors.append(f"{name}: table {table} is empty, it had {was:,} rows")
            continue
        if abs(count - was) > max(MIN_ROW_CHANGE, was * MAX_ROW_CHANGE):
            report.changes.append(f"{name}: {table} went from {was:,} to {count:,} rows")
        if min(count, was) < MIN_FILL_ROWS:
            continue
        shared = [column for column in columns if column in now[table]]
        sql = "SELECT " + ", ".join(f"avg(coalesce(\"{c}\", '') <> '')" for c in shared) + f' FROM "{table}"'
        for column, fill, had in zip(shared, rows(db, sql)[0], rows(old, sql)[0]):
            if abs(fill - had) > MAX_FILL_CHANGE:
                report.changes.append(
                    f"{name}: {table}.{column} has a value in {fill:.0%} of rows, it was {had:.0%}")


def heading_matches(db):
    """Returns how many runway ends point the way their number says, and how many were checked.

    The FAA gives true headings and numbers runways by magnetic ones.
    """
    good = total = 0
    for *ends, variation, side in rows(db, """
            SELECT BASE_END_ID, BASE_END_HEADING, RECIPROCAL_END_ID, RECIPROCAL_END_HEADING,
                   MAGNETIC_VARIATION_DEGREES, MAGNETIC_VARIATION_DIRECTION
            FROM runways JOIN airports USING (SITE_NUMBER)"""):
        for end, heading in (ends[:2], ends[2:]):
            number = re.fullmatch(r"(\d\d?)[LRC]?", str(end or ""))
            if not number or heading in (None, ""):
                continue
            total += 1
            try:
                magnetic = float(heading) + float(variation or 0) * (1 if side == "W" else -1)
            except ValueError:
                continue
            off = (magnetic - int(number[1]) * 10 + 180) % 360 - 180
            good += abs(off) <= 20
    return good, total


def check_fadds(db, cycle, report):
    stamp = f"{cycle.day:%m/%d/%Y}"
    dates = [day for (day,) in rows(db, "SELECT DISTINCT EFFECTIVE_DATE FROM airports")]
    if dates != [stamp]:
        report.errors.append(f"fadds: airports are dated {', '.join(map(str, dates[:3])) or 'nothing'}, not {stamp}")

    off_map = value(db, """SELECT count(*) FROM airports
        WHERE abs(coalesce(REF_LATTITUDE_DEGREES, 0)) NOT BETWEEN 0.01 AND 90
           OR abs(coalesce(REF_LONGITUDE_DEGREES, 0)) NOT BETWEEN 0.01 AND 180""")
    if off_map:
        report.errors.append(f"fadds: {off_map:,} airports have no usable position")

    good, total = heading_matches(db)
    if total < 1000 or good < total * MIN_HEADING_MATCH:
        report.errors.append(f"fadds: only {good:,} of {total:,} runway headings match the runway numbers")
    split = value(db, """SELECT count(*) FROM runways WHERE RUNWAY_ID LIKE '%/%'
        AND RUNWAY_ID <> BASE_END_ID || '/' || RECIPROCAL_END_ID""")
    if split > 50:
        report.errors.append(f"fadds: {split:,} runways have end IDs that don't match the runway")

    zones = rows(db, "SELECT FAA_CODE, coalesce(TIMEZONE_ID, '') FROM airports")
    missing = [code for code, zone in zones if not zone]
    unknown = sorted({zone for _, zone in zones if zone} - available_timezones())
    if unknown:
        report.errors.append(f"fadds: unknown time zones {', '.join(unknown[:5])}")
    if missing:
        text = f"fadds: {len(missing):,} airports have no time zone: {', '.join(missing[:10])}"
        (report.changes if len(missing) > MAX_MISSING_ZONES else report.notes).append(text)

    # Older catalogs have only the boundary columns and no AIXM supplement.
    if "RESPONSIBLE_ARTCC_ID" in tables(db)["airports"]:
        check_supplements(db, report)


def check_supplements(db, report):
    """Flag incomplete center or navaid data even when it affects only one facility."""
    def flag(label, missing):
        if missing:
            examples = ", ".join(" ".join(str(field) for field in row if field) for row in missing[:10])
            report.changes.append(f"fadds: missing {label} ({len(missing):,}): {examples}")

    for role in ("boundary", "responsible"):
        flag(f"{role} ARTCC", rows(db, f"""
            SELECT FAA_CODE FROM airports
            WHERE coalesce({role}_ARTCC_ID, '') = '' OR coalesce({role}_ARTCC_NAME, '') = ''
            ORDER BY FAA_CODE"""))
    flag("navaid class", rows(db, """
        SELECT NAVAID_ID, NAVAID_TYPE, NAVAID_NAME, ASSOC_CITY FROM nav1
        WHERE coalesce(NAVAID_CLASS, '') = ''
        ORDER BY NAVAID_ID, NAVAID_TYPE, NAVAID_NAME, ASSOC_CITY"""))


def check_edition(name, db, start, label, report):
    """Checks a publication's own cycle record, such as 0901Z  12/24/26."""
    column = {"dtpp": "TPP_CYCLE", "dcs": "AFD_CYCLE"}[name]
    end = Cycle(start).plus(2 if name == "dcs" else 1).day
    found = rows(db, f"SELECT {column}, FROM_DATE, TO_DATE FROM cycle")
    if (len(found) != 1 or found[0][0] != label
            or str(found[0][1]).split() != ["0901Z", f"{start:%m/%d/%y}"]
            or str(found[0][2]).split() != ["0901Z", f"{end:%m/%d/%y}"]):
        report.errors.append(f"{name}: expected edition {label} from {start} to {end}, found {found}")


def check_pdfs(name, db, report):
    bad = value(db, f"SELECT count(*) FROM {'dafd' if name == 'dcs' else 'dtpp'} "
                    "WHERE coalesce(PDF_NAME, '') NOT LIKE '%.pdf' AND coalesce(PDF_NAME, '') <> ''")
    if bad:
        report.errors.append(f"{name}: {bad:,} entries don't name a PDF")


def check_dof(db, cycle, report):
    bad = value(db, """SELECT count(*) FROM dof
        WHERE abs(coalesce(LATITUDE_DEGREES, 0)) NOT BETWEEN 0.01 AND 90
           OR abs(coalesce(LONGITUDE_DEGREES, 0)) NOT BETWEEN 0.01 AND 180
           OR typeof(HEIGHT_AGL) <> 'integer' OR HEIGHT_AGL < 0
           OR typeof(HEIGHT_MSL) <> 'integer'""")
    if bad:
        report.errors.append(f"dof: {bad:,} obstacles have an unusable position or height")
    # A later download may have replaced DOF.DAT without a successful rebuild.
    source = rows(db, "SELECT currency_date, records FROM dof_source")
    if len(source) != 1:
        report.errors.append(f"dof: expected one source record, found {len(source)}")
        return
    stamp, records = source[0]
    count = value(db, "SELECT count(*) FROM dof")
    if not count:
        report.errors.append("dof: no obstacles")
    elif count != records:
        report.errors.append(f"dof: source lists {records} obstacles, found {count:,}")
    try:
        current = date.fromisoformat(stamp)
        if stamp != current.isoformat():
            raise ValueError
    except (TypeError, ValueError):
        report.errors.append(f"dof: invalid currency date {stamp!r}")
        return
    report.notes.append(f"dof: obstacles are current to {current}")
    if current < cycle.day - timedelta(14):
        report.changes.append(f"dof: obstacles are current to {current}, more than two weeks before the "
                              "cycle starts. Rebuild closer to the start with --refresh dof")


def check_library(db, data, report):
    books = rows(db, "SELECT CATEGORY_CODE, BOOK_NAME, DOWNLOAD_SIZE FROM library")
    if not books:
        report.errors.append("library: no documents")
    for category, book, size in books:
        file = data / "library" / category / f"{book}.gz"
        actual = file.stat().st_size if file.exists() else 0
        if not actual:
            report.errors.append(f"library: {category}/{book} is missing")
        elif size != actual:
            report.errors.append(f"library: {category}/{book} is {actual:,} bytes, the database says {size}")


def unpack(source, folder):
    target = Path(folder) / source.name.removesuffix(".gz")
    with gzip.open(source) as packed, target.open("wb") as file:
        shutil.copyfileobj(packed, file)
    return target


def previous(folder, name, cycle):
    """The newest earlier edition still on this computer."""
    older = [file for file in Path(folder).glob(f"{name}_*.db.gz")
             if re.fullmatch(rf"{name}_\d{{6}}\.db\.gz", file.name) and file.name < f"{name}_{cycle.data}.db.gz"]
    return max(older, key=lambda file: file.name, default=None)


def check(data, cycle, names=NAMES):
    data, report = Path(data), Report()
    folder = data / "database"
    with tempfile.TemporaryDirectory(prefix="flightintel-") as temp:
        for name in names:
            source = folder / f"{name}_{cycle.data}.db.gz"
            try:
                with closing(sqlite3.connect(unpack(source, temp))) as db:
                    if value(db, "PRAGMA integrity_check") != "ok":
                        report.errors.append(f"{name}: the database is damaged")
                        continue
                    if name == "fadds":
                        check_fadds(db, cycle, report)
                    elif name == "dtpp":
                        check_edition(name, db, cycle.day, cycle.dtpp, report)
                        check_pdfs(name, db, report)
                    elif name == "dcs":
                        check_edition(name, db, cycle.supplement, cycle.dcs, report)
                        check_pdfs(name, db, report)
                    elif name == "dof":
                        check_dof(db, cycle, report)
                    else:
                        check_library(db, data, report)
                    old = previous(folder, name, cycle)
                    if old is None:
                        report.changes.append(f"{name}: no earlier edition here to compare with")
                        continue
                    with closing(sqlite3.connect(unpack(old, temp))) as before:
                        compare(name, db, before, report)
                    report.notes.append(f"{name}: compared with {old.name}")
            except (OSError, EOFError, sqlite3.Error) as error:
                report.errors.append(f"{name}: {error}")
    return report


def validate(data, cycle, accept_changes):
    """Apply the same release checks for build-only and publishing commands."""
    report = check(data, cycle)
    for mark, found in (("•", report.notes), ("!", report.changes), ("✘", report.errors)):
        for line in found:
            print(f"  {mark} {line}")
    if report.errors:
        sys.exit("The data has errors and can't be published.")
    if report.changes and not accept_changes:
        sys.exit("Review the differences marked with !. If they are right, run again with --accept-changes.")
    print("  ✔ All checks passed" + (", differences accepted" if report.changes else ""))


def add_data_argument(parser):
    # build_data.sh changes to this directory before resolving a relative override.
    default = HERE / (os.environ.get("FLIGHTINTEL_DATA") or "data")
    parser.add_argument("--data", default=default, type=Path,
                        help="data directory (defaults to FLIGHTINTEL_DATA or data beside the script)")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("cycle", nargs="?", help="YYMMDD")
    add_data_argument(parser)
    parser.add_argument("--accept-changes", action="store_true", help="the listed differences have been reviewed")
    parser.add_argument("--layouts", type=Path, metavar="DIR", help="only compare the FADDS record layouts in DIR")
    parser.add_argument("--update-layouts", type=Path, metavar="DIR",
                        help="record DIR's layouts as the ones load_fadds.pl reads")
    args = parser.parse_args()

    if args.update_layouts:
        found = layout_digests(args.update_layouts)
        LAYOUT_LIST.write_text("".join(f"{digest}  {name}\n" for name, digest in found.items()))
        return
    if args.layouts:
        changed = changed_layouts(args.layouts)
        if changed:
            files = ", ".join(f"{name}_rf.txt" for name in changed)
            sys.exit(f"The FAA changed the record layout in {files}.\n"
                     f"Compare it with an earlier cycle and check the offsets in load_fadds.pl. "
                     f"Then run check_data.py --update-layouts '{args.layouts}'.")
        print("Record layouts are unchanged")
        return
    if not args.cycle:
        parser.error("give a cycle, such as 261224")

    validate(args.data, Cycle.parse(args.cycle), args.accept_changes)


if __name__ == "__main__":
    main()
