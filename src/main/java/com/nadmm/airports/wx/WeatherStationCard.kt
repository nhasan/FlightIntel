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

import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.FavoriteButton
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.utils.WindBarbIcon
import com.nadmm.airports.wx.utils.WxUtils
import com.nadmm.airports.wx.utils.conditionSummary
import com.nadmm.airports.wx.utils.isStaleObservation
import com.nadmm.airports.wx.utils.measurementsSummary
import com.nadmm.airports.wx.utils.observationAge

@Composable
internal fun WeatherStationCard(
    row: WeatherRow,
    wide: Boolean,
    now: Long,
    favorite: Boolean?,
    open: () -> Unit,
    dial: (String) -> Unit,
    originId: String? = null,
    airport: WeatherAirport? = null,
    highlighted: Boolean = false,
    setFavorite: (Boolean) -> Unit,
) {
    val station = row.station
    val relative = remember(station, airport) { airport?.let { station.airportPosition(it) } }
    val position = if (airport == null) station.positionFrom(originId) else relative?.course
    WeatherStationCard(station.id, favorite, open, setFavorite, highlighted, heading = {
        if (wide) {
            Column(Modifier.weight(2f).padding(top = 8.dp)) {
                StationHeading(station.id, station.name, station.subtitle)
                position?.let { StationText(it) }
                station.elevation?.let { StationText(it) }
                if (relative?.airportTitle != null) OffSiteStation(relative)
            }
            StationWeather(row, now, dial, Modifier.weight(3f).padding(start = 12.dp, top = 8.dp))
        } else {
            StationHeading(
                station.id, station.name, station.subtitle,
                Modifier.weight(1f).align(Alignment.Bottom).padding(top = 8.dp),
            )
        }
    }) {
        if (!wide) {
            Row(Modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                position?.let { StationText(it, Modifier.weight(1f)) }
                station.elevation?.let { StationText(it) }
            }
            if (relative?.airportTitle != null) OffSiteStation(relative)
            StationWeather(row, now, dial, Modifier.padding(top = 4.dp, end = 8.dp))
        }
    }
}

@Composable
internal fun OffSiteStation(position: StationPosition) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        WeatherBadge("Off-site")
        position.elevationDifference?.let { StationText(it) }
    }
}

/** Offline search uses the same station card and actions without requesting an observation. */
@Composable
internal fun WeatherStationCard(
    id: String, favorite: Boolean?, open: () -> Unit, setFavorite: (Boolean) -> Unit,
    highlighted: Boolean = false,
    heading: @Composable RowScope.() -> Unit, content: @Composable () -> Unit = {},
) {
    Card(
        onClick = open, modifier = Modifier.fillMaxWidth(), colors = weatherCardColors(),
        border = if (highlighted) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                heading()
                StationFavoriteButton(id, favorite, setFavorite)
            }
            content()
        }
    }
}

/** Airport Details can show two favorite controls with the same identifier. */
@Composable
internal fun StationFavoriteButton(id: String, favorite: Boolean?, setFavorite: (Boolean) -> Unit) {
    if (favorite != null) FavoriteButton("$id weather station", favorite, setFavorite)
}

@Composable
internal fun weatherCardColors() = facilityCardColors()

@Composable
internal fun StationHeading(id: String, name: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                id, Modifier.alignByBaseline(),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            )
            Text(name, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium)
        }
        if (subtitle.isNotBlank()) StationText(subtitle)
    }
}

@Composable
private fun StationWeather(row: WeatherRow, now: Long, dial: (String) -> Unit, modifier: Modifier) {
    val station = row.station
    val weather = row.report
    val metar = weather?.metar
    Column(modifier.fillMaxWidth()) {
        when {
            weather == null -> Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                StationText("Loading weather…")
            }
            metar == null -> StationText(
                if (weather.status == ReportStatus.NOT_FETCHED) "Weather not fetched" else "No METAR available"
            )
            else -> Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = row.category.contentColor()
                WeatherSymbols(metar, station.declination, tint)
                Column(Modifier.weight(1f)) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            row.category.label, Modifier.padding(end = 8.dp), color = tint,
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        )
                        ObservationAge(row, now)
                    }
                    val conditions = remember(metar) { metar.conditionSummary() }
                    val measurements = remember(metar) { metar.measurementsSummary() }
                    if (conditions.isNotEmpty()) StationText(conditions)
                    if (measurements.isNotEmpty()) StationText(measurements)
                }
            }
        }
        StationContact(station, dial, Modifier.padding(top = 4.dp))
    }
}

@Composable
internal fun staleColor() = if (isSystemInDarkTheme()) Color(0xFFFFCA76) else Color(0xFF865000)

@Composable
private fun ObservationAge(row: WeatherRow, now: Long) {
    val time = row.observedAt ?: return
    val stale = isStaleObservation(time, now)
    val saved = row.report?.saved == true
    val prefix = when {
        stale && saved -> "Saved · Stale · "
        stale -> "Stale · "
        saved -> "Saved · "
        else -> ""
    }
    Text(
        prefix + observationAge(time, now), style = MaterialTheme.typography.bodyMedium,
        color = if (stale) staleColor() else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Both halves always use this station's tint, even when adjacent stations report the same wind. */
@Composable
private fun WeatherSymbols(metar: Metar, variation: Float, tint: Color) {
    val symbol = remember(metar, variation) { WxUtils.stationSymbol(metar, variation) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        metar.skyConditions.lastOrNull()?.let { layer ->
            Icon(painterResource(symbol.sky), layer.description, Modifier.size(24.dp), tint)
        }
        symbol.barb?.let { WindBarbIcon(it, tint) }
    }
}

@Composable
internal fun StationContact(
    station: WeatherStation, dial: (String) -> Unit, modifier: Modifier = Modifier, grouped: Boolean = false,
) {
    if (station.phone.isBlank() && station.frequency.isBlank()) return
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = if (grouped) Arrangement.spacedBy(16.dp, Alignment.End) else Arrangement.End,
    ) {
        if (station.frequency.isNotBlank()) {
            val frequency = if (grouped) Modifier else Modifier.weight(1f).padding(end = 8.dp)
            Row(frequency, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_outline_antenna_16), "Frequency", Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                StationText(station.frequency, Modifier.padding(start = 4.dp))
            }
        }
        StationPhone(station, dial)
    }
}

@Composable
private fun StationPhone(station: WeatherStation, dial: (String) -> Unit) {
    if (station.phone.isBlank()) return
    val context = LocalContext.current
    val canDial = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) }
    if (!canDial) {
        PhoneNumber(station.phone)
        return
    }
    // Keep the phone aligned with its frequency. Compose expands the touch target independently.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Surface(
            onClick = { dial(station.phone) },
            modifier = Modifier.semantics {
                role = Role.Button
                onClick(label = "Dial ${station.id}", action = null)
            },
            color = Color.Transparent,
        ) { PhoneNumber(station.phone) }
    }
}

@Composable
private fun PhoneNumber(phone: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_outline_phone_16), "Phone", Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
        StationText(phone, Modifier.padding(start = 4.dp))
    }
}

@Composable
internal fun StationText(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
    )
}
