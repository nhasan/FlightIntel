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

package com.nadmm.airports.afd.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AirportChartTest {
    private val airport = AirportChart(40.27669, -74.81347)

    @Test fun defaultIsTheSectionalAndNotHybridVfr() {
        assertEquals("https://vfrmap.com/?type=sectc&lat=40.27669&lon=-74.81347&zoom=10", airport.url)
        assertEquals(ChartLink.MAP, chartLink(airport.url))
    }

    @Test fun browserUsesTheViewedAreaButRecenterAndShareKeepTheAirport() {
        val low = airport.withViewport("""["ifrlc","8","39.1","-76.3"]""")
        assertEquals("https://vfrmap.com/?type=ifrlc&lat=39.1&lon=-76.3&zoom=8", low.url)
        assertEquals("https://vfrmap.com/?type=ifrlc&lat=40.27669&lon=-74.81347&zoom=8", low.centeredOn(airport).url)
        val high = low.withViewport("""["ehc","9","39.1","-76.3"]""")
        assertEquals("https://vfrmap.com/?type=ehc&lat=40.27669&lon=-74.81347&zoom=9", high.centeredOn(airport).url)
    }

    @Test fun allProviderLayersKeepTheirOwnKeysAndLimitLinkZoom() {
        for ([key, maximum] in mapOf("sectc" to 11, "ifrlc" to 11, "ehc" to 10, "vfrc" to 12, "helic" to 12, "osm" to 12)) {
            val chart = airport.withViewport("""["$key","15","1.2","3.4"]""")
            assertEquals("https://vfrmap.com/?type=$key&lat=1.2&lon=3.4&zoom=$maximum", chart.url)
        }
        assertEquals(1, airport.withViewport("""["ehc","0",null,null]""").zoom)
    }

    @Test fun unknownOrIncompleteStateDoesNotTurnIntoALinkOrMoveTheMap() {
        for (invalid in listOf(
            null, "null", "not JSON", "[]", """["ehc"]""", """["help","1","2","3"]""",
            """["ehc&lat=44","8","42","-72"]""", """[null,null,null,null]""",
        )) assertEquals(airport, airport.withViewport(invalid))
        assertEquals(airport, airport.withViewport("""["sectc","bad","NaN","-89.0"]"""))
        assertEquals(airport.copy(layer = ChartLayer.HIGH_IFR), airport.withViewport("""["ehc",null,"2","190"]"""))
    }

    @Test fun switchingReplacesThePannedLocationAndClampsZoomForTheNewAirport() {
        val destination = AirportChart(37.6188, -122.3754)
        for (layer in ChartLayer.entries) {
            val panned = airport.withViewport("""["${layer.key}","8","41.2","-75.8"]""")
            val next = destination.withLayer(panned.layer, panned.zoom)
            assertEquals(destination.copy(layer = layer, zoom = 8), next)
            assertEquals(next, panned.centeredOn(destination))
            assertEquals(layer.maxZoom, destination.withLayer(layer, Int.MAX_VALUE).zoom)
            assertEquals(1, destination.withLayer(layer, Int.MIN_VALUE).zoom)
        }
        assertEquals(ChartLayer.SECTIONAL, destination.layer)
        assertEquals(10, destination.zoom)
    }

    @Test fun upgradeOnlyLegacyOpenStreetMapTileImages() {
        val tile = Regex(STREET_TILE_PATTERN)
        for (prefix in listOf("", "a.", "b.", "c.")) {
            val url = "http://${prefix}tile.openstreetmap.org/10/297/387.png"
            assertEquals("10/297/387.png", tile.matchEntire(url)?.groupValues?.get(1))
        }
        for (url in listOf(
            "http://tile.openstreetmap.org.example/10/297/387.png",
            "http://tile.openstreetmap.org/10/297/387.png?test",
            "http://tile.openstreetmap.org/10/297/387.jpg",
            "http://other.tile.openstreetmap.org/10/297/387.png",
            "https://tile.openstreetmap.org/10/297/387.png",
            "http://vfrmap.com/10/297/387.png",
        )) assertNull(tile.find(url))
    }

    @Test fun embedOnlyTrustedHttpsPages() {
        assertEquals(ChartLink.MAP, chartLink("https://vfrmap.com"))
        assertEquals(ChartLink.MAP, chartLink("https://VFRMAP.COM:443/?type=sectc"))
        assertEquals(ChartLink.PAGE, chartLink("https://vfrmap.com/help.html"))
        assertEquals(ChartLink.PAGE, chartLink("https://vfrmap.com/about.html#terms"))
        for (link in listOf(
            "http://vfrmap.com/", "https://other.example/vfrmap.com", "https://vfrmap.com.example/",
            "https://vfrmap.com:8080", "https://other.vfrmap.com/", "http://afdsearch.com",
        )) assertEquals(ChartLink.BROWSER, chartLink(link))
        for (link in listOf(
            null, "", "/help.html", "javascript:alert(0)", "data:text/html,Hello", "file:///chart", "content://other",
            "https://vfrmap.com@other.example", "https://other.example@vfrmap.com", "intent://vfrmap.com/",
            "https://vfrmap.com\\@other.example/", "%%%bad",
        )) assertEquals(ChartLink.BLOCKED, chartLink(link))
    }
}
