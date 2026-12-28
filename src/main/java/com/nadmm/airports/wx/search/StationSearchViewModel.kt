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

package com.nadmm.airports.wx.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.FavoriteActions
import com.nadmm.airports.data.FavoriteKind
import com.nadmm.airports.data.RecentSearches
import com.nadmm.airports.data.searchTerm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface StationSearchState {
    data object Loading : StationSearchState
    data object Unavailable : StationSearchState
    data class Results(val query: String, val stations: List<SearchStation>) : StationSearchState
}

internal class StationSearchViewModel(application: Application) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    private val repository = StationSearchRepository(db)
    val history = RecentSearches(application, RecentSearches.Source.WEATHER)
    val actions = FavoriteActions(db, viewModelScope, FavoriteKind.WEATHER)
    private val query = MutableStateFlow<String?>(null)
    private val results = MutableStateFlow<StationSearchState>(StationSearchState.Loading)
    val state = results.asStateFlow()

    init {
        load()
    }

    fun search(text: String?) {
        query.value = text?.searchTerm()
    }

    fun retry() {
        if (results.value == StationSearchState.Unavailable) load()
    }

    private fun load() {
        results.value = StationSearchState.Loading
        viewModelScope.launch {
            // Defer the catalog read until the first eligible query and reuse it across edits.
            query.filterNotNull().first()
            val catalog = repository.load()
            if (catalog == null) {
                results.value = StationSearchState.Unavailable
                return@launch
            }
            query.collectLatest { text ->
                if (text == null) return@collectLatest
                results.value = withContext(Dispatchers.Default) {
                    StationSearchState.Results(text, catalog.find(text))
                }
            }
        }
    }
}
