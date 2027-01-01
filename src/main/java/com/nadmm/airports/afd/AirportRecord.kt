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

package com.nadmm.airports.afd

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseUnavailableException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class AirportResult<T : Any>(
    val data: T? = null, val loading: Boolean = true, val missingDatabase: Boolean = false,
    val revision: Long = 0L,
)

/** Keep a pending or completed lookup for this destination. Superseded reads cannot publish. */
internal class AirportRecord<K : Any, T : Any>(private val scope: CoroutineScope) {
    private val result = MutableStateFlow(AirportResult<T>())
    val state = result.asStateFlow()
    private var key: Pair<K, Long>? = null
    private var pending: Job? = null

    fun load(request: K, revision: Long = 0L, query: () -> T?) {
        val next = request to revision
        if (key == next && (result.value.loading || result.value.data != null)) return
        key = next
        pending?.cancel()
        result.value = result.value.copy(loading = true, missingDatabase = false)
        pending = scope.launch {
            result.value = withContext(Dispatchers.IO) {
                try {
                    AirportResult(query(), loading = false, revision = revision)
                } catch (_: DatabaseUnavailableException) {
                    // Only the foreground destination may redirect to storage recovery or Downloads.
                    AirportResult(loading = false, missingDatabase = true)
                } catch (_: SQLiteException) {
                    AirportResult(loading = false)
                }
            }
        }
    }
}

/** Navigation gives each child entry an independent store, including two ends of the same runway. */
internal class AirportRecordViewModel<K : Any, T : Any> : ViewModel() {
    val record = AirportRecord<K, T>(viewModelScope)
}
