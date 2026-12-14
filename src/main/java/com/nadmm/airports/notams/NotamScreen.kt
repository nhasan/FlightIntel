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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
private enum class NotamFilter(val label: String) { ALL("All"), IN_EFFECT("In effect"), UPCOMING("Upcoming") }

/**
 * NOTAMs grouped by what they're about, each group able to fold away, with
 * chips to show only those in effect or those to come, and when there's
 * more than one group, chips to show only one. [onCopy] and
 * [onShare] are offered for each NOTAM. Times are in UTC, or with
 * [showLocalTime], in the location's time zone, else the device's. With
 * [plainLanguage], their contractions are written out. NOTAMs that have
 * ended aren't shown. [onScrolledDown] hears whether the list is scrolled down from its top, so
 * a pull down there scrolls it.
 */
@Composable
fun NotamScreen(
    state: NotamState,
    onRetry: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onShowMap: (NotamItem) -> Unit = {},
    showLocalTime: Boolean = false,
    plainLanguage: Boolean = false,
    onScrolledDown: (Boolean) -> Unit = {},
) {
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
            zone = if (showLocalTime) state.zone ?: ZoneId.systemDefault() else null,
            plainLanguage = plainLanguage,
            onCopy = onCopy,
            onShare = onShare,
            onShowMap = onShowMap,
            onScrolledDown = onScrolledDown,
        )
    }
}

@Composable
private fun LoadedNotams(
    state: NotamState.Loaded,
    zone: ZoneId?,
    plainLanguage: Boolean,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onShowMap: (NotamItem) -> Unit,
    onScrolledDown: (Boolean) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollBackward }.collect(onScrolledDown)
    }
    // Statuses such as "Ends in 40 min" keep up with the clock
    val now by produceState(Instant.now()) {
        while (true) {
            delay(60_000)
            value = Instant.now()
        }
    }
    var filter by rememberSaveable { mutableStateOf(NotamFilter.ALL) }
    var chosenSubject by rememberSaveable { mutableStateOf<NotamSubject?>(null) }
    var folded by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val padding = dimensionResource(R.dimen.item_padding)
    val current = remember(state.items, now) { NotamDisplay.current(state.items, now) }
    val subjects = remember(current) { current.map { it.subject }.distinct().sorted() }
    // None chosen once a refresh leaves none about it
    val subject = chosenSubject?.takeIf { it in subjects }
    fun NotamItem.passes(filter: NotamFilter) = when (filter) {
        NotamFilter.ALL -> true
        NotamFilter.IN_EFFECT -> NotamDisplay.timing(this, now) == NotamTiming.IN_EFFECT
        NotamFilter.UPCOMING -> NotamDisplay.timing(this, now) == NotamTiming.UPCOMING
    }
    // Each chip counts what it would show, with the other row's choice
    val ofSubject = current.filter { subject == null || it.subject == subject }
    val bySubject = current.filter { it.passes(filter) }.groupingBy { it.subject }.eachCount()
    val shown = ofSubject.filter { it.passes(filter) }
    val groups = remember(shown, now) { NotamDisplay.arrange(shown, now) }

    // The chips stay put above the list as it scrolls, set off from it by a
    // line once NOTAMs have scrolled under them
    Column(Modifier.fillMaxSize()) {
        ChipRow(Modifier.padding(top = 8.dp, bottom = if (subjects.size > 1) 0.dp else 8.dp)) {
            NotamFilter.entries.forEach {
                FilterChip(
                    selected = filter == it,
                    onClick = { filter = it },
                    label = { Text("${it.label} ${ofSubject.count { item -> item.passes(it) }}") },
                )
            }
        }
        if (subjects.size > 1) {
            ChipRow(Modifier.padding(bottom = 8.dp)) {
                subjects.forEach {
                    FilterChip(
                        selected = subject == it,
                        // Again to show them all
                        onClick = { chosenSubject = if (subject == it) null else it },
                        label = { Text("${it.title} ${bySubject[it] ?: 0}") },
                    )
                }
            }
        }
        HorizontalDivider(
            color = if (listState.canScrollBackward) MaterialTheme.colorScheme.outlineVariant else Color.Transparent,
        )
        NotamList(
            state, zone, plainLanguage, groups, current.isEmpty(), filter, folded, { folded = it }, listState, now,
            onCopy, onShare, onShowMap,
        )
    }
}

