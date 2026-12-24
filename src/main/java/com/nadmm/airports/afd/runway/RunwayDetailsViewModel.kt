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

package com.nadmm.airports.afd.runway

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

internal sealed interface RunwayState {
    data object Loading : RunwayState
    data object Unavailable : RunwayState
}

/** Keep the decoded runway on rotation and while its ILS screen is open. */
internal class RunwayDetailsViewModel : ViewModel() {
    private val page = MutableStateFlow<RunwayState>(RunwayState.Loading)
    val state = page.asStateFlow()

    // The view owns the database request. Never retain its activity when a query is cancelled.
    suspend fun load(query: () -> RunwayDetails?) {
        if (page.value is RunwayDetails) return
        page.value = RunwayState.Loading
        page.value = try {
            withContext(Dispatchers.IO) { query() } ?: RunwayState.Unavailable
        } catch (_: SQLiteException) {
            RunwayState.Unavailable
        }
    }
}
