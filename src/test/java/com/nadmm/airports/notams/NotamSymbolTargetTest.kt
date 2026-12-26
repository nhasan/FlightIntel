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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotamSymbolTargetTest {
    private var opened = 0
    private val target = NotamSymbolTarget(density = 2f) { opened++ }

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
        target.place(80f, 100f, labelLeft = 110f, labelWidth = 152f)
        assertTrue(target.tap(80f, 68f))
        assertTrue(target.tap(250f, 100f))
        assertFalse(target.tap(263f, 100f))

        // After a pan the label fits only on the left.
        target.place(500f, 190f, labelLeft = 318f, labelWidth = 152f)
        assertFalse(target.tap(250f, 100f))
        assertFalse(target.tap(80f, 100f))
        assertTrue(target.tap(321f, 190f))
        assertTrue(target.tap(500f, 222f))
        assertFalse(target.tap(321f, 239f))
        assertFalse(target.tap(555f, 190f))
        assertEquals(4, opened)
    }
}
