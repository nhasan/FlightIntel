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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import com.nadmm.airports.ActivityBase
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
                        TfrRoute.Overview -> {
                            val state by model.state.collectAsStateWithLifecycle()
                            val lifecycleState by lifecycle.currentStateAsState()
                            val overview: @Composable (() -> Unit) -> Unit = { navigate ->
                                TfrListScreen(
                                    this, model, state, localTime,
                                    // Don't place a modal sheet over Details during predictive Back.
                                    interactive = stack.last() == page && lifecycleState == Lifecycle.State.RESUMED,
                                    navigate = navigate,
                                    open = { if (active()) stack.openNotice(it.notamId) },
                                )
                            }
                            if (model.airport == null) DrawerContent(DrawerDestination.TFRS, content = overview)
                            else overview(::finish)
                        }
                        is TfrRoute.Details -> {
                            val feed by model.feed.collectAsStateWithLifecycle()
                            val preview by model.preview.collectAsStateWithLifecycle()
                            TfrDetailsPage(
                                this, page.id, feed, preview, model.mapState.pick?.current,
                                onBack = { if (active()) stack.closeNotice() },
                                retry = model::refresh,
                            )
                        }
                    }
                }
            }
        },
    )
}
