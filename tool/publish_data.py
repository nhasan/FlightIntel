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

"""Checks a cycle and publishes it to Google Storage.

Everything the manifest points to is uploaded and verified before the manifest
changes, and old files are deleted only after that, so the app never sees a
manifest entry without its file.
"""

import argparse
import base64
import hashlib
import json
import os
import re
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from contextlib import closing
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

from check_data import NAMES, previous, unpack, validate
from data_cycle import Cycle

HERE = Path(__file__).resolve().parent
BUCKET = "flightintel"
MANIFEST = "database/manifest.xml"
# When each library PDF was first found missing from every published edition, as {name: date}.
UNLISTED = "database/unlisted.json"
# People with an expired library database can still download its PDFs for about six months.
KEEP_UNLISTED = timedelta(days=183)
# The service account that can only change this bucket. Without its key, gcloud's own login is used.
KEY = Path.home() / ".config/flightintel/data-key.json"
# Type and description of each database, as the app reads them from the manifest.
TYPES = {
    "fadds": ("FADDS", "National Airspace System (FAA)"),
    "dcs": ("DAFD", "AeroNav d-CS (FAA)"),
    "dtpp": ("DTPP", "AeroNav d-TPP (FAA)"),
    "dof": ("DOF", "Obstacle Data (DOF)"),
    "library": ("LIBRARY", "Documents Library"),
}


class PublishError(Exception):
    pass


def md5(content):
    return base64.b64encode(hashlib.md5(content).digest()).decode()


@dataclass(frozen=True)
class Object:
    size: int
    digest: str | None
    generation: int

    def signature(self, store, name):
        # Older composite uploads have no MD5 in the listing.
        return self.size, self.digest or md5(store.read(name))


class Store:
    """The bucket. Published objects are public, listing and writing need KEY or a gcloud login."""

    api = f"https://storage.googleapis.com/storage/v1/b/{BUCKET}/o"

    def __init__(self):
        self.token = None

    def _gcloud(self, *args):
        # Objects assembled from parallel uploads have no MD5 to compare.
        env = {**os.environ, "CLOUDSDK_STORAGE_PARALLEL_COMPOSITE_UPLOAD_ENABLED": "False"}
        if KEY.exists():
            env["CLOUDSDK_AUTH_CREDENTIAL_FILE_OVERRIDE"] = str(KEY)
        result = subprocess.run(["gcloud", *args], capture_output=True, text=True, stdin=subprocess.DEVNULL, env=env)
        if result.returncode:
            raise PublishError(f"gcloud {' '.join(args[:2])} failed: {result.stderr.strip()[:500]}")
        return result.stdout.strip()

    def _get(self, url, headers=None):
        for attempt in range(3):
            try:
                request = urllib.request.Request(url, headers=headers or {})
                with urllib.request.urlopen(request, timeout=120) as response:
                    return response.read()
            except urllib.error.HTTPError as error:
                if error.code < 500 or attempt == 2:
                    raise
            except urllib.error.URLError:
                if attempt == 2:
                    raise
            time.sleep(2 ** attempt)

    def read(self, name):
        """Reads the object itself, never a cached copy."""
        return self._get(f"{self.api}/{urllib.parse.quote(name, safe='')}?alt=media")

    def download(self, name):
        """Reads the object the way the app does, possibly from Google's cache."""
        return self._get(f"https://commondatastorage.googleapis.com/{BUCKET}/{urllib.parse.quote(name)}")

    def list(self, prefix):
        """Include the generation to make writes conditional on what was reviewed."""
        self.token = self.token or self._gcloud("auth", "print-access-token")
        found, page = {}, ""
        while page is not None:
            query = {"prefix": prefix, "fields": "nextPageToken,items(name,size,md5Hash,generation)", "pageToken": page}
            body = json.loads(self._get(f"{self.api}?{urllib.parse.urlencode(query)}",
                                        {"Authorization": f"Bearer {self.token}"}))
            for item in body.get("items", []):
                found[item["name"]] = Object(int(item["size"]), item.get("md5Hash"), int(item["generation"]))
            page = body.get("nextPageToken")
        return found

    def upload(self, file, name, previous):
        fresh = ["--cache-control=no-cache"] if name.startswith("database/") else []
        self._gcloud("storage", "cp", str(file), f"gs://{BUCKET}/{name}", "--predefined-acl=publicRead",
                     f"--if-generation-match={previous.generation if previous else 0}", *fresh)

    def delete(self, name, previous):
        self._gcloud("storage", "rm", f"gs://{BUCKET}/{name}", f"--if-generation-match={previous.generation}")


# --- Manifest --------------------------------------------------------------

