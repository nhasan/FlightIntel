#!/usr/bin/env python3
"""Run over SSH in the FlightIntel Compose directory. Default action is read-only."""
import argparse
import json
from pathlib import Path
import re
import subprocess as sp
import sys
from datetime import datetime

IMAGE = "pr0t0n/nms-client-flightintel"
SOURCE = "https://github.com/nhasan/nms-client"
SERVICE = "nms"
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


def utc_seconds(value):
    return datetime.fromisoformat(value.replace("Z", "+00:00")).timestamp()


def nms_window(c, changing=False, after_stop=False):
    # The JVM syncs immediately on startup. last_poll is the START of the last
    # successful operation. Use its completion log as a conservative lower bound.
    db = docker("exec", "postgres", "psql", "-XAt", "-U", "postgres", "-d", "postgres",
                "-v", "ON_ERROR_STOP=1", "-c",
                "SELECT extract(epoch FROM now()),extract(epoch FROM last_poll),"
                "extract(epoch FROM last_full_load),extract(epoch FROM last_full_load_attempt),"
                "(SELECT count(*) FROM notams) FROM nms_sync_state WHERE id=1")
    require(len(db.split("|")) == 5 and all(db.split("|")), "Review incomplete NMS state before any restart")
    now, poll, full, attempt, count = map(float, db.split("|"))
    print("NOTAMs", int(count), "seconds since last poll, full load, full attempt",
          round(now - poll), round(now - full), round(now - attempt))
    cfg = environment(c["Config"])
    period = max(3, int(cfg.get("NMS_POLL_MINUTES") or 5)) * 60
    log = sp.check_output(["docker", "logs", "--timestamps", "--since", "30m", "--tail", "3000", SERVICE],
                          stderr=sp.STDOUT, text=True)
    state = c["State"]
    started = utc_seconds(state["StartedAt"])
    completed = errors = activity = limited = 0
    for line in log.splitlines():
        if not re.match(r"^\d{4}-\d\d-\d\dT\S+Z ", line):
            continue
        stamp = utc_seconds(line.split()[0])
        if re.search(r"Syncer\s*-\s*(Changes since|Full load)", line):
            completed = max(completed, stamp)
        if re.search(r"Sync failed|NMS request failed|trying again|retry|NMS answered|"
                     r"NmsClient|NMS token|Full load is at|/nmsapi/|Starting with ", line, re.I):
            activity = max(activity, stamp)
        if re.search(r"(?:HTTP(?: status)?|answered)[ :=]+429\b|429 Too Many Requests", line, re.I):
            limited = max(limited, stamp)
        if re.search(r"Sync failed|request failed|trying again|retry", line, re.I):
            errors = max(errors, stamp)
    age = now - completed
    reliable = count > 0 and 0 < full <= poll and 0 < attempt <= full
    healthy = (reliable and state["Running"] and completed >= max(started, poll - 1)
               and -1 <= age <= period + 120 and max(errors, limited) < completed)
    ok = healthy and activity < completed and now - poll >= 180 and 180 <= age < period - 30
    stopped = (state["Status"] == "exited" and not state["Running"]
               and now - utc_seconds(state["FinishedAt"]) >= 180)
    recovery = (stopped and reliable and now - max(poll, activity, errors, completed) >= 180
                and not limited)
    print("Healthy", healthy, "last completion age", round(age) if completed else "unknown", "recent errors", bool(errors),
          "recent 429", bool(limited), "normal restart window", ok, "stopped recovery window", recovery,
          flush=True)
    if changing:
        require(recovery if after_stop else ok,
                "Unsafe or uncertain NMS restart window. Inspect recent activity and rate limits.")
    elif state["Running"]:
        require(healthy, "No confirmed healthy NMS sync in the current run. Check attempts before recovery.")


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


def activate(c, target, after_stop):
    old = c["Image"]
    require(old != target, "Target image already in use")
    backup = alias(old)
    saved = docker("image", "ls", "--no-trunc", "--quiet", backup)
    require(not saved or saved == old, "Rollback tag refers to a different image")
    current = container()
    require((current["Id"], current["Image"]) == (c["Id"], old), "Container changed during preparation")
    stack(current)
    nms_window(current, changing=True, after_stop=after_stop)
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
    parser.add_argument("--after-stop", action="store_true", help="Only for a verified stopped recovery window")
    args = parser.parse_args()
    require(Path.cwd() == (Path.home() / "sw/containers").resolve(), "Run from ~/sw/containers on the server")
    c = container()
    report(c)
    stack(c)
    if args.action == "status":
        nms_window(c)
        return
    require(args.current == c["Id"], "Unexpected current container. Refresh status and investigate.")
    if args.action == "rollback":
        require(image(alias(args.restore))["Id"] == args.restore, "Rollback image has changed")
        activate(c, args.restore, args.after_stop)
    else:
        target = candidate(args)
        if args.action == "activate":
            activate(c, target, args.after_stop)


if __name__ == "__main__":
    try:
        main()
    except (sp.CalledProcessError, ValueError, KeyError, TypeError, IndexError):
        sys.exit("Server check or command failed. Inspect current state before retrying or rolling back.")
