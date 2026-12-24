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

package com.nadmm.airports.afd

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.wx.ObservationAge
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.StationHeading
import com.nadmm.airports.wx.StationPhone
import com.nadmm.airports.wx.StationText
import com.nadmm.airports.wx.WeatherRow
import com.nadmm.airports.wx.WeatherSymbols
import com.nadmm.airports.wx.flightCategoryTint
import com.nadmm.airports.wx.staleColor
import com.nadmm.airports.wx.utils.conditionSummary

@Composable
internal fun AirportFeedWarning(message: String, refreshing: Boolean, retry: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            message, Modifier.weight(1f).padding(vertical = 6.dp),
            style = MaterialTheme.typography.bodyMedium, color = staleColor(),
        )
        if (retry != null) TextButton(onClick = retry, enabled = !refreshing) { Text("Retry") }
    }
}

@Composable
internal fun KeyNotamCard(notams: KeyNotams, refreshing: Boolean, actions: AirportOverviewActions) {
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        if (notams.failed) {
            AirportFeedWarning(
                notams.savedAt?.let { "Couldn’t refresh. Saved NOTAMs from $it" } ?: "Couldn’t check NOTAMs",
                refreshing,
            ) { actions.retry(AirportFeed.NOTAMS) }
        }
        notams.rows.forEachIndexed { index, notice ->
            if (index > 0 || notams.failed) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = actions.notams)
                    .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(notice.text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        notice.timing, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Chevron()
            }
        }
    }
}

@Composable
internal fun AirportWeatherCard(
    weather: AirportWeather, airportStation: String, observations: AirportObservations, now: Long,
    refreshing: Boolean, actions: AirportOverviewActions,
) {
    val rows = remember(weather, observations) {
        weather.preview.map { WeatherRow(it, observations.reports[it.id]) }
    }
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        if (rows.isEmpty()) {
            StationText("No weather stations nearby", Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            return@Card
        }
        val limited = observations.cacheOnly && rows.any { it.report?.status == ReportStatus.NOT_FETCHED }
        val failed = rows.any {
            it.report?.status == ReportStatus.FAILED ||
                it.report?.status == ReportStatus.UNAVAILABLE && it.report.saved
        }
        if (limited) {
            AirportFeedWarning("Mobile data is limited. Showing saved weather only.", refreshing)
        } else if (failed) {
            AirportFeedWarning("Couldn’t refresh all stations", refreshing) { actions.retry(AirportFeed.WEATHER) }
        }
        rows.forEachIndexed { index, row ->
            key(row.station.id) {
                if (index > 0 || limited || failed) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                AirportStationRow(row, airportStation, now, actions)
            }
        }
    }
}

@Composable
private fun AirportStationRow(
    row: WeatherRow, airportStation: String, now: Long, actions: AirportOverviewActions,
) {
    val station = row.station
    val report = row.report
    val metar = report?.metar
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Weather for ${station.id}") {
            actions.station(station.id)
        }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StationHeading(station, Modifier.weight(1f), subtitle = "")
            if (metar != null) {
                val tint = flightCategoryTint(metar.flightCategory)
                WeatherSymbols(metar, station.declination, tint, inline = true)
                Text(row.category.label, color = tint,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
        val subtitle = remember(station, airportStation) { station.airportSubtitle(airportStation) }
        if (subtitle.isNotBlank() || station.phone.isNotBlank()) {
            FlowRow(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (subtitle.isNotBlank()) StationText(subtitle, Modifier.weight(1f).padding(end = 8.dp))
                StationPhone(station, actions.dial)
            }
        }
        when {
            report == null -> StationText("Loading weather…")
            metar == null -> StationText(
                if (report.status == ReportStatus.NOT_FETCHED) "Weather not fetched" else "No METAR available"
            )
            else -> FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val conditions = remember(metar) { metar.conditionSummary(includeWind = true) }
                if (conditions.isNotBlank()) StationText(conditions, Modifier.padding(end = 8.dp))
                ObservationAge(row, now)
            }
        }
    }
}
