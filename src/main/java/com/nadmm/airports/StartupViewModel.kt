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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.settings.HomeScreen
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async

internal enum class LaunchDestination { DISCLAIMER, STORAGE, DOWNLOADS, AIRPORTS, WEATHER }

/** Retain the local check only for this launch, including across configuration changes. */
internal class StartupViewModel : ViewModel() {
    private var check: Deferred<Boolean?>? = null
    private var dispatched = false

    @MainThread
    suspend fun checkDatabases(read: () -> Boolean?): Boolean? {
        val result = check ?: viewModelScope.async(Dispatchers.IO) { read() }.also { check = it }
        return result.await()
    }

    @MainThread
    fun takeDestination(agreed: Boolean, installed: Boolean?, home: HomeScreen): LaunchDestination? {
        if (dispatched) return null
        dispatched = true
        return when {
            !agreed -> LaunchDestination.DISCLAIMER
            installed == null -> LaunchDestination.STORAGE
            !installed -> LaunchDestination.DOWNLOADS
            home == HomeScreen.AIRPORTS -> LaunchDestination.AIRPORTS
            else -> LaunchDestination.WEATHER
        }
    }
}
