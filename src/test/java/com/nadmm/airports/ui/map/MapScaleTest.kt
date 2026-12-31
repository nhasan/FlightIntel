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

package com.nadmm.airports.ui.map

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntRect
import com.nadmm.airports.utils.OsmMaps
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.TileSystemWebMercator
import org.osmdroid.views.Projection

class MapScaleTest {
    @Test fun nauticalMilesKeepTenthsAndUseTheLocalDecimalSeparator() {
        assertEquals("0.1 nm", mapScaleLabel(185.2, Locale.US))
        assertEquals("5.0 nm", mapScaleLabel(9260.0, Locale.US))
        assertEquals("12.4 nm", mapScaleLabel(12.36 * 1852, Locale.US))
        assertEquals("12,4 nm", mapScaleLabel(12.36 * 1852, Locale.GERMANY))
    }

    @Test fun shorterDistancesUseWholeFeetAndInvalidDistancesHaveNoLabel() {
        assertEquals("608 ft", mapScaleLabel(185.199, Locale.US))
        assertEquals("304 ft", mapScaleLabel(92.6, Locale.US))
        assertEquals("1 ft", mapScaleLabel(0.3048, Locale.US))
        assertEquals("<1 ft", mapScaleLabel(0.04, Locale.US))
        for (distance in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertNull(mapScaleLabel(distance, Locale.US))
        }
    }

    @Test fun tickPixelsRespectTheSafeAreaAndPhysicalDisplayDensity() {
        val safe = Rect(30f, 0f, 1230f, 1500f)
        val area = mapScaleBounds(safe, 3f)
        assertEquals(IntRect(42, 1398, 1194, 1488), area)
        assertEquals(IntRect(754, 1440, 1194, 1464), mapScaleBar(area, 500, 3f, 440f))
        for (xdpi in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(480, mapScaleBar(area, 500, 3f, xdpi)?.width)
        }
    }

    @Test fun aFullWorldProjectionStopsMovingAfterItReachesEitherLatitudeLimit() {
        val tiles = TileSystemWebMercator()
        for (height in listOf(2114, 2113, 278)) {
            val world = height.toDouble()
            val north = tiles.getMercatorYFromLatitude(tiles.maxLatitude, world, false)
            val south = tiles.getMercatorYFromLatitude(tiles.minLatitude, world, false)
            fun adjustment(offset: Long) = Projection.getScrollableOffset(
                north + offset, south + offset, world, height, OsmMaps.LATITUDE_TOLERANCE_PX,
            )
            for (start in listOf(-100L, 100L)) {
                val position = start + adjustment(start)
                assertTrue(position in 0L..1L)
                assertEquals(0L, adjustment(position))
            }
        }
    }

    @Test fun aNarrowWindowWrapsTheCreditBeforeShorteningTheScale() {
        val area = mapScaleBounds(Rect(0f, 0f, 238f, 460f), 1f)
        val credit = mapCreditWidth(area.width, 1f)
        assertEquals(148, credit)
        val bar = checkNotNull(mapScaleBar(area, credit, 1f, 160f))
        assertEquals(64, bar.width)
        assertEquals(area.left + credit + 10, bar.left)
        assertEquals(area.right, bar.right)
        assertEquals(160, mapScaleBar(area, 0, 1f, 160f)?.width)
    }

    @Test fun theCreditTakesPriorityWhenThereIsNoSpaceForBoth() {
        val area = mapScaleBounds(Rect(0f, 0f, 150f, 300f), 1f)
        assertEquals(area.width, mapCreditWidth(area.width, 1f))
        assertNull(mapScaleBar(area, area.width, 1f, 160f))
        assertNull(mapScaleBar(IntRect(0, 0, 400, 15), 70, 1f, 160f))
    }

    @Test fun aShortWindowMovesTheTicksDownToClearBothButtonGroups() {
        val safe = Rect(0f, 0f, 376f, 72f)
        val area = mapScaleBounds(safe, 1f)
        val bar = checkNotNull(mapScaleBar(area, 170, 1f, 160f))
        assertTrue(mapControlLayout(safe).showZoom)
        assertTrue(area.top > mapActionBounds(safe).bottom)
        assertEquals(68, bar.bottom)
        assertEquals(160, bar.width)
    }

    @Test fun theCreditStillFitsBesideTheActionsWhenThereIsNoRoomBelowThem() {
        for (width in listOf(238f, 320f, 376f, 520f)) {
            val safe = Rect(0f, 0f, width, 64f)
            val area = mapScaleBounds(safe, 1f)
            assertTrue(area.width >= 100)
            assertTrue(area.right < mapActionBounds(safe).left)
        }
    }

    @Test fun aVeryShortLandscapeMapLeavesBothButtonGroupsClear() {
        val safe = Rect(32f, 0f, 672f, 72f)
        val area = mapScaleBounds(safe, 1f)
        val bar = checkNotNull(mapScaleBar(area, 180, 1f, 160f))
        assertTrue(bar.right < mapActionBounds(safe).left)
        assertTrue(area.left >= safe.left)
        assertTrue(area.top >= safe.mapLabelArea().bottom)
        assertTrue(area.bottom <= safe.bottom)
    }
}
