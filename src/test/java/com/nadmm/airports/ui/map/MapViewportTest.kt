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

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.union
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MapViewportTest {
    private val landscape = IntSize(1600, 720)
    private val bars = WindowInsets(left = 120, top = 66, right = 40, bottom = 80)
    private val density = Density(2f)

    @Test fun changingOnlyFontScaleUpdatesTheCanvasWithoutMovingTheMapOrControls() {
        val original = bars.mapViewport(landscape, density, LayoutDirection.Ltr, popup = true)
        val largeText = Density(2f, fontScale = 2f)
        val updated = bars.mapViewport(landscape, largeText, LayoutDirection.Ltr, popup = true)
        assertSame(largeText, updated.density)
        assertNotEquals(original, updated)
        assertEquals(original.pixelsPerDp, updated.pixelsPerDp)
        assertEquals(original.safeDp, updated.safeDp)
        assertEquals(original.controls, updated.controls)
        assertEquals(original.buttons, updated.buttons)
        assertEquals(original.labels, updated.labels)
        assertEquals(original.scale, updated.scale)
        val marker = Offset(800f, 300f)
        val before = FacilityPopup(original, marker)
        val after = FacilityPopup(updated, marker)
        assertEquals(before.maxWidth, after.maxWidth)
        assertEquals(before.maxHeight, after.maxHeight)
        assertEquals(before.position(420, 200), after.position(420, 200))
    }

    @Test fun cameraMarginsUseLogicalDensityAndTruncateFractionalPixels() {
        for ([factor, expected] in listOf(1f to 32, 2.1f to 67, 2.625f to 84, 3f to 96)) {
            val viewport = bars.mapViewport(landscape, Density(factor, 1.5f), LayoutDirection.Ltr, popup = false)
            assertEquals(expected, viewport.fitPadding())
        }
        val viewport = bars.mapViewport(landscape, Density(2.1f), LayoutDirection.Ltr, popup = false)
        assertEquals(100, viewport.fitPadding(48.dp))
    }

    @Test fun shortMapFitsUseTheTileSurfaceIncludingTheInsetStrip() {
        val display = Density(3f, fontScale = 2f)
        for (size in listOf(IntSize(1200, 203), IntSize(203, 1200))) {
            val viewport = bars.mapViewport(size, display, LayoutDirection.Ltr, popup = false)
            assertEquals(50, viewport.fitPadding())
            assertEquals(50, viewport.fitPadding(48.dp))
        }
    }

    @Test fun tilesFillTheMapWhileControlsAndLabelsClearPhysicalEdgesInEitherDirection() {
        for (direction in LayoutDirection.entries) {
            val viewport = bars.mapViewport(landscape, density, direction, popup = false)
            assertEquals(landscape.toSize(), viewport.size)
            assertEquals(Rect(120f, 0f, 1560f, 640f), viewport.safe)
            assertEquals(Rect(60f, 0f, 780f, 320f), viewport.safeDp)
            assertEquals(Rect(120f, 0f, 1560f, 564f), viewport.labels)
            assertEquals(Rect(1136f, 468f, 1536f, 564f), viewport.buttons)
            assertEquals(IntRect(128, 572, 1536, 632), viewport.scale)
        }
    }

    @Test fun onlyTheRemainingKeyboardAndSystemInsetsReduceTheSafeArea() {
        val keyboard = WindowInsets(bottom = 300)
        val consumed = WindowInsets(left = 120, bottom = 80)
        val remaining = bars.union(keyboard).exclude(consumed)
        val viewport = remaining.mapViewport(landscape, density, LayoutDirection.Ltr, popup = false)
        assertEquals(Rect(0f, 0f, 1560f, 500f), viewport.safe)
        assertEquals(492, viewport.scale.bottom)
        assertEquals(424f, viewport.buttons.bottom)
    }

    @Test fun mapSheetLiftsOnlyCoveredSymbolsAndCountsTheNavigationBarOnce() {
        val viewport = bars.mapViewport(landscape, density, LayoutDirection.Ltr, popup = false)
        assertEquals(null, viewport.sheetBounds(IntSize.Zero))
        assertEquals(Rect(100f, 250f, 700f, 360f), viewport.sheetBounds(IntSize(1200, 220)))
        // A 220 px sheet on the 720 px map leaves 500 px, including the 96 px label margin.
        assertEquals(0, viewport.facilitySheetOffset(404, 2000, 0, 220))
        assertEquals(-216, viewport.facilitySheetOffset(620, 2000, 0, 220))
        assertEquals(0, viewport.facilitySheetOffset(710, 2000, 0, 0))
        assertEquals(0, viewport.facilitySheetOffset(620, 2000, 0, 630))
    }

    @Test fun mapSheetResizeUsesTheOriginalProjectionWithoutAccumulatingOffsets() {
        val viewport = bars.mapViewport(landscape, density, LayoutDirection.Ltr, popup = false)
        val shift = viewport.facilitySheetOffset(620, 2000, 0, 220)
        val y = 620L + shift
        val south = 2000L + shift
        assertEquals(shift, viewport.facilitySheetOffset(y, south, shift, 220))
        assertEquals(-296, viewport.facilitySheetOffset(y, south, shift, 300))
        assertEquals(-116, viewport.facilitySheetOffset(y, south, shift, 120))
        assertEquals(0, viewport.facilitySheetOffset(y, south, shift, 0))
    }

    @Test fun mapSheetCannotScrollPastTheSouthernEdgeAtMinimumZoom() {
        val viewport = bars.mapViewport(landscape, density, LayoutDirection.Ltr, popup = false)
        assertEquals(-32, viewport.facilitySheetOffset(620, 752, 0, 220))
        assertEquals(-32, viewport.facilitySheetOffset(588, 720, -32, 220))
        assertEquals(0, viewport.facilitySheetOffset(620, 719, 0, 220))
    }

    @Test fun aLandscapeCardUsesTheSafeMidpointAndReturnsToMapCoordinatesOnlyOnce() {
        val viewport = bars.mapViewport(landscape, density, LayoutDirection.Ltr, popup = true)
        // The projected x is right of the local midpoint, but left of the inset map's midpoint.
        val marker = Offset(800f, 300f)
        val card = FacilityPopup(viewport, marker)
        assertFalse(viewport.controls.showZoom)
        assertEquals(572, card.maxWidth)
        assertEquals(544, card.maxHeight)
        val [x, y] = card.position(card.maxWidth, card.maxHeight)
        assertEquals(728, x)
        assertEquals(20, y)
        val onMap = viewport.cardOnMap(Rect(x / 2f, y / 2f, (x + card.maxWidth) / 2f, (y + card.maxHeight) / 2f))
        assertEquals(Rect(424f, 10f, 710f, 282f), onMap)
        assertFalse(onMap.overlaps(mapActionBounds(viewport.safeDp, popup = true)))
        val otherSide = FacilityPopup(viewport, Offset(1400f, 300f))
        assertEquals(IntOffset(20, 364), otherSide.position(600, 200))
    }

    @Test fun portraitCardsScrollAboveOrBelowTheMarkerWithoutCoveringControls() {
        val viewport = WindowInsets(bottom = 80).mapViewport(
            IntSize(800, 1280), density, LayoutDirection.Ltr, popup = true,
        )
        val upper = FacilityPopup(viewport, Offset(50f, 100f))
        assertEquals(760, upper.maxWidth)
        assertEquals(764, upper.maxHeight)
        assertEquals(IntOffset(20, 148), upper.position(upper.maxWidth, upper.maxHeight))
        val lower = FacilityPopup(viewport, Offset(770f, 790f))
        assertEquals(722, lower.maxHeight)
        assertEquals(IntOffset(20, 20), lower.position(lower.maxWidth, lower.maxHeight))
    }

    @Test fun movingTheCutoutToTheOtherSidePreservesPlacementRelativeToTheSafeEdge() {
        val size = IntSize(2424, 649)
        val display = Density(2.625f)
        val left = WindowInsets(left = 126, bottom = 63).mapViewport(size, display, LayoutDirection.Ltr, popup = true)
        val right = WindowInsets(right = 126, bottom = 63).mapViewport(size, display, LayoutDirection.Ltr, popup = true)
        val first = FacilityPopup(left, Offset(1178f, 352f))
        val second = FacilityPopup(right, Offset(1052f, 352f))
        assertEquals(first.maxWidth, second.maxWidth)
        assertEquals(first.maxHeight, second.maxHeight)
        assertEquals(first.position(800, 300), second.position(800, 300))
        assertEquals(left.buttons, right.buttons.translate(126f, 0f))
    }

    @Test fun insetsLargerThanTheMapLeaveAnEmptyViewportDuringResize() {
        val viewport = bars.mapViewport(IntSize(100, 60), density, LayoutDirection.Ltr, popup = true)
        assertTrue(viewport.safe.isEmpty)
        assertEquals(0f, viewport.labels.height)
        val card = FacilityPopup(viewport, Offset(80f, 40f))
        assertEquals(0, card.maxWidth)
        assertEquals(0, card.maxHeight)
    }
}
