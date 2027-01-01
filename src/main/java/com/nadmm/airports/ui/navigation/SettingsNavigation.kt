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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.ViewModelStoreProvider
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.settings.HomeAirportPicker
import com.nadmm.airports.settings.SettingsScreen
import com.nadmm.airports.settings.SettingsViewModel

/** An in-app return resumes the entry even when the activity has stayed in the foreground. */
@Composable
internal fun ActivityBase.rememberLocalTimePreference(): Boolean {
    var localTime by remember { mutableStateOf(prefShowLocalTime) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { localTime = prefShowLocalTime }
    return localTime
}

/** Ordinary entries use the route's content key. Airports also distinguishes visits to the same site. */
@Composable
internal fun ActivityBase.rememberSettingsModel(stores: ViewModelStoreProvider, stack: List<NavKey>) =
    rememberSettingsModel(stores, stack.lastOrNull { it is AppDestination.Settings }?.toString())

/** The Settings entry owns the edit, even when Android restores the picker first. */
@Composable
internal fun ActivityBase.rememberSettingsModel(
    stores: ViewModelStoreProvider, settingsKey: String?, site: String? = null,
): SettingsViewModel? = settingsKey?.let {
    key(it) {
        val owner = rememberViewModelStoreOwner(it, stores, savedStateRegistryOwner = null)
        viewModel(owner) { SettingsViewModel(application, site) }
    }
}

@Composable
internal fun SettingsNavigation(
    model: SettingsViewModel, picking: Boolean, active: () -> Boolean, back: () -> Unit, chooseHome: () -> Unit,
) {
    fun close() {
        if (active()) back()
    }
    if (picking) {
        HomeAirportPicker(::close) { code ->
            if (active()) {
                model.setHome(code)
                back()
            }
        }
    } else {
        SettingsScreen(model, ::close) { if (active()) chooseHome() }
    }
}
