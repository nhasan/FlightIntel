# FlightIntel

These instructions apply across the repository. Keep them current when a
project convention or an agreed behavior changes.

## Kotlin and Android UI

Always use idiomatic Kotlin 2.5.0 for new and modified Kotlin code, including tests.
Prefer Kotlin 2.5.0 language and standard library features wherever applicable.
See `NotamViewModel.kt` and `NotamSeenStore.kt` for destructuring examples.

Always build new screens with Jetpack Compose and Material 3 components and
theming. Use Material 3 dialogs, including for retry and error flows.

- The app module is at the repository root. Kotlin sources live under
  `src/main/java/com/nadmm/airports/`. Paths below are relative to that package
  unless they start at the repository root.
- In activities, use `setContent { FlightIntelTheme { … } }`. In fragments,
  use `composeView` from `ui/FragmentContent.kt`. It applies the theme and ties
  composition disposal to the fragment view lifecycle.
- Reuse `FragmentColumn` or `MenuList` where they fit. For custom lists, preserve
  nested scrolling with the host app bar and respect safe drawing insets.
  Use the shared theme for light and dark colors and tablet typography.
- Collect ViewModel flows with `collectAsStateWithLifecycle()`. Keep transient
  controls in `rememberSaveable` where appropriate and key per-card state by
  stable item ID. Keep business logic testable outside Compose.

## NOTAM behavior to preserve

Airport and navaid screens share `notams/NotamScreen.kt`. See the NOTAMs
section of `docs/airports.md` for the user-facing behavior.

- Show decoded wording by default. **Raw** toggles the original text on one
  card. Keep **ICAO** and **Q-line** independent when available. Copy and
  share use the original text. Keep timing visible directly on each card.
  Leave out the old Details button and global decoding preference.
- Put **Ends in** or **Est. end in** beside the status chip only when the
  final end is in the future and strictly less than 30 days away. Use the
  selected preview time. Keep final expiration separate from schedule windows.
  Preserve the original schedule and **Check schedule** when decoding fails.
- Search original, decoded and ICAO text. Combine search with time, status,
  change, closure and subject filters. **Now** keeps other selections. Tapping
  an already selected **All** resets search, filters, preview and folded groups.
- Let the filter bar scroll away with the list. No collapse button. Away from
  the top, reveal after 24 dp of net downward travel and hide again after 36 dp
  upward. Observe consumed vertical movement without consuming it. Cancel
  small reversals, ignore overscroll and horizontal motion, and reset at the top.
- The first successful visit establishes a baseline. **New** means an unseen
  identifier. **Modified** means the same identifier with changed published
  content, excluding timestamp-only updates. Selecting both matches either.
  Keep the comparison fixed across refreshes. Only successful loads update
  the next visit's history. Separate airports and navaids and expire history
  after 30 days of inactivity.
- On refresh failure, keep the last readable notices and their fetch time
  visible with a warning. Distinguish an empty feed from no matching results.

## Verification and user guide

- Use JDK 25 and the repository Gradle wrapper. For app changes run
  `./gradlew --offline testDebugUnitTest assembleDebug` when dependencies are
  cached. Drop `--offline` if downloads are needed. Add focused regression
  tests under `src/test/java/com/nadmm/airports/` for changed behavior.
- For UI changes, check `adb devices -l` and use the requested phone or
  running emulator. Select it with `adb -s SERIAL` when multiple devices are
  connected. Preserve installed data. Exercise the actual interaction and
  report what was verified on hardware, in the emulator or only in tests.
- For NOTAM scrolling, use a long list such as SFO. Check small reversals,
  deliberate swipes in both directions, sideways chip scrolling, returning
  to the top and pull-to-refresh. See `NotamFilterScrollTest.kt`.
- Update the affected user guide page in the same PR as screen changes.
  Follow `docs/README.md` for full-resolution light and dark WebP screenshots.
  Restore the device theme and demo settings after capture. When sharing
  screenshots for review, provide accessible previews or links.
- Run `.venv/bin/mkdocs build --strict` from the root after guide changes.
  The guide publishes automatically on relevant pushes to `master`.

## Reliability and Android vitals

- For crash and ANR reviews, use the designated read-only reporting account.
  Check affected version codes, stack traces and the current source before
  deciding whether a report still applies. Distinguish the published version
  from changes on `master`. Keep credentials and signing files out of Git and logs.
- Mounted storage can still have an unavailable app database directory.
  Treat this separately from an empty catalog. Resolve the directory again
  on retry so the existing databases can be used. See `data/DatabaseManager.kt`
  and `utils/ExternalStorageActivity.kt`.

## Git and review

- Check branch, status and diffs before editing or staging. Preserve manual
  edits, include requested changes and keep unrelated work out of the commit.
- Use focused branches and PRs targeting `master`. The user has given standing
  approval for routine Git commands, including pushes, within the requested
  work. Respect environment permissions and the scope of the request.
- When asked to merge, check the staged diff with `git diff --cached --check`,
  commit and push outstanding changes, and create or reuse the PR. Wait for
  GitHub checks on the reviewed commit, merge it with a merge commit, then
  verify the result. Fast-forward local `master` when safe. Report the PR,
  merge commit, verification results and any remaining local changes.
- A merge does not authorize publishing an app release.
