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

package com.nadmm.airports.ui.navigation

import com.nadmm.airports.AppRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerNavigationTest {
    @Test
    fun catalogPreservesTheExistingOrderAndEachScreenAppearsOnce() {
        val groups = DrawerDestination.sections
        assertEquals(DrawerSection.entries, groups.keys.toList())
        assertEquals(
            listOf(
                DrawerDestination.AIRPORTS, DrawerDestination.WEATHER, DrawerDestination.OBSTACLES,
                DrawerDestination.TFRS, DrawerDestination.LIBRARY, DrawerDestination.CHARTS,
            ),
            groups.getValue(DrawerSection.FLIGHT),
        )
        assertEquals(
            listOf(
                DrawerDestination.SCRATCH_PAD, DrawerDestination.CLOCKS,
                DrawerDestination.E6B, DrawerDestination.CHECKLISTS,
            ),
            groups.getValue(DrawerSection.TOOLS),
        )
        assertEquals(
            listOf(DrawerDestination.SETTINGS, DrawerDestination.DOWNLOADS, DrawerDestination.ABOUT),
            groups.getValue(DrawerSection.APP),
        )
        assertEquals(13, DrawerDestination.entries.distinctBy { it.label }.size)
    }

    @Test
    fun onlyTheTenMainDestinationsCanReplaceTheRoot() {
        val main = DrawerDestination.entries.filter { it.section != DrawerSection.APP }
        assertEquals(AppRoute.entries.filter { it.isMain }, main.map { it.route })
        assertTrue(DrawerDestination.sections.getValue(DrawerSection.APP).all { it.route == null })
    }

    @Test
    fun selectingTheActiveScreenNeverConfirmsOrRelaunchesIt() {
        for (current in DrawerDestination.entries) {
            assertFalse(current.shouldOpenFrom(current) { error("Unexpected exit confirmation") })
        }
    }

    @Test
    fun temporaryVisitsPreserveTheScreenWithoutPromptingAboutTimers() {
        val visits = DrawerDestination.entries.filterNot { it.replacesScreen }
        assertEquals(
            listOf(DrawerDestination.SETTINGS, DrawerDestination.DOWNLOADS, DrawerDestination.ABOUT),
            visits,
        )
        for (visit in visits) {
            assertTrue(visit.shouldOpenFrom(DrawerDestination.CLOCKS) { error("Timers should continue") })
        }
    }

    @Test
    fun leavingClocksOffersTheSpecificDestinationAndWaitsForConfirmation() {
        for (target in DrawerDestination.entries.filter { it.replacesScreen && it != DrawerDestination.CLOCKS }) {
            val prompts = mutableListOf<DrawerDestination>()
            val proceed = target.shouldOpenFrom(DrawerDestination.CLOCKS) { prompts.add(it) }
            assertFalse(proceed)
            assertEquals(listOf(target), prompts)
            assertTrue(target.shouldOpenFrom(DrawerDestination.CLOCKS) { false })
        }
    }
}
