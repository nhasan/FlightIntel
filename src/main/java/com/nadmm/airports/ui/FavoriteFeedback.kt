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

package com.nadmm.airports.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.nadmm.airports.data.FavoriteActions

@Composable
internal fun rememberFavoriteFeedback(actions: FavoriteActions): Feedback {
    val feedback = rememberFeedback()
    FavoriteFeedback(actions, feedback)
    return feedback
}

@Composable
internal fun FavoriteFeedback(actions: FavoriteActions, feedback: Feedback) {
    LaunchedEffect(actions, feedback) {
        actions.changes.collect { result ->
            (val change, val success) = result
            val target = actions.kind to change.id
            val next = change.followUp(success, actions.allowUndo)
            val favorites = actions.kind.label
            when {
                next == null -> feedback.dismissTarget(target)
                success -> feedback.offer("${change.code} removed from $favorites", "Undo", target) { actions.apply(next) }
                else -> {
                    val operation = if (change.favorite) "add ${change.code} to" else "remove ${change.code} from"
                    feedback.offer("Couldn’t $operation $favorites", "Retry", target) { actions.apply(next) }
                }
            }
        }
    }
}
