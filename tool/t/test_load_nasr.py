"""Tests for load_nasr.py. Run with: python3 -m unittest discover tool/t"""

import sqlite3
import sys
import tempfile
import unittest
from contextlib import closing
from pathlib import Path

TOOL = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(TOOL))

import load_nasr
from load_nasr import Loader, Source, course_width, date, fuels, navaid_class, remark_code, remark_text, title


class Row(dict):
    """A CSV row whose other columns are blank."""

    def __missing__(self, key):
        return ""


class FakeSource:
    def __init__(self, **files):
        self.files = files

    def rows(self, name):
        return (Row(row) for row in self.files.get(name, ()))


class ValuesTest(unittest.TestCase):
    def test_titles_match_the_text_loader(self):
        for text, expected in {
            "STATE OF MAINE DOT": "State of Maine DOT",
            "1601 3RD STREET NE": "1601 3Rd Street NE",
            "HLT GILCHRIST, LLC": "Hlt Gilchrist, LLC",
            "FORT WORTH ARTCC": "Fort Worth ARTCC",
            "O'HARE INTL": "O'hare Intl",
            "P.O. BOX 12": "P.O. Box 12",
            "THE PORT OF THE": "The Port of The",
            "RANDOLPH (THE FIELD)": "Randolph (The Field)",
            "": "",
        }.items():
            self.assertEqual(title(text), expected)

    def test_addresses_keep_the_state_code(self):
        contact = Loader.contact("OWNER", Row(TITLE_CITY="ANDERSON", STATE="IN", ZIP_CODE="46016", ZIP_PLUS_FOUR="1234"))
        self.assertEqual(contact["OWNER_CITY_STATE_ZIP"], "Anderson, IN 46016-1234")
        contact = Loader.contact("OWNER", Row(TITLE_CITY="KOROR REP OF PALAU", ZIP_CODE="96940"))
        self.assertEqual(contact["OWNER_CITY_STATE_ZIP"], "Koror Rep of Palau 96940")

    def test_dates(self):
        self.assertEqual([date(text) for text in ("2027/01/21", "1943/03", "")], ["01/21/2027", "03/1943", ""])

    def test_airport_elevations_are_whole_feet(self):
        self.assertEqual([load_nasr.whole(text) for text in ("212.6", "62.3", "-114.5", "0", "")],
                         ["213", "62", "-114", "0", ""])

    def test_fuels_take_five_characters_each(self):
        self.assertEqual(fuels("100LL,A,A+"), "100LLA    A+")
        self.assertEqual(fuels("A,G100UL,UL94"), "A    G100 UL94")
        with self.assertRaises(ValueError):
            fuels("A,LONGFUEL")

    def test_remark_codes_the_app_matches(self):
        for text, expected in {
            "A17-M1": "A17", "A75-H": "A75", "A5-S": "A5", "A42-05_MARK": "A42-05", "A33-H-A_COND": "A33-H-A",
            "E60-06_BAK-12B": "E60-06", "A70-100LL": "A70-100LL", "A12A": "A12A", "A110-RWY_09": "A110-RWY_09",
            "A110-3": "A110-3", "A58-10": "A58-10",
        }.items():
            self.assertEqual(remark_code(text), expected)

    def test_additional_remarks_keep_their_subject(self):
        def text(code, column):
            return remark_text(Row(LEGACY_ELEMENT_NUMBER=code, REF_COL_NAME=column, REMARK="TEXT"))
        self.assertEqual(text("A110-RWY_02", "LAHSO_ALD"), "(LAHSO ALD, RWY 02) TEXT")
        self.assertEqual(text("A110-3", "GENERAL_REMARK"), "TEXT")
        self.assertEqual(text("A42-05_MARK", "RWY_MARKING_COND"), "TEXT")

    def test_navaid_classes(self):
        def kind(name, **columns):
            return navaid_class(Row(NAV_TYPE=name, **columns))
        self.assertEqual(kind("VORTAC", ALT_CODE="VH", DME_SSV="H", SIMUL_VOICE_FLAG="N"), "H-VORTACW")
        self.assertEqual(kind("VOR/DME", ALT_CODE="VL", DME_SSV="DH", SIMUL_VOICE_FLAG="Y"), "L-VOR/DME")
        self.assertEqual(kind("DME", DME_SSV="DL"), "L-DME")
        self.assertEqual(kind("NDB", NDB_CLASS_CODE="MHW"), "MHW")
        self.assertEqual(kind("VOT"), "VOT")

    def test_course_width(self):
        antenna, threshold = (40.0, -75.0), (40.03, -75.0)
        self.assertEqual(course_width("ILS/DME", antenna, threshold), "3.66")
        self.assertEqual(course_width("LDA", antenna, threshold), "")
        self.assertEqual(course_width("ILS", None, threshold), "")

    def test_unknown_codes_stop_the_load(self):
        with self.assertRaises(ValueError):
            load_nasr.code(load_nasr.SYSTEMS, "ZZ", "landing system")


