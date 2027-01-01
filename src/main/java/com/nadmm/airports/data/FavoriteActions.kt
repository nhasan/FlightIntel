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

package com.nadmm.airports.data

import android.database.sqlite.SQLiteException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class FavoriteKind(val label: String) { AIRPORT("favorites"), WEATHER("weather favorites") }

/** Airport site numbers and displayed codes are different. Always retry the original database operation. */
internal data class FavoriteChange(val id: String, val code: String, val favorite: Boolean) {
    fun followUp(success: Boolean, allowUndo: Boolean) = when {
        !success -> this
        !favorite && allowUndo -> copy(favorite = true)
        else -> null
    }
}

internal data class FavoriteResult(val change: FavoriteChange, val success: Boolean)

internal class FavoriteActions(
    private val db: DatabaseManager, private val scope: CoroutineScope,
    val kind: FavoriteKind, val allowUndo: Boolean = true,
) {
    val favoriteIds by lazy {
        val ids = if (kind == FavoriteKind.AIRPORT) db.favoriteAirportIds else db.favoriteWxIds
        ids.stateIn(scope, SharingStarted.Eagerly, null)
    }
    private val results = MutableSharedFlow<FavoriteResult>()
    val changes = results.asSharedFlow()

    fun setFavorite(id: String, favorite: Boolean, code: String = id) = apply(FavoriteChange(id, code, favorite))

    fun apply(change: FavoriteChange) {
        scope.launch {
            val success = withContext(Dispatchers.IO) {
                val id = change.id
                try {
                    when (kind) {
                        FavoriteKind.AIRPORT -> if (change.favorite) db.addToFavoriteAirports(id)
                            else db.removeFromFavoriteAirports(id) || !db.isFavoriteAirport(id)
                        FavoriteKind.WEATHER -> if (change.favorite) db.addToFavoriteWx(id)
                            else db.removeFromFavoriteWx(id) || !db.isFavoriteWx(id)
                    }
                } catch (_: SQLiteException) {
                    false
                }
            }
            results.emit(FavoriteResult(change, success))
        }
    }
}