def entry(name, cycle, size):
    kind, description = TYPES[name]
    return {"type": kind, "desc": description, "version": f"{cycle.day:%Y%m%d}",
            "filename": f"{name}_{cycle.data}.db", "size": str(size),
            "start": f"{cycle.start:%Y-%m-%dT%H:%M:%SZ}", "end": f"{cycle.end:%Y-%m-%dT%H:%M:%SZ}"}


def read_manifest(content):
    return [{field.tag: (field.text or "").strip() for field in item} for item in ET.fromstring(content)]


def write_manifest(entries):
    root = ET.Element("manifest")
    for fields in entries:
        item = ET.SubElement(root, "datafile")
        for tag, text in fields.items():
            ET.SubElement(item, tag).text = text
    ET.indent(root)
    return b"<?xml version='1.0' standalone='yes'?>\n" + ET.tostring(root) + b"\n"


# --- Plan ------------------------------------------------------------------

def books(database):
    """The storage names and compressed sizes in a library edition."""
    with tempfile.TemporaryDirectory(prefix="flightintel-") as temp:
        with closing(sqlite3.connect(unpack(database, temp))) as db:
            return [(f"library/{category}/{book}.gz", size) for category, book, size in
                    db.execute("SELECT CATEGORY_CODE, BOOK_NAME, DOWNLOAD_SIZE FROM library")]


def inventory(store):
    return {**store.list("database/"), **store.list("library/")}


class Plan:
    """What has to change in the bucket to publish a cycle."""

    def __init__(self, store, data, cycle, now):
        data = Path(data)
        if cycle.end <= now:
            raise PublishError(f"Cycle {cycle.data} has already ended.")
        self.store = store
        self.remote = remote = inventory(store)

        self.uploads, self.kept, self.expected = [], [], {}
        entries = []

        # Protect every live reference, including the cycle being published again.
        ours = {f"{name}_{cycle.data}.db" for name in NAMES}
        for fields in read_manifest(store.read(MANIFEST)) if MANIFEST in remote else []:
            file = fields["filename"]
            ends = datetime.fromisoformat(fields["end"])
            if ends <= now:
                continue
            name = f"database/{file}.gz"
            self._keep(name, int(fields["size"]))
            if file not in ours:
                entries.append(fields)
                self.kept.append(file)
            if fields["type"] == TYPES["library"][0]:
                with tempfile.TemporaryDirectory(prefix="flightintel-") as temp:
                    copy = Path(temp) / "library.db.gz"
                    copy.write_bytes(store.read(name))
                    for book, size in books(copy):
                        self._keep(book, size)

        listed = books(data / "database" / f"library_{cycle.data}.db.gz")
        for name, size in sorted(listed):
            self._add(data / name, name, size)
        for name in TYPES:
            file = data / "database" / f"{name}_{cycle.data}.db.gz"
            stored = f"database/{file.name}"
            self._add(file, stored, file.stat().st_size)
            entries.append(entry(name, cycle, self.expected[stored][0]))

        order = [kind for kind, _ in TYPES.values()]
        entries.sort(key=lambda fields: (order.index(fields["type"]), fields["start"]))
        self.manifest = write_manifest(entries)

        # Only delete what the manifest no longer leads to. Leave files of any other kind alone.
        live = {f"database/{fields['filename']}.gz" for fields in entries}
        old = {name for name in remote if self._ended(name, now)} - live
        self.recorded = json.loads(store.read(UNLISTED)) if UNLISTED in remote else {}
        unlisted = {name: self.recorded.get(name, now.date().isoformat()) for name in sorted(remote)
                    if name.startswith("library/") and name.endswith(".pdf.gz") and name not in self.expected}
        due = {name for name, day in unlisted.items() if now.date() >= date.fromisoformat(day) + KEEP_UNLISTED}
        self.unlisted = {name: day for name, day in unlisted.items() if name not in due}
        self.deletes = sorted(old | due)

    def _keep(self, name, size):
        found = self.remote.get(name)
        if not found or not size or found.size != size:
            raise PublishError(f"A published edition needs {name} ({size} bytes), which is missing or the wrong size.")
        self.expected[name] = found.signature(self.store, name)

    def _add(self, file, name, size):
        content = file.read_bytes()
        if not size or len(content) != size:
            raise PublishError(f"{name} is {len(content)} bytes, expected {size}.")
        digest = md5(content)
        if name in self.expected:
            if self.expected[name] != (size, digest):
                raise PublishError(f"Refusing to replace {name} used by a published edition. Use a new name or cycle.")
            return
        self.expected[name] = (size, digest)
        found = self.remote.get(name)
        if not found or found.signature(self.store, name) != (size, digest):
            self.uploads.append((file, name, size, digest))

    @staticmethod
    def _ended(name, now):
        match = re.fullmatch(rf"database/(?:{'|'.join(TYPES)})_(\d{{6}})\.db\.gz", name)
        try:
            return bool(match) and Cycle.parse(match[1]).end <= now
        except ValueError:
            return False

    def show(self):
        print(f"\n  Upload {len(self.uploads)} files, {sum(u[2] for u in self.uploads) / 1e6:,.1f} MB")
        for _, name, size, _ in self.uploads:
            print(f"    + {name}  {size:,}")
        print(f"  Then publish the manifest, keeping {', '.join(self.kept) or 'no other editions'}")
        print(f"  Then delete {len(self.deletes)} old files")
        for name in self.deletes:
            print(f"    - {name}")
        if self.unlisted:
            first = date.fromisoformat(min(self.unlisted.values())) + KEEP_UNLISTED
            print(f"  Keep {len(self.unlisted)} PDFs that are no longer listed, the first until {first}")


