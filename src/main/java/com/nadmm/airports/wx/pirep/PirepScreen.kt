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

package com.nadmm.airports.wx.pirep

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.wx.Measurement
import com.nadmm.airports.wx.RawReportContent
import com.nadmm.airports.wx.RetryMessage
import com.nadmm.airports.wx.utils.ReportField
import com.nadmm.airports.wx.utils.observationAge
import com.nadmm.airports.wx.utils.reportTime
import com.nadmm.airports.wx.weatherCardColors
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun PirepScreen(
    id: String, state: PirepState, localTime: Boolean, refresh: () -> Unit,
    copy: (String, String) -> Unit, share: (String, String) -> Unit,
) {
    val now = liveTimeMillis()
    val zone = if (localTime) ZoneId.systemDefault() else ZoneId.of("UTC")
    val wide = booleanResource(R.bool.facility_wide_layout)
    val padding = dimensionResource(R.dimen.item_padding)
    val reports = state.reports
    val failure = state.status.failure.takeUnless { state.refreshing }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    PullToRefreshBox(
        isRefreshing = state.refreshing && reports != null, onRefresh = refresh, modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = key(reports != null) { rememberLazyListState() },
            contentPadding = PaddingValues(padding), verticalArrangement = Arrangement.spacedBy(padding),
        ) {
            if (reports == null) {
                item {
                    if (failure != null) RetryMessage("$failure No pilot reports loaded for $id.", refresh)
                    else Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator()
                    }
                }
                return@LazyColumn
            }
            val fetched = reportTime.format(Instant.ofEpochMilli(reports.fetchTime).atZone(zone))
            if (failure != null) item("warning") {
                RetryMessage("$failure Showing saved results from $fetched.", refresh)
            }
            item("summary") {
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (state.items.isEmpty()) {
                        Text("No reports within $PIREP_RADIUS_SM SM of $id.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(
                            state.count, Modifier.alignByBaseline().padding(end = 8.dp),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "Within $PIREP_RADIUS_SM SM of $id", Modifier.alignByBaseline(),
                            style = MaterialTheme.typography.bodyMedium, color = muted,
                        )
                    }
                }
            }
            items(state.items, key = { it.key }) { report ->
                PirepCard(report, now, zone, wide, copy, share)
            }
            if (failure == null) item("fetched") {
                Text(
                    "Fetched $fetched", Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = muted,
                )
            }
        }
    }
}

@Composable
private fun PirepCard(
    report: PirepDetails, now: Long, zone: ZoneId, wide: Boolean,
    copy: (String, String) -> Unit, share: (String, String) -> Unit,
) {
    var expanded by rememberSaveable(report.key) { mutableStateOf(false) }
    val divider = MaterialTheme.colorScheme.outlineVariant
    Card(Modifier.fillMaxWidth(), colors = weatherCardColors()) {
        val time = report.observed?.let { reportTime.format(Instant.ofEpochMilli(it).atZone(zone)) } ?: "Time unavailable"
        val age = report.observed?.let { observationAge(it, now) }
        val split = wide && report.hasConditions && report.hasIdentification
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PirepHeading(report, if (split) listOfNotNull(time, age).joinToString(" · ") else age)
            if (split) {
                val grouped = report.layers.isNotEmpty()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AircraftInfo(report, time = null)
                        if (grouped && report.measurements.isNotEmpty()) {
                            HorizontalDivider(color = divider)
                            Readings(report)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (grouped) Layers(report) else {
                            Readings(report)
                            Remarks(report)
                        }
                    }
                }
                if (grouped) Remarks(report)
            } else {
                AircraftInfo(report, time)
                if (report.hasConditions) {
                    HorizontalDivider(color = divider)
                    Layers(report)
                    Readings(report)
                    Remarks(report)
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = divider)
        RawReportContent(
            report.rawType, report.raw, expanded, toggle = { expanded = !expanded },
            copy = { copy(report.rawType, it) }, share = { share(report.rawType, it) },
        )
    }
}

@Composable
private fun PirepHeading(report: PirepDetails, timing: String?) {
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    val text = MaterialTheme.typography.bodyMedium
    FlowRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FlowRow(
            Modifier.align(Alignment.CenterVertically).padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = if (report.urgent) colors.errorContainer else colors.surfaceContainerHighest,
                contentColor = if (report.urgent) colors.onErrorContainer else colors.onSurface,
            ) {
                Text(
                    report.type, Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            report.location?.let { Text(it, Modifier.align(Alignment.CenterVertically), style = text, color = muted) }
        }
        timing?.let { Text(it, Modifier.align(Alignment.CenterVertically), color = muted, style = text) }
    }
    if (report.hazards.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (hazard in report.hazards) {
                Surface(shape = CircleShape, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
                    Text(
                        hazard.label, Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun AircraftInfo(report: PirepDetails, time: String?) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val text = MaterialTheme.typography.bodyMedium
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (report.title.isNotEmpty()) Text(report.title, style = MaterialTheme.typography.titleMedium)
        report.aircraftName?.let { Text(it, style = text) }
        if (time != null || report.facility != null) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                time?.let { Text(it, Modifier.padding(end = 8.dp), style = text, color = muted) }
                report.facility?.let { Text("Facility $it", style = text, color = muted) }
            }
        }
    }
}

@Composable
private fun Layers(report: PirepDetails) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val text = MaterialTheme.typography.bodyMedium
    for (layer in report.layers) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.End) {
            val value = layer.description.ifBlank { layer.height.orEmpty() }
            Row(Modifier.fillMaxWidth()) {
                layer.label?.let { Text(it, Modifier.padding(end = 8.dp), color = muted, style = text) }
                Text(value, Modifier.weight(1f), style = text, textAlign = TextAlign.End)
            }
            // Keep the full width for the range even when the label and condition use two lines.
            if (layer.height != null && layer.description.isNotBlank()) {
                Text(layer.height, color = muted, style = text, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun Readings(report: PirepDetails) {
    for (field in report.measurements) Measurement(field, MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Remarks(report: PirepDetails) {
    report.remarks?.let { Measurement(ReportField("Remarks", it), MaterialTheme.colorScheme.onSurfaceVariant) }
}
