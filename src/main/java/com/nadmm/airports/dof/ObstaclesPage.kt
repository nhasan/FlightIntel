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

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.afd.AirportListOrigin
import com.nadmm.airports.afd.AirportRoute
import com.nadmm.airports.afd.AirportToolbar
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.permissions.rememberLocationHost
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.screenInsets

/** Only Device is allowed to request location. An invalid airport never reaches the map. */
internal sealed interface ObstacleSource {
    data object Device : ObstacleSource
    class Airport(
        val origin: AirportListOrigin.Fixed, name: String,
        val initial: AirportRoute.Obstacles, val switch: (AirportRoute.Obstacles) -> Unit,
    ) : ObstacleSource {
        val code = origin.code
        val label = if (name.isBlank()) code else "$code - $name"
    }
}

@Composable
internal fun ActivityBase.AirportObstaclesPage(
    airport: AirportListDataModel?, initial: AirportRoute.Obstacles, back: () -> Unit,
    retry: () -> Unit, switch: (AirportRoute.Obstacles) -> Unit,
) {
    val origin = airport?.fixedOrigin()
    if (origin == null) {
        val change = { switch(initial) }
        Column(Modifier.fillMaxSize()) {
            AirportToolbar("Obstacles", null, back, change, switchAirport = true)
            Column(Modifier.windowInsetsPadding(screenInsets).padding(horizontal = 16.dp)) {
                val message = if (airport == null) "Airport data is unavailable."
                    else "The location of ${airport.code} is unavailable."
                InlineFeedback(message, actionLabel = "Switch airport", onAction = change)
                if (airport == null) TextButton(onClick = retry) { Text("Retry") }
            }
        }
        return
    }
    ObstaclesPage(ObstacleSource.Airport(origin, airport.name, initial, switch), back)
}

/** viewModel() uses the current navigation entry, or the activity for the drawer screen. */
@Composable
internal fun ActivityBase.ObstaclesPage(source: ObstacleSource, navigate: () -> Unit) {
    val airport = source as? ObstacleSource.Airport
    val prefs = applicationContext.flightPreferences
    val model = viewModel {
        val manager = dbManager
        val initial = airport?.initial
        NearbyObstaclesViewModel(
            prefs.obstacleFilters(), createSavedStateHandle(), initial?.order ?: ObstacleOrder.TALLEST,
            initial?.zoom, device = source == ObstacleSource.Device,
        ) { manager.getDatabase(DatabaseManager.DB_DOF) }
    }
    val host = when (source) {
        ObstacleSource.Device -> rememberLocationHost(model::locate, model::clearPosition).also { it.Observe() }
        is ObstacleSource.Airport -> null
    }
    LifecycleResumeEffect(model) {
        if (airport != null) model.loadFixed(airport.origin)
        model.resume()
        onPauseOrDispose { model.pause() }
    }
    ObstaclesScreen(
        model, airport, host, navigate,
        downloads = { startActivity(Intent(this, DownloadActivity::class.java)) },
    ) { filters ->
        prefs.saveObstacleFilters(filters)
        model.filter(filters)
    }
}
