# Release nms-client

Use only the phases requested for `pr0t0n/nms-client-flightintel`. Set `skill` to this skill's directory. Keep the exact `version` and `revision` from the selected build or existing release. Use the configured Docker login and SSH identity. Keep runtime secrets in their existing server files. Run each step separately and resolve failures before proceeding.

## Publish to Docker Hub

1. Inspect the registry and any existing local release tags. Use the full tested local `image_id` from the passing build. Keep unrelated local images reachable before moving tags.

```bash
python3 -I "$skill/scripts/hub.py" "$version"
docker image ls --no-trunc "pr0t0n/nms-client-flightintel"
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

## NMS restart window

The loader calls the FAA immediately on startup. Check the production request history, including any manual pulls or failed attempts. Allow at most one change pull in three minutes and one bulk load in 24 hours. Treat a failed bulk attempt conservatively. Retain `nms_sync_state`, including `last_poll`, `last_full_load` and `last_full_load_attempt`. These are start times. A failed change pull can leave `last_poll` unchanged.

The helper checks the last completed sync, current poll interval, database activity and recent errors. At the default five-minute cadence it permits activation when the last sync completed at least 180 seconds ago and there is still a 30-second margin before the next scheduled poll. It reports and exits if timing is uncertain. Recheck status at the next safe point. With a shorter interval that leaves no gap, plan a separately controlled stop and wait for the spacing to elapse. On a 429, investigate the prior requests before further attempts. Keep FAA credentials and tokens out of commands and logs.

### Controlled recovery after a stop

Use this path for a stopped or failed startup without a fresh sync, or if a three-minute interval leaves no overlap for a running restart. Confirm recovery and any downtime are authorized. Pre-stage the intended release or verify the retained rollback image. If the loader still runs, confirm no bulk request is underway and verify the exact container ID immediately before stopping only that loader. In the server's `~/sw/containers` directory with `current` set to the reviewed ID, run `test "$(docker inspect -f '{{.Id}}' nms)" = "$current" && docker compose stop nms`. Skip the stop when already exited.

Check that no other poller or manual request is active. Wait at least three minutes from the latest of the confirmed stop and any request or retry. Verify the full-load and attempt timestamps against the 24-hour allowance. If a bulk attempt is unresolved or rate limiting persists, investigate before starting. Recheck `status` for the same container, exited state and `stopped recovery window True`. Append `--after-stop` to the chosen activation or rollback command once. This flag requires a recorded stop and cannot bypass the running-service timing checks. Watch for the first successful sync and the next scheduled cycle.

## Deploy an approved release

1. For the normal version plus `latest` release, check both tags against the approved registry digest. Host and workstation image IDs can differ. For an explicitly requested older release, run `hub.py "$version"` in read-only mode instead of `--verify`, compare its version digest to the approved digest and keep Hub `latest` unchanged.
2. With deployment authorized, stage only `pr0t0n/nms-client-flightintel:$version` on the server. Staging verifies the digest, `linux/amd64` platform, version, source and revision labels without a restart. The staging helper requires these labels. With an older unlabelled image, verify the existing deployment by digest or recover via a known local rollback image. A retained rollback needs no OCI labels.

```bash
python3 -I "$skill/scripts/hub.py" "$version" --verify "$digest"
release=(--current "$current" --version "$version" --digest "$digest" --revision "$revision")
bash "$skill/scripts/remote.sh" stage "${release[@]}"
```

3. Recheck the [restart window](#nms-restart-window) immediately before activation. Avoid an in-progress full load or a second active loader. If the approved image already runs, skip activation and check health. Otherwise run the following once.

```bash
bash "$skill/scripts/remote.sh" activate "${release[@]}"
```

The helper checks the current container and effective settings, retains the old image under a local `rollback-` tag, then points the server's local `latest` at the verified image. It runs only `docker compose up -d --no-deps --no-build --pull never nms`. Check the resulting server image ID against the staged ID. On a timeout or failure, inspect actual state before further writes.

## Verify service health

Repeat the status and public checks after startup. Confirm the expected image digest, revision, running state, stable restart count and unchanged peer IDs. Require a new successful sync and a subsequent normal poll with advancing `last_poll`, a plausible stored count and no new rate-limit errors. Check `/notams/SFO` returns meaningful IDs and text. A cached response alone does not establish a working loader. Never clear sync state, force a bulk load or start a second poller to test.

## Recover

When rollback is authorized and compatible with the current database, use the **new** full container ID from a fresh status check as `current` and the **previous** server image ID recorded before activation as `previous_image`. Respect the same [NMS restart window](#nms-restart-window) for recovery. If startup failed before any successful sync, review actual request attempts and establish a safe recovery window before starting another JVM.

```bash
bash "$skill/scripts/remote.sh" rollback --current "$current" --restore "$previous_image"
```

Verify the previous ID is running and repeat the same service checks. Recovery here changes only the service and local server image tag. It leaves Docker Hub, schema, data and configuration intact. A future pull can replace the local rollback. If the container is missing, configuration changed or the rollback tag is absent, inspect the actual Compose and image state before manual recovery. Stop after a failed recovery attempt and report the evidence.
