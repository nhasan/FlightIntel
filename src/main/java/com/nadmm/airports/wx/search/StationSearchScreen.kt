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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.ui.FacilityList
import com.nadmm.airports.ui.FavoriteButton
import com.nadmm.airports.wx.rememberStationSnackbar
import com.nadmm.airports.wx.weatherSubtitle
import kotlinx.coroutines.flow.drop

@Composable
internal fun StationSearchScreen(
    model: StationSearchViewModel, back: () -> Unit, open: (String) -> Unit, nearby: (SearchStation) -> Unit,
) {
    val field = rememberTextFieldState()
    val state by model.state.collectAsStateWithLifecycle()
    val favorites by model.actions.favoriteIds.collectAsStateWithLifecycle()
    val snackbar = rememberStationSnackbar(model.actions)
    val focus = LocalFocusManager.current
    LaunchedEffect(field, model) {
        snapshotFlow { field.text.toString() }.collect(model::search)
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = { StationSearchField(field, back) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            val current = state
            val ids = favorites
            when {
                current is StationSearchState.Unavailable -> SearchMessage(
                    "Weather station data is unavailable.", retry = model::retry,
                )
                field.text.isBlank() -> SearchMessage("Search by station ID, airport name or city.",
                    "Try KTTN, TTN or Trenton.")
                current !is StationSearchState.Results || ids == null ->
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                current.query != field.text.toString() -> Unit
                current.stations.isEmpty() -> SearchMessage("No matching weather stations.")
                else -> key(current.query) {
                    FacilityList(rememberLazyListState(), selected = true) {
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
                                open = {
                                    focus.clearFocus()
                                    open(station.id)
                                },
                                nearby = {
                                    focus.clearFocus()
                                    nearby(station)
                                },
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StationSearchField(field: TextFieldState, back: () -> Unit) {
    val requester = remember { FocusRequester() }
    var showKeyboardOnFocus by rememberSaveable { mutableStateOf(true) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val inputMode = LocalInputModeManager.current
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val background = MaterialTheme.colorScheme.surfaceContainerHigh
    TextField(
        state = field,
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 12.dp, vertical = 8.dp).focusRequester(requester),
        placeholder = { Text(stringResource(R.string.search_weather_stations), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = {
            IconButton(onClick = back) { Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Back") }
        },
        trailingIcon = if (field.text.isNotEmpty()) {
            {
                IconButton(onClick = {
                    field.clearText()
                    showKeyboardOnFocus = true
                    requester.requestFocus()
                    keyboard?.show()
                }) { Icon(painterResource(R.drawable.ic_cancel_24), "Clear search") }
            }
        } else null,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false, imeAction = ImeAction.Search, showKeyboardOnFocus = showKeyboardOnFocus,
        ),
        onKeyboardAction = {
            showKeyboardOnFocus = false
            if (inputMode.inputMode == InputMode.Keyboard) focus.moveFocus(FocusDirection.Down)
            keyboard?.hide()
        },
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = background, unfocusedContainerColor = background,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
    LaunchedEffect(requester, ime, density) {
        if (showKeyboardOnFocus) requester.requestFocus()
        // Remember dismissal by Back too. Restoring focus on rotation must not reopen the IME.
        snapshotFlow { ime.getBottom(density) > 0 }.drop(1).collect { visible ->
            if (!visible) showKeyboardOnFocus = false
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

@Composable
private fun SearchMessage(title: String, hint: String? = null, retry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (retry != null) Button(onClick = retry) { Text("Retry") }
    }
}
