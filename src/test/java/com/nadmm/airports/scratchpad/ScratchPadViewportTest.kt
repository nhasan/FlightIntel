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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class ScratchPadViewportTest {
    private val pad = ScratchPad(ScratchPadTemplate.CLEARANCE)
    private fun viewport(width: Int, height: Int, density: Float = 2f, legacy: PadSize? = null) =
        ScratchPadViewport(pad, IntSize(width, height), density, legacy).apply { refresh() }

    @Test fun pixelsConvertToPageDpWithClippingAndPan() {
        pad.size = PadSize(600f, 800f)
        pad.strokes.add(Stroke(floatArrayOf(10f, 10f), 2f))
        val view = viewport(400, 600)
        view.pan(Offset(-30f, -60f))
        assertEquals(Offset(40f, 80f), view.position(Offset(50f, 100f)))
        assertEquals(Offset(15f, 330f), view.position(Offset(-5f, 800f)))
        view.pan(Offset(-2000f, -2000f))
        assertEquals(PadOffset(400f, 500f), pad.offset)
        view.pan(Offset(3000f, 3000f))
        assertEquals(PadOffset(), pad.offset)
    }

    @Test fun rotationAndDensityChangesPreserveTheFormEvenAfterClear() {
        viewport(400, 800)
        pad.strokes.add(Stroke(floatArrayOf(20f, 350f), 2f))
        pad.strokes.clear()
        val rotated = viewport(1200, 600, density = 3f)
        assertEquals(PadSize(200f, 400f), pad.size)
        assertEquals(PadSize(400f, 200f), rotated.window)
        pad.strokes.undo()
        rotated.refresh()
        rotated.pan(Offset(0f, -600f))
        assertEquals(Offset(20f, 350f), rotated.position(Offset(60f, 450f)))
        viewport(400, 800)
        assertEquals(PadOffset(), pad.offset)
    }

    @Test fun eraseOnlyClampsAtCommitAndUndoMakesTheInkReachableAgain() {
        val view = viewport(400, 600)
        val stroke = Stroke(floatArrayOf(400f, 600f), 2f)
        pad.strokes.add(stroke)
        view.include(stroke)
        view.pan(Offset(-1000f, -1000f))
        val atEdge = PadOffset(201f, 301f)
        assertEquals(atEdge, pad.offset)
        val gesture = ScratchPadGesture(view) { _, _ -> }
        val position = Offset(398f, 598f)
        gesture.start(PadTool.ERASE, position)
        assertEquals(atEdge, pad.offset)
        gesture.cancel()
        assertEquals(atEdge, pad.offset)
        gesture.start(PadTool.ERASE, position)
        gesture.finish(position)
        view.refresh()
        assertEquals(PadOffset(), pad.offset)
        pad.strokes.undo()
        view.refresh()
        assertEquals(PadSize(401f, 601f), view.extent)
    }

    @Test fun legacyInkExtendsOnlyTheVisibleBackground() {
        pad.strokes.load(emptyList(), background = true)
        val view = viewport(400, 600, legacy = PadSize(350f, 525f))
        assertEquals(PadSize(350f, 525f), view.extent)
        pad.strokes.clear()
        view.refresh()
        assertEquals(view.window, view.extent)
        pad.strokes.undo()
        view.refresh()
        assertEquals(PadSize(350f, 525f), view.extent)
    }

    @Test fun writingBandStaysWithinTheVisibleAreaAtBothEdges() {
        val view = viewport(400, 900)
        assertEquals(Rect(0f, 0f, 400f, 400f), view.writingArea(-1f))
        assertEquals(Rect(0f, 250f, 400f, 650f), view.writingArea(450f))
        assertEquals(Rect(0f, 500f, 400f, 900f), view.writingArea(915f))
        assertEquals(Rect(0f, 0f, 800f, 350f), viewport(800, 350).writingArea(310f))
    }
}
