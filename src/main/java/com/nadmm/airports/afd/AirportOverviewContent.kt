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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.tfr.NearbyTfrSummary
import com.nadmm.airports.ui.FavoriteButton
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.UiUtils
import com.nadmm.airports.wx.utils.observationAge

internal class AirportOverviewActions(
    val favorite: (Boolean) -> Unit,
    val map: (String) -> Unit,
    val notams: () -> Unit,
    val tfrs: () -> Unit,
    val retry: (AirportFeed) -> Unit,
    val station: (String) -> Unit,
    val nearbyWeather: () -> Unit,
    val dial: (String) -> Unit,
    val refresh: () -> Unit,
    val open: (AirportDestination) -> Unit,
    val communications: () -> Unit,
    val toggleDatis: () -> Unit,
    val runway: (String) -> Unit,
)

@Composable
internal fun AirportFlightDetails(
    data: AirportDetailsData, now: Long, notams: KeyNotams?, weather: AirportObservations,
    refreshing: Boolean, actions: AirportOverviewActions,
) {
    val overview = data.overview
    if (overview.runways.isNotEmpty()) {
        val current = if (overview.airport.operational) {
            weather.reports[overview.stationId]?.runwayWind(overview.stationId, data.declination, now)
        } else null
        SectionHeading(stringResource(R.string.runways)) {
            if (current != null) {
                Text(
                    "${current.station} · ${observationAge(current.observedAt, now)}",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        LandingAreas(overview.runways, current, actions.runway)
    }
    if (overview.helipads.isNotEmpty()) {
        SectionHeading(stringResource(R.string.helipads))
        LandingAreas(overview.helipads, null, actions.runway)
    }
    if (notams != null && (notams.failed || notams.rows.isNotEmpty())) {
        SectionHeading(stringResource(R.string.key_notams))
        KeyNotamCard(notams, refreshing, actions)
    }
}

@Composable
internal fun AirportWeatherSection(
    data: AirportDetailsData, now: Long, weather: AirportObservations, refreshing: Boolean, actions: AirportOverviewActions,
) {
    SectionHeading(stringResource(R.string.weather_stations)) {
        if (data.weather.hasMore) Action("Nearby weather", actions.nearbyWeather, compact = true)
    }
    AirportWeatherCard(data.weather, data.overview.stationId, weather, now, refreshing, actions)
}

@Composable
internal fun AirportHeader(
    overview: AirportOverview,
    favorite: Boolean,
    expired: Boolean,
    tfrs: NearbyTfrSummary?,
    tfrWarning: String?,
    refreshing: Boolean,
    actions: AirportOverviewActions,
    onCharts: () -> Unit,
) {
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 12.dp)) {
            val wide = booleanResource(R.bool.facility_wide_layout) && maxWidth >= 540.dp * LocalDensity.current.fontScale
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    AirportIdentity(overview, favorite, actions, Modifier.weight(1f))
                    Altitudes(overview, Modifier.padding(end = 12.dp))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AirportIdentity(overview, favorite, actions, Modifier.fillMaxWidth())
                    Altitudes(overview, Modifier.padding(end = 10.dp))
                }
            }
        }
        if (!overview.airport.operational || expired) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
                if (!overview.airport.operational) Warning(DataUtils.decodeStatus(overview.airport.status))
                if (expired) Warning("Airport data expired")
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        QuickActions(tfrs?.count, actions, onCharts)
        if (tfrs != null && (tfrs.count == null || tfrWarning != null)) {
            AirportFeedWarning(
                tfrWarning?.let { "Nearby TFRs · $it" } ?: "Nearby TFRs unavailable", refreshing,
            ) { actions.retry(AirportFeed.TFRS) }
        }
    }
}