class LoaderTest(unittest.TestCase):
    AIRPORT = dict(SITE_NO="1.", SITE_TYPE_CODE="A", ARPT_ID="AAA", EFF_DATE="2027/01/21", TWR_TYPE_CODE="ATCT",
                   FACILITY_USE_CODE="PU", OWNERSHIP_TYPE_CODE="PU", LAT_DECIMAL="40", LONG_DECIMAL="-75")

    def load(self, **files):
        db = sqlite3.connect(":memory:")
        self.addCleanup(db.close)
        db.executescript((TOOL / "nasr_schema.sql").read_text())
        Loader(FakeSource(**files), db).load()
        return lambda sql: db.execute(sql).fetchall()

    def test_skips_private_airports_and_their_rows(self):
        private = self.AIRPORT | dict(SITE_NO="2.", ARPT_ID="BBB", FACILITY_USE_CODE="PR", OWNERSHIP_TYPE_CODE="PR")
        military = private | dict(SITE_NO="3.", ARPT_ID="CCC", OWNERSHIP_TYPE_CODE="MA")
        remarks = [dict(SITE_NO=number, SITE_TYPE_CODE="A", LEGACY_ELEMENT_NUMBER="A110-1", REMARK=number)
                   for number in ("1.", "2.", "3.")]
        query = self.load(APT_BASE=[self.AIRPORT, private, military], APT_RMK=remarks)
        self.assertEqual(query("SELECT FAA_CODE, ICAO_CODE, TOWER_ON_SITE FROM airports"),
                         [("AAA", None, "Y"), ("CCC", None, "Y")])
        self.assertEqual(query("SELECT REMARK_TEXT FROM remarks"), [("1.",), ("3.",)])

    def test_lighted_segmented_circles_are_present(self):
        for flag, expected in (("Y-L", "Y"), ("Y", "Y"), ("N", "N"), ("", "")):
            with self.subTest(flag=flag):
                query = self.load(APT_BASE=[self.AIRPORT | dict(SEG_CIRCLE_MKR_FLAG=flag)])
                self.assertEqual([(expected,)], query("SELECT SEGMENTED_CIRCLE FROM airports"))

    def test_responsible_center_supplies_both_contact_fields(self):
        airport = self.AIRPORT | dict(RESP_ARTCC_ID="ZFW", ARTCC_NAME="FORT WORTH")
        query = self.load(APT_BASE=[airport])
        self.assertEqual([("ZFW", "Fort Worth")],
                         query("SELECT BOUNDARY_ARTCC_ID, BOUNDARY_ARTCC_NAME FROM airports"))

    def test_runway_ends_follow_the_runway(self):
        key = dict(SITE_NO="1.", SITE_TYPE_CODE="A", RWY_ID="06/24")
        ends = [key | dict(RWY_END_ID="24", CNTRLN_OFFSET="790", CNTRLN_DIR_CODE="R", RWY_MARKING_COND="GOOD"),
                key | dict(RWY_END_ID="06", TRUE_ALIGNMENT="050")]
        query = self.load(APT_BASE=[self.AIRPORT], APT_RWY_END=ends,
                          APT_RWY=[key | dict(SURFACE_TYPE_CODE="ASPH", COND="EXCELLENT")])
        self.assertEqual(query("""SELECT SURFACE_TYPE, BASE_END_ID, BASE_END_HEADING, RECIPROCAL_END_ID,
            RECIPROCAL_END_CONTROLLING_OBJECT_OFFSET, RECIPROCAL_END_MARKING_CONDITION FROM runways"""),
            [("ASPH-E", "06", 50, "24", "790R", "G")])

    def test_frequencies_go_to_their_tables(self):
        own = dict(FACILITY="AAA", SERVICED_FACILITY="AAA", FACILITY_TYPE="ATCT", SERVICED_SITE_TYPE="AIRPORT")
        query = self.load(
            APT_BASE=[self.AIRPORT, self.AIRPORT | dict(SITE_NO="2.", ARPT_ID="BBB")],
            ATC_BASE=[dict(FACILITY_ID="AAA", FACILITY_TYPE="ATCT", SITE_NO="1.", SITE_TYPE_CODE="A")],
            FRQ=[own | dict(FREQ="120.7", FREQ_USE="CTAF", REMARK="LIGHTS"),
                 own | dict(FREQ="120.7", FREQ_USE="LCL/P", REMARK="TOWER NOTE"),
                 own | dict(FREQ="118.35", FREQ_USE="APCH/P", SECTORIZATION="SW", SERVICED_FACILITY="BBB"),
                 own | dict(FREQ="126.775", FREQ_USE="AAA ASOS", FACILITY_TYPE="ASOS_AWOS")])
        self.assertEqual(query("SELECT CTAF_FREQ FROM airports"), [("120.700",), ("",)])
        self.assertEqual(query("SELECT MASTER_AIRPORT_FREQ, MASTER_AIRPORT_FREQ_USE FROM tower3"), [("120.7", "LCL/P")])
        self.assertEqual(query("SELECT SATELLITE_AIRPORT_FREQ, SATELLITE_AIRPORT_SITE_NUMBER, MASTER_AIRPORT_SITE_NUMBER "
                               "FROM tower7"), [("118.35 ;SW", "2.*A", "1.*A")])
        self.assertEqual(query("SELECT REMARK_TEXT FROM tower6"), [("TOWER NOTE",)])

    def test_navaid_remarks_with_a_shared_identifier(self):
        first, second = (dict(NAV_ID="AA", NAV_TYPE="NDB", CITY=city) for city in ("FIRST", "SECOND"))
        query = self.load(NAV_BASE=[first, second], NAV_RMK=[second | dict(REMARK="SECOND ONLY")])
        self.assertEqual(query("SELECT ASSOC_CITY, REMARK_TEXT FROM nav1 a LEFT JOIN nav2 b ON b.NAV1_ROW_ID = a._id"),
                         [("First", None), ("Second", "SECOND ONLY")])

    def test_outlet_frequencies_take_nine_characters_each(self):
        outlet = dict(FACILITY="DLG", FACILITY_TYPE="RCO")
        query = self.load(COM=[dict(COMM_LOC_ID="DLG", COMM_TYPE="RCO")],
                          FRQ=[outlet | dict(FREQ=freq) for freq in ("122.1R", "121.5", "122.1R", "123.65")])
        self.assertEqual(query("SELECT COMM_OUTLET_FREQS FROM com"), [("121.5    122.1R   123.65",)])

    def test_center_remarks_leave_out_who_serves_the_airport(self):
        row = dict(FACILITY="YUMA", ARTCC_OR_FSS_ID="ZYL", FACILITY_TYPE="RCAG", SERVICED_FACILITY="NYL",
                   SERVICED_SITE_TYPE="AIRPORT", FREQ="124.7")
        query = self.load(
            ATC_BASE=[dict(FACILITY_ID="ZYL", FACILITY_TYPE="CERAP", FACILITY_NAME="YUMA CERAP")],
            FRQ=[row | dict(REMARK="VFR ADVISORY.; APCH SVC PRVDD BY YUMA CERAP."), row | dict(REMARK="SVC PRVDD BY X.")])
        self.assertEqual(query("SELECT REMARK_TEXT FROM aff4"), [("VFR ADVISORY.",)])
        self.assertEqual(query("SELECT count(*) FROM aff3"), [(2,)])


class SourceTest(unittest.TestCase):
    def test_reads_columns_by_name_and_rejects_ragged_rows(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder)
            (path / "GOOD.csv").write_text('"B","A"\n"2 "," 1"\n')
            (path / "BAD.csv").write_text('"A","B"\n"1"\n')
            source = Source(path)
            self.assertEqual(list(source.rows("GOOD")), [{"A": "1", "B": "2"}])
            with self.assertRaises(ValueError):
                list(source.rows("BAD"))


if __name__ == "__main__":
    unittest.main()
