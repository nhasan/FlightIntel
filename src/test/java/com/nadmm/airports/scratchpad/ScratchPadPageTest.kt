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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScratchPadPageTest {
    @Test
    fun originalFormDimensionsSurviveRotationWhileTheVisibleAreaChanges() {
        val form = PadSize(400f, 750f)
        val saved = requireNotNull(PadSize.parse("400.0,750.0"))
        val landscape = PadSize(840f, 300f)
        val atis = ScratchPadTemplate.ATIS
        assertEquals(form, saved)
        assertEquals(atis.layout(form.width, form.height, 0f), atis.layout(saved.width, saved.height, 0f))
        assertEquals(PadOffset(0f, 450f), PadOffset(90f, 500f).clamped(saved, landscape))
        assertEquals(PadOffset(), PadOffset(0f, 450f).clamped(saved, form))
        assertEquals(PadOffset(), PadOffset(-40f, -5f).clamped(saved, landscape))
    }

    @Test
    fun exportedPageIncludesInkInBothOrientationsAndLegacyImage() {
        val form = PadSize(360f, 740f)
        val strokes = listOf(Stroke(floatArrayOf(20f, 700f, 744f, 45f), 4f))
        val bounds = form.including(strokes)
        assertEquals(PadSize(746f, 740f), bounds)
        assertEquals(PadOffset(386f, 0f), PadOffset(600f, 21f).clamped(bounds, form))
        assertEquals(PadSize(746f, 850f), form.including(strokes, PadSize(510f, 850f)))
        assertEquals(1492 to 1480, bounds.pixels(bounds.exportScale(2f)))
    }

    @Test
    fun legacyPixelsKeepTheirFractionalBoundsOnThePageAndInAScaledExport() {
        val density = 2.625f
        val mask = PadSize.fromPixels(1301, 2391, density)
        val page = PadSize(411f, 780f).including(emptyList(), mask)
        assertEquals(1301f, page.width * density, 0.001f)
        assertEquals(2391f, page.height * density, 0.001f)
        val extended = page.including(listOf(Stroke(floatArrayOf(400f, 3800f), 4f)))
        val scale = extended.exportScale(density)
        assertTrue(scale < density)
        assertEquals(1301f * (scale / density), mask.width * scale, 0.001f)
        assertEquals(2391f * (scale / density), mask.height * scale, 0.001f)
    }

    @Test
    fun largeExportsScaleTheEntirePageAndInvalidPreferencesAreIgnored() {
        val form = PadSize(2700f, 4500f)
        assertEquals(form, PadSize.parse(form.encode()))
        val [width, height] = form.pixels(form.exportScale(4f))
        assertTrue(width.toLong() * height < 8_010_000)
        assertEquals(0.6f, width.toFloat() / height, 0.001f)
        for (saved in listOf(null, "", "2", "0,4", "5,Infinity", "NaN,5", "32,-3")) {
            assertNull(PadSize.parse(saved))
        }
    }
}
