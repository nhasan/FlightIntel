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
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.osmdroid.util.BoundingBox

/**
 * The obstacles in the map's view that the filters let through, tallest
 * first, searched around [location]: [inView] obstacles are in view, and
 * [obstacles] are those of them that pass the filters. There can be tens of
 * thousands, so each is described, with its distance and bearing, only when
 * it shows, by [describe].
 */
class NearbyObstacles(
    val location: Location,
    val obstacles: List<ObstacleRow>,
    val inView: Int,
    // For the bearings from the location, as magnetic
    private val declination: Float,
    /** Those that stand out on the map, as [ObstacleOverlay.highlights] picks them. */
    val highlighted: Set<ObstacleRow>,
) {
    val matching get() = obstacles.size

    /** [row] as the list and the map's details show it. */
    fun describe(row: ObstacleRow): DofListDataModel = DofListDataModel.fromRow(row, location, declination)
}

/**
 * Shares the obstacles with the Map and List tabs: the map gives its view,
 * the screen finds the tallest obstacles in it, and both tabs show them.
 * Until it can, [message] says why, such as no location permission.
 */
class NearbyObstaclesViewModel : ViewModel() {
    private val _nearby = MutableStateFlow<NearbyObstacles?>(null)
    val nearby: StateFlow<NearbyObstacles?> = _nearby.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    // The map's view, once it has settled after a move or zoom
    private val _viewport = MutableStateFlow<BoundingBox?>(null)
    val viewport: StateFlow<BoundingBox?> = _viewport.asStateFlow()

    fun publish(nearby: NearbyObstacles) {
        _message.value = null
        _nearby.value = nearby
    }

    fun publishMessage(message: String) {
        _message.value = message
    }

    fun setViewport(viewport: BoundingBox) {
        _viewport.value = viewport
    }

    // The location as it comes, for the map to show and follow
    private val _position = MutableStateFlow<Location?>(null)
    val position: StateFlow<Location?> = _position.asStateFlow()

    fun setPosition(location: Location) {
        _position.value = location
    }

    // Asks the map to go back to the view it opens on, around the location
    private val _recenter = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val recenter: SharedFlow<Unit> = _recenter.asSharedFlow()

    fun recenter() {
        _recenter.tryEmit(Unit)
    }
}
