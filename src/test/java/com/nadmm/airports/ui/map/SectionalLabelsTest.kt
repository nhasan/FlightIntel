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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionalLabelsTest {
    private val viewport = Rect(0f, 0f, 360f, 480f)
    private val full = SectionalBlock(listOf("ALPINE (KZZZ)", "CT 118.1★ 🅒", "321 *L 24"), 10.0)
    private val marker = object : SectionalMarker("123A", "KZZZ") {
        override val details = listOf(full)
    }.apply { center = Offset(168.25f, 148.75f) }
    private val markers = listOf(marker)

    private fun layout(width: Float, card: Rect? = null, selected: String? = null) {
        layoutSectionalLabels(markers, viewport, null, selected, 10.0, { lines ->
            if (lines.size == 1) 29.5f else width
        }, card)
    }

    @Test fun inverseCtafOccupiesOneDiskAfterTheFrequencyAndAnyPartTimeStar() {
        for (line in listOf("CT 118.1★ 🅒", "122.8 🅒", "6 L 24  122.8 🅒")) {
            val slot = ctafPlaceholder(line).single()
            assertEquals("🅒", line.substring(slot.start, slot.end))
            assertEquals(line.length, slot.end)
            assertEquals(12.sp, slot.item.width)
            assertEquals(slot.item.width, slot.item.height)
        }
        assertTrue(ctafPlaceholder("CT 118.1★").isEmpty())
        assertTrue(ctafPlaceholder("UNICOM 122.8").isEmpty())
    }

    @Test fun newTextMetricsCanChangeTheDetailWithoutReplacingTheMarker() {
        layout(125.25f)
        assertSame(full, marker.visibleBlock)
        assertEquals(131.25f, marker.bounds.width, .001f)
        val oldEdge = Offset(marker.bounds.right - 2f, marker.bounds.center.y)
        assertEquals(marker.id, pickFacility(markers, oldEdge, null))

        layout(360f)
        assertSame(marker.identifier, marker.visibleBlock)
        assertEquals(35.5f, marker.bounds.width, .001f)
        assertNull(pickFacility(markers, oldEdge, null))

        layout(140.5f)
        assertSame(full, marker.visibleBlock)
        assertEquals(146.5f, marker.bounds.width, .001f)
    }

    @Test fun sectionalDetailsMoveAboveTheSymbolToClearTheScaleAndCredit() {
        marker.center = Offset(150f, viewport.bottom - 90f)
        layout(125f)
        assertSame(full, marker.visibleBlock)
        assertTrue(marker.bounds.bottom < marker.center.y)
        assertEquals(marker.id, pickFacility(markers, marker.bounds.center, null))
        assertNull(pickFacility(markers, Offset(150f, viewport.bottom - 34f), null))
    }

    @Test fun movingTheSameLabelKeepsDrawingAndTapsOnTheCurrentSideOfTheSymbol() {
        layout(125.25f)
        val original = marker.bounds
        val pan = Offset(.375f, -.625f)
        marker.center += pan
        layout(125.25f)
        assertEquals(original.translate(pan), marker.bounds)

        val card = Rect(40f, 182f, 326f, 270f)
        layout(125.25f, card, marker.id)
        assertSame(full, marker.visibleBlock)
        assertFalse(marker.bounds.overlaps(card))
        assertEquals(SELECTED_RADIUS * 2, marker.symbol.width, .001f)
        assertEquals(marker.id, pickFacility(markers, marker.bounds.center, null))
        assertNull(pickFacility(markers, original.center + pan, marker.id))
    }

    @Test fun hidingAndRestoringTheLabelNeverHidesTheSymbolOrLeavesAnOldTapTarget() {
        layout(120f)
        val label = marker.bounds
        layout(120f, Rect(marker.center, 50f))
        assertNull(marker.visibleBlock)
        assertEquals(Rect.Zero, marker.bounds)
        assertEquals(Rect(marker.center, SYMBOL_HALO), marker.symbol)
        assertNull(pickFacility(markers, label.center, null))
        assertEquals(marker.id, pickFacility(markers, marker.center, null))

        layout(120f)
        assertSame(full, marker.visibleBlock)
        assertEquals(label, marker.bounds)
        assertEquals(marker.id, pickFacility(markers, label.center, null))
    }

    @Test fun fractionalClearanceBesideTheOriginKeepsANeighborsFieldFigures() {
        // Nearby Airports at KSJC, one zoom step out. KPAO clears the origin by less than half a dp.
        val origin = Offset(205.7f, 355f)
        val figures = SectionalBlock(listOf("KLVK", "399 *L 52"), 7.0)
        val livermore = object : SectionalMarker("1", "KLVK") {
            override val details = listOf(figures)
        }.apply { center = Offset(220.6f, 297.5f) }
        val paloAlto = object : SectionalMarker("2", "KPAO") {
            override val details = emptyList<SectionalBlock>()
        }.apply { center = Offset(179.8f, 337.9f) }
        val airports = listOf(livermore, paloAlto)
        val widths = mapOf("KLVK" to 27f, "KPAO" to 29f, "399 *L 52" to 47f)
        layoutSectionalLabels(airports, viewport, origin, null, 7.5, { it.maxOf(widths::getValue) })

        assertSame(figures, livermore.visibleBlock)
        assertSame(paloAlto.identifier, paloAlto.visibleBlock)
        assertTrue(paloAlto.bounds.top > paloAlto.symbol.bottom)
        assertEquals(.4f, origin.x - 8f - paloAlto.bounds.right, .001f)
        assertFalse(livermore.bounds.overlaps(paloAlto.bounds))
        assertEquals(livermore.id, pickFacility(airports, livermore.bounds.center, null))
    }
}
