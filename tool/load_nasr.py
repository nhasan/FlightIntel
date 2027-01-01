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

"""Builds the airport database from NASR CSV with navaid classes and boundary centers from AIXM.

Replaces load_fadds.pl, whose fixed-width text files end with the February 2027
cycle. Columns are read by name, so a missing or renamed one stops the load. The
tables and values keep the text loader's format, which released apps rely on.
"""

import argparse
import csv
import io
import math
import re
import sqlite3
import sys
import zipfile
from collections import Counter, defaultdict
from contextlib import closing
from datetime import date as Date
from functools import lru_cache
from itertools import takewhile
from pathlib import Path

import nasr_aixm
from data_cycle import MONTHS

HERE = Path(__file__).resolve().parent

# --- Values ----------------------------------------------------------------

LOWER = set("""a an at as and are but by ere for from in into is of on onto or over per
    the to that than until unto upon via with while whilst within without""".split())
STATES = ("Ak|Al|Ar|As|Az|Ca|Co|Cq|Ct|Dc|De|Fl|Ga|Gu|Hi|Ia|Id|Il|In|Ks|Ky|La|Ma|Md|Me|Mi|Mn|Mo|Mq|Ms|Mt|Nc|Nd"
          "|Ne|Nh|Nj|Nm|Nv|Ny|Oh|Ok|Or|Pa|Pr|Ri|Sc|Sd|Tn|Tx|Ut|Va|Vi|Vt|Wa|Wi|Wv|Wy")
ABBREVIATIONS = set("""
    US USA USAF USN USMC USCG USSF USAR USARC USACE USAG USAAF USAASA USAFA USMA USNA
    AAF AAP AASF AF AFB AFRC AFS AHP ANG ANGB ARB ARNG ARW CG CGAS CGS EAF
    HQ HQS JB JNGB JRB KMR LRRS LZ MCAF MCALF MCAS MCB MCOLF
    NAF NALF NAS NAWS NOLF NS NSF NWS PMRF SFB SFS
    BLM BOAC DMLW DNR DOD DOT DOTPF FAA ITD NASA NOAA NPS PF USDA USFS USFWS VA WSDOT
    ARTCC ASO ASOS ATC ATCA ATCT ATIS AWOS CERAP CTAF FSS GCA IFR NORCAL RCO SOCAL TRACON VFR
    DME GPS ILS NDB NOTAM RNAV TACAN TFR UHF VHF VOR VORTAC
    CBD EMS FBO LLC LLP PO RLA SPB STOL
""".split())
WORD = r"[^\W\d_](?:[^\W\d_]|')*"


@lru_cache(maxsize=None)
def title(text):
    """Title-case names, keeping aviation abbreviations intact even beside punctuation."""
    def first(match):
        return match[1] + match[2].capitalize() + match[3]

    def abbreviation(match):
        upper = match[0].upper()
        return upper if upper in ABBREVIATIONS else match[0]

    text = " ".join(text.split())
    text = re.sub(WORD, lambda m: m[0].lower() if m[0].lower() in LOWER else m[0].capitalize(), text)
    for pattern in (rf"^()({WORD})()", rf"()({WORD})()$", rf"(\()({WORD})()", rf"()({WORD})(\))",
                    rf"([:;]\s+)({WORD})()"):
        text = re.sub(pattern, first, text, count=1)
    text = re.sub(r"\b([A-Za-z])[.]", lambda m: m[0].upper(), text)
    # Keep the text loader's separate state-code rule for words like La, In and Or.
    text = re.sub(rf"\s+({STATES})(?:\s+|$)", lambda m: f" {m[1].upper()} ", text).rstrip()
    return re.sub(r"\b[A-Za-z]{2,}\b", abbreviation, text)


def date(text):
    """Turns 2027/01/21 into 01/21/2027 and 1943/03 into 03/1943."""
    year, *rest = text.split("/")
    return "/".join([*rest, year])


def decimals(text, places):
    return f"{float(text):.{places}f}" if text else ""


def whole(text):
    """Rounds an airport elevation, which the app shows as is and adds the pattern height to."""
    return str(math.floor(float(text) + 0.5)) if text else ""


def code(names, text, what):
    """Looks up a published code. An unknown one needs a person to look at it."""
    if text and text not in names:
        raise ValueError(f"Unknown {what} {text!r}")
    return names[text] if text else ""


CONDITIONS = {"EXCELLENT": "E", "GOOD": "G", "FAIR": "F", "POOR": "P", "FAILED": "L"}
SYSTEMS = {"LS": "ILS", "LD": "ILS/DME", "LC": "LOCALIZER", "LE": "LOC/DME", "LG": "LOC/GS",
           "LA": "LDA", "DD": "LDA/DME", "SF": "SDF", "SD": "SDF/DME"}
BACK_COURSES = {"N": "No Restrictions", "R": "Restricted", "U": "Unusable", "Y": "Usable"}
GLIDE_SLOPES = {"GS": "GLIDE SLOPE", "GD": "GLIDE SLOPE/DME"}
MARKERS = {"M": "MARKER", "C": "COMLO", "R": "NDB", "MC": "MARKER/COMLO", "MR": "MARKER/NDB"}


COMPONENTS = {"": "ILS", "LOC": "LOCALIZER", "GLS": "GLIDE SLOPE", "DME": "DME", "OM": "OUTER MARKER",
              "MM": "MIDDLE MARKER", "IM": "INNER MARKER"}
FIELDS = {"LAT_LONG_SOURCE_CODE": "LATITUDE/LONGITUDE SOURCE", "DIST_DIR_SOURCE_CODE": "DISTANCE/DIRECTION SOURCE",
          "DIST_FRM_AER": "DISTANCE FROM AER", "LAT_DEG": "LATITUDE", "LONG_DEG": "LONGITUDE", "ILS_LOC_ID": "ID",
          "CRS_WIDTH": "COURSE WIDTH", "COMPASS_LOCATOR_NAME": "NAME", "MKR_FAC_TYPE_CODE": "FACILITY TYPE"}
SERVICE = re.compile(r"\b(ARTCC|CERAP|TRACON|CONTROL FACILITY|PROVIDES|PRVDS|PRVDD)\b")
ATC_SUBJECTS = {("ATIS", "ATIS_PHONE_NO"): "ATIS PHONE NR", ("ATIS", "DESCRIPTION"): "ATIS DESCRIPTION",
                ("APCH_DEP_CTL_PROV", "CTL_TYPE_CODE"): "APCH/DEP CTL TYPE"}
