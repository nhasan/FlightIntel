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
package com.nadmm.airports

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import com.nadmm.airports.settings.HomeAirportPicker
import com.nadmm.airports.settings.SettingsScreen
import com.nadmm.airports.settings.SettingsViewModel
import com.nadmm.airports.ui.FlightIntelTheme
import kotlinx.serialization.Serializable

/** Temporary Settings visit from outside Airports. Both hosts use the same pages and editing logic. */
class PreferencesActivity : ActivityBase() {
    @Serializable private enum class Page : NavKey { SETTINGS, PICKER }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FlightIntelTheme {
                val model = viewModel { SettingsViewModel(application) }
                val stack = rememberSerializable(serializer = NavBackStackSerializer<Page>()) {
                    NavBackStack(Page.SETTINGS)
                }
                NavDisplay(
                    backStack = stack,
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                    entryProvider = { page ->
                        NavEntry(page) {
                            val lifecycle = LocalLifecycleOwner.current.lifecycle
                            fun active() = stack.last() == page && lifecycle.currentState == Lifecycle.State.RESUMED
                            when (page) {
                                Page.SETTINGS -> SettingsScreen(model, { if (active()) finish() }) {
                                    if (active()) stack.add(Page.PICKER)
                                }
                                Page.PICKER -> HomeAirportPicker({ if (active()) stack.removeAt(stack.lastIndex) }) { code ->
                                    if (active()) {
                                        model.setHome(code)
                                        stack.removeAt(stack.lastIndex)
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}
