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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.taf.TafStation
import com.nadmm.airports.wx.utils.isStaleObservation

/** The reporting station, including its own observed category and contacts. */
@Composable
internal fun WxStationHeader(
    id: String, state: StationDetailState, favorite: Boolean?, setFavorite: (Boolean) -> Unit, dial: (String) -> Unit,
    issuer: TafStation? = null, airportPosition: String? = null,
) {
    val station = state.details?.station
    val wide = booleanResource(R.bool.facility_wide_layout)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (station == null) {
                    val title = listOfNotNull(id, issuer?.name).joinToString("  ")
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                } else {
                    val subtitle = listOfNotNull(station.sensor, station.location, station.elevation)
                        .filter(String::isNotBlank).joinToString("\u00a0· ")
                    StationHeading(station.id, station.name, subtitle)
                }
                (issuer?.position ?: airportPosition)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (wide) {
                StationReportRow(station, state.report, dial, Modifier.weight(1f).padding(horizontal = 12.dp))
            }
            StationFavoriteButton(id, favorite, setFavorite)
        }
        if (!wide) {
            StationReportRow(station, state.report, dial, Modifier.fillMaxWidth().padding(top = 4.dp))
        }
    }
}

@Composable
private fun StationReportRow(
    station: WeatherStation?, report: StationReport?, dial: (String) -> Unit, modifier: Modifier,
) {
    val metar = report?.metar
    if (metar == null && station?.frequency.isNullOrBlank() && station?.phone.isNullOrBlank()) return
    Row(
        modifier, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (metar != null) {
            val stale = isStaleObservation(metar.observationTime, liveTimeMillis())
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FlightCategoryBadge(FlightCategory.of(metar.flightCategory))
                if (stale || report.saved) {
                    Text(
                        if (stale) "Stale" else "Saved", style = MaterialTheme.typography.labelMedium,
                        color = if (stale) staleColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (station != null) StationContact(station, dial, grouped = true)
    }
}

@Composable
internal fun FlightCategoryBadge(category: FlightCategory) {
    val tint = flightCategoryTint(category.name)
    Surface(shape = CircleShape, color = tint.copy(alpha = 0.13f), contentColor = tint) {
        Text(
            category.label, Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
        )
    }
}
