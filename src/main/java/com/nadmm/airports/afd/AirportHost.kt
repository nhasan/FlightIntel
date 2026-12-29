/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.ViewModelStoreProvider
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.data.DownloadScreen
import com.nadmm.airports.notams.rememberNotamSession
import com.nadmm.airports.settings.HomeAirportPicker
import com.nadmm.airports.settings.SettingsScreen
import com.nadmm.airports.settings.SettingsViewModel
import com.nadmm.airports.tfr.rememberTfrModel
import com.nadmm.airports.ui.navigation.DrawerContent
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.openDestination
import com.nadmm.airports.wx.StationPicker
import com.nadmm.airports.wx.WeatherSession
import com.nadmm.airports.wx.chart.rememberWeatherCharts

@Composable
internal fun ActivityBase.AirportHost() {
    // A sealed key serializer also works after minification without looking up classes by name.
    val stack = rememberSerializable(serializer = NavBackStackSerializer<AirportRoute>()) {
        NavBackStack(AirportRoute.Home)
    }
    val stores = rememberViewModelStoreProvider()
    val entries = stack.airportEntries()
    // The picker edits its own Settings entry, including when it is restored before Settings.
    val settings = entries.lastOrNull { it.route == AirportRoute.Settings }?.let { entry ->
        key(entry.key) {
            val owner = rememberViewModelStoreOwner(entry.key, stores, savedStateRegistryOwner = null)
            viewModel(owner) { SettingsViewModel(application, entry.visit?.site) }
        }
    }
    // Keep one saved visit above both destinations, including when Android restores a map first.
    val notices = entries.notamEntry()?.let { entry ->
        key(entry.list.key) { rememberNotamSession(entry, stores) }
    }
    val tfrs = entries.lastOrNull { it.route is AirportRoute.NearbyTfrs }?.let { entry ->
        key(entry.key) {
            val owner = rememberViewModelStoreOwner(entry.key, stores, savedStateRegistryOwner = null)
            rememberTfrModel(owner, entry.route as AirportRoute.NearbyTfrs)
        }
    }
    // A station switch replaces the report entry at this position. Charts span that change
    // and the picker, but release their images when the station visit ends.
    val weatherCharts = entries.lastOrNull { it.route is AirportRoute.WeatherStation }?.let { entry ->
        key(entry.visit, entry.position) { rememberWeatherCharts() }
    }
    NavDisplay(
        backStack = entries,
        modifier = Modifier.fillMaxSize(),
        onBack = stack::popPage,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(stores),
        ),
        transitionSpec = { fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60)) },
        popTransitionSpec = { fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60)) },
        entryProvider = { entry ->
            NavEntry(entry, contentKey = entry.key) {
                val page = entry.route
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                fun active() = lifecycle.currentState == Lifecycle.State.RESUMED &&
                    stack.lastIndex == entry.position && stack.last() == page
                fun back() {
                    if (active()) onBackPressedDispatcher.onBackPressed()
                }
                fun open(next: AirportRoute) {
                    if (active()) stack.openFrom(page, next)
                }
                fun choose(site: String) {
                    if (active()) stack.chooseAirport(page, site)
                }
                fun search() = open(AirportRoute.Search)
                Surface(Modifier.fillMaxSize()) {
                    when (page) {
                        AirportRoute.Home -> DrawerContent(DrawerDestination.AIRPORTS, navigate = { destination ->
                            if (active()) destination.airportRoute()?.let(::open) ?: openDestination(destination)
                        }) { drawer ->
                            AirportsScreen(AirportListOrigin.Device, drawer, ::search, ::choose)
                        }
                        AirportRoute.Settings -> SettingsScreen(checkNotNull(settings), ::back) {
                            open(AirportRoute.ChooseHomeAirport)
                        }
                        AirportRoute.ChooseHomeAirport -> HomeAirportPicker(::back) { code ->
                            if (active()) {
                                checkNotNull(settings).setHome(code)
                                stack.popPage()
                            }
                        }
                        is AirportRoute.Downloads -> DownloadScreen(
                            model = viewModel(), setup = false, localTime = prefShowLocalTime,
                            back = { if (active()) stack.popPage() }, target = page.target, airport = page.airport,
                            recovery = { if (active()) showDatabaseUnavailable() },
                        )
                        is AirportRoute.Nearby -> {
                            if (page.origin == null) MissingAirportOrigin(::back, ::search)
                            else AirportsScreen(page.origin, ::back, ::search, ::choose)
                        }
                        AirportRoute.Search -> AirportSearchScreen(viewModel(), ::back, ::choose)
                        is AirportRoute.SwitchAirport -> {
                            val airport = visitModel(entry, stores)
                            AirportSearchScreen(viewModel(), ::back, ::choose) { CurrentAirport(airport, page) }
                        }
                        is AirportRoute.SwitchStation -> {
                            StationPicker(visitModel(entry, stores).weatherSession, page.picker, ::back) { id ->
                                if (active()) stack.chooseWeatherStation(page, id)
                            }
                        }
                        is AirportRoute.Page -> AirportPage(
                            visitModel(entry, stores), page, notices, tfrs, weatherCharts, ::back, ::open,
                        )
                    }
                }
            }
        },
    )
}

/** Share the Details store even if a child was restored first. NavDisplay clears it on pop.
 * Each page saves its own UI state in its own registry, including the D-ATIS expansion. */
@Composable
private fun ActivityBase.visitModel(entry: AirportEntry, stores: ViewModelStoreProvider): AirportDetailsViewModel {
    val visit = checkNotNull(entry.visit)
    val owner = rememberViewModelStoreOwner(visit.key, stores, savedStateRegistryOwner = null)
    val weather = viewModel(owner) { WeatherSession(application) }
    return viewModel(owner) { AirportDetailsViewModel(application, visit.site, weather) }
}

/** A page and its toolbar enter and leave together, including during a cancelled Back preview. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AirportPageLayout(
    title: String, navigate: () -> Unit, search: () -> Unit,
    subtitle: String? = null, content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        AirportToolbar(title, subtitle, navigate, search, switchAirport = true)
        Box(Modifier.weight(1f)) { content() }
    }
}