def put(store, name, content, previous):
    with tempfile.TemporaryDirectory(prefix="flightintel-") as temp:
        file = Path(temp) / Path(name).name
        file.write_bytes(content)
        store.upload(file, name, previous)


def run(store, plan, say=print):
    if inventory(store) != plan.remote:
        raise PublishError("The bucket changed since this plan was prepared. Review a fresh plan.")
    for file, name, _, _ in plan.uploads:
        say(f"  Uploading {name}")
        store.upload(file, name, plan.remote.get(name))
    found = inventory(store)
    for name, expected in plan.expected.items():
        item = found.get(name)
        if not item or item.signature(store, name) != expected:
            raise PublishError(f"{name} failed verification. The manifest was not changed.")
    for name in (MANIFEST, UNLISTED):
        if found.get(name) != plan.remote.get(name):
            raise PublishError(f"{name} changed during upload. Review a fresh plan.")

    say("  Publishing the manifest")
    put(store, MANIFEST, plan.manifest, plan.remote.get(MANIFEST))
    if store.read(MANIFEST) != plan.manifest:
        raise PublishError("The published manifest isn't the one uploaded. No old files were deleted.")

    say("  Checking the published databases")
    late = []
    if store.download(MANIFEST) != plan.manifest:
        late.append("manifest.xml")
    for _, name, _, digest in plan.uploads:
        if name.startswith("database/") and md5(store.download(name)) != digest:
            late.append(name)
    # Downloading can take a while. Don't apply old retention decisions to another publication.
    if store.read(MANIFEST) != plan.manifest:
        raise PublishError("The manifest changed during verification. No old files were deleted.")
    # Save the dates first. If a deletion fails, its file starts over and is kept longer.
    if plan.unlisted != plan.recorded:
        put(store, UNLISTED, json.dumps(plan.unlisted, indent=1).encode(), plan.remote.get(UNLISTED))
    for name in plan.deletes:
        say(f"  Deleting {name}")
        store.delete(name, plan.remote[name])
    if late:
        say(f"  ! Google still serves an older cached copy of {', '.join(late)}. This can take an hour.")


def stage(data, cycle, folder):
    """Keep the validated databases stable throughout confirmation and upload."""
    source = data.resolve() / "database"
    target = folder / "database"
    target.mkdir()
    for name in NAMES:
        filename = f"{name}_{cycle.data}.db.gz"
        shutil.copyfile(source / filename, target / filename)
        old = previous(source, name, cycle)
        if old:
            (target / old.name).symlink_to(old)
    # The catalog pins PDF sizes. The plan also verifies their digests before
    # publishing, so there is no need to duplicate the whole document library.
    (folder / "library").symlink_to(data.resolve() / "library")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("cycle", help="YYMMDD")
    parser.add_argument("--data", default=HERE / "data", type=Path)
    parser.add_argument("--dry-run", action="store_true", help="only show what would change")
    parser.add_argument("--yes", action="store_true", help="don't ask before publishing")
    parser.add_argument("--accept-changes", action="store_true", help="the listed differences have been reviewed")
    args = parser.parse_args()
    try:
        cycle = Cycle.parse(args.cycle)
        with tempfile.TemporaryDirectory(prefix="flightintel-publish-") as temp:
            data = Path(temp)
            stage(args.data, cycle, data)
            validate(data, cycle, args.accept_changes)
            store = Store()
            plan = Plan(store, data, cycle, datetime.now(timezone.utc))
            plan.show()
            if args.dry_run:
                return
            if not args.yes:
                if not sys.stdin.isatty():
                    raise PublishError("Nothing was published. Use --yes to publish without a prompt.")
                if input(f"\nPublish cycle {cycle.data} to users? [y/N] ").strip().lower() not in ("y", "yes"):
                    raise PublishError("Nothing was published.")
            run(store, plan)
    except (PublishError, OSError, ValueError, KeyError, sqlite3.Error) as error:
        sys.exit(str(error))
    print(f"  ✔ Cycle {args.cycle} is live")


if __name__ == "__main__":
    main()
