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

package com.nadmm.airports.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlightIntelMenusTest {
    private val edit = MenuAction("Edit") { error("Unexpected edit") }
    private val share = MenuAction("Share") { error("Unexpected share") }
    private val delete = MenuAction("Delete", destructive = true) { error("Unexpected delete") }
    private val clear = MenuAction("Clear", enabled = false, destructive = true) { error("Unexpected clear") }

    @Test fun destructiveActionsComeLastAndVisibleActionsKeepTheirOrder() {
        val groups = listOf(delete, edit, clear, share).menuGroups()
        assertEquals(listOf(listOf(edit, share), listOf(delete, clear)), groups)
    }

    @Test fun menusWithOneKindOfActionHaveNoEmptyGroups() {
        assertEquals(listOf(listOf(edit, share)), listOf(edit, share).menuGroups())
        assertEquals(listOf(listOf(delete)), listOf(delete).menuGroups())
        assertEquals(listOf(listOf(clear)), listOf(clear).menuGroups())
        assertTrue(emptyList<MenuAction>().menuGroups().isEmpty())
    }
}
