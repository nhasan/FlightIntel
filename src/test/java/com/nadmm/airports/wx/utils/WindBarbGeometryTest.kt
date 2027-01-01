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

package com.nadmm.airports.wx.utils

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WindBarbGeometryTest {
    private class Trace(geometry: WindBarbGeometry, speed: Int) {
        val lines = mutableListOf<Pair<Offset, Offset>>()
        val flags = mutableListOf<Triple<Offset, Offset, Offset>>()

        init {
            geometry.trace(WindBarb(360, speed),
                line = { start, end -> lines += start to end },
                pennant = { top, tip, base -> flags += Triple(top, tip, base) },
            )
        }
    }

    @Test fun bothSizesRoundOnlyTheSymbolAndCarryPastFiftyKnots() {
        for (geometry in WindBarbGeometry.entries) {
            val full = Trace(geometry, 10).lines.last().second.x
            for (speed in 1..250) {
                val drawing = Trace(geometry, speed)
                val feathers = drawing.lines.drop(1)
                val rounded = (speed + 2) / 5 * 5
                assertEquals(rounded / 50, drawing.flags.size)
                assertEquals((rounded % 50 + 5) / 10, feathers.size)
                for ([index, feather] in feathers.withIndex()) {
                    val [root, tip] = feather
                    assertEquals(0f, root.x)
                    assertTrue(tip.y < root.y)
                    assertEquals(if (index == rounded % 50 / 10) full / 2 else full, tip.x)
                }
            }
        }
    }

    @Test fun halfBarbIsInsetAndPennantsStartAtTheTipOfTheStaff() {
        for (geometry in WindBarbGeometry.entries) {
            val [staff, half] = Trace(geometry, 5).lines
            assertTrue(half.first.y > staff.second.y)
            val strong = Trace(geometry, 125)
            val [first, second] = strong.flags
            assertEquals(strong.lines.first().second, first.first)
            assertTrue(first.second.x > first.first.x)
            assertTrue(second.first.y > first.third.y)
            assertTrue(strong.lines[1].first.y > second.third.y)
            assertTrue(strong.lines.last().first.y < strong.lines.first().first.y)
        }
    }

    @Test fun calmAndCorruptSpeedsDoNotDrawDirectionalSymbols() {
        for (geometry in WindBarbGeometry.entries) {
            for (speed in listOf(0, -1, Int.MIN_VALUE, Int.MAX_VALUE - 1, Int.MAX_VALUE)) {
                val drawing = Trace(geometry, speed)
                assertTrue(drawing.lines.isEmpty())
                assertTrue(drawing.flags.isEmpty())
            }
        }
    }
}
