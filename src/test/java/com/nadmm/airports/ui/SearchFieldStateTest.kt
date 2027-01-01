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

import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFieldStateTest {
    private fun restore(search: SearchFieldState): SearchFieldState = with(SearchFieldState.saver) {
        val saved = SaverScope { true }.save(search)
        if (saved == null) SearchFieldState() else checkNotNull(restore(saved))
    }

    @Test fun clearedAndClosedSearchesRestoreDifferently() {
        val search = SearchFieldState()
        assertNull(search.query)
        search.open()
        search.field.setTextAndPlaceCursorAtEnd("RWY")
        search.field.clearText()
        val empty = restore(search)
        assertTrue(empty.open)
        assertEquals("", empty.query)
        assertFalse(empty.field.undoState.canUndo)
        empty.field.setTextAndPlaceCursorAtEnd("ILS")
        empty.close()
        assertFalse(restore(empty).open)
        empty.open()
        assertEquals("", empty.query)
        assertFalse(empty.field.undoState.canUndo)
        assertFalse(empty.field.undoState.canRedo)
    }

    @Test fun rotationPreservesTheExactQueryAndSelection() {
        val search = SearchFieldState()
        search.open()
        search.field.setTextAndPlaceCursorAtEnd("  San Francisco ")
        search.field.edit { selection = TextRange(5, 2) }
        val restored = restore(search)
        assertTrue(restored.open)
        assertEquals("  San Francisco ", restored.query)
        assertEquals(TextRange(5, 2), restored.field.selection)
    }
}
