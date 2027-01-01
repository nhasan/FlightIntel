"""Check the publisher entry point without credentials or live storage."""

import gzip
import io
import os
import sqlite3
import sys
import tempfile
import unittest
from contextlib import closing, redirect_stdout
from pathlib import Path
from unittest.mock import patch

from test_data_cycle import FakeStore, NEXT, NOW, library
import check_data
import publish_data


class PublishCommandTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.data = Path(temp.name) / "data"
        self.store = FakeStore({})
        (self.data / "database").mkdir(parents=True)
        (self.data / "library/regs").mkdir(parents=True)
        (self.data / "library/regs/aim.pdf.gz").write_bytes(b"aim.pdf")
        (self.data / "database/library_270121.db.gz").write_bytes(library(self.data, NEXT, "aim.pdf"))

        def write(name, sql):
            with closing(sqlite3.connect(":memory:")) as db:
                db.executescript(sql)
                (self.data / f"database/{name}_270121.db.gz").write_bytes(gzip.compress(db.serialize()))

        write("fadds", """
            CREATE TABLE airports (SITE_NUMBER, EFFECTIVE_DATE, REF_LATTITUDE_DEGREES,
                REF_LONGITUDE_DEGREES, MAGNETIC_VARIATION_DEGREES, MAGNETIC_VARIATION_DIRECTION,
                FAA_CODE, TIMEZONE_ID);
            INSERT INTO airports VALUES (1, '01/21/2027', 30, -90, 0, 'W', 'AAA', 'UTC');
            CREATE TABLE runways (SITE_NUMBER, RUNWAY_ID, BASE_END_ID, BASE_END_HEADING,
                RECIPROCAL_END_ID, RECIPROCAL_END_HEADING);
            WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i+1 FROM n WHERE i<500)
                INSERT INTO runways SELECT 1, '09/27', '09', 90, '27', 270 FROM n;
        """)
        write("dtpp", """
            CREATE TABLE cycle (TPP_CYCLE, FROM_DATE, TO_DATE);
            INSERT INTO cycle VALUES ('2701', '0901Z 01/21/27', '0901Z 02/18/27');
            CREATE TABLE dtpp (PDF_NAME);
            INSERT INTO dtpp VALUES ('chart.pdf');
        """)
        write("dcs", """
            CREATE TABLE cycle (AFD_CYCLE, FROM_DATE, TO_DATE);
            INSERT INTO cycle VALUES ('24DEC2026', '0901Z 12/24/26', '0901Z 02/18/27');
            CREATE TABLE dafd (PDF_NAME);
            INSERT INTO dafd VALUES ('page.pdf');
        """)
        write("dof", """
            CREATE TABLE dof (LATITUDE_DEGREES, LONGITUDE_DEGREES, HEIGHT_AGL, HEIGHT_MSL);
            INSERT INTO dof VALUES (36, -117, 90, -50);
            CREATE TABLE dof_source (currency_date, records);
            INSERT INTO dof_source VALUES ('2027-01-20', 1);
        """)
        self.dof = self.data / "database/dof_270121.db.gz"

    def publish(self, *options, override=None):
        argv = ["publish_data.py", NEXT.data, *options]
        with (patch.dict(os.environ), patch.object(check_data, "HERE", self.data.parent),
              patch.object(sys, "argv", argv), patch.object(publish_data, "datetime") as clock,
              patch.object(publish_data, "Store", return_value=self.store), redirect_stdout(io.StringIO())):
            os.environ.pop("FLIGHTINTEL_DATA", None)
            if override is not None:
                os.environ["FLIGHTINTEL_DATA"] = str(override)
            clock.now.return_value = NOW
            publish_data.main()

    def test_preview_data_directory(self):
        other = self.data.rename(self.data.parent / "other")
        self.publish("--dry-run", "--accept-changes", override=other.name)
        self.publish("--dry-run", "--accept-changes", override=other)
        self.publish("--dry-run", "--accept-changes", "--data", str(other), override="missing")
        self.assertEqual([], self.store.log)

    def test_yes_and_accept_cannot_publish_a_broken_database(self):
        self.dof.write_bytes(b"invalid gzip")
        with self.assertRaisesRegex(SystemExit, "data has errors"):
            self.publish("--yes", "--accept-changes", "--data", str(self.data))
        self.assertEqual([], self.store.log)

    def test_yes_does_not_accept_unreviewed_changes(self):
        # No previous editions are available in this directory.
        with self.assertRaisesRegex(SystemExit, "Review the differences"):
            self.publish("--yes")
        self.assertEqual([], self.store.log)

    def test_only_the_validated_bytes_can_be_published(self):
        checked = self.dof.read_bytes()

        def confirm(prompt):
            self.dof.write_bytes(b"rebuilt while confirming")
            return "y"

        with patch.object(sys.stdin, "isatty", return_value=True), patch("builtins.input", confirm):
            self.publish("--accept-changes")
        self.assertEqual(checked, self.store.objects["database/dof_270121.db.gz"])
        self.assertIn(publish_data.MANIFEST, self.store.objects)
