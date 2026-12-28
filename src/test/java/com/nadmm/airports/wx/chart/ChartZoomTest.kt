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

import androidx.compose.animation.core.exponentialDecay
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartZoomTest {
    private val image = IntSize(1000, 720)
    private val window = IntSize(500, 600)
    private val saved = mutableStateOf(ChartViewport(image))

    /** Advance frame time without sleeping or relying on the device animation settings. */
    private class Frames : MonotonicFrameClock {
        private var nanos = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            yield()
            nanos += 50_000_000
            return onFrame(nanos)
        }
    }

    private fun animate(action: ChartZoom.() -> Unit) = runBlocking(Frames()) {
        ChartZoom(saved, this).apply { resize(window) }.action()
    }

    @Test fun buttonsAndDoubleTapShareOnePositionAndDisableAtTheLimits() {
        animate { assertFalse(canZoomOut) }
        animate { doubleTap(Offset(320f, 300f)) }
        assertEquals(3f, saved.value.zoom)
        assertTrue(saved.value.center.x > .5f)
        animate { zoomIn() }
        assertEquals(6f, saved.value.zoom)
        animate { zoomIn() }
        assertEquals(8f, saved.value.zoom)
        animate { assertFalse(canZoomIn) }
        animate { zoomOut() }
        assertEquals(4f, saved.value.zoom)
        animate { doubleTap(Offset(320f, 300f)) }
        assertEquals(ChartViewport(image), saved.value)
    }

    @Test fun touchStopsAFlungChartAndResizeKeepsItsPosition() = runBlocking(Frames()) {
        val zoom = ChartZoom(saved, this)
        zoom.resize(window)
        zoom.move(5f, Offset(250f, 300f), Offset.Zero)
        val start = saved.value
        zoom.fling(Offset(800f, 400f), exponentialDecay())
        repeat(4) { yield() }
        zoom.stop()
        val stopped = saved.value
        assertNotEquals(start, stopped)
        repeat(8) { yield() }
        assertEquals(stopped, saved.value)
        zoom.resize(IntSize(800, 400))
        assertEquals(stopped, saved.value)
    }

    @Test fun changingTheImageGridDuringAnAnimationCannotRestoreTheOldPosition() = runBlocking(Frames()) {
        val zoom = ChartZoom(saved, this)
        zoom.resize(window)
        zoom.zoomIn()
        repeat(4) { yield() }
        assertTrue(zoom.canZoomOut)
        val replacement = IntSize(1200, 800)
        zoom.showImage(replacement)
        repeat(8) { yield() }
        assertEquals(ChartViewport(replacement), saved.value)
    }
}
