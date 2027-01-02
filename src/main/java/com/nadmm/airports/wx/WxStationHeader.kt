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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.TextBadge
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.screenLayout
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.taf.TafStation
import com.nadmm.airports.wx.utils.isStaleObservation

/** The reporting station, including its own observed category and contacts. */
@Composable
internal fun WxStationHeader(
    id: String, state: StationDetailState, favorite: Boolean?, setFavorite: (Boolean) -> Unit, dial: (String) -> Unit,
    issuer: TafStation? = null, airportPosition: StationPosition? = null, showCurrent: Boolean = true,
) {
    val station = state.details?.station
    val report = state.report.takeIf { showCurrent }
    val wide = screenLayout.isWide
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
                if (issuer != null) {
                    issuer.position?.let { StationText(it) }
                } else if (airportPosition != null) {
                    airportPosition.airportTitle?.let { StationText("From $it") }
                    StationText(airportPosition.course)
                    if (airportPosition.airportTitle != null) OffSiteStation(airportPosition)
                }
            }
            if (wide) {
                StationReportRow(station, report, dial, Modifier.weight(1f).padding(horizontal = 12.dp))
            }
            StationFavoriteButton(id, favorite, setFavorite)
        }
        if (!wide) {
            StationReportRow(station, report, dial, Modifier.fillMaxWidth().padding(top = 4.dp))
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
    val tint = category.contentColor()
    WeatherBadge(category.label, tint.copy(alpha = 0.13f), tint, bold = true)
}

@Composable
internal fun WeatherBadge(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    bold: Boolean = false,
) {
    val style = MaterialTheme.typography.labelLarge
    TextBadge(
        text, containerColor, contentColor,
        style = if (bold) style.copy(fontWeight = FontWeight.Bold) else style,
        horizontalInset = 6.dp, verticalInset = 3.dp,
    )
}
