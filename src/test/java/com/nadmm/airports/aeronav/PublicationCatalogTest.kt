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

package com.nadmm.airports.aeronav

import com.nadmm.airports.data.DownloadDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PublicationCatalogTest {
    private val cycle = requireNotNull(chartCycle("24DEC2026", "0901Z 12/24/26", "0901Z  02/18/27"))

    @Test fun supplementsKeepThePublishedRegionalPagesAndNoticesInOrder() {
        val names = listOf(
            "ec_274_24DEC2026.pdf", "ec_CVG_notices_24DEC2026.pdf",
            "se_274_24DEC2026.pdf", "se_CVG_notices_24DEC2026.pdf",
        )
        val documents = supplementIndex(cycle, names + names.first()).pages
        assertEquals(names, documents.map { it.name })
        assertEquals(listOf("East Central · Page 274", "East Central", "Southeast · Page 274", "Southeast"),
            documents.map { it.detail })
        assertEquals("Supplement notices", documents.last().title)
        assertEquals("/afd/24DEC2026/se_CVG_notices_24DEC2026.pdf", documents.last().remotePath)
        assertTrue(documents.all { it.directory == "dafd" && it.cycle == cycle })
    }

    @Test fun legacyAndUnknownPageNamesNeedNoSchemaChangeOrInventedNumber() {
        val main = supplementIndex(cycle, listOf("sw_275_24DEC2026.pdf")).pages.single()
        assertEquals("Southwest · Page 275", main.detail)
        assertEquals("Chart Supplement", main.title)
        assertEquals("", supplementIndex(cycle, listOf("local.pdf")).pages.single().detail)
        assertTrue(supplementIndex(cycle, listOf("", "../x.pdf", "file.txt", "/absolute.pdf")).pages.isEmpty())
        assertNull(chartCycle("../", "0901Z 12/24/26", "0901Z 02/18/27"))
        assertNull(chartCycle("24DEC2026", "0901Z 02/18/27", "0901Z 12/24/26"))
        assertNull(chartCycle("24DEC2026", null, "0901Z 12/24/26"))
    }

    @Test fun datesFollowPublishedBoundariesAndTheAppCountdownRules() {
        fun label(at: Instant) = cycle.supplementDate(DownloadDates(at, false))
        assertEquals("Effective in <1 min", label(cycle.starts.minusMillis(1)))
        assertEquals("Expires Feb 18, 2027  09:01 UTC", label(cycle.starts))
        assertEquals(label(cycle.starts), label(cycle.expires.minusSeconds(10 * 86400)))
        assertEquals("Expires in 9 d", label(cycle.expires.minusSeconds(10 * 86400 - 1)))
        assertEquals("Expires in 2 d 7 h", label(cycle.expires.minusSeconds(55 * 3600)))
        assertEquals("Expired Feb 18, 2027  09:01 UTC", label(cycle.expires))
    }

    @Test fun airportsSharingAnAreaUseOneGraphicInProximityOrder() {
        val areas = classBGraphics(listOf("EWR", "JFK", "LGA", "XYZ", "MDW", "PHL", "ORD", "DCA", "IAD", "BWI"))
        assertEquals(listOf("New York Class B", "Chicago Class B", "Philadelphia Class B", "Washington Tri-Area Class B"),
            areas.map { it.title })
        assertEquals("/visual/vfr_class_B/New_York_Class_B.pdf", areas.first().remotePath)
        assertEquals("Washington_Tri-Area_Class_B.pdf", areas.last().name)
        assertEquals("Salt_Lake_Class_B.pdf", classBGraphics(listOf("SLC")).single().name)
        assertTrue(areas.all { it.directory == "classb" && it.cycle == null })
    }
}
