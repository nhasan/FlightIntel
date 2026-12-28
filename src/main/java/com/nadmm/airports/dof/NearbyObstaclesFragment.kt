/*
 * FlightIntel for Pilots
 *
 * Copyright 2018-2026 Nadeem Hasan <nhasan@nadmm.com>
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
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.LocationFragmentBase
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.drawerView
import com.nadmm.airports.utils.GeoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Polygon

/** Both tabs use the area of the map, even as the search position moves. */
class NearbyObstaclesFragment : LocationFragmentBase() {
    private val model: NearbyObstaclesViewModel by viewModels()
    private val prefs by lazy { applicationContext.flightPreferences }
    private var filters by mutableStateOf(emptyMap<ObstacleField, String>())
    private val placeName get() = arguments?.getString(NearbyObstaclesActivity.EXTRA_PLACE_NAME)
    private var area: ObstacleArea? = null
    private var loading: Job? = null
    private var loadingBox: BoundingBox? = null
    private var publishing: Job? = null

    override val refreshDistanceMeters = 50f
    override val queryRadius: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        filters = prefs.obstacleFilters()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = drawerView(DrawerDestination.OBSTACLES, isLocationUpdateEnabled) { navigate ->
        val locationHost = rememberDeviceLocation()
        locationHost?.Observe()
        val nearby by model.nearby.collectAsStateWithLifecycle()
        val position by model.position.collectAsStateWithLifecycle()
        ObstaclesScreen(
            nearby, position, placeName, model.map, filters, model.order,
            location = locationHost?.state,
            onLocationAction = locationHost?.onAction ?: {},
            drawer = isLocationUpdateEnabled,
            navigate = navigate,
            onFilters = {
                prefs.saveObstacleFilters(it)
                filters = it
                model.map.selected = null
                update()
            },
            onSort = {
                model.order = it
                update()
            },
            onViewport = {
                if (lastLocation != null) {
                    model.viewport = it
                    update()
                }
            },
        )
    }

    override fun onDestroyView() {
        cancelQueries()
        super.onDestroyView()
    }

    private fun cancelQueries() {
        loading?.cancel()
        publishing?.cancel()
        loading = null
        loadingBox = null
        publishing = null
        area = null
    }

    override fun startLocationTask() = update()

    override fun onLocationUpdate(location: Location) = model.setPosition(location)

    override fun onLocationUnavailable() {
        cancelQueries()
        model.clearPosition()
    }

    private fun update() {
        if (view == null) return
        val reference = lastLocation ?: return
        val view = model.viewport ?: startBox(reference)
        val loaded = area
        publishing?.cancel()
        if (loaded != null && loaded.covers(view)) {
            publish(loaded, view, reference)
        } else if (loadingBox?.let { loading?.isActive == true && ObstacleArea.covers(it, view) } != true) {
            // Keep another viewport on each side so short pans need no new query.
            val box = view.increaseByScale(3f)
            loading?.cancel()
            loadingBox = box
            loading = viewLifecycleOwner.lifecycleScope.launch {
                area = withContext(Dispatchers.IO) {
                    ObstacleArea.load(getDatabase(DatabaseManager.DB_DOF), box)
                }
                update()
            }
        }
    }

    private fun publish(area: ObstacleArea, view: BoundingBox, reference: Location) {
        val selected = filters
        val order = model.order
        val from = Location(reference)
        val south = view.latSouth
        val north = view.latNorth
        val west = view.lonWest
        val east = view.lonEast
        publishing = viewLifecycleOwner.lifecycleScope.launch {
            val nearby = withContext(Dispatchers.Default) {
                val rows = area.rows.filterIndexed { index, row ->
                    if (index % 4096 == 0) ensureActive()
                    row.latitude in south..north && row.longitude in west..east
                }
                NearbyObstacles(from, ObstacleResults(rows, selected), order)
            }
            model.publish(nearby)
        }
    }

    companion object {
        fun startBox(location: Location): BoundingBox {
            val center = GeoPoint(location.latitude, location.longitude)
            val meters = 5 * GeoUtils.METERS_PER_NAUTICAL_MILE.toDouble()
            return BoundingBox.fromGeoPointsSafe(Polygon.pointsAsCircle(center, meters))
        }
    }
}
