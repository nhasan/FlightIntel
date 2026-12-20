#!/usr/bin/env python3
"""Read public FlightIntel responses without contacting FAA loaders."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import json
import subprocess as sp
import time
import xml.etree.ElementTree as ET


def require(ok, message):
    if not ok:
        raise ValueError(message)


def get(path):
    result = sp.check_output(["curl", "-q", "--fail", "--silent", "--show-error",
                              "--connect-timeout", "6", "--max-time", "20", "--write-out", "%{http_code}",
                              "-H", "Cache-Control: no-cache", "https://api.flightintel.com/" + path])
    require(result[-3:] == b"200", "Unexpected HTTP status from " + path)
    return result[:-3]


def notams():
    rows = json.loads(get("notams/SFO"))
    require(isinstance(rows, list) and rows and all(row.get("notamID") and row.get("text") for row in rows),
            "Expected nonempty SFO NOTAMs with IDs and text")
    print("SFO NOTAMs", len(rows))


def timestamp(value):
    parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    require(parsed.tzinfo is not None, "Load time must have an offset")
    return parsed


def days(obj):
    values = obj.get("dayCodes", [])
    require(isinstance(values, list) and all(isinstance(x, str) and x.strip() for x in values),
            "Invalid schedule day codes")
    return values


def schedules(notice):
    groups = notice.pop("schedules", [])
    require(isinstance(groups, list), "Malformed schedules")
    areas, shapes = set(), set()
    windows = 0
    for group in groups:
        require(isinstance(group, dict) and isinstance(group.get("scheduled", False), bool),
                "Invalid schedule group")
        require(isinstance(group.get("shapeIndices", []), list), "Invalid shapeIndices")
        if "areaIndex" in group:
            area = group["areaIndex"]
            require(type(area) is int and 0 <= area < len(notice.get("areas", [])) and area not in areas,
                    "Invalid or duplicated areaIndex")
            areas.add(area)
        for shape in group.get("shapeIndices", []):
            require(type(shape) is int and 0 <= shape < len(notice.get("shapes", [])) and shape not in shapes,
                    "Invalid or duplicated shape index")
            shapes.add(shape)
        times = group.get("windows", [])
        require(isinstance(times, list) and all(isinstance(w, dict) for w in times), "Malformed windows")
        require(days(group) or times or group.get("scheduled"), "Empty schedule group")
        for window in times:
            require(isinstance(window.get("separate", False), bool), "Invalid separate flag")
            fields = [window[k] for k in ("active", "expires", "dailyStart", "dailyEnd") if k in window]
            # The loader intentionally retains unsupported FAA time strings.
            require(all(isinstance(t, str) and t.strip() for t in fields), "Invalid window time type")
            require(days(window) or fields, "Empty schedule window")
        windows += len(times)
    return len(groups), windows


def tfr(args):
    paths = ["tfrs", "tfrs?include=schedules", "data/tfr_list.xml"]
    for attempt in range(3):
        with ThreadPoolExecutor(3) as pool:
            raw, opt, xml = pool.map(get, paths)
        plain, rich, root = json.loads(raw), json.loads(opt), ET.fromstring(xml)
        require(set(plain) == {"loaded", "count", "tfrs"}, "Unexpected /tfrs keys")
        require(root.tag == "TFRList", "Missing TFRList")
        loaded = timestamp(plain["loaded"])
        xml_time = timestamp(root.attrib["timestamp"])
        if plain["loaded"] == rich["loaded"] and abs((xml_time - loaded).total_seconds()) < 2:
            break
        if attempt < 2:
            time.sleep(2)
    else:
        raise ValueError("Plain, enriched and XML feeds do not share a snapshot")
    age = (datetime.now(timezone.utc) - loaded).total_seconds()
    require(-30 < age <= args.max_age, f"Check TFR freshness. Age {round(age)} seconds")
    if args.after:
        require(loaded > timestamp(args.after), "Expected a newer loader cycle")
    count = plain["count"]
    require(isinstance(plain["tfrs"], list) and count == len(plain["tfrs"]) > 0, "Invalid notice count")
    require(all("schedules" not in obj for obj in plain["tfrs"]), "Plain response exposes schedules")
    counts = [schedules(obj) for obj in rich["tfrs"]]
    require(plain == rich, "Opt-in changed legacy fields or ordering")
    groups, windows = map(sum, zip(*counts))
    if args.expect_schedules:
        require(groups > 0, "Expected opt-in schedules for this data")
    ids = [obj["notamId"] for obj in plain["tfrs"]]
    xml_ids = [obj.findtext("NID") for obj in root.findall("TFR")]
    require(len(set(ids)) == count == int(root.attrib["count"]) == len(xml_ids)
            and set(ids) == set(xml_ids), "Inconsistent TFR IDs or XML count")
    require(not root.findall(".//ScheduleGroup") and not root.findall(".//dayCode"),
            "Opt-in schedule fields leaked into legacy XML")
    print("TFR loaded", plain["loaded"], "age", round(age), "seconds, REST and XML notices", count,
          "groups", groups, "windows", windows)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--max-age", type=int, default=720, help="TFR freshness in seconds")
    parser.add_argument("--after", help="Require a load later than this ISO timestamp")
    parser.add_argument("--expect-schedules", action="store_true")
    args = parser.parse_args()
    tfr(args)
    notams()
    rows = json.loads(get("datis/KSFO"))
    require(isinstance(rows, list) and all(row.get("icaolocation") == "KSFO" for row in rows),
            "Invalid D-ATIS response")
    print("KSFO D-ATIS records", len(rows))


if __name__ == "__main__":
    try:
        main()
    except (ValueError, TypeError, AttributeError, KeyError, ET.ParseError, sp.CalledProcessError) as exc:
        raise SystemExit(f"Public check failed. {exc}") from None
