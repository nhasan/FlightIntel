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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ObstacleSymbolTest {
    private fun row(agl: Int, count: Int, lighting: String?) =
        ObstacleRow(1, 37.0, -122.0, agl, 2100, "TOWER", count, lighting, null, null, null, null)

    @Test fun allEightCombinationsHaveSeparateReusableShapes() {
        val symbols = ObstacleSymbols(1f)
        val indices = mutableSetOf<Int>()
        for (agl in listOf(999, 1000)) {
            for (count in 1..2) {
                for (light in listOf(null, "R")) {
                    val shape = symbols[row(agl, count, light)]
                    assertSame(shape, symbols[agl == 1000, light == "R", count > 1])
                    assertSame(shape, symbols[row(agl, if (count == 2) 5 else 1, light ?: "N")])
                    assertEquals(if (agl == 1000) 20f else 14f, shape.height)
                    assertEquals(if (light == "R") 6.5f else 0f, shape.rays)
                    assertEquals(if (count == 2) shape.half * 1.9f else shape.half, shape.halfWidth, .001f)
                    assertTrue(indices.add(shape.kind))
                }
            }
        }
        assertEquals((0..7).toSet(), indices)
    }

    @Test fun cachedImagesCoverTheRaysAndBaseHalosAtFractionalDensity() {
        val symbols = ObstacleSymbols(2.625f)
        val unlit = symbols[false, false, false]
        assertEquals(Offset(22f, 47f), unlit.anchor)
        assertEquals(44, unlit.widthPx)
        assertEquals(58, unlit.heightPx)

        val group = symbols[true, true, true]
        assertEquals(Offset(58f, 80f), group.anchor)
        assertEquals(116, group.widthPx)
        assertEquals(91, group.heightPx)
        assertTrue(group.anchor.x > group.offset + group.rays + group.halo)
        assertTrue(group.anchor.y > group.height + group.rays + group.halo)
        assertTrue(group.heightPx - group.anchor.y > group.dot + group.halo)
    }

    @Test fun emphasisScalesTheSymbolAndKeepsTheOutlineThickness() {
        val item = row(1000, 2, "R")
        val plain = ObstacleSymbols(1f)[item]
        val highlighted = ObstacleSymbols(1f, 1.3f)[item]
        val selected = ObstacleSymbols(1f, 1.6f)[item]
        assertEquals(26f, highlighted.height)
        assertEquals(32f, selected.height)
        assertEquals(10.4f, selected.rays, .001f)
        assertEquals(3.2f, selected.dot)
        assertEquals(plain.halo, selected.halo)
    }

    @Test fun collisionCellsUseTenDpTruncatedToProjectedPixels() {
        val grid = ObstacleGrid(pixelsPerDp = 2.625f)
        grid.reset(200, 100)
        assertTrue(grid.reserve(0, 0))
        assertFalse(grid.reserve(25, 25))
        assertTrue(grid.reserve(26, 0))
        assertTrue(grid.reserve(0, 26))
    }

    @Test fun eachCellKeepsItsFirstRowAndResetsOnPanAndResize() {
        val grid = ObstacleGrid(pixelsPerDp = 1f)
        grid.reset(110, 70)
        assertTrue(grid.reserve(0, 0))
        assertFalse(grid.reserve(9, 9))
        assertTrue(grid.reserve(10, 0))
        assertTrue(grid.reserve(0, 10))
        assertTrue(grid.reserve(110, 70))
        grid.reset(110, 70)
        assertTrue(grid.reserve(9, 9))
        assertFalse(grid.reserve(0, 0))
        grid.reset(70, 110)
        assertTrue(grid.reserve(70, 110))
        grid.reset(25, 25)
        assertTrue(grid.reserve(0, 0))
        grid.reset(1000, 900)
        assertTrue(grid.reserve(1000, 900))
    }
}
