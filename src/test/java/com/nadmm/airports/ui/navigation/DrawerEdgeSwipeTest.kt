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

package com.nadmm.airports.ui.navigation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerEdgeSwipeTest {
    private val swipe = DrawerEdgeSwipe(width = 24f, slop = 8f)

    @Test
    fun leaveSystemGesturesAndTheRestOfThePageAlone() {
        for (start in listOf(-1f, 25f, 150f)) {
            swipe.begin(start)
            assertFalse(swipe.move(100f, 0f, consumed = false))
        }
        swipe.begin(4f)
        assertFalse(swipe.move(18f, 1f, consumed = false))
        assertTrue(swipe.move(25f, 2f, consumed = false))
        assertFalse(swipe.move(90f, 2f, consumed = false))
    }

    @Test
    fun verticalOrOutwardMovementCancelsTheWholeGesture() {
        swipe.begin(10f)
        assertFalse(swipe.move(3f, -10f, consumed = false))
        assertFalse(swipe.move(80f, -11f, consumed = false))
        swipe.begin(20f)
        assertFalse(swipe.move(-12f, 0f, consumed = false))
        assertFalse(swipe.move(80f, 0f, consumed = false))
    }

    @Test
    fun aMapPanStaysWithTheMapEvenAfterAnUnconsumedMove() {
        swipe.begin(0f)
        assertFalse(swipe.move(12f, 0f, consumed = true))
        assertFalse(swipe.move(50f, 0f, consumed = false))
    }

    @Test
    fun onlyAnUnscrolledPageAtItsBoundaryYieldsToTheDrawer() {
        swipe.begin(10f)
        assertFalse(swipe.move(12f, 1f, consumed = true))
        val unused = Offset(8f, 0f)
        assertEquals(Offset.Zero, swipe.onPostScroll(Offset.Zero, unused, NestedScrollSource.UserInput))
        assertTrue(swipe.move(26f, 0f, consumed = true))

        swipe.begin(10f)
        swipe.onPostScroll(Offset(10f, 0f), unused, NestedScrollSource.UserInput)
        assertFalse(swipe.move(30f, 0f, consumed = true))

        swipe.begin(10f)
        swipe.onPostScroll(Offset.Zero, unused, NestedScrollSource.SideEffect)
        assertFalse(swipe.move(40f, 0f, consumed = true))
    }
}
