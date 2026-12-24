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

package com.nadmm.airports.afd.ils

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

internal sealed interface IlsState {
    data object Loading : IlsState
    data object Unavailable : IlsState
}

internal class IlsDetailsViewModel : ViewModel() {
    private val page = MutableStateFlow<IlsState>(IlsState.Loading)
    val state = page.asStateFlow()

    // Only retain decoded records. A cancelled view's database request must not hold its activity.
    suspend fun load(query: () -> IlsDetails?) {
        if (page.value is IlsDetails) return
        page.value = IlsState.Loading
        page.value = try {
            withContext(Dispatchers.IO) { query() } ?: IlsState.Unavailable
        } catch (_: SQLiteException) {
            IlsState.Unavailable
        }
    }
}
