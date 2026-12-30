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

package com.nadmm.airports.wx.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalGraphicsContext
import com.nadmm.airports.ui.map.FacilityMap
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapOrigin
import com.nadmm.airports.ui.map.MappedFacility
import com.nadmm.airports.ui.map.mapPoint
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.wx.WeatherRow

internal fun stationPlots(rows: List<WeatherRow>, now: Long) = rows.mapNotNull { row ->
    val point = mapPoint(row.station.latitude, row.station.longitude) ?: return@mapNotNull null
    MappedFacility(point, PlotMarker(StationPlot(row, now)))
}.sortedWith(
    compareByDescending<MappedFacility<PlotMarker>> { it.marker.isSearchOrigin }
        .thenBy { it.marker.plot.row.category }.thenBy { it.marker.id }
)

@Composable
internal fun WeatherMap(
    state: FacilityMapState, origin: MapOrigin?, originId: String?, rows: List<WeatherRow>, now: Long,
    refreshing: Boolean, active: Boolean, airport: Boolean, popup: @Composable (WeatherRow) -> Unit,
) {
    val stations = remember(rows, now) { stationPlots(rows, now) }
    val airportId = originId.takeIf { airport }
    if (stations.isEmpty() && airportId == null) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(screenInsets), contentAlignment = Alignment.Center) {
            Text("No station coordinates available.")
        }
        return
    }
    val resources = remember(stations) {
        buildSet {
            for (station in stations) {
                station.marker.plot.sky?.let(::add)
                station.marker.plot.weather?.let(::add)
            }
        }
    }
    val renderer = rememberStationPlotRenderer(resources)
    val graphics = LocalGraphicsContext.current
    val painter = remember(renderer, airportId, graphics) { StationPlotPainter(renderer, airportId, graphics) }
    // The map view captures the painter when it is created. Keep their lifetimes together.
    key(painter) {
        DisposableEffect(painter) { onDispose(painter::release) }
        FacilityMap(
            state, origin, originId, stations, active, { painter },
            fitFavorites = "Fit all favorite stations", legendLabel = "Station plot legend",
            legend = { StationPlotLegend(airportId, it) }, refreshing = refreshing,
        ) { popup(it.plot.row) }
    }
}
