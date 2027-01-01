"""Run build_data.sh with disposable archives and offline stand-ins for the loaders."""

import gzip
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
        for name in ("build_data.sh", "data_cycle.py"):
            shutil.copy(Path(__file__).resolve().parents[1] / name, self.root)
        for name in ("library_data.csv", "atc_phones.csv"):
            (self.root / name).touch()

        def script(name, body):
            path = self.root / name
            path.write_text("#!/bin/bash\nset -eu\n" + body + "\n")
            path.chmod(0o755)

        # curl receives --output, destination and URL as its last three arguments.
        script("curl", 'cp source.zip "${@: -2:1}"')
        for name in ("load_fadds.pl", "load_dtpp_metadata.pl", "load_dafd_metadata.pl", "load_library.pl"):
            script(name, 'echo database > "${!#}"')
        for name in ("load_atc_phones.pl", "cached_tz_lookup.pl", "load_wx_stations.pl",
                     "geonames_tz_lookup.pl", "check_data.py"):
            script(name, "exit 0")
        script("load_dof.pl", 'cat "$1/DOF.DAT" > "$2"\ntest ! -e fail')
        script("publish_data.py", 'printf "%s\\n" "$@" > publish-args')
        self.db = self.root / "data/database/dof_270121.db.gz"
        self.stamp = self.root / "data/stamps/dof_270121"

    def source(self, content):
        with zipfile.ZipFile(self.root / "source.zip", "w") as archive:
            archive.writestr("DOF.DAT", content)

    def build(self, *flags, success=True, data=None):
        caller = self.root / "caller"
        caller.mkdir(exist_ok=True)
        env = {**os.environ, "PATH": f"{self.root}:{os.environ['PATH']}"}
        env.pop("FLIGHTINTEL_DATA", None)
        if data is not None:
            env["FLIGHTINTEL_DATA"] = data
        result = subprocess.run([self.root / "build_data.sh", "--serial", "--cycle", "270121", *flags],
                                cwd=caller, env=env, text=True, stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, timeout=20)
        self.assertEqual(0 if success else 1, result.returncode, result.stdout)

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
        self.build("--refresh", "dof", "--publish", success=False)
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
