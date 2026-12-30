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

package com.nadmm.airports.tfr

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import com.nadmm.airports.tfr.TfrList.Altitude
import com.nadmm.airports.tfr.TfrList.AltitudeType.MSL
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrShape
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TfrDetailRendererTest {
    private fun area(name: String) = TfrArea(name, null, null, null, null, null, null, arrayListOf())

    private fun box(
        area: TfrArea? = null, size: Double = 1.0, longitude: Double = 0.0,
        floor: Int = 0, start: Long = 0, end: Long = 300,
    ): TfrShape {
        val west = (longitude - size + 180).mod(360.0) - 180
        val east = (longitude + size + 180).mod(360.0) - 180
        return TfrShape(
            doubleArrayOf(-size, -size, size, size), doubleArrayOf(west, east, east, west),
            Altitude(floor, MSL), Altitude(floor + 1500, MSL), start, end, area = area,
        )
    }

    private fun footprints(vararg blocks: TfrShape): List<TfrFootprint> {
        val row = TfrRow(Tfr().apply { shapes.addAll(blocks) })
        return row.shapes.map { TfrFootprint(row, it) }
    }

    @Test fun selectedOuterAreaKeepsTheInnerSurfaceOutlineThickerAndLast() {
        val ground = box(area("Inner"), size = 0.2)
        val outer = box(area("Outer"), floor = 1500)
        val outlines = footprints(ground, outer).detailOutlines()
        val statuses = mapOf(ground to TfrStatus.ACTIVE, outer to TfrStatus.UPCOMING)
        val [first, last] = outlines.map { it.style(statuses, outer.area) }
        assertEquals(TfrDetailStyle(TfrStatus.UPCOMING, selected = true), first)
        assertEquals(TfrDetailStyle(TfrStatus.ACTIVE, surface = true), last)
        assertEquals(112 / 255f, first.fillAlpha)
        assertEquals(64 / 255f, last.fillAlpha)
        assertFalse(footprints(ground).detailOutlines().single().surface)
    }

    @Test fun sharedBoundaryKeepsBothLinksAndTheHighestPriorityStatusThroughExpiry() {
        val early = box(area("Area A"), end = 100)
        val late = box(area("Area B"), floor = 1500, start = 200)
        val blocks = footprints(late, early)
        val outline = blocks.detailOutlines().single()
        assertEquals(listOf(late.area, early.area), outline.blocks.map { it.shape }.linkedAreas())
        fun at(now: Long) = outline.style(
            blocks.associate { it.shape to it.schedules.timingAt(now).status }, late.area,
        )
        assertEquals(TfrStatus.ACTIVE, at(99).status)
        assertEquals(TfrStatus.UPCOMING, at(100).status)
        assertEquals(TfrStatus.ACTIVE, at(200).status)
        assertEquals(TfrDetailStyle(TfrStatus.EXPIRED, selected = true), at(300))
        assertTrue(blocks.overviewOutlines(null, 300).isEmpty())
    }

    @Test fun selectionFollowsEveryLinkedBoundaryWithoutMatchingOtherAreasByName() {
        val linked = area("Published name")
        val west = box(linked, longitude = -4.0)
        val east = box(linked, longitude = 4.0)
        val sameName = box(area("Published name"))
        val unknown = box(longitude = 8.0)
        val shapes = listOf(west, east, sameName, unknown)
        val statuses = shapes.associateWith { TfrStatus.CHECK }
        val outlines = footprints(west, east, sameName, unknown).detailOutlines()
        assertEquals(listOf(west, east), outlines.filter { it.style(statuses, linked).selected }
            .map { it.footprint.shape })
        assertTrue(outlines.none { it.style(statuses, null).selected })
        val sections = TfrMapLabels.place(shapes).flatMap { it.sections(statuses, linked) { emptyList() } }
        assertEquals(2, sections.count { it.selected })
        assertEquals(1, sections.count { it.name == linked.label && !it.selected })
        assertFalse(sections.single { it.name == null }.selected)
    }

    @Test fun identicalPublishedNamesOnOneBoundaryKeepSeparateAreaLinks() {
        val first = box(area("Security"))
        val second = box(area("Security"))
        val label = TfrMapLabels.place(listOf(first, second)).single()
        val statuses = label.shapes.associateWith { TfrStatus.ACTIVE }
        val sections = label.sections(statuses, second.area) { emptyList() }
        assertEquals(listOf(first.area, second.area), label.shapes.linkedAreas())
        assertEquals(listOf(false, true), sections.map { it.selected })
        assertEquals(listOf("Security", "Security"), sections.map { it.name })
    }

    @Test fun mixedLabelUnderlinesOnlyTheLinkedHeadingAndKeepsLimitsAndTimesInOrder() {
        val lower = box(area("Area A"))
        val upper = box(area("Area B"), floor = 1500)
        val label = TfrMapLabels.place(listOf(lower, upper)).single()
        val statuses = mapOf(lower to TfrStatus.EXPIRED, upper to TfrStatus.CHECK)
        val text = label.sections(statuses, lower.area) { listOf("Window", "Window") }.mapText()
        assertEquals(listOf(
            "Area B", "Check schedule · 1,500–3,000 ft MSL", "Window",
            "Area A", "Expired · SFC–1,500 ft MSL", "Window",
        ), text.text.lines())
        val underline = text.spanStyles.single { it.item.textDecoration == TextDecoration.Underline }
        assertEquals("Area A", text.text.substring(underline.start, underline.end))
        assertEquals(FontWeight.Bold, underline.item.fontWeight)
        assertEquals(4, text.spanStyles.count { it.item.fontSize == 0.85.em })
    }

    @Test fun titlePreservesAcronymsAndOmitsRepeatedAndMissingLines() {
        val tfr = Tfr().apply {
            notamId = "6/1234"
            name = "  6/1234  "
            type = "VIP/UAS SECURITY"
        }
        val text = tfr.mapTitle("Now")
        assertEquals("6/1234\nVIP/UAS Security\nNow", text.text)
        assertEquals(FontWeight.Bold, text.spanStyles.first().item.fontWeight)
        assertEquals(0.85.em, text.spanStyles.last().item.fontSize)
        assertTrue(Tfr().mapTitle("").isEmpty())
    }

    @Test fun nestedDateLineLabelsStayOnTheirOwnSidesOfTheInnerBoundary() {
        val outer = box(size = 0.5, longitude = 179.98, floor = 1500)
        val inner = box(size = 0.1, longitude = -179.85)
        assertTrue(TfrMapLabels.encloses(outer, inner))
        assertEquals(TfrMapLabels.area(box(size = 0.5)), TfrMapLabels.area(outer), 1e-9)
        for (shapes in listOf(listOf(inner, outer), listOf(outer, inner))) {
            val labels = TfrMapLabels.place(shapes)
            assertEquals(2, labels.size)
            for (label in labels) {
                assertTrue(abs(label.longitude) in 179.4..180.0)
                val inInner = abs(label.longitude + 179.85) < 0.1 && abs(label.latitude) < 0.1
                assertEquals(label.shapes.single() === inner, inInner)
            }
        }
    }

    @Test fun leaderUsesClosestEdgeAndStaysHiddenOnTheAnchor() {
        val bounds = Rect(10f, 20f, 50f, 40f)
        assertEquals(Offset(10f, 28f), bounds.leaderEnd(Offset(4f, 28f)))
        assertEquals(Offset(50f, 40f), bounds.leaderEnd(Offset(90f, 80f)))
        assertEquals(bounds.center, bounds.leaderEnd(bounds.center))
    }
}
