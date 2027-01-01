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

import android.database.Cursor
import com.nadmm.airports.data.DatabaseManager.Airports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class AirportServicesTest {
    private val field = AirportListDataModel(
        siteNumber = "1", icao = "KTTN", faa = "TTN", name = "Trenton Mercer", city = "Trenton", state = "NJ",
        use = "PU", tower = "Y", status = "O", elevation = 212f, ctaf = "", unicom = "", fuel = "100LLA    A+",
    )

    private fun services(vararg fields: Pair<String, String>, fuel: String = field.fuel): AirportServices {
        val data = fields.toMap()
        return field.copy(fuel = fuel).services(AirportCenters(data::get)) { data[it].orEmpty() }
    }

    @Test fun trentonGroupsFieldServicesAndDecodesPublishedFacilities() {
        val result = services(
            Airports.AIRFRAME_REPAIR_SERVICE to "Major", Airports.POWER_PLANT_REPAIR_SERVICE to "Major",
            Airports.STORAGE_FACILITY to "HGR,TIE", Airports.BOTTLED_O2_AVAILABLE to "LOW",
            Airports.BULK_O2_AVAILABLE to "LOW", Airports.OTHER_SERVICES to "CHTR,INSTR,RNTL,SALES",
            Airports.REGION_CODE to "AEA", Airports.BOUNDARY_ARTCC_ID to "ZDC",
            Airports.BOUNDARY_ARTCC_NAME to "Washington", Airports.NOTAM_FACILITY_ID to "TTN",
            Airports.NOTAM_D_AVAILABLE to "Y", Airports.FSS_ID to "MIV", Airports.FSS_NAME to "Millville",
            Airports.FSS_TOLLFREE_PHONE to "1-800-WX-BRIEF",
        )
        assertEquals(
            listOf(
                AirportFact("Fuel", "100LL, JET-A, JET-A+"), AirportFact("Airframe repair", "Major"),
                AirportFact("Powerplant repair", "Major"), AirportFact("Storage", "Hangar, Tiedown"),
                AirportFact("Bottled oxygen", "Low"), AirportFact("Bulk oxygen", "Low"),
            ),
            result.facilities,
        )
        assertEquals(listOf("Charter", "Flight instruction", "Rental", "Sales"), result.additional)
        assertEquals("Eastern", result.region)
        assertEquals(listOf(AirportFact("ARTCC", "Washington (ZDC)")), result.centers)
        assertEquals("TTN", result.notamFacility)
        assertEquals("Yes", result.notamD)
        assertEquals("Millville (MIV)", result.station)
        val phone = result.phones.single()
        assertEquals("Toll-free", phone.roles.single().label)
        assertEquals("1-800-WX-BRIEF", phone.phone)
        assertEquals("18009927433", phone.dial)
    }

    @Test fun oxygenDistinguishesPressureAndSupplyAndOmitsAbsentReadings() {
        val both = services(Airports.BOTTLED_O2_AVAILABLE to "HIGH", Airports.BULK_O2_AVAILABLE to "HIGH/LOW")
        assertEquals(
            listOf(AirportFact("Bottled oxygen", "High"), AirportFact("Bulk oxygen", "High and low")),
            both.facilities.drop(3),
        )
        val oshkosh = services(Airports.BOTTLED_O2_AVAILABLE to "NONE", Airports.BULK_O2_AVAILABLE to "HIGH/LOW")
        assertEquals(listOf(AirportFact("Bulk oxygen", "High and low")), oshkosh.facilities.drop(3))
        assertEquals(3, services(Airports.BOTTLED_O2_AVAILABLE to "UNKNOWN", Airports.BULK_O2_AVAILABLE to "NONE").facilities.size)
    }

    @Test fun sparseDataKeepsUnlistedSeparateFromPublishedNoneAndNo() {
        val empty = services(fuel = "")
        assertEquals(listOf("None listed", "None listed", "None listed"), empty.facilities.map { it.value })
        assertTrue(empty.additional.isEmpty())
        assertFalse(empty.hasFaa)
        assertEquals("", empty.station)
        assertTrue(empty.phones.isEmpty())
        val limited = services(Airports.AIRFRAME_REPAIR_SERVICE to "None", Airports.NOTAM_D_AVAILABLE to "N")
        assertEquals("None", limited.facilities[1].value)
        assertTrue(limited.hasFaa)
        assertEquals("No", limited.notamD)
        assertEquals("", limited.notamFacility)
        assertEquals("", services(Airports.NOTAM_D_AVAILABLE to "?").notamD)
    }

    @Test fun storageAndServicesRetainUnknownCodesAndRemoveRepeatedOrBlankEntries() {
        val result = services(
            Airports.STORAGE_FACILITY to "BUOY, HGR, ,TIE,HGR",
            Airports.OTHER_SERVICES to "AFRT, AVNCS, CARGO,,CHTR,AVNCS,INSTR,RNTL,SALES,XYZ",
        )
        assertEquals("Buoy, Hangar, Tiedown", result.facilities.last().value)
        assertEquals(
            listOf("Air freight", "Avionics", "Cargo", "Charter", "Flight instruction", "Rental", "Sales", "XYZ"),
            result.additional,
        )
    }

    @Test fun centerAndStationDoNotRequireBothFieldsAndNotamFacilityCanDifferFromAirport() {
        val result = services(
            Airports.REGION_CODE to "ABC", Airports.BOUNDARY_ARTCC_ID to "ZAN",
            Airports.FSS_NAME to "Dillingham", Airports.NOTAM_FACILITY_ID to "DLG",
        )
        assertEquals("ABC", result.region)
        assertEquals(listOf(AirportFact("ARTCC", "ZAN")), result.centers)
        assertEquals("DLG", result.notamFacility)
        assertEquals("Dillingham", result.station)
        assertTrue(result.phones.isEmpty())
        val partial = services(Airports.BOUNDARY_ARTCC_NAME to "Anchorage", Airports.FSS_ID to "ENA")
        assertEquals(listOf(AirportFact("ARTCC", "Anchorage")), partial.centers)
        assertEquals("ENA", partial.station)
    }

    @Test fun legacyAirportCursorNeedsOnlyTheTwoBoundaryColumns() {
        // Cycle 261224 at 09A. Fail if a query requires an absent column or tries to read index -1.
        val columns = listOf(Airports.BOUNDARY_ARTCC_ID, Airports.BOUNDARY_ARTCC_NAME)
        val values = listOf("ZTL", "Atlanta")
        val cursor = Cursor::class.java
        val row = Proxy.newProxyInstance(cursor.classLoader, arrayOf(cursor)) { _, method, args ->
            when (method.name) {
                "getColumnIndex" -> columns.indexOf(args.single() as String)
                "getString" -> values[args.single() as Int]
                else -> error("Unexpected cursor call ${method.name}")
            }
        } as Cursor
        val centers = row.airportCenters()
        assertEquals(listOf(AirportFact("ARTCC", "Atlanta (ZTL)")), centers.facts())
        assertEquals("ZTL", centers.contactId)
    }

    @Test fun differentCentersAreLabeledAndMatchingCentersAppearOnce() {
        val butler = services(
            Airports.BOUNDARY_ARTCC_ID to "ZTL", Airports.BOUNDARY_ARTCC_NAME to "Atlanta",
            Airports.RESPONSIBLE_ARTCC_ID to "ZME", Airports.RESPONSIBLE_ARTCC_NAME to "Memphis",
        )
        assertTrue(butler.hasFaa)
        assertEquals(
            listOf(AirportFact("Responsible ARTCC", "Memphis (ZME)"), AirportFact("Boundary ARTCC", "Atlanta (ZTL)")),
            butler.centers,
        )
        val shared = services(
            Airports.BOUNDARY_ARTCC_ID to "ZDC", Airports.BOUNDARY_ARTCC_NAME to "Washington",
            Airports.RESPONSIBLE_ARTCC_ID to "ZDC", Airports.RESPONSIBLE_ARTCC_NAME to "",
        )
        assertEquals(listOf(AirportFact("ARTCC", "Washington (ZDC)")), shared.centers)
    }

    @Test fun partialCenterRecordsNeverMixTheNameAndIdOfDifferentOffices() {
        val partial = services(Airports.BOUNDARY_ARTCC_NAME to "Atlanta", Airports.RESPONSIBLE_ARTCC_ID to "ZME")
        assertEquals(
            listOf(AirportFact("Responsible ARTCC", "ZME"), AirportFact("Boundary ARTCC", "Atlanta")),
            partial.centers,
        )
        val single = services(Airports.RESPONSIBLE_ARTCC_ID to "ZME")
        assertEquals(listOf(AirportFact("ARTCC", "ZME")), single.centers)
    }

    @Test fun alaskaKeepsBothContactsAndLocalCodesAreNeverDialedAsTollFree() {
        val bethel = services(
            Airports.FSS_ID to "ENA", Airports.FSS_NAME to "Kenai",
            Airports.FSS_LOCAL_PHONE to "907-555-0100", Airports.FSS_TOLLFREE_PHONE to "1-866-555-0101",
            fuel = "100  100LLA    A1",
        )
        assertEquals("100, 100LL, JET-A, JET-A1", bethel.facilities.first().value)
        assertEquals("Kenai (ENA)", bethel.station)
        assertEquals(listOf("Local office", "Toll-free"), bethel.phones.map { it.roles.single().label })
        assertEquals(listOf("9075550100", "18665550101"), bethel.phones.map { it.dial })
        val code = services(Airports.FSS_TOLLFREE_PHONE to "LC555-0100").phones.single()
        assertEquals("LC555-0100", code.phone)
        assertEquals("Phone", code.roles.single().label)
        assertNull(code.dial)
    }

    @Test fun sharedNumbersKeepBothRolesAndAmbiguousEntriesStayReadable() {
        val shared = services(
            Airports.FSS_LOCAL_PHONE to "(800) 555-0100", Airports.FSS_TOLLFREE_PHONE to "1-800-555-0100",
        ).phones.single()
        assertEquals(listOf("Local office", "Toll-free"), shared.roles.map { it.label })
        val text = "907-555-0100 EXT 123"
        val other = services(Airports.FSS_LOCAL_PHONE to text).phones.single()
        assertEquals(text, other.phone)
        assertNull(other.dial)
    }
}
