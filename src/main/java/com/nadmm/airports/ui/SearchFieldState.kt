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

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.flow.drop

/** A closed search has no query. An open, empty field still shows all results. */
internal class SearchFieldState(restored: TextFieldState? = null) {
    val field = restored ?: TextFieldState()
    var open by mutableStateOf(restored != null)
        private set
    val query get() = if (open) field.text.toString() else null

    fun open() {
        open = true
    }

    fun close() {
        open = false
        field.clearText()
        field.undoState.clearHistory()
    }

    /** Restoring a page or moving the cursor must not scroll results or dismiss a map selection. */
    @Composable
    fun OnQueryChange(onChange: () -> Unit) {
        val latest by rememberUpdatedState(onChange)
        LaunchedEffect(this) {
            snapshotFlow { query.orEmpty() }.drop(1).collect { latest() }
        }
    }

    companion object {
        // Save the current query and selection only. Deleted pastes can be large.
        val saver = listSaver<SearchFieldState, Any>(
            save = { search ->
                val selection = search.field.selection
                search.query?.let { listOf(it, selection.start, selection.end) }.orEmpty()
            },
            restore = { values ->
                val selection = TextRange(values[1] as Int, values[2] as Int)
                SearchFieldState(TextFieldState(values[0] as String, selection))
            },
        )
    }
}

@Composable
internal fun rememberSearchField() = rememberSaveable(saver = SearchFieldState.saver) { SearchFieldState() }
