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

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.ui.navigation.DrawerContent
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.wx.chart.rememberWeatherCharts
import com.nadmm.airports.wx.search.StationSearchScreen
import com.nadmm.airports.wx.search.StationSearchViewModel

@Composable
internal fun ActivityBase.WeatherHost(session: WeatherSession, localTime: Boolean) {
    val stack = rememberSerializable(serializer = NavBackStackSerializer<WeatherRoute>()) {
        NavBackStack<WeatherRoute>(WeatherRoute.Home)
    }
    val useLocalTime by rememberUpdatedState(localTime)
    // Charts belong to the details visit, even when the picker replaces the station.
    val charts = if (stack.any { it is WeatherRoute.Station }) rememberWeatherCharts() else null
    NavDisplay(
        backStack = stack,
        modifier = Modifier.fillMaxSize(),
        onBack = stack::popPage,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = { fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60)) },
        popTransitionSpec = { fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60)) },
        entryProvider = { route ->
            NavEntry(route) { page ->
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                fun active() = stack.last() == page && lifecycle.currentState == Lifecycle.State.RESUMED
                fun back() {
                    if (active()) onBackPressedDispatcher.onBackPressed()
                }
                fun open(next: WeatherRoute) {
                    if (active()) stack.openFrom(page, next)
                }
                fun station(id: String) {
                    if (active()) stack.chooseStation(page, id)
                }
                Surface(Modifier.fillMaxSize()) {
                    when (page) {
                        WeatherRoute.Home -> DrawerContent(DrawerDestination.WEATHER) { drawer ->
                            WeatherScreen(WeatherOrigin.Device, session, drawer, ::station) { open(WeatherRoute.Search) }
                        }
                        is WeatherRoute.Nearby -> {
                            if (page.origin == null) MissingWeatherOrigin(::back)
                            else WeatherScreen(page.origin, session, ::back, ::station)
                        }
                        WeatherRoute.Search -> StationSearchScreen(searchModel(session), ::back, ::station, nearby = { site ->
                            val origin = fixedWeatherOrigin(
                                site.id, site.latitude, site.longitude, prefNearbyRadius, isStation = true,
                            )
                            open(WeatherRoute.Nearby(origin))
                        })
                        is WeatherRoute.SwitchStation -> StationPicker(session, page, ::back, ::station)
                        is WeatherRoute.Station -> {
                            if (page.id.isBlank()) MissingWeatherOrigin(::back, missingStation = true)
                            else WeatherDetailsScreen(
                                page, session, checkNotNull(charts), useLocalTime, ::back,
                                switch = { tab -> open(WeatherRoute.SwitchStation(page.id, tab)) },
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
internal fun ActivityBase.StationPicker(
    session: WeatherSession, picker: WeatherRoute.SwitchStation, back: () -> Unit, choose: (String) -> Unit,
) {
    StationSearchScreen(searchModel(session), back, choose, switching = picker)
}

@Composable
private fun ActivityBase.searchModel(session: WeatherSession) = viewModel {
    StationSearchViewModel(application, session.catalog)
}
