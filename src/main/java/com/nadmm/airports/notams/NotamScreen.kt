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
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.FlightPreview
import com.nadmm.airports.ui.FlightTimeChips
import com.nadmm.airports.ui.NoticeActions
import com.nadmm.airports.ui.NoticeRefreshBox
import com.nadmm.airports.ui.NoticeSearchField
import com.nadmm.airports.ui.NoticeToolbar
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.rememberFilterBarScroll
import com.nadmm.airports.ui.rememberNoticeSearchFocus
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.ui.scrollingFilterBar
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

@Composable
internal fun NotamScreen(
    state: NotamState, localTime: Boolean, refreshing: Boolean, cards: NotamCards,
    preview: FlightPreview?, interactive: Boolean, initialKey: String?,
    onPreview: (FlightPreview?) -> Unit, onBack: () -> Unit, onRefresh: () -> Unit, onShowMap: (String) -> Unit,
) {
    val live = Instant.ofEpochMilli(liveTimeMillis())
    val zone = state.target?.displayZone(localTime)
    val list = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    fun search(value: String?) {
        if (query.orEmpty() != value.orEmpty()) list.requestScrollToItem(0)
        query = value
    }
    fun selectTime(value: FlightPreview?) {
        onPreview(value)
        list.requestScrollToItem(0)
    }
    fun navigate() {
        if (query != null) search(null) else onBack()
    }
    BackHandler(enabled = interactive && query != null, onBack = ::navigate)
    Column(Modifier.fillMaxSize()) {
        NotamListHeader(state, live, list.canScrollBackward, query, ::search, ::navigate, refreshing, onRefresh)
        NotamIndicators(
            state as? NotamState.Loaded, preview?.instant, live, zone,
            onNow = { selectTime(null) }, retry = onRefresh, refreshing = refreshing,
        )
        when (state) {
            is NotamState.Loading -> NotamLoading()
            is NotamState.Failed -> NotamUnavailable("Couldn’t load NOTAMs. ${state.error}", retry = onRefresh)
            is NotamState.Loaded -> NoticeRefreshBox(list, refreshing, onRefresh) {
                NotamList(
                    state, list, cards, initialKey, query.orEmpty(), { search(null) },
                    zone, live, preview, ::selectTime, onShowMap,
                )
            }
        }
    }
}

@Composable
private fun NotamListHeader(
    state: NotamState, live: Instant, lifted: Boolean, query: String?, search: (String?) -> Unit,
    navigate: () -> Unit, refreshing: Boolean, refresh: () -> Unit,
) {
    val target = state.target
    val requester = rememberNoticeSearchFocus(query != null)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth >= 600.dp && maxHeight < 540.dp
        val searchWidth = minOf(maxWidth * 0.4f, 400.dp)
        val field = @Composable {
            if (query != null) NoticeSearchField("Search NOTAMs", query, requester, search) { search(null) }
        }
        Column {
            NoticeToolbar(
                title = target?.let { "${it.location} NOTAMs" } ?: "NOTAMs",
                subtitle = target?.name,
                detail = target?.navaidType,
                age = (state as? NotamState.Loaded)?.let { NotamDisplay.age(it.fetchedAt, live) },
                lifted = lifted, navigate = navigate,
            ) {
                if (compact && query != null) Box(Modifier.width(searchWidth)) { field() }
                NoticeActions(
                    searchOpen = query != null,
                    toggleSearch = { search(if (query == null) "" else null) },
                    refreshEnabled = !refreshing && state !is NotamState.Loading,
                    refresh = refresh,
                )
            }
            if (!compact) field()
        }
    }
}

