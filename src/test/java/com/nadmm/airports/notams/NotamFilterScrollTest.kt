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

package com.nadmm.airports.notams

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotamFilterScrollTest {
    private val scroll = NotamFilterScroll(revealPx = 24f, hidePx = 36f)

    private fun move(dy: Float) {
        val consumed = scroll.onPostScroll(Offset(0f, dy), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(Offset.Zero, consumed)
    }

    @Test
    fun smallReversalsCancelInsteadOfToggling() {
        move(-500f)
        move(20f)
        repeat(20) {
            move(-5f)
            move(5f)
            assertFalse(scroll.revealed)
        }
        move(4f)
        assertTrue(scroll.revealed)
        move(-35f)
        assertTrue(scroll.revealed)
        move(-1f)
        assertFalse(scroll.revealed)
    }

    @Test
    fun longSwipesDoNotDelayTheNextReversal() {
        move(500f)
        move(400f)
        move(-36f)
        assertFalse(scroll.revealed)
        move(24f)
        assertTrue(scroll.revealed)
    }

    @Test
    fun horizontalScrollingAndOverscrollDoNotCount() {
        scroll.onPostScroll(Offset(100f, 0f), Offset(0f, 200f), NestedScrollSource.UserInput)
        assertFalse(scroll.revealed)
        move(24f)
        scroll.onPostScroll(Offset(-100f, 0f), Offset(0f, -200f), NestedScrollSource.SideEffect)
        assertTrue(scroll.revealed)
    }

    @Test
    fun returningToTopResetsBothVisibilityAndTravel() {
        move(24f)
        move(-20f)
        scroll.resetAtTop()
        assertFalse(scroll.revealed)
        move(10f)
        scroll.resetAtTop()
        move(14f)
        assertFalse(scroll.revealed)
    }
}
