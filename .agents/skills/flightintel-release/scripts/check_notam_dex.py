"""Check the release DEX for the model that Gson populates by reflection."""
import argparse
from pathlib import Path
import re
import subprocess
import tempfile
from zipfile import ZipFile


def check_model(block, expected):
    header, _, body = block.partition("Instance fields")
    fields, _, methods = body.partition("Direct methods")
    if "ABSTRACT" in header or not re.search(r"name\s*:\s*'<init>'\s+type\s*:\s*'\(\)V'", methods):
        raise SystemExit("Notam must be concrete with a no-argument constructor.")
    missing = expected - set(re.findall(r"name\s*:\s*'(\w+)'", fields))
    if missing:
        raise SystemExit("Notam fields missing or renamed: " + ", ".join(sorted(missing)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("artifact", type=Path)
    parser.add_argument("--dexdump", default="dexdump", help="Path to Android SDK build-tools dexdump")
    args = parser.parse_args()
    model = Path("src/main/java/com/nadmm/airports/notams/Notam.kt")
    expected = set(re.findall(r"^\s*var\s+(\w+)", model.read_text(), re.M))
    if not {"notamID", "text", "effectiveStart"} <= expected:
        raise SystemExit("Review the source model before running this check.")
    with ZipFile(args.artifact) as archive, tempfile.TemporaryDirectory() as tmp:
        for member in archive.namelist():
            if not re.fullmatch(r"(?:base/dex/)?classes\d*\.dex", member):
                continue
            dex = Path(tmp) / "classes.dex"
            dex.write_bytes(archive.read(member))
            dump = subprocess.check_output([args.dexdump, str(dex)]).decode(errors="replace")
            for block in dump.split("\nClass #"):
                if re.search(r"Class descriptor\s*:\s*'Lcom/nadmm/airports/notams/Notam;'", block):
                    check_model(block, expected)
                    print(f"{member}: Notam constructor and all {len(expected)} field names present.")
                    return
    raise SystemExit("Missing or renamed Notam model. Verify @Keep and the release build.")


if __name__ == "__main__":
    main()
