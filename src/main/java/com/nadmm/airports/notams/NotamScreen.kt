/*
 * FlightIntel for Pilots
 *
 * Copyright 2026 Nadeem Hasan <nhasan@nadmm.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.nadmm.airports.notams

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.Note
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

/** Which NOTAMs the chips at the top show */
private enum class NotamFilter(val label: String) { ALL("All"), IN_EFFECT("Active"), UPCOMING("Upcoming") }

/**
 * NOTAMs grouped by what they're about, each group able to fold away, with
 * chips to show only those in effect or those to come, and when there's
 * more than one group, chips to show only one. [onCopy] and
 * [onShare] are offered for each NOTAM. Times are in UTC, or with
 * [showLocalTime], in the location's time zone, else the device's.
 * Contractions are written out unless Raw is selected. NOTAMs that have
 * ended aren't shown. [onScrolledDown] hears whether the list is scrolled down from its top, so
 * a pull down there scrolls it.
 */
@Composable
fun NotamScreen(
    state: NotamState,
    searchOpen: Boolean,
    onCloseSearch: () -> Unit,
    onRetry: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onShowMap: (NotamItem) -> Unit = {},
    showLocalTime: Boolean = false,
    onScrolledDown: (Boolean) -> Unit = {},
) {
    var query by rememberSaveable(searchOpen) { mutableStateOf("") }
    BackHandler(enabled = searchOpen, onBack = onCloseSearch)
    Column(Modifier.fillMaxSize()) {
        if (searchOpen) {
            val requester = remember { FocusRequester() }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = dimensionResource(R.dimen.item_padding))
                    .focusRequester(requester),
                label = { Text("Search NOTAMs") },
                trailingIcon = {
                    IconButton(onClick = onCloseSearch) {
                        Icon(painterResource(R.drawable.ic_cancel_24), contentDescription = "Close search")
                    }
                },
                singleLine = true,
            )
            LaunchedEffect(requester) { requester.requestFocus() }
        }
        when (state) {
            NotamState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is NotamState.Failed -> Column(
                Modifier.fillMaxSize().padding(dimensionResource(R.dimen.item_padding)),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Note("Couldn't get the NOTAMs: ${state.error}")
                Button(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) { Text("Try again") }
            }
            is NotamState.Loaded -> LoadedNotams(
                state = state,
                query = query,
                onClearSearch = onCloseSearch,
                zone = if (showLocalTime) state.zone ?: ZoneId.systemDefault() else null,
                onCopy = onCopy,
                onShare = onShare,
                onShowMap = onShowMap,
                onScrolledDown = onScrolledDown,
            )
        }
    }
}

