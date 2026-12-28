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

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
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
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.ui.FlightIntelTheme

class AirportActivity : ActivityBase() {
    private val airport: AirportDetailsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // AppCompat's setContentView omits the navigation event owner needed by NavDisplay.
        initializeViewTreeOwners()
        setContent {
            FlightIntelTheme { AirportHost(airport) }
        }
    }
}

@Composable
private fun ActivityBase.AirportHost(airport: AirportDetailsViewModel) {
    // A sealed key serializer also works after minification without looking up classes by name.
    val stack = rememberSerializable(serializer = NavBackStackSerializer<AirportRoute>()) {
        NavBackStack<AirportRoute>(AirportRoute.Details(airport.catalog.site))
    }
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
                val navigate: () -> Unit = { if (active()) onBackPressedDispatcher.onBackPressed() }
                val search: () -> Unit = { if (active()) startActivity(Intent(this, SearchActivity::class.java)) }
                val open: (AirportRoute) -> Unit = { if (active()) stack.openFrom(page, it) }
                Surface(Modifier.fillMaxSize()) {
                    AirportPage(airport, page, navigate, search, open)
                }
            }
        },
    )
}

/** A page and its toolbar enter and leave together, including during a cancelled Back preview. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AirportPageLayout(
    title: String, navigate: () -> Unit, search: () -> Unit,
    subtitle: String? = null, content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        AirportToolbar(title, subtitle, navigate, search)
        Box(Modifier.weight(1f)) { content() }
    }
}
