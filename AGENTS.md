# FlightIntel

These instructions apply across the repository. Automatically update
`AGENTS.md` in the same change whenever a project convention, workflow or
agreed behavior changes. Review the relevant guidance before committing
and leave it untouched when it already reflects the work.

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
- Always use `R.color.dashed_line` for dashed lines and outlines, including
  NOTAM reference lines and TFR radius circles.
- Keep the Obstacles and TFR map popup backgrounds at 15% transparency
  using `OsmMaps.POPUP_BACKGROUND_ALPHA`. Use the same value for the
  Obstacles hint. Keep text and controls opaque.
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

## TFR behavior to preserve

- In Airport Info, show **View TFRs** and the count only when active or
  upcoming restrictions intersect the airport's 50 NM radius. Use
  `TfrSearch` in `tfr/NearbyTfrs.kt` for both the count and the list. It
  measures distance to the nearest point of the footprint, includes airports
  inside it and skips expired shapes. Show the nearest matches first.
- Nationwide and airport views share `TfrRepository`, the same list cards
  and the same map. The five-minute cache refreshes on demand. Replace
  cached XML only after a complete, valid parse. Keep existing rows on
  refresh failure and distinguish failure from zero matches.
- Sort nationwide TFRs by distance to the nearest unexpired footprint,
  active first on ties and unmapped notices last. Use one device location
  fix on open and refresh with existing permissions. Keep the most recently
  modified order and omit distances when location is unavailable. Preserve
  distances and order through filters. Airport results stay airport-relative.
- Use `TfrCard` for both lists and map popups. Tapping a card opens details.
  Show distance in NM and magnetic direction using `GeoUtils` at the device
  or selected airport. Keep map geometry and published radials unchanged.
  For a point inside the footprint show **Over your location** or
  **Over airport**. Share
  `TfrHeader` with the detail screen and one minute clock across visible cards.
- Apply transparency once on the outer TFR popup. Keep the inner card
  transparent, the chips opaque and the list cards solid.
- Start both overview maps without a selection, fixed title or selector bar.
  Draw active restrictions in red and upcoming ones in purple. Hide expired
  areas. Keep the airport marker and dashed 50 NM ring on nearby maps.
- Support swiping left from **List** to **Map** in both TFR lists. On
  **Map**, reserve horizontal gestures for panning and paging through
  overlapping notices. Tap **List** to return to the same scroll position.
- Tapping an area highlights it and shows a card clear of the tap without
  moving the map. Page through overlapping notices with swipes or arrows,
  active first, once per notice. Clear the card and highlight on pan, zoom,
  an empty tap, Back or a filter change. Preserve the view and selection
  when returning from details.
- Reuse `TfrMapView` and `TfrMapRenderer` for the individual detail map.
  Keep its title and altitude and schedule labels, with no popup.
- In `TfrDetailActivity`, use Material 3 `enterAlwaysScrollBehavior` on
  Text. Keep the tabs pinned as the title bar hides and returns. On Map,
  keep the title bar visible and let the map handle horizontal drags.
  Preserve scroll position and expanded sections across tab switches.
  Omit the tabs when there are no shapes.
- In `TfrDetailScreen`, show city and state below the TFR name and leave
  them out of the app bar. Order the chips as status, TFR type, then
  countdown. Use the theme's muted red `errorContainer` and
  `onErrorContainer` for **Active**. Keep **Effective** and **Altitude**
  in the summary. Show the full **Reason** above **Authority** in
  **Additional information**.
- For upcoming TFRs show **Starts in** until the effective start. Once
  active, use the same `expirationLabel` as NOTAMs for **Ends in** only
  when the final end is in the future and less than 30 days away. Show a
  known end even when the start is missing.
- Expand operating restrictions by default. Give each affected area its
  own card with its altitude, effective dates and applicable daily window.
  Keep circle centers, radii and exclusions visible when boundary details
  are collapsed. Preserve point and arc order and close each polygon once.
- Start **Original TFR text** collapsed. Keep the full text selectable
  when expanded. Match the NOTAM Copy and Share icons and keep both
  available in either state. Use the full original text with line breaks
  for both actions. Preserve the TFR warning.
