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

package com.nadmm.airports.dof

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ObstacleLabelTest {
    private val safe = Rect(12f, 0f, 372f, 560f)
    private val buttons = Rect(310f, 300f, 361f, 510f)
    private val shape = ObstacleSymbols(1f, 1.3f)[false, true, false]
    private val row = ObstacleRow(1, 37.0, -122.0, 1020, 1250, "TOWER", 2, "R", null, null, null, null)

    @Test fun formatBothHeightsWithMslFirst() {
        assertEquals("1,250' (1,020')", row.heightText())
    }

    @Test fun measuredTextFlipsAroundControlsAndHiddenTextLosesItsTapTarget() {
        val labels = ObstacleLabels()
        fun place(y: Float, width: Float): Rect? {
            labels.clear()
            return obstacleHeightBounds(Offset(225.25f, y), shape, Size(width, 17f), 2f, safe, buttons)
                ?.also { labels.add(row, it) }
        }
        val right = checkNotNull(place(180f, 90f))
        assertEquals(225.25f + shape.halfWidth + 2f, right.left, .001f)
        assertEquals(180f - shape.height / 2, right.center.y, .001f)
        assertSame(row, labels.hit(right.right - .5f, right.center.y))

        val left = checkNotNull(place(380f, 90f))
        assertEquals(225.25f - shape.halfWidth - 2f, left.right, .001f)
        assertFalse(left.overlaps(buttons))
        assertNull(labels.hit(right.center.x, right.center.y))
        assertSame(row, labels.hit(left.center.x, left.center.y))
        assertNull(place(380f, 225f))
        assertNull(labels.hit(left.center.x, left.center.y))
    }

    @Test fun aSelectionProtectsTheGroupItsRaysAndItsLabelUntilDismissal() {
        val labels = ObstacleLabels()
        val selected = ObstacleSymbols(1f, 1.6f)[row]
        val base = Offset(120f, 200f)
        val own = checkNotNull(obstacleHeightBounds(base, selected, Size(114f, 22f), 2f, safe, buttons))
        val reserved = obstacleSelectionBounds(base, selected, 5f, own)
        assertEquals(base.y - selected.height - selected.rays - 5f, reserved.top, .001f)
        assertEquals(base.x - selected.halfWidth - 5f, reserved.left, .001f)
        assertEquals(own.right, reserved.right, .001f)
        val nearTip = Rect(100f, 150f, 180f, 162f)
        val nearText = Rect(225f, 185f, 305f, 202f)
        assertFalse(labels.add(row, nearTip, reserved))
        assertFalse(labels.add(row, nearText, reserved))
        assertNull(labels.hit(150f, 155f))
        assertNull(labels.hit(270f, 192f))

        val symbolOnly = obstacleSelectionBounds(base, selected, 5f, null)
        assertTrue(labels.add(row, nearText, symbolOnly))
        assertSame(row, labels.hit(270f, 192f))
        labels.clear()
        assertTrue(labels.add(row, nearTip))
        assertSame(row, labels.hit(150f, 155f))
    }
}
