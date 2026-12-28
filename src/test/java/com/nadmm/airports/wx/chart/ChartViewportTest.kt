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

package com.nadmm.airports.wx.chart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ChartViewportTest {
    private val chart = ChartViewport(IntSize(1000, 720))
    private val portrait = Size(500f, 800f)
    private val landscape = Size(800f, 360f)

    @Test fun fitAlwaysShowsTheWholeChartAndCentersTheShorterSide() {
        assertEquals(Rect(0f, 220f, 500f, 580f), chart.bounds(portrait))
        assertEquals(Rect(150f, 0f, 650f, 360f), chart.bounds(landscape))
        assertEquals(chart, chart.transform(portrait, pan = Offset(43f, -104f)))
    }

    @Test fun doubleTapKeepsTheTappedPixelUnderTheFingerAndFitClearsThePan() {
        val point = Offset(375f, 370f)
        val enlarged = chart.transform(portrait, ChartViewport.DOUBLE_TAP_ZOOM, point)
        assertEquals(3f, enlarged.zoom)
        assertNear(chart.pixelAt(portrait, point), enlarged.pixelAt(portrait, point))
        assertEquals(chart, enlarged.transform(portrait, ChartViewport.FIT, point))
    }

    @Test fun simultaneousPanAndPinchFollowTheMovingCentroidEvenAtTheZoomLimit() {
        val zoomed = chart.transform(landscape, 3f)
        val focus = Offset(280f, 200f)
        val change = Offset(32f, -29f)
        val next = zoomed.transform(landscape, 12f, focus, change)
        assertEquals(8f, next.zoom)
        assertNear(zoomed.pixelAt(landscape, focus), next.pixelAt(landscape, focus + change))
        assertEquals(chart, next.transform(landscape, .4f))
    }

    @Test fun panningStopsAtAllFourEdgesAndReversesWithoutOverscroll() {
        val distance = Offset(10000f, 10000f)
        val start = chart.transform(portrait, 4f, pan = distance)
        assertNear(Offset.Zero, start.bounds(portrait).topLeft)
        val end = start.transform(portrait, pan = -distance)
        assertNear(Offset(500f, 800f), end.bounds(portrait).bottomRight)
        val reverse = end.transform(portrait, pan = Offset(12f, 10f))
        assertNear(Offset(512f, 810f), reverse.bounds(portrait).bottomRight)
    }

    @Test fun anAxisThatFitsStaysCenteredDuringAPan() {
        val across = chart.transform(portrait, 2f, pan = Offset(-120f, 400f))
        assertNear(Offset(-370f, 40f), across.bounds(portrait).topLeft)
        val down = chart.transform(landscape, 1.5f, pan = Offset(-120f, 400f))
        assertNear(Offset(25f, 0f), down.bounds(landscape).topLeft)
    }

    @Test fun rotationAndChangingSelectorHeightKeepTheSameChartPixelAtTheCenter() {
        val zoomed = chart.transform(portrait, 5f, pan = Offset(-310f, 125f))
        val pixel = zoomed.pixelAt(portrait, portrait.center)
        for (window in listOf(landscape, Size(390f, 660f), Size(640f, 920f), portrait)) {
            assertNear(pixel, zoomed.pixelAt(window, window.center))
        }
    }

    @Test fun temporaryResizeClampsTheVisibleAreaWithoutForgettingASavedEdge() {
        val zoomed = chart.transform(portrait, 3f, pan = Offset(-9999f, 0f))
        assertEquals(800f, zoomed.bounds(landscape).right, .001f)
        assertEquals(500f, zoomed.bounds(portrait).right, .001f)
        assertEquals(Rect.Zero, zoomed.bounds(Size.Zero))
        assertSame(zoomed, zoomed.transform(Size.Zero, 1f))
    }

    @Test fun loadingAndSameSizeForecastsPreserveTheViewButANewGridStartsFitted() {
        val zoomed = chart.transform(landscape, 4f, pan = Offset(160f, 120f))
        assertSame(zoomed, zoomed.forImage(IntSize.Zero).forImage(chart.image))
        for (size in listOf(IntSize(1001, 720), IntSize(1000, 721), IntSize(2000, 1440))) {
            assertEquals(ChartViewport(size), zoomed.forImage(size))
        }
    }

    private fun ChartViewport.pixelAt(window: Size, point: Offset): Offset {
        val bounds = bounds(window)
        return (point - bounds.topLeft) * (image.width / bounds.width)
    }

    private fun assertNear(expected: Offset, actual: Offset) {
        assertEquals(expected.x, actual.x, .001f)
        assertEquals(expected.y, actual.y, .001f)
    }
}
