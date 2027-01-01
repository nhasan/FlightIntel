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

package com.nadmm.airports.afd.communications

import com.nadmm.airports.afd.AirportCenters
import com.nadmm.airports.data.DatabaseManager.Airports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactsTest {
    @Test fun centerContactUsesTheResponsibleOfficeAndRetainsOlderSingleCenterData() {
        fun offices(vararg fields: Pair<String, String>): Map<Facility, List<String>> {
            val centers = AirportCenters(fields.toMap()::get)
            return controlFacilities("09A", RadioCalls(), centers.contactId)
        }
        val boundary = Airports.BOUNDARY_ARTCC_ID to "ZTL"
        val current = offices(boundary, Airports.RESPONSIBLE_ARTCC_ID to "ZME")
        assertEquals(listOf("Memphis Center"), current[Facility("ZME", "ARTCC")])
        assertFalse(Facility("ZTL", "ARTCC") in current)
        assertEquals(listOf("Atlanta Center"), offices(boundary)[Facility("ZTL", "ARTCC")])
        val missing = offices(boundary, Airports.RESPONSIBLE_ARTCC_ID to "", Airports.RESPONSIBLE_ARTCC_NAME to "Memphis")
        assertFalse(missing.keys.any { it.type == "ARTCC" })
    }

    @Test fun approachAndDepartureUseTheSameFacilityKeyOrder() {
        val offices = controlFacilities(
            "TST", RadioCalls("Test", "New York", "Philadelphia", "Syracuse", "Socal"), "ZNY",
        )
        assertEquals(listOf("New York approach"), offices[Facility("N90", "TRACON")])
        assertEquals(listOf("Philadelphia departure"), offices[Facility("PHL", "ATCT")])
        assertEquals(listOf("Syracuse secondary approach"), offices[Facility("SYR", "ATCT")])
        assertEquals(listOf("Socal secondary departure"), offices[Facility("SCT", "TRACON")])
        assertEquals(listOf("New York Center"), offices[Facility("ZNY", "ARTCC")])
        assertEquals(listOf("Test Tower"), offices[Facility("TST", "ATCT")])
        assertFalse(Facility("ATCT", "PHL") in offices)
    }

    @Test fun sharedControllersAreListedOnceWithBothPurposes() {
        val offices = controlFacilities("SYR", RadioCalls("Syracuse", "Syracuse", "Syracuse"), "")
        assertEquals(listOf("Syracuse Tower", "Syracuse approach and departure"), offices.values.single())
        assertTrue(controlFacilities("", RadioCalls(approach = "Not mapped"), "").isEmpty())
        assertEquals(listOf("GCC ATC office"), controlFacilities("GCC", RadioCalls(), "").values.single())
    }

    @Test fun sharedPhoneKeepsManagerOwnerAndEveryOffice() {
        val groups = Contacts().apply {
            add(ContactSection.AIRPORT, "Manager", "(609) 555-0100")
            add(ContactSection.AIRPORT, "Owner", "1-609-555-0100")
            add(ContactSection.AIRPORT, "Manager", "609-555-0100")
            office(ContactSection.ATC, "Test Tower", Office("609-555-0111", "609-555-0112", "0730-1600"))
            office(ContactSection.REGIONAL, "Eastern region", Office("609-555-0111", "", ""))
        }.groups()
        val manager = groups.getValue(ContactSection.AIRPORT).single()
        assertEquals("6095550100", manager.dial)
        assertEquals(listOf("Manager", "Owner"), manager.roles.map { it.label })
        val [duty, business] = groups.getValue(ContactSection.ATC)
        assertEquals(listOf("Test Tower", "Eastern region"), duty.roles.map { it.label })
        assertTrue(duty.roles.all { it.detail == "Duty office" })
        assertEquals("Business office · 0730-1600", business.roles.single().detail)
        assertFalse(ContactSection.REGIONAL in groups)
    }

    @Test fun flightServiceKeepsBothNumbersOrOnlyThePublishedName() {
        val both = Contacts().apply {
            flightService("FAI", "Fairbanks", "907-555-0100", "1-866-555-0111")
            specialServices("AK", "AAL")
        }.groups()
        assertEquals(setOf(ContactSection.FLIGHT_SERVICE), both.keys)
        val fss = both.values.single()
        assertEquals(listOf("Local office", "Toll-free"), fss.map { it.roles.single().detail })
        assertEquals(listOf("9075550100", "18665550111"), fss.map { it.dial })
        val station = Contacts().apply { flightService("FAI", "Fairbanks", "", "") }.groups().values.single().single()
        assertEquals("Fairbanks (FAI)", station.roles.single().label)
        assertNull(station.dial)
        assertTrue(Contacts().apply { flightService("", "", "", "") }.groups().isEmpty())
    }

    @Test fun onlyPublishedSpecialServicesForTheRegion() {
        fun roles(state: String, region: String) = Contacts().apply { specialServices(state, region) }
            .groups()[ContactSection.REGIONAL].orEmpty().associate { it.roles.single().label to it.dial }
        assertEquals(mapOf("Medevac flights only" to "18775434733"), roles("CA", "AWP"))
        val east = roles("NJ", "AEA")
        assertEquals(2, east.size)
        assertEquals("7037713476", east["Washington FRZ flight plans"])
        assertTrue(roles("AK", "AAL").isEmpty())
    }

    @Test fun phoneActionsOnlyUseOneRecognizedNumber() {
        assertEquals("18009927433", dialNumber("1-800-WX-BRIEF"))
        assertEquals("6095550122", dialNumber("C609-555-0122"))
        assertEquals("6095550122", dialNumber("(609) 555-0122"))
        for (text in listOf("", " ", "000-000-0000", "DSN 555-0155", "LC555-0155", "555-0100/0144",
            "609-555-0100 EXT 1", "609-555-0100;609-555-0101", "not listed")) {
            assertNull(text, dialNumber(text))
        }
        val dsn = Contacts().apply { add(ContactSection.ATC, "ATIS", "DSN 555-0155") }.groups().values.single().single()
        assertEquals("DSN 555-0155", dsn.phone)
        assertNull(dsn.dial)
    }

    @Test fun extensionRemainsReadOnlyBesideADialableOfficeWithTheSameBaseNumber() {
        val contacts = Contacts().apply {
            add(ContactSection.AIRPORT, "Manager", "609-555-0100 EXT 2")
            add(ContactSection.AIRPORT, "Owner", "(609) 555-0100")
        }.groups().getValue(ContactSection.AIRPORT)
        val [manager, owner] = contacts
        assertEquals("609-555-0100 EXT 2", manager.phone)
        assertNull(manager.dial)
        assertEquals("(609) 555-0100", owner.phone)
        assertEquals("6095550100", owner.dial)
    }

    @Test fun clearanceInstructionsPreserveConditionsAndNeverGuessAbbreviatedNumbers() {
        val source = "FOR CD CTC TEST APCH AT 609-555-0101/0123, WHEN APCH CLSD CTC TEST ARTCC AT (800) 555-0102."
        val instruction = ClearanceInstruction(source)
        assertEquals(source, instruction.text)
        assertNull(instruction.contact)
        assertEquals(listOf("609-555-0101", "(800) 555-0102"), instruction.phones)
        assertTrue(ClearanceInstruction("FOR CD KEY FREQ 121.725 4 TIMES.").phones.isEmpty())
    }

    @Test fun simpleClearanceRowsKeepTheConditionAndDoNotRepeatThePhone() {
        val closed = ClearanceInstruction("FOR CD WHEN ATCT IS CLSD CTC PHL APCH AT (800) 555-0102.")
        assertEquals(ContactRole("PHL Approach", "When tower is closed"), closed.contact?.roles?.single())
        assertEquals("8005550102", closed.contact?.dial)
        val standard = ClearanceInstruction("FOR CD CTC SYRACUSE APCH AT 315-555-0102.")
        assertEquals(ContactRole("Syracuse Approach"), standard.contact?.roles?.single())
        assertNull(ClearanceInstruction("FOR CD CTC TEST ARTCC AT 609-555-0102/0110.").contact)
        assertNull(ClearanceInstruction("FOR CD CTC TEST APCH AT 609-555-0102 MON-FRI.").contact)
    }

    @Test fun conditionalClearanceKeepsOneDialActionPerDistinctNumber() {
        val text = "DAY 609-555-0101, NIGHT (609) 555-0102, WEEKENDS (609) 555-0101."
        val instruction = ClearanceInstruction(text)
        assertNull(instruction.contact)
        assertEquals(text, instruction.text)
        assertEquals(listOf("609-555-0101", "(609) 555-0102"), instruction.phones)
        assertEquals(listOf("6095550101", "6095550102"), instruction.phones.map(::dialNumber))
    }
}
