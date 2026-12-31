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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScratchPadTextTest {
    @Test fun normalLabelsKeepTheOriginalMarginsAndNeverGrow() {
        val cells = ScratchPadTemplate.CLEARANCE.layout(410f, 780f, 0f)
        val first = cells.first().labelPlacement(90f, 15f)
        assertEquals(Offset(46f, 6f), first.origin)
        assertEquals(1f, first.scale)
        val notes = cells.last().labelPlacement(40f, 15f)
        assertEquals(Offset(6f, cells.last().top + 6f), notes.origin)
        assertEquals(1f, notes.scale)
    }

    @Test fun narrowAtisCellsFitEachEnlargedLabelBetweenItsOwnMargins() {
        val cells = ScratchPadTemplate.ATIS.layout(232f, 780f, 0f)
        val row = cells.filter { it.label in listOf("Temperature", "Dew point", "Altimeter") }
        assertEquals(3, row.size)
        for (box in row) {
            val label = box.labelPlacement(132.25f, 27f)
            assertTrue(label.scale in 0f..<1f)
            assertEquals(box.left + 6f, label.origin.x, 0.001f)
            assertEquals(box.right - 6f, label.origin.x + 132.25f * label.scale, 0.001f)
            assertEquals(box.top + 6f, label.origin.y, 0.001f)
        }
    }

    @Test fun allFiveCapitalsStayCenteredInTheFortyDpMargin() {
        val cells = ScratchPadTemplate.CLEARANCE.layout(400f, 800f, 0f)
        val widths = listOf(22.5f, 23f, 21.3f, 19f, 20f)
        for ([box, width] in cells.zip(widths)) {
            val letter = box.letterPlacement(width, 30f)
            assertEquals(1f, letter.scale)
            assertEquals(20f, letter.origin.x + width / 2, 0.001f)
            assertEquals(box.top + 6f, letter.origin.y, 0.001f)
        }
    }

    @Test fun aShortLandscapeRowLeavesRoomForWritingAndClearsTheNextRule() {
        val box = ScratchPadTemplate.CLEARANCE.layout(820f, 192f, 0f).first()
        val letter = box.letterPlacement(24f, 30f)
        assertEquals(20f, letter.origin.x + 12f * letter.scale, 0.001f)
        assertEquals(box.bottom - 2f, letter.origin.y + 30f * letter.scale, 0.001f)
        val label = box.labelPlacement(140f, 27f)
        assertEquals(4f, label.origin.y, 0.001f)
        assertEquals(10f, label.origin.y + 27f * label.scale, 0.001f)
    }

    @Test fun shortAtisRowsLimitEnlargedTextWithoutShrinkingOrdinaryLabels() {
        val box = ScratchPadTemplate.ATIS.layout(900f, 292f, 0f).first { it.label == "Wind" }
        val normal = box.labelPlacement(28f, 14f)
        val enlarged = box.labelPlacement(53f, 26f)
        assertEquals(1f, normal.scale)
        assertEquals(normal.origin.x, enlarged.origin.x, 0.001f)
        val writingStarts = (box.top + box.bottom) / 2
        assertEquals(writingStarts - 2f, normal.origin.y + 14f, 0.001f)
        assertEquals(writingStarts - 2f, enlarged.origin.y + 26f * enlarged.scale, 0.001f)
    }

    @Test fun noSpaceForTextDoesNotMoveTheFormOrInvertTheCaption() {
        val cell = ScratchPadTemplate.ATIS.layout(20f, 600f, 0f).first()
        assertEquals(0f, cell.labelPlacement(55f, 14f).scale)
        val short = ScratchPadTemplate.CLEARANCE.layout(500f, 32f, 0f).first()
        assertEquals(0f, short.letterPlacement(22f, 30f).scale)
        assertEquals(0f, short.labelPlacement(90f, 15f).scale)
    }
}
