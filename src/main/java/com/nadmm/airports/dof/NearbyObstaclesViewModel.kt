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
import com.nadmm.airports.utils.GeoUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.osmdroid.util.BoundingBox

/** One snapshot for both tabs. Only visible cards need formatting and magnetic bearings. */
internal class NearbyObstacles(
    val location: Location,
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

internal class NearbyObstaclesViewModel : ViewModel() {
    private val _nearby = MutableStateFlow<NearbyObstacles?>(null)
    val nearby = _nearby.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()
    private val _position = MutableStateFlow<Location?>(null)
    val position = _position.asStateFlow()

    val map = ObstacleMapState()
    var order by mutableStateOf(ObstacleOrder.TALLEST)
    var viewport: BoundingBox? = null

    fun publish(nearby: NearbyObstacles) {
        _message.value = null
        _nearby.value = nearby
        map.selected?.let { old ->
            map.selected = nearby.obstacles.firstOrNull { it.id == old.id }
        }
    }

    fun publishMessage(message: String) {
        _message.value = message
    }

    fun setPosition(location: Location) {
        _position.value = location
    }
}