/** A row of chips, scrolling sideways when they don't fit */
@Composable
private fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = dimensionResource(R.dimen.item_padding))
            .then(modifier),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/** The NOTAMs below the filter chips, by subject */
@Composable
private fun NotamList(
    state: NotamState.Loaded,
    zone: ZoneId?,
    plainLanguage: Boolean,
    groups: Map<NotamSubject, List<NotamItem>>,
    noneAtAll: Boolean,
    filter: NotamFilter,
    folded: Set<String>,
    onFold: (Set<String>) -> Unit,
    listState: LazyListState,
    now: Instant,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onShowMap: (NotamItem) -> Unit,
) {
    val padding = dimensionResource(R.dimen.item_padding)
    LazyColumn(
        Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()),
        state = listState,
        contentPadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            .asPaddingValues(),
    ) {
        state.error?.let {
            item(key = "error") {
                Note("Couldn't refresh: $it", Modifier.padding(horizontal = padding, vertical = 8.dp))
            }
        }
        if (groups.isEmpty()) {
            item(key = "none") {
                Note(
                    if (noneAtAll) "No NOTAMs" else "None ${filter.label.lowercase()}",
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
                        isNew = item.key in state.newKeys,
                        location = state.location,
                        zone = zone,
                        plainLanguage = plainLanguage,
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
    isNew: Boolean,
    location: String,
    zone: ZoneId?,
    plainLanguage: Boolean,
    now: Instant,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onShowMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var showIcao by rememberSaveable(item.key) { mutableStateOf(false) }
    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildString {
                        append(item.number)
                        item.icaoNumber?.let { append(" (").append(it).append(')') }
                        item.otherLocation?.let { append(" · ").append(it) }
                    },
                    modifier = Modifier.weight(1f).padding(top = 12.dp),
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
                    if (isNew) Badge("New", colors.primary, colors.onPrimary)
                    // Not confirmed by the airport: a caution, as a closure is
                    if (item.unverified) Badge("Unverified", colors.errorContainer, colors.onErrorContainer)
                    item.restriction?.let {
                        if (it.serious) Badge(it.label, colors.errorContainer, colors.onErrorContainer)
                        else Badge(it.label, colors.surfaceContainerHighest, colors.onSurfaceVariant)
                    }
                    // Yet to start, or outside its scheduled times
                    val upcoming = !NotamDisplay.activeNow(item, now)
                    Badge(
                        NotamDisplay.status(item, now),
                        if (upcoming) colors.tertiaryContainer else colors.secondaryContainer,
                        if (upcoming) colors.onTertiaryContainer else colors.onSecondaryContainer,
                    )
                }
                SelectionContainer {
                    // Copy and Share give the text as issued
                    val text = remember(item.text, plainLanguage) {
                        if (plainLanguage) NotamPlainLanguage.decode(item.text) else item.text
                    }
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
                if (showIcao) item.icaoText?.let { IcaoText(it) }
                Column {
                    NotamDisplay.fieldConditionObserved(item, zone, now)?.let { Detail(it) }
                    NotamDisplay.scheduleText(item, zone, now)?.let { Detail(it) }
                    NotamDisplay.qLineDetails(item)?.let { Detail(it) }
                    Detail(NotamDisplay.period(item, zone, now))
                    item.issued?.let { issued ->
                        Detail(buildString {
                            append("Issued ").append(NotamDisplay.time(issued, zone, now))
                            item.updated?.takeIf { it != issued }?.let {
                                append(", updated ").append(NotamDisplay.time(it, zone, now))
                            }
                        })
                    }
                }
                // Where it is, for the NOTAMs that say, and the ICAO format, for those that have it
                if (item.shapes.isNotEmpty() || item.icaoText != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (item.shapes.isNotEmpty()) {
                            AssistChip(
                                onClick = onShowMap,
                                label = { Text("Show on map") },
                                leadingIcon = {
                                    Icon(
                                        painterResource(R.drawable.ic_outline_map_24),
                                        contentDescription = null,
                                        modifier = Modifier.size(AssistChipDefaults.IconSize),
                                    )
                                },
                            )
                        }
                        if (item.icaoText != null) {
                            // Checked while it shows
                            FilterChip(
                                selected = showIcao,
                                onClick = { showIcao = !showIcao },
                                label = { Text("ICAO format") },
                                leadingIcon = if (showIcao) {
                                    {
                                        Icon(
                                            painterResource(R.drawable.ic_outline_check_24),
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                                        )
                                    }
                                } else null,
                            )
                        }
                    }
                }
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
