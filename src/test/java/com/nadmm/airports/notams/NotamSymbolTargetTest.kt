/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import androidx.compose.ui.geometry.Rect
import com.nadmm.airports.ui.map.obstacleLabelLeft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotamSymbolTargetTest {
    private var opened = 0
    private val target = NotamSymbolTarget(density = 2f) { opened++ }

    @Test fun nearAirportMovesObstacleHeightToTheOtherSideAndDistanceBelowBothSymbols() {
        val safe = Rect(0f, 0f, 400f, 500f)
        val buttons = Rect(340f, 250f, 400f, 450f)
        val occupied = mutableListOf(Rect(211f, 191f, 229f, 209f), Rect(155f, 175f, 175f, 206f))
        val left = obstacleLabelLeft(165f, 15f, 80f, 180f, 198f, safe, buttons, occupied)
        assertEquals(70f, left)
        occupied += Rect(70f, 180f, 150f, 198f)
        val name = notamReferenceLabel(220f, 200f, 30f, 16f, 1f, false, safe, buttons, occupied)
        assertEquals(Rect(205f, 174f, 235f, 190f), name)
        occupied += checkNotNull(name)
        val distance = notamReferenceLabel(192f, 200f, 64f, 16f, 1f, true, safe, buttons, occupied)
        assertEquals(Rect(160f, 210f, 224f, 226f), distance)
        occupied += checkNotNull(distance)
        assertNull(notamReferenceLabel(192f, 200f, 64f, 16f, 1f, true, safe, buttons, occupied))
        assertEquals(Rect(160f, 210f, 224f, 226f),
            notamReferenceLabel(192f, 192f, 64f, 16f, 1f, true, safe, buttons, occupied.dropLast(1)))
    }

    @Test
    fun onlyConfirmedHitsInsideTheDrawnPointTargetOpenTheSheet() {
        assertFalse(target.tap(0f, 0f))
        target.place(100f, 200f)
        assertTrue(target.tap(100f, 200f))
        assertTrue(target.tap(52f, 200f))
        assertTrue(target.tap(100f, 248f))
        assertFalse(target.tap(149f, 200f))
        assertFalse(target.tap(100f, 151f))
        assertEquals(3, opened)
    }

    @Test
    fun panningMovesTheObstacleAndItsHeightLabelTogether() {
        target.place(80f, 100f, Rect(110f, 85f, 262f, 115f))
        assertTrue(target.tap(80f, 68f))
        assertTrue(target.tap(250f, 100f))
        assertFalse(target.tap(263f, 100f))

        // After a pan the label fits only on the left.
        target.place(500f, 190f, Rect(318f, 175f, 470f, 205f))
        assertFalse(target.tap(250f, 100f))
        assertFalse(target.tap(80f, 100f))
        assertTrue(target.tap(321f, 190f))
        assertTrue(target.tap(500f, 222f))
        assertFalse(target.tap(321f, 239f))
        assertFalse(target.tap(555f, 190f))

        // The next frame hides the label. Only the 48 dp symbol target remains.
        target.place(500f, 190f)
        assertFalse(target.tap(321f, 190f))
        assertTrue(target.tap(500f, 190f))
        assertEquals(5, opened)
    }
}
