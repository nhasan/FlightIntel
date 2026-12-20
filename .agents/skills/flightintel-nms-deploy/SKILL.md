---
name: flightintel-nms-deploy
description: Build, test, publish to Docker Hub, deploy, verify or roll back the FlightIntel FAA NMS NOTAM loader from nhasan/nms-client. Use for pr0t0n/nms-client-flightintel and the nms Compose service, including production sync timing and NOTAM checks.
---

# FlightIntel NMS deployment

Use the requested phases only. Building is local. Publishing changes Docker Hub. Deployment changes the running service on `api.flightintel.com`. Confirm the requested target and authorization from the conversation immediately before each external action. A request to build or push does not authorize a server update.

## Select and test a release

- Source is [nhasan/nms-client](https://github.com/nhasan/nms-client), normally checked out alongside FlightIntel at `../nms-client`. Check Git status, branch, relevant diffs and upstream refs. Resolve the intended commit, including a named feature branch when requested. Fetch a fresh ref when needed. The default branch is `main`. The helper uses the local ref as given.
- Run these Bash commands in the FlightIntel checkout. Set `ref` to the selected revision and adjust `repo` if the backend checkout is elsewhere. Preview the commit and version before using `--build`. The plan reads local Git only.

```bash
root="$(git rev-parse --show-toplevel)"
skill="$root/.agents/skills/flightintel-nms-deploy"
repo="$root/../nms-client"
revision=$(git -C "$repo" rev-parse --verify --end-of-options "${ref:?select a release ref}^{commit}")
python3 -I "$skill/scripts/build.py" --repo "$repo" --ref "$revision"
```

Run the local tests and Docker build when requested.

```bash
python3 -I "$skill/scripts/build.py" --repo "$repo" --ref "$revision" --build
```

- The helper exports only committed files to a private temporary directory. Address any requested uncommitted changes before selecting the revision. The stack's `nms-client/deploy/build.sh` resets its build checkout to `origin/HEAD`. Avoid using it on a working tree or a non-default release ref.
- Use the version in `build.gradle.kts` and a JDK 21 toolchain. The helper runs `test installDist` offline, forces `nms.live=false` and checks the launcher and JAR checksum inside the isolated image. Add `--online` only to download missing dependencies. Build tests need neither NMS credentials nor an FAA request.
- A passing build prints JSON with the temporary `candidate` tag, tested `image_id`, `version` and `revision`. Keep those values together. The image targets `linux/amd64` and includes OCI source, version and revision labels. A failed check disqualifies that candidate.
- For a build-only task report the checks, commit, version and local tag. For an existing release, reuse the verified published image.

## Release and verification

- For publication and deployment follow [the release steps](references/release.md). They include digest checks, service-specific readiness and rollback. The target is `pr0t0n/nms-client-flightintel` and only Compose service `nms`.
- For a status request run `bash "$skill/scripts/remote.sh" status` and `python3 -I "$skill/scripts/verify.py"`. They read the existing service and FlightIntel responses. For Hub tags run `python3 -I "$skill/scripts/hub.py" "$version"`.
- Startup runs a sync immediately. Apply the [NMS timing checks](references/release.md#nms-restart-window) before activation and rollback. Use the normal scheduled sync to verify deployment. Avoid `--once`, live staging tests and duplicate loaders.
- Report which phases ran, the commit, version, verified Hub digest when applicable, service health, prior server image ID for recovery and anything unresolved. Keep credentials, raw environment, rendered Compose config and unfiltered production logs private.
