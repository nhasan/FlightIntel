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

package com.nadmm.airports.notams

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NotamTargetTest {
    private val kennedy = NotamTarget("JFK", "Kennedy", "VOR/DME")

    @Test fun emptyMessagesDistinguishNoEquipmentNoticesFromNoMatchesAndSavedData() {
        val airport = NotamTarget("JFK", "John F Kennedy Intl", displayCode = "KJFK")
        assertEquals("No current NOTAMs for KJFK", airport.emptyMessage(true, false, false, false, false))
        assertEquals("No NOTAMs for this VOR/DME", kennedy.emptyMessage(true, false, false, false, false))
        assertEquals("No matching NOTAMs in the saved data", kennedy.emptyMessage(true, true, false, false, false))
        assertEquals("No NOTAMs in this preview", kennedy.emptyMessage(true, false, false, false, true))
        assertEquals("No NOTAMs match your search", kennedy.emptyMessage(false, false, true, false, false))
        assertEquals("No NOTAMs match the filters", kennedy.emptyMessage(false, false, false, true, false))
        assertEquals("No NOTAMs match your search and filters", kennedy.emptyMessage(false, false, true, true, true))
    }

    private fun notice(body: String, code: String? = null, ident: String = "JFK") = Notam().apply {
        location = ident
        text = body
        selectionCode = code
        classification = "DOM"
    }

    @Test
    fun jfkAirportKeepsTheCompleteFeedWhileTheVorGetsOnlyItsOwnNotice() {
        val notices = NotamParser.parse("""
            [
              {"notamID":"08/461","location":"JFK","text":"NAV ILS RWY 04R IM U/S","selectionCode":"QIIAS"},
              {"notamID":"08/462","location":"JFK","text":"NAV ILS RWY 22L IM U/S"},
              {"notamID":"12/457","location":"JFK","text":"NAV VOR NOT MNT","selectionCode":"QNVXX"},
              {"notamID":"12/456","location":"JFK","text":"RWY 04L/22R CLSD"}
            ]
        """.trimIndent().byteInputStream())
        val airport = NotamTarget("JFK", "John F Kennedy Intl")
        val vor = notices.mapNotNull(kennedy::item)
        assertEquals(listOf("12/457"), vor.map { it.number })
        assertEquals(NotamSubject.NAVAIDS, vor.single().subject)
        assertEquals(notices.map { NotamItem.from(it, "JFK") }, notices.mapNotNull(airport::item))
        assertEquals("JFK · Kennedy", kennedy.mapLabel)
        assertEquals("VOR/DME", kennedy.navaidType)
    }

    @Test
    fun airportLandingSystemsAndSatelliteNoticesDoNotIdentifyTheStation() {
        for (text in listOf(
            "NAV ILS RWY 31 OM U/S", "ILS RWY 31 DME U/S", "NAV ILS RWY 31 DME U/S",
            "NAV LOC RWY 31 LOC/DME U/S", "NAV GPS UNREL", "NAV WAAS NOT AVBL",
            "NAV VOR GND REC CHECKPOINT FOR TWY A U/S", "NAV VOR AIRBORNE REC CHECKPOINT U/S",
            "IAP VOR/DME RWY 06, AMDT 4", "RWY 04L CLSD", "VOR RWY 31, AMDT 3...",
        )) assertNull(text, kennedy.item(notice(text)))
        assertNull(kennedy.item(notice("DME U/S", "QIDAS")))
        assertNull(kennedy.item(notice("NAV DME U/S", "QGWAS")))
        assertNull(kennedy.item(notice("NAV ILS RWY 31 DME U/S", "QNDAS")))
        assertNull(kennedy.item(notice("LOC RWY 31 DME U/S", "QNDAS")))
        assertNull(kennedy.item(notice("NAV VOR U/S", "QPIAU")))
        assertNull(kennedy.item(notice("GPS SIGNALS UNREL").apply { classification = "FDC" }))
    }

    @Test
    fun aCombinedFacilityKeepsNoticesForIndividualComponents() {
        val homer = NotamTarget("HOM", "Homer", "VOR/DME")
        assertNotNull(homer.item(notice("NAV DME U/S", "QNDAS", "HOM")))
        assertNotNull(homer.item(notice("NAV VOR U/S", ident = "HOM")))
        assertNotNull(homer.item(notice("NAV VOR/DME 020-140 BEYOND 28NM UNUSABLE", "QXXXX", "HOM")))
        assertNull(homer.item(notice("NAV TACAN AZM U/S", ident = "HOM")))
        val vortac = NotamTarget("HLN", "Helena", "VORTAC")
        for (part in listOf("VORTAC", "VOR", "TACAN AZM", "DME")) {
            assertNotNull(part, vortac.item(notice("NAV $part U/S", ident = "HLN")))
        }
    }

    @Test
    fun locationAndNamedFacilityMustAgreeEvenWhenTheQCodeMatches() {
        assertNull(kennedy.item(notice("NAV VOR U/S", "QNVAS", "CRI")))
        assertNull(kennedy.item(notice("NAV CRI VOR U/S", "QNVAS")))
        assertNull(kennedy.item(notice("CRI NAV VOR U/S", "QNVAS")))
        assertNull(kennedy.item(notice("NAV JFKX VOR U/S")))
        assertNull(kennedy.item(notice("NAV JFK ILS RWY 04R IM U/S")))
        assertNotNull(kennedy.item(notice("NAV JFK VOR U/S")))
        assertNotNull(kennedy.item(notice("NAV KENNEDY VOR U/S")))
        val item = kennedy.item(notice("JFK (U) NAV  VOR/DME\nU/S"))
        assertEquals(NotamSubject.NAVAIDS, item?.subject)
        assertEquals("JFK (U) NAV  VOR/DME\nU/S", item?.text)
        assertEquals(true, kennedy.item(notice("(U) NAV VOR NOT MNT"))?.unverified)
    }

    @Test
    fun qCodeCanIdentifyTheEquipmentWithoutADomesticHeading() {
        for ([code, type] in mapOf(
            "QNVAS" to "VOR", "QNMAS" to "VOR/DME", "QNTAS" to "VORTAC", "QNNAS" to "TACAN",
            "QNDAS" to "DME", "QNBAS" to "NDB", "QNLAS" to "NDB", "QNFAS" to "FAN MARKER",
        )) {
            val target = NotamTarget("ABC", "Test", type)
            assertNotNull(code, target.item(notice("NOT AVBL", code.lowercase(), "ABC")))
            assertNull(code, target.item(notice("NOT AVBL", "QICAS", "ABC")))
        }
        assertNull(kennedy.item(notice("NOT AVBL", "QNTAS")))
        assertNull(kennedy.item(notice("NOT AVBL", "QNXXX")))
    }

    @Test
    fun testFacilitiesAndRadioAidsWithTheSameIdentKeepSeparateNoticesAndVisits() {
        val airport = NotamTarget("SFO", "San Francisco Intl")
        val vor = NotamTarget("SFO", "San Francisco", "VOR/DME")
        val test = NotamTarget("SFO", "San Francisco", "VOT")
        val radio = notice("NAV VOR U/S", ident = "SFO")
        val signal = notice("NAV VOT U/S", ident = "SFO")
        assertNull(vor.item(signal))
        assertNotNull(vor.item(radio))
        assertNull(test.item(radio))
        assertNotNull(test.item(signal))
        assertEquals("SFO", airport.seenKey)
        assertNull(airport.previousSeenKey)
        assertEquals("SFO/NAVAIDS", vor.previousSeenKey)
        assertEquals(vor.previousSeenKey, test.previousSeenKey)
        assertNotEquals(airport.seenKey, vor.seenKey)
        assertNotEquals(vor.seenKey, test.seenKey)
    }

    @Test
    fun beaconsAndMarkersRetainTheirOwnNotices() {
        fun match(type: String, text: String) = NotamTarget("ABC", "Test", type)
            .item(notice("NAV $text U/S", ident = "ABC"))
        assertNotNull(match("NDB/DME", "NDB"))
        assertNotNull(match("NDB/DME", "DME"))
        assertNotNull(match("MARINE NDB", "NDB"))
        assertNotNull(match("FAN MARKER", "FAN MKR"))
        assertNull(match("FAN MARKER", "ILS RWY 02 FAN MKR"))
        assertNull(match("NDB", "XYZ NDB"))
        assertNull(match("DME", "VOR"))
        assertNull(match("", "VOR"))
    }
}
