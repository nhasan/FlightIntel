"""Run build_data.sh with disposable archives and offline stand-ins for the loaders."""

import gzip
import io
import os
import shutil
import subprocess
import tempfile
import unittest
import zipfile
from pathlib import Path


class BuildTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        for name in ("build_data.sh", "data_cycle.py", "nasr_aixm.py"):
            shutil.copy(Path(__file__).resolve().parents[1] / name, self.root)
        for name in ("library_data.csv", "atc_phones.csv"):
            (self.root / name).touch()

        def script(name, body):
            path = self.root / name
            path.write_text("#!/bin/bash\nset -eu\n" + body + "\n")
            path.chmod(0o755)

        # curl receives --output, destination and URL as its last three arguments.
        script("curl", 'cp source.zip "${@: -2:1}"')
        (self.root / "nasr_schema.sql").write_text("csv")
        script("load_nasr.py", 'test ! -e fail-csv\ncat nasr_schema.sql > "$2"')
        for name in ("load_fadds.pl", "load_dtpp_metadata.pl", "load_dafd_metadata.pl", "load_library.pl"):
            script(name, 'echo database > "${!#}"')
        for name in ("load_atc_phones.pl", "cached_tz_lookup.pl", "load_wx_stations.pl",
                     "geonames_tz_lookup.pl"):
            script(name, "exit 0")
        script("check_data.py", 'if [[ $1 == --layouts ]]; then touch checked-layouts; fi')
        script("load_dof.pl", 'cat "$1/DOF.DAT" > "$2"\ntest ! -e fail')
        script("publish_data.py", 'printf "%s\\n" "$@" > publish-args\ntest ! -e fail-plan')
        self.db = self.root / "data/database/dof_270121.db.gz"
        self.stamp = self.root / "data/stamps/dof_270121"

    def source(self, content, *, csv=True, legacy=False):
        with zipfile.ZipFile(self.root / "source.zip", "w") as archive:
            archive.writestr("DOF.DAT", content)
            if csv:
                data = io.BytesIO()
                with zipfile.ZipFile(data, "w") as inner:
                    inner.writestr("APT_BASE.csv", f"ARPT_NAME,EFF_DATE\n{content},2027/01/21\n")
                archive.writestr("CSV_Data/21_Jan_2027_CSV.zip", data.getvalue())
            if legacy:
                for name in ("apt", "Twr", "awos", "nav", "ils", "aff", "Wxl", "com"):
                    archive.writestr(f"Layout_Data/{name}_rf.txt", "layout")
                    archive.writestr(f"{name.upper()}.txt", "legacy")

    def build(self, *flags, cycle="270121", expected=0, data=None):
        caller = self.root / "caller"
        caller.mkdir(exist_ok=True)
        env = {**os.environ, "PATH": f"{self.root}:{os.environ['PATH']}"}
        env.pop("FLIGHTINTEL_DATA", None)
        if data is not None:
            env["FLIGHTINTEL_DATA"] = data
        result = subprocess.run([self.root / "build_data.sh", "--serial", "--cycle", cycle, *flags],
                                cwd=caller, env=env, text=True, stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, timeout=20)
        self.assertEqual(expected, result.returncode, result.stdout)
        return result.stdout

    def test_preview_refreshes_requested_source_and_prints_the_resolved_cycle(self):
        self.source("old")
        self.build()
        self.assertFalse((self.root / "publish-args").exists())
        self.source("new")
        output = self.build("--refresh", "dof", "--preview")
        self.assertEqual(b"new", gzip.decompress(self.db.read_bytes()))
        self.assertEqual(["270121", "--data", "data", "--dry-run"],
                         (self.root / "publish-args").read_text().splitlines())
        self.assertIn("./tool/build_data.sh --cycle 270121 --publish", output)

    def test_preview_passes_overrides_and_stops_on_plan_failure(self):
        self.source("current")
        output = self.build("--preview", data="shared data")
        self.assertIn(r"FLIGHTINTEL_DATA=shared\ data ./tool/build_data.sh --cycle 270121 --publish", output)
        (self.root / "fail-plan").touch()
        output = self.build("--preview", "--accept-changes", data="shared data", expected=1)
        self.assertEqual(["270121", "--data", "shared data", "--accept-changes", "--dry-run"],
                         (self.root / "publish-args").read_text().splitlines())
        self.assertNotIn("--publish", output)

    def test_next_cycle_preview_pins_the_date_for_publication(self):
        self.source("current")
        output = self.build("--preview", cycle="next")
        cycle = (self.root / "publish-args").read_text().splitlines()[0]
        self.assertRegex(cycle, r"^\d{6}$")
        self.assertIn(f"./tool/build_data.sh --cycle {cycle} --publish", output)

    def test_preview_cannot_publish_or_use_a_text_comparison(self):
        self.build("--preview", "--publish", expected=2)
        self.build("-p", "--preview", expected=2)
        self.build("--preview", "--format", "txt", expected=2)
        self.assertFalse((self.root / "publish-args").exists())

    def test_csv_is_the_default_even_when_rebuilding_an_older_cycle(self):
        self.source("old")
        self.build(cycle="261224")
        db = self.root / "data/database/fadds_261224.db.gz"
        self.assertEqual(b"csv", gzip.decompress(db.read_bytes()))
        self.assertFalse((self.root / "checked-layouts").exists())
        (self.root / "nasr_schema.sql").write_text("updated")
        self.build(cycle="261224")
        self.assertEqual(b"updated", gzip.decompress(db.read_bytes()))

    def test_text_comparison_leaves_the_csv_build_intact(self):
        self.source("current")
        self.build()
        self.build("--format", "txt", expected=1)  # No legacy layouts.
        self.assertFalse((self.root / "data/comparison/fadds_270121.db").exists())
        self.source("current", legacy=True)
        self.build("--refresh", "fadds")
        self.assertFalse((self.root / "data/FADDS/270121/APT.txt").exists())
        db = self.root / "data/database/fadds_270121.db.gz"
        cache = self.root / "data/database/fadds_prev.db"
        original = db.read_bytes()
        self.build("--format", "txt")
        self.assertEqual(b"database\n", (self.root / "data/comparison/fadds_270121.db").read_bytes())
        self.assertEqual(original, db.read_bytes())
        self.assertEqual(b"csv", cache.read_bytes())
        self.assertTrue((self.root / "checked-layouts").exists())
        self.build("--publish", "--format", "txt", expected=2)
        self.build("--format", "txt", "--refresh", "fadds", expected=2)
        self.assertFalse((self.root / "publish-args").exists())
        (self.root / "fail-csv").touch()  # The existing CSV stamp should still be valid.
        self.build("--publish")
        self.assertEqual(b"csv", gzip.decompress(db.read_bytes()))
        self.assertTrue((self.root / "publish-args").exists())

    def test_aixm_reader_change_invalidates_only_the_airport_build(self):
        self.source("current")
        self.build()
        (self.root / "nasr_aixm.py").write_text("# updated")
        (self.root / "fail-csv").touch()
        self.build("--preview", expected=1)
        self.assertFalse((self.root / "data/stamps/fadds_270121").exists())
        self.assertTrue(self.stamp.exists())
        self.assertFalse((self.root / "publish-args").exists())

    def test_refresh_cannot_load_an_old_extracted_csv_archive(self):
        # Exercise the real archive selection with a minimal airport record.
        shutil.copy(Path(__file__).resolve().parents[1] / "load_nasr.py", self.root / "nasr.py")
        (self.root / "load_nasr.py").write_text("""#!/usr/bin/env python3
import sys
from nasr import Source
from pathlib import Path
airport = next(Source(sys.argv[1]).rows("APT_BASE"))
Path(sys.argv[2]).write_text(airport["ARPT_NAME"])
""")
        self.source("old")
        self.build()
        src = self.root / "data/FADDS/270121"
        with zipfile.ZipFile(self.root / "source.zip") as archive:
            archive.extract("CSV_Data/21_Jan_2027_CSV.zip", src)
        self.source("incomplete", csv=False)
        self.build("--refresh", "fadds", "--publish", expected=1)
        self.build("--publish", expected=1)
        self.assertFalse((self.root / "data/stamps/fadds_270121").exists())
        self.assertFalse((self.root / "publish-args").exists())
        db = self.root / "data/database/fadds_270121.db.gz"
        self.assertEqual(b"old", gzip.decompress(db.read_bytes()))
        self.source("reissued")
        self.build("--refresh", "fadds")
        self.assertEqual(b"reissued", gzip.decompress(db.read_bytes()))

    def test_csv_failure_stops_publication_without_text_fallback(self):
        self.source("current")
        (self.root / "fail-csv").touch()
        self.build("--publish", expected=1)
        self.assertFalse((self.root / "data/database/fadds_270121.db.gz").exists())
        self.assertFalse((self.root / "publish-args").exists())

    def test_relative_data_override_is_beside_the_script(self):
        self.source("custom")
        self.build(data="other data")
        self.assertTrue((self.root / "other data/database/dof_270121.db.gz").is_file())
        self.assertFalse(self.db.exists())

    def test_failed_refresh_cannot_reuse_the_old_database(self):
        self.source("old")
        self.build()
        self.assertTrue(self.stamp.exists())
        self.source("new")
        (self.root / "fail").touch()
        self.build("--refresh", "dof", "--publish", expected=1)
        self.assertEqual("new", (self.root / "data/DOF/270121/DOF.DAT").read_text())
        self.assertEqual(b"old", gzip.decompress(self.db.read_bytes()))
        self.assertFalse(self.stamp.exists())
        self.assertFalse((self.root / "publish-args").exists())

        (self.root / "fail").unlink()
        self.build("--publish", "--accept-changes")
        self.assertEqual(b"new", gzip.decompress(self.db.read_bytes()))
        self.assertTrue(self.stamp.exists())
        self.assertEqual(["270121", "--data", "data", "--accept-changes"],
                         (self.root / "publish-args").read_text().splitlines())
