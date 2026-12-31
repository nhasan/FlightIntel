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

package com.nadmm.airports.wx.metar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.ScreenColumn
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.wx.FlightCategory
import com.nadmm.airports.wx.Measurement
import com.nadmm.airports.wx.RawReport
import com.nadmm.airports.wx.ReportCard
import com.nadmm.airports.wx.RetryMessage
import com.nadmm.airports.wx.StationDetailState
import com.nadmm.airports.wx.contentColor
import com.nadmm.airports.wx.staleColor
import com.nadmm.airports.wx.utils.isStaleObservation
import com.nadmm.airports.wx.utils.observationAge
import java.time.ZoneId

@Composable
internal fun MetarScreen(
    id: String, state: StationDetailState, localTime: Boolean, refresh: () -> Unit,
    header: @Composable () -> Unit, copy: (String) -> Unit, share: (String) -> Unit,
) {
    val report = state.report
    val metar = report?.metar
    var expanded by rememberSaveable(id) { mutableStateOf(false) }
    PullToRefreshBox(
        isRefreshing = state.refreshing && metar != null,
        onRefresh = refresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        // A short loading placeholder must not clamp the restored scroll position to zero.
        ScreenColumn(scrollState = key(metar != null) { rememberScrollState() }) {
            header()
            if (metar == null) {
                if (state.refreshing || report == null) {
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                } else {
                    val message = report.status.failure ?: "No METAR available for $id."
                    RetryMessage(message, refresh)
                }
                return@ScreenColumn
            }
            if (state.stationUnavailable) RetryMessage("Station information unavailable.", refresh)
            if (report.saved && !state.refreshing) {
                val reason = report.status.failure ?: "No current report available."
                RetryMessage("$reason Showing a saved METAR.", refresh)
            }
            val zone = if (localTime) ZoneId.systemDefault() else ZoneId.of("UTC")
            val details = remember(metar, state.details, zone) { MetarDetails(metar, state.details, zone) }
            val tint = FlightCategory.of(metar.flightCategory).contentColor()
            val overview: @Composable () -> Unit = {
                ObservationCard(metar, details, tint)
                metar.rawText?.let { RawReport("METAR", it, expanded, { expanded = !expanded }, copy, share) }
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
