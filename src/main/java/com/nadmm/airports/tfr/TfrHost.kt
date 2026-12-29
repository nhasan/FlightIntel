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

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.ui.FlightPreview
import com.nadmm.airports.ui.navigation.DrawerContent
import com.nadmm.airports.ui.navigation.DrawerDestination

@Composable
internal fun ActivityBase.TfrHost(model: TfrListViewModel, localTime: Boolean) {
    val stack = rememberSerializable(serializer = NavBackStackSerializer<TfrRoute>()) {
        NavBackStack<TfrRoute>(TfrRoute.Overview)
    }
    NavDisplay(
        backStack = stack,
        modifier = Modifier.fillMaxSize(),
        onBack = stack::closeNotice,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
        transitionSpec = { fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60)) },
        popTransitionSpec = { fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60)) },
        entryProvider = { route ->
            NavEntry(route) { page ->
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                fun active() = stack.last() == page && lifecycle.currentState == Lifecycle.State.RESUMED
                Surface(Modifier.fillMaxSize()) {
                    when (page) {
                        TfrRoute.Overview -> DrawerContent(DrawerDestination.TFRS) { drawer ->
                            TfrDestination(
                                model, localTime, navigate = drawer,
                                open = { if (active()) stack.openNotice(it) },
                            )
                        }
                        is TfrRoute.Details -> TfrDestination(
                            model, localTime, detailId = page.id,
                            navigate = { if (active()) stack.closeNotice() },
                        )
                    }
                }
            }
        },
    )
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
