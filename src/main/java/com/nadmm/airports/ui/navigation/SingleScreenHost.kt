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

package com.nadmm.airports.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreProvider
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.data.DatabaseType

/** Follow the home entry even when a shared page opens in the same activity. Rotation keeps its work. */
@Composable
internal fun ActivityBase.SingleScreenLifecycle(onResume: () -> Unit = {}, onLeave: () -> Unit) {
    val leave by rememberUpdatedState(onLeave)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME, onEvent = onResume)
    LifecycleStartEffect(Unit) {
        onStopOrDispose { if (!isChangingConfigurations) leave() }
    }
}

/** Pass the database needed by the feature, or null when it can run without a catalog. */
@Composable
internal fun ActivityBase.SingleScreenHost(
    destination: DrawerDestination, database: DatabaseType?,
    content: @Composable (openDrawer: () -> Unit, settings: () -> Unit, downloads: () -> Unit) -> Unit,
) {
    SingleScreenHost(database) { navigation, active, open ->
        AppDrawerContent(destination, navigation.drawer, active, open) { drawer ->
            content(drawer, { open(SingleScreenRoute.Settings) }, { open(navigation.downloads) })
        }
    }
}

/** A feature with an exit guard needs its home entry's model before it creates the drawer. */
@Composable
internal fun ActivityBase.SingleScreenHost(
    database: DatabaseType?,
    home: @Composable (
        navigation: SingleScreenNavigation, active: () -> Boolean, open: (SingleScreenRoute) -> Unit,
    ) -> Unit,
) {
    val navigation = remember(database) { SingleScreenNavigation(database) }
    val stack = rememberSerializable(serializer = NavBackStackSerializer<SingleScreenRoute>()) {
        NavBackStack<SingleScreenRoute>(SingleScreenRoute.Home)
    }
    val stores = rememberViewModelStoreProvider()
    val settings = rememberSettingsModel(stores, stack)
    AppNavDisplay(stack, stores, stack::popPage) { page ->
        appEntry(page) {
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            fun active() = stack.last() == page && lifecycle.currentState == Lifecycle.State.RESUMED
            fun open(next: SingleScreenRoute) {
                if (active()) stack.openFrom(page, next)
            }
            when (page) {
                SingleScreenRoute.Home -> home(navigation, ::active, ::open)
                is AppDestination -> AppDestinationContent(page, settings, ::active, stack::popPage) {
                    open(SingleScreenRoute.ChooseHomeAirport)
                }
            }
        }
    }
}
