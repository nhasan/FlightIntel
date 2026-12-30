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

package com.nadmm.airports.aeronav

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.Instant

class ChartSelectionTest {
    private val cycle = ProcedureCycle("2613", Instant.EPOCH, Instant.EPOCH.plusSeconds(100))
    private val index = VolumeIndex().apply {
        add("NE-2", "TTN", "a.pdf", "")
        add("SW-2", "SJC", "b.pdf", "")
    }
    private val catalog = requireNotNull(index.catalog(cycle, "TTN"))
    private val lookup = ChartSelection.Airport("SJC", "KSJC", "SW-2")
    private val selection = ChartSelection(cycle.code, lookup, ChartSelection.Action("NE-2", delete = true))

    @Test fun aSettingsReturnReordersTheSameVolumesAndKeepsTheSelection() {
        val moved = catalog.withHome("SJC")
        assertEquals("SW-2", moved.home)
        assertEquals(listOf("SW-2", "NE-2"), moved.volumes.map { it.code })
        assertSame(catalog.volume("SW-2"), moved.volumes.first())
        assertSame(moved, moved.withHome("SJC"))
        assertEquals(listOf("NE-2", "SW-2"), moved.withHome(null).volumes.map { it.code })
        assertNull(moved.withHome("TEST").home)
        val restored = Json.decodeFromString<ChartSelection>(Json.encodeToString(selection))
        assertEquals(selection, restored.inCatalog(moved))
    }

    @Test fun aDifferentCycleCannotReuseAHighlightConfirmationOrRetry() {
        val next = requireNotNull(index.catalog(cycle.copy(code = "2701"), "TTN"))
        assertEquals(ChartSelection("2701"), selection.inCatalog(next))
        assertEquals(emptySet<String>(), next.retryVolumes(cycle.code, listOf("NE-2")))
        assertEquals(setOf("SW-2"), catalog.retryVolumes(cycle.code, listOf("SW-2", "XX")))
    }

    @Test fun aRepairRechecksTheVolumeAndItsAirportIndependently() {
        val revised = VolumeIndex().apply { add("NE-2", "SJC", "b.pdf", "") }
        val moved = requireNotNull(revised.catalog(cycle, null))
        assertEquals(selection.copy(airport = null), selection.inCatalog(moved))
        val reduced = VolumeIndex().apply { add("SW-2", "SJC", "b.pdf", "") }
        val removed = requireNotNull(reduced.catalog(cycle, null))
        assertEquals(selection.copy(pending = null), selection.inCatalog(removed))
    }
}
