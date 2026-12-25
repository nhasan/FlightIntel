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

package com.nadmm.airports.wx

import android.database.sqlite.SQLiteException
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.nadmm.airports.data.DatabaseManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class WeatherNotice(val message: String, val removedId: String? = null)

/** Search, station cards and map popups all edit the same weather favorites. */
internal class StationActions(private val db: DatabaseManager, private val scope: CoroutineScope) {
    private val notices = Channel<WeatherNotice>(Channel.CONFLATED)
    val messages = notices.receiveAsFlow()
    val favoriteIds by lazy { db.favoriteWxIds.stateIn(scope, SharingStarted.Eagerly, null) }

    fun dialUnavailable() {
        notices.trySend(WeatherNotice("No phone app available."))
    }

    fun setFavorite(id: String, favorite: Boolean) {
        scope.launch {
            val success = db.setStationFavorite(id, favorite)
            if (!success) notices.send(WeatherNotice("Couldn’t update weather favorites."))
            else if (!favorite) notices.send(WeatherNotice("$id removed from weather favorites", id))
        }
    }
}

internal suspend fun DatabaseManager.setStationFavorite(id: String, favorite: Boolean) = withContext(Dispatchers.IO) {
    try {
        if (favorite) addToFavoriteWx(id) else removeFromFavoriteWx(id)
    } catch (_: SQLiteException) {
        false
    }
}

@Composable
internal fun rememberStationSnackbar(actions: StationActions): SnackbarHostState {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(actions) {
        actions.messages.collectLatest { notice ->
            val result = snackbar.showSnackbar(
                notice.message, actionLabel = notice.removedId?.let { "Undo" },
                duration = if (notice.removedId != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                notice.removedId?.let { actions.setFavorite(it, true) }
            }
        }
    }
    return snackbar
}
