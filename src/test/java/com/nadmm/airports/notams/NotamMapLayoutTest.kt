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

package com.nadmm.airports.notams

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.nadmm.airports.ui.map.ENLARGED_OBSTACLE_SCALE
import com.nadmm.airports.ui.map.ObstacleMark
import com.nadmm.airports.ui.map.mapActionBounds
import com.nadmm.airports.ui.map.mapViewport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotamMapLayoutTest {
    private val safe = Rect(12f, 0f, 400f, 500f)
    private val controls = mapActionBounds(safe)
    private val layout = NotamMapLayout(1f)
    private val mark = ObstacleMark(true, 1f, ENLARGED_OBSTACLE_SCALE)
    private val base = Offset(220f, 200f)

    @Test fun fractionalDensityKeepsReferenceGapsAndTapTargetsIndependentOfTextSize() {
        val viewport = WindowInsets(bottom = 63).mapViewport(
            IntSize(1080, 1955), Density(2.625f, fontScale = 2f), LayoutDirection.Ltr, popup = false,
        )
        val layout = NotamMapLayout(viewport.pixelsPerDp)
        layout.reset(viewport.safe, viewport.buttons)
        val point = Offset(540f, 800f)
        val label = checkNotNull(layout.reference(point, Size(380f, 90f)))
        assertEquals(26.25f, point.y - label.bottom)
        assertFalse(layout.acceptsTap(viewport.buttons.center))
        val target = NotamSymbolTarget(viewport.pixelsPerDp) {}
        target.place(point.x, point.y)
        assertTrue(target.tap(point.x + 63f, point.y))
        assertFalse(target.tap(point.x + 64f, point.y))
    }

    @Test fun heightFlipsAroundBothDotsAndReappearsAfterPanning() {
        val size = Size(96f, 18f)
        assertEquals(32f, mark.height)
        assertEquals(22.4f, ObstacleMark(false, 1f, ENLARGED_OBSTACLE_SCALE).height)
        layout.reset(safe, controls)
        val right = checkNotNull(layout.obstacle(base, mark, size))
        assertEquals(base.x + mark.half + 6f, right.left, .001f)
        assertEquals(base.y - mark.height / 2, right.center.y)

        layout.reset(safe, controls)
        layout.reservePoint(right.center)
        val left = checkNotNull(layout.obstacle(base, mark, size))
        assertEquals(base.x - mark.half - 6f, left.right, .001f)
        layout.reset(safe, controls)
        layout.reservePoint(right.center)
        layout.reservePoint(left.center)
        assertNull(layout.obstacle(base, mark, size))
        layout.reset(safe, controls)
        assertEquals(right, layout.obstacle(base, mark, size))
    }

    @Test fun largeTypeAndControlsCanHideHeightWithoutLosingTheSymbol() {
        val position = Offset(245f, 330f)
        layout.reset(safe, controls)
        val left = checkNotNull(layout.obstacle(position, mark, Size(100f, 18f)))
        assertTrue(left.right < position.x)
        layout.reset(safe, controls)
        assertNull(layout.obstacle(position, mark, Size(230f, 31f)))
        assertTrue(layout.acceptsTap(position))
        assertFalse(layout.acceptsTap(controls.center))
        assertFalse(layout.acceptsTap(Offset(9f, position.y)))
        assertNull(layout.obstacle(Offset(200f, 5f), mark, Size(100f, 18f)))
    }

    @Test fun theScaleHidesOverlappingTextButTheUnderlyingSymbolIsStillTappable() {
        layout.reset(safe, controls)
        val point = Offset(110f, safe.bottom - 3f)
        assertNull(layout.obstacle(point, mark, Size(100f, 22f)))
        assertNull(layout.reference(point, Size(80f, 24f)))
        assertTrue(layout.acceptsTap(point))
    }

    @Test fun referenceAndDistanceStayClearOfTheSymbolAndItsHeight() {
        layout.reset(safe, controls)
        val dot = Offset(270f, 200f)
        layout.reservePoint(dot)
        val height = checkNotNull(layout.obstacle(base, mark, Size(100f, 18f)))
        val name = checkNotNull(layout.reference(dot, Size(42f, 16f)))
        val distance = checkNotNull(layout.reference(Offset(245f, 200f), Size(80f, 16f), centered = true))
        assertTrue(height.right < base.x)
        assertTrue(name.bottom < dot.y)
        assertTrue(distance.top > dot.y)
        assertFalse(distance.overlaps(name))
        assertFalse(distance.overlaps(height))
        assertNull(layout.reference(controls.center, Size(42f, 16f)))
    }

    @Test fun wrappedConnectorDrawsOnlyTheTwoShortEndsInEitherDirection() {
        fun segments(x1: Float, x2: Float) = buildList {
            notamConnector(Offset(x1, 13f), Offset(x2, 19f), world = 1_000f) { start, end ->
                assertEquals(13f, start.y)
                assertEquals(19f, end.y)
                add(start.x to end.x)
            }
        }
        assertEquals(listOf(210f to 320f), segments(210f, 320f))
        assertEquals(listOf(992f to 1_010f, -8f to 10f), segments(992f, 10f))
        assertEquals(listOf(10f to -8f, 1_010f to 992f), segments(10f, 992f))
    }
}
