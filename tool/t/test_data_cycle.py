"""Run with: python3 -m unittest discover tool/t"""

import gzip
import json
import sqlite3
import sys
import tempfile
import unittest
from contextlib import closing
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.dont_write_bytecode = True

import check_data
import publish_data
from check_data import Report
from data_cycle import Cycle, choose

CURRENT, NEXT = Cycle.parse("261224"), Cycle.parse("270121")
NOW = datetime(2027, 1, 5, tzinfo=timezone.utc)


class CycleTest(unittest.TestCase):
    def test_names_match_published_cycles(self):
        for data, dtpp, dcs in (("250807", "2508", "07AUG2025"), ("251225", "2513", "27NOV2025"),
                                ("260122", "2601", "22JAN2026"), ("261126", "2612", "29OCT2026"),
                                ("261224", "2613", "24DEC2026"), ("270121", "2701", "24DEC2026"),
                                ("270218", "2702", "18FEB2027")):
            cycle = Cycle.parse(data)
            self.assertEqual((data, dtpp, dcs), (cycle.data, cycle.dtpp, cycle.dcs))
        self.assertEqual("2027-01-21", NEXT.fadds)

    def test_a_year_can_have_fourteen_cycles(self):
        self.assertEqual("2014", Cycle(date(2020, 12, 31)).dtpp)

    def test_changes_at_0901z(self):
        self.assertEqual(CURRENT, Cycle.at(datetime(2027, 1, 21, 9, 0, 59, tzinfo=timezone.utc)))
        self.assertEqual(NEXT, Cycle.at(datetime(2027, 1, 21, 9, 1, tzinfo=timezone.utc)))
        self.assertEqual(NEXT, choose("next", NOW))
        self.assertEqual(CURRENT, choose("current", NOW))

    def test_rejects_other_dates(self):
        with self.assertRaisesRegex(ValueError, "2027-01-21 and 2027-02-18"):
            Cycle.parse("270122")


def database(*statements):
    db = sqlite3.connect(":memory:")
    for statement in statements:
        db.execute(statement)
    return db


