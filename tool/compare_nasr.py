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
"""Compares an airport database from the CSV files with one from the text files.

Shows the rows that only one of them has and the values that differ, column by
column. Remove it along with load_fadds.pl once the text files have ended.
"""

import argparse
import re
import sqlite3
from collections import defaultdict
from pathlib import Path

RUNWAY = ("SITE_NUMBER", "RUNWAY_ID")
CENTER = ("ARTCC_ID", "SITE_LOCATION", "FACILITY_TYPE")
KEYS = {
    "airports": ("SITE_NUMBER",), "runways": RUNWAY, "attendance": ("SITE_NUMBER", "SEQUENCE_NUMBER"),
    "remarks": ("SITE_NUMBER", "REMARK_NAME"), "ars": (*RUNWAY, "RUNWAY_END_ID", "ARRESTING_DEVICE"),
    "tower1": ("FACILITY_ID",), "tower2": ("FACILITY_ID",),
    "tower3": ("FACILITY_ID", "MASTER_AIRPORT_FREQ", "MASTER_AIRPORT_FREQ_USE"),
    "tower4": ("FACILITY_ID", "MASTER_AIRPORT_SERVICES"), "tower5": ("FACILITY_ID",),
    "tower6": ("FACILITY_ID", "REMARK_TEXT"),
    "tower7": ("FACILITY_ID", "SATELLITE_AIRPORT_SITE_NUMBER", "SATELLITE_AIRPORT_FREQ", "SATELLITE_AIRPORT_FREQ_USE"),
    "tower8": ("FACILITY_ID",), "tower9": ("FACILITY_ID", "ATIS_SERIAL_NO"),
    "awos1": ("WX_SENSOR_IDENT", "WX_SENSOR_TYPE"), "awos2": ("WX_SENSOR_IDENT", "WX_STATION_REMARKS"),
    "nav1": ("NAVAID_ID", "NAVAID_TYPE", "ASSOC_CITY", "ASSOC_STATE"), "nav2": ("NAVAID_ID", "NAVAID_TYPE", "REMARK_TEXT"),
    "ils1": (*RUNWAY, "ILS_TYPE"), "ils2": (*RUNWAY, "ILS_TYPE"), "ils3": (*RUNWAY, "ILS_TYPE"),
    "ils4": (*RUNWAY, "ILS_TYPE"), "ils5": (*RUNWAY, "ILS_TYPE", "MARKER_TYPE"), "ils6": (*RUNWAY, "ILS_TYPE", "ILS_REMARKS"),
    "aff1": CENTER, "aff2": ("ARTCC_ID", "REMARK_TEXT"), "aff3": (*CENTER, "SITE_FREQUENCY", "IFR_FACILITY_ID"),
    "aff4": (*CENTER, "REMARK_FREQUENCY"), "wxl": ("LOCATION_ID", "ASSOC_STATE", "ASSOC_CITY"),
    "com": ("COMM_OUTLET_ID", "COMM_OUTLET_TYPE"),
}
IGNORED = {"_id", "NAV1_ROW_ID", "TIMEZONE_ID"}


def plain(value):
    if isinstance(value, float):
        return f"{value:.4f}".rstrip("0").rstrip(".")
    return "NULL" if value is None else str(value)


def load(db, table):
    found = defaultdict(list)
    for row in db.execute(f"SELECT * FROM {table} ORDER BY _id"):
        row = {column: plain(row[column]) for column in row.keys() if column not in IGNORED}
        found[tuple(row[column] for column in KEYS[table])].append(row)
    return found


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("text", type=Path, help="database from load_fadds.pl")
    parser.add_argument("csv", type=Path, help="database from load_nasr.py")
    parser.add_argument("-n", "--examples", type=int, default=3)
    parser.add_argument("table", nargs="*", help="only these tables")
    args = parser.parse_args()
    databases = [sqlite3.connect(f"{path.resolve().as_uri()}?mode=ro", uri=True) for path in (args.text, args.csv)]
    for db in databases:
        db.row_factory = sqlite3.Row
    for table in args.table or KEYS:
        old, new = (load(db, table) for db in databases)
        count, now = (sum(map(len, rows.values())) for rows in (old, new))
        print(f"{table}: {count:,} rows from text, {now:,} from CSV")
        for name, rows, other in (("text", old, new), ("CSV", new, old)):
            only = [key for key in rows if len(rows[key]) > len(other.get(key, ()))]
            if only:
                print(f"  only in {name}: {len(only):,}, such as", *only[:args.examples], sep="\n    ")
        changed = defaultdict(list)
        for key, rows in old.items():
            for before, after in zip(rows, new.get(key, ())):
                for column, value in before.items():
                    if value != after[column]:
                        changed[column].append(f"{' '.join(key)}: {value[:60]!r} is now {after[column][:60]!r}")
        for column, examples in changed.items():
            print(f"  {column} differs in {len(examples):,}, such as", *examples[:args.examples], sep="\n    ")


if __name__ == "__main__":
    main()
