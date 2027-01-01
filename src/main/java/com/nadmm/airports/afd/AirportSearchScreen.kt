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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.data.RecentSearches
import com.nadmm.airports.ui.FacilityList
import com.nadmm.airports.ui.FacilitySearch
import com.nadmm.airports.ui.FacilitySearchEmptyState
import com.nadmm.airports.ui.FavoriteButton
import com.nadmm.airports.ui.rememberFavoriteFeedback

@Composable
internal fun AirportSearchScreen(
    model: AirportsViewModel, back: () -> Unit, open: (String) -> Unit,
    switching: @Composable (() -> Unit)? = null,
) {
    val focus = LocalFocusManager.current
    fun select(airport: AirportListDataModel) {
        focus.clearFocus()
        model.history.add(RecentSearches.Entry(airport.name, airport.location, airport.siteNumber, airport.code))
        open(airport.siteNumber)
    }

    FacilitySearch(
        placeholder = if (switching == null) stringResource(R.string.search_hint) else "Switch airport",
        splitWhenShort = true,
        pinned = { switching?.invoke() },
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
            current.message != null -> FacilitySearchEmptyState(current.message) { model.searchFor(term, submitted) }
            results == null || ids == null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            results.total == 0 -> FacilitySearchEmptyState("No airports found for “$term”.")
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
internal fun ActivityBase.CurrentAirport(airport: AirportDetailsViewModel, picker: AirportRoute.SwitchAirport) {
    val destination = when (val page = picker.returnTo) {
        is AirportRoute.Communications -> if (page.contacts) "Contacts" else "Frequencies"
        is AirportRoute.Charts -> page.layer.title
        is AirportRoute.Obstacles -> "Nearby Obstacles"
        is AirportRoute.Notams -> stringResource(R.string.notams)
        is AirportRoute.NearbyTfrs -> "Nearby TFRs"
        is AirportRoute.NearbyWeather -> "Nearby Weather"
        AirportRoute.Procedures -> stringResource(R.string.instrument_procedures)
        null -> null
    }
    val current = airport.current?.overview?.airport
    if (current != null) {
        CurrentAirportHeading(current, destination)
    } else {
        // A child or the picker itself may be restored before Details. Read just the identity.
        AirportRecordPage(picker.site, airport.catalog::identity) { result, _ ->
            result.data?.let { CurrentAirportHeading(it, destination) }
            if (!result.loading && result.data == null) Text("Airport unavailable", Modifier.padding(horizontal = 20.dp))
        }
    }
}

@Composable
private fun CurrentAirportHeading(airport: AirportListDataModel, destination: String?) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        // A landscape keyboard can leave a single line beneath the field. Keep the ID visible.
        val label = MaterialTheme.typography.labelLarge
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        val scale = LocalDensity.current.fontScale
        if (maxHeight < 76.dp * scale) {
            val prefix = if (maxWidth < 220.dp * scale) "Current" else "Current airport"
            // Split the field's 8 dp bottom gap between the field and the keyboard.
            Row(Modifier.offset(y = (-4).dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(prefix, Modifier.alignByBaseline(), style = label, color = color, maxLines = 1)
                AirportIdentifier(airport, Modifier.alignByBaseline(), style = label)
                Text(
                    destination ?: airport.name, Modifier.alignByBaseline(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = label, color = color,
                )
            }
        } else {
            Column(Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                Text(listOfNotNull("Current airport", destination).joinToString(" · "), style = label, color = color)
                AirportName(airport, compact = true)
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
    BoxWithConstraints {
        val short = maxHeight < 150.dp * LocalDensity.current.fontScale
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
                AirportSuggestion(airport, { open(airport) }, short = short) {
                    FavoriteButton(airport.code, airport.siteNumber in favorites) { setFavorite(airport, it) }
                }
            }
        }
    }
}

@Composable
internal fun AirportSuggestion(
    airport: AirportListDataModel, open: () -> Unit, short: Boolean = false, trailing: @Composable (() -> Unit)? = null,
) {
    val vertical = if (short) 0.dp else 8.dp
    ListItem(
        onClick = open,
        contentPadding = PaddingValues(
            start = 16.dp, end = if (trailing == null) 16.dp else 4.dp, top = vertical, bottom = vertical,
        ),
        supportingContent = if (short) null else ({ Text(airport.location) }),
        trailingContent = trailing,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AirportIdentifier(airport, Modifier.alignByBaseline())
            Text(airport.name, Modifier.alignByBaseline(), maxLines = if (short) 1 else 2, overflow = TextOverflow.Ellipsis)
            if (short) {
                Text(
                    airport.location, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}
