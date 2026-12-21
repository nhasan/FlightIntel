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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterBarScrollTest {
    private val scroll = FilterBarScroll(revealPx = 24f, hidePx = 36f)

    private fun move(dy: Float) {
        val consumed = scroll.onPostScroll(Offset(0f, dy), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(Offset.Zero, consumed)
    }

    @Test
    fun leadingControlsSettleTogetherAfterAShortSwipe() {
        assertNull(scroll.leadingBarTarget(0, 0))
        assertEquals(0, scroll.leadingBarTarget(0, 35))
        assertEquals(1, scroll.leadingBarTarget(0, 36))
        assertEquals(1, scroll.leadingBarTarget(0, 70))
        assertNull(scroll.leadingBarTarget(1, 30))
    }

    @Test
    fun onlyListsThatOverflowByLessThanTheBarNeedExtraSpace() {
        assertEquals(0, extraFilterBarScroll(barHeight = 96, overflow = -30))
        assertEquals(0, extraFilterBarScroll(barHeight = 96, overflow = 0))
        assertEquals(95, extraFilterBarScroll(barHeight = 96, overflow = 1))
        assertEquals(10, extraFilterBarScroll(barHeight = 96, overflow = 86))
        assertEquals(0, extraFilterBarScroll(barHeight = 96, overflow = 96))
        assertEquals(0, extraFilterBarScroll(barHeight = 48, overflow = 86))
    }

    @Test
    fun downwardSwipeRestoresTheFirstRowWithoutMovingDeeperRows() {
        move(24f)
        assertEquals(0, scroll.leadingBarTarget(0, 60))
        assertNull(scroll.leadingBarTarget(2, 60))
        move(-35f)
        assertEquals(0, scroll.leadingBarTarget(0, 95))
        move(-1f)
        assertEquals(1, scroll.leadingBarTarget(0, 96))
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
