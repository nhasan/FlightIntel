# FlightIntel

These instructions apply across the repository. Automatically update
`AGENTS.md` in the same change whenever a project convention, workflow or
agreed behavior changes. Review the relevant guidance before committing
and leave it untouched when it already reflects the work.

## Repository skills

Keep FlightIntel's Codex skills, helpers and reference files together under
`.agents/skills/`. Prefer the repository copy when a personal installation
has the same name. Run the examples from the FlightIntel checkout and use
`--repo` for backend checkouts outside the usual sibling directories.
Keep credentials and machine-specific settings outside Git.

## Kotlin and Android UI

Always use idiomatic Kotlin 2.5.0 for new and modified Kotlin code, including tests.
Use Kotlin 2.5.0 language and standard library features wherever applicable.
Always use full name-based destructuring in declarations, loops and lambdas.
Put `val` or `var` on each binding, as in `(val restrictions, val original) = details`.
Name the source property when renaming a binding, as in
`for ((val i = index, val row = value) in rows.withIndex())`.
Use direct access for values without named properties. Avoid positional
destructuring and shorthand in both production code and tests.

Always build new screens with Jetpack Compose and Material 3 components and
theming. Use Material 3 dialogs, including for retry and error flows.

- The app module is at the repository root. Kotlin sources live under
  `src/main/java/com/nadmm/airports/`. Paths below are relative to that package
  unless they start at the repository root.
- Use one `ComponentActivity` with `setContent { FlightIntelTheme { … } }`.
  Keep View Binding disabled. The app has no fragment hosts or XML screen
  layouts. Let Android handle Back at the root unless a screen has an exit
  condition. Let the activity supply Compose's view tree owners.
- Apply `Modifier.keepScreenOnIf` to the screen root or the shared progress
  indicator that stays visible throughout a transfer. Let Compose manage
  overlapping requests during Navigation 3 transitions.
- Follow the system light or dark setting. Keep platform window backgrounds
  and the AndroidX splash in sync with `FlightIntelTheme`. Define the light
  and dark Material 3 palettes in `ui/FlightIntelColors.kt` and use
  `MaterialTheme.colorScheme` in screens. Match the Android theme's
  `window_background` and `window_accent` to each palette's background
  and primary. Keep aviation colors independent of the Material palette.
  Avoid AppCompat and Material Components for Views. Let Compose supply
  the tint for shared action icons.
- Host the root Navigation 3 display in `FlightIntel`. Install the splash before
  `super.onCreate` and let the destination draw the first frame. Check
  local data off the main thread once across rotation. Route once while
  resumed, with no fixed delay or network wait. Prioritize the disclaimer,
  then storage recovery, database setup and the preferred home screen.
  Run a fresh check after acceptance, retry or setup. Restore the current
  root and its feature stack after process death. Repeat an interrupted check.
