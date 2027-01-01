"""Publication intervals, airport positions and obstacle data validation."""

import sqlite3
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from check_data import Report, check_dof, check_edition, check_fadds
from data_cycle import Cycle

CYCLE = Cycle.parse("270121")


class ValidationTest(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.addCleanup(self.db.close)

    def test_publication_expirations(self):
        # On 21 January the December supplement is still current for another 28 days.
        for name, column, start, label in (
                ("dtpp", "TPP_CYCLE", CYCLE.day, CYCLE.dtpp),
                ("dcs", "AFD_CYCLE", CYCLE.supplement, CYCLE.dcs)):
            self.db.execute(f"CREATE TABLE cycle ({column}, FROM_DATE, TO_DATE)")
            for end in ("0901Z  02/18/27", "0901Z 01/21/27", "0901Z 03/18/27", "0900Z 02/18/27", None):
                with self.subTest(name=name, end=end):
                    self.db.execute("DELETE FROM cycle")
                    self.db.execute("INSERT INTO cycle VALUES (?, ?, ?)", (label, f"0901Z {start:%m/%d/%y}", end))
                    report = Report()
                    check_edition(name, self.db, start, label, report)
                    self.assertEqual(bool(report.errors), end != "0901Z  02/18/27")
            self.db.execute("DROP TABLE cycle")

    def test_airport_coordinates_are_required(self):
        self.db.executescript("""
            CREATE TABLE airports (SITE_NUMBER, EFFECTIVE_DATE, REF_LATTITUDE_DEGREES,
                REF_LONGITUDE_DEGREES, MAGNETIC_VARIATION_DEGREES, MAGNETIC_VARIATION_DIRECTION,
                FAA_CODE, TIMEZONE_ID);
            INSERT INTO airports VALUES
                (1, '01/21/2027', NULL, -90, 0, 'W', 'AAA', 'UTC'),
                (2, '01/21/2027', 30, NULL, 0, 'W', 'BBB', 'UTC');
            CREATE TABLE runways (SITE_NUMBER, RUNWAY_ID, BASE_END_ID, BASE_END_HEADING,
                RECIPROCAL_END_ID, RECIPROCAL_END_HEADING);
        """)
        self.db.executemany("INSERT INTO runways VALUES (?, '09/27', '09', 90, '27', 270)", [(1,)] * 500)
        report = Report()
        check_fadds(self.db, CYCLE, report)
        self.assertEqual(["fadds: 2 airports have no usable position"], report.errors)


class ObstacleTest(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.addCleanup(self.db.close)
        self.db.executescript("""
            CREATE TABLE dof (LATITUDE_DEGREES REAL, LONGITUDE_DEGREES REAL,
                              HEIGHT_AGL INTEGER, HEIGHT_MSL INTEGER);
            INSERT INTO dof VALUES (36, -117, 90, -50);
            CREATE TABLE dof_source (currency_date TEXT, records INTEGER);
            INSERT INTO dof_source VALUES ('2027-01-07', 1);
        """)

    def check(self):
        report = Report()
        check_dof(self.db, CYCLE, report)
        return report

    def test_currency_comes_from_the_database(self):
        report = self.check()
        self.assertEqual([], report.errors)
        self.assertEqual([], report.changes)
        self.db.execute("UPDATE dof_source SET currency_date = '2027-01-06'")
        self.assertIn("2027-01-06", self.check().changes[0])
        for invalid in (None, "2027-02-30", "01/07/27"):
            with self.subTest(stamp=invalid):
                self.db.execute("UPDATE dof_source SET currency_date = ?", (invalid,))
                self.assertTrue(self.check().errors)

    def test_require_one_source_and_matching_nonzero_count(self):
        self.db.execute("INSERT INTO dof_source SELECT * FROM dof_source")
        self.assertTrue(self.check().errors)
        self.db.execute("DELETE FROM dof_source")
        self.assertTrue(self.check().errors)
        self.db.execute("INSERT INTO dof_source VALUES ('2027-01-07', 2)")
        self.assertTrue(self.check().errors)
        self.db.execute("UPDATE dof_source SET records = 0")
        self.db.execute("DELETE FROM dof")
        self.assertTrue(self.check().errors)

    def test_invalid_obstacles(self):
        for obstacle in ((None, -117, 90, 50), (36, None, 90, 50), (36, -117, -1, 50),
                         (36, -117, "XYZ", 50), (36, -117, 90, "12xx"),
                         (36, -117, None, 50), (36, -117, 90, None)):
            with self.subTest(obstacle=obstacle):
                self.db.execute("DELETE FROM dof")
                self.db.execute("INSERT INTO dof VALUES (?, ?, ?, ?)", obstacle)
                self.assertTrue(self.check().errors)
