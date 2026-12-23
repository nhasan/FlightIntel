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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.FavoriteButton
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.OsmMaps
import com.nadmm.airports.wx.metar.Metar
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
    favorite: Boolean,
    open: () -> Unit,
    dial: (String) -> Unit,
    popup: Boolean = false,
    setFavorite: (Boolean) -> Unit,
) {
    val station = row.station
    Card(
        onClick = open, modifier = Modifier.fillMaxWidth(),
        colors = weatherCardColors(popup),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (wide) {
                    Column(Modifier.weight(2f).padding(top = 8.dp)) {
                        StationHeading(station)
                        station.position?.let { StationText(it) }
                        station.elevation?.let { StationText(it) }
                    }
                    StationWeather(row, now, dial, Modifier.weight(3f).padding(start = 12.dp, top = 8.dp))
                } else {
                    StationHeading(station, Modifier.weight(1f).align(Alignment.Bottom).padding(top = 8.dp))
                }
                FavoriteButton(station.id, favorite, setFavorite)
            }
            if (!wide) {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    station.position?.let { StationText(it, Modifier.weight(1f)) }
                    station.elevation?.let { StationText(it) }
                }
                StationWeather(row, now, dial, Modifier.padding(top = 4.dp, end = 8.dp))
            }
        }
    }
}

@Composable
internal fun weatherCardColors(popup: Boolean = false) = CardDefaults.cardColors(
    containerColor = with(MaterialTheme.colorScheme) {
        val surface = if (isSystemInDarkTheme()) surfaceContainerHigh else surfaceContainer
        if (popup) surface.copy(alpha = OsmMaps.POPUP_BACKGROUND_ALPHA) else surface
    },
    contentColor = MaterialTheme.colorScheme.onSurface,
)

@Composable
internal fun StationHeading(station: WeatherStation, modifier: Modifier = Modifier, subtitle: String = station.subtitle) {
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                station.id, Modifier.alignByBaseline(),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            )
            Text(station.name, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium)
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
                val tint = flightCategoryTint(metar.flightCategory)
                WeatherSymbols(metar, station.declination, tint)
                Column(Modifier.weight(1f)) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            row.category.label, Modifier.padding(end = 8.dp), color = tint,
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        )
                        row.observedAt?.let { time ->
                            val stale = isStaleObservation(time, now)
                            val prefix = when {
                                stale && weather.saved -> "Saved · Stale · "
                                stale -> "Stale · "
                                weather.saved -> "Saved · "
                                else -> ""
                            }
                            Text(
                                prefix + observationAge(time, now), style = MaterialTheme.typography.bodyMedium,
                                color = if (stale) staleColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
internal fun flightCategoryTint(category: String): Color {
    val base = Color(WxUtils.getFlightCategoryColor(category))
    return if (isSystemInDarkTheme()) lerp(base, Color.White, 0.34f) else lerp(base, Color.Black, 0.23f)
}

@Composable
private fun WeatherSymbols(metar: Metar, variation: Float, tint: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // A cached resource ID may be from an earlier APK. Resolve it from the published sky code.
        metar.skyConditions.lastOrNull()?.let { layer ->
            val sky = remember(layer.skyCover) { SkyCondition.of(layer.skyCover) }
            Icon(painterResource(sky.drawable), sky.description, Modifier.size(24.dp), tint)
        }
        if (WxUtils.isWindAvailable(metar)) {
            val rotation = GeoUtils.applyDeclination(metar.windDirDegrees, variation).toFloat()
            Icon(
                painterResource(WxUtils.windBarbResource(metar.windSpeedKnots)), null,
                Modifier.size(24.dp).rotate(rotation), tint,
            )
        }
    }
}

@Composable
internal fun StationContact(
    station: WeatherStation, dial: (String) -> Unit, modifier: Modifier = Modifier, grouped: Boolean = false,
) {
    if (station.phone.isBlank() && station.frequency.isBlank()) return
    val context = LocalContext.current
    val canDial = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) }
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
        if (station.phone.isNotBlank()) {
            val action = if (!canDial) Modifier else Modifier.clickable(
                role = Role.Button, onClickLabel = "Dial ${station.id}",
            ) { dial(station.phone) }
            Row(action, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_outline_phone_16), "Phone", Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                StationText(station.phone, Modifier.padding(start = 4.dp))
            }
        }
    }
}

@Composable
private fun StationText(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
    )
}
