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

import android.database.Cursor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.States
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils

@Composable
internal fun AirportName(airport: AirportListDataModel, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.titleMedium
    val title = style.copy(fontSize = style.fontSize * 1.125f)
    Row(
        modifier.semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AirportIdentifier(airport, Modifier.alignByBaseline(), style = title)
        Text(airport.name, Modifier.alignByBaseline(), style = title)
    }
}

@Composable
internal fun AirportSummaryHeading(airport: AirportListDataModel) {
    AirportName(airport, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun AirportSummaryCard(airport: AirportListDataModel, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        AirportSummaryHeading(airport)
        content()
    }
}

/** Read just the summary without loading the parent screen's runways or weather stations. */
internal fun Cursor.airportSummary(): AirportOverview {
    fun text(column: String) = getString(getColumnIndexOrThrow(column)).orEmpty().trim()
    val airport = AirportRowReader(this).read().copy(
        state = text(States.STATE_NAME).ifBlank { text(Airports.ASSOC_COUNTY) },
    )
    return AirportOverview(
        airport, text(Airports.PATTERN_ALTITUDE_AGL).toIntOrNull(),
        airportCycleEnd(text(Airports.EFFECTIVE_DATE)), emptyList(), emptyList(),
    )
}

/** The remaining view-based airport pages share the same summary as the Compose detail screens. */
internal fun FragmentBase.showAirportTitle(
    row: Cursor, host: ComposeView = requireView().findViewById(R.id.airport_title_layout),
) {
    fun text(column: String) = row.getString(row.getColumnIndexOrThrow(column)).orEmpty().trim()
    val overview = row.airportSummary()
    val lines = overview.summaryLines(
        text(Airports.DISTANCE_FROM_CITY_NM).toFloatOrNull(), text(Airports.DIRECTION_FROM_CITY),
    )
    composeView(host) {
        AirportSummaryCard(overview.airport) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                for (line in lines) Text(line, style = MaterialTheme.typography.bodyMedium)
                if (overview.cycleEnd != null && liveTimeMillis() >= overview.cycleEnd) {
                    Text(
                        "Airport data expired", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
    activityBase.showFaddsEffectiveDate(row)
}

internal fun AirportOverview.summaryLines(distance: Float?, direction: String) = buildList {
    if (location.isNotBlank()) add(location)
    val status = DataUtils.decodeStatus(airport.status)
    val offset = distance?.let { FormatUtils.formatNauticalMiles(it) }
    add(when {
        offset == null -> status
        direction.isBlank() -> "$status · $offset from city center"
        else -> "$status · $offset $direction of city center"
    })
    altitudeSummary?.let(::add)
}

internal val AirportOverview.altitudeSummary: String?
    get() {
        if (elevation == null || pattern == null) return null
        val estimate = if (estimated) " (est.)" else ""
        return "Elevation $elevation · TPA $pattern$estimate"
    }
