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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ui.FacilityList
import com.nadmm.airports.ui.FacilitySearch
import com.nadmm.airports.ui.SearchMessage

@Composable
internal fun AirportPicker(
    hint: String, back: () -> Unit, onTest: (() -> Unit)? = null,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    pinned: @Composable () -> Unit = {},
    trailing: (@Composable (AirportListDataModel) -> Unit)? = null,
    choose: (AirportListDataModel) -> Unit,
) {
    val model: AirportsViewModel = viewModel()
    val focus = LocalFocusManager.current

    // Even an IME submission stays in the compact, offline picker, with no recent searches.
    FacilitySearch(
        placeholder = "Search airports",
        hint = hint,
        example = "Search by FAA or ICAO identifier, airport name or city.",
        snackbar = snackbar,
        pinned = pinned,
        back = back,
        onQuery = { term, _ -> model.searchFor(term, submitted = false) },
    ) { term, _, _ ->
        val state by model.search.state.collectAsStateWithLifecycle()
        val page = state
        val results = page.results
        val test = onTest != null && term.equals("TEST", ignoreCase = true)
        when {
            page.request != AirportSearch(term, submitted = false) -> Unit
            !test && page.message != null ->
                SearchMessage(page.message, retry = { model.searchFor(term, submitted = false) })
            !test && results == null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            !test && results?.total == 0 -> SearchMessage("No airports found for “$term”.")
            else -> key(term) {
                FacilityList(rememberLazyListState()) {
                    // Keep the existing opt-in code available only for an exact match.
                    if (test) item {
                        ListItem(onClick = { focus.clearFocus(); onTest() }, supportingContent = { Text("Test messages") }) {
                            Text("Use TEST")
                        }
                    }
                    items(results?.visible.orEmpty(), key = { it.siteNumber }) { airport ->
                        AirportSuggestion(
                            airport, { focus.clearFocus(); choose(airport) },
                            trailing = if (trailing == null) null else ({ trailing(airport) }),
                        )
                    }
                }
            }
        }
    }
}
