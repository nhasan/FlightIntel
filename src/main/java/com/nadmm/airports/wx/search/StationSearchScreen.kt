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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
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
import com.nadmm.airports.wx.rememberStationSnackbar
import com.nadmm.airports.wx.weatherSubtitle

@Composable
internal fun StationSearchScreen(
    model: StationSearchViewModel, back: () -> Unit, open: (String) -> Unit, nearby: (SearchStation) -> Unit,
) {
    val focus = LocalFocusManager.current
    fun select(station: SearchStation) {
        focus.clearFocus()
        model.history.add(RecentSearches.Entry(station.name, station.subtitle, station.id, station.id))
    }

    FacilitySearch(
        placeholder = stringResource(R.string.search_weather_stations),
        hint = "Search by station ID, airport name or city.",
        example = "Try KTTN, TTN or Trenton.",
        history = model.history,
        snackbar = rememberStationSnackbar(model.actions),
        back = back,
        openRecent = open,
        onQuery = { term, _ -> model.search(term) },
    ) { term, _, _ ->
        val state by model.state.collectAsStateWithLifecycle()
        val favorites by model.actions.favoriteIds.collectAsStateWithLifecycle()
        val current = state
        val ids = favorites
        when {
            current is StationSearchState.Unavailable -> SearchMessage(
                "Weather station data is unavailable.", retry = model::retry,
            )
            current !is StationSearchState.Results || ids == null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            current.query != term -> Unit
            current.stations.isEmpty() -> SearchMessage("No matching weather stations.")
            else -> key(term) {
                FacilityList(rememberLazyListState()) {
                    item {
                        Text(
                            weatherSubtitle(current.stations.size, null, null),
                            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(current.stations, key = { it.id }) { station ->
                        StationResult(
                            station, station.id in ids,
                            favorite = { model.actions.setFavorite(station.id, it) },
                            open = { select(station); open(station.id) },
                            nearby = { select(station); nearby(station) },
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StationResult(
    station: SearchStation, selected: Boolean, favorite: (Boolean) -> Unit, open: () -> Unit, nearby: () -> Unit,
) {
    ListItem(
        onClick = open,
        contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        supportingContent = if (station.subtitle.isNotEmpty()) {
            { Text(station.subtitle) }
        } else null,
        trailingContent = {
            Row {
                if (station.latitude != null && station.longitude != null) {
                    IconButton(onClick = nearby) {
                        Icon(painterResource(R.drawable.ic_outline_map_24), "Weather near ${station.id}")
                    }
                }
                FavoriteButton(station.id, selected, favorite)
            }
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Text(station.id, style = MaterialTheme.typography.titleMedium)
            Text(station.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
