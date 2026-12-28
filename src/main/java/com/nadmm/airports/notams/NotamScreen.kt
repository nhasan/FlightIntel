/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.FlightPreview
import com.nadmm.airports.ui.FlightTimeChips
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.Note
import com.nadmm.airports.ui.NoticeActions
import com.nadmm.airports.ui.NoticeChangeChips
import com.nadmm.airports.ui.NoticePreviewIndicator
import com.nadmm.airports.ui.NoticeRefreshBox
import com.nadmm.airports.ui.NoticeSearchField
import com.nadmm.airports.ui.NoticeToolbar
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.rememberFilterBarScroll
import com.nadmm.airports.ui.rememberNoticeSearchFocus
import com.nadmm.airports.ui.scrollingFilterBar
import java.time.Instant
import java.time.ZoneId

/** Which NOTAMs the chips at the top show */
private enum class NotamFilter(val label: String) { ALL("All"), IN_EFFECT("Active"), UPCOMING("Upcoming") }

@Composable
internal fun NotamScreen(
    state: NotamState, localTime: Boolean, refreshing: Boolean,
    onBack: () -> Unit, onRefresh: () -> Unit, onShowMap: (NotamMapRequest) -> Unit,
) {
    val target = state.target
    val loaded = state as? NotamState.Loaded
    val zone = target?.displayZone(localTime)
    val live = Instant.ofEpochMilli(liveTimeMillis())
    var preview by rememberSaveable { mutableStateOf<FlightPreview?>(null) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val requester = rememberNoticeSearchFocus(query != null)
    val list = rememberLazyListState()
    fun closeSearch() { query = null }
    BackHandler(enabled = query != null, onBack = ::closeSearch)

    Surface {
        Column(Modifier.fillMaxSize()) {
            NoticeToolbar(
                title = target?.let { "${it.location} NOTAMs" } ?: "NOTAMs",
                subtitle = target?.name,
                detail = target?.navaidType,
                age = loaded?.let { NotamDisplay.subtitle(if (it.error != null) "Saved" else null, it.fetchedAt, live) },
                lifted = list.canScrollBackward,
                navigate = { if (query != null) closeSearch() else onBack() },
            ) {
                NoticeActions(
                    searchOpen = query != null,
                    toggleSearch = { query = if (query == null) "" else null },
                    refreshEnabled = !refreshing && state !is NotamState.Loading,
                    refresh = onRefresh,
                )
            }
            query?.let { NoticeSearchField("Search NOTAMs", it, requester, { value -> query = value }, ::closeSearch) }
            preview?.let { NoticePreviewIndicator(NotamDisplay.previewLabel(it.instant, zone, live)) { preview = null } }
            when (state) {
                is NotamState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is NotamState.Failed -> Column(
                    Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    )).padding(dimensionResource(R.dimen.item_padding)),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Note("Couldn't load NOTAMs. ${state.error}")
                    Button(onClick = onRefresh, modifier = Modifier.padding(top = 16.dp)) { Text("Try again") }
                }
                is NotamState.Loaded -> {
                    NoticeRefreshBox(list, refreshing, onRefresh) {
                        val feedback = rememberFeedback()
                        LoadedNotams(
                            state, list, feedback, onRefresh.takeUnless { refreshing },
                            query.orEmpty(), ::closeSearch, zone, live, preview, { preview = it },
                        ) { item -> state.mapRequest(item, preview?.instant)?.let(onShowMap) }
                        FeedbackHost(feedback, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(fragmentInsets))
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadedNotams(
    state: NotamState.Loaded,
    list: LazyListState,
    feedback: Feedback,
    retry: (() -> Unit)?,
    query: String,
    onClearSearch: () -> Unit,
    zone: ZoneId?,
    live: Instant,
    preview: FlightPreview?,
    onPreview: (FlightPreview?) -> Unit,
    onShowMap: (NotamItem) -> Unit,
) {
    val now = preview?.instant ?: live
    var selectedChanges by rememberSaveable { mutableStateOf(emptySet<NotamChange>()) }
    var serious by rememberSaveable { mutableStateOf(false) }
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
    fun NotamItem.matchesChange() = selectedChanges.matchesChange(changes[key])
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
        state, list, zone, groups, current.isEmpty(), folded, { folded = it }, now, feedback, retry, onShowMap,
    ) {
        ChipRow {
            FlightTimeChips(preview, zone, customLabel = { NotamDisplay.time(it, zone, live) }, select = onPreview)
        }
        ChipRow {
            NotamFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = {
                        // Only a second tap on All clears the other filters.
                        if (option == NotamFilter.ALL && filter == NotamFilter.ALL) {
                            selectedChanges = emptySet()
                            serious = false
                            chosenSubject = null
                            onPreview(null)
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
            NoticeChangeChips(changeCounts, selectedChanges) { selectedChanges = it }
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

/** The NOTAMs below the filter chips, by subject */
@Composable
private fun NotamList(
    state: NotamState.Loaded,
    listState: LazyListState,
    zone: ZoneId?,
    groups: Map<NotamSubject, List<NotamItem>>,
    noneAtAll: Boolean,
    folded: Set<String>,
    onFold: (Set<String>) -> Unit,
    now: Instant,
    feedback: Feedback,
    retry: (() -> Unit)?,
    onShowMap: (NotamItem) -> Unit,
    controls: @Composable () -> Unit,
) {
    val padding = dimensionResource(R.dimen.item_padding)
    val filterScroll = rememberFilterBarScroll(listState)
    LazyColumn(
        Modifier.fillMaxSize().nestedScroll(filterScroll),
        state = listState,
        contentPadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            .asPaddingValues(),
    ) {
        state.error?.let { reason ->
            item(key = "error") {
                InlineFeedback(
                    "Couldn’t refresh. $reason", Modifier.padding(start = padding, end = 6.dp),
                    enabled = retry != null,
                ) { retry?.invoke() }
            }
        }
        scrollingFilterBar(listState, filterScroll, controls)
        if (groups.isEmpty()) {
            item(key = "none") {
                Note(
                    if (noneAtAll) "No NOTAMs" else "No matching NOTAMs",
                    Modifier.padding(padding),
                )
            }
        }
        groups.forEach { [subject, items] ->
            val open = subject.name !in folded
            item(key = subject.name) {
                GroupHeader(subject.title, items.size, open) {
                    onFold(if (open) folded + subject.name else folded - subject.name)
                }
            }
            if (open) {
                items(items, key = { it.key }) { item ->
                    OutlinedCard(Modifier.fillMaxWidth().padding(horizontal = padding, vertical = 4.dp)) {
                        NotamContent(item, state.changes[item.key], state.target.location, zone, now, feedback) {
                            onShowMap(item)
                        }
                    }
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