@Composable
private fun NotamList(
    state: NotamState.Loaded, list: LazyListState, cards: NotamCards, initialKey: String?,
    query: String, clearSearch: () -> Unit, zone: ZoneId?, live: Instant,
    preview: FlightPreview?, onPreview: (FlightPreview?) -> Unit, onShowMap: (String) -> Unit,
) {
    val now = preview?.instant ?: live
    var filters by rememberSerializable { mutableStateOf(NotamFilters()) }
    var folded by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val index = remember(state.items, state.changes, now) { NotamIndex(state.items, now, state.changes) }
    val results = remember(index, query, filters) { NotamResults(index, query, filters) }
    fun select(value: NotamFilters) {
        filters = value
        list.requestScrollToItem(0)
    }
    fun resetAll() {
        select(NotamFilters())
        folded = emptySet()
        clearSearch()
        onPreview(null)
    }

    val feedback = rememberFeedback()
    var jumped by rememberSaveable { mutableStateOf(false) }
    var highlighted by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(initialKey) {
        if (initialKey == null || jumped) return@LaunchedEffect
        jumped = true
        val jump = results.jumpTo(initialKey, folded)
        if (jump == null) {
            feedback.show("This NOTAM is no longer in the list.")
        } else {
            folded = jump.folded
            list.requestScrollToItem(jump.index)
            highlighted = initialKey
            delay(2.seconds)
            highlighted = null
        }
    }

    val padding = dimensionResource(R.dimen.item_padding)
    val filterScroll = rememberFilterBarScroll(list)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().nestedScroll(filterScroll),
            state = list, contentPadding = screenInsets.asPaddingValues(),
        ) {
            scrollingFilterBar(list, filterScroll) {
                FlightTimeChips(preview, zone, layout = { chips ->
                    NotamFilterBar(results, ::select, ::resetAll, chips)
                }, select = onPreview)
            }
            if (results.groups.isEmpty()) {
                item(key = "none") {
                    EmptyNotams(
                        index.current.isEmpty(), state.savedAt != null, query.isNotBlank(),
                        filters.applied, preview != null, clearSearch, { select(NotamFilters()) }, { onPreview(null) },
                    )
                }
            }
            results.groups.forEach { [subject, items] ->
                val open = subject.name !in folded
                item(key = subject.name, contentType = "subject") {
                    GroupHeader(subject.title, items.size, open) {
                        folded = if (open) folded + subject.name else folded - subject.name
                    }
                }
                if (open) {
                    items(items, key = { it.key }, contentType = { "notice" }) { item ->
                        val colors = MaterialTheme.colorScheme
                        val background by animateColorAsState(
                            if (highlighted == item.key) colors.secondaryContainer else colors.surface,
                            label = "Selected NOTAM",
                        )
                        OutlinedCard(
                            Modifier.fillMaxWidth().padding(horizontal = padding, vertical = 4.dp),
                            colors = CardDefaults.outlinedCardColors(containerColor = background, contentColor = colors.onSurface),
                        ) {
                            NotamContent(
                                item, state.changes[item.key], state.target.location, zone, now, feedback, cards,
                                onShowMap = item.mapKey?.let { key -> { onShowMap(key) } },
                            )
                        }
                    }
                }
            }
        }
        FeedbackHost(feedback, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(screenInsets))
    }
}

@Composable
private fun EmptyNotams(
    empty: Boolean, saved: Boolean, searching: Boolean, filtered: Boolean, preview: Boolean,
    clearSearch: () -> Unit, clearFilters: () -> Unit, returnToNow: () -> Unit,
) {
    val message = when {
        empty && saved -> "No matching NOTAMs in the saved data"
        empty && preview -> "No NOTAMs in this preview"
        empty -> "No NOTAMs"
        searching && filtered -> "No NOTAMs match your search and filters"
        searching -> "No NOTAMs match your search"
        else -> "No NOTAMs match the filters"
    }
    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (searching) TextButton(onClick = clearSearch) { Text("Clear search") }
            if (filtered) TextButton(onClick = clearFilters) { Text("Clear filters") }
            if (preview) TextButton(onClick = returnToNow) { Text("Return to Now") }
        }
    }
}

@Composable
private fun GroupHeader(title: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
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
