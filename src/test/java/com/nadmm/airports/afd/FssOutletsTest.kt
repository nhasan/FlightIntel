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

import com.nadmm.airports.data.DatabaseManager.Com
import com.nadmm.airports.data.DatabaseManager.Nav1
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FssOutletsTest {
    private val aberdeen = mapOf(
        Com.COMM_OUTLET_ID to "ABR", Com.COMM_OUTLET_TYPE to "RCO", Com.FSS_NAME to "Huron",
        Com.ASSOC_NAVAID_ID to "ABR", Com.COMM_OUTLET_FREQS to "122.1R",
        Nav1.NAVAID_NAME to "Aberdeen", Nav1.NAVAID_TYPE to "VOR/DME",
        Nav1.NAVAID_FREQUENCY to "113.00", Nav1.VOICE_FEATURE to "Y",
    )

    private fun outlet(
        values: Map<String, String>, rowId: Long? = null, distance: Float = 2.9f,
    ) = fssOutlet(AirportPosition(distance, 45f), rowId) { values[it].orEmpty() }

    @Test fun onlyOtherFacilitiesNavigateAwayAndEmptyCountsRespectRadius() {
        assertEquals(
            listOf(AirportDetailPage.AIRPORTS, AirportDetailPage.NAVAIDS, AirportDetailPage.OBSTACLES),
            nearbyFacilities.map { it.destination },
        )
        assertEquals("None within 10 NM", fssSummary(0, 10))
        assertEquals("1 within 30 NM", fssSummary(1, 30))
        assertEquals("3 within 50 NM", fssSummary(3, 50))
        assertEquals("Unavailable", fssSummary(null, 30))
    }

    @Test fun standaloneOutletDoesNotLinkByOutletIdAndUsesMagneticCourse() {
        val pne = outlet(mapOf(
            Com.COMM_OUTLET_ID to "PNE", Com.COMM_OUTLET_TYPE to "RCO",
            Com.COMM_OUTLET_CALL to "North Philadelphia", Com.FSS_NAME to "Williamsport",
            Com.COMM_OUTLET_FREQS to "122.2",
        ), distance = 14.8f)
        assertEquals("PNE", pne.ident)
        assertEquals("North Philadelphia RCO", pne.name)
        assertEquals("Williamsport Radio", pne.radio)
        assertEquals(listOf("122.2"), pne.frequencies)
        assertEquals("14.8 NM NE · 045°\u00a0M", pne.location)
        assertNull(pne.navaid)
        assertNull(pne.tuning)
    }

    @Test fun onSiteThresholdUsesUnroundedDistance() {
        assertEquals("On-site", outlet(aberdeen, distance = 0f).location)
        assertEquals("On-site", outlet(aberdeen, distance = .999f).location)
        assertEquals("1.0 NM NE · 045°\u00a0M", outlet(aberdeen, distance = 1f).location)
    }

    @Test fun splitChannelHasAnExactDestinationAndSeparateVoiceFrequency() {
        val abr = outlet(aberdeen, 982)
        assertEquals("Aberdeen VOR/DME", abr.name)
        assertEquals(AirportDestination.Navaid(982, "ABR", "VOR/DME", "Aberdeen"), abr.navaid)
        assertEquals(listOf("122.1R"), abr.frequencies)
        assertEquals(AirportFact("VOR frequency", "113.00T MHz"), abr.tuning)
        assertEquals("113.00 MHz", outlet(aberdeen - Nav1.VOICE_FEATURE, 982).tuning?.value)
        assertEquals("113.00 MHz", outlet(aberdeen + (Com.COMM_OUTLET_FREQS to "122.2"), 982).tuning?.value)
    }

    @Test fun linkUsesTheAssociatedNavaidEvenWhenTheOutletIdDiffersAndTuningIsMissing() {
        val values = aberdeen + (Com.COMM_OUTLET_ID to "XYZ") - Nav1.NAVAID_FREQUENCY
        val row = outlet(values, 982)
        assertEquals("XYZ", row.ident)
        assertEquals(AirportDestination.Navaid(982, "ABR", "VOR/DME", "Aberdeen"), row.navaid)
        assertNull(row.tuning)
    }

    @Test fun preserveEveryHomerChannelWithNoImpliedTransmitSuffix() {
        val hom = outlet(mapOf(
            Com.COMM_OUTLET_ID to "HOM", Com.COMM_OUTLET_TYPE to "RCO",
            Com.ASSOC_NAVAID_ID to "HOM", Com.FSS_NAME to "Kenai",
            Com.COMM_OUTLET_FREQS to "121.5    122.2    123.6    243.0",
            Nav1.NAVAID_NAME to "Homer", Nav1.NAVAID_TYPE to "VOR/DME",
            Nav1.NAVAID_FREQUENCY to "114.60", Nav1.VOICE_FEATURE to "N",
        ), 74)
        assertEquals("Kenai Radio", hom.radio)
        assertEquals(listOf("121.5", "122.2", "123.6", "243.0"), hom.frequencies)
        assertEquals(AirportFact("VOR frequency", "114.60 MHz"), hom.tuning)
    }

    @Test fun explicitChannelsAndNonVorTuningRemainDistinct() {
        val pair = outlet(aberdeen + (Com.COMM_OUTLET_FREQS to "122.1R   118.3T   122.1R"), 21)
        assertEquals(listOf("122.1R", "118.3T"), pair.frequencies)
        assertEquals("113.00 MHz", pair.tuning?.value)
        for (type in listOf("DME", "TACAN")) {
            val row = outlet(aberdeen + (Nav1.NAVAID_TYPE to type), 22)
            assertEquals(AirportFact("Navaid frequency", "113.00 MHz"), row.tuning)
        }
        val beacon = outlet(aberdeen + mapOf(Nav1.NAVAID_TYPE to "NDB/DME", Nav1.NAVAID_FREQUENCY to "411"), 23)
        assertEquals("411 kHz", beacon.tuning?.value)
    }

    @Test fun ambiguousNavaidsRetainOutletWithoutLinkOrUnverifiedFrequency() {
        val row = outlet(aberdeen - Com.FSS_NAME + (Com.FSS_IDENT to "HON"))
        assertEquals("ABR", row.ident)
        assertEquals("RCO", row.name)
        assertEquals("HON Radio", row.radio)
        assertEquals(listOf("122.1R"), row.frequencies)
        assertNull(row.navaid)
        assertNull(row.tuning)
        assertNull(outlet(aberdeen - Nav1.NAVAID_FREQUENCY, 1).tuning)
    }
}
