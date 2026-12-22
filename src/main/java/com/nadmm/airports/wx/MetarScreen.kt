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

package com.nadmm.airports.wx

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.FragmentColumn
import com.nadmm.airports.ui.liveTimeMillis
import java.time.ZoneId

@Composable
internal fun MetarScreen(
    id: String, state: StationDetailState, localTime: Boolean, refresh: () -> Unit,
    copy: (String) -> Unit, share: (String) -> Unit,
) {
    val report = state.report
    val metar = report?.metar
    var expanded by rememberSaveable(id) { mutableStateOf(false) }
    PullToRefreshBox(
        isRefreshing = state.refreshing && metar != null,
        onRefresh = refresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        FragmentColumn {
            if (metar == null) {
                if (state.refreshing) {
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                } else {
                    val message = if (report?.status == ReportStatus.FAILED) "Couldn’t fetch the METAR for $id."
                    else "No METAR available for $id."
                    RetryMessage(message, refresh)
                }
                return@FragmentColumn
            }
            if (state.stationUnavailable) RetryMessage("Station information unavailable.", refresh)
            if (report.saved && !state.refreshing) {
                val reason = if (report.status == ReportStatus.FAILED) "Refresh failed." else "No current report available."
                RetryMessage("$reason Showing a saved METAR.", refresh)
            }
            val zone = if (localTime) ZoneId.systemDefault() else ZoneId.of("UTC")
            val details = remember(metar, state.details, zone) { MetarDetails(metar, state.details, zone) }
            val tint = flightCategoryTint(metar.flightCategory)
            val overview: @Composable () -> Unit = {
                ObservationCard(metar, details, tint)
                metar.rawText?.let { RawMetar(it, expanded, { expanded = !expanded }, copy, share) }
            }
            val sections = details.sections
            if (booleanResource(R.bool.facility_wide_layout) && sections.isNotEmpty()) {
                // Keep the current observation and its original text together as the page scrolls.
                // Allow for the taller overview, and keep each section in place when Raw METAR opens.
                val split = (sections.size - 3).coerceAtLeast(0) / 2
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        overview()
                        for (section in sections.take(split)) DetailCard(section, tint)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (section in sections.drop(split)) DetailCard(section, tint)
                    }
                }
            } else {
                overview()
                for (section in sections) DetailCard(section, tint)
            }
            if (details.fetched != null) {
                Text(
                    "Fetched ${details.fetched}", Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RetryMessage(message: String, refresh: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = refresh) { Text("Retry") }
    }
}

@Composable
private fun ReportCard(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = weatherCardColors()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
private fun ObservationCard(metar: Metar, details: MetarDetails, tint: Color) {
    val now = liveTimeMillis()
    val stale = isStaleObservation(metar.observationTime, now)
    val age = observationAge(metar.observationTime, now)
    ReportCard {
        FlowRow(
            Modifier.fillMaxWidth().semantics { heading() },
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Observed ${details.observed}", Modifier.alignByBaseline().padding(end = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (stale) "Stale · $age" else age, Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodyMedium,
                color = if (stale) staleColor() else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (details.overview.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        for (field in details.overview) Measurement(field, tint)
    }
}

@Composable
private fun DetailCard(section: MetarSection, tint: Color) {
    ReportCard {
        Text(section.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        for (field in section.fields) Measurement(field, tint)
    }
}

@Composable
private fun Measurement(field: MetarField, tint: Color) {
    // Wrap the whole reading below its label if large text or a long weather description needs the room.
    FlowRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (field.label != null) {
            Text(
                field.label, Modifier.align(Alignment.CenterVertically).padding(end = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (field.icon != 0) {
                Icon(painterResource(field.icon), null, Modifier.size(22.dp).rotate(field.rotation), tint = tint)
            }
            Text(field.value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun RawMetar(text: String, expanded: Boolean, toggle: () -> Unit, copy: (String) -> Unit, share: (String) -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Card(Modifier.fillMaxWidth(), colors = weatherCardColors()) {
        Row(
            Modifier.fillMaxWidth().clickable(
                role = Role.Button, onClickLabel = if (expanded) "Collapse raw METAR" else "Expand raw METAR",
                onClick = toggle,
            ).padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Raw METAR", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { copy(text) }) {
                Icon(painterResource(R.drawable.ic_outline_content_copy_24), "Copy raw METAR", tint = tint)
            }
            IconButton(onClick = { share(text) }) {
                Icon(painterResource(R.drawable.ic_outline_share_24), "Share raw METAR", tint = tint)
            }
            Icon(
                painterResource(R.drawable.ic_outline_expand_more_24), null,
                Modifier.rotate(if (expanded) 180f else 0f), tint = tint,
            )
        }
        if (expanded) SelectionContainer {
            Text(
                text, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace,
            )
        }
    }
}