MILITARY_ELEMENTS = {"AMCP_HRS": "TA41", "PMSV_HRS": "TA42", "MIL_OPS_CALL": "TA52",
                     "MIL_OPS_OPER_CODE": "TA53", "MIL_OPS_HRS": "TA54"}
SHAPES = {"E": "Elliptical"}
CIRCLES = {"Y": "Y", "Y-L": "Y", "N": "N"}


def fuels(text):
    """Pads each fuel to the five characters that the app splits on."""
    names = ["G100" if fuel == "G100UL" else fuel for fuel in filter(None, text.split(","))]
    long = [name for name in names if len(name) > 5]
    if long:
        raise ValueError(f"The app can't show fuel type {long[0]!r}")
    return "".join(f"{name:5}" for name in names).rstrip()


def attendance(row):
    """Keep a standalone status, or all three schedule positions including blanks."""
    fields = row["MONTH"], row["DAY"], row["HOUR"]
    return "/".join(fields) if sum(map(bool, fields)) > 1 else "".join(fields)


def remark_code(text):
    """Drops what the CSV files add to the published element numbers that the app matches.

    For example A17-M1, A42-05_MARK and E60-06_EMAS become A17, A42-05 and E60-06.
    """
    if match := re.match(r"(A5|A17|A26|A75|A76)-", text):
        return match[1]
    return text.split("_")[0] if re.match(r"(A[2-6]\d[A-Z]?|E60)-", text) else text


def remark_text(row):
    """Puts back what an additional remark is about, which its element number used to follow."""
    column, code_ = row["REF_COL_NAME"], row["LEGACY_ELEMENT_NUMBER"]
    if not code_.startswith("A110") or column in ("", "GENERAL_REMARK", "ARPT_PSN_SOURCE"):
        return row["REMARK"]
    subject = column.replace("_", " ")
    if match := re.match(r"A110-RWY_(\w+)", code_):
        subject += f", RWY {match[1]}"
    elif row["TAB_NAME"] == "RUNWAY" and row["ELEMENT"]:
        subject += f", RWY {row['ELEMENT']}"
    return f"({subject}) {row['REMARK']}"


def distance_ft(a, b):
    lat1, lon1, lat2, lon2 = map(math.radians, (*a, *b))
    h = math.sin((lat2 - lat1) / 2) ** 2 + math.cos(lat1) * math.cos(lat2) * math.sin((lon2 - lon1) / 2) ** 2
    return 2 * 20902231 * math.atan2(math.sqrt(h), math.sqrt(1 - h))


def course_width(system, antenna, threshold):
    """Estimates a localizer's course width in degrees, which the FAA doesn't publish.

    The course is set to 700 ft wide at the threshold, normally between 3 and 6
    degrees. This doesn't hold for an LDA, which is offset, or an SDF.
    """
    if not system.startswith(("ILS", "LOC")) or not antenna or not threshold:
        return ""
    distance = distance_ft(antenna, threshold)
    return f"{min(6, max(3, 2 * math.degrees(math.atan2(350, distance)))):.2f}" if distance > 0 else ""


# --- Source ----------------------------------------------------------------

class Source:
    """One downloaded subscription, an extracted subscription or loose CSV files."""

    def __init__(self, base):
        self.base = Path(base)
        self.effective = None
        # Read the current download itself. A reissue can omit the CSV archive
        # while an older extraction for this cycle is still on disk.
        if self.base.is_file():
            with zipfile.ZipFile(self.base) as subscription:
                member = self.csv_archive(subscription.namelist())
                self.archive = zipfile.ZipFile(io.BytesIO(subscription.read(member)))
        elif (self.base / "CSV_Data").is_dir():
            files = (f"CSV_Data/{p.name}" for p in (self.base / "CSV_Data").iterdir())
            self.archive = zipfile.ZipFile(self.base / self.csv_archive(files))
        else:
            self.archive = None

    def csv_archive(self, names):
        # The change report beside it has two dates in its name.
        matches = [name for name in names if re.fullmatch(r"CSV_Data/\d\d_[A-Za-z]{3}_\d{4}_CSV\.zip", name)]
        if len(matches) != 1:
            raise ValueError(f"Expected one dated CSV archive in {self.base}, found {len(matches)}")
        day, month, year, _ = Path(matches[0]).name.split("_")
        self.effective = Date(int(year), MONTHS.index(month.upper()) + 1, int(day))
        return matches[0]

    def aixm(self, product):
        if self.effective is None:  # Loose CSV files have no associated subscription.
            return ()
        return nasr_aixm.members(self.base, product, self.effective.isoformat())

    def rows(self, name):
        file = f"{name}.csv"
        opened = self.archive.open(file) if self.archive else (self.base / file).open("rb")
        with io.TextIOWrapper(opened, "latin-1", newline="") as text:
            for row in csv.DictReader(text, strict=True):
                if None in row or None in row.values():
                    raise ValueError(f"{file} has a row with the wrong number of fields")
                clean = {column: value.strip() for column, value in row.items()}
                if self.effective and name in ("APT_BASE", "NAV_BASE"):
                    if clean["EFF_DATE"] != f"{self.effective:%Y/%m/%d}":
                        raise ValueError(f"{file} is not effective {self.effective} like the CSV archive")
                yield clean


def site(row):
    return f"{row['SITE_NO']}*{row['SITE_TYPE_CODE']}" if row["SITE_NO"] else ""


def position(row, latitude="LAT_DECIMAL", longitude="LONG_DECIMAL"):
    return (float(row[latitude]), float(row[longitude])) if row[latitude] and row[longitude] else None


def dms(row, prefix=""):
    """The published degrees, minutes and seconds, which are finer than the decimal columns."""
    def degrees(axis, positive, negative):
        parts = [row[f"{axis}_{part}"] for part in ("DEG", "MIN", "SEC")]
        if not all(parts):
            return None
        hemisphere = row[f"{axis}_HEMIS"]
        if hemisphere not in (positive, negative):
            raise ValueError(f"Invalid {axis}_HEMIS {hemisphere!r}")
        value = float(parts[0]) + float(parts[1]) / 60 + float(parts[2]) / 3600
        return -value if hemisphere == negative else value
    exact = degrees(f"{prefix}LAT", "N", "S"), degrees(f"{prefix}LONG", "E", "W")
    return exact if None not in exact else position(row) or (None, None)


