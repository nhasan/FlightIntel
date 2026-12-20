#!/usr/bin/env python3
"""Run over SSH in the FlightIntel Compose directory. Default action is read-only."""
import argparse
import json
from pathlib import Path
import re
import subprocess as sp
import sys

IMAGE = "pr0t0n/tfr-client-flightintel"
SOURCE = "https://github.com/nhasan/tfr-client"
SERVICE = "tfr"
SHA = r"sha256:[a-f0-9]{64}"
LATEST = IMAGE + ":latest"


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def docker(*args):
    # Never echo rendered Compose config, raw environment, application logs or credentials.
    return sp.check_output(["docker", *args], stderr=sp.PIPE, text=True).strip()


def image(ref):
    return json.loads(docker("image", "inspect", ref))[0]


def container():
    return json.loads(docker("container", "inspect", SERVICE))[0]


def environment(config):
    return dict(pair.split("=", 1) for pair in config.get("Env") or [])


def stack(c):
    conf = json.loads(docker("compose", "config", "--format", "json"))
    s = conf["services"][SERVICE]
    cfg = c["Config"]
    labels = cfg["Labels"]
    require(labels["com.docker.compose.service"] == SERVICE
            and labels["com.docker.compose.project"] == conf["name"] == "containers"
            and Path(labels["com.docker.compose.project.working_dir"]).resolve() == Path.cwd()
            and s["container_name"] == SERVICE and s["image"] in (IMAGE, LATEST)
            and cfg["Image"] in (IMAGE, LATEST), "Unexpected Compose project, image or target")
    base = image(c["Image"])["Config"]
    mounts = {(v["Source"], v["Destination"], v["RW"]) for v in c["Mounts"]}
    wanted = {(v["source"], v["target"], not v.get("read_only", False)) for v in s.get("volumes", [])}
    # Compose renders omitted command and entrypoint overrides as null.
    # An explicit empty list, however, clears the image default.
    def matches(field, override):
        expected = s.get(override)
        if expected is None:
            expected = base.get(field)
        return (cfg.get(field) or []) == (expected or [])

    checks = {
        "mounts": mounts == wanted,
        "user": cfg["User"] == s.get("user", base["User"]),
        "environment": environment(cfg) == {**environment(base), **s.get("environment", {})},
        "command": matches("Cmd", "command"),
        "entrypoint": matches("Entrypoint", "entrypoint"),
        "restart": c["HostConfig"]["RestartPolicy"]["Name"] == s["restart"],
        "networks": set(c["NetworkSettings"]["Networks"]) == set(s["networks"]) == {"flightintel-net"},
    }
    changed = [name for name, ok in checks.items() if not ok]
    require(not changed, "Check effective settings for " + ", ".join(changed))


def report(c):
    im = image(c["Image"])
    labels = im["Config"].get("Labels") or {}
    print("service", SERVICE, "container", c["Id"], "image", c["Image"])
    print("state", c["State"]["Status"], "started", c["State"]["StartedAt"], "restarts", c["RestartCount"])
    print("version", labels.get("org.opencontainers.image.version", "unlabelled"),
          "revision", labels.get("org.opencontainers.image.revision", "unlabelled"))
    print("digests", [d for d in im.get("RepoDigests") or [] if d.startswith(IMAGE + "@")])
    print(docker("compose", "ps", "--all", "--format", "{{.Service}} {{.ID}} {{.State}}"), flush=True)


def tfr_status():
    result = docker("exec", "postgres", "psql", "-XAt", "-U", "postgres", "-d", "postgres",
                    "-v", "ON_ERROR_STOP=1", "-c",
                    "SELECT last_load, count, (SELECT count(*) FROM tfrs), "
                    "(SELECT count(*) FROM tfrs WHERE data ? 'schedules') "
                    "FROM tfr_sync_state WHERE id=1")
    print("TFR load, reported, stored, leaked schedules", result)
    control = docker("exec", SERVICE, "cat", "/app/data/tfr_control.txt")
    require(re.fullmatch(r"Loaded \d+ TFRs", control), "Unexpected legacy control file")
    print("Control", control)
    log = sp.check_output(["docker", "logs", "--since", "20m", "--tail", "3000", SERVICE],
                          stderr=sp.STDOUT, text=True)
    events = re.findall(r"Loaded \d+ TFRs, \d+ failed|Load failed:|Starting with ", log)
    print("Recent loader outcomes", events[-2:])
    counts = result.split("|")
    require(len(counts) == 4 and counts[1] == counts[2] == control.split()[1]
            and counts[3] == "0" and int(counts[1]) > 0, "Check the TFR database and legacy files")
    require(events and events[-1] == f"Loaded {counts[1]} TFRs, 0 failed", "Check latest TFR loader cycle")


