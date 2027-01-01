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

package com.nadmm.airports

import androidx.annotation.MainThread
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import com.nadmm.airports.settings.HomeScreen
import com.nadmm.airports.ui.navigation.DrawerDestination
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async

internal enum class AppRoute : NavKey {
    DISCLAIMER, STORAGE, SETUP,
    AIRPORTS, WEATHER, OBSTACLES, TFRS, LIBRARY, CHARTS, SCRATCH_PAD, CLOCKS, E6B, CHECKLISTS;

    val isMain get() = this != DISCLAIMER && this != STORAGE && this != SETUP
}

/** One replaceable root. Each main entry owns its own stack of temporary visits. */
internal class AppNavigationViewModel(private val saved: SavedStateHandle) : ViewModel() {
    var current by mutableStateOf(saved.get<AppRoute>("root"))
        private set
    var checking by mutableStateOf(current == null)
        private set
    private var check: Deferred<Boolean?>? = null

    @MainThread
    fun switch(from: DrawerDestination, to: DrawerDestination) {
        val next = to.route ?: return
        if (current == null || current != from.route || current == next) return
        replace(next)
    }

    @MainThread
    fun recover(storageAvailable: Boolean) {
        if (current?.isMain == true) replace(if (storageAvailable) AppRoute.SETUP else AppRoute.STORAGE)
    }

    @MainThread
    fun retry(from: AppRoute) {
        if (current != from || from.isMain || checking) return
        // Keep the current page visible while checking. A recreated process must repeat the check.
        saved.remove<AppRoute>("root")
        checking = true
    }

    private fun replace(route: AppRoute) {
        saved["root"] = route
        current = route
    }

    @MainThread
    suspend fun checkDatabases(read: () -> Boolean?): Boolean? {
        val result = check ?: viewModelScope.async(Dispatchers.IO) { read() }.also { check = it }
        return result.await()
    }

    @MainThread
    fun takeDestination(agreed: Boolean, installed: Boolean?, home: HomeScreen): AppRoute? {
        if (!checking) return null
        checking = false
        check = null
        return when {
            !agreed -> AppRoute.DISCLAIMER
            installed == null -> AppRoute.STORAGE
            !installed -> AppRoute.SETUP
            home == HomeScreen.AIRPORTS -> AppRoute.AIRPORTS
            else -> AppRoute.WEATHER
        }.also(::replace)
    }
}
