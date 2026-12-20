#!/usr/bin/env python3
"""Plan a release, or build and test one isolated local image. No push or SSH."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import subprocess as sp
import sys
import tarfile
from tempfile import TemporaryDirectory, TemporaryFile

REPO = "nms-client"
SOURCE = "https://github.com/nhasan/" + REPO
IMAGE = "pr0t0n/nms-client-flightintel"
SERVICE = "nms"


def read(*args, **kwargs):
    return sp.check_output(args, text=True, **kwargs).strip()


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def resolve(repo, ref):
    def git(*args):
        return read("git", "-C", repo, *args)

    origin = git("remote", "get-url", "origin").removesuffix(".git")
    require(origin in (SOURCE, f"git@github.com:nhasan/{REPO}", f"ssh://git@github.com/nhasan/{REPO}"),
            f"Check the checkout. Expected origin nhasan/{REPO} on GitHub.")
    commit = git("rev-parse", "--verify", "--end-of-options", ref + "^{commit}")
    require(re.fullmatch("[0-9a-f]{40}", commit), "Invalid revision")
    versions = re.findall(r'^version\s*=\s*"([^"]+)"\s*$', git("show", f"{commit}:build.gradle.kts"), re.M)
    require(len(versions) == 1, "Expected one release version in build.gradle.kts")
    version = versions[0]
    require(re.fullmatch(r"\d+\.\d+\.\d+(?:-[A-Za-z0-9_.-]+)?", version),
            "Check the project's release version and Docker tag syntax")
    if git("status", "--porcelain"):
        print("Working tree has changes. Only the selected commit is included.", file=sys.stderr)
    return commit, version


def checkout(repo, commit, dest):
    with TemporaryFile() as archive:
        sp.run(["git", "-C", repo, "archive", "--format=tar", commit],
               stdout=archive, check=True)
        archive.seek(0)
        with tarfile.open(fileobj=archive, mode="r:") as tar:
            tar.extractall(dest, filter="data")
    require(not (dest / ".gitmodules").exists(), "Check the submodule pins before building")
    require(not list(dest.rglob(".env")), "Unexpected tracked .env in build context")


def prepare(path, online):
    # Keep runtime credentials and live-test options out of the test process.
    env = {k: os.environ[k] for k in ("HOME", "PATH", "JAVA_HOME", "GRADLE_USER_HOME",
                                     "LANG", "LC_ALL", "TZ", "TMPDIR") if k in os.environ}
    flags = [] if online else ["--offline"]
    sp.run(["./gradlew", *flags, "--console=plain", "-Pnms.live=false", "test", "installDist"],
           cwd=path, env=env, check=True)


def test_image(image_id, path, version):
    jar = f"lib/{REPO}-{version}.jar"
    expected = hashlib.sha256((path / "build/install" / REPO / jar).read_bytes()).hexdigest()
    result = read("docker", "run", "--rm", "--network", "none", "--entrypoint", "/bin/sh",
                  image_id, "-ec", 'test -x "$1" && java -version && sha256sum "$2"',
                  "check", "/app/bin/" + REPO, "/app/" + jar)
    require(result.split()[0] == expected, "Installed JAR differs from the tested build")
    print("Verified JAR SHA-256", expected)


def build(path, commit, version, online):
    prepare(path, online)
    tag = f"flightintel-local/{REPO.lower()}:candidate-{commit[:12]}-{secrets.token_hex(5)}"
    labels = {"revision": commit, "source": SOURCE, "version": version}
    flags = [flag for k, v in labels.items() for flag in ("--label", f"org.opencontainers.image.{k}={v}")]
    print("Local candidate", tag, flush=True)
    sp.run(["docker", "build", "--platform", "linux/amd64", "--load",
            *flags, "--tag", tag, "."], cwd=path, check=True)
    obj = json.loads(read("docker", "image", "inspect", tag))[0]
    require((obj["Os"], obj["Architecture"]) == ("linux", "amd64"), "Wrong image platform")
    for key, value in labels.items():
        require(obj["Config"]["Labels"].get("org.opencontainers.image." + key) == value,
                "Unexpected OCI label " + key)
    image_id = obj["Id"]
    test_image(image_id, path, version)
    require(read("docker", "image", "inspect", "--format", "{{.Id}}", tag) == image_id,
            "Local candidate moved during testing")
    print(json.dumps(dict(candidate=tag, image_id=image_id, revision=commit,
                          version=version, repository=IMAGE, service=SERVICE)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, help="Backend checkout, by default a sibling of the current Git repository")
    parser.add_argument("--ref", default="HEAD", help="Local Git revision to resolve")
    parser.add_argument("--build", action="store_true", help="Build and test a temporary local tag")
    parser.add_argument("--online", action="store_true", help="Allow Gradle dependency downloads")
    args = parser.parse_args()
    repo = args.repo or Path(read("git", "rev-parse", "--show-toplevel")).parent / REPO
    repo = repo.expanduser().resolve()
    commit, version = resolve(repo, args.ref)
    print(f"{SOURCE} @ {commit}\n{IMAGE}:{version} linux/amd64 -> {SERVICE}", flush=True)
    if args.build:
        with TemporaryDirectory(prefix=REPO.lower() + "-build-") as tmp:
            path = Path(tmp)
            checkout(repo, commit, path)
            build(path, commit, version, args.online)


if __name__ == "__main__":
    try:
        main()
    except sp.CalledProcessError as exc:
        sys.exit(f"{exc.cmd[0]} failed with status {exc.returncode}. Do not publish this build.")
