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

package com.nadmm.airports.settings

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.afd.AirportsCursorHelper
import com.nadmm.airports.afd.airportRows
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class SettingsState(
    val values: SettingsValues,
    val airport: AirportListDataModel? = null,
    val resolving: Boolean = false,
)

internal class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = FlightSettings(application.flightPreferences)
    private val current = MutableStateFlow(SettingsState(store.read()))
    val state = current.asStateFlow()

    init {
        resolveHome()
    }

    fun change(write: FlightSettings.() -> Unit) {
        val previous = current.value
        store.write()
        current.value = previous.copy(values = store.read())
        if (previous.values.homeAirport != current.value.values.homeAirport) resolveHome()
    }

    // Resolve both legacy FAA and ICAO codes without rewriting the user's selection.
    private fun resolveHome() {
        val code = current.value.values.homeAirport
        val lookup = code.isNotEmpty() && code != "TEST"
        current.value = current.value.copy(airport = null, resolving = lookup)
        if (!lookup) return
        viewModelScope.launch {
            val airport = withContext(Dispatchers.IO) {
                try {
                    val db = DatabaseManager.instance(getApplication()).getDatabase(DatabaseManager.DB_FADDS)
                    AirportsCursorHelper.query(
                        db, "${Airports.ICAO_CODE} = ? OR ${Airports.FAA_CODE} = ?", arrayOf(code, code),
                    ).airportRows().firstOrNull()
                } catch (_: SQLiteException) {
                    null
                }
            }
            if (current.value.values.homeAirport == code) {
                current.value = current.value.copy(airport = airport, resolving = false)
            }
        }
    }
}
