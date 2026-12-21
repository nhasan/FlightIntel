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

package com.nadmm.airports.datis

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager.Airports
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class DatisState(
    val feed: DatisFeed? = null,
    val loading: Boolean = true,
    val failed: Boolean = false,
) {
    fun completed(result: DatisFeed?) = DatisState(
        feed = result ?: feed,
        loading = false,
        failed = result == null,
    )
}

internal class DatisViewModel(application: Application, saved: SavedStateHandle) : AndroidViewModel(application) {
    val location = saved.get<String>(Airports.ICAO_CODE)
    private val mutableState = MutableStateFlow(DatisState())
    val state = mutableState.asStateFlow()

    init {
        load(force = false)
    }

    fun refresh() {
        if (!state.value.loading) load(force = true)
    }

    private fun load(force: Boolean) {
        if (location.isNullOrBlank()) {
            mutableState.value = DatisState(loading = false, failed = true)
            return
        }
        mutableState.value = state.value.copy(loading = true)
        viewModelScope.launch {
            val result = DatisRepository.load(getApplication(), location, force)
            mutableState.value = state.value.completed(result)
        }
    }
}
