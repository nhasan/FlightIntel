"""Tests for load_nasr.py. Run with: python3 -m unittest discover tool/t"""

import sqlite3
import sys
import tempfile
import unittest
import zipfile
from contextlib import closing
from pathlib import Path

TOOL = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(TOOL))

import load_nasr
from load_nasr import Loader, Source, course_width, date, fuels, remark_code, remark_text, title


class Row(dict):
    """A CSV row whose other columns are blank."""

    def __missing__(self, key):
        return ""


class FakeSource:
    def __init__(self, **files):
        self.files = files

    def aixm(self, product):
        return ()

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

    def test_aviation_abbreviations_are_whole_words(self):
        for text, expected in {
            "USAF ACADEMY DAVIS AIRFIELD": "USAF Academy Davis Airfield",
            "FORT WORTH NAS JRB (CARSWELL FLD)": "Fort Worth NAS JRB (Carswell Fld)",
            "CHARLESTON AFB/INTL": "Charleston AFB/Intl",
            "BUCHOLZ AAF(KWAJALEIN KMR)(ATOLL)": "Bucholz AAF(Kwajalein KMR)(Atoll)",
            "US NAVY (USN) / USMC-USCG": "US Navy (USN) / USMC-USCG",
            "BRISTOW US LLC": "Bristow US LLC",
            "ALASKA DOT&PF": "Alaska DOT&PF",
            "NAS/JRB": "NAS/JRB",
            "USFS": "USFS",
            "ROBERT GRAY AAF": "Robert Gray AAF",
            "LA MESA": "La Mesa",
            "LAKE IN THE HILLS": "Lake in the Hills",
            "TRUTH OR CONSEQUENCES": "Truth or Consequences",
            "NASHVILLE AND SALINAS": "Nashville and Salinas",
        }.items():
            with self.subTest(text=text):
                self.assertEqual(title(text), expected)

    def test_dates(self):
        self.assertEqual([date(text) for text in ("2027/01/21", "1943/03", "")], ["01/21/2027", "03/1943", ""])

    def test_hemispheres_must_match_the_axis(self):
        row = Row(LAT_DEG="40", LAT_MIN="30", LAT_SEC="0", LAT_HEMIS="N",
                  LONG_DEG="73", LONG_MIN="45", LONG_SEC="0", LONG_HEMIS="W")
        self.assertEqual(load_nasr.dms(row), (40.5, -73.75))
        self.assertEqual(load_nasr.dms(row | dict(LAT_HEMIS="S", LONG_HEMIS="E")), (-40.5, 73.75))
        for column, invalid in (("LONG_HEMIS", ""), ("LONG_HEMIS", "X"), ("LAT_HEMIS", "W")):
            with self.subTest(column=column, invalid=invalid), self.assertRaisesRegex(ValueError, column):
                load_nasr.dms(row | {column: invalid})

    def test_attendance_preserves_missing_schedule_fields(self):
        self.assertEqual(load_nasr.attendance(Row(MONTH="NOV-APR", DAY="UNATNDD")), "NOV-APR/UNATNDD/")
        self.assertEqual(load_nasr.attendance(Row(MONTH="DEC-APR", HOUR="UNATNDD")), "DEC-APR//UNATNDD")
        self.assertEqual(load_nasr.attendance(Row(DAY="SUN", HOUR="1200-1700")), "/SUN/1200-1700")
        self.assertEqual(load_nasr.attendance(Row(HOUR="UNATNDD")), "UNATNDD")
        self.assertEqual(load_nasr.attendance(Row()), "")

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
        runway = Row(LEGACY_ELEMENT_NUMBER="A110-17/35", TAB_NAME="RUNWAY", ELEMENT="17/35",
                     REF_COL_NAME="RWY_LEN_DATE", REMARK="HELICOPTER RWY")
        self.assertEqual(remark_text(runway), "(RWY LEN DATE, RWY 17/35) HELICOPTER RWY")
        self.assertEqual(text("A110-3", "GENERAL_REMARK"), "TEXT")
        self.assertEqual(text("A42-05_MARK", "RWY_MARKING_COND"), "TEXT")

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

    def test_skips_privately_owned_private_use_airports_and_their_rows(self):
        private = self.AIRPORT | dict(SITE_NO="2.", ARPT_ID="BBB", FACILITY_USE_CODE="PR", OWNERSHIP_TYPE_CODE="PR")
        military = private | dict(SITE_NO="3.", ARPT_ID="CCC", OWNERSHIP_TYPE_CODE="MA")
        remarks = [dict(SITE_NO=number, SITE_TYPE_CODE="A", LEGACY_ELEMENT_NUMBER="A110-1", REMARK=number)
                   for number in ("1.", "2.", "3.")]
        query = self.load(APT_BASE=[self.AIRPORT, private, military], APT_RMK=remarks)
        self.assertEqual(query("SELECT FAA_CODE, ICAO_CODE, TOWER_ON_SITE FROM airports"),
                         [("AAA", None, "Y"), ("CCC", None, "Y")])
        self.assertEqual(query("SELECT REMARK_TEXT FROM remarks"), [("1.",), ("3.",)])

    def test_publicly_owned_private_use_airports_keep_their_use_and_runways(self):
        moffett = self.AIRPORT | dict(SITE_NO="01927.", ARPT_ID="NUQ", ICAO_ID="KNUQ", FACILITY_USE_CODE="PR")
        heliport = moffett | dict(SITE_NO="2.", SITE_TYPE_CODE="H", ARPT_ID="BBB", ICAO_ID="")
        runway = dict(SITE_NO="01927.", SITE_TYPE_CODE="A", RWY_ID="14L/32R")
        query = self.load(APT_BASE=[moffett, heliport], APT_RWY=[runway | dict(RWY_LEN="9197")],
                          APT_RWY_END=[runway | dict(RWY_END_ID=end) for end in ("14L", "32R")])
        self.assertEqual(query("SELECT FAA_CODE, ICAO_CODE, OWNERSHIP_TYPE, FACILITY_USE FROM airports"),
                         [("NUQ", "KNUQ", "PU", "PR")])
        self.assertEqual(query("SELECT SITE_NUMBER, RUNWAY_ID, RUNWAY_LENGTH FROM runways"),
                         [("01927.*A", "14L/32R", 9197)])

    def test_airport_names_keep_military_designations(self):
        airport = self.AIRPORT | dict(ARPT_NAME="YOAKUM-DEFRENN AHP", CITY="FORT HOOD (KILLEEN)")
        query = self.load(APT_BASE=[airport])
        self.assertEqual([("Yoakum-Defrenn AHP", "Fort Hood (Killeen)")],
                         query("SELECT FACILITY_NAME, ASSOC_CITY FROM airports"))

    def test_lighted_segmented_circles_are_present(self):
        for flag, expected in (("Y-L", "Y"), ("Y", "Y"), ("N", "N"), ("", "")):
            with self.subTest(flag=flag):
                query = self.load(APT_BASE=[self.AIRPORT | dict(SEG_CIRCLE_MKR_FLAG=flag)])
                self.assertEqual([(expected,)], query("SELECT SEGMENTED_CIRCLE FROM airports"))

    def test_responsible_center_supplies_both_contact_fields(self):
        airport = self.AIRPORT | dict(RESP_ARTCC_ID="ZFW", ARTCC_NAME="FORT WORTH")
        query = self.load(APT_BASE=[airport])
        self.assertEqual([("ZFW", "Fort Worth", "", "")],
                         query("SELECT RESPONSIBLE_ARTCC_ID, RESPONSIBLE_ARTCC_NAME, "
                               "BOUNDARY_ARTCC_ID, BOUNDARY_ARTCC_NAME FROM airports"))

    def test_runway_ends_follow_the_runway(self):
        key = dict(SITE_NO="1.", SITE_TYPE_CODE="A", RWY_ID="06/24")
        ends = [key | dict(RWY_END_ID="24", CNTRLN_OFFSET="790", CNTRLN_DIR_CODE="R", RWY_MARKING_COND="GOOD"),
                key | dict(RWY_END_ID="06", TRUE_ALIGNMENT="050")]
        query = self.load(APT_BASE=[self.AIRPORT], APT_RWY_END=ends,
                          APT_RWY=[key | dict(SURFACE_TYPE_CODE="ASPH", COND="EXCELLENT")])
        self.assertEqual(query("""SELECT SURFACE_TYPE, BASE_END_ID, BASE_END_HEADING, RECIPROCAL_END_ID,
            RECIPROCAL_END_CONTROLLING_OBJECT_OFFSET, RECIPROCAL_END_MARKING_CONDITION FROM runways"""),
            [("ASPH-E", "06", 50, "24", "790R", "G")])

    def test_each_named_runway_end_must_appear_once(self):
        key = dict(SITE_NO="1.", SITE_TYPE_CODE="A", RWY_ID="04L/22R")
        for ids in ((), ("22R",), ("04L", "22R", "04L"), ("04L", "22L")):
            ends = [key | dict(RWY_END_ID=end) for end in ids]
            with self.subTest(ids=ids), self.assertRaisesRegex(ValueError, "04L/22R"):
                self.load(APT_BASE=[self.AIRPORT], APT_RWY=[key], APT_RWY_END=ends)
        pad = key | dict(RWY_ID="H1")
        query = self.load(APT_BASE=[self.AIRPORT], APT_RWY=[pad], APT_RWY_END=[pad | dict(RWY_END_ID="H1")])
        self.assertEqual(query("SELECT BASE_END_ID, RECIPROCAL_END_ID FROM runways"), [("H1", "")])
        self.assertEqual(query("""SELECT BASE_END_LATITUDE_DEGREES, BASE_END_LONGITUDE_DEGREES,
            RECIPROCAL_END_LATITUDE_DEGREES, RECIPROCAL_END_LONGITUDE_DEGREES FROM runways"""),
            [(None, None, None, None)])

    def test_runway_positions_use_physical_ends_in_designator_order(self):
        key = dict(SITE_NO="1.", SITE_TYPE_CODE="A", RWY_ID="04L/22R")
        ends = [key | dict(RWY_END_ID="22R", LAT_DECIMAL="40.52", LONG_DECIMAL="-73.74"),
                key | dict(RWY_END_ID="04L", RWY_END_LAT_DEG="40", RWY_END_LAT_MIN="30",
                           RWY_END_LAT_SEC="0", RWY_END_LAT_HEMIS="N", RWY_END_LONG_DEG="73",
                           RWY_END_LONG_MIN="45", RWY_END_LONG_SEC="0", RWY_END_LONG_HEMIS="W",
                           LAT_DISPLACED_THR_DECIMAL="40.51", LONG_DISPLACED_THR_DECIMAL="-73.745")]
        query = self.load(APT_BASE=[self.AIRPORT], APT_RWY=[key], APT_RWY_END=ends)
        self.assertEqual(query("""SELECT BASE_END_LATITUDE_DEGREES, BASE_END_LONGITUDE_DEGREES,
            RECIPROCAL_END_LATITUDE_DEGREES, RECIPROCAL_END_LONGITUDE_DEGREES FROM runways"""),
            [(40.5, -73.75, 40.52, -73.74)])

    def test_runway_positions_require_a_valid_pair(self):
        key = dict(SITE_NO="1.", SITE_TYPE_CODE="A", RWY_ID="06/24")
        base = key | dict(RWY_END_ID="06", LAT_DECIMAL="40")
        reciprocal = key | dict(RWY_END_ID="24", LAT_DECIMAL="40.5", LONG_DECIMAL="-73.75")
        query = self.load(APT_BASE=[self.AIRPORT], APT_RWY=[key], APT_RWY_END=[base, reciprocal])
        self.assertEqual(query("""SELECT BASE_END_LATITUDE_DEGREES, BASE_END_LONGITUDE_DEGREES,
            RECIPROCAL_END_LATITUDE_DEGREES, RECIPROCAL_END_LONGITUDE_DEGREES FROM runways"""),
            [(None, None, 40.5, -73.75)])
        for lat, lon in (("-91", "50"), ("20", "181"), ("nan", "0")):
            with self.subTest(lat=lat, lon=lon), self.assertRaisesRegex(ValueError, "coordinates"):
                invalid = base | dict(LAT_DECIMAL=lat, LONG_DECIMAL=lon)
                self.load(APT_BASE=[self.AIRPORT], APT_RWY=[key], APT_RWY_END=[invalid, reciprocal])

    def test_radio_calls_preserve_atc_office_lookup_names(self):
        query = self.load(ATC_BASE=[dict(
            FACILITY_ID="AAA", FACILITY_TYPE="ATCT", SITE_NO="1.", SITE_TYPE_CODE="A",
            TWR_CALL="SHELL AHP", PRIMARY_APCH_RADIO_CALL="NORCAL", SECONDARY_APCH_RADIO_CALL="SOCAL",
            PRIMARY_DEP_RADIO_CALL="LIBBY AAF GCA",
        )])
        self.assertEqual([("Shell AHP", "Norcal", "Socal", "Libby AAF GCA")],
                         query("SELECT RADIO_CALL_TOWER, RADIO_CALL_APCH_PRIMARY, RADIO_CALL_APCH_SECONDARY, "
                               "RADIO_CALL_DEP_PRIMARY FROM tower1"))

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

    def test_only_published_navaid_classes_are_shown(self):
        query = self.load(NAV_BASE=[
            dict(NAV_ID="AA", NAV_TYPE="NDB", NDB_CLASS_CODE="HW/LOM", SIMUL_VOICE_FLAG="N"),
            dict(NAV_ID="SXW", NAV_TYPE="VOR/DME", ALT_CODE="L", DME_SSV="L", SIMUL_VOICE_FLAG="N"),
            dict(NAV_ID="YTS", NAV_TYPE="VOR/DME"),
            dict(NAV_ID="ABC", NAV_TYPE="VORTAC", ALT_CODE="VH", DME_SSV="DH", SIMUL_VOICE_FLAG="Y"),
        ])
        self.assertEqual(query("SELECT NAVAID_ID, NAVAID_TYPE, NAVAID_CLASS, VOICE_FEATURE, "
                               "PROTECTED_FREQUENCY_ALTITUDE, DME_SERVICE_VOLUME FROM nav1 ORDER BY _id"),
                         [("AA", "NDB", "HW/LOM", "N", "", ""), ("SXW", "VOR/DME", "", "N", "L", "L"),
                          ("YTS", "VOR/DME", "", "", "", ""), ("ABC", "VORTAC", "", "Y", "VH", "DH")])

    def test_satellite_notes_stay_on_the_served_frequency(self):
        channel = dict(FACILITY="CLT", FACILITY_TYPE="ATCT", SERVICED_FACILITY="AKH", FREQ_USE="CD/P",
                       FREQ="127.2", REMARK="CD FREQ 127.2 OTS INDEFLY AT GASTONIA MUNI (AKH).")
        query = self.load(
            APT_BASE=[self.AIRPORT | dict(ARPT_ID="AKH"), self.AIRPORT | dict(ARPT_ID="CFO", SITE_NO="2.")],
            FRQ=[channel, channel | dict(FACILITY="D01", FACILITY_TYPE="TRACON", SERVICED_FACILITY="CFO",
                                        FREQ="121.75", SECTORIZATION="SW", REMARK="2100-0700 LCL"),
                 channel | dict(FREQ="120.05", FREQ_USE="APCH/P DEP/P", REMARK="")])
        self.assertEqual(query("SELECT FACILITY_ID, SATELLITE_AIRPORT_SITE_NUMBER, SATELLITE_AIRPORT_FREQ "
                               "FROM tower7 ORDER BY _id"), [
            ("CLT", "1.*A", "127.2 ;CD FREQ 127.2 OTS INDEFLY AT GASTONIA MUNI (AKH)."),
            ("D01", "2.*A", "121.75 ;SW; 2100-0700 LCL"),
            ("CLT", "1.*A", "120.05")])
        self.assertEqual(query("SELECT * FROM tower6"), [])

    def test_channel_qualifiers_are_preserved_only_when_published(self):
        own = dict(FACILITY="OZR", FACILITY_TYPE="ATCT", SERVICED_FACILITY="OZR", FREQ_USE="LCL/S")
        query = self.load(FRQ=[own | dict(FREQ="122.5"), own | dict(FREQ="122.5R"),
                               own | dict(FREQ="109.5T", SERVICED_FACILITY="AAA"),
                               dict(FACILITY="YUMA", FACILITY_TYPE="RCAG", ARTCC_OR_FSS_ID="ZYL",
                                    FREQ="124.7", SERVICED_FACILITY="AAA", SERVICED_SITE_TYPE="AIRPORT")],
                          APT_BASE=[self.AIRPORT])
        self.assertEqual(query("SELECT MASTER_AIRPORT_FREQ FROM tower3 ORDER BY _id"), [("122.5",), ("122.5R",)])
        self.assertEqual(query("SELECT SATELLITE_AIRPORT_FREQ FROM tower7"), [("109.5T",)])
        self.assertEqual(query("SELECT FREQ_USAGE_NAME FROM aff3"), [("",)])

    def test_atc_remarks_keep_their_subject(self):
        query = self.load(ATC_RMK=[
            dict(FACILITY_ID="SFO", TAB_NAME="ATIS", REF_COL_NAME="ATIS_PHONE_NO", REMARK="PHONE NRS 650-821-0677."),
            dict(FACILITY_ID="GXF", TAB_NAME="APCH_DEP_CTL_PROV", REF_COL_NAME="CTL_TYPE_CODE", REMARK="CLSD WKEND."),
            dict(FACILITY_ID="CEF", TAB_NAME="ATIS", REF_COL_NAME="DESCRIPTION", REMARK="NO NOTAM MP."),
            dict(FACILITY_ID="SFO", TAB_NAME="ARPT_CTL_REMARK", REF_COL_NAME="ATC_REMARK", REMARK="ASSC IN USE.")])
        self.assertEqual(query("SELECT FACILITY_ID, REMARK_TEXT FROM tower6 ORDER BY _id"), [
            ("SFO", "(ATIS PHONE NR) PHONE NRS 650-821-0677."), ("GXF", "(APCH/DEP CTL TYPE) CLSD WKEND."),
            ("CEF", "(ATIS DESCRIPTION) NO NOTAM MP."), ("SFO", "ASSC IN USE.")])

    def test_radar_military_and_airspace_remarks_appear_once(self):
        radar = dict(FACILITY_ID="JRF", RADAR_NO="1", REMARK="(RADAR_TYPE) GCA OTS INDEFLY.")
        query = self.load(
            RDR=[radar, radar | dict(RADAR_NO="2")],
            MIL_OPS=[dict(ARPT_ID="PHX", REMARK="(MIL_OPS_HRS) 48 HR PPR; CLSD WKEND."),
                     dict(ARPT_ID="CEF", REMARK="(AMCP_HRS) COMMAND POST.; (PMSV_HRS) NGT OBSTN LTD.")],
            CLS_ARSP=[dict(ARPT_ID="JFK", CLASS_B_AIRSPACE="Y", REMARK="(CLASS_B_AIRSPACE) EXPECT RE-ENTRY.")])
        self.assertEqual(query("SELECT FACILITY_ID, ELEMENT_NUMBER, REMARK_TEXT FROM tower6 ORDER BY _id"), [
            ("JRF", "TA31", "(RADAR_TYPE) GCA OTS INDEFLY."), ("PHX", "TA54", "(MIL_OPS_HRS) 48 HR PPR; CLSD WKEND."),
            ("CEF", "TA41", "(AMCP_HRS) COMMAND POST."), ("CEF", "TA42", "(PMSV_HRS) NGT OBSTN LTD."),
            ("JFK", "", "(CLASS_B_AIRSPACE) EXPECT RE-ENTRY.")])
        self.assertEqual(query("SELECT AIRSPACE_TYPES FROM tower8"), [("YNNN",)])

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

    def test_center_positions_do_not_require_a_frequency(self):
        query = self.load(
            ATC_BASE=[dict(FACILITY_ID="ZAB", FACILITY_TYPE="ARTCC", FACILITY_NAME="ALBUQUERQUE"),
                      dict(FACILITY_ID="ZYL", FACILITY_TYPE="CERAP", FACILITY_NAME="YUMA CERAP")],
            ARB_BASE=[dict(LOCATION_ID="ZAB", LAT_DECIMAL="35.173375", LONG_DECIMAL="-106.56752222"),
                      dict(LOCATION_ID="ZYL")],
            FRQ=[dict(FACILITY="ZYL", FACILITY_TYPE="CERAP", LAT_DECIMAL="32.65657", LONG_DECIMAL="-114.60598")])
        self.assertEqual(query("SELECT ARTCC_ID, ARTCC_LATTITUDE_DEGREES, ARTCC_LONGITUDE_DEGREES "
                               "FROM aff1 ORDER BY ARTCC_ID"),
                         [("ZAB", 35.173375, -106.56752222), ("ZYL", 32.65657, -114.60598)])

    def test_center_remarks_leave_out_who_serves_the_airport(self):
        row = dict(FACILITY="YUMA", ARTCC_OR_FSS_ID="ZYL", FACILITY_TYPE="RCAG", SERVICED_FACILITY="NYL",
                   SERVICED_SITE_TYPE="AIRPORT", FREQ="124.7")
        query = self.load(
            ATC_BASE=[dict(FACILITY_ID="ZYL", FACILITY_TYPE="CERAP", FACILITY_NAME="YUMA CERAP")],
            FRQ=[row | dict(REMARK="VFR ADVISORY.; APCH SVC PRVDD BY YUMA CERAP."), row | dict(REMARK="SVC PRVDD BY X.")])
        self.assertEqual(query("SELECT REMARK_TEXT FROM aff4"), [("VFR ADVISORY.",)])
        self.assertEqual(query("SELECT count(*) FROM aff3"), [(2,)])


class SourceTest(unittest.TestCase):
    def test_subscription_requires_exactly_one_dated_csv_archive(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "subscription.zip"
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("CSV_Data/24_Dec_2026_CSV-21_Jan_2027_CSV.zip", "change report")
            with self.assertRaisesRegex(ValueError, "found 0"):
                Source(path)
            with zipfile.ZipFile(path, "a") as archive:
                archive.writestr("CSV_Data/24_Dec_2026_CSV.zip", "old")
                archive.writestr("CSV_Data/21_Jan_2027_CSV.zip", "new")
            with self.assertRaisesRegex(ValueError, "found 2"):
                Source(path)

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
