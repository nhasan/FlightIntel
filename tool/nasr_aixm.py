#/*
# * FlightIntel for Pilots
# *
# * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

"""Read only boundary ARTCCs and published navaid classes from the FAA's AIXM 5.1 supplement."""

import io
import re
import sys
import zipfile
from urllib.parse import unquote
from xml.etree import ElementTree as ET

FOLDER = "Additional_Data/AIXM/AIXM_5.1/XML-Subscriber-Files"
FAA = "{http://www.faa.gov/aixm5.1}"
AIXM = "{http://www.aixm.aero/schema/5.1}"
APT = "{http://www.faa.gov/aixm5.1/apt}"
NAV = "{http://www.faa.gov/aixm5.1/nav}"
GML_ID = "{http://www.opengis.net/gml/3.2}id"
HREF = "{http://www.w3.org/1999/xlink}href"


def members(base, product, effective):
    """Use the same subscription as the CSV loader. Never consult an old extraction beside a ZIP."""
    path = f"{FOLDER}/{product}_AIXM.zip"
    if base.is_file():
        with zipfile.ZipFile(base) as subscription:
            count = subscription.namelist().count(path)
            if count > 1:
                raise ValueError(f"Duplicate {path} in {base}")
            archive = io.BytesIO(subscription.read(path)) if count else None
    else:
        archive = base / path if (base / path).is_file() else None
    if archive is None:
        print(f"Missing {path} in {base}. Only CSV values are available.", file=sys.stderr)
        return

    filename = f"{product}_AIXM.xml"
    with zipfile.ZipFile(archive) as inner:
        if inner.namelist().count(filename) != 1:
            raise ValueError(f"Expected one {filename} in {path}")
        with inner.open(filename) as stream:
            events = ET.iterparse(stream, events=("start", "end"))
            _, root = next(events)
            if (root.tag != FAA + "SubscriberFile" or root.get("SubscriberFileType") != product
                    or root.get("AIXMVersion") != "AIXM5.1"):
                raise ValueError(f"Unexpected subscriber file in {filename}")
            if root.get("validFrom", "").split("T")[0] != effective:
                raise ValueError(f"{filename} is not effective {effective} like the CSV archive")
            # APT alone expands to over 700 MB. Release each member, including its parent reference.
            for event, node in events:
                if event == "end" and node.tag == FAA + "Member":
                    yield from node
                    root.clear()


def unique(index, key, value):
    """An ambiguous key must stay unresolved, even if another record follows."""
    if key:
        index[key] = None if key in index else value


def boundary_centers(features):
    """Join FAA units to airport site numbers by the referenced GML ID, in either file order."""
    sites, units = {}, {}
    for feature in features:
        if feature.tag == AIXM + "AirportHeliport":
            number = feature.findtext(f".//{APT}airportSiteNumber", "").strip()
            unique(sites, feature.get(GML_ID), number)
        elif feature.tag == AIXM + "Unit":
            for unit in feature.iter(AIXM + "UnitTimeSlice"):
                if unit.findtext(AIXM + "type") != "ARTCC":
                    continue
                # The responsible unit is a different record. Its ID and name come from CSV.
                if not any(note.text == "UNIT IS FOR BOUNDARY ARTCC" for note in unit.iter(AIXM + "note")):
                    continue
                link = unit.find(AIXM + "airportLocation")
                if link is None:
                    continue
                href = unquote(link.get(HREF, ""))
                if not href.startswith("#"):
                    continue  # A GML ID is only unique within this document.
                ref = re.search(r"""AirportHeliport\[\s*@gml:id\s*=\s*['"]([^'"]+)['"]\s*\]$""", href)
                airport = ref[1] if ref else href[1:]
                code = unit.findtext(AIXM + "designator", "").strip()
                name = unit.findtext(AIXM + "name", "").strip()
                unique(units, airport, (code, name) if code and name else None)
    centers = {}
    for airport, number in sites.items():
        unique(centers, number, units.get(airport))
    return centers


def navaid_classes(features):
    """Match the raw name too. The FAA reuses some designators even within a navaid type."""
    classes = {}
    for feature in features:
        if feature.tag != AIXM + "Navaid":
            continue
        for aid in feature.iter(AIXM + "NavaidTimeSlice"):
            extra = aid.find(f"{AIXM}extension/{NAV}NavaidExtension")
            if extra is None or extra.findtext(NAV + "navaidStatus", "").strip().upper() == "DECOMMISSIONED":
                continue
            kind = aid.findtext(AIXM + "type", "").strip()
            if kind.startswith("OTHER:"):
                kind = kind.removeprefix("OTHER:").replace("_", " ")
            else:
                kind = kind.replace("_", "/")
            key = aid.findtext(AIXM + "designator", "").strip(), kind, aid.findtext(AIXM + "name", "").strip()
            if all(key):
                unique(classes, key, extra.findtext(NAV + "navaidClass", "").strip())
    return classes
