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

package com.nadmm.airports.afd.navaid

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.afd.airportSummary
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.ui.map.FacilityMapState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class NavaidPage<T>(val data: T? = null, val loading: Boolean = true)

internal class NearbyNavaidsViewModel : NavaidViewModel<NearbyNavaids>() {
    val map = FacilityMapState()
}

internal open class NavaidViewModel<T : Any> : ViewModel() {
    private val page = MutableStateFlow(NavaidPage<T>())
    val state = page.asStateFlow()

    suspend fun load(query: () -> T?) {
        page.value = NavaidPage()
        val result = try {
            withContext(Dispatchers.IO) { query() }
        } catch (_: SQLiteException) {
            null
        }
        page.value = NavaidPage(result, loading = false)
    }
}

/** Keep database access scoped to the fragment view. Retain only the loaded records on rotation. */
internal fun <T : Any> FragmentBase.requestNavaids(model: NavaidViewModel<T>, query: NavaidRepository.() -> T?) {
    val site = arguments?.getString(Airports.SITE_NUMBER).orEmpty()
    viewLifecycleOwner.lifecycleScope.launch {
        model.load {
            val overview = getAirportDetails(site)?.use { it.airportSummary() } ?: return@load null
            if (overview.airport.latitude == null || overview.airport.longitude == null) return@load null
            NavaidRepository(getDatabase(DB_FADDS), overview).query()
        }
    }
}
