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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.data.DownloadDates
import com.nadmm.airports.ui.ExpandableHeader
import com.nadmm.airports.ui.FlightIntelEmptyState
import com.nadmm.airports.ui.ScreenPadding
import com.nadmm.airports.ui.SectionIndexHeading
import com.nadmm.airports.ui.SectionIndexRow
import com.nadmm.airports.ui.TextBadge
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.screenContentPadding
import com.nadmm.airports.ui.screenLayout
import com.nadmm.airports.ui.sectionIndexWidth

@Composable
internal fun ProcedureSearch(
    field: TextFieldState, count: Int, close: () -> Unit, focus: Boolean, focused: () -> Unit,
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
            state = field,
            modifier = Modifier.weight(1f).focusRequester(requester),
            label = {
                val matches = if (count == 1) "1 match" else "$count matches"
                Text(
                    if (field.text.isBlank()) "Find a procedure" else "Find · $matches",
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = {
                if (field.text.isNotEmpty()) {
                    TooltipIconButton(
                        R.drawable.ic_cancel_24, stringResource(R.string.clear_text), onClick = field::clearText,
                    )
                }
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
            onKeyboardAction = { manager.clearFocus() },
        )
        TextButton(onClick = { manager.clearFocus(); close() }) { Text("Done") }
    }
}

/** The chart list has a heading per type and one row per visible entry, including shared PDFs. */
internal fun List<ProcedureGroup>.headingIndex(
    target: ProcedureGroup, folded: List<String>, finding: Boolean, showWarning: Boolean, showStorage: Boolean,
): Int {
    var index = if (finding) 0 else 2 // Cycle and Find
    if (showWarning) index++
    if (showStorage) index++
    for (group in this) {
        if (group.type == target.type) return index
        index++
        if (finding || group.type !in folded) index += group.charts.size
    }
    error("Missing procedure type ${target.type}")
}

@Composable
internal fun ProcedureList(
    catalog: ProcedureCatalog, state: ProcedureState, groups: List<ProcedureGroup>, list: LazyListState,
    index: LazyListState, dates: DownloadDates, offline: Boolean, finding: Boolean, find: () -> Unit,
    folded: List<String>, toggle: (String) -> Unit, downloads: () -> Unit,
    downloadAll: () -> Unit, retry: () -> Unit, terms: List<String>, highlighted: Long?, open: (ProcedureChart) -> Unit,
) {
    val focus = LocalFocusManager.current
    val showWarning = catalog.cycle.validity(dates.now) != ProcedureValidity.CURRENT
    val showStorage = state.storageUnavailable || offline
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = screenLayout
        val indexWidth = layout.sectionIndexWidth(maxWidth)
        val indexed = indexWidth > 0.dp && groups.isNotEmpty()
        KeepProcedurePosition(list, indexed, finding)
        val summary = @Composable {
            ProcedureSummary(catalog, dates, !indexed && layout.fitsTwoColumns(maxWidth), state, offline, downloadAll)
        }
        Row(Modifier.fillMaxSize()) {
            if (indexed) {
                ProcedureIndex(groups, index, finding, find, summary, Modifier.width(indexWidth)) { group ->
                    focus.clearFocus()
                    if (!finding && group.type in folded) toggle(group.type)
                    val heading = groups.headingIndex(group, folded, finding, showWarning, showStorage)
                    list.requestScrollToItem(heading)
                }
                VerticalDivider()
            }
            LazyColumn(
                modifier = Modifier.weight(1f), state = list, contentPadding = screenContentPadding(top = 4.dp),
            ) {
                // Retain the two compact slots so restored chart indices survive a pane change.
                if (!finding) item("cycle") { if (!indexed) summary() }
                if (showWarning) {
                    item("warning") { CycleWarning(catalog.cycle, dates, downloads) }
                }
                if (showStorage) {
                    item("storage") { StorageNotice(state.storageUnavailable, retry) }
                }
                if (!finding) stickyHeader("find") { if (!indexed) FindProcedureButton(find) }
                if (groups.isEmpty()) {
                    item("empty") {
                        FlightIntelEmptyState("No matching procedures", Modifier.fillMaxWidth().padding(vertical = ScreenPadding))
                    }
                }
                for (group in groups) {
                    val expanded = finding || group.type !in folded
                    item("heading-${group.type}", contentType = "heading") {
                        ProcedureHeading(group, expanded, finding, terms) { toggle(group.type) }
                    }
                    if (expanded) {
                        // Keep charts lazy and round the ends of each visible group, including during Find.
                        itemsIndexed(
                            group.charts, key = { _, chart -> chart.id }, contentType = { _, _ -> "chart" },
                        ) { i, chart ->
                            ProcedureRow(
                                chart, state.downloads.status(chart.pdfName), index = i, count = group.charts.size,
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
    }
}

@Composable
private fun StorageNotice(storageUnavailable: Boolean, retry: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (storageUnavailable) "Chart storage is unavailable."
            else "Offline. You can open charts saved on this device.",
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (storageUnavailable) TextButton(onClick = retry) { Text("Retry") }
    }
}

/** Find has its own list. Reconcile the browsing position only when its controls move panes. */
@Composable
private fun KeepProcedurePosition(list: LazyListState, indexed: Boolean, finding: Boolean) {
    var previous by rememberSaveable { mutableStateOf(indexed) }
    if (finding || previous == indexed) return
    val first = remember(list) { list.firstVisibleItemIndex }
    LaunchedEffect(list, indexed) {
        if (indexed && first == 0) {
            // A partial scroll through the cycle card must not carry over into the first charts.
            list.scrollToItem(0)
        } else if (!indexed && first > 0) {
            // Allow the compact sticky header to measure at the new text size.
            withFrameNanos {}
            val find = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "find" }
            if (find != null && first > find.index) list.scrollToItem(first, -find.size)
        }
        previous = indexed
    }
}

@Composable
private fun ProcedureIndex(
    groups: List<ProcedureGroup>, index: LazyListState, finding: Boolean, find: () -> Unit,
    summary: @Composable () -> Unit, modifier: Modifier, jump: (ProcedureGroup) -> Unit,
) {
    LazyColumn(modifier, state = index, contentPadding = screenContentPadding(top = 4.dp)) {
        if (!finding) {
            item("cycle") { summary() }
            stickyHeader("find") { FindProcedureButton(find) }
        }
        item("heading") { SectionIndexHeading("Jump to type", if (finding) "Matches" else "Charts") }
        items(groups, key = { it.type }) { group ->
            SectionIndexRow(
                title = group.title, count = group.charts.size.toString(),
                countDescription = chartCount(group.charts.size), onClickLabel = "Show ${group.title}",
            ) { jump(group) }
        }
    }
}

@Composable
private fun FindProcedureButton(find: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(top = 8.dp, bottom = 4.dp)) {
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
    ExpandableHeader(
        expanded = expanded,
        onToggle = if (finding) null else toggle,
        contentPadding = PaddingValues(vertical = 8.dp),
        trailingContent = {
            Text(
                group.charts.size.toString(), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        Text(
            matchedText(group.title, terms.filter(group::matchesCategory)),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun ProcedureRow(
    chart: ProcedureChart, status: ProcedureFileState, index: Int, count: Int, enabled: Boolean,
    terms: List<String>, highlighted: Boolean, open: (ProcedureChart) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val background = if (highlighted) colors.secondaryContainer else colors.surfaceContainer
    val action = when (chart.action.firstOrNull()) {
        'A' -> "Added"
        'C' -> "Changed"
        'D' -> "Deleted"
        else -> null
    }
    SegmentedListItem(
        onClick = { open(chart) },
        enabled = enabled && !chart.deleted,
        modifier = Modifier.padding(top = if (index == 0) 0.dp else ListItemDefaults.SegmentedGap)
            .heightIn(min = 52.dp).semantics { role = Role.Button },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.segmentedColors(containerColor = background, disabledContainerColor = background),
        verticalAlignment = Alignment.CenterVertically,
        trailingContent = if (chart.deleted) null else { { StatusIcon(status) } },
        supportingContent = {
            if (chart.helicopter || action != null || chart.code.isNotBlank()) {
                FlowRow(
                    Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (chart.helicopter) {
                        val match = terms.any(chart::matchesHelicopter)
                        TextBadge(
                            "Helicopter",
                            containerColor = if (match) colors.tertiaryContainer else colors.primaryContainer,
                            contentColor = if (match) colors.onTertiaryContainer else colors.onPrimaryContainer,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (action != null) {
                        TextBadge(
                            action,
                            containerColor = if (chart.deleted) colors.errorContainer else colors.tertiaryContainer,
                            contentColor = if (chart.deleted) colors.onErrorContainer else colors.onTertiaryContainer,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (chart.code.isNotBlank()) {
                        Text(matchedText(chart.code, terms), style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant)
                    }
                }
            }
        },
    ) {
        Text(
            matchedText(chart.name, terms), style = MaterialTheme.typography.bodyMedium,
            color = if (chart.deleted) colors.onSurfaceVariant else colors.onSurface,
        )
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