@Composable
private fun LoadedNotams(
    state: NotamState.Loaded,
    query: String,
    onClearSearch: () -> Unit,
    zone: ZoneId?,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onShowMap: (NotamItem) -> Unit,
    onScrolledDown: (Boolean) -> Unit,
) {
    // Statuses such as "Ends in 40 min" keep up with the clock
    val live by produceState(Instant.now()) {
        while (true) {
            delay(60_000)
            value = Instant.now()
        }
    }
    var preview by rememberSaveable { mutableStateOf<Long?>(null) }
    var presetHours by rememberSaveable { mutableStateOf<Int?>(null) }
    val now = preview?.let { Instant.ofEpochMilli(it) } ?: live
    var fresh by rememberSaveable { mutableStateOf(false) }
    var modified by rememberSaveable { mutableStateOf(false) }
    var serious by rememberSaveable { mutableStateOf(false) }
    var picker by rememberSaveable { mutableStateOf(false) }
    if (picker) FlightPicker(now, zone ?: java.time.ZoneOffset.UTC, { picker = false }) {
        presetHours = null
        preview = it.toEpochMilli()
        picker = false
    }
    var filter by rememberSaveable { mutableStateOf(NotamFilter.ALL) }
    var chosenSubject by rememberSaveable { mutableStateOf<NotamSubject?>(null) }
    var folded by rememberSaveable { mutableStateOf(emptySet<String>()) }
    (val items, val changes) = state
    val current = remember(items, now) { NotamDisplay.current(items, now) }
    val subjects = remember(current) { current.map { it.subject }.distinct().sorted() }
    // None chosen once a refresh leaves none about it
    val subject = chosenSubject?.takeIf { it in subjects }
    fun NotamItem.passes(filter: NotamFilter) = when (filter) {
        NotamFilter.ALL -> true
        NotamFilter.IN_EFFECT -> NotamDisplay.activeNow(this, now)
        NotamFilter.UPCOMING -> NotamDisplay.upcoming(this, now)
    }
    // Each chip counts what it would show, with the other row's choice
    val searched = remember(current, query) { current.filter { NotamDisplay.matches(it, query) } }
    fun NotamItem.matchesChange() = NotamDisplay.matchesChange(changes[key], fresh, modified)
    val candidates = searched.filter { it.matchesChange() && (!serious || it.restriction?.serious == true) }
    val ofSubject = candidates.filter { subject == null || it.subject == subject }
    val bySubject = candidates.filter { it.passes(filter) }.groupingBy { it.subject }.eachCount()
    val shown = ofSubject.filter { it.passes(filter) }
    val groups = remember(shown, now) { NotamDisplay.arrange(shown, now) }
    val timed = searched.filter { (subject == null || it.subject == subject) && it.passes(filter) }
    val changeCounts = timed.filter { !serious || it.restriction?.serious == true }
        .groupingBy { changes[it.key] }.eachCount()
    val seriousCount = timed.count { it.restriction?.serious == true && it.matchesChange() }

    NotamList(
        state, zone, groups, current.isEmpty(), folded, { folded = it }, onScrolledDown, now,
        onCopy, onShare, onShowMap,
    ) {
        ChipRow {
            FilterChip(preview == null, {
                presetHours = null
                preview = null
            }, { Text("Now") })
            for (hours in listOf(2, 6)) {
                FilterChip(presetHours == hours, {
                    presetHours = hours
                    preview = Instant.now().plusSeconds(hours * 3600L).toEpochMilli()
                }, { Text("+${hours}h") })
            }
            val custom = preview != null && presetHours == null
            FilterChip(custom, { picker = true }, {
                Text(if (custom) NotamDisplay.time(now, zone, live) else "Custom")
            })
        }
        ChipRow {
            NotamFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = {
                        // Only a second tap on All clears the other filters.
                        if (option == NotamFilter.ALL && filter == NotamFilter.ALL) {
                            fresh = false
                            modified = false
                            serious = false
                            chosenSubject = null
                            presetHours = null
                            preview = null
                            folded = emptySet()
                            onClearSearch()
                        }
                        filter = option
                    },
                    label = { Text("${option.label} ${ofSubject.count { it.passes(option) }}") },
                )
            }
        }
        ChipRow {
            FilterChip(fresh, { fresh = !fresh }, { Text("New ${changeCounts[NotamChange.NEW] ?: 0}") })
            FilterChip(modified, { modified = !modified }, {
                Text("Modified ${changeCounts[NotamChange.MODIFIED] ?: 0}")
            })
            FilterChip(serious, { serious = !serious }, { Text("Closures & outages $seriousCount") })
            if (subjects.size > 1) {
                subjects.forEach { category ->
                    FilterChip(
                        selected = subject == category,
                        onClick = { chosenSubject = if (subject == category) null else category },
                        label = { Text("${category.title} ${bySubject[category] ?: 0}") },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = dimensionResource(R.dimen.item_padding)),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/** Observe actual list travel without consuming any of it or counting overscroll. */
internal class NotamFilterScroll(
    private val revealPx: Float,
    private val hidePx: Float,
) : NestedScrollConnection {
    var revealed by mutableStateOf(false)
        private set
    private var travel = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // Measure from the furthest point reached. Small reversals cancel out.
        val towardToggle = if (revealed) -consumed.y else consumed.y
        travel = (travel + towardToggle).coerceAtLeast(0f)
        val threshold = if (revealed) hidePx else revealPx
        if (travel >= threshold) {
            revealed = !revealed
            travel = 0f
        }
        return Offset.Zero
    }

    fun resetAtTop() {
        // At the top the header is already visible and should move with the list.
        revealed = false
        travel = 0f
    }
}

/** The NOTAMs below the filter chips, by subject */
@Composable
private fun NotamList(
    state: NotamState.Loaded,
    zone: ZoneId?,
    groups: Map<NotamSubject, List<NotamItem>>,
    noneAtAll: Boolean,
    folded: Set<String>,
    onFold: (Set<String>) -> Unit,
    onScrolledDown: (Boolean) -> Unit,
    now: Instant,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onShowMap: (NotamItem) -> Unit,
    controls: @Composable () -> Unit,
) {
    val padding = dimensionResource(R.dimen.item_padding)
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val filterScroll = remember(density) {
        with(density) { NotamFilterScroll(revealPx = 24.dp.toPx(), hidePx = 36.dp.toPx()) }
    }
    LaunchedEffect(listState, filterScroll) {
        snapshotFlow { listState.canScrollBackward }.collect { scrolled ->
            if (!scrolled) filterScroll.resetAtTop()
            onScrolledDown(scrolled)
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()).nestedScroll(filterScroll),
        state = listState,
        contentPadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            .asPaddingValues(),
    ) {
        state.error?.let {
            item(key = "error") {
                Note("Couldn't refresh: $it", Modifier.padding(horizontal = padding, vertical = 8.dp))
            }
        }
        stickyHeader(key = "controls") { index ->
            val reveal by animateFloatAsState(
                targetValue = if (filterScroll.revealed) 1f else 0f,
                animationSpec = tween(150),
                label = "Reveal NOTAM filters",
            )
            Surface(
                Modifier.fillMaxWidth().graphicsLayer {
                    // Follow the list until the bar clears the top. Reverse direction
                    // anywhere in the list to bring it back over the cards.
                    val distance = when {
                        listState.firstVisibleItemIndex < index -> 0f
                        listState.firstVisibleItemIndex == index -> listState.firstVisibleItemScrollOffset.toFloat()
                        else -> size.height
                    }
                    translationY = -minOf(distance, size.height * (1f - reveal))
                },
            ) {
                Column { controls() }
            }
        }
        if (groups.isEmpty()) {
            item(key = "none") {
                Note(
                    if (noneAtAll) "No NOTAMs" else "No matching NOTAMs",
                    Modifier.padding(padding),
                )
            }
        }
        groups.forEach { (subject, items) ->
            val open = subject.name !in folded
            item(key = subject.name) {
                GroupHeader(subject.title, items.size, open) {
                    onFold(if (open) folded + subject.name else folded - subject.name)
                }
            }
            if (open) {
                items(items, key = { it.key }) { item ->
                    NotamCard(
                        item = item,
                        change = state.changes[item.key],
                        location = state.location,
                        zone = zone,
                        now = now,
                        onCopy = onCopy,
                        onShare = onShare,
                        onShowMap = { onShowMap(item) },
                        modifier = Modifier.padding(horizontal = padding, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(title: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = dimensionResource(R.dimen.item_padding), vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$title ($count)",
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
        )
        Icon(
            painterResource(R.drawable.ic_outline_expand_more_24),
            contentDescription = if (open) "Fold $title" else "Show $title",
            modifier = Modifier.rotate(if (open) 180f else 0f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NotamCard(
    item: NotamItem,
    change: NotamChange?,
    location: String,
    zone: ZoneId?,
    now: Instant,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onShowMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var showRaw by rememberSaveable(item.key) { mutableStateOf(false) }
    var showIcao by rememberSaveable(item.key) { mutableStateOf(false) }
    var showQLine by rememberSaveable(item.key) { mutableStateOf(false) }
    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildString {
                        append(facility.find(item.text)?.value?.plus(" · ").orEmpty())
                        append(item.number)
                        item.icaoNumber?.let { append(" (").append(it).append(')') }
                        item.otherLocation?.let { append(" · ").append(it) }
                    },
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                // Copy and Share give the text as issued, its times as shown
                val asText = { NotamDisplay.asText(item, location, zone, now) }
                CardAction(R.drawable.ic_outline_content_copy_24, "Copy NOTAM") { onCopy(asText()) }
                CardAction(R.drawable.ic_outline_share_24, "Share NOTAM") { onShare(asText()) }
            }
            Column(
                Modifier.padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (change) {
                        NotamChange.NEW -> Badge("New", colors.primary, colors.onPrimary)
                        NotamChange.MODIFIED -> Badge("Modified", colors.onTertiaryContainer, colors.tertiaryContainer)
                        null -> Unit
                    }
                    // Not confirmed by the airport: a caution, as a closure is
                    if (item.unverified) Badge("Unverified", colors.errorContainer, colors.onErrorContainer)
                    item.restriction?.let {
                        if (it.serious) Badge(it.label, colors.errorContainer, colors.onErrorContainer)
                        else Badge(it.label, colors.surfaceContainerHighest, colors.onSurfaceVariant)
                    }
                    // Yet to start, or outside its scheduled times
                    val upcoming = !NotamDisplay.activeNow(item, now)
                    Badge(
                        item.displayStatus(now),
                        if (upcoming) colors.tertiaryContainer else colors.secondaryContainer,
                        if (upcoming) colors.onTertiaryContainer else colors.onSecondaryContainer,
                    )
                    NotamDisplay.expirationLabel(item, now)?.let {
                        Badge(it, colors.surfaceContainerHighest, colors.onSurfaceVariant)
                    }
                }
                SelectionContainer {
                    val text = remember(item.text, showRaw) {
                        if (showRaw) item.text else NotamPlainLanguage.decode(item.text)
                    }
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
                Column {
                    Detail(NotamDisplay.period(item, zone, now))
                    NotamDisplay.fieldConditionObserved(item, zone, now)?.let { Detail(it) }
                    NotamDisplay.scheduleText(item, zone, now)?.let { Detail(it) }
                    item.issued?.let { issued ->
                        Detail(buildString {
                            append("Issued ").append(NotamDisplay.time(issued, zone, now))
                            item.updated?.takeIf { it != issued }?.let {
                                append(", updated ").append(NotamDisplay.time(it, zone, now))
                            }
                        })
                    } ?: item.updated?.let { Detail("Updated ${NotamDisplay.time(it, zone, now)}") }
                }
                val qLine = NotamDisplay.qLineDetails(item)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(showRaw, { showRaw = !showRaw }, { Text("Raw") })
                    if (item.icaoText != null) {
                        FilterChip(showIcao, { showIcao = !showIcao }, { Text("ICAO") })
                    }
                    if (qLine != null) {
                        FilterChip(showQLine, { showQLine = !showQLine }, { Text("Q-line") })
                    }
                    if (item.shapes.isNotEmpty()) {
                        AssistChip(
                            onClick = onShowMap,
                            label = { Text("Map") },
                            leadingIcon = {
                                Icon(
                                    painterResource(R.drawable.ic_outline_map_24),
                                    contentDescription = null,
                                    modifier = Modifier.size(AssistChipDefaults.IconSize),
                                )
                            },
                        )
                    }
                }
                if (showIcao) item.icaoText?.let { IcaoText(it) }
                if (showQLine && qLine != null) Detail(qLine)
            }
        }
    }
}

/** One of a card's actions, as an icon at its top right */
@Composable
private fun CardAction(icon: Int, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The whole NOTAM in ICAO format, Q-line and all, set off as written */
@Composable
private fun IcaoText(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SelectionContainer {
            Text(
                text,
                modifier = Modifier.padding(8.dp),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun Badge(label: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small) {
        Text(label, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Detail(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Start,
    )
}

private val facility = Regex("""\b(?:RWY|TWY) [A-Z0-9]+(?:/[A-Z0-9]+)*\b""")

private fun NotamItem.displayStatus(at: Instant) =
    if (schedule != null && activity == null) "Check schedule" else NotamDisplay.status(this, at)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlightPicker(at: Instant, zone: ZoneId, dismiss: () -> Unit, select: (Instant) -> Unit) {
    val local = at.atZone(zone)
    val date = rememberDatePickerState(initialSelectedDateMillis = local.toLocalDate().toEpochDay() * 86400000L)
    val time = rememberTimePickerState(local.hour, local.minute, is24Hour = true)
    var clock by rememberSaveable { mutableStateOf(false) }
    if (!clock) {
        DatePickerDialog(onDismissRequest = dismiss, confirmButton = {
            TextButton(onClick = { clock = true }, enabled = date.selectedDateMillis != null) { Text("Next") }
        }, dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } }) {
            DatePicker(date)
        }
    } else {
        val day = java.time.LocalDate.ofEpochDay(requireNotNull(date.selectedDateMillis) / 86400000L)
        val chosen = day.atTime(time.hour, time.minute)
        val offsets = zone.rules.getValidOffsets(chosen)
        val instant = offsets.singleOrNull()?.let { chosen.toInstant(it) }
        val valid = instant != null && instant.isAfter(Instant.now())
        AlertDialog(onDismissRequest = dismiss, title = { Text("$day · ${zone.id}") },
            text = {
                Column {
                    TimeInput(time)
                    if (!valid) Text("Choose an unambiguous future time.")
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = { instant?.let(select) }) { Text("Preview") }
            },
            dismissButton = { TextButton(onClick = { clock = false }) { Text("Back") } })
    }
}
