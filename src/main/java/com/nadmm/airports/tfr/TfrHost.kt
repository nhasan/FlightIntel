/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreProvider
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.ui.FlightPreview
import com.nadmm.airports.ui.navigation.AppDestination
import com.nadmm.airports.ui.navigation.AppDestinationContent
import com.nadmm.airports.ui.navigation.AppDrawerContent
import com.nadmm.airports.ui.navigation.AppNavDisplay
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.appEntry
import com.nadmm.airports.ui.navigation.rememberLocalTimePreference
import com.nadmm.airports.ui.navigation.rememberSettingsModel

@Composable
internal fun ActivityBase.TfrHost(model: TfrListViewModel) {
    val stack = rememberSerializable(serializer = NavBackStackSerializer<TfrRoute>()) {
        NavBackStack<TfrRoute>(TfrRoute.Overview)
    }
    val stores = rememberViewModelStoreProvider()
    val settings = rememberSettingsModel(stores, stack)
    AppNavDisplay(stack, stores, stack::popPage) { page ->
        appEntry(page) {
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            fun active() = stack.last() == page && lifecycle.currentState == Lifecycle.State.RESUMED
            fun open(next: TfrRoute) {
                if (active()) stack.openFrom(page, next)
            }
            when (page) {
                TfrRoute.Overview -> AppDrawerContent(DrawerDestination.TFRS, tfrDrawer, ::active, ::open) { drawer ->
                    TfrDestination(
                        model, rememberLocalTimePreference(), navigate = drawer,
                        open = { open(TfrRoute.Details(it)) },
                    )
                }
                is TfrRoute.Details -> TfrDestination(
                    model, rememberLocalTimePreference(), detailId = page.id,
                    navigate = { if (active()) stack.popPage() },
                )
                is AppDestination -> AppDestinationContent(page, settings, ::active, stack::popPage) {
                    open(TfrRoute.ChooseHomeAirport)
                }
            }
        }
    }
}

/** Both navigation hosts use the same lifecycle, live clock, selection and refresh rules. */
@Composable
internal fun ActivityBase.TfrDestination(
    model: TfrListViewModel, localTime: Boolean, navigate: () -> Unit,
    detailId: String? = null, airport: TfrAirport? = null, initialMap: Boolean = false,
    fetch: suspend (Boolean) -> TfrFeed? = { TfrRepository.load(application, it) },
    switchAirport: ((Boolean, FlightPreview?) -> Unit)? = null, open: (String) -> Unit = {},
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase by lifecycle.currentStateAsState()
    val state by model.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        model.load(airport, detailId, force = false, fetch)
    }
    fun refresh() {
        if (lifecycle.currentState == Lifecycle.State.RESUMED) model.load(airport, detailId, force = true, fetch)
    }
    if (detailId != null) {
        TfrDetailsPage(
            this, detailId, state, airport?.code, model.mapState.pick, onBack = navigate, retry = ::refresh,
        )
    } else {
        TfrListScreen(
            this, model, state, localTime, airport, initialMap,
            // A predictive Back preview must not overlay Details with a modal sheet.
            interactive = phase == Lifecycle.State.RESUMED,
            navigate = navigate, refresh = ::refresh, switchAirport = switchAirport,
            open = { notice -> notice.notamId?.let(open) },
        )
    }
}
