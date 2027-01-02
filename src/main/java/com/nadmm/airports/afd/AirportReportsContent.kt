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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.screenLayout
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.StationText
import com.nadmm.airports.wx.WeatherAirport
import com.nadmm.airports.wx.WeatherRow
import com.nadmm.airports.wx.WeatherStationCard
import com.nadmm.airports.wx.staleColor

@Composable
internal fun AirportFeedWarning(message: String, refreshing: Boolean, retry: (() -> Unit)? = null) {
    InlineFeedback(
        message, Modifier.padding(start = 16.dp, end = 6.dp), color = staleColor(),
        enabled = !refreshing, onAction = retry,
    )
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
            ListItem(
                onClick = { actions.keyNotam(notice.key) },
                modifier = Modifier.heightIn(min = 48.dp).semantics {
                    role = Role.Button
                    val label = if (notice.key == null) "Open airport NOTAMs" else "Show in NOTAM list"
                    onClick(label = label, action = null)
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                contentPadding = AirportRowPadding,
                verticalAlignment = Alignment.CenterVertically,
                trailingContent = { Chevron() },
                supportingContent = {
                    Text(
                        notice.timing, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            ) {
                val typography = MaterialTheme.typography
                Text(
                    notice.text, style = if (notice.isUppercase) typography.bodyMedium else typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
internal fun AirportWeatherCards(
    weather: AirportWeather, airport: WeatherAirport?, observations: AirportObservations, now: Long,
    refreshing: Boolean, actions: AirportOverviewActions,
) {
    val rows = remember(weather, observations) {
        weather.preview.map { WeatherRow(it, observations.reports[it.id]) }
    }
    if (rows.isEmpty()) {
        Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
            val message = if (weather.stations == null) "Can’t check nearby weather without airport coordinates."
                else "No weather stations nearby"
            StationText(message, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
        }
        return
    }
    val favorites by actions.stationActions.favoriteIds.collectAsStateWithLifecycle()
    val limited = observations.cacheOnly && rows.any { it.report?.status == ReportStatus.NOT_FETCHED }
    val failure = rows.firstNotNullOfOrNull { it.report?.status?.failure }
    val missing = rows.any { it.report?.status == ReportStatus.UNAVAILABLE && it.report.saved }
    if (limited) {
        AirportFeedWarning("Mobile data is limited. Showing saved weather only.", refreshing)
    } else if (failure != null || missing) {
        AirportFeedWarning(failure ?: "No newer reports for some stations", refreshing) { actions.retry(AirportFeed.WEATHER) }
    }
    // A paired column needs as much room as a 600 dp Weather list with two 12 dp margins.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = screenLayout.fitsTwoColumns(maxWidth, minWidth = 576.dp)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in rows) key(row.station.id) {
                val id = row.station.id
                WeatherStationCard(
                    row, wide, now, favorite = favorites?.contains(id),
                    open = { actions.station(id) }, dial = actions.dial, airport = airport,
                ) { actions.stationActions.setFavorite(id, it) }
            }
        }
    }
}
