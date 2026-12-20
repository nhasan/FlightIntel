#!/usr/bin/env python3
"""Read public FlightIntel responses without contacting FAA loaders."""
import argparse
import json
import subprocess as sp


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


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.parse_args()
    notams()


if __name__ == "__main__":
    try:
        main()
    except (ValueError, TypeError, AttributeError, KeyError, sp.CalledProcessError) as exc:
        raise SystemExit(f"Public check failed. {exc}") from None