class CheckTest(unittest.TestCase):
    def filled(self, rows, filled):
        db = database("CREATE TABLE t (a TEXT, b TEXT)")
        db.executemany("INSERT INTO t VALUES (?, ?)", [("x", "y" if n < filled else "") for n in range(rows)])
        return db

    def compare(self, new, old):
        report = Report()
        with closing(new), closing(old):
            check_data.compare("fadds", new, old, report)
        return report

    def test_normal_changes_pass(self):
        report = self.compare(self.filled(1010, 700), self.filled(1000, 700))
        self.assertEqual(([], []), (report.errors, report.changes))

    def test_reports_lost_rows_and_blank_columns(self):
        report = self.compare(self.filled(800, 0), self.filled(1000, 700))
        self.assertEqual(["fadds: t went from 1,000 to 800 rows",
                          "fadds: t.b has a value in 0% of rows, it was 70%"], report.changes)

    def test_missing_data_is_an_error(self):
        self.assertEqual(["fadds: table t is empty, it had 10 rows"],
                         self.compare(self.filled(0, 0), self.filled(10, 0)).errors)
        self.assertEqual(["fadds: column t.b is missing"],
                         self.compare(database("CREATE TABLE t (a TEXT)"), self.filled(0, 0)).errors)
        self.assertEqual(["fadds: table t is missing"],
                         self.compare(database(), self.filled(1, 0)).errors)

    def test_headings_use_magnetic_variation(self):
        db = database(
            "CREATE TABLE airports (SITE_NUMBER, MAGNETIC_VARIATION_DEGREES, MAGNETIC_VARIATION_DIRECTION)",
            "CREATE TABLE runways (SITE_NUMBER, BASE_END_ID, BASE_END_HEADING, RECIPROCAL_END_ID, RECIPROCAL_END_HEADING)",
            "INSERT INTO airports VALUES ('W', 12, 'W'), ('E', 15, 'E'), ('H', 0, 'E')",
            # Both ends agree, across north as well.
            "INSERT INTO runways VALUES ('W', '01L', 356, '19R', 176), ('E', '36', 15, '18', 195)",
            # Shifted fields, then a helipad and a missing heading.
            "INSERT INTO runways VALUES ('H', '09', 200, '27', 'Y'), ('H', 'H1', 10, '02', '')")
        with closing(db):
            self.assertEqual((4, 6), check_data.heading_matches(db))

    def test_edition_dates(self):
        report = Report()
        with closing(database("CREATE TABLE cycle (TPP_CYCLE, FROM_DATE, TO_DATE)",
                              "INSERT INTO cycle VALUES ('2613', '0901Z  12/24/26', '0901Z  01/21/27')")) as db:
            check_data.check_edition("dtpp", db, CURRENT.day, CURRENT.dtpp, report)
            self.assertEqual([], report.errors)
            check_data.check_edition("dtpp", db, NEXT.day, NEXT.dtpp, report)
            self.assertEqual(1, len(report.errors))

    def test_layout_changes(self):
        with tempfile.TemporaryDirectory() as temp:
            folder = Path(temp) / "Layout_Data"
            folder.mkdir()
            for name in check_data.LAYOUTS:
                (folder / f"{name}_rf.txt").write_bytes(b"INFORMATION EFFECTIVE DATE: 1\r\nL AN 0011 00050\r\n")
            known = Path(temp) / "known"
            known.write_text("".join(f"{d}  {n}\n" for n, d in check_data.layout_digests(temp).items()))
            (folder / "nav_rf.txt").write_text("INFORMATION EFFECTIVE DATE: 2\nL AN 0011 00050 \n")
            self.assertEqual([], check_data.changed_layouts(temp, known))
            (folder / "apt_rf.txt").write_text("L AN 0016 00050\n")
            self.assertEqual(["apt"], check_data.changed_layouts(temp, known))


class FakeStore:
    def __init__(self, objects):
        self.objects, self.log, self.corrupt = dict(objects), [], None
        self.generations, self.composite = {}, set()

    def list(self, prefix):
        return {name: publish_data.Object(len(content), None if name in self.composite else publish_data.md5(content),
                                          self.generations.get(name, 1))
                for name, content in self.objects.items() if name.startswith(prefix)}

    def read(self, name):
        return self.objects[name]

    download = read

    def check_generation(self, name, previous):
        current = self.generations.get(name, 1) if name in self.objects else 0
        if current != (previous.generation if previous else 0):
            raise publish_data.PublishError(f"{name} generation mismatch")

    def upload(self, file, name, previous):
        self.check_generation(name, previous)
        self.log.append(("+", name))
        self.generations[name] = self.generations.get(name, 1) + 1
        self.objects[name] = b"broken" if name == self.corrupt else Path(file).read_bytes()

    def delete(self, name, previous):
        self.check_generation(name, previous)
        self.log.append(("-", name))
        del self.objects[name]


def library(folder, cycle, *names):
    path = Path(folder) / f"library_{cycle.data}.db"
    with closing(sqlite3.connect(path)) as db:
        db.execute("CREATE TABLE library (CATEGORY_CODE, BOOK_NAME, DOWNLOAD_SIZE)")
        db.executemany("INSERT INTO library VALUES ('regs', ?, ?)", [(name, len(name.encode())) for name in names])
        db.commit()
    content = gzip.compress(path.read_bytes())
    path.unlink()
    return content


class PublishTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.data = Path(temp.name)
        (self.data / "database").mkdir()
        (self.data / "library/regs").mkdir(parents=True)
        for name in ("aim_new.pdf", "far.pdf"):
            (self.data / f"library/regs/{name}.gz").write_bytes(name.encode())
        for name in publish_data.TYPES:
            content = library(temp.name, NEXT, "aim_new.pdf", "far.pdf") if name == "library" else name.encode()
            (self.data / f"database/{name}_{NEXT.data}.db.gz").write_bytes(content)

        ended = CURRENT.plus(-1)
        objects = {"library/regs/aim_old.pdf.gz": b"aim_old.pdf", "library/regs/far.pdf.gz": b"far.pdf",
                   "library/regs/gone.pdf.gz": b"gone", "database/notes.txt": b"keep",
                   "database/fadds_prev.db.gz": b"keep"}
        entries = []
        for cycle in (ended, CURRENT):
            for name in publish_data.TYPES:
                content = library(temp.name, cycle, "aim_old.pdf", "far.pdf") if name == "library" else b"1"
                objects[f"database/{name}_{cycle.data}.db.gz"] = content
                entries.append(publish_data.entry(name, cycle, len(content)))
        objects[publish_data.MANIFEST] = publish_data.write_manifest(entries)
        self.store = FakeStore(objects)

    def plan(self, cycle=NEXT, now=NOW):
        return publish_data.Plan(self.store, self.data, cycle, now)

    def publish(self, now=NOW):
        plan = self.plan(now=now)
        publish_data.run(self.store, plan, say=lambda _: None)
        return plan

    def test_publishes_in_order_and_keeps_the_current_cycle(self):
        self.publish()
        names = [name for _, name in self.store.log]
        manifest = names.index(publish_data.MANIFEST)
        self.assertEqual({"+"}, {mark for mark, _ in self.store.log[:manifest + 1]})
        self.assertEqual(("+", publish_data.UNLISTED), self.store.log[manifest + 1])
        self.assertEqual({"-"}, {mark for mark, _ in self.store.log[manifest + 2:]})
        self.assertEqual(6, manifest)  # Five databases and the one new PDF

        entries = publish_data.read_manifest(self.store.objects[publish_data.MANIFEST])
        self.assertEqual({f"{name}_{cycle.data}.db" for name in publish_data.TYPES for cycle in (CURRENT, NEXT)},
                         {fields["filename"] for fields in entries})
        for fields in entries:
            self.assertEqual(int(fields["size"]), len(self.store.objects[f"database/{fields['filename']}.gz"]))

    def unlisted(self):
        return json.loads(self.store.objects[publish_data.UNLISTED])

    def test_keeps_unlisted_documents_for_six_months(self):
        gone, old = "library/regs/gone.pdf.gz", "library/regs/aim_old.pdf.gz"
        self.publish()
        # The current library still lists aim_old.pdf, so only the other one starts to age.
        self.assertEqual({gone: "2027-01-05"}, self.unlisted())

        # Give the next edition a later end so that it can be published again in summer.
        due = NOW + publish_data.KEEP_UNLISTED
        later = Cycle.at(due)
        for name in publish_data.TYPES:
            source = self.data / f"database/{name}_{NEXT.data}.db.gz"
            source.rename(self.data / f"database/{name}_{later.data}.db.gz")
        self.assertNotIn(gone, self.plan(later, due - timedelta(1)).deletes)
        plan = self.plan(later, due)
        self.assertIn(gone, plan.deletes)
        self.assertNotIn(old, plan.deletes)
        publish_data.run(self.store, plan, say=lambda _: None)
        self.assertNotIn(gone, self.store.objects)
        self.assertEqual({old: due.date().isoformat()}, self.unlisted())

    def test_listing_a_document_again_clears_its_date(self):
        name = "library/regs/far.pdf.gz"
        self.store.objects[publish_data.UNLISTED] = json.dumps({name: "2020-01-01"}).encode()
        self.assertNotIn(name, self.plan().deletes)
        self.publish()
        self.assertNotIn(name, self.unlisted())

    def test_deletes_only_ended_databases(self):
        self.publish()
        self.assertNotIn("database/fadds_261126.db.gz", self.store.objects)
        self.assertIn("database/notes.txt", self.store.objects)
        self.assertIn("database/fadds_prev.db.gz", self.store.objects)

    def test_publishing_again_changes_nothing(self):
        self.publish()
        plan = self.plan()
        self.assertEqual(([], []), (plan.uploads, plan.deletes))

    def test_refuses_to_replace_a_published_database(self):
        self.publish()
        before = self.store.objects.copy()
        (self.data / f"database/dof_{NEXT.data}.db.gz").write_bytes(b"fixed")
        with self.assertRaisesRegex(publish_data.PublishError, "Refusing to replace database/dof_"):
            self.publish()
        self.assertEqual(before, self.store.objects)

    def test_refuses_to_change_a_shared_pdf_even_at_the_same_size(self):
        name = "library/regs/far.pdf.gz"
        self.store.composite.add(name)
        self.assertNotIn(name, [upload[1] for upload in self.plan().uploads])
        (self.data / name).write_bytes(b"new.pdf")
        with self.assertRaisesRegex(publish_data.PublishError, "Refusing to replace library/regs/far"):
            self.publish()
        self.assertFalse(self.store.log)

    def test_requires_the_compressed_size_in_the_new_catalog(self):
        (self.data / "library/regs/aim_new.pdf.gz").write_bytes(b"short")
        with self.assertRaisesRegex(publish_data.PublishError, "aim_new.pdf.gz is 5 bytes"):
            self.plan()

    def test_checks_each_pdf_in_the_kept_catalog(self):
        name = "library/regs/aim_old.pdf.gz"
        self.store.objects[name] = b"short"
        with self.assertRaisesRegex(publish_data.PublishError, name):
            self.plan()
        del self.store.objects[name]
        with self.assertRaisesRegex(publish_data.PublishError, name):
            self.plan()

    def test_stale_plan_stops_before_any_write(self):
        plan = self.plan()
        self.store.generations[publish_data.MANIFEST] = 2
        with self.assertRaisesRegex(publish_data.PublishError, "fresh plan"):
            publish_data.run(self.store, plan, say=lambda _: None)
        self.assertFalse(self.store.log)

    def test_rechecks_unchanged_files_after_uploading(self):
        def remove_kept_pdf(message):
            if "Uploading" in message:
                self.store.objects.pop("library/regs/aim_old.pdf.gz", None)

        with self.assertRaisesRegex(publish_data.PublishError, "aim_old.pdf.gz failed verification"):
            publish_data.run(self.store, self.plan(), say=remove_kept_pdf)
        self.assertNotIn(("+", publish_data.MANIFEST), self.store.log)

    def test_conditional_manifest_write(self):
        def other_publisher(message):
            if "Publishing the manifest" in message:
                self.store.generations[publish_data.MANIFEST] = 2

        with self.assertRaisesRegex(publish_data.PublishError, "generation mismatch"):
            publish_data.run(self.store, self.plan(), say=other_publisher)
        self.assertNotIn(("+", publish_data.MANIFEST), self.store.log)
        self.assertNotIn("-", {mark for mark, _ in self.store.log})

    def test_a_bad_upload_leaves_the_manifest_alone(self):
        before = self.store.objects[publish_data.MANIFEST]
        self.store.corrupt = f"database/dof_{NEXT.data}.db.gz"
        with self.assertRaisesRegex(publish_data.PublishError, "manifest was not changed"):
            self.publish()
        self.assertEqual(before, self.store.objects[publish_data.MANIFEST])
        self.assertNotIn("-", {mark for mark, _ in self.store.log})
        # Only the failed object needs another upload. The live manifest never referenced it.
        self.store.corrupt = None
        self.assertEqual([f"database/dof_{NEXT.data}.db.gz"], [u[1] for u in self.publish().uploads])

    def test_refuses_an_ended_cycle(self):
        with self.assertRaisesRegex(publish_data.PublishError, "already ended"):
            self.plan(CURRENT.plus(-1))


if __name__ == "__main__":
    unittest.main()
