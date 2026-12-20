# Release FlightIntel-api

Use only the phases requested for `pr0t0n/flightintel-api`. Set `skill` to this skill's directory. Keep the exact `version` and `revision` from the selected build or existing release. Use the configured Docker login and SSH identity. Keep runtime secrets in their existing server files. Run each step separately and resolve failures before proceeding.

## Publish to Docker Hub

1. Inspect the registry and any existing local release tags. Use the full tested local `image_id` from the passing build. Keep unrelated local images reachable before moving tags.

```bash
python3 -I "$skill/scripts/hub.py" "$version"
docker image ls --no-trunc "pr0t0n/flightintel-api"
```

2. Record the current `latest` digest as `previous_latest` (`absent` for a first release). Compare the release to the requested commit and currently deployed version. A newly built index digest can differ because of provenance metadata. If the version exists, verify its provenance and reuse it when appropriate. Resolve a version collision in source before publishing a different release. Avoid moving `latest` backwards inadvertently.
3. With publication authorized, the command below pushes the new version, verifies the registry digest, rechecks the prior `latest`, then pushes and verifies `latest`. It does not deploy, merge branches or edit repository metadata.

```bash
python3 -I "$skill/scripts/hub.py" "$version" --publish "$image_id" \
  --revision "$revision" --previous-latest "$previous_latest"
```

4. Record the resulting registry digest as `digest`. If a push or verification fails, inspect both tags before doing anything else. A version may have landed by itself. For a partial push, verify that the published version matches the tested image and the prior `latest` is still current before completing only the missing step within scope. Never blindly retry a write.

## Check the running stack

```bash
bash "$skill/scripts/remote.sh" status
python3 -I "$skill/scripts/verify.py"
```

The SSH wrapper runs the bundled helper from `~/sw/containers` on `api.flightintel.com` with host key checking. It writes no script to the server. Record the full service container ID as `current`, its **server image ID** as `previous_image`, the registry digest, peer container IDs and baseline response. If the approved digest is already running and healthy, skip staging and activation. Investigate existing failures separately. Preserve the working Compose project and configuration. The stack-wide `deploy.sh` also manages unrelated services and settings.

Retain the production `/app/config` bind mount. For an API and database change, verify the candidate with the existing schema first. The API must handle missing or null schedule data. Use the repository's isolated tests. If a live preflight is part of the authorized rollout, use only the read-only API role and GET requests on an internal listener. Keep ports unpublished and production settings mounted read-only.

## Deploy an approved release

1. For the normal version plus `latest` release, check both tags against the approved registry digest. Host and workstation image IDs can differ. For an explicitly requested older release, run `hub.py "$version"` in read-only mode instead of `--verify`, compare its version digest to the approved digest and keep Hub `latest` unchanged.
2. With deployment authorized, stage only `pr0t0n/flightintel-api:$version` on the server. Staging verifies the digest, `linux/amd64` platform, version, source and revision labels without a restart. The staging helper requires these labels. With an older unlabelled image, verify the existing deployment by digest or recover via a known local rollback image. A retained rollback needs no OCI labels.

```bash
python3 -I "$skill/scripts/hub.py" "$version" --verify "$digest"
release=(--current "$current" --version "$version" --digest "$digest" --revision "$revision")
bash "$skill/scripts/remote.sh" stage "${release[@]}"
```

3. Check compatibility with the currently running loaders and compare the staged digest and revision. If the approved image already runs, skip activation and check health. Otherwise run the following once.

```bash
bash "$skill/scripts/remote.sh" activate "${release[@]}"
```

The helper checks the current container and effective settings, retains the old image under a local `rollback-` tag, then points the server's local `latest` at the verified image. It runs only `docker compose up -d --no-deps --no-build --pull never flightintel-api`. Check the resulting server image ID against the staged ID. On a timeout or failure, inspect actual state before further writes.

## Verify service health

Repeat the status and public checks after startup. Confirm the expected image digest, revision, running state, stable restart count and unchanged peer IDs. The status probe checks the in-container listener using its configured port. If still starting, retry read-only checks for up to 30 seconds. The public check covers `/notams/SFO`, `/datis/KSFO`, both TFR endpoints and the public XML. An empty D-ATIS list can be valid. Compare against baseline. Plain `/tfrs` must keep the same notices, order and legacy fields as `/tfrs?include=schedules` after removing opt-in schedules. For a known enriched snapshot add `--expect-schedules`. Before a schema change the same check permits a response with no schedules.

## Recover

When rollback is authorized and compatible with the current database, use the **new** full container ID from a fresh status check as `current` and the **previous** server image ID recorded before activation as `previous_image`. Verify the previous API remains compatible with any newly written loader rows. Keep the production configuration mounted.

```bash
bash "$skill/scripts/remote.sh" rollback --current "$current" --restore "$previous_image"
```

Verify the previous ID is running and repeat the same service checks. Recovery here changes only the service and local server image tag. It leaves Docker Hub, schema, data and configuration intact. A future pull can replace the local rollback. If the container is missing, configuration changed or the rollback tag is absent, inspect the actual Compose and image state before manual recovery. Stop after a failed recovery attempt and report the evidence.
