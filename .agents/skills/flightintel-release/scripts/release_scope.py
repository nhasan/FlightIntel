"""Read two FlightIntel revisions without checking them out or contacting Play."""
import argparse
import re
import signal
import subprocess
import sys


def git(*args):
    result = subprocess.run(["git", *args], text=True, capture_output=True)
    if result.returncode:
        sys.exit(result.stderr.strip() or "Git failed. Check the supplied revisions.")
    return result.stdout.strip()


def revision(ref):
    sha = git("rev-parse", "--verify", "--end-of-options", ref + "^{commit}")
    build = git("show", sha + ":build.gradle.kts")
    if not re.search(r'^\s*applicationId\s*=\s*"com\.nadmm\.airports"', build, re.M):
        sys.exit(f"{ref} is not a FlightIntel Android build.")
    name = re.search(r'^\s*versionName\s*=\s*"(\d{2}\.\d{2}\.\d{2})"', build, re.M)
    code = re.search(r'^\s*versionCode\s*=\s*(\d+)\s*$', build, re.M)
    if not name or not code or name[1].replace(".", "") != code[1]:
        sys.exit(f"Review the version name and code at {ref}.")
    return sha, name[1], int(code[1])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("previous", help="Previous confirmed production tag, e.g. v26.12.05")
    parser.add_argument("target", help="Candidate commit or shipped tag, e.g. v26.12.06")
    args = parser.parse_args()
    if not re.fullmatch(r"v\d{2}\.\d{2}\.\d{2}", args.previous):
        parser.error("Specify the previous production tag as vYY.MM.xx.")
    base, old, old_code = revision("refs/tags/" + args.previous)
    target, new, new_code = revision(args.target)
    if args.previous != "v" + old:
        sys.exit("Previous tag differs from its Gradle version.")
    if git("merge-base", base, target) != base or target == base:
        sys.exit("The target must be a descendant of the previous production commit.")
    print(f"{old} ({old_code}) {base} -> {new} ({new_code}) {target}")
    if new_code <= old_code:
        print("Candidate still needs a version bump before upload.")
    print("Local history only. Confirm Play status and code availability separately.")
    span = base + ".." + target
    history = ("log", "--reverse", "--format=%h %s")
    first_parent = git(*history, "--first-parent", span)
    print("\nFirst-parent changes")
    print(first_parent)

    # A release merge puts the development PRs on its second parent's history.
    listed = set(first_parent.splitlines())
    merges = git(*history, "--topo-order", "--merges", span)
    nested = [line for line in merges.splitlines() if line not in listed]
    if nested:
        print("\nAdditional merges, including development PRs")
        print("\n".join(nested))
    print("\nChanged files")
    print(git("diff", "--name-status", base, target))


if __name__ == "__main__":
    signal.signal(signal.SIGPIPE, signal.SIG_DFL)
    main()
