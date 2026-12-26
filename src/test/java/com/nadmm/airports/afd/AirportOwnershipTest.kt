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

import com.nadmm.airports.data.DatabaseManager.Airports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportOwnershipTest {
    private fun ownership(
        vararg fields: Pair<String, String>, remarks: List<Pair<String, String>> = emptyList(),
    ): AirportOwnership {
        val row = fields.toMap()
        return airportOwnership(remarks) { row[it].orEmpty().trim() }
    }

    @Test fun ownershipIsIndependentOfPublicAccessAndNoLongerAChildPage() {
        for ([code, label] in mapOf(
            "PU" to "Publicly owned", "PR" to "Privately owned", "MA" to "Air Force owned",
            "MN" to "Navy owned", "MR" to "Army owned", "CG" to "Coast Guard owned",
        )) {
            val data = ownership(Airports.OWNERSHIP_TYPE to code, Airports.FACILITY_USE to "PU")
            assertEquals("$label · Public use", data.summary)
            assertTrue(data.contacts.isEmpty())
            assertNull(data.shared)
        }
        val military = ownership(Airports.OWNERSHIP_TYPE to "CG", Airports.FACILITY_USE to "PR")
        assertEquals("Coast Guard owned · Private use", military.summary)
        assertEquals("Public use", ownership(Airports.FACILITY_USE to "PU").summary)
        assertEquals("Unknown ownership", ownership(Airports.OWNERSHIP_TYPE to "XX").summary)
        assertFalse(otherAirportDetails.any { it.title == "Ownership and contact" })
    }

    @Test fun separateContactsKeepPublishedAddressAndPhoneWithManagerFirst() {
        val data = ownership(
            Airports.OWNER_NAME to "County", Airports.OWNER_ADDRESS to "PO Box 1",
            Airports.OWNER_CITY_STATE_ZIP to "Trenton, NJ 08608", Airports.OWNER_PHONE to "609-555-0100",
            Airports.MANAGER_NAME to "Manager name", Airports.MANAGER_ADDRESS to "100 Airport Rd",
            Airports.MANAGER_CITY_STATE_ZIP to "Ewing, NJ 08628", Airports.MANAGER_PHONE to "(609) 555-0101",
        )
        val [manager, owner] = data.contacts
        assertEquals("Manager", manager.role)
        assertEquals("100 Airport Rd\nEwing, NJ 08628", manager.address)
        assertEquals("(609) 555-0101", manager.phone)
        assertEquals("6095550101", manager.dial)
        assertEquals("Owner", owner.role)
        assertEquals("PO Box 1\nTrenton, NJ 08608", owner.address)
        assertEquals("6095550100", owner.dial)
        assertNull(data.shared)
    }

    @Test fun sharedOfficeRetainsBothNamesAndTheirOwnRemarks() {
        val data = ownership(
            Airports.MANAGER_NAME to "Manager name", Airports.OWNER_NAME to "Flying club",
            Airports.MANAGER_ADDRESS to "1 Airport Rd", Airports.OWNER_ADDRESS to "1 Airport Rd",
            Airports.MANAGER_CITY_STATE_ZIP to "Princeton, NJ", Airports.OWNER_CITY_STATE_ZIP to "Princeton, NJ",
            Airports.MANAGER_PHONE to "609-555-0101", Airports.OWNER_PHONE to "1-609-555-0101",
            remarks = listOf("A11" to "Owner note", "A14" to "Manager note"),
        )
        assertEquals(listOf(
            AirportContact("Manager", "Manager name", remarks = listOf("Manager note")),
            AirportContact("Owner", "Flying club", remarks = listOf("Owner note")),
        ), data.contacts)
        assertEquals(AirportContact(
            "Shared contact", street = "1 Airport Rd", locality = "Princeton, NJ", phone = "609-555-0101",
        ), data.shared)
    }

    @Test fun identicalCompleteRecordsCombineAndRetainEachRemarkSource() {
        val data = ownership(
            Airports.MANAGER_NAME to "Flying club", Airports.OWNER_NAME to "Flying club",
            Airports.MANAGER_ADDRESS to "PO Box 1", Airports.OWNER_ADDRESS to "PO Box 1",
            Airports.MANAGER_CITY_STATE_ZIP to "Town, NJ", Airports.OWNER_CITY_STATE_ZIP to "Town, NJ",
            Airports.MANAGER_PHONE to "609-555-0101", Airports.OWNER_PHONE to "609-555-0101",
            remarks = listOf("A12" to "Physical address", "A16" to "Alternate phone"),
        )
        val contact = data.contacts.single()
        assertEquals("Manager and owner", contact.role)
        assertEquals("Flying club", contact.name)
        assertEquals(listOf("Manager · Alternate phone", "Owner · Physical address"), contact.remarks)
        assertNull(data.shared)
    }

    @Test fun partialMatchesShareOnlyTheMatchingFields() {
        val office = ownership(
            Airports.OWNER_NAME to "City", Airports.MANAGER_NAME to "Operations",
            Airports.MANAGER_ADDRESS to "1 Airport Rd", Airports.OWNER_ADDRESS to "1 Airport Rd",
            Airports.MANAGER_CITY_STATE_ZIP to "Town, NJ", Airports.OWNER_CITY_STATE_ZIP to "Town, NJ",
            Airports.MANAGER_PHONE to "609-555-0101",
        )
        assertEquals(AirportContact("Shared address", street = "1 Airport Rd", locality = "Town, NJ"), office.shared)
        assertEquals(listOf("609-555-0101", ""), office.contacts.map { it.phone })
        assertTrue(office.contacts.all { it.address.isEmpty() })
        val phone = ownership(
            Airports.MANAGER_ADDRESS to "PO Box 1", Airports.OWNER_ADDRESS to "PO Box 1",
            Airports.MANAGER_CITY_STATE_ZIP to "Town, NJ", Airports.OWNER_CITY_STATE_ZIP to "Other, NJ",
            Airports.MANAGER_PHONE to "609-555-0101", Airports.OWNER_PHONE to "(609) 555-0101",
        )
        assertEquals(AirportContact("Shared phone", phone = "609-555-0101"), phone.shared)
        assertEquals(listOf("PO Box 1\nTown, NJ", "PO Box 1\nOther, NJ"), phone.contacts.map { it.address })
        assertTrue(phone.contacts.all { it.phone.isEmpty() })
    }

    @Test fun missingFieldsDoNotImplyMatchingRecordsOrCreateEmptyRoles() {
        val data = ownership(
            Airports.MANAGER_NAME to "City", Airports.OWNER_NAME to "City",
            Airports.MANAGER_CITY_STATE_ZIP to "Town, NJ", Airports.OWNER_CITY_STATE_ZIP to "Town, NJ",
        )
        assertEquals(listOf("Manager", "Owner"), data.contacts.map { it.role })
        assertNull(data.shared)
        val owner = ownership(Airports.OWNER_ADDRESS to "PO Box 1", Airports.MANAGER_PHONE to " ")
        assertEquals(AirportContact("Owner", street = "PO Box 1"), owner.contacts.single())
        assertNull(owner.shared)
    }

    @Test fun ambiguousNumbersRemainReadableWithNoDialAction() {
        val data = ownership(Airports.MANAGER_PHONE to "609-555-0101 X24", Airports.OWNER_PHONE to "DSN-555-0101")
        assertEquals(listOf("609-555-0101 X24", "DSN-555-0101"), data.contacts.map { it.phone })
        assertTrue(data.contacts.all { it.dial == null })
        assertNull(data.shared)
    }

    @Test fun extensionStaysWithManagerWhenOwnerListsTheSameBaseNumber() {
        val data = ownership(Airports.MANAGER_PHONE to "609-555-0101 X24", Airports.OWNER_PHONE to "609-555-0101")
        val [manager, owner] = data.contacts
        assertEquals("609-555-0101 X24", manager.phone)
        assertNull(manager.dial)
        assertEquals("6095550101", owner.dial)
        assertNull(data.shared)
    }

    @Test fun exactFieldCodesKeepAddressNotesAndExcludeGeneralAndAttendanceRemarks() {
        val data = ownership(remarks = listOf(
            "A11" to "Office", "A14" to "Director", "A110-1" to "General", "A111" to "Other",
            "A15" to "Mail", "A12" to "Street", "A12A" to "City", "A13" to "Phone",
            "A15A" to "Town", "A16" to "Alternate", "A17" to "Hours", "A16" to "  ",
        ))
        assertEquals(setOf("A11", "A12", "A12A", "A13", "A14", "A15", "A15A", "A16"), ownershipRemarkCodes)
        val [manager, owner] = data.contacts
        assertEquals(listOf("Director", "Mail", "Town", "Alternate"), manager.remarks)
        assertEquals(listOf("Office", "Street", "City", "Phone"), owner.remarks)
        assertNull(data.shared)
    }
}
