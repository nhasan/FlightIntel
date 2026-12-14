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

package com.nadmm.airports.scratchpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScratchPadTemplateTest {
    @Test
    fun clearanceRowsShareTheHeightByWeight() {
        val boxes = ScratchPadTemplate.CLEARANCE.layout(400f, 848f, 48f)
        assertEquals(listOf("C", "R", "A", "F", "T", null), boxes.map { it.letter })
        // 800 dp over 8 shares: route is two, altitude one and a half
        assertEquals(48f, boxes[0].top, 0.01f)
        assertEquals(148f, boxes[1].top, 0.01f)
        assertEquals(348f, boxes[2].top, 0.01f)
        assertEquals(848f, boxes.last().bottom, 0.01f)
        // Lettered rows leave a margin, as does the notes row with them
        assertEquals(ScratchPadTemplate.LETTER_MARGIN, boxes[0].left, 0.01f)
        assertEquals(0f, boxes.last().left, 0.01f)
        assertTrue(boxes.all { it.right == 400f })
    }

    @Test
    fun atisBoxesSplitTheirRow() {
        val boxes = ScratchPadTemplate.ATIS.layout(340f, 748f, 48f)
        val row = boxes.filter { it.top == boxes.first { b -> b.label == "Temperature" }.top }
        assertEquals(listOf("Temperature", "Dew point", "Altimeter"), row.map { it.label })
        // The altimeter's box is wider, 1.4 shares of 3.4
        assertEquals(100f, row[0].right - row[0].left, 0.01f)
        assertEquals(140f, row[2].right - row[2].left, 0.01f)
        assertEquals(340f, row[2].right, 0.01f)
        assertEquals(748f, boxes.last().bottom, 0.01f)
    }

    @Test
    fun blankHasNoBoxesAndNamesFallBackToIt() {
        assertTrue(ScratchPadTemplate.BLANK.layout(400f, 800f, 48f).isEmpty())
        assertEquals(ScratchPadTemplate.ATIS, ScratchPadTemplate.of("ATIS"))
        assertEquals(ScratchPadTemplate.BLANK, ScratchPadTemplate.of(null))
        assertEquals(ScratchPadTemplate.BLANK, ScratchPadTemplate.of("CRAFT"))
        // Blank keeps the pad's file from before templates
        assertEquals("scratchpad.strokes", ScratchPadTemplate.BLANK.fileName)
    }
}
