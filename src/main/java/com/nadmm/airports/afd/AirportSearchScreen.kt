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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.data.RecentSearches
import com.nadmm.airports.ui.FacilityList
import com.nadmm.airports.ui.FacilitySearch
import com.nadmm.airports.ui.FavoriteButton
import com.nadmm.airports.ui.SearchMessage
import com.nadmm.airports.ui.rememberFavoriteFeedback

@Composable
internal fun AirportSearchScreen(model: AirportsViewModel, back: () -> Unit, open: (String) -> Unit) {
    val focus = LocalFocusManager.current
    fun select(airport: AirportListDataModel) {
        focus.clearFocus()
        model.history.add(RecentSearches.Entry(airport.name, airport.location, airport.siteNumber, airport.code))
        open(airport.siteNumber)
    }

    FacilitySearch(
        placeholder = stringResource(R.string.search_hint),
        hint = "Search by airport ID, name or city.",
        example = "Try KSJC, SJC or San Jose.",
        history = model.history,
        feedback = rememberFavoriteFeedback(model.actions),
        back = back,
        openRecent = open,
        onQuery = model::searchFor,
        voiceSearch = true,
    ) { term, submitted, submit ->
        val state by model.search.state.collectAsStateWithLifecycle()
        val favorites by model.favoriteIds.collectAsStateWithLifecycle()
        val ids = favorites
        val current = state
        val results = current.results
        when {
            current.request != AirportSearch(term, submitted) -> Unit
            current.message != null -> SearchMessage(current.message, retry = { model.searchFor(term, submitted) })
            results == null || ids == null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            results.total == 0 -> SearchMessage("No airports found for “$term”.")
            submitted -> key(term) {
                AirportList(results, rememberLazyListState(), ids, ::select, model::setFavorite, model.search)
            }
            else -> key(term) {
                AirportSuggestions(results.visible, ids, submit, ::select, model::setFavorite)
            }
        }
    }
}

@Composable
private fun AirportSuggestions(
    airports: List<AirportListDataModel>,
    favorites: Set<String>,
    submit: () -> Unit,
    open: (AirportListDataModel) -> Unit,
    setFavorite: (AirportListDataModel, Boolean) -> Unit,
) {
    FacilityList(rememberLazyListState()) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Suggestions", style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = submit) { Text("View full results") }
            }
        }
        items(airports, key = { it.siteNumber }) { airport ->
            AirportSuggestion(airport, { open(airport) }) {
                FavoriteButton(airport.code, airport.siteNumber in favorites) { setFavorite(airport, it) }
            }
        }
    }
}

@Composable
internal fun AirportSuggestion(
    airport: AirportListDataModel, open: () -> Unit, trailing: @Composable (() -> Unit)? = null,
) {
    ListItem(
        onClick = open,
        contentPadding = PaddingValues(start = 16.dp, end = if (trailing == null) 16.dp else 4.dp,
            top = 8.dp, bottom = 8.dp),
        supportingContent = { Text(airport.location) },
        trailingContent = trailing,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AirportIdentifier(airport, Modifier.alignByBaseline())
            Text(airport.name, Modifier.alignByBaseline(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}
