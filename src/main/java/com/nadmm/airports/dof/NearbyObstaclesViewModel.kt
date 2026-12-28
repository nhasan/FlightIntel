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

package com.nadmm.airports.dof

import android.location.Location
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.permissions.NearbyQuery
import com.nadmm.airports.utils.GeoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.util.BoundingBox

/** One snapshot for both tabs. Only visible cards need formatting and magnetic bearings. */
internal class NearbyObstacles(
    private val location: Location,
    val results: ObstacleResults,
    val order: ObstacleOrder,
) {
    private val declination = GeoUtils.getMagneticDeclination(location)
    val obstacles: List<ObstacleRow> = results.visible
    val highlights = ObstacleOverlay.highlights(obstacles, location)
    val listRows: List<ObstacleRow>

    init {
        val meters = FloatArray(1)
        listRows = order.arrange(obstacles) { row ->
            Location.distanceBetween(location.latitude, location.longitude, row.latitude, row.longitude, meters)
            meters[0]
        }
    }

    fun describe(row: ObstacleRow) = DofListDataModel.fromRow(row, location, declination)
}

/** The map provides the visible bounds on both tabs. Only the latest request may publish its rows. */
internal class NearbyObstaclesViewModel(
    initialFilters: Map<ObstacleField, String>,
    readArea: suspend (BoundingBox) -> ObstacleArea?,
) : ViewModel() {
    private val _nearby = MutableStateFlow<NearbyObstacles?>(null)
    val nearby = _nearby.asStateFlow()
    private val _position = MutableStateFlow<Location?>(null)
    val position = _position.asStateFlow()

    private val query = NearbyQuery(50f, Location::distanceTo)
    private val areas = ObstacleAreaCache(viewModelScope, readArea)
    private var publishing: Job? = null
    val map = ObstacleMapState()
    var filters by mutableStateOf(initialFilters)
        private set
    var order by mutableStateOf(ObstacleOrder.TALLEST)
        private set
    var unavailable by mutableStateOf(false)
        private set

    fun loadFixed(airport: ObstacleOrigin) {
        if (query.origin != null) return
        locate(Location("").apply {
            latitude = airport.latitude
            longitude = airport.longitude
            altitude = airport.altitudeMeters
        })
    }

    /** Move the marker for every accepted fix. Measure cumulative movement from the last query. */
    fun locate(position: Location) {
        val fix = Location(position)
        _position.value = fix
        if (query.update(fix)) update()
    }

    fun onViewportChanged(view: BoundingBox) {
        if (query.origin == null || map.viewport == view) return
        map.viewport = view
        update()
    }

    fun filter(selected: Map<ObstacleField, String>) {
        if (filters == selected) return
        filters = selected
        map.selected = null
        update()
    }

    fun sort(selected: ObstacleOrder) {
        if (order == selected) return
        order = selected
        update()
    }

    fun retry() {
        if (unavailable) update()
    }

    private fun update() {
        val from = query.origin ?: return
        val view = map.viewport ?: return
        val selected = filters
        val sort = order
        publishing?.cancel()
        unavailable = false
        publishing = viewModelScope.launch {
            val area = areas.forView(view)
            if (area == null) {
                _nearby.value = null
                map.selected = null
                unavailable = true
                return@launch
            }
            val snapshot = withContext(Dispatchers.Default) {
                NearbyObstacles(from, ObstacleResults(area.visibleIn(view), selected), sort)
            }
            _nearby.value = snapshot
            map.selected?.let { old ->
                map.selected = snapshot.obstacles.firstOrNull { it.id == old.id }
            }
        }
    }

    fun clearPosition() {
        publishing?.cancel()
        areas.clear()
        query.clear()
        _position.value = null
        _nearby.value = null
        unavailable = false
        map.reset()
    }
}
