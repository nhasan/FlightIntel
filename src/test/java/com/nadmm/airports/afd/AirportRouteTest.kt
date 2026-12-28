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

package com.nadmm.airports.afd

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportRouteTest {
    private val airport = AirportRoute.Details("16269.*A")
    private val runway = AirportRoute.Runway("10/28")
    private val system = AirportRoute.Ils("28", "ILS/DME")
    private val nearby = AirportRoute.NearbyNavaids
    private val navaid = AirportRoute.Navaid(AirportDestination.Navaid(123L, "SYR", "VORTAC", "SYRACUSE"))

    private fun restore(vararg pages: AirportRoute): NavBackStack<AirportRoute> {
        val stack = NavBackStack<AirportRoute>(airport)
        for (page in pages) assertTrue(stack.openFrom(stack.last(), page))
        val serializer = NavBackStackSerializer<AirportRoute>()
        return Json.decodeFromString(serializer, Json.encodeToString(serializer, stack)).also {
            assertEquals(stack.toList(), it.toList())
        }
    }

    @Test fun restoredLandingSystemGoesBackToItsRunwayThenAirport() {
        val stack = restore(runway, system)
        assertEquals("ILS/DME · Runway 28", (stack.last() as AirportRoute.Ils).title(compact = false))
        stack.popPage()
        assertEquals("Runway 10/28", (stack.last() as AirportRoute.Runway).title())
        stack.popPage()
        stack.popPage()
        assertEquals(airport, stack.single())
    }

    @Test fun selectedEndHelipadAndBothCommunicationsEntryPointsSurviveRecreation() {
        assertEquals("06 LOC", AirportRoute.Ils("06", "LOCALIZER").title(compact = true))
        assertEquals("Helipad H1", (restore(AirportRoute.Runway("H1")).last() as AirportRoute.Runway).title())
        for (contacts in listOf(true, false)) {
            val page = AirportRoute.Communications(contacts)
            assertEquals(page, restore(page).last())
        }
    }

    @Test fun fssOutletBypassesNearbyWhileAListOrMapVisitReturnsThere() {
        val direct = restore(navaid)
        direct.popPage()
        assertEquals(airport, direct.single())
        val fromNearby = restore(nearby, navaid)
        fromNearby.popPage()
        assertEquals(nearby, fromNearby.last())
    }

    @Test fun doubleTapsAndOutgoingCallbacksCannotPushAnotherEntry() {
        val stack = mutableListOf<AirportRoute>(airport)
        assertTrue(stack.openFrom(airport, runway))
        assertFalse(stack.openFrom(airport, runway))
        assertFalse(stack.openFrom(airport, nearby))
        assertTrue(stack.openFrom(runway, system))
        assertFalse(stack.openFrom(runway, system))
        stack.popPage()
        stack.popPage()
        assertFalse(stack.openFrom(runway, system))
        assertEquals(airport, stack.single())
    }

    @Test fun invalidKeysOrParentsCannotChangeTheStack() {
        val stack = mutableListOf<AirportRoute>(airport)
        assertFalse(stack.openFrom(airport, airport))
        assertFalse(stack.openFrom(airport, system))
        assertFalse(stack.openFrom(airport, AirportRoute.Runway(" ")))
        assertFalse(stack.openFrom(airport, AirportRoute.Navaid(navaid.station.copy(rowId = 0))))
        assertFalse(stack.openFrom(airport, AirportRoute.Navaid(navaid.station.copy(ident = ""))))
        assertTrue(stack.openFrom(airport, runway))
        assertFalse(stack.openFrom(runway, navaid))
        assertFalse(stack.openFrom(runway, system.copy(end = "")))
        assertFalse(stack.openFrom(runway, system.copy(system = "")))
        assertEquals(listOf(airport, runway), stack)
        val empty = AirportRoute.Details("")
        assertFalse(mutableListOf<AirportRoute>(empty).openFrom(empty, nearby))
    }
}
