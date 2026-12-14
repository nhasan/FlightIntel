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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScratchPadStrokesTest {
    private fun line(vararg xy: Float, width: Float = 2f) = Stroke(xy, width)
    private fun ScratchPadStrokes.ids() = strokes.map { it.points[0].toInt() }

    @Test
    fun drawAndUndo() {
        val pad = ScratchPadStrokes()
        assertFalse(pad.canUndo)
        pad.add(line(10f, 10f, 50f, 10f))
        pad.add(line(20f, 40f, 60f, 40f))
        assertEquals(listOf(10, 20), pad.ids())
        assertTrue(pad.undo())
        assertEquals(listOf(10), pad.ids())
        assertTrue(pad.undo())
        assertTrue(pad.strokes.isEmpty())
        assertFalse(pad.undo())
    }

    @Test
    fun theEraserTakesWholeStrokesAndUndoPutsThemBack() {
        val pad = ScratchPadStrokes()
        pad.add(line(10f, 10f, 50f, 10f))
        pad.add(line(20f, 40f, 60f, 40f))
        pad.add(line(30f, 70f, 70f, 70f))
        // One erase across the first and third, missing the second
        pad.startErase()
        assertTrue(pad.eraseAt(30f, 12f, 5f))
        assertFalse(pad.eraseAt(30f, 55f, 5f))
        assertTrue(pad.eraseAt(50f, 68f, 5f))
        pad.endErase()
        assertEquals(listOf(20), pad.ids())
        // Undone at once, each where it was
        pad.undo()
        assertEquals(listOf(10, 20, 30), pad.ids())
        // An erase that takes nothing isn't a change
        pad.startErase()
        pad.eraseAt(200f, 200f, 5f)
        pad.endErase()
        pad.undo()
        assertEquals(listOf(10, 20), pad.ids())
    }

    @Test
    fun aDotAndTheStrokesWidthCount() {
        val dot = line(100f, 100f, width = 10f)
        assertTrue(dot.touches(108f, 100f, 4f))
        assertFalse(dot.touches(110f, 100f, 4f))
        val thick = line(0f, 0f, 100f, 0f, width = 20f)
        assertTrue(thick.touches(50f, 13f, 4f))
        assertFalse(thick.touches(50f, 15f, 4f))
    }

    @Test
    fun clearIsUndoneWithTheImageFromBefore() {
        val pad = ScratchPadStrokes()
        pad.load(listOf(line(10f, 10f, 50f, 10f)), background = true)
        assertFalse(pad.canUndo)
        pad.clear()
        assertTrue(pad.isEmpty)
        assertFalse(pad.background)
        pad.undo()
        assertEquals(listOf(10), pad.ids())
        assertTrue(pad.background)
        // Nothing to clear is no change
        ScratchPadStrokes().apply { clear(); assertFalse(canUndo) }
    }

    @Test
    fun savedAndRead() {
        val pad = ScratchPadStrokes()
        pad.add(line(10.25f, 10f, 50f, 10.5f, width = 2.5f))
        pad.add(line(7f, 8f))
        val read = ScratchPadStrokes.parse(pad.save())
        assertEquals(2, read.size)
        assertEquals(2.5f, read[0].width, 0.05f)
        assertEquals(listOf(10.3f, 10f, 50f, 10.5f), read[0].points.toList().map { Math.round(it * 10) / 10f })
        assertEquals(1, read[1].size)
        // Not the format: nothing, rather than a crash
        assertTrue(ScratchPadStrokes.parse("something else").isEmpty())
        assertEquals(1, ScratchPadStrokes.parse("strokes 1\n2.0 1 2 3 4\n2.0 x 1\n").size)
    }
}
