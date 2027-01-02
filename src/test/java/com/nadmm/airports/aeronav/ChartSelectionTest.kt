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

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.content.res.Configuration.ORIENTATION_PORTRAIT
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.ScreenLayout
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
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

    @Test fun regionsKeepHomeFirstWithoutChangingTheVolumesOrTheirTransferTitles() {
        index.add("AK-1", "ANC", "c.pdf", "")
        index.add("SW-1", "DEN", "d.pdf", "")
        index.add("SW-3", "LAX", "e.pdf", "")
        index.add("XX-1", "OTHER", "f.pdf", "")
        val charts = requireNotNull(index.catalog(cycle, "SJC"))
        assertEquals(listOf("Southwest", "Alaska", "Northeast", "XX"), charts.regions.map { it.name })
        val southwest = charts.regions.first()
        assertEquals(listOf("SW-2", "SW-1", "SW-3"), southwest.volumes.map { it.code })
        assertEquals("SW-2 · Southwest", southwest.volumes.first().title)
        assertEquals("XX-1", charts.regions.last().volumes.single().title)
        assertEquals(charts.volumes.toSet(), charts.regions.flatMap { it.volumes }.toSet())
        assertEquals(listOf(southwest), charts.regions.filter(selection::expanded))

        val moved = charts.withHome("TTN")
        assertEquals(listOf("NE", "AK", "SW", "XX"), moved.regions.map { it.code })
        assertEquals(listOf("SW-1", "SW-2", "SW-3"), moved.regions[2].volumes.map { it.code })
        assertSame(southwest.volumes.first(), moved.regions[2].volumes[1])
        assertEquals(listOf(moved.regions.first()), moved.regions.filter(selection::expanded))
    }

    @Test fun lookupOpensTheMatchingRegionAndKeepsIndependentChoicesForThisCycle() {
        val northeast = catalog.regions.first()
        val southwest = catalog.regions.last()
        val folded = selection.setExpanded(northeast, false).setExpanded(southwest, false)
        assertFalse(folded.expanded(northeast))
        assertFalse(folded.expanded(southwest))
        val picked = folded.select("SJC", "KSJC", southwest.volumes.single())
        assertEquals(lookup, picked.airport)
        assertNull(picked.pending)
        assertFalse(picked.expanded(northeast))
        assertTrue(picked.expanded(southwest))
        val restored = Json.decodeFromString<ChartSelection>(Json.encodeToString(picked))
        assertEquals(picked, restored.inCatalog(catalog))
        assertEquals(lookup, restored.setExpanded(southwest, false).airport)
        val reduced = VolumeIndex().apply { add("NE-2", "TTN", "a.pdf", "") }
        assertEquals(mapOf("NE" to false), restored.inCatalog(requireNotNull(reduced.catalog(cycle, null))).regionExpansion)
        val next = requireNotNull(index.catalog(cycle.copy(code = "2701"), "TTN"))
        assertEquals(ChartSelection("2701"), restored.inCatalog(next))
    }

    @Test fun regionIndexUsesTabletPaneWidthAndReservesRoomForEnlargedText() {
        assertEquals(0.dp, ScreenLayout(411, ORIENTATION_LANDSCAPE, 1f).chartIndexWidth(900.dp))
        val portrait = ScreenLayout(720, ORIENTATION_PORTRAIT, 1f)
        assertEquals(0.dp, portrait.chartIndexWidth(719.dp))
        assertEquals(320.dp, portrait.chartIndexWidth(720.dp))
        val largeText = ScreenLayout(800, ORIENTATION_LANDSCAPE, 1.5f)
        assertEquals(0.dp, largeText.chartIndexWidth(1079.dp))
        assertEquals(480.dp, largeText.chartIndexWidth(1080.dp))
        assertEquals(570.dp, largeText.chartIndexWidth(2100.dp))
    }

    @Test fun indexOpensAllByDefaultAndPreservesExplicitChoicesAcrossResizes() {
        val northeast = catalog.regions.first()
        val southwest = catalog.regions.last()
        assertTrue(selection.expanded(northeast))
        assertFalse(selection.expanded(southwest))
        assertTrue(catalog.regions.all { selection.expanded(it, showIndex = true) })
        val folded = selection.setExpanded(northeast, false).setExpanded(southwest, false)
        val jumped = folded.setExpanded(southwest, true)
        for (showIndex in listOf(false, true)) {
            assertFalse(jumped.expanded(northeast, showIndex))
            assertTrue(jumped.expanded(southwest, showIndex))
        }
        assertEquals(lookup, jumped.airport)
        assertEquals(2, catalog.regionListIndex(southwest.code))
        assertEquals(1, catalog.withHome("SJC").regionListIndex(southwest.code))
    }

    @Test fun completionCountsRequireEveryVolumeInTheRequestedGroup() {
        val saved = mapOf("NE-2" to VolumeUsage(1, 234), "other" to VolumeUsage())
        assertEquals(1, catalog.regions.first().volumes.completedCount(saved))
        assertNull(catalog.volumes.completedCount(saved))
        assertEquals(1, catalog.volumes.completedCount(saved + ("SW-2" to VolumeUsage())))
        assertEquals(2, catalog.volumes.completedCount(saved + ("SW-2" to VolumeUsage(1, 123))))
    }

    @Test fun regionProgressNamesTheVolumeCountForAccessibility() {
        assertEquals("1 volume incomplete", volumeCompletion(0, 1))
        assertEquals("1 volume complete", volumeCompletion(1, 1))
        assertEquals("1 of 3 volumes complete", volumeCompletion(1, 3))
    }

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
