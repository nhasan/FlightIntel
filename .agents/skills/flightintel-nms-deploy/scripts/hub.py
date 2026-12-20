#!/usr/bin/env python3
"""Inspect Hub tags by default. --publish requires a tested local image ID."""
import argparse
import json
import re
import subprocess as sp
import sys

IMAGE = "pr0t0n/nms-client-flightintel"
SOURCE = "https://github.com/nhasan/nms-client"
DIGEST = r"sha256:[a-f0-9]{64}"


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def inspect_tag(tag):
    ref = IMAGE + ":" + tag
    p = sp.run(["docker", "buildx", "imagetools", "inspect", ref], capture_output=True, text=True)
    if p.returncode:
        # Fail closed on network errors, authentication failures and ambiguous responses.
        if re.fullmatch(r"(?:ERROR:\s*)?(?:docker\.io/)?" + re.escape(ref) + r": not found", p.stderr.strip()):
            return None
        sys.exit(f"Cannot verify {ref}. Inspect it directly with docker buildx imagetools inspect.")
    match = re.search(r"^Digest:\s+(" + DIGEST + r")\s*$", p.stdout, re.M)
    require(match, "Missing top-level digest for " + ref)
    platforms = re.findall(r"^\s*Platform:\s+(\S+)", p.stdout, re.M)
    require(not platforms or "linux/amd64" in platforms, "No linux/amd64 image for " + ref)
    return match[1]


def check_candidate(image_id, revision, version):
    require(re.fullmatch(DIGEST, image_id), "Use the full tested local image ID")
    require(re.fullmatch("[a-f0-9]{40}", revision or ""), "Use the full tested Git revision")
    info = json.loads(sp.check_output(["docker", "image", "inspect", image_id]))[0]
    require(info["Id"] == image_id and (info["Os"], info["Architecture"]) == ("linux", "amd64"),
            "Unexpected local build or platform")
    for k, v in dict(source=SOURCE, revision=revision, version=version).items():
        require((info["Config"].get("Labels") or {}).get("org.opencontainers.image." + k) == v,
                "Mismatched OCI label " + k)


def push(image_id, tag):
    ref = IMAGE + ":" + tag
    sp.run(["docker", "tag", image_id, ref], check=True)
    require(sp.check_output(["docker", "image", "inspect", "-f", "{{.Id}}", ref], text=True).strip() == image_id,
            "Local tag moved during publish")
    output = sp.check_output(["docker", "push", ref], text=True)
    published = re.search(r"\bdigest:\s*(" + DIGEST + ")", output)
    require(published, "Push outcome uncertain. Inspect " + ref + " before continuing.")
    print(ref, "pushed", published[1], flush=True)
    require(inspect_tag(tag) == published[1], "Hub read-back differs for " + ref)
    return published[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("version", help="Release version without a v prefix")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--verify", metavar="DIGEST", help="Require both tags to match this Hub digest")
    mode.add_argument("--publish", metavar="IMAGE_ID", help="Push a new version and latest")
    parser.add_argument("--revision", help="Tested commit, required for --publish")
    parser.add_argument("--previous-latest", help="Expected latest digest, or absent for the first release")
    args = parser.parse_args()
    version = args.version
    require(re.fullmatch(r"\d+\.\d+\.\d+(?:-[A-Za-z0-9_.-]+)?", version), "Invalid version")
    old = inspect_tag("latest")
    existing = inspect_tag(version)
    print(IMAGE, version, existing or "absent", "latest", old or "absent", flush=True)
    if args.verify is not None:
        require(re.fullmatch(DIGEST, args.verify) and existing == old == args.verify,
                "Version and latest must both match the expected registry digest")
    elif args.publish is not None:
        check_candidate(args.publish, args.revision, version)
        require(existing is None, "Version exists. Reuse a verified release or choose a new version.")
        require(args.previous_latest == (old or "absent"), "Unexpected latest. Review current tags.")
        require(inspect_tag(version) is None, "Another publisher created the version")
        digest = push(args.publish, version)
        require(inspect_tag("latest") == old, "Latest moved. Version pushed, latest left alone.")
        require(inspect_tag(version) == digest, "Version moved. Latest left alone.")
        require(push(args.publish, "latest") == digest and inspect_tag(version) == digest,
                "Tag mismatch. Inspect both tags before any deployment.")
        print("Published and verified", IMAGE, version, "latest", digest)


if __name__ == "__main__":
    try:
        main()
    except sp.CalledProcessError as exc:
        sys.exit(f"Docker exited {exc.returncode}. Inspect remote tags before retrying.")
