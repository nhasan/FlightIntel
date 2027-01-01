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

"""Works out the FAA's names for a data cycle from its start date.

The FAA publishes on a fixed 28-day calendar, so nothing here needs editing
from one cycle to the next. The Chart Supplement comes out every other cycle.
"""

import argparse
import sys
from dataclasses import dataclass
from datetime import date, datetime, time, timedelta, timezone

DAYS = 28
# A cycle that also starts a new Chart Supplement edition.
ANCHOR = date(2026, 12, 24)
MONTHS = "JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC".split()


@dataclass(frozen=True, order=True)
class Cycle:
    day: date

    def __post_init__(self):
        if (self.day - ANCHOR).days % DAYS:
            before = self.day - timedelta((self.day - ANCHOR).days % DAYS)
            raise ValueError(f"{self.day} doesn't start a data cycle. The nearest ones start on "
                             f"{before} and {before + timedelta(DAYS)}.")

    @classmethod
    def parse(cls, text):
        """Reads YYMMDD, as used in the database file names."""
        return cls(datetime.strptime(text, "%y%m%d").date())

    @classmethod
    def at(cls, now):
        """The cycle in effect at an instant. Cycles change at 0901Z."""
        day = (now.astimezone(timezone.utc) - timedelta(hours=9, minutes=1)).date()
        return cls(day - timedelta((day - ANCHOR).days % DAYS))

    def plus(self, cycles):
        return Cycle(self.day + timedelta(DAYS * cycles))

    @property
    def start(self):
        return datetime.combine(self.day, time(9, 1), timezone.utc)

    @property
    def end(self):
        return self.start + timedelta(DAYS)

    @property
    def data(self):
        return self.day.strftime("%y%m%d")

    @property
    def fadds(self):
        return self.day.isoformat()

    @property
    def dtpp(self):
        """The year and the cycle's number within it. Most years have 13, some 14."""
        return f"{self.day:%y}{(self.day.timetuple().tm_yday - 1) // DAYS + 1:02}"

    @property
    def supplement(self):
        """The start of the Chart Supplement edition in effect during this cycle."""
        return self.day - timedelta((self.day - ANCHOR).days % (2 * DAYS))

    @property
    def dcs(self):
        day = self.supplement
        return f"{day:%d}{MONTHS[day.month - 1]}{day:%Y}"


def choose(text, now):
    current = Cycle.at(now)
    return {"current": current, "next": current.plus(1)}.get(text) or Cycle.parse(text)


def main():
    parser = argparse.ArgumentParser(description="Prints a data cycle's names as shell variables.")
    parser.add_argument("cycle", nargs="?", default="next", help="next (default), current or YYMMDD")
    try:
        cycle = choose(parser.parse_args().cycle, datetime.now(timezone.utc))
    except ValueError as error:
        sys.exit(str(error))
    print(f"DATA_CYCLE={cycle.data}\nFADDS_CYCLE={cycle.fadds}\n"
          f"DTPP_CYCLE={cycle.dtpp}\nDCS_CYCLE={cycle.dcs}")


if __name__ == "__main__":
    main()
