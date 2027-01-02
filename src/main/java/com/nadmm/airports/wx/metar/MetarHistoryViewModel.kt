/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.wx.metar

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class HistoryState(
    val history: MetarHistory? = null,
    val refreshing: Boolean = false,
    val failed: Boolean = false,
)

/** One request per station entry. History must never publish to WeatherSession.observations. */
internal class MetarHistoryViewModel(application: Application, id: String) : AndroidViewModel(application) {
    private val loader = HistoryLoader(
        cached = { MetarHistoryRepository.cached(application, id) },
        refresh = { MetarHistoryRepository.refresh(application, id) },
    )
    val state = loader.state

    fun load(force: Boolean = false) {
        viewModelScope.launch { loader.load(force) }
    }
}

internal class HistoryLoader(
    private val cached: suspend () -> MetarHistory?,
    private val refresh: suspend () -> MetarHistory,
) {
    private val mutableState = MutableStateFlow(HistoryState())
    val state = mutableState.asStateFlow()

    suspend fun load(force: Boolean, now: Long = System.currentTimeMillis()) {
        val previous = state.value
        if (previous.refreshing) return
        val loading = previous.copy(refreshing = true, failed = false)
        if (!mutableState.compareAndSet(previous, loading)) return
        try {
            val saved = previous.history ?: cached()
            if (!force && !previous.failed && saved != null && now - saved.fetched in 0 until MetarRepository.maxAge) {
                mutableState.value = HistoryState(saved)
                return
            }
            mutableState.value = loading.copy(history = saved)
            mutableState.value = HistoryState(refresh())
        } catch (_: IOException) {
            mutableState.value = HistoryState(state.value.history, failed = true)
        } catch (cancelled: CancellationException) {
            mutableState.value = state.value.copy(refreshing = false)
            throw cancelled
        }
    }
}
