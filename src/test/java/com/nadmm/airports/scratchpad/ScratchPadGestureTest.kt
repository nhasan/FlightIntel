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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScratchPadGestureTest {
    private val pad = ScratchPad(ScratchPadTemplate.BLANK, size = PadSize(500f, 600f))
    private val strokes = pad.strokes
    private val viewport = ScratchPadViewport(pad, IntSize(400, 600), 2f, null)
    private val preview = mutableListOf<Pair<Offset?, Offset>>()
    private val gesture = ScratchPadGesture(viewport) { previous, point -> preview += previous to point }

    private fun dot(x: Float) {
        val point = Offset(x, 100f)
        gesture.start(PadTool.DRAW, point)
        assertTrue(gesture.finish(point))
    }

    @Test fun tapCreatesOneDotAndSubThresholdMotionDoesNotChangeIt() {
        gesture.start(PadTool.DRAW, Offset(50f, 30f))
        assertTrue(gesture.finish(Offset(53f, 27f)))
        val dot = strokes.strokes.single()
        assertArrayEquals(floatArrayOf(25f, 15f), dot.points, 0f)
        assertEquals(2f, dot.width, 0f)
        assertNull(preview.single().first)
    }

    @Test fun previewAndSavedPointsUseTheSameThresholdIncludingTheFinalSample() {
        gesture.start(PadTool.DRAW, Offset(20f, 10f))
        gesture.move(Offset(23f, 13f))
        gesture.move(Offset(24f, 12f))
        assertTrue(gesture.finish(Offset(28f, 20f)))
        val expected = listOf(Offset(10f, 5f), Offset(12f, 6f), Offset(14f, 10f))
        assertEquals(expected, preview.map { it.second })
        assertEquals(expected.dropLast(1), preview.drop(1).map { it.first })
        assertArrayEquals(floatArrayOf(10f, 5f, 12f, 6f, 14f, 10f), strokes.strokes.single().points, 0f)
    }

    @Test fun longStrokeGrowsWithoutMutatingCommittedInkOnTheNextGesture() {
        gesture.start(PadTool.DRAW, Offset.Zero)
        for (y in 4..600 step 4) gesture.move(Offset(30f, y.toFloat()))
        gesture.finish(Offset(30f, 600f))
        val original = strokes.strokes.single()
        dot(100f)
        assertEquals(151, original.size)
        assertEquals(0f, original.points.first(), 0f)
        assertEquals(300f, original.points.last(), 0f)
    }

    @Test fun erasingTwoDotsIsOneEditAndAnEmptyEraseKeepsRedo() {
        dot(50f)
        dot(200f)
        val before = strokes.strokes.toList()
        gesture.start(PadTool.ERASE, Offset(50f, 100f))
        gesture.move(Offset(200f, 100f))
        assertTrue(gesture.finish(Offset(200f, 100f)))
        assertTrue(strokes.isEmpty)
        strokes.undo()
        assertEquals(before, strokes.strokes)
        gesture.start(PadTool.ERASE, Offset.Zero)
        assertFalse(gesture.finish(Offset.Zero))
        assertTrue(strokes.canRedo)
        strokes.redo()
        assertTrue(strokes.isEmpty)
    }

    @Test fun switchingToPanCancelsTheFirstContactAndIgnoresTheRemainingFinger() {
        dot(100f)
        dot(200f)
        viewport.refresh()
        strokes.undo()
        val before = strokes.save()
        val revision = strokes.revision
        for (tool in PadTool.entries) {
            pad.offset = PadOffset()
            gesture.start(tool, Offset(100f, 100f))
            gesture.move(Offset(130f, 100f))
            if (tool == PadTool.ERASE) assertTrue(strokes.isEmpty)
            gesture.pan(Offset(150f, 150f))
            gesture.pan(Offset(90f, 130f))
            gesture.move(Offset(90f, 60f))
            assertFalse(gesture.finish(Offset(50f, 25f)))
            assertEquals(PadOffset(30f, 10f), pad.offset)
            assertEquals(before, strokes.save())
            assertEquals(revision, strokes.revision)
            assertTrue(strokes.canRedo)
        }
    }

    @Test fun cancellationRestoresPartialErasesAndDropsUnfinishedInk() {
        dot(100f)
        val before = strokes.strokes.toList()
        for (tool in PadTool.entries) {
            gesture.start(tool, Offset(100f, 100f))
            assertEquals(before, strokes.snapshot().strokes)
            gesture.cancel()
            assertFalse(gesture.finish(Offset.Zero))
            assertEquals(before, strokes.strokes)
            assertEquals(1L, strokes.revision)
        }
    }
}