@Composable
private fun QuickActions(count: Int?, actions: AirportOverviewActions, onCharts: () -> Unit) {
    val nearby = count?.takeIf { it > 0 }?.let { "TFRs · $it nearby" }
    val charts = stringResource(R.string.charts)
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val required = remember(measurer, style, density, nearby, charts) {
        listOfNotNull("NOTAMs", nearby, charts).sumOf {
            measurer.measure(it, style).size.width + with(density) { (20.dp + 9.dp * 2).roundToPx() }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        val arrows = constraints.maxWidth >= required
        FlowRow {
            Action("NOTAMs", actions.notams, arrow = arrows)
            if (nearby != null) Action(nearby, actions.tfrs, arrow = arrows)
            Action(charts, onCharts, arrow = arrows)
        }
    }
}

@Composable
private fun AirportIdentity(
    overview: AirportOverview, favorite: Boolean, actions: AirportOverviewActions, modifier: Modifier,
) {
    val type = MaterialTheme.typography
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f).padding(top = 5.dp)) {
                val title = type.titleMedium.copy(fontSize = type.titleMedium.fontSize * 1.125f)
                Row(
                    Modifier.semantics(mergeDescendants = true) { heading() },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AirportIdentifier(overview.airport, Modifier.alignByBaseline(), style = title)
                    Text(overview.airport.name, Modifier.alignByBaseline(), style = title)
                }
                if (overview.location.isNotEmpty()) {
                    Text(overview.location, Modifier.padding(top = 3.dp), style = type.bodyMedium, color = secondary)
                }
            }
            FavoriteButton(overview.airport.code, favorite, actions.favorite)
            overview.mapUri?.let { uri ->
                IconButton(onClick = { actions.map(uri) }) {
                    Icon(
                        painterResource(R.drawable.ic_outline_map_24), "Show ${overview.airport.code} on map",
                        tint = secondary,
                    )
                }
            }
        }
        Text(overview.description, Modifier.padding(top = 2.dp), style = type.bodyMedium, color = secondary)
    }
}

@Composable
private fun Altitudes(overview: AirportOverview, modifier: Modifier) {
    if (overview.elevation == null || overview.pattern == null) return
    FlowRow(
        modifier, horizontalArrangement = Arrangement.spacedBy(26.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Reading("Elevation", overview.elevation)
        Reading(if (overview.estimated) "TPA (est.)" else "TPA", overview.pattern)
    }
}

@Composable
private fun Warning(message: String, modifier: Modifier = Modifier) {
    Text(message, modifier, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun Reading(label: String, value: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun Chevron() {
    Icon(painterResource(R.drawable.ic_outline_expand_more_24), null, Modifier.size(20.dp).rotate(-90f))
}

@Composable
private fun Action(label: String, onClick: () -> Unit, compact: Boolean = false, arrow: Boolean = true) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = if (compact) 0.dp else 9.dp, vertical = 4.dp),
    ) {
        Text(label)
        if (arrow) Chevron()
    }
}

@Composable
internal fun SectionHeading(title: String, action: @Composable () -> Unit = {}) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, Modifier.padding(end = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        action()
    }
}

@Composable
internal fun AirportCommunications(
    overview: AirportOverview, actions: AirportOverviewActions, radio: String?, selectRadio: (String?) -> Unit,
    reports: @Composable () -> Unit = {},
) {
    val frequencies = overview.frequencies
    SectionHeading(stringResource(R.string.communications)) {
        Action(if (frequencies.isEmpty()) "Contacts" else "All frequencies", actions.communications, compact = true)
    }
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        if (frequencies.isEmpty()) {
            Text(
                "No primary frequencies listed", Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FrequencyGrid(frequencies, radio, selectRadio)
        }
        reports()
    }
}

@Composable
private fun LandingAreas(areas: List<LandingArea>, wind: RunwayWind?, open: (String) -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        areas.forEachIndexed { index, area ->
            key(area.id) {
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LandingAreaRow(area, wind?.summary(area)) { open(area.id) }
            }
        }
    }
}

@Composable
private fun LandingAreaRow(area: LandingArea, wind: String?, open: () -> Unit) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open)
            .heightIn(min = 48.dp).padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painterResource(UiUtils.runwayDrawable(area.id, area.length)), null,
            Modifier.size(26.dp).rotate(area.magneticHeading?.toFloat() ?: 0f), tint = secondary,
        )
        Column(Modifier.weight(1f)) {
            FlowRow(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.padding(end = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(area.id, Modifier.alignByBaseline(), style = type.titleMedium)
                    area.traffic?.let {
                        Text(it, Modifier.alignByBaseline(), color = secondary, style = type.bodyMedium)
                    }
                }
                Text(area.dimensions, style = type.bodyLarge, fontWeight = FontWeight.Medium)
            }
            if (area.surface.isNotEmpty()) Text(area.surface, style = type.bodyMedium, color = secondary)
            if (wind != null) Text(wind, style = type.bodyMedium, color = secondary)
        }
        Chevron()
    }
}
