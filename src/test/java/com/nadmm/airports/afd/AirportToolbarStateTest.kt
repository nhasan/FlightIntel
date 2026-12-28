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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AirportToolbarStateTest {
    private val toolbar = AirportToolbarState()
    private val airport = "KTTN · Trenton Mercer"

    @Test fun airportIdentityOnlyAppearsWhileTheDetailsHeaderIsHidden() {
        assertEquals("Airport Details", toolbar.title)
        assertNull(toolbar.subtitle)
        toolbar.showDetails(airport)
        assertEquals("Airport Details", toolbar.title)
        assertEquals(airport, toolbar.subtitle)
        toolbar.showDetails()
        assertNull(toolbar.subtitle)
    }

    @Test fun childPagesClearTheAirportSubtitleAndBackRestoresTheCurrentPage() {
        toolbar.showDetails(airport)
        toolbar.showPage("Runway 06/24")
        assertEquals("Runway 06/24", toolbar.title)
        assertNull(toolbar.subtitle)
        toolbar.showPage("ILS · Runway 06")
        assertEquals("ILS · Runway 06", toolbar.title)
        assertNull(toolbar.subtitle)
        toolbar.showPage("Runway 06/24")
        assertEquals("Runway 06/24", toolbar.title)
        assertNull(toolbar.subtitle)
        toolbar.showDetails(airport)
        assertEquals("Airport Details", toolbar.title)
        assertEquals(airport, toolbar.subtitle)
    }
}