def grouped(rows, key):
    groups = defaultdict(list)
    for row in rows:
        groups[key(row)].append(row)
    return groups


# --- Loader ----------------------------------------------------------------

class Loader:
    def __init__(self, source, db):
        self.source, self.db = source, db
        self.sites = set()
        self.thresholds = {}
        self.frequencies = list(source.rows("FRQ"))

    def insert(self, table, rows):
        """Inserts dictionaries, which must name real columns."""
        rows = list(rows)
        if rows:
            columns = list(rows[0])
            self.db.executemany(
                f"INSERT INTO {table} ({', '.join(columns)}) VALUES ({', '.join(':' + c for c in columns)})", rows)

    def load(self):
        self.airports()
        self.runways()
        self.remarks()
        self.towers()
        self.weather()
        self.navaids()
        self.landing_systems()
        self.centers()
        self.outlets()

    # Airports

    def airports(self):
        boundaries = nasr_aixm.boundary_centers(self.source.aixm("APT"))
        contacts = {(site(row), row["TITLE"]): row for row in self.source.rows("APT_CON")
                    if row["TITLE"] in ("OWNER", "MANAGER")}
        radios = defaultdict(dict)
        for row in self.frequencies:
            if row["FREQ_USE"] in ("CTAF", "UNICOM") and row["SERVICED_FACILITY"] == row["FACILITY"]:
                radios[row["FACILITY"]].setdefault(row["FREQ_USE"], row["FREQ"])
        found = []
        for row in self.source.rows("APT_BASE"):
            owner, use = row["OWNERSHIP_TYPE_CODE"], row["FACILITY_USE_CODE"]
            if use == "PR" and (owner == "PR" or (owner == "PU" and row["SITE_TYPE_CODE"] != "A")):
                continue
            key, faa = site(row), row["ARPT_ID"]
            self.sites.add(key)
            center, center_name = boundaries.get(key) or ("", "")
            latitude, longitude = dms(row)
            values = {
                "SITE_NUMBER": key, "FAA_CODE": faa, "EFFECTIVE_DATE": date(row["EFF_DATE"]),
                "REGION_CODE": row["REGION_CODE"], "DISTRICT_CODE": row["ADO_CODE"] or "NONE", "ASSOC_STATE": row["STATE_CODE"],
                "ASSOC_COUNTY": title(row["COUNTY_NAME"]), "ASSOC_CITY": title(row["CITY"]),
                "FACILITY_NAME": title(row["ARPT_NAME"]),
                "OWNERSHIP_TYPE": owner, "FACILITY_USE": use,
            }
            for role in ("OWNER", "MANAGER"):
                values |= self.contact(role, contacts.get((key, role)))
            values |= {
                "REF_LATTITUDE_DEGREES": latitude, "REF_LONGITUDE_DEGREES": longitude,
                "REF_METHOD": row["SURVEY_METHOD_CODE"], "ELEVATION_MSL": whole(row["ELEV"]),
                "ELEVATION_METHOD": row["ELEV_METHOD_CODE"],
                "MAGNETIC_VARIATION_DEGREES": row["MAG_VARN"], "MAGNETIC_VARIATION_DIRECTION": row["MAG_HEMIS"],
                "MAGNETIC_VARIATION_YEAR": row["MAG_VARN_YEAR"], "PATTERN_ALTITUDE_AGL": row["TPA"],
                "SECTIONAL_CHART": title(row["CHART_NAME"]), "DISTANCE_FROM_CITY_NM": row["DIST_CITY_TO_AIRPORT"],
                "DIRECTION_FROM_CITY": row["DIRECTION_CODE"],
                "BOUNDARY_ARTCC_ID": center, "BOUNDARY_ARTCC_NAME": title(center_name),
                "RESPONSIBLE_ARTCC_ID": row["RESP_ARTCC_ID"], "RESPONSIBLE_ARTCC_NAME": title(row["ARTCC_NAME"]),
                "FSS_ON_SITE": row["FSS_ON_ARPT_FLAG"], "FSS_ID": row["FSS_ID"], "FSS_NAME": title(row["FSS_NAME"]),
                "FSS_LOCAL_PHONE": row["PHONE_NO"], "FSS_TOLLFREE_PHONE": row["TOLL_FREE_NO"],
                "NOTAM_FACILITY_ID": row["NOTAM_ID"], "NOTAM_D_AVAILABLE": row["NOTAM_FLAG"],
                "ACTIVATION_DATE": date(row["ACTIVATION_DATE"]), "STATUS_CODE": row["ARPT_STATUS"],
                "INTL_ENTRY_AIRPORT": row["CUST_FLAG"], "CUSTOMS_LANDING_RIGHTS_AIRPORT": row["LNDG_RIGHTS_FLAG"],
                "CIVIL_MILITARY_JOINT_USE": row["JOINT_USE_FLAG"], "MILITARY_LANDING_RIGHTS": row["MIL_LNDG_FLAG"],
                # The app splits this into five-character fields.
                "FUEL_TYPES": fuels(row["FUEL_TYPES"]),
                "AIRFRAME_REPAIR_SERVICE": title(row["AIRFRAME_REPAIR_SER_CODE"]),
                "POWER_PLANT_REPAIR_SERVICE": title(row["PWR_PLANT_REPAIR_SER"]),
                "BOTTLED_O2_AVAILABLE": row["BOTTLED_OXY_TYPE"], "BULK_O2_AVAILABLE": row["BULK_OXY_TYPE"],
                "LIGHTING_SCHEDULE": row["LGT_SKED"], "BEACON_LIGHTING_SCHEDULE": row["BCN_LGT_SKED"],
                "TOWER_ON_SITE": "Y" if row["TWR_TYPE_CODE"].startswith("ATCT") else "N",
                "UNICOM_FREQS": decimals(radios[faa].get("UNICOM"), 3),
                "CTAF_FREQ": decimals(radios[faa].get("CTAF"), 3),
                # Released apps recognize only Y, including for a lighted circle.
                "SEGMENTED_CIRCLE": code(CIRCLES, row["SEG_CIRCLE_MKR_FLAG"], "segmented circle"),
                "BEACON_COLOR": row["BCN_LENS_COLOR"],
                "LANDING_FEE": row["LNDG_FEE_FLAG"], "MEDICAL_USE": row["MEDICAL_USE_FLAG"],
                "CONTRACT_FUEL_AVAILABLE": row["CONTR_FUEL_AVBL"],
                "STORAGE_FACILITY": ",".join(name for name in ("BUOY", "HGR", "TIE")
                                             if row[f"TRNS_STRG_{name}_FLAG"] == "Y"),
                "OTHER_SERVICES": row["OTHER_SERVICES"], "WIND_INDICATOR": row["WIND_INDCR_FLAG"],
                # Missing codes must be null for the app to fall back to the FAA code.
                "ICAO_CODE": row["ICAO_ID"] or None, "TIMEZONE_ID": "",
            }
            found.append(values)
        self.insert("airports", found)
        # The FAA no longer publishes based aircraft and operations.
        empty = [f"{name}_COUNT" for name in ("SINGLE_ENGINE", "MULTI_ENGINE", "JET_ENGINE", "HELI", "GLIDERS",
                                              "MILITARY", "ULTRA_LIGHT")]
        empty += [f"ANNUAL_{name}_OPS" for name in ("COMMERCIAL", "COMMUTER", "AIRTAXI", "GA_LOCAL",
                                                    "GA_ININERANT", "MILITARY")] + ["OPS_REFERENCE_DATE"]
        self.db.execute(f"UPDATE airports SET {', '.join(f'{column} = ' + repr('') for column in empty)}")

        self.insert("attendance", (
            {"SITE_NUMBER": site(row), "SEQUENCE_NUMBER": row["SKED_SEQ_NO"], "ATTENDANCE_SCHEDULE": attendance(row)}
            for row in self.source.rows("APT_ATT") if site(row) in self.sites))

    @staticmethod
    def contact(role, row):
        if row is None:
            return {f"{role}_{field}": "" for field in ("NAME", "ADDRESS", "CITY_STATE_ZIP", "PHONE")}
        postcode = "-".join(filter(None, (row["ZIP_CODE"], row["ZIP_PLUS_FOUR"])))
        place = ", ".join(filter(None, (title(row["TITLE_CITY"]), row["STATE"])))
        return {
            f"{role}_NAME": title(row["NAME"]),
            f"{role}_ADDRESS": title(", ".join(filter(None, (row["ADDRESS1"], row["ADDRESS2"])))),
            f"{role}_CITY_STATE_ZIP": " ".join(filter(None, (place, postcode))),
            f"{role}_PHONE": row["PHONE_NO"],
        }

    # Runways

    def runways(self):
        ends = grouped(self.source.rows("APT_RWY_END"), lambda row: (site(row), row["RWY_ID"]))
        found = []
        for row in self.source.rows("APT_RWY"):
            key, runway = site(row), row["RWY_ID"]
            if key not in self.sites:
                continue
            values = {
                "SITE_NUMBER": key, "RUNWAY_ID": runway, "RUNWAY_LENGTH": row["RWY_LEN"], "RUNWAY_WIDTH": row["RWY_WIDTH"],
                "SURFACE_TYPE": "-".join(filter(None, (
                    row["SURFACE_TYPE_CODE"], code(CONDITIONS, row["COND"], "surface condition")))),
                "SURFACE_TREATMENT": row["TREATMENT_CODE"], "EDGE_LIGHTS_INTENSITY": row["RWY_LGT_CODE"],
            }
            records = ends[key, runway]
            by_id = {end["RWY_END_ID"]: end for end in records}
            names = runway.split("/")
            if len(names) > 2 or not all(names) or len(records) != len(by_id) or sorted(names) != sorted(by_id):
                raise ValueError(f"Runway {runway} at {key} has ends {[end['RWY_END_ID'] for end in records]}")
            for side, name in (("BASE", names[0]), ("RECIPROCAL", names[1] if len(names) > 1 else "")):
                values |= self.runway_end(f"{side}_END", by_id.get(name), key)
            found.append(values)
        self.insert("runways", found)
        self.insert("ars", (
            {"SITE_NUMBER": site(row), "RUNWAY_ID": row["RWY_ID"], "RUNWAY_END_ID": row["RWY_END_ID"],
             "ARRESTING_DEVICE": row["ARREST_DEVICE_CODE"]}
            for row in self.source.rows("APT_ARS") if site(row) in self.sites))

    def runway_end(self, side, row, key):
        columns = {
            "ID": "RWY_END_ID", "HEADING": "TRUE_ALIGNMENT", "ILS_TYPE": "ILS_TYPE",
            "RIGHT_TRAFFIC": "RIGHT_HAND_TRAFFIC_PAT_FLAG", "MARKING_TYPE": "RWY_MARKING_TYPE_CODE",
            "MARKING_CONDITION": "RWY_MARKING_COND", "RUNWAY_ELEVATION": "RWY_END_ELEV",
            "THRESHOLD_CROSSING_HEIGHT": "THR_CROSSING_HGT", "GLIDE_ANGLE": "VISUAL_GLIDE_PATH_ANGLE",
            "DISPLACED_THRESHOLD_LENGTH": "DISPLACED_THR_LEN", "TDZ_ELEVATION": "TDZ_ELEV",
            "VISUAL_GLIDE_SLOPE": "VGSI_CODE", "RVR_LOCATIONS": "RWY_VISUAL_RANGE_EQUIP_CODE",
            "APCH_LIGHT_SYSTEM": "APCH_LGT_SYSTEM_CODE", "REIL_AVAILABLE": "RWY_END_LGTS_FLAG",
            "CENTERLINE_LIGHTS_AVAILABLE": "CNTRLN_LGTS_AVBL_FLAG", "TOUCHDOWN_LIGHTS_AVAILABLE": "TDZ_LGT_AVBL_FLAG",
            "CONTROLLING_OBJECT": "OBSTN_TYPE", "CONTROLLING_OBJECT_LIGHTED": "OBSTN_MRKD_CODE",
            "CONTROLLING_OBJECT_SLOPE": "OBSTN_CLNC_SLOPE", "CONTROLLING_OBJECT_HEIGHT": "OBSTN_HGT",
            "CONTROLLING_OBJECT_DISTANCE": "DIST_FROM_THR", "CONTROLLING_OBJECT_OFFSET": "CNTRLN_OFFSET",
            "GRADIENT": "RWY_GRAD", "GRADIENT_DIRECTION": "RWY_GRAD_DIRECTION",
            "TORA": "TKOF_RUN_AVBL", "TODA": "TKOF_DIST_AVBL", "ASDA": "ACLT_STOP_DIST_AVBL", "LDA": "LNDG_DIST_AVBL",
            "LAHSO_DISTANCE": "LAHSO_ALD", "LAHSO_RUNWAY": "RWY_END_INTERSECT_LAHSO",
        }
        # Map the physical ends. The localizer calculation below still uses
        # the displaced threshold when one is published.
        latitude, longitude = dms(row, "RWY_END_") if row is not None else (None, None)
        if latitude is not None and not (-90 <= latitude <= 90 and -180 <= longitude <= 180):
            raise ValueError(f"Invalid runway end coordinates for {key} {row['RWY_END_ID']}")
        coordinates = {f"{side}_LATITUDE_DEGREES": latitude, f"{side}_LONGITUDE_DEGREES": longitude}
        if row is None:
            return coordinates | {f"{side}_{column}": "" for column in columns}
        values = {column: row[name] for column, name in columns.items()}
        values["MARKING_CONDITION"] = code(CONDITIONS, row["RWY_MARKING_COND"], "marking condition")
        values["CONTROLLING_OBJECT_OFFSET"] += row["CNTRLN_DIR_CODE"]
        threshold = (position(row, "LAT_DISPLACED_THR_DECIMAL", "LONG_DISPLACED_THR_DECIMAL") or position(row))
        if threshold:
            self.thresholds[key, row["RWY_END_ID"]] = threshold
        return coordinates | {f"{side}_{column}": value for column, value in values.items()}

    def remarks(self):
        rows = [row for row in self.source.rows("APT_RMK") if site(row) in self.sites]
        rows.sort(key=lambda row: (site(row), row["LEGACY_ELEMENT_NUMBER"], int(row["REF_COL_SEQ_NO"] or 0)))
        self.insert("remarks", ({"SITE_NUMBER": site(row), "REMARK_NAME": remark_code(row["LEGACY_ELEMENT_NUMBER"]),
                                 "REMARK_TEXT": remark_text(row)} for row in rows))

    # Air traffic control

    def towers(self):
        def radio_call(text):
            # Released apps look up these two ATC offices by exact, case-sensitive name.
            return text.capitalize() if text in {"NORCAL", "SOCAL"} else title(text)

        services = [row for row in self.source.rows("ATC_BASE") if row["FACILITY_TYPE"] not in ("ARTCC", "CERAP")]
        towers = {row["FACILITY_ID"]: site(row) for row in services}
        airports = {row["ARPT_ID"]: site(row) for row in self.source.rows("APT_BASE")}
        for row in services:
            # A TRACON has its calls in a column of its own
            row["PRIMARY_APCH_RADIO_CALL"] = row["PRIMARY_APCH_RADIO_CALL"] or row["CTL_FAC_APCH_DEP_CALLS"]
            row["PRIMARY_DEP_RADIO_CALL"] = row["PRIMARY_DEP_RADIO_CALL"] or row["CTL_FAC_APCH_DEP_CALLS"]
        self.insert("tower1", (
            {"FACILITY_ID": row["FACILITY_ID"], "SITE_NUMBER": site(row), "FACILITY_TYPE": row["FACILITY_TYPE"],
             "RADIO_CALL_TOWER": title(row["TWR_CALL"]),
             "RADIO_CALL_APCH_PRIMARY": radio_call(row["PRIMARY_APCH_RADIO_CALL"]),
             "RADIO_CALL_APCH_SECONDARY": radio_call(row["SECONDARY_APCH_RADIO_CALL"]),
             "RADIO_CALL_DEP_PRIMARY": radio_call(row["PRIMARY_DEP_RADIO_CALL"]),
             "RADIO_CALL_DEP_SECONDARY": radio_call(row["SECONDARY_DEP_RADIO_CALL"])} for row in services))
        self.insert("tower2", (
            {"FACILITY_ID": row["FACILITY_ID"],
             "PRIMARY_APPROACH_HOURS": row["CTL_PRVDING_HRS"], "SECONDARY_APPROACH_HOURS": row["SECONDARY_CTL_PRVDING_HRS"],
             "PRIMARY_DEPARTURE_HOURS": row["CTL_PRVDING_HRS"], "SECONDARY_DEPARTURE_HOURS": row["SECONDARY_CTL_PRVDING_HRS"],
             "CONTROL_TOWER_HOURS": row["TWR_HRS"]}
            for row in services if row["CTL_PRVDING_HRS"] or row["SECONDARY_CTL_PRVDING_HRS"] or row["TWR_HRS"]))

        # The app shows tower6 remarks by local facility, ordered by element number.
        notes = {}

        def note(facility, element, text):
            if text:
                notes.setdefault((facility, text), element)

        for row in self.source.rows("ATC_RMK"):
            if row["FACILITY_TYPE"] in ("ARTCC", "CERAP"):
                continue
            subject = ATC_SUBJECTS.get((row["TAB_NAME"], row["REF_COL_NAME"]))
            text = row["REMARK"]
            if subject and text and not text.startswith(f"({subject})"):
                text = f"({subject}) {text}"
            note(row["FACILITY_ID"], row["LEGACY_ELEMENT_NUMBER"], text)

        served, own = [], []
        for row in self.frequencies:
            use = row["FREQ_USE"]
            # Airports have the CTAF and UNICOM, and remarks with a frequency are in the airport's remarks.
            if (not row["FACILITY_TYPE"].startswith(("ATCT", "NON-ATCT", "TRACON")) or
                    use in ("CTAF", "UNICOM") or use.startswith("APT REMARK")):
                continue
            towers.setdefault(row["FACILITY"], airports.get(row["FACILITY"], ""))
            local = row["FACILITY"] == row["SERVICED_FACILITY"]
            # On a satellite assignment the note belongs with this channel at the served airport.
            # Android reads everything after the first semicolon as the channel's qualification.
            parts = (row["SECTORIZATION"], "" if local else row["REMARK"])
            detail = "; ".join(dict.fromkeys(filter(None, parts)))
            frequency = row["FREQ"] + (f" ;{detail}" if detail else "")
            if local:
                note(row["FACILITY"], "TA13", row["REMARK"])
                own.append({"FACILITY_ID": row["FACILITY"], "MASTER_AIRPORT_FREQ": frequency, "MASTER_AIRPORT_FREQ_USE": use})
            else:
                served.append({
                    "FACILITY_ID": row["FACILITY"], "SATELLITE_AIRPORT_FREQ_USE": use,
                    "SATELLITE_AIRPORT_SITE_NUMBER": airports.get(row["SERVICED_FACILITY"], ""),
                    "MASTER_AIRPORT_SITE_NUMBER": towers[row["FACILITY"]], "SATELLITE_AIRPORT_FREQ": frequency})
        self.insert("tower3", own)
        self.insert("tower7", served)

        self.insert("tower4", ({"FACILITY_ID": row["FACILITY_ID"], "MASTER_AIRPORT_SERVICES": row["CTL_SVC"]}
                               for row in self.source.rows("ATC_SVC") if row["FACILITY_TYPE"] not in ("ARTCC", "CERAP")))
        radars = grouped(self.source.rows("RDR"), lambda row: row["FACILITY_ID"])
        found = []
        for facility, rows in radars.items():
            for row in rows:
                note(facility, "TA31", row["REMARK"])
            values = {"FACILITY_ID": facility} | {
                f"{rank}_{service}_RADAR": "" for rank in ("PRIMARY", "SECONDARY") for service in ("APPROACH", "DEPARTURE")}
            rows.sort(key=lambda row: int(row["RADAR_NO"]))
            for number in range(1, 5):
                row = rows[number - 1] if number <= len(rows) else {"RADAR_TYPE": "", "RADAR_HRS": ""}
                values |= {f"TOWER_RADAR_TYPE_{number}": row["RADAR_TYPE"], f"TOWER_RADAR_HOURS_{number}": row["RADAR_HRS"]}
            found.append(values)
        self.insert("tower5", found)
        for row in self.source.rows("MIL_OPS"):
            # A single cell can combine separate remarks on command post and weather service hours.
            for text in re.split(r"; (?=\([A-Z_]+\) )", row["REMARK"]):
                field = text.partition(")")[0].removeprefix("(")
                note(row["ARPT_ID"], MILITARY_ELEMENTS.get(field, ""), text)
        airspace = list(self.source.rows("CLS_ARSP"))
        for row in airspace:
            note(row["ARPT_ID"], "", row["REMARK"])
        self.insert("tower6", ({"FACILITY_ID": facility, "ELEMENT_NUMBER": element, "REMARK_TEXT": text}
                               for (facility, text), element in notes.items()))
        self.insert("tower8", (
            {"FACILITY_ID": row["ARPT_ID"],
             "AIRSPACE_TYPES": "".join(row[f"CLASS_{name}_AIRSPACE"] or "N" for name in "BCDE"),
             "AIRSPACE_HOURS": row["AIRSPACE_HRS"]} for row in airspace))
        self.insert("tower9", (
            {"FACILITY_ID": row["FACILITY_ID"], "ATIS_SERIAL_NO": row["ATIS_NO"], "ATIS_HOURS": row["ATIS_HRS"],
             "ATIS_PURPOSE": row["DESCRIPTION"], "ATIS_PHONE": row["ATIS_PHONE_NO"]}
            for row in self.source.rows("ATC_ATIS")))

    def centers(self):
        """ARTCCs and CERAPs, and their remote radio sites."""
        main = [row for row in self.source.rows("ATC_BASE") if row["FACILITY_TYPE"] in ("ARTCC", "CERAP")]
        names = {row["FACILITY_ID"]: title(row["FACILITY_NAME"]) for row in main}
        # Some centers, including Albuquerque, have no frequency of their own in FRQ.
        located = {row["FACILITY"]: position(row) for row in self.frequencies if row["FACILITY_TYPE"] in ("ARTCC", "CERAP")}
        for row in self.source.rows("ARB_BASE"):
            coordinates = dms(row)
            if None not in coordinates:
                located[row["LOCATION_ID"]] = coordinates

        def facility(center, location, kind, where):
            latitude, longitude = where or (None, None)
            return {"ARTCC_ID": center, "ARTCC_NAME": names[center], "SITE_LOCATION": location, "FACILITY_TYPE": kind,
                    "ARTCC_LATTITUDE_DEGREES": latitude, "ARTCC_LONGITUDE_DEGREES": longitude}

        found = [facility(row["FACILITY_ID"], names[row["FACILITY_ID"]], row["FACILITY_TYPE"],
                          located.get(row["FACILITY_ID"])) for row in main]
        found += [facility(row["FACILITY_ID"], title(row["COMM_OUTLET_NAME"]), "RCAG", dms(row))
                  for row in self.source.rows("COM") if row["COMM_TYPE"] == "RCAG"]
        found.sort(key=lambda row: (row["ARTCC_ID"], row["SITE_LOCATION"], row["FACILITY_TYPE"]))
        self.insert("aff1", found)
        self.insert("aff2", (
            {"ARTCC_ID": row["FACILITY_ID"], "SITE_LOCATION": names[row["FACILITY_ID"]],
             "FACILITY_TYPE": row["FACILITY_TYPE"], "REMARK_ELEMENT_NO": row["REMARK_NO"], "REMARK_TEXT": row["REMARK"]}
            for row in self.source.rows("ATC_RMK") if row["FACILITY_TYPE"] in ("ARTCC", "CERAP")))

        # The logon for controller-pilot data link used to be one of the center's remarks.
        links = [row for row in self.source.rows("ATC_SVC") if row["FACILITY_TYPE"] in ("ARTCC", "CERAP")]
        self.insert("aff2", ({"ARTCC_ID": row["FACILITY_ID"], "SITE_LOCATION": names[row["FACILITY_ID"]],
                              "FACILITY_TYPE": row["FACILITY_TYPE"], "REMARK_ELEMENT_NO": 1,
                              "REMARK_TEXT": row["CTL_SVC"]} for row in links))

        channels, remarks = [], {}
        for row in self.frequencies:
            kind = row["FACILITY_TYPE"]
            if kind not in ("RCAG", "ARTCC", "CERAP"):
                continue
            center = row["ARTCC_OR_FSS_ID"] if kind == "RCAG" else row["FACILITY"]
            location = title(row["FACILITY"]) if kind == "RCAG" else names[center]
            serves = row["SERVICED_FACILITY"] if row["SERVICED_SITE_TYPE"] != kind else ""
            # The remark on the site itself comes before those on who serves the airport.
            text = "; ".join(takewhile(lambda part: not SERVICE.search(part), row["REMARK"].split("; ")))
            if kind == "RCAG" and text:
                remarks[center, location, row["FREQ"], text] = {
                    "ARTCC_ID": center, "SITE_LOCATION": location, "FACILITY_TYPE": kind,
                    "REMARK_FREQUENCY": row["FREQ"], "REMARKS_ELEMENT_NO": 1, "REMARK_TEXT": text}
            channels.append({
                "ARTCC_ID": center, "SITE_LOCATION": location, "FACILITY_TYPE": kind, "SITE_FREQUENCY": row["FREQ"],
                "FREQ_ALTITUDE": title(row["SECTORIZATION"]),
                # The charted flag isn't in the CSV files. Blank means unknown to the app.
                "FREQ_USAGE_NAME": "", "IFR_FACILITY_ID": serves})
        channels.sort(key=lambda row: (row["ARTCC_ID"], row["SITE_LOCATION"], row["FACILITY_TYPE"]))
        self.insert("aff3", channels)
        self.insert("aff4", remarks.values())

    # Weather stations

    def weather(self):
        radios = {row["FACILITY"]: row["FREQ"] for row in self.frequencies if row["FACILITY_TYPE"] == "ASOS_AWOS"}
        found = []
        for row in self.source.rows("AWOS"):
            latitude, longitude = dms(row)
            found.append({
                "WX_SENSOR_IDENT": row["ASOS_AWOS_ID"], "WX_SENSOR_TYPE": row["ASOS_AWOS_TYPE"],
                "COMMISSIONING_STATUS": "Y",  # Only commissioned stations are published
                "COMMISSIONING_DATE": date(row["COMMISSIONED_DATE"]), "NAVAID_FLAG": row["NAVAID_FLAG"],
                "STATION_LATTITUDE_DEGREES": latitude or 0, "STATION_LONGITUDE_DEGREES": longitude or 0,
                "STATION_ELEVATION": row["ELEV"], "ELEVATION_METHOD": row["SURVEY_METHOD_CODE"],
                "STATION_FREQUENCY": radios.get(row["ASOS_AWOS_ID"], ""), "SECOND_STATION_FREQUENCY": "",
                "STATION_PHONE_NUMBER": row["PHONE_NO"], "SITE_NUMBER": site(row)})
        self.insert("awos1", found)
        for column in ("LATTITUDE", "LONGITUDE"):
            self.db.execute(f"""UPDATE awos1 SET STATION_{column}_DEGREES =
                (SELECT REF_{column}_DEGREES FROM airports WHERE FAA_CODE = WX_SENSOR_IDENT)
                WHERE STATION_{column}_DEGREES = 0""")
        self.insert("awos2", (
            {"WX_SENSOR_IDENT": row["ASOS_AWOS_ID"], "WX_SENSOR_TYPE": row["ASOS_AWOS_TYPE"],
             "WX_STATION_REMARKS": row["REMARK"]} for row in self.source.rows("AWOS") if row["REMARK"]))

        services = grouped(self.source.rows("WXL_SVC"), lambda row: (row["WEA_ID"], row["CITY"], row["STATE_CODE"]))
        found = []
        for row in self.source.rows("WXL_BASE"):
            latitude, longitude = dms(row)
            types = dict.fromkeys(s["WEA_SVC_TYPE_CODE"] for s in services[row["WEA_ID"], row["CITY"], row["STATE_CODE"]])
            found.append({
                "LOCATION_ID": row["WEA_ID"], "LOC_LATITUDE_DEGREES": latitude, "LOC_LONGITUDE_DEGREES": longitude,
                "ASSOC_CITY": title(row["CITY"]), "ASSOC_STATE": row["STATE_CODE"] or row["COUNTRY_CODE"],
                "LOC_ELEVATION_FEET": row["ELEV"],
                "LOC_ELEVATION_ACCURACY": row["SURVEY_METHOD_CODE"], "WX_SERVICE_TYPES": " ".join(types)})
        self.insert("wxl", found)

    # Navaids

    def navaids(self):
        def key(row):
            return tuple(row[name] for name in ("NAV_ID", "NAV_TYPE", "STATE_CODE", "CITY", "COUNTRY_CODE"))

        def class_key(row):
            return row["NAV_ID"], row["NAV_TYPE"], row["NAME"]

        classes = nasr_aixm.navaid_classes(self.source.aixm("NAV"))
        aids = list(self.source.rows("NAV_BASE"))
        counts = Counter(map(class_key, aids))
        found, ids = [], {}
        for row in aids:
            latitude, longitude = dms(row)
            if key(row) in ids:
                raise ValueError(f"Navaid {key(row)} is listed twice")
            ids[key(row)] = len(found) + 1
            designation = class_key(row)
            published = row["NDB_CLASS_CODE"]
            if not published and counts[designation] == 1:
                published = classes.get(designation) or ""
            found.append({
                "_id": len(found) + 1, "NAVAID_ID": row["NAV_ID"], "NAVAID_TYPE": row["NAV_TYPE"],
                "NAVAID_NAME": title(row["NAME"]), "ASSOC_CITY": title(row["CITY"]), "ASSOC_STATE": row["STATE_CODE"],
                "PUBLIC_USE": row["PUBLIC_USE_FLAG"], "NAVAID_CLASS": published,
                "OPERATING_HOURS": row["OPER_HOURS"],
                "REF_LATTITUDE_DEGREES": latitude, "REF_LONGITUDE_DEGREES": longitude, "ELEVATION_MSL": row["ELEV"],
                "MAGNETIC_VARIATION_DEGREES": row["MAG_VARN"], "MAGNETIC_VARIATION_DIRECTION": row["MAG_VARN_HEMIS"],
                "MAGNETIC_VARIATION_YEAR": row["MAG_VARN_YEAR"], "VOICE_FEATURE": row["SIMUL_VOICE_FLAG"],
                "POWER_OUTPUT": row["PWR_OUTPUT"], "AUTOMATIC_VOICE_IDENT": row["AUTO_VOICE_ID_FLAG"],
                "RADIO_VOICE_CALL": title(row["VOICE_CALL"]), "TACAN_CHANNEL": row["CHAN"], "NAVAID_FREQUENCY": row["FREQ"] if "NDB" in row["NAV_TYPE"] else decimals(row["FREQ"], 2),
                "FANMARKER_TYPE": code(SHAPES, row["MKR_SHAPE"], "fan marker shape"), "PROTECTED_FREQUENCY_ALTITUDE": row["ALT_CODE"],
                "DME_SERVICE_VOLUME": row["DME_SSV"]})
        self.insert("nav1", found)
        self.insert("nav2", (
            {"NAVAID_ID": row["NAV_ID"], "NAVAID_TYPE": row["NAV_TYPE"], "REMARK_TEXT": row["REMARK"],
             "NAV1_ROW_ID": ids[key(row)]} for row in self.source.rows("NAV_RMK")))

    # Instrument landing systems

    def landing_systems(self):
        def system(row):
            return {"SITE_NUMBER": site(row), "RUNWAY_ID": row["RWY_END_ID"],
                    "ILS_TYPE": code(SYSTEMS, row["SYSTEM_TYPE_CODE"], "landing system")}

        def status(row):
            return system(row) | {"OPERATIONAL_STATUS": title(row["COMPONENT_STATUS"]),
                                  "OPERATIONAL_EFFECTIVE_DATE": date(row["COMPONENT_STATUS_DATE"])}

        base = list(self.source.rows("ILS_BASE"))
        self.insert("ils1", (system(row) | {"ILS_ID": f"I-{row['ILS_LOC_ID']}", "ILS_CATEGORY": row["CATEGORY"],
                                            "ILS_MAGNETIC_BEARING": row["APCH_BEAR"]} for row in base))
        self.insert("ils2", (
            status(row) | {
                "LOCALIZER_FREQUENCY": decimals(row["LOC_FREQ"], 2),
                "LOCALIZER_BACK_COURSE_STATUS": code(BACK_COURSES, row["BK_COURSE_STATUS_CODE"], "back course status"),
                "LOCALIZER_COURSE_WIDTH": course_width(system(row)["ILS_TYPE"], position(row),
                                                       self.thresholds.get((site(row), row["RWY_END_ID"]))),
                "LOCALIZER_COURSE_WIDTH_THRESHOLD": ""} for row in base))
        self.insert("ils3", (
            status(row) | {"GLIDE_SLOPE_TYPE": code(GLIDE_SLOPES, row["G_S_TYPE_CODE"], "glide slope type"),
                           "GLIDE_SLOPE_ANGLE": decimals(row["G_S_ANGLE"], 2),
                           "GLIDE_SLOPE_FREQUENCY": decimals(row["G_S_FREQ"], 2)}
            for row in self.source.rows("ILS_GS")))
        self.insert("ils4", (status(row) | {"DME_CHANNEL": row["CHANNEL"]} for row in self.source.rows("ILS_DME")))
        self.insert("ils5", (
            status(row) | {
                "MARKER_TYPE": row["ILS_COMP_TYPE_CODE"],
                "MARKER_DISTANCE": "", "MARKER_DISTANCE_CENTERLINE": "", "MARKER_DIRECTION_CENTERLINE": "",
                "MARKER_ELEVATION_MSL": row["SITE_ELEVATION"],
                "MARKER_FACILITY_TYPE": code(MARKERS, row["MKR_FAC_TYPE_CODE"], "marker type"),
                "MARKER_BEACON_ID": row["MARKER_ID_BEACON"], "MARKER_BEACON_NAME": row["COMPASS_LOCATOR_NAME"],
                "MARKER_BEACON_FREQUENCY": row["FREQ"], "MARKER_NAVAID_ID": "*".join(filter(None, (row["NAV_ID"], row["NAV_TYPE"]))), "MARKER_SERVICE": ""}
            for row in self.source.rows("ILS_MKR")))

        def remark(row):
            column = row["REF_COL_NAME"]
            if column == "GENERAL_REMARK":
                return row["REMARK"]
            component = code(COMPONENTS, row["ILS_COMP_TYPE_CODE"], "ILS component") or "ILS"
            return f"{component} {FIELDS.get(column, column.replace('_', ' '))}:  {row['REMARK']}"

        self.insert("ils6", (system(row) | {"ILS_REMARKS": remark(row)} for row in self.source.rows("ILS_RMK")))

    # Flight service outlets

    def outlets(self):
        channels = defaultdict(list)
        for row in self.frequencies:
            if row["FACILITY_TYPE"].startswith("RCO"):
                channels[row["FACILITY"], row["FACILITY_TYPE"]].append(row["FREQ"])
        found = []
        for row in self.source.rows("COM"):
            if not row["COMM_TYPE"].startswith("RCO"):
                continue
            latitude, longitude = dms(row)
            found.append({
                "COMM_OUTLET_ID": row["COMM_LOC_ID"], "COMM_OUTLET_TYPE": row["COMM_TYPE"], "ASSOC_NAVAID_ID": row["NAV_ID"],
                "COMM_OUTLET_LATITUDE_DEGREES": latitude or 0, "COMM_OUTLET_LONGITUDE_DEGREES": longitude or 0,
                "COMM_OUTLET_CALL": title(row["COMM_OUTLET_NAME"]),
                # The app splits this into nine-character fields.
                "COMM_OUTLET_FREQS": "".join(f"{channel:9}" for channel in sorted(
                    set(channels[row["COMM_LOC_ID"], row["COMM_TYPE"]]),
                    key=lambda text: float(text.rstrip("RTX")))).rstrip(),
                "FSS_IDENT": row["FACILITY_ID"], "FSS_NAME": title(row["FACILITY_NAME"])})
        self.insert("com", found)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("source", type=Path, help="28-day subscription ZIP, extracted subscription or folder of CSV files")
    parser.add_argument("database", type=Path)
    args = parser.parse_args()
    args.database.unlink(missing_ok=True)
    with closing(sqlite3.connect(args.database)) as db:
        try:
            db.executescript((HERE / "nasr_schema.sql").read_text())
            Loader(Source(args.source), db).load()
            db.commit()
        except BaseException as error:
            args.database.unlink()  # Never leave a partial database
            if isinstance(error, KeyError):
                sys.exit(f"The FAA's CSV files have no {error}")
            raise
        for table, in db.execute("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'"):
            print(f"{table}: {db.execute(f'SELECT count(*) FROM {table}').fetchone()[0]:,} rows")


if __name__ == "__main__":
    main()