- When adding or migrating UI, check for icon library imports and dependencies.
  Replace library icons with shared XML vector drawables in `src/main/res/drawable/`.
  Reuse an existing drawable first. For a missing icon, download the Android
  XML for Material Symbols Outlined from [Google Fonts](https://fonts.google.com/icons).
  In Compose, use Material 3 `Icon` with `painterResource`. Remove unused icon
  dependencies and avoid adding `material-icons-core` or `material-icons-extended`.
- Use `ToolbarNavigationIcon`, `TooltipIconButton` and `ActionTooltip` from
  `ui/ActionTooltip.kt` for icon-only actions in toolbars, maps, charts,
  cards, rows and text fields. Share the accessible name with the tooltip.
  Place it below top bars and above bottom controls. Wrap favorite toggles
  in `ActionTooltip` to keep their checked state and Add or Remove label.
  Preserve field focus, independent row actions and existing long presses.
- Share `FlightIntelFloatingToolbar` and `FloatingToolbarButton` from
  `ui/FlightIntelFloatingToolbar.kt` across maps, Airport Charts and Weather
  charts. Keep the Material 3 toolbars fixed, with 48 dp buttons and no
  extra container padding. Use translucent backgrounds over maps and an
  opaque background for Weather zoom. Expose only the available actions.
- Use Material 3 `ListItem` for standard rows and `SegmentedListItem` with
  `ListItemDefaults.segmentedShapes` for calculators, procedures and checklists.
  Derive corners from the visible group after filtering. Keep each row's
  action and accessibility role intact, including independent clear buttons.
- Use `ui/OptionalActionListItem.kt` for airport links, contact rows,
  FSS outlets and publications. When no action is available, use a static
  Material 3 `ListItem` and keep the explanation or progress readable.
- Use clickable Material 3 `Surface` for expandable frequency cells,
  runway ILS links, interactive Winds Aloft rows and the compact template
  and airport selectors. Give each control one labeled button action.
  Keep single frequencies, unlinked readings and empty altitudes read-only.
- Share `ExpandableHeader` in `ui/ExpandableSection.kt` for NOTAM and
  procedure groups, Chart Downloads regions, Weather reports and earlier
  TAF periods, TFR Details and Checklists. Keep expansion state, lazy row
  keys and scrolling with the caller. Give each toggle one heading, an
  action label, its expanded or collapsed state and a decorative chevron.
  Keep Copy, Share and Reset independent. Omit the toggle and chevron
  for static headings during Find.
- Share `SingleChoiceMenuItems` in `ui/FlightIntelMenus.kt` for sorts, filters,
  exposed dropdowns and Scratch Pad templates. Use Material 3
  `SelectableDropdownMenuItem` with one decorative check for the current
  choice. Use FlightIntel's `primaryContainer` and `onPrimaryContainer`
  for the selected row, label and checkmark. Keep Scratch Pad menus in
  the drawing window for predictive Back.
- Use `ActionMenu` in the same file for overflow actions and share
  `ActionMenuGroups` with Scratch Pad. Put destructive actions in the last
  group. Dismiss the menu before invoking an action and keep the existing
  confirmations and Undo behavior.
- Share `FilterChipRow` and `FilterMenuChip` in `ui/FilterControls.kt` across
  NOTAMs, TFRs and Obstacles. Put **All** first in each dropdown to clear
  only that filter. Show counts and check the selected option. Keep one
  dropdown arrow on the chip and omit individual clear buttons. Let each
  feature handle counts, saved selections and responsive grouping.
- Share `FlightIntelToggleChip` in `ui/FilterControls.kt` for independent
  Airport filters, NOTAM and TFR changes, NOTAM closures and outages,
  and report options in NOTAMs and D-ATIS. Keep checkbox semantics and use
  `primaryContainer` and `onPrimaryContainer` when checked. Only Airport
  filters show a checkmark. Keep their widths stable as they toggle.
- Use `ui/TextBadge.kt` for non-interactive Material 3 status labels.
  Keep the feature's colors and let longer labels wrap. Retain filter
  chips for actions and announce running timers on the tab itself.
- Share `ui/FlightIntelEmptyState.kt` across Airports, Weather, Obstacles,
  NOTAMs, TFRs, E6B, Library and Instrument Procedures. Use `EmptyStatePage` on
  standalone pages so actions stay reachable with enlarged text. Let lazy
  lists and map overlays place the message themselves. Supply only applicable
  callbacks to `EmptyResultActions`. Clearing a search, clearing filters and
  returning to Now each preserve the other selections.
- Use `FacilityLoading` in `ui/FacilityLists.kt` for initial Airport and
  Weather list loads, both searches and the airport picker. Name the
  operation for accessibility and center the indicator in the available
  pane. Keep Weather retries on the shared refresh bar.
- Use `FacilitySearchEmptyState` in `ui/FacilitySearch.kt` for search hints,
  no matches and retryable errors in Airport Search, the airport picker
  and Weather station search. Scroll only the results pane. Keep empty
  results in the E6B and Instrument Procedures lists. Keep each field's
  existing clear or close action.
- Reuse `ScreenColumn`, `ScreenPadding`, `screenContentPadding`, `screenInsets`
  and `screenSideInsets` from `ui/ScreenContent.kt` where they fit. Keep the
  shared page padding and spacing at 16 dp. For custom lists, preserve
  nested scrolling with the host app bar and respect safe drawing insets.
- Share `ui/FlightIntelPullToRefreshBox.kt` across Weather station lists,
  METAR, TAF, PIREPs, Winds Aloft, Weather charts, Airport Details,
  Downloads, NOTAMs and TFRs. Only refresh once for an enabled pull
  that starts at the top of the touched scrollable region. Scrolling
  back to the top requires a new gesture to refresh.
  Show the Material 3 pull arrow during the drag. Use one indeterminate
  `RefreshProgressBar` at the top of the content during refresh, including
  map and inline refresh actions. Use the bar for retries after an empty
  result or error too. Keep the content still and preserve initial loading
  indicators and transfer progress.
  Omit the app bar **Refresh** button where pull-to-refresh is available.
  Keep refresh actions on maps without the gesture and preserve inline retries.
- Use Material 3 text fields with `TextFieldState` for editable text.
  Keep each editor above responsive layout branches and lazy rows. Use
  `InputTransformation` for edit limits and `OutputTransformation` for
  display-only formatting. Keep calculation and search rules in the models.
  Share `ui/SearchFieldState.kt` for optional search fields. Restore an
  open search without reopening the keyboard or resetting results.
- Use `screenLayout.isWide` for landscape or tablet layouts. Use
  `screenLayout.fitsTwoColumns` for columns that need a minimum width
  adjusted for enlarged text. Keep screen-specific measurements.
  `screenLayout.isTablet` requires a smallest width of at least 600 dp.
  Keep Material 3 typography in `FlightIntelTheme` with a `bodyMedium`
  size of 14 sp on phones and 17 sp on tablets in both orientations.
- Share `sectionIndexWidth`, `SectionIndexHeading` and `SectionIndexRow`
  in `ui/SectionIndex.kt` across Chart Downloads, Instrument Procedures,
  the Checklist viewer and NOTAMs. Use the width inside the insets. Keep the
  index and content independently scrollable on tablets with room for
  both. Fall back to the single list on phones and narrower panes.
- Use `ui/FlightIntelPagerTabs.kt` for fixed two-page tabs in the facility
  pager, Obstacles, TFR lists and Details, Communications and Checklists.
  Pass labels in page order and the existing pager state. Let the screen
  own insets, visibility, swipe rules and actions that jump between pages.
  Follow `currentPage` for selection and keep `settledPage` checks for
  gestures and active content.
- Share `ui/FlightIntelSegmentedButtons.kt` for Nearby and Favorites,
  Settings choices, Scratch Pad templates, E6B gradient units and GFA
  layers. Pass the selected value and options in display order. Keep
  selection, spacing, checkmarks and compact alternatives with each screen.
- Share `ui/FlightIntelChoiceChip.kt` across Weather, NOTAM status,
  NOTAM and TFR time previews, countdown presets and E6B conversion
  categories on tablets. Use one
  `selectableGroup()` per selector, even when rows wrap or share a
  scroller. Use `primaryContainer` and `onPrimaryContainer` for the
  selection. Give choices a radio button role. Use a labeled button
  role when reselecting **All** resets NOTAM filters, **+2h** or **+6h**
  recalculates the preview, or **Custom** reopens the picker. Keep
  automatic scrolling in `PeriodChip` for Prog Charts and Icing.
- Share `ui/FacilityPager.kt` and `ui/map/` across Airports, Weather and Navaids.
  Pin shared controls above the pager. Use `FacilityList` in
  `ui/FacilityLists.kt` with a small top gap on List and a matching spacer
  for controls over full search results. A sticky header at index zero
  prevents Compose from preparing earlier cards on the way back up.
  Drive toolbar lift from the selected list's `canScrollBackward` and
  keep nested scrolling for collapsible app bars.
- Always use `DashedLineColor` from `ui/map/MapColors.kt` for dashed lines
  and outlines. This includes NOTAM reference lines, search radius rings
  on facility and TFR maps and their legend examples.
- Share `NoticeRed` and `ReferenceBlue` from `ui/map/MapColors.kt`
  across NOTAM and TFR maps and their legends in both themes. Use
  `TfrStatus.mapColor` from `tfr/TfrMapColors.kt` for TFR areas, dots,
  labels and leader lines. Keep status chips on the Material 3 palette.
- Run every map edge to edge below its toolbar and tabs, including
  Airports, Weather, Navaids, Obstacles, NOTAMs, the TFR lists and TFR Details. Let the
  tiles extend behind the navigation bar and side cutouts. Apply insets to
  list content, tabs, filters and popups separately.
- Share `ui/NoticeMapPanes.kt` between TFR Details and the single NOTAM
  map. On tablets with at least 720 dp available after side insets,
  scaled up for enlarged text, put independently scrolling text beside
  the map. Keep the map's outer edge full bleed. Consume the inner side
  inset once and measure controls and camera fits inside the map pane.
- Use `ui/map/MapControls.kt` and `MapContainer` for osmdroid maps.
  Clip the Android view to the map bounds to keep tiles clear of status
  messages and neighboring pager pages.
  Add one passive Compose Canvas overlay for the scale and tile source
  credit after the map's own overlays. Measure between the visible ticks
  on each frame. Show tenths of a nautical mile from 0.1 NM and whole
  feet below it. Show **<1 ft** for distances under a foot. Keep the full
  credit at the lower left and the scale at the lower right, clear of
  system bars, cards and controls. Wrap the credit and shorten the bar
  on narrow maps. Give the credit priority if only one fits.
  Use `OsmMaps.limitLatitude` on facility and TFR overview maps to keep
  the full-world view steady at minimum zoom.
  Keep osmdroid's zoom buttons off. Use two Material 3 groups at the
  lower right, zoom above legend and recenter. Keep
  48 dp targets, opaque icons and 80% opaque backgrounds. Arrange the
  groups horizontally on short maps. Disable zoom at each limit.
  Show the location icon for the device and the fit icon for other
  targets. Name the target in the tooltip and accessibility label.
- Derive `MapViewport` in `MapControls` from the full map size and
  unconsumed Compose `screenInsets`. Share its safe bounds and
  `MapControlLayout` across controls, cards, labels, hit testing and
  the scale. Keep marker projections in full-map pixels. Offset them
  once for Navaid popup placement inside the inset content. Hide the zoom pair
  while a facility card needs that space or when a very short map needs
  it for the tile credit. Keep pinch and double-tap zoom.
  Put the offline banner above the map, keep cached tiles available
  and resume tile requests on reconnect without resetting a manual view.
- Pass the initial `MapViewport` into each `MapContainer`. Use its Compose
  `Density` from `LocalDensity` for projected canvases and its `pixelsPerDp`
  for geometry, camera padding and taps. Refresh cached measurements when
  density or font scale changes. Keep sectional and station plot text in
  fixed map units. Use physical `xdpi` only for the scale bar.
- Draw Airports, Navaids and Weather with Compose Canvas on the projected
  osmdroid overlay in `ui/map/FacilityMapView.kt`. Use the same dp coordinates
  for drawing, label placement and taps. Reuse `FacilityLayers` for visible,
  unchanged content and release the layers with the map. Keep sectional
  symbols and labels in separate layers so a label can move or disappear
  independently. Use the same Compose text layouts for measuring and drawing.
- Share `ui/map/SearchRadiusRing.kt` across Airports, Navaids, Weather
  and nearby TFRs. Fit and draw the same geographic perimeter, including
  across the date line. Draw the passive dashed ring beneath the map
  symbols. Reuse its renderer in `MapLegend`. Name the origin and active
  radius in the facility legends. Omit the ring and legend row in
  Favorites.
- Keep Navaid map popup backgrounds at 15% transparency using
  `OsmMaps.POPUP_BACKGROUND_ALPHA`. Keep text and controls opaque.
  Use the shared Material 3 `ui/map/MapBottomSheet.kt` for Airports, Weather,
  NOTAMs, Obstacles and TFR overview maps. Let short summaries fit their
  content and scroll longer ones. Back, a downward swipe or an outside tap dismisses
  it without changing the saved camera.
- Show the selected Airport or Weather card in `FacilityPager` on the
  resumed Map tab. Keep the same opaque card and independent actions as
  the list. Move feedback into the open sheet so Undo and Retry remain
  reachable, including on the map after the last favorite is removed.
  Reserve the measured sheet bounds for label placement and lift a covered
  symbol above the sheet when space allows. Restore the original
  projection on dismissal. Close the sheet and tap overlapping
  symbols again to cycle through them.
- Collect ViewModel flows with `collectAsStateWithLifecycle()`. Keep transient
  controls in `rememberSaveable` where appropriate and key per-card state by
  stable item ID. Keep business logic testable outside Compose.

## Messages and error feedback

- Use `ui/FlightIntelConfirmationDialog.kt` for action confirmations,
  chart and Chart Supplement validity warnings, PDF errors, startup
  storage recovery and the notification prompt. Scroll the optional
  icon, heading and message together above the actions. Omit the second
  button for Close-only errors. Use the error color for Delete, Reset all
  and Discard. Keep the pending choice and callback order with the caller.
  Back and outside taps use the same dismissal as the secondary action,
  including exiting storage recovery and skipping the notification prompt.
- Use `rememberFeedback` and `FeedbackHost` in `ui/Feedback.kt` for brief
  Material 3 snackbars. Scope each host to its screen or open sheet, above
  the keyboard and system bars and clear of map controls. Keep short
  confirmations quiet, allow more time for actions, suppress duplicates
  and protect **Undo**. Never replay old messages on return.
- Use `InlineFeedback` for loading errors beside the affected content.
  Keep the last readable data, original timestamp and a specific **Retry**
  action where possible.
  Keep network checks, services and background jobs free of toasts. Show
  plain language and keep exception details out of the UI. Use Material 3
  dialogs for decisions.
- Retry the original airport site number or weather station ID and desired
  favorite state. Offer **Undo** after list and map removals. A successful
  addition only updates the heart.
- Use `ui/ReportActions.kt` for the paired Copy and Share tooltip buttons
  on Weather, D-ATIS, NOTAM and TFR reports. Let each caller supply the
  accessible labels and original text, even when collapsed or decoded.
  Use `ui/ExternalActions.kt` to copy and share original reports. Write
  plain text through `LocalClipboard` in the screen or sheet's feedback
  scope. Only confirm a successful copy in the app below Android 13.
  When a dialer, map, browser or text share target is unavailable,
  offer to copy the number, coordinates, link or text.
- Share `ui/PdfViewer.kt` across publications, procedures and Library.
  Preserve validity checks and read-only FileProvider access. Only search
  the store after **Find a viewer** and fall back to its website. Keep
  Library progress, download failures and retries with the affected
  category and book. Keep a readable file available if deletion fails
  and ask again before retrying deletion.

## Location and notification permissions

- Use `permissions/LocationHost.kt` for the Compose permission launchers
  and `LocationSession.kt` for provider changes, settings, fixes and timeouts.
  Use them directly in Airports, Weather and Obstacles.
  Wait for the initial source before listening. Keep one subscription
  when switching between Nearby and nonempty Favorites. Stop the receiver,
  timer and updates on pause, disposal or a switch to empty Favorites.
- Keep the inline Material 3 location states in `permissions/` on both
  tabs of Nearby Airports, Nearby Weather and device-relative Obstacles.
  Request approximate and precise access together only after a tap.
  Accept either grant. Offer **Allow location** after a retryable denial,
  **Open settings** when blocked and **Turn on location** when the device
  setting is off. Offer **Review settings** if additional location settings
  need attention. Keep Search and Favorites usable without location.
- Check existing access silently for nonempty Favorites. Skip device
  requests for an empty Favorites list or a fixed airport or station.
  Recheck access, device settings and GPS preference on return. Ignore
  results from an earlier session. Preserve the 500 m query threshold
  for Airports and Weather and 50 m for Obstacles. Measure from the last
  query. A changed radius and movement on the same fix trigger one query.
- Use the fused provider's last known good position immediately on all
  device-relative screens, regardless of age. Keep the latest position
  in memory only. Reuse it on resume and start live updates without
  waiting for the cache or a high-accuracy fix. Use time since boot to
  reject invalid, undated, future, duplicate and out-of-order fixes.
  Keep the results, marker and selection available as the position ages.
  Update silently without a location age label or confirmation.
- Offer **Retry** after 15 seconds without a usable position and keep
  listening while resumed. Clear nearby rows, map position and selection
  when access is lost or location is off. Omit distances and courses on
  Favorites without a position. Keep saved facilities, filters and sort
  choices.
- Offer notifications once on Android 13 and later on a loaded Airports
  or Weather home screen. Wait for Nearby to have a position. After a
  location request or a trip to system settings, defer to a later home
  visit, including across rotation. **Continue** opens the Android
  request. **Not now**, Back and tapping outside count as skipping.
- Subscribe to the Firebase `all` topic on launch. Add `test` for the `TEST`
  home airport. Android notification settings control display. Keep the
  existing subscriptions when the prompt is skipped or denied. Keep
  the app messages switch out of Settings.

## Navigation drawer

- Share the Material 3 modal drawer in `ui/navigation/` across all ten
  main destinations using `AppDrawerContent` in the home entry of a
  Navigation 3 host. Keep the Back arrow and omit
  the drawer for a fixed origin, including nearby results from Airport
  Details, station search and airport-relative TFRs.
- Keep the compact FlightIntel logo, title and close button above a
  scrollable menu. Use **Flight information** for Airports, Weather,
  Obstacles, TFRs, Library and Charts. Follow with **Pilot tools** for
  Scratch Pad, Clocks, E6B and Checklists. Place Settings, Downloads
  and About below a divider. Highlight only the active destination
  and bring it into view on opening. Fit all rows when they can keep
  a 48 dp touch target. Allow enlarged labels to wrap and scroll.
  Cap the width at 320 dp on phones and 360 dp on tablets, leaving room
  to dismiss the drawer outside it.
- Back closes the open drawer before clearing any selected map card.
  Open from the start edge outside system gestures. Let maps, pagers
  and drawing keep their gestures. Open Scratch Pad's drawer with the
  menu button. Tapping the active row just closes the drawer. Wait for
  the close animation before navigating once.
- A main destination replaces the single `AppRoute` in `AppNavigationViewModel`.
  Scope feature stacks and their models to that root entry. Back must
  never reopen an earlier main destination or a startup page. Preserve
  the Clocks exit confirmation for Back and switches between main screens.
- Open Settings, its home airport picker, Downloads and About inside the
  current Navigation 3 stack in all ten main destinations. Return to
  the same screen. Use `AppRoute.SETUP` only for initial setup and
  database recovery.
  Reuse `AppNavDisplay`, `appEntry`, `AppDrawerContent` and
  `AppDestinationContent` in `ui/navigation/`. Keep typed keys in each
  host and scope the picker edit to its parent Settings entry.
  Capture each entry's models through its exit animation. Only the current
  resumed entry can navigate. Handle screen-specific Back in Compose
  after the keyboard and drawer, leaving ordinary Back to Navigation 3
  and Android.
- Use `ui/navigation/SingleScreenHost.kt` for Library, Chart Downloads,
  device-relative Obstacles, Scratch Pad, Clocks, E6B and other destinations
  with one main screen. Give it the drawer destination and required database,
  or null for a screen that works without aviation data. Keep the feature
  ViewModel on the home entry. The drawer opens all Downloads. An inline
  repair highlights the affected database. Recheck preferences and the
  active database on entry resume, including after repairs using the
  same file name.

## Library

- Keep swipeable category tabs and an **All categories** menu on phones.
  On tablets with room, put the categories and counts beside the books.
  Use two columns of books when the available pane and text size allow.
  Let titles and metadata wrap. Group consecutive issues by publication
  within a category and include the edition in action labels.
- Start on the first published category. Keep **On device** available
  for saved books across all categories. Group this page only by category
  and repeat the publication title and edition on each saved issue.
  Offer **Delete all** here only. Confirm the number and storage size
  of the saved books and remove only those copies. Keep later downloads.
- Search the whole catalog by title, category, edition, author and
  publication number. Share
  `SearchInputField` and `SearchLayout` with facility search. Back from
  search returns to the same category and position.
- Keep the selected tab by category code and each category's scroll
  position across temporary visits, rotation and catalog reordering.
  Publish the categories and books together. Offer **Retry** and
  **Downloads** for a missing, unreadable or empty Documents Library.
  Only a complete, current category listing can retire old files.
- Tapping an unsaved book, its download icon or **Retry** saves the PDF.
  A completed download never opens the viewer. Open a PDF only after
  tapping an already saved book. Show the compressed size for downloads
  and measure actual saved PDFs off the main thread for storage used.
  Put transfer progress and any pause or error message with its **Retry**
  or **Settings** action inside the affected book card.
- Keep the queue and per-book results while another page is open.
  Recheck the mobile data preference before each queued transfer.
  Honor only the latest read request on the resumed Library page.
  Clear it on departure and recheck the opened book on return. Keep
  existing PDFs readable offline and confirm every deletion. Save the
  pending book key on the category page so the confirmation stays visible
  if a resize moves its row offscreen.

## About and Disclaimer

- Keep the two native Material 3 screens and their shared offline notices
  in `about/`. Use `ui/ExpandableSection.kt` for independent information
  sections here and in Airport Details. Use a Material 3 `ListItem` header
  with a button role and chevron only when the section can expand. Keep
  counts inline and stack long summaries when needed. On wide screens let
  Help and the longer notices in About scroll independently. Preserve expansion
  and scroll position on rotation and return.
- On first launch, display the entire disclaimer with **Privacy** and
  **License** initially collapsed. Pin **I Disagree** and **I Agree** above
  the navigation bar. Only **I Agree** accepts and resumes normal startup.
  Back and **I Disagree** exit without acceptance. Preserve
  `FlightSettings.disclaimerAgreed` across upgrades.
- Share the installed version and build number across all About entries.
  Keep About read-only with respect to acceptance. Copy the installed
  version and build number from the identity card. Offer the guide,
  issue tracker, developer email, Google Play and source code. Fall back
  to the Play website and offer to copy an address when no app opens it.
- Share privacy, disclaimer and GPL text between the two screens. Retain
  provider links and credits, including FAA NMS, OpenStreetMap and CC BY
  attributions. Distinguish local device calculations from the station
  coordinates sent to Open-Meteo, airport coordinates sent to VFRmap and
  the area covered by map requests.

## Checklists

- Keep the list, viewer and editor under `checklists/` in one
  Navigation 3 `ChecklistHost`. Put the drawer on the list
  only. Edit returns to its caller. Saving a new or imported checklist
  replaces the editor with its viewer. Preserve the current tab, open
  sections and scroll positions across editing, rotation and return.
  Keep each page's toolbar with it and ignore outgoing navigation events.
- Show Normal progress and the number of Emergency sections separately
  on the alphabetized list. Keep New, Import from file and Add example
  accessible on the empty screen. Keep Edit, Duplicate, Share, Save to
  file and confirmed Delete on each row. Copies start unchecked.
- Keep the viewer awake. Pin the tabs only when both kinds exist.
  Show progress for the visible kind. Resume the first unfinished Normal
  section, highlight the next unchecked item and scroll only when it
  needs to come into view. Start Emergency sections collapsed and let
  the user choose each one independently. Stack a long response below
  its challenge when needed. Keep memory items bold and checked text
  readable without strikethrough. Offer Undo for section resets.
  Keep Checklist information and confirmed Reset all in the overflow.
- On tablets with room, show **Jump to section** for the visible kind
  with checked and total counts. Mark the first unfinished Normal section
  as **Next**. A jump opens that section without changing any checks
  or closing another section. Preserve the index position for each tab
  and keep the editor preview free of the index.
- Use the checked `SegmentedListItem` for each viewer item. Keep one
  checkbox action on the row and preserve the section corners when checked.
  Use the non-interactive overload in the editor preview.
- Keep the existing offline plain-text format, file pickers, 1 MB import
  limit and POH or AFM reminder. Validate in the background and let users
  select a reported line. Reuse the viewer for a read-only preview,
  alongside the text on wide screens. Save only valid, changed text and
  confirm before discarding edits. Keep large drafts in private storage
  outside Android backup. Pass only IDs and a draft key through navigation.
- Register document launchers above the checklist stack for the whole
  Checklists visit. Keep a pending import's
  draft key until the resumed list opens its editor. Defer list events
  while the drawer is open. Keep file pickers and sharing off other pages.
  Preserve checklist data and progress across visits to Downloads.
- Serialize progress updates and edits off the main thread, including
  writes still pending when a page closes. Keep failed updates available
  for Retry. Match unchanged items by occurrence within each kind and
  named section, preserving their IDs and individual checks through edits.
  Use disposable checklists to test changes and never send a test share.

## Scratch Pad

- Keep the Material 3 tools in `scratchpad/`. Give the shared host no
  database requirement. Return from Downloads even without aviation data.
  Keep the screen awake and accept drawing only on the active pad.
  Pin Draw, Erase, Undo and Redo above the page. Use a template menu
  on phones and a Blank / Clearance / ATIS segmented button when it fits.
  Keep Clear in the overflow menu with an Undo snackbar for that edit only.
- Use Compose `Canvas` and `pointerInput` in `ScratchPadCanvas.kt`. Cache
  the visible page and draw live ink and the eraser separately. Share
  `ScratchPadRenderer` with full-page PNG export. Keep the 200 dp system
  gesture exclusion band near the last writing position while active.
  A single finger draws or erases whole strokes. Two fingers pan a page
  that extends past the visible area. Cancel any mark or erase started
  by the first finger. Preserve form dimensions and ink in the same dp
  coordinates on rotation and resize. Share the entire page, including
  offscreen handwriting.
- Measure and draw template labels and CRAFT letters with Compose text in
  `ScratchPadText.kt`. Cache the current form's layouts separately for
  the screen and PNG export. Fit labels inside their cells without moving
  the rules or ink. Leave the lower half of each cell for writing. Center
  the letters in the 40 dp margin and keep them clear of the next rule.
  Draw legacy handwriting as a tinted Compose image using its original
  pixel dimensions and the display density, even for a scaled export.
- Keep independent Undo and Redo histories in the ViewModel across template
  changes and rotation. A single erase gesture is one edit. Discard Redo
  only after a new edit. Persist the selected template and completed
  strokes, leaving history in memory for the current visit.
- Save changed pads after a short idle period and flush pending edits on
  template changes and navigation entry pause or disposal. A visit to a
  shared page can leave the activity resumed. Keep tools, pan and edit
  histories in the home entry. Dismiss menus and feedback on departure.
  Capture the full page on Share and discard pending launches when the
  user leaves the pad. Serialize snapshots off the main thread and
  replace files atomically in order. Preserve the existing stroke format
  and restore legacy ink if Undo follows an autosaved Clear. Follow the
  storage and sharing rules under Reliability and Android vitals.
- Name the affected template when a save fails, even after a switch.
  Offer **Retry** while the edits are in memory. If a final write fails,
  keep a per-template warning for the next visit until acknowledged or
  saved successfully. Store only the failure flag in preferences.

## Clocks

- Keep **Time**, **Stopwatch** and **Countdown** in one Material 3 pager
  in `clocks/` with the shared drawer. Open on Time and retain the tab
  across rotation and temporary visits. Show local and UTC dates and
  24-hour times from the same instant, preferred zone first. Resolve the
  home airport by ICAO or FAA code offline. Combine Home with Local only
  for matching time zone rules.
  Refresh the preference and home airport when the entry resumes, including
  after Settings and Downloads. Keep local time, UTC and timers available
  without airport data.
- Time each action with `SystemClock.elapsedRealtime()`. Derive readings
  from timestamps and saved intervals so both timers can run together
  across tabs, sleep and background visits. Save timer state in the task.
  Update the visible timer to tenths. Only the resumed Clocks entry updates
  its displays and keeps the screen awake from Start through Reset,
  including while paused and at zero. Confirm before Back or a drawer
  destination discards a running or paused timer. Retain the exact exit
  destination across rotation. A finished countdown alone needs no prompt.
  Allow temporary visits to Settings, Downloads and About without stopping
  either timer and show **Time up** on return after the deadline.
- Record stopwatch legs at the tap. Show the current leg and list completed
  legs newest first with duration and total. Reveal each new leg even when
  scrolled to older entries. Keep controls above the list
  or beside it on wide screens. Reset only while paused and offer Undo
  when clearing recorded legs. Starting again dismisses Undo.
- Accept 00–59 for each countdown field. Presets set the duration without
  starting. Remember the last valid duration. Clear sets zero and Reset
  restores the original duration. Show the expected end in the preferred
  zone while running. Round up remaining tenths until the deadline, then
  show **Time up** across tabs. Keep the countdown silent and the display
  steady while paused or finished.

## E6B Computer

- Keep the Material 3 catalog, calculators and converter in `e6b/` with
  the shared drawer. Open each tool directly from the grouped catalog.
  Match names, categories and abbreviations in local search. Keep up to
  three distinct recently used calculators and a separate **Unit conversions**
  shortcut. Keep the catalog, search and tool in one home entry. Preserve
  them and the current inputs across temporary visits. On compact screens,
  Back from a tool restores the query and catalog position. Back in the
  catalog closes search first. On a split screen this keeps the tool open.
- On tablets keep the catalog and active tool side by side in either
  orientation when the available width and text size allow. Highlight
  the active tool in the catalog and recent list. Size the form to the
  remaining pane. Pair fields when they fit and put inputs beside live
  results on wider panes and landscape phones. Give the keyboard room
  and scroll the whole form when the result card would crowd out inputs.
  Show conversion categories as wrapping choices on tablets and keep the
  phone dropdown. Place From and To on either side of Swap on wide tablets.
- Keep independent input text and choices in the Android task. A fresh
  visit retains recent tool keys and unit choices only. **Reset** affects
  the active tool, restores its defaults and offers **Undo** until another
  edit or navigation. Update results as values change. Clear results for
  incomplete or invalid inputs and explain invalid values at the field.
- Validate pasted text as well as keyboard input. Keep signed temperatures,
  magnetic variation and field elevations. Show crosswind source, headwind
  or tailwind, the shortest signed wind correction as left or right and
  descent or climb explicitly. Keep 360° for north. Show hours and minutes
  alongside total minutes for durations of an hour or more.
- Use the same station pressure and altitude calculations as METAR for
  pressure and density altitude. Account for field elevation only once.
  Estimate true airspeed from pressure altitude and temperature with
  the instrument, position and compressibility assumptions visible.
- Accept climb gradients in ft/NM or percent. Changing the unit clears the
  gradient and keeps ground speed. In the converter, clear the amount when
  changing categories and keep the last pair for each category. Swap using
  the original measurement without rounding intermediate results. Keep
  calculation, validation and presentation rules covered by unit tests.

## Settings

- Keep Settings in `settings/` with one scrollable Material 3 screen.
  Group **Home airport**, **Startup**, **Display time**, **Location** and
  **Data usage**. Save each choice immediately and let the entire switch
  row toggle. Use two columns when there is room and stack choices for
  large text. Show the local and UTC clocks at the same instant.
- Use `FlightSettings` for the shared defaults and `flightPreferences` for
  the existing app preferences file. Preserve saved keys and value types,
  including **A/FD**, **Weather** and the radius string. Use **Local**
  (device time zone) when no time choice is saved. Honor saved UTC.
  Default to Airports, Favorites when available, GPS on, 30 NM and mobile
  data off. Reread location accuracy on return from Settings.
- Format shared local timestamps with the device zone at the reported
  instant. When offsets change within a range, show both zone labels
  and both times, even if the clocks read the same. Keep UTC explicit
  and preserve localized 24-hour date and interval formatting.
- Choose a home airport with the shared offline airport search field and
  ranked suggestions after three trimmed characters. Keep recent searches
  and favorites out of the picker. Save ICAO with FAA fallback. Resolve
  either saved code and retain it if data is unavailable. Allow the exact
  **TEST** code. Give the picker a separate Navigation 3 entry. Back
  cancels it without changing the airport. A selection returns to Settings.
  Offer **Undo** after setting, replacing or clearing the home airport.
- Link to Settings from the **Home airport** section of Airport Details.
  Show **Change home** when a saved airport is resolved. In Settings, offer
  **Set as home** for a different airport and **Choose another**.
  Keep an unresolved saved code until the user acts.
  Omit the shortcut from the drawer. Return to the original airport and
  recheck the home airport, radius, time and location preferences. Reread
  preferences on entry resume. Apply startup choices on the next launch
  without switching the current home screen or source.

## Time remaining

- Use `remainingTime` in `utils/Expiration.kt` for countdowns to published
  starts, ends and changes, including scheduled windows. Measure from the
  selected preview time or the live clock before rounding.
- At **10 days or more**, show the actual date and time in the preferred
  time zone. Hide countdown chips, including **Starts in**, **Ends in**
  and **Est. end in**. Keep the status and published dates visible.
- From **3 days** to just under **10 days**, show whole days only (`6 d`).
  From **1 day** to just under **3 days**, show days and hours (`2 d 7 h`).
  Below a day use hours and minutes (`6 h 15 min`). Omit zero units and
  use `<1 min` in the final minute. Omit expired and unknown countdowns.
  Keep elapsed observation ages and fetch times separate.

## Database downloads

- Keep **Downloads** in `data/` as one Material 3 screen. On first setup,
  explain why the data is needed and offer **Continue** to the preferred
  home screen once four distinct database types, including the National
  Airspace System, can be opened and have taken effect. On regular visits,
  Back returns to the caller. Keep **Delete all data** in the overflow
  menu with confirmation. Delete only catalog databases and their records.
- Show installed files independently of the network. Group each cycle by
  its exact start and end and distinguish current, upcoming, expired and
  unreadable files. Show dates in the preferred zone and apply the
  [time remaining](#time-remaining) rule. Put available and installed lists
  side by side when width and font size allow. On roomy tablets with one
  list and a common cycle, separate airspace data from PDF indexes.
  Keep each edition's dates, toggle and download order intact.
  Keep the last valid manifest on failure.
  Reuse it for ten minutes. Pull down to force a check.
- From Airport Details, Instrument Procedures and airport-relative Obstacles,
  show the requested database, airport, status, dates and download size
  first. Prefer an effective edition and label a preload explicitly. Keep
  the full inventory accessible. Offer individual updates alongside
  **Download all** without repeating a single available action.
- Use Material 3 `ListItem` for available and installed database rows
  and expandable edition headers. Keep individual downloads on their own
  icon buttons and give transfer progress and cycle dates the full width.
- Mark Instrument Procedures, Chart Supplement and Documents Library as
  **Index only** in available, installed and requested database rows.
  Show where to download individual PDFs separately. Include each installed
  database's contents, size on disk and installation date when available.
  Keep saved PDFs out of database sizes and use compressed bytes for transfers.
- Always ask before downloading databases on a metered connection, even
  when **Use mobile data** is enabled. Confirm the size of the exact
  selection. Show total and per-file
  progress in compressed bytes. Track each database by type and version.
  Keep the screen awake and retain the queue across rotation. Stop or
  leaving the screen keeps completed files. Confirm before leaving an
  active transfer. Reopen completed files before returning. Retry only
  outstanding editions from the selected transfer. After deletion, hand
  off to required setup before showing a page that needs the missing data.
  Both Airports and Weather must wait for the local inventory before
  returning. A pending manifest check alone must not block Back.
  Declare whether each Downloads caller needs an active catalog. Allow
  Back to nationwide TFRs and Checklists after deletion or a catalog
  error. Their feed cache and user database are independent of the
  downloaded catalogs. Keep first-run setup and transfer guards unchanged.
- Stage downloads beside the final file, verify the transfer, SQLite
  integrity and expected tables, then register the edition. Never count
  preloaded data as active until its start. Reopen completed databases
  after a partial install. On app startup, when opening or refreshing
  **Downloads** and after a successful install, remove expired files and
  catalog records only after opening a current replacement of the same
  type. Run this check offline as well. Keep the fallback if the new
  file is missing, unreadable or still upcoming. Test deletion, failed
  downloads and first installation with disposable data.

## Airport lists and maps

- Use one Navigation 3 host in `AirportHost` for Airports home, Search,
  Nearby Airports, Airport Details, its child pages and Switch airport.
  Keep the drawer and device location on home only. Open regular Search
  from home and Nearby Airports. Use the same host for Airport Charts,
  airport-relative Obstacles, Airport and Navaid NOTAMs and the notice map,
  Nearby TFRs and their TFR Details, Nearby Weather, Weather Station Details,
  Settings, the home airport picker, Downloads and About. Recheck dependent data
  on a completed return. Invalidate cached airport queries when the active
  database changes, including repairs with the same filename. Preserve
  controls and pending queries when the edition is unchanged.
- Share `afd/AirportsScreen.kt` between home and airport-relative results.
  Scope each list and search ViewModel to its own entry. Reuse a pending
  or completed lookup across rotation and return. Reread the radius on
  resume and allow retry after a failed lookup without clearing filters
  or sorting. Restore source, tab, filters, sort order, scroll, manual
  camera and selected map card after process recreation. Keep the device
  fix and result rows out of saved state.
- Open Airports on **List**. Share one **Nearby** / **Favorites** segmented
  button across **List** and **Map**. Center it below the toolbar or inside
  it when space allows. Honor the startup preference, using Nearby when
  there are no favorites. Keep each source's filters, sort order, list
  position and map camera independent.
- Pin the **Public**, **Towered** and **Fuel** filter chips between the
  source selector and tabs. Keep them visible while scrolling or panning. Use
  the same filtered airports, toolbar count and **Search** on both tabs.
  Include the total when filtered. Offer **Sort** on List only. On airport
  and navaid lists, keep it disabled while waiting for results or when
  empty so the **Search** action stays in place.
- Open **Nearby Airports** from Airport Details with the same filters
  and tabs, without a source selector. Include the reference airport
  and radius beside the count. Exclude only the reference site from
  the list and count. Keep other facilities at the same coordinates.
  On Map, replace the center dot with the reference airport's symbol
  and FAA label, even when no neighbors match. Give it first priority
  on overlapping taps. Show its usual card without distance or course.
  Opening its details and pressing Back restores the map and card.
  Use the published coordinates and convert field elevation to meters
  for magnetic variation. If the reference is missing or invalid, offer
  Back and Search. Never fall back to the device or ask for permissions.
  Keep the shared Compose toolbar for Airport Details
  and child screens with title, Back and Search.
- Share `afd/map/AirportSymbolRenderer.kt` between the map and its legend.
  Use `AirportBaseColors` from `afd/AirportColors.kt` for identifiers and
  symbols in both themes. Blend 28% sectional ink into towered map labels
  and 14% into non-towered labels. For unknown tower status use `onSurface`
  for identifiers, dark gray for symbols and sectional ink for labels.
  Follow the FAA Chart User's Guide airport symbols (pages 14 and 23–24).
  For a hard runway of at least 1,500 ft, draw the north-up pattern at
  600 ft per dp across airports. Enlarge very short patterns so the longest
  white bar reaches 4 dp and shrink oversized patterns to fit the symbol.
  Apply one scale to all lengths and physical offsets at each airport.
  Preserve stagger and intersections.
  Use 1.5 dp white runway bars on the map and in the legend, both inside
  filled circles and on outlined diagrams. Keep exactly 1.5 dp between
  adjacent white edges of parallel runways. Align each parallel group
  with its longest runway and preserve order and stagger by shifting
  only sideways. On diagrams add a 2.5 dp colored border outside each bar.
  Leave the map visible through enclosed spaces between runway outlines.
  Scale only runway length with the published dimensions.
  When coordinates are missing, use published true headings with schematic
  spacing. Never infer headings from runway numbers.
  Omit grass and turf strips when a field also has paved runways.
  Use outlines at 8,070 ft or for at least three plotted runways.
  Below that threshold keep two runways, including parallel pairs like
  KHWD, in a 17 dp solid disk. Use a 15.2 dp disk for one runway or
  leave it blank if headings are missing.
  Keep the longest runway on the card and label independent of the pattern.
  Use an open ring for other land fields and a double ring for military
  or joint use. Distinguish seaplane bases, mixed land and water fields,
  heliports, ultralight parks, private fields and closed facilities.
  Use a gray ring for foreign fields outside US flight information regions.
  Check the state and compare the boundary center with the FAA center directory.
  Show fuel ticks only on eligible public-use circles with listed fuel.
  Use the beacon's own sunset-to-sunrise schedule for the hollow star.
  Center it at 12 o'clock with just the two lower tips touching the
  circle. Replace only the top fuel tick when fuel is listed. Reserve
  room above the symbol for the star and its halo, including during
  selection. On outlined diagrams use the upper corner with more clearance.
  Key by site number and load all symbol data with the map rows.
  Fit Nearby to the origin and dashed radius ring and Favorites to all
  matching locations, even when a filter changes the set but keeps the
  count. Preserve a manual pan or zoom until the user recenters. Use
  the same legend and recenter controls as Weather.
- Use sectional-style airport labels from the offline catalog. Show the
  FAA identifier at every zoom, including beside the full airport name.
  Keep site numbers for selection. Reserve space for symbols and
  identifiers. Then add field elevation in feet MSL, lighting and
  the longest runway in hundreds
  of feet. Round up at 70 ft. Keep exact lengths on the cards. Use **L** for confirmed
  sunset-to-sunrise lighting and **\*L** for other listed edge lights
  that need verification. Use a dash for missing data and private-field
  lighting. Omit runway figures for heliports and closed facilities.
- As zoom and spacing allow, add name, tower, CTAF, UNICOM, ATIS or
  on-field weather frequency and published right-traffic ends. Mark
  part-time towers with **★** and CTAF with a white **C** on a solid
  disk in the label color. Show a frequency shared with CTAF just once.
  List distinct ATIS and D-ATIS channels in frequency order on the
  detailed map label. Keep the legend in sync. Read additional
  data with the airport results, never while drawing or moving the map.
- Swipe from List to Map and reserve map gestures for panning and zooming.
  Tapping a symbol or any line of its label opens the airport card in a bottom sheet.
  Tapping the card opens Airport Details. Preserve selection on return.
  Clear it on an empty tap, Back, pan, zoom, recenter, source change or
  loss of the selected airport from the filtered results.
- Share the Material 3 airport card and controls across Nearby, Favorites,
  search results and Nearby Airports opened from Airport Details. Show ICAO
  with FAA fallback. Match Airport Details with blue towered identifiers
  and magenta non-towered identifiers in both themes. Give
  **Public** and **Private** the same neutral text style and regular weight.
  Show **Heliport** between the location and use on heliport cards.
  Share the **Military** and **Joint use** badges with Airport Details
  and Instrument Procedures. On list and map cards, replace the use
  label with the badge when present. Keep the location, facility type
  and any subtitle elevation. Let the badge wrap. Read ownership and
  joint use with the airport rows. Keep the badges on cards and out of map labels.
- Place field elevation at the right of the distance and initial course
  line. When there is no distance line, keep elevation in the subtitle.
  Keep the value and ft MSL together when the line wraps.
  For non-operational airports omit elevation
  and show status in place of radio, runway and fuel. Use `surfaceContainerHigh`
  for dark airport cards and `surfaceContainer` in light mode.
- Prefer **Tower** and **Ground** on airport list and map cards, in Airport
  Details and in Communications. Use **TWR** or **GND** when the full name
  would wrap in its cell or add a line to the card. Keep published text
  and service codes intact.
- On towered airport cards, show primary VHF **Tower** and **Ground**
  frequencies from the offline tower3 records by FAA code. Include **ATIS**
  from ATIS and D-ATIS records wherever published, including non-towered
  airports. Show **Multiple** independently for each service with more
  than one distinct VHF frequency. Omit missing services. Keep CTAF with
  UNICOM fallback at non-towered airports or when neither Tower nor Ground
  is available, even if the airport has ATIS.
- Keep the frequencies on their own line. Show the longest published
  runway ID and length in feet on the bottom line with available fuel.
  Match runways by site number, skip helipads and missing or nonpositive
  lengths, and use the first ID in alphabetical order for equal lengths.
  Show either runway or fuel on its own when the other is missing.
- Keep **RP** beside the runway length on all airport cards, including full
  search results and map sheets. Use the same right-traffic ends as the map
  label. List each published end once, including those on shorter runways.
  Show RP only for operational public airports with no tower or a part-time
  tower. Omit it at heliports and when no right-traffic ends are listed.
- At heliports, replace the runway text with the largest helipad's
  published ID and length × width in feet. Match Airport Details' H-prefixed
  pad IDs. Compare positive length × width and use the first ID in
  alphabetical order on ties. Keep the runway when no pad has complete
  dimensions. Exclude pads from **Longest runway** sorting.
- Default to nearest first on both nearby lists, airport name on Favorites
  and relevance on search results.
  Offer **Airport name**, **Identifier** and **Longest runway** on all
  airport lists. Sort **Longest runway** by descending length in feet,
  then airport name and identifier, with missing runway data last.
  Show distance in NM, direction and magnetic initial course on both
  nearby lists and Favorites, using the frequency line's neutral text style.
  Always use the compact **8.2 NM ESE · 103° M** format. In landscape
  and on sw600dp or larger screens, use `screenLayout.isWide`
  to place the airport heading and facts side by side. On full search
  results put the sort order and count beside the filters on wide screens
  and below them on narrow screens or when text is enlarged.
  Nearby and Favorites share the device fix. Keep all saved airports
  regardless of radius. Use existing location access on Favorites and
  omit position when unavailable, without prompting or blocking the list.
  Keep positions out of search results.
- Use the same independent toggle chips in full search results. Start
  with all three off. A tap toggles one chip and shows a check when on.
  Apply all selected filters together. **Public** means public use,
  **Towered** requires a tower on site and **Fuel** accepts any fuel
  listed on the card. Clearing filters keeps the sort order. Keep search
  suggestions and recents working offline and clear old results on a new query.
- In full search results only, hide the filters, sort and count on an
  upward swipe. Use the shared NOTAM and TFR scroll thresholds.
  Bring the controls back on a downward swipe anywhere. A short swipe
  should never leave half a bar showing.
- Keep heart buttons in sync across lists, map cards and Airport Details. Keep the
  48 dp tap target without adding space between the city and distance lines.
  Offer **Undo** when removing a favorite from a list or map.

## Airport Details

- Use typed keys in `afd/AirportRoute.kt` and one stack in `afd/AirportHost.kt`.
  Opening an airport from a list, map or regular search starts a new visit
  identified by site number and position in the stack. Allow a nearby trip
  to revisit a site independently. Back retraces the actual path, including
  the selected airport or navaid map card. Open an FSS outlet's navaid directly.
- Use **Switch airport** from Details and its child pages. Show the current
  airport and, in Communications, the selected tab. Cancelling or picking the
  same site preserves the current page. A different site replaces only the
  current visit. Preserve Frequencies or Contacts when available. From
  Instrument Procedures show the destination in the picker and open the
  new airport's procedures directly, even when none are published. From
  Airport Charts show the active layer in the picker and open that layer
  at the new airport. In **Nearby Obstacles**, center the map on the new
  airport and start its list at the top. Keep the tab, zoom, filters and
  sort order. Back leads to that airport's Details.
  On an airport NOTAM list, the title and chevron open **Switch airport**.
  Show **NOTAMs** in the picker. Keep the fixed preview instant and preset
  when switching. Open the entire new list at the top, clearing the query,
  filters, folded sections, card selections and any key notice jump. Back
  leads to the new airport's Details. Keep switching off navaid NOTAMs
  and the single-notice map.
  On **Nearby TFRs**, open the same picker from the title and chevron.
  Keep the tab, exact preview instant and preset. Clear the search, change
  filters, list position, camera and selected outlines for a different site.
  Back leads to the new airport's Details. Omit switching on TFR Details.
  On **Nearby Weather**, the title and chevron open **Switch airport**.
  Identify Nearby Weather in the picker. Keep List or Map and the sort
  order when changing sites. Reset the scroll position, camera and selected
  station. Back leads to the new airport's Details. Use **Switch station**
  from a station report. Changing stations keeps the airport visit intact.
  From runway, helipad, ILS and navaid screens open the new airport's Details.
  **Nearby Airports** uses regular Search and keeps the originating visit.
- Save only destination keys and small UI state. Share the catalog, airport
  and weather within each visit and keep child reads in each entry's ViewModel.
  Release them on pop or replacement. Restore a child directly from the
  catalog after process death. Keep the toolbar with its destination during
  transitions. Reject repeated taps and outgoing callbacks. Refresh feeds
  and handle database recovery on resume, never from a cancelled Back preview.
- Keep Airport Details in one scrolling Material 3 Compose list. Pair
  related sections side by side on wide screens when the text fits.
  Preserve scroll position and expanded groups on rotation and return
  from linked screens.
- Show the ICAO identifier with FAA fallback in the list's tower color,
  name, location, facility type for non-airports, use, tower status and
  operational status. Keep favorite and map actions together.
  Show a red **Military** badge beside the status in the Airport Details
  header only for private use (`FACILITY_USE=PR`) with Air Force, Navy,
  Army or Coast Guard ownership (`OWNERSHIP_TYPE` codes `MA`, `MN`, `MR`
  or `CG`). Omit it for public or unknown use. Show an amber **Joint use**
  badge only for `CIVIL_MILITARY_JOINT_USE=Y`, including KCHS. Keep
  military landing rights and procedure availability separate.
  Use the shared `AirportToolbar` and derive its subtitle from the visible list.
  Keep **Airport Details** as the toolbar title. When the header scrolls
  away, show the identifier and airport name in the subtitle. Clear it
  when the header returns.
- On airport detail sub-screens, keep the screen title in the app bar.
  For **Nearby Obstacles**, include the airport identifier in the title
  and leave room for the map by omitting the separate heading.
  Elsewhere pin one compact heading from `afd/AirportSummary.kt` below the app bar
  and above any tabs, pager or scrolling content. Show the tower-colored
  identifier and full airport name. Let the name wrap and omit the divider
  below it.
  Add a warning only for a non-operational airport or expired airport data.
  Keep location, elevation, TPA and routine status on Airport Details.
  Keep the airport identity out of the app bar subtitle and scrolling cards.
  In Instrument Procedures continue to look up procedures by FAA code.
  Leave the airport favorite and map actions on the main Airport Details
  screen only. Keep list and map card controls unchanged.
- Show elevation and TPA in feet MSL. Add the published pattern height
  to elevation, or use 1,000 ft AGL and label the TPA estimated. Show
  closed status and expired airport data prominently. Keep the database
  dates in the footer and the offset from the city in Operations.
- Keep **NOTAMs** and **Charts** in the header. Append the conditional nearby
  **TFRs** count so its arrival cannot replace another action under the user's
  finger. **Charts** jumps to **Charts & publications** regardless
  of which notices or weather reports are visible. Leave individual key
  notices tappable.
- In the Communications preview, use the airport lists' `TowerFrequencies` rules.
  Show **Tower**, **Ground** and **ATIS** first at towered airports. Include
  both **CTAF** and **UNICOM** where published and put them first at
  non-towered fields. Open Communications from **All frequencies** or
  **Contacts**. At supported airports put the
  collapsed [D-ATIS](#d-atis) section below the frequencies in the same card.
- In Airport Details only, show a single channel directly. For multiple
  Tower, Ground or ATIS channels, show the distinct frequency count with a
  chevron. Tap to expand the service below the grid, switch services
  or tap the open service to collapse it. Keep the selected service across
  rotation and return from child screens, independent of D-ATIS.
  Flow expanded frequencies left to right in frequency order, wrapping
  as needed. Keep all published uses directly above their frequency and
  align values when some labels are missing. Never infer a missing runway,
  sector, arrival or departure label. Keep **Multiple** on the airport list
  and map cards.
- Group runways and helipads separately, longest first with ID as the
  tiebreaker. Keep each row tappable. Show the oriented runway symbol,
  ID, individual **RP** ends, dimensions, surface and condition. Only
  show crosswinds for current directional winds at the airport's own
  station. Include the station and observation age. Omit saved, stale
  and invalid reports and never calculate winds for helipads.
- After runways and helipads, show **Key NOTAMs** before **Weather stations**.
  Use `NotamDisplay.keyNotams` for active notices followed by those applying
  within 24 hours. Show decoded text or the runway condition summary and
  timing in the preferred time zone. Use `bodyMedium` for all-uppercase
  Key NOTAM text and `bodyLarge` for other previews. Apply the
  [time remaining](#time-remaining) rule to active notices and their
  scheduled windows. Tap a key notice to
  open the full list at that notice, expand its group and highlight it
  briefly. Jump once per launch. If it has expired or disappeared, explain
  and keep the list available. The regular **NOTAMs** action, Services and
  ILS open at the top. Hide the section after a successful check with no key notices.
- Preview the three closest distinct weather stations using the same
  `WeatherStationCard` as the Weather list, one card per station. Use the
  available column width for the wide layout. Request only their METARs
  through the shared Weather cache and honor the mobile data setting.
  Measure from the airport. Show **On-site** for its own station or zero
  distance. Mark other stations with known positions **Off-site** and
  compare their published elevations with the airport in feet when both
  are available. Use the same labels on airport-relative Weather lists
  and map cards. Keep alternate frequencies and the Weather favorite action.
  Tap the phone for the dialer or the card for station details. Offer
  **Nearby weather** beside the heading whenever the airport has a valid
  position, even with three or fewer stations. Explain missing coordinates
  in place of the preview. Keep the complete station list for the same
  radius. Share a visit's `WeatherSession` across the preview, runway winds,
  Nearby Weather, station reports and station picker.
- Start a pull at the top to refresh weather, NOTAMs and nearby TFRs
  together. Include D-ATIS only while expanded. A swipe back to the top
  must leave the feeds alone. Keep the last readable results on failure,
  mark saved weather and show the original timestamp for saved notices.
  Offer a separate retry for each failed
  section. Recheck shared caches on return. Update ages, runway winds,
  key notices and TFR counts every minute without network requests.
  Previewing NOTAMs or TFRs leaves their visit history unchanged.
- Keep operational remarks visible with the weather preview. Group the
  Chart Supplement, instrument procedures, **VFR & IFR charts** and nearby
  Class B graphics under **Charts & publications**. Show one
  graphic per Class B area. Explain unavailable publications without a
  tap target. Keep **Nearby facilities** relative to the selected airport.
  Use Material 3 `ListItem` for airport links, landing areas and FSS
  outlets. Give only rows with a destination a chevron and button role.
  Keep the full width below the outlet name available for frequencies.
- End **Nearby facilities** with **FSS outlets** below Airports, Navaids
  and Obstacles. Show the outlet count and configured radius. Start collapsed
  and remember the expansion independently on rotation and return. For no
  matches, show **None within 30 NM** using the actual radius, without a
  tap target. Distinguish unavailable data from an empty result.
- Read the offline COM outlets with Airport Details. Use the outlet
  coordinates and the unrounded distance from the airport, nearest first.
  Show **On-site** below 1 NM and the usual compact distance, direction
  and magnetic course elsewhere. Show the outlet ID, location, radio call
  and all distinct channels in published order, including R/T suffixes.
  Keep frequencies together to the right of the radio name when they fit.
  Otherwise move them below the name and wrap between channels as needed.
  Keep the assigned station and phone numbers in **Services**.
- Link directly to Navaid Details only for one matching non-VOT facility
  using the associated navaid ID. Show its tuning separately. Mark the VOR
  frequency **T** only for a voice-equipped VOR, VOR/DME or VORTAC with
  a receive-only outlet channel and no explicit transmit channel. Preserve
  separate outlets even when they share an ID.
- Start **Operations**, **Services**, **Ownership and contact**,
  **Additional remarks** and **Sunrise and sunset** collapsed under
  **Airport information**, in that order. Let each
  expand independently and bring newly opened rows into view. Keep
  **Home airport** and the airport database dates outside those groups.
  Return from Settings to the same airport and refresh the home airport.
  Show distance and initial magnetic bearing from home. Apply the magnetic
  variation at each end of the trip. Show the final bearing only for a
  change of at least 10° using the shorter angle across north.
- End **Operations** with **Attendance** below a divider. Show it inline
  across the full width, without a second expansion or a child screen.
  Read offline schedules by airport site number in sequence order. Use
  one fact row for a simple status or put the season and days on the left
  and 24-hour times on the right. Preserve overnight periods, time zone
  suffixes, exceptions and unclear text. Never infer live attendance.
  Keep A17 remarks below the schedules, even when no hours are listed.
  Show **Not listed** only when both schedules and remarks are missing.
  Keep explicit **Unattended** and unavailable data distinct.
- Keep **Services** inline in **Airport information**, with one expansion
  and no child screen. Read the airport row once with the other details.
  Show fuel, airframe and powerplant repair, storage and the published
  bottled and bulk oxygen pressures. Keep **None listed** for missing
  fuel or repair data. Omit missing storage and absent oxygen supplies.
  Wrap distinct additional services in non-interactive chips.
- Show FAA region, ARTCC, NOTAM facility and explicit NOTAM D availability.
  Show the responsible and boundary ARTCCs separately when they differ.
  Use the responsible ID for ATC contacts. Only use the boundary ID for
  contacts with older databases that lack the responsible columns.
  Tap the facility to open the selected airport's NOTAMs. Show the assigned
  flight service station and its local and toll-free entries using
  Communications' dialing and Alaska rules. **All contacts** opens
  Communications on **Contacts**. Keep clearance, regional and national
  contacts there. On wide screens put field services on the left and FAA
  and flight service on the right when text fits.
- Keep **Ownership and contact** inline below **Services**. Show ownership
  and facility use separately. Read the manager and owner from the same
  offline airport row, manager first. Pair them when the width and text
  size allow. Keep names and mailing addresses selectable. Share the
  phone display and dialing rules with Communications and keep both
  roles on its **Contacts** tab.
- Show a matching phone or complete mailing address once below both
  roles. Combine **Manager and owner** only when the name, full address
  and phone all match and are present. Keep role-specific remarks even
  when a field is missing. Match A11, A12, A12A and A13 for the owner
  and A14, A15, A15A and A16 for the manager exactly. Leave A110 remarks
  in **Additional remarks**.
- Read the site's airport remarks once. Keep operational, attendance and
  contact notes with their sections. Leave runway, helipad and airport
  lighting notes in landing area details. In **Additional remarks**, keep
  aircraft activity notes and omit the **Aircraft operations** page and
  its counts. Sort field codes and sequences numerically so A110-2 precedes
  A110-10. Omit blank notes and exact repeats of the main **Remarks** card.
  Preserve the published wording and separate notes from distinct fields.
- Show the **Additional remarks** count beside the chevron and omit the
  row when empty. Keep the selectable bullets in one full-width column
  within the main list. At ten or more notes, offer **Find** when expanded.
  Match literal text without regard to case, highlight each occurrence
  and count matching notes. Keep the query on rotation and return. Reset
  it when closing Find or collapsing the section.
- Keep **Sunrise and sunset** inline even when there are no additional
  remarks. Preview sunrise and sunset in the preferred time zone. Label
  them individually when sunset occurs first or only one event occurs.
  Expand to compare the current time, civil dawn, sunrise, sunset and
  civil dusk in airport local time and UTC, preferred column first.
  Mark previous and following dates. Pair the table with **Night flying**
  on wide screens when the text fits.
- Calculate solar events offline for the airport's calendar date using
  the actual offset at each event. Use UTC alone and explain when the
  airport zone is unavailable. Omit calculations without coordinates.
  Use the Airport Details clock for current time and status. Recalculate
  the daily events on a change of airport or date. Distinguish continuous
  daylight, a sun below the horizon all day and missing civil twilight.
- Show calculated time windows, never an assessment of pilot currency.
  For **Flight logging** under 14 CFR §1.1 use civil dusk to civil dawn.
  For **Passenger night currency** under 14 CFR §61.57(b) use one hour
  after sunset until one hour before the following sunrise. Compare
  instants across midnight and daylight saving changes. Omit empty
  intervals, identify unavailable boundaries and show the next known
  change in the preferred zone. Keep NOTAM scheduling independent.

## Airport Charts

- Keep one **VFR & IFR charts** entry on Airport Details. Include the
  published sectional name when present. Explain missing coordinates
  without a tap target. Open the airport's VFRmap sectional (`sectc`)
  at zoom 10. Keep the provider's chart selector, including Low IFR and
  High IFR, and its search, zoom controls and attribution.
- Keep the Material 3 viewer in `afd/chart/` as an Airport Charts entry.
  Shorten the title to **Charts** when space is limited. Pin the airport
  heading below the toolbar. **Switch airport** carries only the selected
  layer and supported zoom to the new airport. Center on its coordinates.
  Allow switching even if the airport or its coordinates are unavailable.
- Keep one WebView per entry across rotation, resizing, full screen and
  picker visits. Detach it from the old window and release it on pop or
  replacement. Restore the viewport, full screen and bounded provider
  history after process recreation. In full screen hide the app bar,
  airport heading and system bars. Back exits full screen, then steps
  through provider pages before returning to Airport Details. Restore
  system bars on departure and leave ordinary Back previews to Navigation 3.
- Use `ui/ChartWindow.kt` with Compose's `LocalWindow` for both chart
  viewers. Hide system bars only while full-screen Airport Charts is
  resumed. Apply Weather's light or dark bar icons to its dialog window.
- Use the shared fit icon to recenter on the airport. Never use device
  location. Recenter and **Share chart link** use the airport's coordinates
  with the live layer and zoom. **Open in browser** and **Reload** use the
  viewed area or provider page. Keep only HTTPS VFRmap pages in the viewer.
  Offer **Retry** and **Open in browser** for offline starts, page failures,
  timeouts and WebView failures. Keep a loaded chart visible through a
  connection loss or individual tile failure. Use the shared map offline
  warning above attribution without resizing the chart.
- Keep mixed content blocked. For VFRmap's street layer, upgrade only
  legacy OpenStreetMap raster tile image paths to the canonical HTTPS
  host. Preserve provider attribution, normal browser caching and the
  FlightIntel user agent.

## Chart Supplement and Class B graphics

- Keep the publication rows inline in **Charts & publications** on Airport
  Details. Put the Chart Supplement and any **Supplement notices** first,
  then Instrument procedures, VFR & IFR charts and nearby Class B graphics.
  Match the offline Supplement index by FAA code. A missing index offers
  **Downloads** without blocking Airport Details. Distinguish an airport
  with no published page. Show the region and page when identifiable.
- Keep the existing `dafd` schema. In `tool/load_dafd_metadata.pl` retain each
  distinct PDF per listing in published order, main page first. Preserve
  shared pages and multiple regional listings. Read older indexes too.
  Show notices only for indexed PDFs and keep them separate from NOTAMs.
  Run `prove tool/t/chart_supplement.t` after importer changes.
- Use the Supplement's own published times, preferred time zone and
  [time remaining](#time-remaining) rule. Warn before opening an expired
  or upcoming edition. Offer **Downloads** for expired data. Retire only
  earlier edition directories after verifying a PDF from a current edition.
  Keep Class B graphics within 50 NM of the airport, nearest area first.
  Show one per area and the saved age. Require a fresh copy after 24 hours.
- Keep publication handling in `aeronav/`. The whole row downloads and
  opens one PDF or opens a saved copy offline. Allow individual requests
  on mobile data. Show progress or **Retry** on that row, retain transfers
  through rotation and open only the last requested file on the originating
  screen. Preserve scroll position on return. Offer to find a PDF viewer
  if none is installed. Share HTTPS transfer and PDF checks with Instrument
  Procedures and follow the storage rules under Reliability and Android vitals.

## Instrument Procedures

- Host `AirportRoute.Procedures` in the Airports stack. Reuse the visit's
  airport overview or read just the heading by site number when restored.
  Query d-TPP by FAA code. Recheck availability on return to Airport Details.
  Show **None available** only after a successful lookup. Offer **Downloads**
  for a missing catalog and **Retry** for unreadable data.
- Keep the screen in `aeronav/` with the shared airport toolbar, pinned
  airport heading and a single ordered chart list. Shorten the title to
  **Procedures** when space is limited. Keep **Switch airport** separate
  from **Find a procedure**. Pin Find as the cycle card scrolls away.
  Share the **Military** and **Joint use** badges with Airport Details.
  Show them once in the pinned airport heading, including during Find.
  Keep them independent of d-TPP, chart badges and search results.
  Use the shared side-by-side search layout above a landscape keyboard
  when space is short. Show the cycle, volume and validity dates in the
  preferred zone. Put the saved and total file counts in the label only.
  Keep counts off **Download all** and **Retry**. Put deletion in the overflow menu
  with confirmation. Show expired and upcoming warnings during search as
  well, and ask before opening charts outside their effective interval.
- On tablets with room, put the cycle, saved file totals, Find action and
  **Jump to type** index beside the charts. Count visible chart entries
  per type, including charts that share a file. A jump opens that group
  without closing other groups. During Find, index only matching groups
  and leave the original list and index positions intact.
- Group charts by type and keep FAA sequence order within each group.
  Preserve the published names in `bodyMedium`, procedure codes in
  `bodySmall` and Added, Changed and Deleted badges. Leave deleted entries
  visible and disabled. Show a searchable **Helicopter** badge for the
  whole word **COPTER** or **HELICOPTER** anywhere in the published
  chart title, including parenthesized departures. The FAA retired the
  d-TPP copter field. Keep each chart in its original group.
  Find immediately matches all terms in any order
  against names, codes and categories, including short runway identifiers.
  Ignore case and punctuation. Match category terms at word starts so
  **MIN** finds Minimums without including all Terminal Arrivals.
  Highlight matching text, show the result count and reveal all matching
  groups. Restore the previous sections and list position when Find closes.
  Save the query, folded groups and both scroll positions across recreation
  and return. Briefly highlight the exact row opened in the PDF viewer.
- Count distinct published PDFs, keeping separate chart entries that
  share a file. Keep shared legends when deleting airport charts. Use
  the same chart storage and PDF validation for airports and volumes.
  Open saved copies offline. A tap during a batch puts the chosen PDF
  next and opens only the last one requested. Keep Stop visible and the
  screen awake during a batch. Retain completed files on stop or failure,
  retry only missing files and verify deletions. Keep single-chart mobile
  downloads and ask before bulk transfers on metered connections when
  **Use mobile data** is off.
- Scope the ViewModel and download queue to the Procedures entry. Keep
  work through rotation, the airport picker and an external PDF visit.
  Leaving or replacing the entry cancels queued work. Keep completed
  files. Only the resumed entry can confirm or launch a PDF. Recheck the
  selected row and its saved file after validation, including shared pages.

## Chart Downloads

- Open **Chart Downloads** from **Charts** in the shared drawer. Keep
  one scrolling list of terminal procedure volumes in `aeronav/`, with
  two columns when pane width and font size allow. Reuse the Instrument
  Procedures cycle dates, warnings, time preference and PDF storage.
  Link to Downloads for expired or unavailable data.
- Group volumes by the region prefix of the FAA volume code. Put the
  home region first and open it initially. Put the home volume first
  within it with a neutral **Home** badge. Otherwise order by code.
  Keep each region independently expandable with its volume count.
  Preserve the open regions across rotation and temporary visits.
  When a tablet has room, place cycle details, notices and a scrollable
  region index beside the volumes. Show the completed volume count for
  each region after its scan. A region shortcut opens that group and
  scrolls to it without closing others or starting a transfer. Start
  regions open with the index and only the home region open on compact
  layouts. Explicit choices persist across layout changes.
  Resolve saved FAA and ICAO identifiers.
  Use the shared offline airport picker with a three-character minimum.
  Show the volume beside each suggestion using its FAA code. Selecting
  an airport opens its region, scrolls to the matching volume and
  highlights it without downloading it.
  Explain missing procedures. Keep the Settings-only TEST option out.
- Count each distinct, published, valid PDF in its volume once, including
  charts saved from airport pages. Show saved counts and **X MB of
  storage used** for each volume and each collapsed region. Use tenths
  of a megabyte and **<0.1 MB** for smaller files. Wait for all volumes
  before showing regional totals. Keep **Download**, **Resume** and
  **Retry** separate from the counts and sizes. Confirm transfers and
  overflow deletions. Verify deletions and keep shared legends. Directory
  checks must never evict charts. Retire only earlier editions after
  opening a current catalog. Preserve upcoming editions.
- Run one volume at a time. Keep progress and **Stop** above the list
  and search results and keep the screen awake. Rotation retains the
  batch. Stop or leaving the screen finishes the current file and keeps
  completed charts. Queue only missing or damaged files. Check the
  network before each transfer. Require **Use mobile data** for volumes
  on metered networks. Distinguish offline, unavailable storage and
  failed transfers, and offer a way to resume or retry.
- Keep the airport lookup on the Chart Downloads entry so **Stop** stays
  available. Back closes the drawer before the lookup. Opening a shared
  page stops the batch after the current file. Reorder the home volume on
  return from Settings without rescanning the PDFs. Restore the selected
  airport, confirmation and retry actions only for a matching cycle and
  volume. Recheck the airport's volume after a catalog repair.

## Airport communications

- Keep Communications in `afd/communications/`. Open **Frequencies** from
  **All frequencies** and **Contacts** from **Contacts**. Show pinned tabs
  and allow swiping when both pages have content. Otherwise show the one
  available page. Keep the shared airport heading above both tabs and
  the airport data dates at the end of each page. Shorten the title to
  **Comms** only when screen width and font scale leave too little room.
  Preserve the selected tab, both scroll positions and independently
  expanded groups on rotation and return.
- List local channels inline with Tower, Ground and ATIS or D-ATIS first at
  towered fields and CTAF and UNICOM first elsewhere. Combine shared CTAF
  and UNICOM. Keep primary before secondary, retain channel suffixes and
  every published assignment, and never infer a runway, sector or facility.
  Match satellite services by site and the controller by facility ID.
  Keep the center frequency's altitude, charted status and notes with
  its exact facility, site, type and channel.
- Show each season on its own row under the ATC service, with the published
  period on the left and 24-hour times such as **07:00–22:00** on the right.
  Preserve the published order and time basis. Keep the original text
  when a date range, time or qualification is unclear. Show each ATIS
  purpose and expand a standalone **24** to **24 hours**. Keep approach and
  departure, center frequencies, emergency channels and remarks visible.
  Start airspace and radar, additional frequencies and UHF collapsed with
  counts. Keep UHF emergency channels with the other emergency channels.
- Group airport contacts, ATC offices, clearance delivery and flight
  service. Keep regional and national contacts collapsed. Distinguish
  duty and business offices and retain all roles for shared numbers.
  Keep clearance conditions with the applicable phone numbers. Open the
  dialer only for an unambiguous number. Keep other entries readable.
  Share `Phone` from `afd/communications/ContactContent.kt`. Let
  Communications and Services dial from the whole `OptionalActionListItem`.
  In Ownership, wrap only the dialable number in a clickable Material 3
  `Surface` so names and addresses stay selectable.
  Verify special service numbers against the FAA Chart Supplement and
  honor regional and Alaska exceptions.

## Runway and helipad details

- Keep the Material 3 detail screens in `afd/runway/`. Use the selected
  runway or helipad ID in the toolbar title. Show the landing area
  below the airport heading. Keep the airport status and data dates.
  Keep the scroll position on rotation and return from ILS details.
- Compare both runway ends in published order. Stack them when text or
  screen width requires it. Omit empty rows and use a dash for a missing
  value opposite a published one. Keep zero and negative elevations.
  Open the correct end's ILS and keep all arresting devices with their end.
- Always show published declared distances, threshold crossing height,
  touchdown zone elevation, LAHSO and centerline and touchdown lights.
  Keep the distance definitions available in the info sheet. Never infer
  missing distances from runway length.
- Share Airport Details' current on-field wind and gust factor. Show
  headwind or tailwind and crosswind for each end, with station and age.
  Helipads show only their own details and applicable remarks.
- Group remarks by runway, end or helipad and keep shared airport lighting
  notes. Match the full identifier, including internal hyphens, after
  removing only a space followed by a trailing sequence number, as in
  `A33-10/28 1`. Omit an obstruction remark only when the same end's **Obstructions**
  section covers it in full. Retain other objects, different measurements,
  qualifications and remarks with no matching structured obstruction.

## ILS details

- Keep the Material 3 landing system screen in `afd/ils/`. Match the
  airport site, selected runway end and published system type across all
  six ILS tables. Show the type and end in the toolbar. Put the ILS
  summary below the airport heading. Show the airport status, database
  dates and a link to the airport's full NOTAM list.
- Lead with the identifier, category, localizer frequency, magnetic course,
  glide slope angle and DME channel where available. Preserve fractional
  courses and mark localizer course width as estimated. Keep back course
  restrictions separate from localizer status.
- Move an unambiguous standalone ILS classification remark into the
  summary as **Class**. Omit a redundant category, but keep both when
  they differ, including **CAT IIIB** with **Class IIIE**. Keep the
  published category as the fallback. Leave conflicting codes, conditions
  and other operational remarks intact.
- Keep equipment and remarks expanded. Pair localizer with glide slope
  and DME with marker beacons when space allows. Omit decommissioned
  components, missing fields and the `01/01/1901` placeholder date.
  Never turn missing marker distances into zero. Keep locator beacon
  frequencies in kHz and preserve the published order of remarks.
- Show each component's database status and effective date. Flag
  restricted and VFR-only components in amber and shutdowns in red,
  naming the affected equipment in the summary. Never infer live
  availability from the database or the system name.

## Nearby Navaids and Navaid Details

- Keep both screens in `afd/navaid/`. Measure from the selected airport
  using the nearby radius preference. Pin the compact airport heading above
  **List** and **Map**. Show count and radius in the toolbar. Open on List
  with all types together, nearest first. Offer Identifier, Name and Type
  sorting on List. Keep the list position, order, tab, camera and selected
  facility on return from details and on rotation.
- Reuse the navaid card on both tabs. Show the facility symbol, complete
  identifier, applicable Morse code, name, type, frequency with MHz or kHz,
  and channel where published. Use neutral text for distance, direction and
  magnetic course from the airport. Calculate the radial toward the airport
  at the station with its published variation, only for VOR, VOR/DME,
  VORTAC and TACAN. Omit directions at zero distance.
- Share `afd/navaid/map/NavaidSymbolRenderer.kt` across the map, legend,
  cards and details. Share label placement with the airport map through
  `ui/map/SectionalLabels.kt`. Reserve symbols and
  identifiers before adding tuning, name and Morse code. Keep the legend
  in sync and let repeated taps cycle through overlapping stations.
- Open the exact selected catalog row. Check the identifier, type and name
  when reading it again. Link each NAV2 remark to the preceding matching
  NAV1 row during import. With older catalogs, warn when multiple stations
  share the identifier and type used to match remarks. Preserve separate
  two-character VOR and DME service volumes. Mark an old truncated **V**
  as incomplete. Group unambiguous FSS frequencies and retain R/T suffixes.
  Keep published limitations visible and link to the navaid's NOTAMs.
  Distinguish absent data from published zeros and explicit negative flags.

## Airport and Weather search

- Share `SearchBarDefaults.InputField` and the recent search list in
  `ui/FacilitySearch.kt`. Keep the field expanded within the existing
  Navigation 3 search and picker pages. Let each page own Back and results.
  Both searches require three characters after trimming. Show recent
  searches when empty and a hint at one or two characters. Skip lookups
  and history writes below the minimum. Keep the field editable and
  restore the query, list position and keyboard dismissal across rotation
  and return from details.
- Keep the five most recent submitted queries and selected facilities
  in each history, newest first. Preserve existing airport entries under
  `recent_searches` and use `recent_weather_searches` for stations.
  Repeating a query or selecting the same facility moves it to the top.
  Recent text reruns the search and a facility opens its details.
  Support individual removal and clearing just the current history.
  Typing and favorite changes leave history alone.
- On Airports, show up to 50 compact suggestions with favorite buttons
  and the usual tower colors. Search and **View full results** show
  all matching airport cards with filters and sorting. Rank exact FAA
  and ICAO codes first, then code prefixes, then name and city matches.
  Fetch radio and runway details only for full results. Weather keeps
  its live station results with favorite and map actions. In a short,
  wide window, put airport and station results beside the field so the
  keyboard leaves room to choose a result. Compact airport suggestions
  and the current airport heading when the keyboard limits the height.

## Weather lists and maps

- Use the Navigation 3 host in `WeatherHost` for Weather home, search,
  station-relative results, station details, the station picker, Settings,
  the home airport picker, Downloads and About. Keep
  the drawer and device location on home only. Use the same screens within
  `AirportHost` for airport-relative weather. Rebuild the origin from
  the airport site number, using published coordinates and elevation in
  meters. Recheck the radius on resume. For an invalid airport origin show
  an inline message, Back and Switch airport. Never substitute device location.
- Keep only IDs, the starting tab and fixed origin data on the back stack.
  Use a separate ViewModel for each list or search entry. Preserve the
  source, tab, sort, scroll, map camera, selection and search state on
  return and recreation. Keep tab changes out of Back history. Guard
  against repeated taps and cancelled Back gestures.
- Share the offline station index and METARs by station ID through
  `WeatherSession`. Join overlapping observation requests. A cache read
  must never block an explicit refresh. On return check the METAR cache
  and mobile data preference for the selected source.
- Share `FacilityQueries` with Airports. When the active NAS database
  changes, including a same-name repair, refresh Favorites even without
  location. Requery Nearby on the next valid fix. Rebuild the station
  index on demand and reuse observations by station ID. Keep the manual
  camera and any valid selected plot. A pending or failed lookup must
  not clear the selection. Preloads and unrelated updates leave the
  current station queries alone.
- Open Weather on **List**. Share a single-choice **Nearby** / **Favorites**
  segmented button across **List** and **Map**. Use the existing startup preference
  and start on Nearby if there are no favorites. Keep the scroll position,
  sort order and map camera independent for each source. In Airport Details,
  **Nearby weather** beside Weather stations opens the same tabs for the selected
  airport without a source selector. Start on List with nearest first.
  Show **Weather near KTTN** with the airport's ICAO or FAA identifier
  and the station count and radius below. When no stations are in range
  offer **Switch airport** on List and keep the radius ring on Map.
  Where shown, disable **Refresh** until there are reports to request or a lookup to retry.
- Open **Search** from either Weather home tab and offer a shortcut when
  Nearby or Favorites is empty. Search the installed
  station catalog in `wx/search/` without GPS or report downloads. Match
  station and FAA IDs first, then identifier prefixes, station names,
  airport names and cities. Use the full ICAO link for each station
  (PAFA is FAI). For a US K-prefixed sensor with no ICAO airport link,
  accept a matching FAA code and state. Skip retired sensors and show
  each station once, including stations without a US sensor record.
- In search, tap a row for station details, the heart for weather favorites
  with **Undo** on removal, or the map icon for **Nearby Weather**. Open
  that map at the station, use the configured radius and keep both tabs
  relative to the station. Show **On-site** at zero distance and omit
  the course there. When stations share a location, show the searched
  station first by distance and on the first tap of its map symbol.
  Preserve the query and result position on return. Keep Weather home's
  source, tab, scroll position and map intact.
- Share `wx/WeatherStationCard.kt` across lists, map sheets and Airport
  Details. Reuse its heading, card and favorite action in offline station
  search with the map shortcut and no report lookup. Use the same wide
  list layouts as Airports and share the sort menu and favorite button
  through `ui/FacilityLists.kt`. Weather favorites are station IDs, separate
  from airport favorites. Identify the weather station in the heart's
  accessibility label and weather favorites in the removal message. Sync
  with station details and offer **Undo** on removal from every station card.
- Respect the nearby radius and exclude uncommissioned stations. Airport
  results use the airport as the origin. Use the device fix for both home
  tabs and keep every favorite even outside the radius. Never require a
  location prompt on Favorites. Show compact NM, direction and magnetic
  course with neutral styling. Keep elevation when location is unavailable.
- Keep the station ID, name, city and state, exact sensor type, weather
  frequency and tappable phone number. Keep the frequency on the left
  and the phone number on the right even when no frequency is listed.
  Open the dialer without calling.
  Use one flight category color for both sky cover and wind barb, including
  in Airport Details. Keep the category text label. Show visibility, ceiling or sky,
  significant weather, reported wind and gusts, temperature and dew point
  in °F, and altimeter in inches of mercury. Use the same neutral text
  style for the visibility and wind lines. Omit missing values.
- Keep a single Material 3 toolbar and source selector above the **List**
  and **Map** tabs, outside the pager. Center the selector on its own row
  below the toolbar, or in the toolbar when the width and font size allow.
  Show the selected source's full count in the toolbar subtitle on both
  tabs, including stations without reports and those outside the map view.
  For a map opened from station search keep the station ID and radius
  beside the count.
- Show **Sort** on **List** when there are results. Mark the current
  order. Keep **Refresh** on **Map** and in list states without the pull gesture.
  Offer **Nearest first**, **Station name**, **Flight category** and
  **Latest observation**. Sort flight categories in LIFR, IFR, MVFR,
  VFR, Unknown order, then by distance and station name. Put missing
  observation times last. Default to nearest first on nearby lists and
  name on Favorites. Disable distance sorting without a fix.
- Show the same stations and observations on both tabs. Share the METAR
  cache through `wx/metar/MetarRepository.kt`. Use the 30-minute download
  interval and respect the mobile data setting. Refresh the selected source
  from the **Map** toolbar or pull down on **List**. Switching tabs, sorting and
  moving the map must not request reports. Key updates by station ID.
  Keep the last valid observation and original file age
  on failures, missing or older reports. Label saved fallbacks on both tabs
  and keep them out of Airport Details runway wind calculations. Use the
  observation time for the card's age and sort order. Update ages every
  minute without a network request and mark observations older than three
  hours **Stale** in amber.
- Keep station plots in `wx/map/`. Fit Nearby to the device or airport
  and its dashed radius ring. Fit Favorites to all station locations.
  Label the airport in a clear space without covering station symbols,
  duplicating an on-site ID or interfering with map controls and cards.
  Keep the shared map controls clear of the scale.
  Let the user swipe from List to Map and reserve map gestures for panning
  and zooming. Tapping a station opens its card in a bottom sheet. Tapping
  the card opens station details. Preserve selection on return. Clear it
  on an empty tap, Back, pan, zoom, recenter or source change.
- Resolve flight category colors through `wx/FlightCategoryColors.kt`.
  Use `FlightCategory.baseColor` for station plots and their legend in
  both themes. Use `FlightCategory.contentColor()` for station cards,
  badges, decoded reports and the TAF timeline. Keep the category
  separate from the reusable sky and wind geometry.
- Keep the sky cover symbol at 18 dp at every map zoom. Reserve its full
  size and halo before adding details. Hide labels and wind barbs as
  needed to fit the available space. Use one flight category color for
  sky and wind. Add the full aviation station model as zoom and spacing
  allow. Distinguish saved, stale and missing reports. Use the same
  Compose Canvas renderer in `wx/map/StationPlotRenderer.kt` for the
  map and its legend. Use the drawn wind geometry for spacing.
  Record a new plot when its observation or detail level changes.
- Share the Compose wind barb renderer in `wx/utils/WindBarbRenderer.kt`
  across station plots, station cards, decoded METAR, TAF and PIREP
  measurements, METAR history and Winds Aloft. Let `WindBarbRenderer`
  position, scale and rotate both icons and station plot barbs. Use
  `drawSymbol` for chart barbs, calm rings and wind labels, and
  `WindBarbIcon` for standalone icons. Keep the shared time guide and
  selection ring in the history chart.
  Use true directions on the map and in
  Winds Aloft. Keep the declination adjustment on card and report icons.
  Preserve exact speeds in text. Round only the symbol to the nearest
  5 kt using `wx/utils/WindBarb.kt`, including multiple 50 kt pennants.

## Weather station details

- Keep tab-specific code in the matching package under `wx/` and mirror
  this structure in the tests. Use `metar`, `taf`, `pirep`, `windsaloft`,
  `gfa`, `sigmet`, `progcharts` and `icing`. Put shared weather calculations,
  formatting, station queries and cache helpers in `wx/utils/`. Keep the
  shared chart models, controls, viewer and loading code in `wx/chart/`.
  Keep the pager and shared station and report components in `wx/`.
- Use `WeatherLoading` in `wx/WxReport.kt` for METAR, TAF, PIREPs,
  Winds Aloft and the Prog Charts forecast schedule. Label the initial
  spinner with the loading message. On retry, show that message only when
  there is no readable data. Let `FlightIntelPullToRefreshBox` draw the
  single refresh bar. Keep saved reports and successful empty PIREP results
  visible during refresh.
- Use a Material 3 toolbar and pinned scrollable tabs in Weather details.
  Keep the Compose pager in order from **METAR**, **TAF**, **PIREP** and
  **Winds Aloft** through **GFA**, **SIGMETs**, **Prog Charts** and **Icing**.
  Tap directly to a page or swipe between neighbors. Only the settled
  page in the resumed entry starts automatic loads. Preserve each page's
  scroll position and selections even when rotating on another tab.
  Keep report state with the station entry and chart state with the
  details visit.
- Open stations on **METAR**. On the first four tabs show **Weather · KTTN**
  with the selected ID and a **Switch weather station** search action.
  Keep the ID when space is tight. A different TAF issuer belongs in the
  report header. On the four chart tabs show **Weather** alone.
- In **Switch station**, show the current station and report. Reuse the
  offline search, recents and hearts with an independent query and no
  nearby map shortcut. Choosing the same station or cancelling leaves
  the report intact. A new station replaces the current details on the
  same report tab. Keep chart selections and zoom across station changes.
  Back returns directly to the original results, map card or airport.
  On return to the airport-relative list, briefly outline the station
  that opened details and keep the scroll position. On Map restore the
  original card and camera. Back dismisses the card before leaving Map.
- Put the reporting station's header first in the scrollable content of
  **METAR** and **TAF** only. Share the observation and favorite when both
  reports use the same station. Keep the heart in sync with Weather favorites.
  Put the observed flight category at the left of the contact row. Group
  the available frequencies next to the tappable phone on the right.
  Keep the phone right-aligned even without a frequency.
- On **METAR** opened from Airports, show **On-site** or **Off-site** with
  the airport ID and name, distance, direction, magnetic initial course
  and known elevation difference. Treat zero elevation as a real value.
  Keep that reference in both modes and after switching to any station,
  even outside the nearby radius. Omit it without a valid position.
  Measure a different **TAF** issuer from the METAR station as usual.
- Include the selected station ID in the **PIREP** search radius.
  Above **Winds Aloft**, keep the station name, ID and labeled elevation
  on one line when they fit. Allow wrapping for long names and large text.
  Start chart tabs with their controls directly below the tabs.
- Show **Weather** once in the METAR overview, per TAF forecast group
  and per PIREP. Keep additional conditions and their icons right-aligned
  below the first reading in report order.
- Start raw Weather reports expanded on tablets and collapsed on phones,
  including current and historical METAR and SPECI, TAF and each pilot
  report. Use `rememberRawReportExpansion` in `wx/WxReport.kt`. Follow
  `screenLayout.isTablet` until the user toggles a report. Keep that choice
  across rotation, resizing and tab switches. Keep **Copy** and **Share**
  available for the original text in either state.
- In **METAR**, show the decoded overview first, with the observation date,
  time and live age. Honor the local or UTC display preference for both
  the observation and the separate fetch time.
  Omit missing readings and calculations without all their inputs. Keep
  the overview and raw text together on wide screens.
- Show **Ceiling** in the METAR overview only when reported. Omit the
  sky row otherwise. List every reported layer in **Sky & weather** in
  report order, including the layer that sets the ceiling.
- Show the whole-degree temperature and dew point from the METAR body in
  the overview. Show the hourly T group's tenths separately in **Temperature
  & humidity** when reported. Use the most precise available readings for
  relative humidity and density altitude. Keep the original METAR intact.
  Label density and pressure altitudes with the actual reporting station ID.
- Use the lists' METAR repository, interval and saved and stale labels.
  Individual stations can fetch on mobile data. Pull to refresh just this
  station. Keep the last valid report on failure with a warning and retry.
  Never pass a saved fallback to Airport Details for runway winds.
- Keep **Current** and **History** inside the METAR tab. Default to Current.
  History must remain reachable without a current report. Only request
  history for a visible History view. Fetch 24 hours once and filter the
  6, 12 and 24-hour ranges locally, ending at the download time. Default
  to six hours and the latest observation. Preserve selection across
  rotation and tab changes. Show the actual observation span and fetch
  time in the preferred zone.
- Keep a separate 30-minute history cache for up to 20 stations. Retain
  its last successful snapshot on failure with a saved warning and Retry.
  Never publish history to the live METAR cache, plots or runway winds.
  Match the station and observation time, preserve distinct SPECI reports
  and prefer corrections. Draw discrete observations on a common time
  axis for category, ceiling, visibility and wind. Preserve gaps, unknowns,
  no ceiling and visibility bounds. Share the selected report between
  the chart and accessible list. Copy and share its original text.
  Use sustained winds for barbs and show the true direction, exact speed
  and gusts in the selected reading. Draw a ring for calm, **VRB** for
  variable wind and **?** for unknown direction. Leave missing winds blank.
  Keep the selected wind symbol at its actual observation time. Omit
  overlapping symbols on the chart only and keep every report in the list.
- In **TAF**, use the issuing station's details, observed category, contacts
  and favorite. If the METAR station does not issue a TAF, use the nearest
  issuer within 25 NM. Only then show its distance in NM and compact
  magnetic direction from the METAR station beside that station's ID.
  Use the issuer's declination for forecast winds. Honor the time zone
  preference for all decoded times.
- Use the same forecast periods for the proportional flight category
  timeline and cards. Keep TEMPO and PROB windows separate from prevailing
  conditions and each other. Show BECMG completion times. If FM and
  BECMG begin together, show both groups on the same card. Update the
  current period and countdown every minute. A timeline tap jumps to
  its card, opening **Earlier periods** for a past forecast.
- Use clickable Material 3 surfaces for the TAF timeline's lightly tinted
  blocks with colored bottom bars. Preserve proportional widths down to
  one pixel and announce the forecast and time range even if no text fits.
  Use a neutral red for **IFR** in dark mode and keep **LIFR** magenta.
- Use **From** and **30% probability** (with the published percentage)
  on decoded TAF cards. Keep FM and PROB codes in the raw report.
  Show **In** and the [time remaining](#time-remaining) until each upcoming
  period begins once per card. Update every minute.
  At the start switch to **Now** or **In window**. Omit timing on past cards.
- Keep the entire TAF in the 30-minute cache. Preserve the last valid
  forecast and fetch time on a failed refresh. Label saved and expired
  forecasts separately. Share the METAR card and raw report controls.
  Format **Raw TAF** change groups only for display.
  **Copy** and **Share** always use the original report.
- In **PIREP**, search within 50 statute miles of the selected station.
  Show distance in NM and compact magnetic direction from the station.
  Omit unreliable positions. Sort newest observations first, with unknown
  times last. Honor the time zone preference and update ages every minute.
- Count urgent reports and mark only source-designated urgent reports in
  muted red. Use the facility beside UA or UUA when identifiable. Keep
  AIREP and AMDAR distinct. Show turbulence, wind shear and icing first.
  Keep every reported layer and its heights under one label per group.
- Give each reported hazard its own chip in a wrapping row below the
  urgency, distance and age. Omit the row when there are no chips.
  Use the decoded conditions and explicit observations in the original
  groups and remarks. Keep wind shear distinct from turbulence. Leave
  negative, smooth-only and uncertain readings in the details without
  adding chips. Never infer urgency.
- Preserve independent **Raw PIREP** expansion
  across tab switches and rotation. **Copy** and **Share** use the original
  text in either state. Cache results for one hour. A successful empty
  response replaces the list. A failed refresh keeps the last readable
  results, with their original fetch time, a warning and **Retry**.
- In **Winds Aloft**, keep the **Now**, **+6h**, **+12h** and **+24h**
  selector pinned above a single altitude table. Tap a row with data to
  compare all four forecasts inline. Tap again to collapse. On landscape phones
  and tablets with enough room, align all four forecast times side by
  side and let a tap highlight the whole altitude. Preserve selection
  and scroll position across tab changes and rotation.
- Use the shared station coordinates and elevation for NOAA GFS via
  Open-Meteo. Keep the source credit, nine altitudes in feet MSL, wind
  from degrees true in knots and signed temperatures in °C. Use neutral
  wind barbs with 50 kt pennants for higher speeds. Show **Light and
  variable** below 5 kt. Preserve the elevation rules in `WindsAloftBuilder`.
- Match exact model hours. Honor local or UTC display for valid and
  fetch times. Recheck on opening after 30 minutes and when the model
  hour changes while visible. On failure keep the last usable forecast
  and original fetch time, show **Retry** and label saved periods by
  their actual times. Never label an earlier hour **Now**.
- In **GFA**, show the chart inline. Start with Continental US, Clouds
  and 3h. Give Clouds and Surface their own selector. Offer hours from
  3h through 18h in three-hour steps. Place Continental US above the nine
  regions in geographic order.
- In **SIGMETs**, show the national chart inline. Keep the single-select
  **All**, **Convective**, **Icing**, **IFR** and **Turbulence** chips
  visible in that order. Start on **All**. Show the published chart even
  when there are no markings. Keep the existing `wx/airsigmet` GIF cache.
- In **Prog Charts**, start on the surface **Analysis**. Group forecasts
  by date in the selected local or UTC zone. Offer hours only for days with
  multiple forecasts. Keep the selected valid time and zone between the
  previous and next arrows. Step across days in order, including Analysis.
- Read the Aviation Weather Center `/api/site/progchart` schedule. Use
  `fore` for the Weather Prediction Center GIF and `vsecs` for validity.
  Forecast filenames change meaning with each cycle. Cache by chart type
  and valid instant. Keep the selected forecast by instant across cycle
  changes and return to Analysis when it leaves the schedule.
- In **Icing**, open the **Analysis** severity chart at **Max in Column**.
  Keep the 1h, 2h, 3h, 6h, 9h, 12h, 15h and 18h forecasts in order. Use
  the published CIP and FIP severity GIFs and the existing `wx/icing` cache.
  Keep the altitude fixed when switching periods and the period fixed when
  stepping through altitudes. Start with Max, then 1,000 and 3,000 ft MSL,
  then every 3,000 ft through FL270. Use flight levels starting at FL180.
  Let the user jump directly to any level from the altitude bottom sheet.
- Share the period strip and arrow controls between Icing and Prog Charts.
  Swiping a scrollable strip moves its chips. Swiping the inline chart
  changes tabs. Share the bottom sheet between Icing and GFA.
- Share the Compose viewer in `wx/chart/` across GFA, SIGMETs, Prog Charts
  and Icing. Tap the inline chart or its Material Symbols Outlined
  full-screen icon to enlarge it. Give the loaded compact preview card
  one **Full screen** action for the image and footer. On wide layouts
  keep the side panel button alongside the clickable chart. Leave a
  preview without an image non-interactive. Preserve each tab's selection on
  rotation and tab switches. Keep selectors accessible in full screen.
  Place **Zoom out**, **Fit chart** and
  **Zoom in** beside the footer or in the landscape side panel. Keep
  controls clear of the chart and its legend. Use 48 dp targets and
  disable unavailable actions.
- Reserve pan and pinch for full screen. Zoom from fit to 8× around the
  fingers, double-tap for 3× or fit, and stop a fling on touch. Center
  any axis that fits and bound the other at the chart edges. Keep each
  tab's zoom and relative center across rotation, reopening full screen
  and comparisons of the same region and image dimensions. Fit a new
  region or image size. Keep the inline preview fitted.
- Share one pull gesture across each inline chart's selectors and preview.
  Check their scroll positions independently. Allow pulls on the selected
  tab only, including after a failed Prog Charts schedule request. Cancel
  a pull when the chart or pane arrangement changes. Block pulls during
  loading and in full screen. Keep the matching chart visible
  under the same refresh bar in both viewers. For a different selection,
  clear the previous image and center the loading indicator until the
  matching chart arrives.
- Fetch only the selected chart when opening the tab. Pull down to
  refresh it right away. Share the cache across stations. On all four
  chart tabs, fetch a new copy on the next visit once the saved image
  is 30 minutes old. Keep the Aviation Weather Center filenames for GFA,
  SIGMETs and Icing.
- Validate and decode each PNG or GIF with `ImageDecoder` off the main
  thread before replacing the saved chart. Wrap each decoded image once
  with `asImageBitmap()` in `WeatherChartRepository`. Share the same
  Compose `ImageBitmap` between the inline and full-screen viewers. On failure
  show only a matching saved chart with a warning, its original fetch time
  and **Retry**. Use the local or UTC preference for fetch times and keep
  the chart's own printed times and legend visible.

## D-ATIS

- Keep `@Keep` on the `Datis` model in `datis/DatisParser.kt` so R8 preserves
  the class and its members in minified release builds.
- Show D-ATIS inline in Airport Details only for supported airports.
  Resolve the ICAO code from the airport record even when a search
  suggestion supplies only the site number. Start collapsed and load on
  expansion. Preserve expansion across rotation and return from child
  screens. Keep the ICAO code, fetch time and refresh action in the section.
- Show combined reports or separate arrival and departure reports in that
  order, side by side when space allows. Keep the information letter,
  phonetic name and issue time visible. Honor the time zone preference.
- Show plain language by default. Use the shared NOTAM contractions and
  decode complete weather groups in context. Preserve identifiers, runway
  pairs, frequencies and unrecognized groups. Give each report its own
  **Raw** toggle. Save its selection with the airport page so it survives
  collapse, rotation and return from child screens, including process
  restoration while the report is offscreen. **Copy** and **Share** always
  use the original report with its line breaks, in either view.
- In decoded D-ATIS, spell a standalone letter after **INFO** or
  **INFORMATION** using the header's phonetic alphabet, including in the
  closing acknowledgment. Decode **PK WND** as peak wind, **CIG** as
  ceiling, **BA** as braking action and **ADZY** / **ADZYS** as advisory /
  advisories. Preserve taxiway identifiers such as **TWY BA**.
- Reuse reports for five minutes. Pulling down with the section open
  includes D-ATIS. Its **Refresh** and **Retry** actions check only D-ATIS.
  Replace the whole set on success, including an empty response.
  On failure, label any reports still on screen as saved, keep their fetch
  time distinct from the issue time and offer a retry.

## Obstacles behavior to preserve

- Open `AirportRoute.Obstacles` from Airport Details. Use the current
  airport or restore it by site number. Use the same validated origin as
  Nearby Airports, with elevation in meters and the airport name on the
  map. Offer Back and **Switch airport** even without coordinates. Only
  the drawer's `ObstacleSource.Device` entry listens for device location.
  Share the same screen and scope the ViewModel to each destination.
- Keep the tab, filters, list order and position, camera and selection
  across rotation, picker visits and process recreation. Save only small
  values. Reacquire device fixes and reload rows after process death.
  Verify the FAA OAS code and coordinates before restoring a selection.
  SQLite IDs are local to an edition.
- Let the actual map bounds drive both tabs, including the first load.
  Fit a 5 NM radius on first open and recenter. Retain buffered rows and
  pending reads across rotation and picker visits. Reuse the area on
  short pans, filtering and sorting. Include both sides of the date line.
  Move the device marker with every fresh fix and update the reference
  after 50 m of movement from the last query. Cancel obsolete reads and
  clear the area on location loss. For unavailable obstacle data, offer
  **Retry** and **Downloads** on both tabs. Distinguish missing and
  unreadable data from an empty view. Recheck on resume even after a
  successful lookup and invalidate cached areas on replacement.
  Highlight **Obstacles** when opening Downloads from the error. Bind
  the cache to the database revision and reject results from old editions.
  Pause location and result delivery while a shared page covers the map.
  Keep using the last known position while waiting for a newer fix.
  Preserve manual pan and zoom even when **Retry** appears before the
  first fix. Reset the map on loss of location access or when location
  is switched off.
- Open on **Map** with **List** second and no startup hint. Pin the
  Material 3 toolbar, Height, Lighting and Type filters and tabs. Show
  **Obstacles** with the drawer. From Airport Details, use Back and include
  the airport ID in the title, for example **Obstacles near KTTN**.
  Show the count in view and the total when filtered.
  Put the checked **Sort** action on List only. Disable it while empty.
  Label heights AGL and elevations MSL. Check the active filter choices.
  Use the shared lower-right **Legend** and **Recenter** controls on Map.
  Share the Compose Canvas renderer in `dof/ObstacleSymbolRenderer.kt`
  between the map and its legend.
- Draw Obstacles in osmdroid's projected pixels. Cache the eight ordinary
  symbol variants as Compose images. Share highlighted symbol layers by
  shape and color and draw the tallest and selected symbols directly.
  Keep the tallest ordinary obstacle in each 10 dp cell. Use the same
  scaled text layouts and bounds for painting and tapping height labels.
  Retain layouts for the current labels. Reuse `ui/map/FacilityLayers.kt`
  for accelerated drawing and draw directly on software canvases.
  Release the images, layouts and drawing layers with the map.
- Use the same map viewport and saved filters on both tabs. Count each menu
  choice with the other filters applied. Include unknown lighting under
  Unlit and identify it as unknown on the card. Offer **Clear filters** on
  both tabs when filters hide every obstacle in a nonempty viewport.
- Start the list tallest first (AGL). Nearest first uses distance from the
  device or selected airport. Highest elevation uses MSL. Keep map rendering
  and height highlights independent of list order. The ten tallest over
  100 ft AGL get map labels. Reserve red on both tabs for obstacles at least
  100 ft AGL within 1 NM of the device or selected airport.
- Tap a symbol or visible height label to open the obstacle sheet. Tap a
  list card to open Map with that exact obstacle selected, even in a cluster.
  Draw the selected FAA symbol in blue with a white outline. Hide other
  height labels that overlap the selection until the sheet is dismissed.
  Share the list summary with the sheet and add FAA accuracy there. Use
  neutral text for distance and magnetic bearing and keep values with their
  units on narrow screens. Keep the selection on rotation and the list
  position across tab switches, location updates and temporary loss of
  location. A filter or sort change restarts the list at the top.
  Keep the selected symbol above the sheet when space allows. Leave the
  saved camera and query bounds alone. Dismissal clears the selection.
  If Android takes over an edge drag for Back, undo any partial pan and
  preserve whether the map was following the reference position.

## NOTAM behavior to preserve

Keep the airport and navaid lists and the single-notice map in the Airports
Navigation 3 stack. Use `notams/NotamPage.kt` with the list entry's ViewModel
for each visit. Resolve an airport from its parent visit or the offline
catalog after recreation. Resolve the navaid from the selected station on
its Details entry. Never fall back to an airport for a missing radio.

- Keep the facility, parsed notices, visit comparison and fixed preview
  in the same host across List and the single-notice Map. Pass only the
  notice key to Map. Resolve it from the full facility feed, independent
  of the visible rows. Keep notices with missing or duplicate identifiers
  readable without direct jumps, map links or change badges.
- Accept only one map at a time. Back dismisses a sheet, returns to the
  list, closes search and then returns to the caller. Briefly highlight
  the returning notice without moving the list or changing folded groups.
  Consume jumps and return highlights only on resume. Preserve the stack,
  camera, sheet and original visit baseline across rotation and process
  recreation. Refit changed geometry and tell the user when the notice
  changes. For a missing notice or map, offer **Back to NOTAMs**.
- Share in-flight requests, the complete cached feed and decoded airport
  rows by location. A manual refresh must reach the network even when a
  cache lookup is pending. Refresh Key NOTAMs from the full response and
  ignore older results. In Navaid Details, match the selected identifier and equipment
  before computing counts and visit history. Include applicable component
  notices, such as VOR and DME for a VOR/DME. Keep airport landing systems,
  receiver checkpoints, satellite notices and other stations out of that
  list. Use the NAV heading and equipment Q-code. Ignore incidental mentions.
  Keep visit history separate for different navaid types at the same ID.
- Prepare decoded wording and searchable text off the main thread when
  reading the feed. **Raw** toggles the original text on one card. Keep
  **ICAO** and **Q-line** independent when available. Share each notice's
  selections between the list, map pane and map sheet. Copy and share use
  the original text. Keep timing visible directly on each card.
  Leave out the old Details button and global decoding preference.
- Share contractions across NOTAMs, TFRs and D-ATIS through
  `NotamPlainLanguage`. Expand **RQMNTS** as requirements, **DCT** as
  direct, **NTL** as national, **OPR** as operators, **CK** as check and
  **CD** as clearance delivery. Preserve identifiers such as **TWY CD**.
- Apply the [time remaining](#time-remaining) rule to starts, scheduled
  windows and final expiration. Use **Ends in** or **Est. end in** beside
  the status chip for final expiration. Keep it separate from schedule windows.
  Preserve the original schedule and **Check schedule** when decoding fails.
- Search original, decoded and ICAO text. Combine search with time, status,
  change, closure and subject filters. Count each choice with the other
  filters applied. Use the **Subject** menu with counts. Hide **New** and
  **Modified** when neither matches and neither is selected. Combine rows
  when space allows. Keep a selected filter clearable even with zero results.
  **Clear filters** keeps the search and preview. **Now** keeps other
  selections. Tapping an already selected **All** resets search, filters,
  preview and folded groups.
  The **All** entry in the Subject menu clears only the subject.
  Omit the filter rows on an empty live feed with no
  selections to clear. Name the airport or navaid type in the empty state.
- Pin the Material 3 toolbar on both NOTAM lists. Show the facility ID
  in the title and the name, navaid type when applicable and fetch age
  below it. Use ICAO with FAA fallback for airport titles. Keep the FAA
  code for requests, history and published map references. Shorten the
  name first. Keep counts in the filter chips.
  Pull to refresh only on a gesture started at the top.
- On tablets with room, put the preview choices, filters and
  **Jump to subject** beside the airport or navaid NOTAM list. Use
  the visible groups in list order, including folded groups. Count
  matching notices per group. Jumping opens only the requested group
  and leaves the other folds and all filters alone. The Subject menu
  still filters the list. Keep direct notice links and return positions
  stable across layout changes. Let the touched pane govern refresh
  eligibility and show one progress bar across both panes.
- Share the Material 3 toolbar and preview indicator with TFRs through
  `ui/NoticeToolbar.kt`. Share Search in `ui/NoticeSearch.kt`. Focus the search
  field on opening. Keep it above the filters when they scroll away.
  Leave 8 dp above and below the search field on both TFR and NOTAM
  screens. On landscape phones, size the inline toolbar for the full
  outlined field and floating label, including at enlarged font sizes.
  Back closes search before leaving the list. Preserve the query, filters,
  folds, scroll position and card selections on rotation and return from a map.
- Pin the preview date, time and zone above the scrolling filters and on
  the map and its notice sheet. Use the same fixed instant throughout.
  Measure fetch age from the live clock. **Now** on the list returns to
  live time without clearing the other selections.
- Open the map for one notice. Fit its shapes and reference points,
  including a single point and crossings of the date line. Reuse the
  lower-right legend and recenter controls. Preserve a manual pan or
  zoom across rotation, sheet use and late reference lookups.
  Tap a red notice point, obstacle symbol or height label, route or
  shaded area to open the notice. Keep the blue reference markers and
  dashed lines passive. Use confirmed single taps to preserve map gestures.
  Keep obstacle heights, reference names and distance labels clear of each
  other and the controls. In compact layouts, keep **View notice** in
  the toolbar. It and a map tap open the same scrollable Material 3
  bottom sheet. With both panes visible, show the notice beside the
  map and let a map tap return the text to the top. Omit the redundant
  toolbar action and sheet. Share the same decoded content and original
  text actions. Omit the Map action within the notice on the map screen.
  Opening the map or sheet must not fetch notices or advance visit history.
- Draw the NOTAM in one Compose Canvas overlay in osmdroid's projected
  pixels. Draw the dashed connector first, then shaded circles and areas,
  open routes, symbols and labels. Share `notams/NotamSymbolRenderer.kt`
  with the legend and `ui/map/ObstacleMark.kt` with Obstacles. Fit circles
  to the same geographic perimeter used for drawing. Use the same
  projected paths for drawing and taps, including both visible ends of
  a short date-line crossing. Accept taps inside or on the boundary of
  a shaded area and within 24 dp of a route. Reserve the reference dots
  before placing a single obstacle's MSL and AGL heights, then the
  reference names and distance. Use each Compose text layout for both
  measurement and drawing.
  Extend a symbol's tap target only to the current visible height label.
- Share the **Custom** preview dialog with TFRs in `ui/FlightTimeChips.kt`.
  Keep the Material 3 calendar and 24-hour time input in a single dialog,
  side by side on wide screens. In portrait trim unused calendar weeks
  and align the divider above the time fields with the calendar grid's
  12 dp side margins. Show the selected date and time zone together.
  Disable past dates and years in the displayed time zone for both
  calendar selection and typed dates. Allow only future times today.
  Keep the Material 3 time fields compact (72 × 54 dp, 27sp digits on
  phones). Preserve system font scaling and the size of field labels and
  validation messages. Preserve edits across rotation. Keep **Cancel** and
  **Preview** accessible when the keyboard is open.
- In the single-column layout let the filter bar scroll away with the
  list. No collapse button. Away from
  the top, reveal after 24 dp of net downward travel and hide again after 36 dp
  upward. Observe consumed vertical movement without consuming it. Cancel
  small reversals, ignore overscroll and horizontal motion, and reset at the top.
  Share this behavior with TFRs through `ui/FilterBarScroll.kt`.
- The first successful visit establishes a baseline. **New** means an unseen
  identifier. **Modified** means the same identifier with changed published
  content, excluding timestamp-only updates. Selecting both matches either.
  Keep the comparison fixed across refreshes. Only successful loads update
  the next visit's history. Separate airports and navaids and expire history
  after 30 days of inactivity. Share the badge and filter chip styling with
  TFRs through `ui/NoticeChanges.kt`.
- Reuse the location cache for 15 minutes and allow a saved copy for up
  to 24 hours on failure. Verify the entire response is an array of notice
  objects before replacing the cache. Keep an empty array valid. On refresh
  failure, keep the last readable notices and pin **Saved** with the
  original fetch time on the list, map and
  sheet. Offer **Retry** on the list and map. Distinguish an empty feed
  from no matching results. Offer **Clear search**, **Clear filters** and
  **Return to Now** as applicable.

## Backend Docker releases

Use the matching repository skill when available. Each handles one
service on the existing FlightIntel stack.

| Source repository | Skill | Docker Hub image | Compose service |
|---|---|---|---|
| `../FlightIntel-api` | `$flightintel-api-deploy` | `pr0t0n/flightintel-api` | `flightintel-api` |
| `../tfr-client` | `$flightintel-tfr-deploy` | `pr0t0n/tfr-client-flightintel` | `tfr` |
| `../nms-client` | `$flightintel-nms-deploy` | `pr0t0n/nms-client-flightintel` | `nms` |

- Build the requested commit in an isolated directory. The shared
  `../nms-client/deploy/build.sh` resets its build checkout to `origin/HEAD`,
  which can omit a requested feature branch. Take the API version from
  `package.json` and loader versions from `build.gradle.kts`.
- Keep building, publishing and deploying separate. For approved uploads,
  verify the version and `latest` on Docker Hub by registry digest. For
  approved deployments, retain the previous server image, update only
  the requested Compose service and check its health and public responses.
  Check the FAA limits below before restarting or rolling back NMS.

## FAA NOTAM Management Service (NMS)

The Kotlin loader in `../nms-client` (Docker service `nms`) stores FAA
NOTAMs in Postgres. Android calls `GET https://api.flightintel.com/notams/{location}`
through `../FlightIntel-api/notams.js`. Only direct NMS requests count
toward the FAA limits. App refreshes and TFR loads use separate endpoints.

The December 2026 emails at `~/Downloads/Onboarding onto NMS-API <case>.eml`
include `nms-api.yaml` (NMS API 1.0.18), `FAQ NMS-API.pdf` and cURL examples.
Set `NMS_BASE_URL` to the host only. The client appends the paths.

| Environment | FAA case | `NMS_BASE_URL` |
|---|---|---|
| Staging | `INC0037480` | `https://api-staging.cgifederal-aim.com` |
| Production | `INC0037824` | `https://api-nms.aim.faa.gov` |

- Each email includes a protected `FlightIntel Android App.xlsx` with
  credentials for that environment. The password arrives separately.
  Keep the emails, workbooks, passwords, client credentials and tokens
  out of Git, logs and the Android app.
- Use OAuth 2 client credentials (`NMS_CLIENT_ID`, `NMS_CLIENT_SECRET`)
  with `POST /v1/auth/token`. Send the bearer token only to the selected
  NMS host, including for `/nmsapi/v1/content/{token}` downloads.
- Staging allows one request per second, or about two per second for
  content downloads. Verify the host before running `LiveStagingTest`.
  The client defaults to production.
- In production, allow at most **one change pull every 3 minutes** and
  **one bulk load every 24 hours**. More frequent pulls require FAA
  approval. HTTP 429 indicates rate limiting. Account for manual tests,
  restarts and retries when checking these limits.
- The loader defaults to `NMS_POLL_MINUTES=5` and `NMS_FULL_LOAD_HOURS=24`.
  Request GeoJSON changes with `GET /nmsapi/v1/notams?lastUpdatedDate=…`.
  Keep the one-minute overlap and the 24-hour lookback limit. Remove
  expired notices locally because expiration alone produces no update.
- For the daily bulk load, choose either one AIXM initial load via
  `GET /nmsapi/v1/notams/il` or five GeoJSON requests, one per class,
  via `GET /nmsapi/v1/notams?classification={classification}`.
- Check `nms_sync_state` before a manual load. `Syncer.kt` currently
  allows a retry one hour after a failed first load. The emails do not
  specify whether a failed attempt counts toward the daily limit.
- After staging validation, contact the FAA NOTAM Service Center for
  production onboarding or support at `7-AWA-NAIMES@faa.gov` or
  `866-466-1336`. Reference the relevant case above.

## TFR data and backward compatibility

- Use the FlightIntel REST API for TFRs. The Android app requests
  `GET https://api.flightintel.com/tfrs?include=schedules` and accepts
  the original `{loaded, count, tfrs}` response when schedule data is
  unavailable. Share the JSON cache across both TFR lists and Airport Details.
  Keep XML out of the new app's data path.
- Keep plain `GET /tfrs` backward compatible, including the existing
  notice, shape and area fields, first-window dates and response order.
  Extra schedule data is opt-in only. The sibling `FlightIntel-api`
  repository serves the route in `tfrs.js` from Postgres. Keep the existing
  `tfrs.data` JSON intact. Store extra windows in the nullable
  `tfrs.schedules` column. The API must also work before the column
  exists and with rows written by the previous loader.
- In the opt-in response, each notice may have `schedules` entries.
  Match `areaIndex` and `shapeIndices` to the original zero-based arrays
  before filtering geometry. A group can cover several outlines or have
  no geometry. Apply a window's own `dayCodes` before the area's defaults.
- The sibling Kotlin `tfr-client` project (Docker service `tfr`) loads FAA
  data and updates Postgres. Keep generating `tfr_list.xml` and
  `tfr_control.txt` in `TFR_OUTPUT_DIR` (default `/app/data`). Older
  versions still download `https://api.flightintel.com/data/tfr_list.xml`.
  Preserve its byte format and public path. Do not add a second XML feed.
  The Perl loader under `tool/tfr/` is retired.

## TFR behavior to preserve

- Host **Nearby TFRs** and its **TFR Details** in the Airports Navigation 3
  stack. Scope `TfrListViewModel` to the nearby overview entry and share it
  with Details, including after process recreation. Keep nationwide TFRs
  in `TfrHost` with a model scoped to the nationwide root entry. Use
  `TfrDestination` for both hosts. Keep **List** and **Map** on the overview
  and use **Text** and **Map** tabs in compact Details when shapes exist.
  Keep each toolbar with its page.
  Put the drawer on the nationwide overview only.
  Pass just the NOTAM ID to Details. Resolve it from the full shared feed,
  including on restoration. Keep navigation independent of list order,
  filters and time. Never put notices, geometry or search indexes into
  intents or saved state. Guard against repeated taps and cancelled Back.
- Reread the time preference when the TFR entry resumes. Keep the same
  preview instant, loaded feed, original change comparison and location
  through Settings, Downloads and About. Use the current GPS preference
  on the next location request. Close the drawer before clearing a search.
- Preserve the selected tab, search, filters, list position, map camera,
  overlap page, preview, detail expansions and the original change
  comparison when restoring a visit. Reopen a map selection only when
  the notices and selected outlines still match. Show changes to an open
  notice and reset its old area references. Give a missing notice a way
  back to the overview and offer Retry on load failure. Preserve an unchanged
  notice's view through Retry. On return to List highlight the card briefly
  without moving the list. Restore a sheet only after Back completes.
- Use `TfrListScreen` for both scopes.
  Pin one Material 3 toolbar above **List** and **Map**. Show **TFRs**
  with the drawer button nationwide. From Airport Details show Back and
  include the selected airport ID in the title, such as **TFRs near KTTN**.
  Keep **Search** on both tabs. Show **Refresh** after it on **Map** only
  and disable it while loading. Only refresh on a pull that starts at the
  top of **List**.
- Show the result count, total when filtered and nearby radius where
  applicable. When fewer notices can be drawn, show **3 of 4 mapped**
  on Map using the same unexpired areas as the renderer. Count notices
  once regardless of shapes or viewport. Offer **View list** when no
  matches have mapped areas and **Try again** when no feed could load.
- Show the original feed age beside the count. Update it from the live
  clock even during a preview. Keep the preview above the scrolling
  filters with a **Now** action on both tabs. Use the same indicator
  without the action in TFR Details. Keep saved-data warnings separate.
- In the Airport Details header, show **TFRs** and the count only for restrictions
  within 50 NM that are active, upcoming or have uncertain schedules.
  Use `TfrSearch` in `tfr/NearbyTfrs.kt` for both the count and the list. It
  measures distance to the nearest point of the footprint, includes airports
  inside it and skips expired shapes. Show the nearest matches first.
  Resolve the airport by site number and use `fixedOrigin()` for both screens,
  including field elevation in meters for magnetic direction. Explain a missing
  position and keep Back and Switch airport available. Never request device
  location or substitute a nationwide search for a missing airport.
- Nationwide and airport views share `TfrRepository`, the same list cards
  and the same map. The five-minute cache refreshes on demand. Replace
  cached JSON only after a complete, valid parse. A valid empty feed clears
  earlier notices. Join concurrent requests with `utils/FeedRequests.kt`, as
  for NOTAMs. A manual refresh during a cache read upgrades the shared request.
  Prevent a late or older response from replacing a newer one. Recompute the
  live header count from the full feed after refreshing the nearby results.
- Prepare `decodedText` and searchable text for every notice while loading
  the feed off the UI thread. Reuse the parsed feed in memory across screens.
  Honor file changes, expiry, manual refreshes and retries after a failure.
  Keep the disk JSON, change history, Copy and Share based on published data.
  Prepare the detail text off the main thread without another feed request.
- On refresh failure, keep the last readable TFRs available across screens
  and app restarts. Evaluate them at the live or preview time. Show a warning
  with the original feed timestamp and Retry in Airport Details, both tabs,
  an open map sheet and TFR Details.
  Preserve the file's age and retry on the next load. When a failed check
  leaves no usable nearby matches, offer a retry in Airport Details. A successful
  check with zero matches hides the TFR action.
- Sort nationwide TFRs by distance to the nearest unexpired footprint,
  active first on ties and unmapped notices last. On open and refresh
  use the last known device position with existing permissions and request
  one current fix if needed. Never delay the feed for location. Reorder
  the same notices when a newer fix arrives. Keep the list at the top
  unless the user has scrolled to a notice. Keep the most recently
  modified order and omit distances when location is unavailable. Preserve
  distances and order through filters. Airport results stay airport-relative.
- Put the nationwide filters above the **List** and **Map** tabs. On the
  list use the shared NOTAM scroll behavior, keeping the tabs and any saved
  data warning visible. Keep the filters visible while panning the map.
  Keep **Clear filters** visible outside the horizontal scroller for
  multiple selections. Clear the nationwide
  choices and change filters together without clearing search or preview.
  On empty results offer the applicable actions to clear search, clear
  filters, return to Now or retry.
  Share **State**, **Type** and **Status** across both tabs. Discard the
  retired Center filter on upgrade. Offer only **All**,
  **Active** and **Upcoming** in Status. Include **Check schedule** notices
  under All and keep their warnings. Match the status on each notice's
  card and update it every minute in live mode. Keep saved nationwide
  choices out of nearby airport results.
- Search both TFR tabs within the current time and distance limits. Match
  partial IDs, names, city, state, type, reason, original and decoded text,
  and individual FAA instructions in abbreviated and expanded form. Ignore
  case and line wrapping. Keep fields separate and skip the general restriction
  field shared by most notices. Apply search before counting filter choices
  and preserve distance order. Clear the map selection when editing and fit the results
  after typing pauses, even when a pan left the same matches offscreen.
  Dismiss the keyboard on tab changes. Keep the query through refresh,
  rotation and details. Closing search clears only the query. Start each
  new visit without one.
- Apply the NOTAM **New** and **Modified** rules to TFR list cards and map
  sheets. Store nationwide history and each airport's 50 NM history under
  separate keys in `tfrs_seen`. Opening Airport Details only checks the count.
  Compare the published notice, including times, boundaries and altitudes,
  before applying search, filters or a time preview. Ignore clock ticks,
  distance, feed timestamps and whitespace changes. Failed refreshes must
  never advance history. Restoring a visit or reading Details leaves history
  alone. After switching into a preview, wait for **Now** or a manual overview
  refresh before recording that airport's live results.
- Show **Since last visit** when there are matching changes or a change filter is
  selected. Count each kind independently with the other filters applied.
  Selecting both shows their union. Clear these selections on a new visit
  and leave the saved nationwide filters alone.
- Share **Now**, **+2h**, **+6h** and **Custom** with NOTAMs through
  `ui/FlightTimeChips.kt`. Offer time preview above the tabs in both TFR
  views. Presets capture a fixed instant. Use UTC or the device's local
  zone for TFRs and reject past, skipped or ambiguous custom times.
  Recalculate from the full feed and the existing location fix. Keep the
  preview time and zone visible while scrolling, on both maps and in
  details. Keep the original feed timestamp on saved data warnings.
  Preserve the preview across refreshes, rotation and Switch airport.
  **Now** restores live results without clearing filters. Opening TFRs
  from the drawer or Airport Details starts live. On wide screens put
  the time and filter rows side by side to give the map more room. On a landscape
  phone, place Search beside the title. When height is limited, let the
  filters scroll together horizontally. Keep the keyboard closed when
  restoring a search.
- Share `TfrSummary` between list cards and map sheets. Tapping a list card opens details.
  Show distance in NM and magnetic direction using `GeoUtils` at the device
  or selected airport. Keep map geometry and published radials unchanged.
  Use neutral text beside the location when it fits.
  For a point inside the footprint show **Over your location** or
  **Over airport**. Share
  `TfrHeader` with the detail screen and one minute clock across visible cards.
- Start both overview maps without a selection, fixed title or selector bar.
  Use Compose Canvas in `tfr/TfrOverviewRenderer.kt` for the projected
  areas, dots, selection, airport marker and label. Use the shared
  radius ring with the TFR search's distance calculation. Reuse the
  same drawing functions in the overview legend. Share projected
  footprints and dot sizes with tap handling. Fit the same unexpired
  outlines and ring points that the map draws.
  Draw active areas in red, upcoming ones in purple and uncertain schedules
  in amber. Hide expired areas on overview maps. Keep the airport marker
  and dashed 50 NM ring on nearby maps.
- Use the shared lower-right **Legend** and **Recenter** controls on both
  overview maps. Explain the status colors, dots and overlapping notices.
  Include the airport and ring only for nearby results. Recenter clears
  selection and fits the current matching areas and any airport ring.
  Refit when the available map size changes until the user pans or zooms.
- Support swiping left from **List** to **Map** in both TFR lists. On
  **Map**, reserve horizontal gestures for panning and paging through
  overlapping notices. Tap **List** to return to the same scroll position.
- Tap an area or dot to open the TFR sheet and highlight the matching
  footprint. For overlaps, show one page per notice, active first. Include
  arrows and a page count only for overlaps. Swiping horizontally or using
  the arrows updates the highlight. Show preview time and saved data warnings
  when applicable. **View details** opens the current notice. Identify timing
  for the tapped point separately from timing for the entire TFR. Preserve the
  camera, sheet and page on rotation and return. Clear the selection on
  dismissal, filter changes or loss of a matching notice or area.
- Reuse `TfrMapView` and `TfrMapRenderer` for the individual detail map.
  Draw the full notice with Compose Canvas in `tfr/TfrDetailOverlay.kt`.
  Share `TfrMapOverlay` projection and even-odd paths with the overviews.
  Use `TfrDetailRenderer` for both the map and its legend. Measure each
  title and label once per text and width, using the same Compose layout
  for placement, halos and taps. Keep label anchors, exclusions and
  linked outlines together across the date line.
  Use an area legend for all four status colors, the thicker inner
  surface outline, shared outlines and leader lines. **Fit all TFR areas**
  restores the complete footprint. Preserve manual zoom and center
  across time updates, tab changes and rotation. Share the saved camera
  and automatic fitting behavior with the NOTAM map.
  Keep its title and show each affected area's card label above its altitude
  and schedule, with no popup. Keep separate labels for areas that share
  an outline. Connect displaced labels to their area with a leader line.
  Prefer on-screen positions with a clear line to the area and keep
  later labels clear of earlier leader lines. On wide detail maps, use
  the space to the left for the title when it fits. When area labels
  overlap, place them in geographic order on either side of the areas
  if both columns fit clear of the title, controls, scale and attribution.
  Use schedule links before filtering geometry. Without links,
  use feed order only for matching area and outline counts. Leave area
  names off the nationwide and nearby overview maps.
- In `TfrDetailsPage`, show mapped notices in two panes on tablets with
  enough room. Pin the toolbar and keep preview and saved-data warnings
  above both panes. Outline the selected area card and highlight the
  linked shapes. **Show on map** fits the area. A map selection brings
  its card into view while preserving the camera. Recenter clears the
  focus in both panes. Save open sections and individual boundary
  details with the notice revision across switches between panes and
  tabs. Keep unmapped notices text-only.
- In compact Details use Material 3 `enterAlwaysScrollBehavior` on
  Text. Keep the tabs pinned as the title bar hides and returns. On Map,
  keep the title bar visible and let the map handle horizontal drags.
  Preserve scroll position and expanded sections across tab switches.
  Omit the tabs when there are no shapes.
- Show the NOTAM ID in the subtitle after the summary scrolls away and
  on Map. Include the focused area on Map. Link **Affected areas** and
  **Original text** from the summary when present. Open the original
  text on a jump. Keep Copy and Share in the overflow and with the
  original notice. Pair summary and additional information on wide
  screens when text fits. Keep restrictions and the original full width.
- Offer **Show on map** only for reliably linked area cards. Fit every
  linked outline together. Shade the selection more strongly and underline
  its name. Keep the status colors and reserve the thicker outline for an
  inner surface area. Recenter clears the focus. Tap an outline or label
  for its text card. For overlaps offer the matching areas with status,
  limits and timing. Reuse the parser's links for both directions and
  never infer a match from a similar name or filtered list position.
- In `TfrDetailScreen`, show city and state below the TFR name and leave
  them out of the app bar. Order the chips as status, TFR type, then
  countdown. Use the theme's muted red `errorContainer` and
  `onErrorContainer` for **Active**. Keep **Effective** and **Altitude**
  in the summary. Show the full **Reason** above **Authority** in
  **Additional information**.
- On nearby TFR Details show the neutral distance and magnetic direction
  from the airport, or **Over KTTN** when inside. Use the nearest eligible
  footprint at the displayed instant. Keep the entire notice available
  after a nearby area expires. Distinguish the entire TFR, a different
  nearby schedule and the selected point. Combine identical subsets and
  show exact times when a narrower area starts or ends at a different time.
- Use `TfrSchedule.kt` for both area and shape times. Use the structured
  FAA day codes and every schedule group when available. Evaluate recurring
  windows in UTC, including overnight windows on their starting weekday.
  Keep overall effective dates visible. With an older REST response, accept
  a weekday list or daily selector from the original text only when it
  unambiguously matches the published UTC clocks. Show **Check schedule**
  without a countdown for an unresolved window.
- Base nationwide and detail status on the whole notice, nearby status on
  intersecting areas and map sheet status on the areas under the tap. Draw
  identical outlines once, with active areas taking priority.
  Apply the [time remaining](#time-remaining) rule to **Starts in** for
  the next window and **Ends in** for the current uninterrupted interval.
  Use the same `expirationLabel` as NOTAMs. Show a known end even when
  the start is missing.
- Expand **Operating restrictions** by default. Keep the published general
  restriction, decoded instructions and all following text, including
  response agencies and contacts. Expand **AUTH** to **Authorized**,
  **EMERG** to **Emergency**, **TEL** to **Telephone** and **CDN FAC**
  to **Coordination Facility**. Omit repeated area descriptions only
  when the coordinates match **Affected areas** and the first instruction
  confirms the boundary. Without separate instructions, accept a matching
  surface circle with a clear radius and altitude. Keep the hazard reason
  once when omitting the standard 91.137 introduction. In a rule with an
  equivalent published fix, keep the fix and all limits. Preserve coordinates
  without area cards. Omit the trailing UTC validity range from the
  decoded text only when it matches **Effective**. Preserve other time
  ranges and warnings. Keep the full notice searchable and retain the
  decoded body when the boundary is unclear. Keep additional instructions
  in published order without repeating those in the notice body. Use
  `NotamPlainLanguage.decode` for the notice. In the decoded view only, omit
  the matching leading `!FDC` number and the opening heading through
  `...` when present. Preserve later references, state codes in headings,
  acronyms in parentheses and website addresses.
- In the decoded notice, separate section headings, numbered or lettered
  items and long paragraphs. Preserve published labels and citations. Join
  multipart notices only when the ID, center, order, totals, end markers and
  validity times agree. Remove a repeated subject only when it is recognized
  and identical across all parts, including line-wrapped headings.
  Keep uncertain wording intact.
- Match the FAA formatted notice on multi-area TFRs. Label cards **Area A**,
  **Area B** and so on in feed order before skipping invalid geometry.
  Keep the published names for change history and single-area cards.
- Give each affected area its own card with its altitude, effective dates
  and all applicable windows. Use each area's own schedule and the same
  countdown chip rules as the summary, even for a single area or a shared schedule.
  Keep circle centers, radii and exclusions visible when boundary details
  are collapsed. Preserve point and arc order and close each polygon once.
- Start **Original TFR text** collapsed. Keep the full text selectable
  when expanded. Match the NOTAM Copy and Share icons and keep both
  available in either state. Use the full original text with line breaks
  for both actions. Preserve the TFR warning.
- Check resource references across the app before removing shared layouts
  during Compose migrations.

## Verification and user guide

- Use JDK 25 and the repository Gradle wrapper. For app changes run
  `./gradlew --offline testDebugUnitTest assembleDebug` when dependencies are
  cached. Drop `--offline` if downloads are needed. Add focused regression
  tests under `src/test/java/com/nadmm/airports/` for changed behavior.
- For UI changes, check `adb devices -l` and use the requested phone or
  running emulator. The user has given standing approval for ADB commands
  within the requested work. Select the target with `adb -s SERIAL` when
  multiple devices are connected. Preserve installed data and restore any
  temporary network changes after offline tests. Exercise the actual
  interaction and report what was verified on hardware, in the emulator
  or only in tests.
- Check filter scrolling with a long NOTAM list such as SFO and with the
  nationwide TFR list. Test small reversals, deliberate swipes in both
  directions, sideways chip scrolling, returning to the top and
  pull-to-refresh. See `ui/FilterBarScrollTest.kt`.
- Preview across a published start and end. Check counts, countdowns,
  map colors, sheets and details at the same instant. Return to **Now**
  after an empty preview and check that earlier results return.
  Check the shared date and time picker on both NOTAMs and TFRs, including
  invalid input, cancellation and rotation with an edit in progress.
- For TFR changes, check both nationwide and nearby results. Exercise long
  instructions, exclusions, notices without map data, scrolling and map
  panning. Check overlapping notices, sheet dismissal and rotation. Compare
  the Android Sharesheet preview with the original notice
  without selecting a recipient. Use the tests under
  `src/test/java/com/nadmm/airports/tfr/` for cases absent from the live feed.
- For TFR contract changes, run the Android tests with both original
  and enriched REST responses, the loader's `./gradlew test installDist`
  (including the byte-for-byte XML fixture and embedded Postgres tests),
  and the API's `npm test`. Check that plain `/tfrs` stays unchanged
  before upgrade, with populated schedules and after a loader rollback.
  Replay the XML with released parsers and compare IDs, names, dates
  and original text. Include valid vertical limits in fixtures for older
  parsers. Exercise weekday, overnight and multiple-window schedules on
  the list, map and detail screen.
- Update the affected user guide page with screen changes when the behavior
  has shipped. For unreleased features, draft the changes and include them
  in the production release's guide review. Merging guide changes into
  `master` publishes them.
  Follow `docs/README.md` for full-resolution light and dark WebP screenshots.
  Restore the device theme and demo settings after capture.
- For screenshot reviews, show previews inline. The Codex sidebar and
  links to temporary images can fail on this desktop. For a browser fallback,
  embed the original captures in a self-contained HTML comparison under
  `build/reports/flightintel/` and open it locally with `xdg-open`.
- Run `.venv/bin/mkdocs build --strict` from the root after guide changes.
  The guide publishes automatically on relevant pushes to `master`.

## Data cycle updates

- Keep [the data sources](tool/README.md) current when changing a loader.
- Build the downloadable databases with `tool/build_data.sh`. It defaults to
  the next 28-day cycle and only builds and checks. Use `--cycle current` or
  a start date as YYMMDD for another one. `tool/data_cycle.py` derives the
  FADDS, d-TPP and Chart Supplement names, so no cycle is configured by hand.
- Follow [Publish a FlightIntel data cycle](tool/PUBLISHING.md) for setup,
  preview, publication and recovery. Keep the guide and `tool/README.md`
  focused on the NASR CSV workflow. Use `tool/build_data.sh --refresh dof --preview`
  to build and check the next cycle and read the production plan
  without changing the bucket. Use the printed YYMMDD for publication.
  Keep the reviewed archives unchanged for publication and retries.
- Publishing needs `--publish` and the user's explicit approval for the exact
  cycle. Run one publisher at a time. `tool/publish_data.py` checks the exact
  databases it will upload, including when run directly. `--yes` only skips
  the prompt. Never replace a database or PDF used by a live edition.
  Verify all referenced files, including PDFs from retained editions, before
  replacing the manifest. Delete ended editions only after verifying the
  published manifest. Keep unlisted PDFs for six months from the date
  recorded in `database/unlisted.json`. Never upload to
  the bucket by other means. It uses the bucket-only service account key at
  `~/.config/flightintel/data-key.json` when present, without changing the
  gcloud login. Never print, copy or commit the key.
- Look into each difference that `tool/check_data.py` marks with `!` in the FAA
  source before using `--accept-changes`. Never loosen a check to get a
  cycle through. Only use `--update-layouts` for a legacy text comparison
  after checking the offsets in `load_fadds.pl`.
- Have `tool/load_nasr.py` read the one dated CSV archive inside the
  downloaded NASR subscription for every build. Ignore old extractions
  and change reports. Do not fall back to text. Keep `--format txt` for local
  comparisons with `tool/compare_nasr.py` while the legacy files are available.
  Keep the text database in `comparison/` outside the publishable archives.
  Remove the text loader, its layout check and the comparison once a CSV
  cycle has been published.
- Include publicly owned, private-use airports (`SITE_TYPE_CODE=A`,
  `OWNERSHIP_TYPE_CODE=PU`, `FACILITY_USE_CODE=PR`) in the NASR CSV
  loader. Preserve the FAA use code for the **Public** filter.
- Keep NASR CSV authoritative for which records to load. Use
  `tool/nasr_aixm.py` to stream the matching AIXM files from the same
  subscription. Fill missing navaid classes only on a unique match by ID,
  type and raw name. Join boundary ARTCCs by airport site number via the
  AIXM airport reference. Keep the responsible ID and name from CSV
  separate. Leave unresolved values blank and flag them in the checks.
- Keep the tables in `tool/nasr_schema.sql` and their value formats for
  released apps, including fixed-width fuels and outlet frequencies,
  whole-foot airport elevations and Y for lighted segmented circles.
  Read CSV columns by name and stop on an unknown code. Leave unpublished
  facts blank, including whether a center frequency is charted. Keep
  frequency suffixes as supplied.
  Validate each DMS hemisphere and require exactly one record per named
  runway end. Preserve attendance field positions and remark subjects.
  Keep both physical runway-end positions in degrees for map patterns.
  Leave missing positions null and keep displaced thresholds separate.
  Include radar, military operations and airspace notes in tower remarks.
  Keep satellite frequency restrictions on the served airport's channel.
- Preserve aviation abbreviations when formatting NASR CSV names. In
  `tool/load_wx_stations.pl`, keep the weather feed's capitalization in
  `wxs.STATION_NAME` and normalize whitespace only. FlightIntel displays
  those names directly.
- A loader change or failed refresh requires a rebuild. Invalidate the build
  stamp before changing inputs and stop on SQLite errors. Keep the source date
  and active record count in the obstacle database and validate both. Refresh
  obstacles with `--refresh dof` close to the cycle start, before publishing.
  Check the full 28-day d-TPP and 56-day Chart Supplement intervals.
- Run `python3 -m unittest discover tool/t` and `prove tool/t` after changes
  under `tool/`. Build, check and publish use `tool/data` beside the scripts.
  Set `FLIGHTINTEL_DATA` only to use another directory.

## Reliability and Android vitals

- For crash and ANR reviews, use the designated read-only reporting account.
  Check affected version codes, stack traces and the current source before
  deciding whether a report still applies. Distinguish the published version
  from changes on `master` and `next`. Keep credentials and signing files out
  of Git and logs.
- Mounted storage can still have an unavailable app database directory.
  Treat this separately from an empty catalog. Resolve the directory again
  on retry so the existing databases can be used. See `data/DatabaseManager.kt`
  and `AppRoute.STORAGE` in `FlightIntel.kt`.
- `SystemUtils.getExternalDir` returns null while shared storage is unavailable.
  Look it up again on each use. Caches that can be downloaded again use
  `SystemUtils.getCacheDir`. Never save user data or `FileProvider` files
  to the fallback.
- Keep chart and library paths under their external directories. Download
  PDFs with `utils/DownloadedFiles.kt`, which only exposes a complete,
  nonempty file. Report unavailable files without opening the PDF viewer.
  Expire Class B graphics older than 24 hours after resolving storage for
  each request.
- Enable scratch pad editing and sharing once the selected pad has been
  read. When storage is unavailable, still allow drawing and sharing on a
  blank pad, but never save it over the unread files, so saved strokes
  and legacy images survive. A legacy image that reads but won't decode
  is damaged: load the pad without it. Keep those temporary pads in
  `ScratchPadViewModel` so they survive rotation, and never save them during
  that visit. Share images from the app cache's `shared` folder through
  `ScratchPadFileProvider`, which has its own authority. FileProvider keeps
  each authority's roots from its first use, so a share during an outage
  must not affect the provider for PDFs and checklists. Keep cache paths
  out of `filepaths.xml`.
- When a required database cannot be opened, cancel the query with
  `DatabaseUnavailableException`. Only the resumed entry can request
  recovery through `ActivityBase.showDatabaseUnavailable`.
- Use HTTPS for all downloads. Keep Android's default certificate and
  hostname checks and block cleartext traffic app-wide. Never retry a
  failed TLS connection over HTTP. Keep a failed refresh distinct from
  an HTTP 204 response, which can mean an empty set of PIREPs.
- Treat non-finite METAR and TAF measurements as missing during XML parsing.
  Keep the other readings usable and safe to write to the JSON cache.
  Write weather caches atomically and treat unreadable copies as missing
  so they are downloaded again. See `wx/utils/WxCache.kt`.

## Git and review

- Gradle JVM tests use US formatting for fixed display expectations. For
  locale-specific cases, change only `Locale.Category.FORMAT` and restore
  it in `finally`. Keep Android display formatting local to the device.
- Run routine read-only `grep` and `rg` searches without asking first.
- Check branch, status and diffs before editing or staging. Preserve manual
  edits, include requested changes and keep unrelated work out of the commit.
- Keep `master` as FlightIntel's GitHub default and `next` as the long-running
  development branch. Start work from a freshly fetched `origin/next`. Open every
  development PR against `next` with `gh pr create --base next`. Check the
  base before merging. Use `master` for the release PR and subsequent
  release steps described below. Keep targeting `main` in the separate
  `tfr-client` and `FlightIntel-api` repositories. Keep changes focused.
  The user has given standing approval for routine Git commands, including
  pushes, within the requested work. Respect environment permissions and
  the scope of the request.
- When asked to merge, check the staged diff with `git diff --cached --check`,
  commit and push outstanding changes, and create or reuse the PR. Wait for
  GitHub checks on the reviewed commit, merge it with a merge commit, then
  verify the result. Fast-forward the local PR base when safe. Report the
  PR, merge commit, verification results and any remaining local changes.
- After every merge, fetch and prune. Never delete `next`, `master` or the
  repository's default branch, even when their tips coincide.
  Delete local and remote topic branches
  fully merged into the fetched PR base. Check each local and remote tip
  independently and guard remote deletions against new pushes.
  Verify the remaining branches and report any cleanup still pending.
- A merge does not authorize publishing an app release.

## Release workflow

Use `$flightintel-release` in `.agents/skills/flightintel-release/`.
Run its helper scripts from the repository root.
Limit work to the requested phases. A review is read-only. Guide-only work
does not include a version bump, Play changes, tagging or release creation.

### Scope and version

1. Fetch remote refs and tags. Review work in progress at `origin/next`.
   Identify the previous confirmed production tag and exact target commit.
   For an existing release, verify its tag against the release record and
   exclude later changes.
2. Run `python3 .agents/skills/flightintel-release/scripts/release_scope.py <previous-tag> <target-ref>`.
   Inspect the first-parent history, PRs merged into `next` and diffs.
   Summarize user-visible changes, fixes, readiness and affected guide pages.
3. When ready to release, open a PR from `next` to `master`. Verify the
   reviewed `next` tip and checks, then merge with a merge commit when
   authorized. Verify that `origin/master` contains that tip. Continue
   the regular release steps from `master` in a clean checkout. Keep
   subsequent development on `next` out of this release.
4. In root `build.gradle.kts`, `versionName` uses `YY.MM.xx`. Use the calendar
   year and month. Start `xx` at `01` each month and increment it for each
   subsequent release that month. Remove the dots for `versionCode`, so
   `27.01.01` gives `270101`. Check for conflicts across Play tracks.
   Use a separate version bump branch from `origin/master` and target
   `master` explicitly. Recheck the scope at the merged version commit.

### Build and verify

1. Build from the exact merged version commit. Run the debug tests and build
   above, exercise changed screens and run `./gradlew bundleRelease` with
   local signing configured. Verify the AAB with `jarsigner -verify` and
   confirm package `com.nadmm.airports`, version name and code. Record the
   commit and bundle SHA-256. Keep the matching R8 mapping from
   `build/outputs/mapping/release/mapping.txt` with the artifact.
2. Before upload, check the minified bundle from that checkout with
   `python3 .agents/skills/flightintel-release/scripts/check_notam_dex.py <release.aab> --dexdump <sdk>/build-tools/<version>/dexdump`.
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
2. Review the guide for every production release. Branch from current
   `master` and target `master` in the docs PR. Describe only the shipped
   revision. Update affected pages, settings, navigation and paired
   screenshots from the matching app.
   If nothing changed for users, report that and skip an empty PR.
3. Run the strict guide build above and inspect pages, links and both themes.
   After the docs PR merges, verify `.github/workflows/docs.yml` for the merge
   commit and check the affected pages and images on the live guide.
4. After the release, including any guide merge, fetch and rebase `next`
   onto the latest `origin/master`. Follow the release skill to preserve
   any newer work. Verify that `origin/next` contains `origin/master`.
5. Report version, build commit, track, rollout, test results, release links,
   docs PR, live verification, branch sync and outstanding steps as applicable.