- Check resource references across the app during Compose migrations.
  `wx/WindsAloftFragment.kt` still uses `tfr_detail_label` and `tfr_detail_card`.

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
- For TFR changes, check both nationwide and nearby results. Exercise long
  instructions, exclusions, notices without map data, scrolling and map
  panning. Check overlapping notices, popup dismissal and rotation. Compare
  the Android Sharesheet preview with the original notice
  without selecting a recipient. Use the tests under
  `src/test/java/com/nadmm/airports/tfr/` for cases absent from the live feed.
- Update the affected user guide page with screen changes when the behavior
  has shipped. For unreleased features, draft the changes and include them
  in the production release's guide review. Merging guide changes publishes them.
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

- Run routine read-only `grep` and `rg` searches without asking first.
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

## Release workflow

Use the `flightintel-release` skill when available. Its helper scripts live
under `scripts/` in the skill directory. Run them from the repository root.
Limit work to the requested phases. A review is read-only. Guide-only work
does not include a version bump, Play changes, tagging or release creation.

### Scope and version

1. Fetch remote refs and tags. For a new candidate, start from current
   `origin/master` in a clean checkout. Identify the previous confirmed
   production tag and exact target commit. For an existing release, verify
   its tag against the release record and exclude later changes.
2. Run `python3 <skill-dir>/scripts/release_scope.py <previous-tag> <target-ref>`.
   Inspect the first-parent history, PRs and diffs. Summarize user-visible
   changes, fixes, readiness and affected guide pages.
3. In root `build.gradle.kts`, `versionName` uses `YY.MM.xx`. The first two
   parts follow the FAA data cycle and the last is the running release number.
   Confirm unclear cycle transitions. Remove dots for `versionCode`, e.g.
   `26.12.07` gives `261207`. Check for conflicts across Play tracks.
   Use a separate version bump branch and PR.

### Build and verify

1. Build from the exact merged version commit. Run the debug tests and build
   above, exercise changed screens and run `./gradlew bundleRelease` with
   local signing configured. Verify the AAB with `jarsigner -verify` and
   confirm package `com.nadmm.airports`, version name and code. Record the
   commit and bundle SHA-256. Keep the matching R8 mapping from
   `build/outputs/mapping/release/mapping.txt` with the artifact.
2. Before upload, check the minified bundle from that checkout with
   `python3 <skill-dir>/scripts/check_notam_dex.py <release.aab> --dexdump <sdk>/build-tools/<version>/dexdump`.
   Investigate failures involving the Gson NOTAM model, constructor or field
   names before shipping.
3. Smoke-test the minified build on an emulator or internal test device.
   Force a refresh at a busy airport. Verify meaningful NOTAM IDs, text and
   dates with no cached-data warning. Record the variant tested.
4. Draft en-US Play notes of at most 500 characters. For GitHub, use **New**
   and **Fixes** where applicable, bold topics, PR numbers and a link to the
   [user guide](https://nhasan.github.io/FlightIntel/).

### Google Play

- Obtain explicit approval for the exact version, action, track and production
  rollout percentage before uploading or releasing. Suggest 20% for a staged
  launch if unspecified. Testing approval covers only the named track.
  Change, halt or resume an existing rollout only when requested.
- Use the configured Android Publisher service account through Google's auth
  library. Keep publishing credentials separate from read-only vitals access.
  Never print, copy or commit keys or tokens.
- Prefer promoting an existing verified version code. For a new upload, use
  one Play edit. Inspect current tracks, upload the signed AAB and matching
  mapping, set the approved track, status, rollout and notes, then validate
  before committing. Preserve unrelated releases, edits and store settings.
- On definite failure discard only this operation's uncommitted edit. If
  commit status is unclear, check Play before retrying. Verify the actual
  track, version, rollout and review status. Report pending review separately
  from availability. Check version-specific crashes and ANRs as data arrives.

### After production launch

1. Once production availability is confirmed, including staged launches,
   tag the exact build commit with a lightweight `vYY.MM.xx` tag. As part of
   an authorized release, push the tag and create the matching GitHub release
   marked Latest. Reuse matching records. Stop on conflicts and never move a
   published tag silently.
2. Review the guide for every production release. Use a separate docs branch
   from current `master` and describe only the shipped revision. Update affected
   pages, settings, navigation and paired screenshots from the matching app.
   If nothing changed for users, report that and skip an empty PR.
3. Run the strict guide build above and inspect pages, links and both themes.
   After the docs PR merges, verify `.github/workflows/docs.yml` for the merge
   commit and check the affected pages and images on the live guide.
4. Report version, build commit, track, rollout, test results, release links,
   docs PR, live verification and outstanding steps as applicable.
