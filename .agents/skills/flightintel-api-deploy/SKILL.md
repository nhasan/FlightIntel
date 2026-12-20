---
name: flightintel-api-deploy
description: Build, test, publish to Docker Hub, deploy, verify or roll back the FlightIntel Node.js REST API for NOTAMs, D-ATIS and TFRs from nhasan/FlightIntel-api. Use for pr0t0n/flightintel-api and the flightintel-api Compose service, including compatibility checks for the TFR endpoints.
---

# FlightIntel API deployment

Use the requested phases only. Building is local. Publishing changes Docker Hub. Deployment changes the running service on `api.flightintel.com`. Confirm the requested target and authorization from the conversation immediately before each external action. A request to build or push does not authorize a server update.

## Select and test a release

- Source is [nhasan/FlightIntel-api](https://github.com/nhasan/FlightIntel-api), normally checked out alongside FlightIntel at `../FlightIntel-api`. Check Git status, branch, relevant diffs and upstream refs. Resolve the intended commit, including a named feature branch when requested. Fetch a fresh ref when needed. The default branch is `main`. The helper uses the local ref as given.
- Run these Bash commands in the FlightIntel checkout. Set `ref` to the selected revision and adjust `repo` if the backend checkout is elsewhere. Preview the commit and version before using `--build`. The plan reads local Git only.

```bash
root="$(git rev-parse --show-toplevel)"
skill="$root/.agents/skills/flightintel-api-deploy"
repo="$root/../FlightIntel-api"
revision=$(git -C "$repo" rev-parse --verify --end-of-options "${ref:?select a release ref}^{commit}")
python3 -I "$skill/scripts/build.py" --repo "$repo" --ref "$revision"
```

Run the local tests and Docker build when requested.

```bash
python3 -I "$skill/scripts/build.py" --repo "$repo" --ref "$revision" --build
```

- The helper exports only committed files to a private temporary directory. Address any requested uncommitted changes before selecting the revision. The stack's `nms-client/deploy/build.sh` resets its build checkout to `origin/HEAD`. Avoid using it on a working tree or a non-default release ref.
- Get the version from `package.json`. The Dockerfile uses Node Alpine and `npm ci --omit=dev`. The helper verifies the image's JavaScript and package files, checks syntax and runs `npm test` inside it with runtime networking disabled. Include old-schema and opt-in schedule tests for TFR changes.
- A passing build prints JSON with the temporary `candidate` tag, tested `image_id`, `version` and `revision`. Keep those values together. The image targets `linux/amd64` and includes OCI source, version and revision labels. A failed check disqualifies that candidate.
- For a build-only task report the checks, commit, version and local tag. For an existing release, reuse the verified published image.

## Release and verification

- For publication and deployment follow [the release steps](references/release.md). They include digest checks, service-specific readiness and rollback. The target is `pr0t0n/flightintel-api` and only Compose service `flightintel-api`.
- For a status request run `bash "$skill/scripts/remote.sh" status` and `python3 -I "$skill/scripts/verify.py"`. They read the existing service and FlightIntel responses. For Hub tags run `python3 -I "$skill/scripts/hub.py" "$version"`.
- Verify NOTAMs, D-ATIS, plain and opt-in TFRs. In a coordinated upgrade, deploy a backward-compatible API before the loaders. Test with the existing schema. Keep plain `/tfrs` readable for older Android clients.
- Report which phases ran, the commit, version, verified Hub digest when applicable, service health, prior server image ID for recovery and anything unresolved. Keep credentials, raw environment, rendered Compose config and unfiltered production logs private.
