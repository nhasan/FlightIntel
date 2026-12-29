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

package com.nadmm.airports.notams

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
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
import com.nadmm.airports.ui.FlightPreview

@Composable
internal fun ActivityBase.NotamHost(
    model: NotamViewModel, localTime: Boolean, initialKey: String?, onRefresh: () -> Unit,
) {
    val stack = rememberSerializable(serializer = NavBackStackSerializer<NotamRoute>()) {
        NavBackStack<NotamRoute>(NotamRoute.List)
    }
    val state by model.state.collectAsStateWithLifecycle()
    val refreshing by model.refreshing.collectAsStateWithLifecycle()
    var preview by rememberSaveable { mutableStateOf<FlightPreview?>(null) }
    val options = rememberSerializable { mutableStateOf<Map<String, NotamOptions>>(emptyMap()) }
    val cards = remember(options) { NotamCards(options) }

    NavDisplay(
        backStack = stack,
        modifier = Modifier.fillMaxSize(),
        onBack = stack::closeMap,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
        transitionSpec = { fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60)) },
        popTransitionSpec = { fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60)) },
        entryProvider = { route ->
            NavEntry(route) { page ->
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                val lifecycleState by lifecycle.currentStateAsState()
                val interactive = stack.last() == page && lifecycleState == Lifecycle.State.RESUMED
                fun active() = stack.last() == page && lifecycle.currentState == Lifecycle.State.RESUMED
                Surface(Modifier.fillMaxSize()) {
                    when (page) {
                        NotamRoute.List -> NotamScreen(
                            state, localTime, refreshing, cards, preview, interactive, initialKey,
                            onPreview = { preview = it },
                            onBack = { if (active()) finish() },
                            onRefresh = onRefresh,
                            onShowMap = { if (active()) stack.openMap(it) },
                        )
                        is NotamRoute.Map -> NotamMapScreen(
                            page.key, state, localTime, refreshing, cards, preview?.instant, interactive,
                            onBack = { if (active()) stack.closeMap() },
                            onRefresh = onRefresh,
                        )
                    }
                }
            }
        },
    )
}
