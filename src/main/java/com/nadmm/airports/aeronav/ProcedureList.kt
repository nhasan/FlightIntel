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

package com.nadmm.airports.aeronav

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.data.DownloadDates

@Composable
internal fun ProcedureSearch(
    query: String, count: Int, change: (String) -> Unit, close: () -> Unit, focus: Boolean, focused: () -> Unit,
) {
    val requester = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    LaunchedEffect(focus) {
        if (focus) {
            requester.requestFocus()
            focused()
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = query, onValueChange = change,
            modifier = Modifier.weight(1f).focusRequester(requester),
            label = {
                val matches = if (count == 1) "1 match" else "$count matches"
                Text(
                    if (query.isBlank()) "Find a procedure" else "Find · $matches",
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { change("") }) {
                        Icon(painterResource(R.drawable.ic_cancel_24), "Clear text")
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onSearch = { manager.clearFocus() }),
        )
        TextButton(onClick = { manager.clearFocus(); close() }) { Text("Done") }
    }
}

@Composable
internal fun ProcedureList(
    catalog: ProcedureCatalog, state: ProcedureState, groups: List<ProcedureGroup>, list: LazyListState,
    dates: DownloadDates, wide: Boolean, offline: Boolean, finding: Boolean, find: () -> Unit,
    folded: List<String>, toggle: (String) -> Unit, downloads: () -> Unit,
    downloadAll: () -> Unit, retry: () -> Unit, terms: List<String>, highlighted: Long?, open: (ProcedureChart) -> Unit,
) {
    val focus = LocalFocusManager.current
    val validity = catalog.cycle.validity(dates.now)
    val background = MaterialTheme.colorScheme.surface
    LazyColumn(
        modifier = Modifier.fillMaxSize(), state = list,
        contentPadding = PaddingValues(
            start = dimensionResource(R.dimen.padding_left), end = dimensionResource(R.dimen.padding_right),
            top = 4.dp, bottom = 16.dp,
        ),
    ) {
        if (!finding) {
            item("cycle") { ProcedureSummary(catalog, dates, wide, state, offline, downloadAll) }
        }
        if (validity != ProcedureValidity.CURRENT) {
            item("warning") { CycleWarning(catalog.cycle, dates, downloads) }
        }
        if (state.storageUnavailable || offline) {
            item("storage") {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (state.storageUnavailable) "Chart storage is unavailable."
                        else "Offline. You can open charts saved on this device.",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.storageUnavailable) TextButton(onClick = retry) { Text("Retry") }
                }
            }
        }
        if (!finding) {
            stickyHeader(key = "find") {
                Box(Modifier.fillMaxWidth().background(background).padding(top = 8.dp, bottom = 4.dp)) {
                    Surface(
                        onClick = find, modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(painterResource(R.drawable.ic_outline_search_24), null)
                            Text("Find a procedure", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (groups.isEmpty()) {
            item("empty") { Text("No matching procedures", Modifier.padding(vertical = 24.dp)) }
        }
        for (group in groups) {
            val expanded = finding || group.type !in folded
            item("heading-${group.type}", contentType = "heading") {
                ProcedureHeading(group, expanded, finding, terms) { toggle(group.type) }
            }
            if (expanded) {
                // Draw one continuous group card without composing hundreds of rows offscreen.
                itemsIndexed(group.charts, key = { _, chart -> chart.id }, contentType = { _, _ -> "chart" }) { i, chart ->
                    ProcedureRow(
                        chart, state.downloads.status(chart.pdfName), first = i == 0, last = i == group.charts.lastIndex,
                        enabled = !state.deleting && !state.storageUnavailable, terms = terms,
                        highlighted = chart.id == highlighted,
                        open = {
                            if (finding) focus.clearFocus()
                            open(it)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun matchedText(text: String, terms: List<String>): AnnotatedString {
    val colors = MaterialTheme.colorScheme
    return remember(text, terms, colors) {
        if (terms.isEmpty()) return@remember AnnotatedString(text)
        val highlight = SpanStyle(color = colors.onTertiaryContainer, background = colors.tertiaryContainer)
        buildAnnotatedString {
            append(text)
            for (range in text.procedureMatches(terms)) addStyle(highlight, range.first, range.last + 1)
        }
    }
}

@Composable
private fun ProcedureHeading(
    group: ProcedureGroup, expanded: Boolean, finding: Boolean, terms: List<String>, toggle: () -> Unit,
) {
    val action = if (finding) Modifier else Modifier.clickable(role = Role.Button, onClick = toggle)
        .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
    Row(
        Modifier.fillMaxWidth().then(action).semantics(mergeDescendants = true) { heading() }
            .heightIn(min = 48.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            matchedText(group.title, terms.filter(group::matchesCategory)),
            Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
        )
        Text(
            group.charts.size.toString(), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!finding) {
            Icon(painterResource(R.drawable.ic_outline_expand_more_24), null, Modifier.rotate(if (expanded) 180f else 0f))
        }
    }
}

@Composable
private fun ProcedureRow(
    chart: ProcedureChart, status: ProcedureFileState, first: Boolean, last: Boolean, enabled: Boolean,
    terms: List<String>, highlighted: Boolean, open: (ProcedureChart) -> Unit,
) {
    val top = if (first) 12.dp else 0.dp
    val bottom = if (last) 12.dp else 0.dp
    val colors = MaterialTheme.colorScheme
    val action = when (chart.action.firstOrNull()) {
        'A' -> "Added"
        'C' -> "Changed"
        'D' -> "Deleted"
        else -> null
    }
    Surface(
        shape = RoundedCornerShape(top, top, bottom, bottom),
        color = if (highlighted) colors.secondaryContainer else colors.surfaceContainer,
    ) {
        Column {
            if (!first) HorizontalDivider(Modifier.padding(start = 16.dp), color = colors.outlineVariant)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .clickable(enabled = enabled && !chart.deleted, role = Role.Button) { open(chart) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        matchedText(chart.name, terms), style = MaterialTheme.typography.bodyMedium,
                        color = if (chart.deleted) colors.onSurfaceVariant else colors.onSurface,
                    )
                    if (action != null || chart.code.isNotBlank()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (action != null) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (chart.deleted) colors.errorContainer else colors.tertiaryContainer,
                                    contentColor = if (chart.deleted) colors.onErrorContainer else colors.onTertiaryContainer,
                                ) {
                                    Text(action, Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (chart.code.isNotBlank()) {
                                Text(matchedText(chart.code, terms), style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (!chart.deleted) StatusIcon(status)
            }
        }
    }
}

@Composable
private fun StatusIcon(status: ProcedureFileState) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        when (status) {
            ProcedureFileState.SAVED -> Icon(
                painterResource(R.drawable.ic_outline_check_circle_24), "Saved on this device", tint = colors.primary,
            )
            ProcedureFileState.MISSING -> Icon(
                painterResource(R.drawable.ic_outline_download_24), "Download and open", tint = colors.onSurfaceVariant,
            )
            ProcedureFileState.DOWNLOADING -> CircularProgressIndicator(
                Modifier.size(22.dp).semantics { contentDescription = "Downloading" }, strokeWidth = 2.dp,
            )
            ProcedureFileState.QUEUED -> Icon(
                painterResource(R.drawable.ic_outline_access_time_24), "Queued", tint = colors.onSurfaceVariant,
            )
            ProcedureFileState.FAILED -> Icon(
                painterResource(R.drawable.ic_outline_refresh_24), "Retry download", tint = colors.error,
            )
        }
    }
}
