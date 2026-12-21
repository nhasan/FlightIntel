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
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.MenuProvider
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import com.nadmm.airports.LocationFragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.utils.GeoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Polygon
import java.util.Locale

/** Both tabs use the area of the map, even as the search position moves. */
class NearbyObstaclesFragment : LocationFragmentBase() {
    private val model: NearbyObstaclesViewModel by viewModels()
    private val prefs by lazy { PreferenceManager.getDefaultSharedPreferences(applicationContext) }
    private var filters by mutableStateOf(emptyMap<ObstacleField, String>())
    private val placeName get() = arguments?.getString(NearbyObstaclesActivity.EXTRA_PLACE_NAME)
    private var area: ObstacleArea? = null
    private var loading: Job? = null
    private var loadingBox: BoundingBox? = null
    private var publishing: Job? = null

    // Keep the viewport the same size on both tabs.
    override val scrollsAppBar = false
    override val refreshDistanceMeters = 50f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        filters = prefs.obstacleFilters()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val nearby by model.nearby.collectAsStateWithLifecycle()
        val message by model.message.collectAsStateWithLifecycle()
        val position by model.position.collectAsStateWithLifecycle()
        ObstaclesScreen(
            nearby, message, position, placeName, model.map, filters, model.order,
            onChoose = { field, value ->
                prefs.chooseObstacleFilter(field, value)
                filters = prefs.obstacleFilters()
                model.map.selected = null
                update()
            },
            onSort = {
                model.order = it
                update()
            },
            onViewport = {
                model.viewport = it
                update()
            },
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.dof_menu, menu)
                placeName?.let { menu.findItem(R.id.menu_dof_recenter).title = "Back to $it" }
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                if (menuItem.itemId != R.id.menu_dof_recenter) return false
                model.map.recenter()
                return true
            }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)
    }

    override fun onDestroyView() {
        loading = null
        loadingBox = null
        publishing = null
        area = null
        super.onDestroyView()
    }

    override fun startLocationTask() = update()

    override fun onLocationUpdate(location: Location) = model.setPosition(location)

    override fun showLocationMessage(message: String) = model.publishMessage(message)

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
            val total = nearby.results.inView
            val count = nearby.obstacles.size
            setActionBarSubtitle(if (count < total) "%,d of %,d in view".format(Locale.US, count, total)
                else "%,d in view".format(Locale.US, total))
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
