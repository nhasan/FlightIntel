/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.wx.metar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.FlightIntelChoiceChip
import com.nadmm.airports.ui.FlightIntelChoiceChipRow
import com.nadmm.airports.ui.FlightIntelPullToRefreshBox
import com.nadmm.airports.ui.FlightIntelSegmentedButtons
import com.nadmm.airports.ui.ScreenPadding
import com.nadmm.airports.ui.rememberInitialLoad
import com.nadmm.airports.ui.screenContentPadding
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.ui.screenLayout
import com.nadmm.airports.wx.FlightCategory
import com.nadmm.airports.wx.FlightCategoryBadge
import com.nadmm.airports.wx.Measurement
import com.nadmm.airports.wx.RawReport
import com.nadmm.airports.wx.ReportCard
import com.nadmm.airports.wx.RetryMessage
import com.nadmm.airports.wx.StationDetails
import com.nadmm.airports.wx.WeatherLoading
import com.nadmm.airports.wx.contentColor
import com.nadmm.airports.wx.rememberRawReportExpansion
import com.nadmm.airports.wx.utils.WindBarbIcon
import com.nadmm.airports.wx.utils.reportTime
import com.nadmm.airports.wx.utils.windSummary
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

@Composable
internal fun MetarModeHeader(history: Boolean, onSelect: (Boolean) -> Unit, header: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        header()
        FlightIntelSegmentedButtons(
            options = listOf(false, true), selected = history, onSelect = onSelect,
            modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 360.dp).fillMaxWidth(),
            icon = {},
        ) { Text(if (it) "History" else "Current") }
    }
}

@Composable
internal fun MetarHistoryScreen(
    id: String, state: HistoryState, details: StationDetails?, localTime: Boolean, refresh: () -> Unit,
    header: @Composable () -> Unit, copy: (String) -> Unit, share: (String) -> Unit,
) {
    var hours by rememberSaveable(id) { mutableIntStateOf(6) }
    var selection by rememberSaveable(id) { mutableStateOf<String?>(null) }
    val raw = rememberRawReportExpansion(id)
    val zone = if (localTime) ZoneId.systemDefault() else ZoneId.of("UTC")
    val history = state.history
    val window = remember(history, hours) { history?.let { HistoryWindow(it, hours) } }
    val observation = window?.selected(selection)
    LaunchedEffect(window) {
        if (window != null && observation?.historyKey != selection) selection = null
    }
    val initial = rememberInitialLoad(history == null && !state.failed, id)
    val list = key(history != null) { rememberLazyListState() }
    val scope = rememberCoroutineScope()

    FlightIntelPullToRefreshBox(list, state.refreshing, refresh, hasContent = !initial) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(screenInsets)) {
            val wide = screenLayout.fitsTwoColumns(maxWidth, minWidth = 720.dp)
            LazyColumn(
                Modifier.fillMaxSize(), state = list,
                contentPadding = screenContentPadding(top = ScreenPadding),
            ) {
                item("header") { header() }
                item("range") {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FlightIntelChoiceChipRow(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 360.dp)) {
                            for (range in listOf(6, 12, 24)) {
                                FlightIntelChoiceChip(
                                    "$range hours", range == hours, Modifier.weight(1f), horizontalPadding = 6.dp,
                                ) {
                                    hours = range
                                }
                            }
                        }
                        if (state.failed) {
                            val saved = if (history == null) "" else " Showing saved history."
                            RetryMessage("Couldn't update METAR history for $id.$saved", refresh)
                        }
                        if (window == null) {
                            if (!state.failed) WeatherLoading("Loading METAR history…", initial)
                        } else {
                            if (observation == null) {
                                Text("No reports for $id in this $hours-hour period.", style = MaterialTheme.typography.bodyMedium)
                            } else {
                                Text(window.coverage(zone), style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(
                                "Fetched ${reportTime.withZone(zone).format(Instant.ofEpochMilli(window.end))}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (window == null || observation == null) return@LazyColumn
                item("trends") {
                    val chart: @Composable () -> Unit = {
                        MetarHistoryCharts(window.observations, window.start, window.end, observation, details, zone) {
                            selection = it.historyKey
                        }
                    }
                    if (wide) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ScreenPadding)) {
                            Column(Modifier.weight(1f)) { chart() }
                            Column(Modifier.weight(1f)) {
                                HistoricalReport(observation, details, zone, raw.expanded, raw::toggle, copy, share)
                            }
                        }
                    } else chart()
                }
                if (!wide) {
                    item("report") {
                        Column(Modifier.padding(top = ScreenPadding)) {
                            HistoricalReport(observation, details, zone, raw.expanded, raw::toggle, copy, share)
                        }
                    }
                }
                item("observations") {
                    Text(
                        "Observations", Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                items(window.observations.asReversed(), key = { it.historyKey }) { row ->
                    HistoryRow(row, details, zone, row == observation) {
                        selection = row.historyKey
                        // Bring the selected report into view, beside the plot on a wide screen.
                        scope.launch { list.animateScrollToItem(if (wide) 2 else 3) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoricalReport(
    metar: Metar, details: StationDetails?, zone: ZoneId, expanded: Boolean, toggle: () -> Unit,
    copy: (String) -> Unit, share: (String) -> Unit,
) {
    val measurements = remember(metar, details) { metar.historyMeasurements(details) }
    val category = FlightCategory.of(metar.flightCategory)
    val tint = category.contentColor()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ReportCard {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${metar.stationId} · ${metar.historyType}", Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                FlightCategoryBadge(category)
            }
            Text(reportTime.withZone(zone).format(Instant.ofEpochMilli(metar.observationTime)), style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider()
            for (field in measurements) Measurement(field, tint)
        }
        metar.rawText?.let { RawReport(metar.metarType ?: "METAR", it, expanded, toggle, copy, share) }
    }
}

@Composable
private fun HistoryRow(metar: Metar, details: StationDetails?, zone: ZoneId, active: Boolean, open: () -> Unit) {
    val time = reportTime.withZone(zone).format(Instant.ofEpochMilli(metar.observationTime))
    val scheme = MaterialTheme.colorScheme
    val category = FlightCategory.of(metar.flightCategory)
    val wind = remember(metar, details) { metar.windReading(details) }
    ListItem(
        onClick = open,
        modifier = Modifier.semantics {
            selected = active
            role = Role.Button
            onClick(label = "Inspect ${metar.historyType}", action = null)
        },
        colors = ListItemDefaults.colors(containerColor = if (active) scheme.primaryContainer else scheme.surfaceContainer),
        supportingContent = {
            val ceiling = metar.historyCeiling
            val visibility = metar.historyVisibility
            Text(
                listOfNotNull(ceiling, visibility, metar.windSummary()).joinToString(" · "),
                Modifier.clearAndSetSemantics {
                    contentDescription = "Ceiling $ceiling, visibility $visibility, wind ${wind?.value ?: "not reported"}"
                },
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FlightCategoryBadge(category)
                wind?.barb?.let { WindBarbIcon(it, category.contentColor(), Modifier.size(22.dp)) }
            }
        },
    ) {
        Text(if (metar.historyType == "METAR") time else "$time · ${metar.historyType}")
    }
    HorizontalDivider()
}
