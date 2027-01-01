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
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartPeriodScrollTest {
    @Test fun forecastStripKeepsHorizontalMotionAtBothEdgesAndPassesVerticalMotion() = runBlocking {
        var scrollable = true
        val strip = ChartPeriodScroll { scrollable }
        fun drag(x: Float) = strip.onPostScroll(Offset.Zero, Offset(x, 20f), NestedScrollSource.UserInput)
        suspend fun fling(x: Float) = strip.onPostFling(Velocity.Zero, Velocity(x, 100f))
        for (x in listOf(-50f, 0f, 50f)) {
            assertEquals(Offset(x, 0f), drag(x))
            assertEquals(Velocity(x, 0f), fling(x))
        }
        // Once all hours fit, the same swipe should reach the pager.
        scrollable = false
        assertEquals(Offset.Zero, drag(-50f))
        assertEquals(Velocity.Zero, fling(50f))
    }
}
