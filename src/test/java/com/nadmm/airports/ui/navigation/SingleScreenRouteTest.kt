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

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import com.nadmm.airports.data.DatabaseType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleScreenRouteTest {
    private val home = SingleScreenRoute.Home

    private fun restore(vararg pages: SingleScreenRoute): NavBackStack<SingleScreenRoute> {
        val stack = NavBackStack<SingleScreenRoute>(home)
        for (page in pages) assertTrue(stack.openFrom(stack.last(), page))
        val serializer = NavBackStackSerializer<SingleScreenRoute>()
        return Json.decodeFromString(serializer, Json.encodeToString(serializer, stack)).also {
            assertEquals(stack.toList(), it.toList())
        }
    }

    @Test fun onlyTemporaryDestinationsStayInTheHostAndOnlyHomeCanOpenThem() {
        for (type in listOf(DatabaseType.LIBRARY, DatabaseType.PROCEDURES, DatabaseType.OBSTACLES, null)) {
            val navigation = SingleScreenNavigation(type)
            val pages = DrawerDestination.entries.mapNotNull(navigation.drawer::route)
            assertEquals(
                listOf(SingleScreenRoute.Settings, SingleScreenRoute.Downloads(type != null), SingleScreenRoute.About),
                pages,
            )
            assertEquals(SingleScreenRoute.Downloads(type != null, type), navigation.downloads)
            for (page in pages + navigation.downloads) {
                val stack = restore(page)
                assertFalse(stack.openFrom(home, page))
                for (next in pages + navigation.downloads) assertFalse(stack.openFrom(page, next))
                stack.popPage()
                stack.popPage()
                assertEquals(home, stack.single())
                assertFalse(stack.openFrom(page, SingleScreenRoute.ChooseHomeAirport))
            }
        }
    }

    @Test fun pickerReturnsThroughSettingsAndCannotBeOpenedTwice() {
        val settings = SingleScreenRoute.Settings
        val picker = SingleScreenRoute.ChooseHomeAirport
        val stack = restore(settings, picker)
        assertFalse(stack.openFrom(settings, picker))
        assertFalse(stack.openFrom(picker, home))
        assertFalse(stack.openFrom(picker, SingleScreenRoute.About))
        stack.popPage()
        assertEquals(settings, stack.last())
        stack.popPage()
        assertEquals(home, stack.single())
        assertFalse(stack.openFrom(home, picker))
        assertFalse(stack.openFrom(home, home))
    }
}
