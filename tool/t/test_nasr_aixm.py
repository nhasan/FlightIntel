"""Exercise the two AIXM supplements inside offline NASR subscriptions."""

import io
import sqlite3
import sys
import tempfile
import unittest
import zipfile
from contextlib import redirect_stderr
from pathlib import Path

TOOL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOL))

import nasr_aixm
from check_data import Report, check_supplements
from load_nasr import Loader, Source
from test_load_nasr import FakeSource


def packed(name, content):
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr(name, content)
    return buffer.getvalue()


def subscriber(product, *members, effective="2027-01-21"):
    body = "".join(f"<Member>{feature}</Member>" for feature in members)
    return f"""<SubscriberFile xmlns="http://www.faa.gov/aixm5.1"
        xmlns:a="http://www.aixm.aero/schema/5.1" xmlns:gml="http://www.opengis.net/gml/3.2"
        xmlns:xlink="http://www.w3.org/1999/xlink" xmlns:apt="http://www.faa.gov/aixm5.1/apt"
        xmlns:nav="http://www.faa.gov/aixm5.1/nav" validFrom="{effective}T00:00:00.000-05:00"
        SubscriberFileType="{product}" AIXMVersion="AIXM5.1">{body}</SubscriberFile>"""


def aid(code, kind, name, designation, status="OPERATIONAL IFR"):
    return f"""<a:Navaid><a:timeSlice><a:NavaidTimeSlice>
        <a:type>{kind}</a:type><a:designator>{code}</a:designator><a:name>{name}</a:name>
        <a:extension><nav:NavaidExtension><nav:navaidClass>{designation}</nav:navaidClass>
        <nav:navaidStatus>{status}</nav:navaidStatus></nav:NavaidExtension></a:extension>
        </a:NavaidTimeSlice></a:timeSlice></a:Navaid>"""


def airport(number, ref):
    return f"""<a:AirportHeliport gml:id="{ref}"><a:timeSlice><a:AirportHeliportTimeSlice>
        <a:extension><apt:AirportHeliportExtension><apt:airportSiteNumber>{number}</apt:airportSiteNumber>
        </apt:AirportHeliportExtension></a:extension></a:AirportHeliportTimeSlice></a:timeSlice></a:AirportHeliport>"""


def unit(ref, code, name, role="BOUNDARY"):
    return f"""<a:Unit><a:timeSlice><a:UnitTimeSlice>
        <a:name>{name}</a:name><a:type>ARTCC</a:type><a:designator>{code}</a:designator>
        <a:airportLocation xlink:href="#/faa:SubscriberFile/faa:Member/aixm:AirportHeliport%5B@gml:id ='{ref}'%5D"/>
        <a:annotation><a:Note><a:translatedNote><a:LinguisticNote>
        <a:note>UNIT IS FOR {role} ARTCC</a:note>
        </a:LinguisticNote></a:translatedNote></a:Note></a:annotation>
        </a:UnitTimeSlice></a:timeSlice></a:Unit>"""


class SupplementTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.path = Path(folder.name) / "subscription.zip"
        self.db = sqlite3.connect(":memory:")
        self.addCleanup(self.db.close)
        self.db.executescript((TOOL / "nasr_schema.sql").read_text())

    def source(self, apt=None, nav=None, date="2027/01/21"):
        with zipfile.ZipFile(self.path, "w") as outer:
            outer.writestr("CSV_Data/21_Jan_2027_CSV.zip", packed("NAV_BASE.csv", f"EFF_DATE\n{date}\n"))
            for product, content in (("NAV", nav), ("APT", apt)):
                if content:
                    outer.writestr(f"{nasr_aixm.FOLDER}/{product}_AIXM.zip", packed(f"{product}_AIXM.xml", content))
        return Source(self.path)

    def load(self, source, **files):
        # Keep the real XML reader, with focused CSV fixtures for the tables under test.
        source.rows = FakeSource(**files).rows
        Loader(source, self.db).load()
        report = Report()
        check_supplements(self.db, report)
        return report.changes

    def test_boundary_uses_airport_reference_and_responsible_uses_csv(self):
        source = self.source(apt=subscriber("APT",
            unit("AH_2", "ZTL", "ATLANTA"), unit("AH_1", "ZDC", "WASHINGTON"),
            airport("00199.1*A", "AH_2"), unit("AH_2", "ZFW", "FORT WORTH", "RESPONSIBLE"),
            airport("1.*H", "AH_1")), nav=subscriber("NAV"))
        self.assertEqual([], self.load(source, APT_BASE=[
            dict(SITE_NO="00199.1", SITE_TYPE_CODE="A", ARPT_ID="09A", EFF_DATE="2027/01/21",
                 RESP_ARTCC_ID="ZME", ARTCC_NAME="MEMPHIS")]))
        self.assertEqual([("09A", "ZTL", "Atlanta", "ZME", "Memphis")], self.db.execute(
            "SELECT FAA_CODE, BOUNDARY_ARTCC_ID, BOUNDARY_ARTCC_NAME, RESPONSIBLE_ARTCC_ID, "
            "RESPONSIBLE_ARTCC_NAME FROM airports").fetchall())

    def test_class_requires_id_type_and_raw_name_and_preserves_csv(self):
        source = self.source(apt=subscriber("APT"), nav=subscriber("NAV",
            aid("TED", "VOR_DME", "ANCHORAGE", "H-VORW/DME"), aid("TED", "VOR_DME", "OTHER", "L-VOR/DME"),
            aid("TED", "VORTAC", "ANCHORAGE", "H-VORTAC"), aid("NEW", "NDB_DME", "SITE", "HW/DME"),
            aid("AST", "OTHER:FAN_MARKER", "FORT STEVENS", "LFM"), aid("OFF", "TACAN", "EXTRA", "T-TACAN")))
        self.assertEqual([], self.load(source, NAV_BASE=[
            dict(NAV_ID="TED", NAV_TYPE="VOR/DME", NAME="ANCHORAGE", ALT_CODE="VH", DME_SSV="DH"),
            dict(NAV_ID="NEW", NAV_TYPE="NDB/DME", NAME="SITE", NDB_CLASS_CODE="MHW/DME"),
            dict(NAV_ID="AST", NAV_TYPE="FAN MARKER", NAME="FORT STEVENS")]))
        self.assertEqual([("TED", "H-VORW/DME", "VH", "DH"), ("NEW", "MHW/DME", "", ""), ("AST", "LFM", "", "")],
                         self.db.execute("SELECT NAVAID_ID, NAVAID_CLASS, PROTECTED_FREQUENCY_ALTITUDE, "
                                         "DME_SERVICE_VOLUME FROM nav1 ORDER BY _id").fetchall())

    def test_unresolved_matches_stay_blank_and_are_reported(self):
        source = self.source(apt=subscriber("APT", airport("1.*A", "AH_1"), unit("AH_1", "ZTL", "ATLANTA"),
                                           unit("AH_1", "ZME", "MEMPHIS")), nav=subscriber("NAV",
            aid("A", "VOR", "ONE", "L-VOR"), aid("A", "VOR", "ONE", "T-VOR"),
            aid("B", "VOR", "TWO", "H-VOR", " DECOMMISSIONED "), aid("C", "VOR", "THREE", "L-VOR")))
        changes = self.load(source, APT_BASE=[dict(SITE_NO="1.", SITE_TYPE_CODE="A", ARPT_ID="09A",
                                                   RESP_ARTCC_ID="ZME", ARTCC_NAME="MEMPHIS")],
                            NAV_BASE=[dict(NAV_ID=code, NAV_TYPE="VOR", NAME=name, CITY=city)
                                      for code, name, city in (("A", "ONE", ""), ("B", "TWO", ""),
                                                               ("C", "THREE", "WEST"), ("C", "THREE", "EAST"))])
        self.assertEqual(("", "", "ZME"), self.db.execute(
            "SELECT BOUNDARY_ARTCC_ID, BOUNDARY_ARTCC_NAME, RESPONSIBLE_ARTCC_ID FROM airports").fetchone())
        self.assertEqual([("",)] * 4, self.db.execute("SELECT NAVAID_CLASS FROM nav1").fetchall())
        self.assertIn("09A", changes[0])
        self.assertIn("A VOR One, B VOR Two, C VOR Three East, C VOR Three West", changes[1])

    def test_incomplete_responsible_centers_are_flagged_even_with_valid_boundaries(self):
        source = self.source(apt=subscriber("APT",
            airport("1.*A", "AH_1"), unit("AH_1", "ZTL", "ATLANTA"),
            airport("2.*A", "AH_2"), unit("AH_2", "ZTL", "ATLANTA")), nav=subscriber("NAV"))
        changes = self.load(source, APT_BASE=[
            dict(SITE_NO="1.", SITE_TYPE_CODE="A", ARPT_ID="AAA", ARTCC_NAME="MEMPHIS"),
            dict(SITE_NO="2.", SITE_TYPE_CODE="A", ARPT_ID="BBB", RESP_ARTCC_ID="ZME")])
        self.assertEqual(["fadds: missing responsible ARTCC (2): AAA, BBB"], changes)

    def test_other_documents_cannot_supply_local_airport_references(self):
        external = unit("AH_1", "ZDC", "WASHINGTON").replace('href="#', 'href="other.xml#')
        source = self.source(apt=subscriber("APT", airport("1.*A", "AH_1"), external))
        self.assertIsNone(nasr_aixm.boundary_centers(source.aixm("APT")).get("1.*A"))

    def test_reissue_cannot_use_a_stale_extraction(self):
        self.source(nav=subscriber("NAV", aid("TED", "VOR_DME", "ANCHORAGE", "H-VORW/DME")))
        with zipfile.ZipFile(self.path) as archive:
            archive.extractall(self.path.parent)
        self.assertTrue(list(Source(self.path.parent).aixm("NAV")))
        source = self.source()
        with redirect_stderr(io.StringIO()) as messages:
            self.assertEqual([], list(source.aixm("NAV")))
        self.assertIn("NAV_AIXM.zip", messages.getvalue())

    def test_reject_mismatched_dates_and_products(self):
        for xml in (subscriber("NAV", effective="2026-12-24"), subscriber("APT")):
            with self.subTest(xml=xml), self.assertRaisesRegex(ValueError, "NAV_AIXM"):
                list(self.source(nav=xml).aixm("NAV"))
        with self.assertRaisesRegex(ValueError, "NAV_BASE.csv"):
            list(self.source(date="2026/12/24").rows("NAV_BASE"))