def candidate(args):
    require(re.fullmatch(r"\d+\.\d+\.\d+(?:-[A-Za-z0-9_.-]+)?", args.version or "")
            and re.fullmatch(SHA, args.digest or "") and re.fullmatch("[a-f0-9]{40}", args.revision or ""),
            "Supply --version, --digest and --revision from the verified release")
    ref = IMAGE + ":" + args.version
    if args.action == "stage":
        docker("pull", "--platform", "linux/amd64", ref)
    im = image(ref)
    require(IMAGE + "@" + args.digest in (im.get("RepoDigests") or [])
            and image(IMAGE + "@" + args.digest)["Id"] == im["Id"]
            and (im["Os"], im["Architecture"]) == ("linux", "amd64"),
            "Server image does not match the approved digest or platform")
    for k, v in dict(source=SOURCE, revision=args.revision, version=args.version).items():
        require((im["Config"].get("Labels") or {}).get("org.opencontainers.image." + k) == v,
                "Unexpected OCI label " + k)
    print("Verified candidate", im["Id"], args.digest, flush=True)
    return im["Id"]


def alias(image_id):
    require(re.fullmatch(SHA, image_id or ""), "Expected full server image ID")
    return IMAGE + ":rollback-" + image_id[7:19]


def activate(c, target):
    old = c["Image"]
    require(old != target, "Target image already in use")
    backup = alias(old)
    saved = docker("image", "ls", "--no-trunc", "--quiet", backup)
    require(not saved or saved == old, "Rollback tag refers to a different image")
    current = container()
    require((current["Id"], current["Image"]) == (c["Id"], old), "Container changed during preparation")
    stack(current)
    if not saved:
        docker("image", "tag", old, backup)
    require(image(backup)["Id"] == old, "Rollback tag verification failed")
    print("Retained", backup, "restore with --restore", old, flush=True)
    fresh = container()
    require(fresh["Id"] == current["Id"] and fresh["State"]["StartedAt"] == current["State"]["StartedAt"]
            and fresh["State"]["Status"] == current["State"]["Status"], "Container state changed")
    docker("image", "tag", target, LATEST)
    require(image(LATEST)["Id"] == target, "Local latest moved")
    docker("compose", "up", "-d", "--no-deps", "--no-build", "--pull", "never", SERVICE)
    new = container()
    report(new)
    require(new["Image"] == target and new["State"]["Running"], "Inspect service and consider rollback")
    stack(new)
    print("Container switched. Complete application and public checks before declaring success.")


def main():
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("action", nargs="?", default="status", choices=("status", "stage", "activate", "rollback"))
    parser.add_argument("--current", help="Full container ID from status")
    parser.add_argument("--version")
    parser.add_argument("--digest", help="Verified Hub manifest digest")
    parser.add_argument("--revision", help="Full Git commit")
    parser.add_argument("--restore", help="Full prior server image ID, for rollback")
    args = parser.parse_args()
    require(Path.cwd() == (Path.home() / "sw/containers").resolve(), "Run from ~/sw/containers on the server")
    c = container()
    report(c)
    stack(c)
    if args.action == "status":
        tfr_status()
        return
    require(args.current == c["Id"], "Unexpected current container. Refresh status and investigate.")
    if args.action == "rollback":
        require(image(alias(args.restore))["Id"] == args.restore, "Rollback image has changed")
        activate(c, args.restore)
    else:
        target = candidate(args)
        if args.action == "activate":
            activate(c, target)


if __name__ == "__main__":
    try:
        main()
    except (sp.CalledProcessError, ValueError, KeyError, TypeError, IndexError):
        sys.exit("Server check or command failed. Inspect current state before retrying or rolling back.")
