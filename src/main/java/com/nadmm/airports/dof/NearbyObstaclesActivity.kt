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

import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.permissions.rememberLocationHost
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.NoticeToolbar
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.setDrawerContent

class NearbyObstaclesActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A malformed airport launch must never start listening for device location.
        if (!intent.hasExtra(LocationColumns.LOCATION) && !intent.hasExtra(EXTRA_PLACE_NAME)) {
            setDrawerContent(DrawerDestination.OBSTACLES) { openDrawer -> Obstacles(null, openDrawer) }
            return
        }
        val location = IntentCompat.getParcelableExtra(intent, LocationColumns.LOCATION, Location::class.java)
        val airport = fixedObstacleOrigin(
            intent.getStringExtra(EXTRA_PLACE_NAME), location?.latitude, location?.longitude, location?.altitude ?: 0.0,
        )
        setContent {
            FlightIntelTheme {
                if (airport == null) MissingObstacleOrigin(::finish)
                else Obstacles(airport, ::finish)
            }
        }
    }

    @Composable
    private fun Obstacles(airport: ObstacleOrigin?, navigate: () -> Unit) {
        val prefs = applicationContext.flightPreferences
        val model: NearbyObstaclesViewModel = viewModel {
            val database = dbManager
            NearbyObstaclesViewModel(prefs.obstacleFilters()) { box ->
                database.getDatabase(DatabaseManager.DB_DOF)?.let { ObstacleArea.load(it, box) }
            }
        }
        val host = if (airport == null) {
            rememberLocationHost(model::locate, model::clearPosition).also { it.Observe() }
        } else {
            LaunchedEffect(model, airport) { model.loadFixed(airport) }
            null
        }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.retry() }
        ObstaclesScreen(
            model, airport?.placeName, host, navigate,
            downloads = { startActivity(Intent(this, DownloadActivity::class.java)) },
        ) { filters ->
            prefs.saveObstacleFilters(filters)
            model.filter(filters)
        }
    }

    companion object {
        private const val EXTRA_PLACE_NAME = "PLACE_NAME"

        internal fun nearAirport(context: Context, airport: AirportListDataModel) =
            Intent(context, NearbyObstaclesActivity::class.java).apply {
                putExtra(LocationColumns.LOCATION, airport.referenceLocation())
                putExtra(EXTRA_PLACE_NAME, listOf(airport.code, airport.name).filter(String::isNotBlank).joinToString(" - "))
            }
    }
}

internal data class ObstacleOrigin(
    val placeName: String, val latitude: Double, val longitude: Double, val altitudeMeters: Double,
)

internal fun fixedObstacleOrigin(
    name: String?, latitude: Double?, longitude: Double?, altitudeMeters: Double,
): ObstacleOrigin? {
    if (name.isNullOrBlank() || latitude == null || latitude !in -90.0..90.0 ||
        longitude == null || longitude !in -180.0..180.0
    ) return null
    return ObstacleOrigin(name.trim(), latitude, longitude, altitudeMeters.takeIf(Double::isFinite) ?: 0.0)
}

@Composable
private fun MissingObstacleOrigin(back: () -> Unit) {
    Surface {
        Column(Modifier.fillMaxSize()) {
            NoticeToolbar("Obstacles", null, back) {}
            InlineFeedback(
                "The selected airport’s location is unavailable.",
                Modifier.windowInsetsPadding(fragmentInsets).padding(horizontal = 16.dp),
                actionLabel = "Go back", onAction = back,
            )
        }
    }
}
