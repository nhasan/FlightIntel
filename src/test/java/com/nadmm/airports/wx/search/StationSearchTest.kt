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

package com.nadmm.airports.wx.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class StationSearchTest {
    private fun station(
        id: String, faa: String = "", name: String = "", location: String = "", airport: String = "",
    ) = SearchStation(id, name, location, "ASOS", null, null, faa, airport)

    private val trenton = station("KTTN", "TTN", "Trenton/Mercer Arpt", "Trenton, NJ", "Trenton Mercer")
    private val stations = StationSearch(listOf(
        trenton, station("KTEB", "TEB", "Teterboro Arpt", "Teterboro, NJ"),
        station("PABR", "BRW", "Utqiaġvik", "Utqiagvik, AK"),
        station("PAFA", "FAI", "Fairbanks Intl", "Fairbanks, AK"),
        station("KABR", "ABR", "Aberdeen Rgnl", "Aberdeen, SD"),
        station("K6B9", "6B9", "Skaneateles Arpt", "Skaneateles, NY"),
        station("KORD", "ORD", "Chicago/O'hare Intl", "Chicago, IL"),
        station("KJFK", "JFK", "New York/Jf Kennedy Intl", "New York, NY", "John F Kennedy Intl"),
        station("CYUL", name = "Montréal/Trudeau Intl", location = "QC, Canada"),
    ))

    private fun ids(query: String) = stations.find(query).map { it.id }

    @Test fun exactIdentifiersUseTheAirportLinkIncludingNonKAndNumericStations() {
        assertSame(trenton, stations.find(" tTn ").single())
        assertSame(trenton, stations.find("kttn").single())
        assertEquals(listOf("K6B9"), ids("6b9"))
        assertEquals(listOf("PAFA"), ids("FAI"))
        assertEquals(listOf("PABR"), ids("BRW"))
        assertEquals(listOf("KABR"), ids("ABR"))
    }

    @Test fun exactThenIdentifierPrefixThenNamePrefixThenOtherWordsInStableOrder() {
        val search = StationSearch(listOf(
            station("ZAAA", name = "North ABC"), station("XBBB", name = "ABC Field"),
            station("KABC", faa = "ABC"), station("ABCD"), station("ABCA"),
        ))
        assertEquals(listOf("KABC", "ABCA", "ABCD", "XBBB", "ZAAA"), search.find("abc").map { it.id })
    }

    @Test fun nameCityAndAirportNamesCanSpanWordsAndPunctuation() {
        assertEquals(listOf("KTTN"), ids("trenton mercer"))
        assertEquals(listOf("KTEB"), ids("teterboro nj"))
        assertEquals(listOf("KJFK"), ids("john f kennedy"))
        assertEquals(listOf("KJFK"), ids("new  york, NY"))
        assertEquals(listOf("KORD"), ids("OHare"))
        assertEquals(listOf("KORD"), ids("o’hare"))
        assertEquals(listOf("CYUL"), ids("montreal"))
        assertEquals(listOf("PABR"), ids("utqiagvik"))
    }

    @Test fun duplicateAirportOrSensorRecordsShowOneResultWithThePreferredSensor() {
        val search = StationSearch(listOf(trenton, station("KTTN", "TTN")))
        assertSame(trenton, search.find("TTN").single())
    }

    @Test fun oneAndTwoCharacterStationAndAirportPrefixesNeverShowMatches() {
        for (query in listOf("K", "KT", " tT ", "6B", "PA", "cy", "ch", "O’", "sa ")) {
            assertEquals(query, emptyList<String>(), ids(query))
        }
        assertEquals(listOf("KTTN"), ids("KTT"))
        assertEquals(listOf("KTTN"), ids("ttn"))
    }

    @Test fun blankNoMatchAndSqlWildcardsDoNotReturnTheEntireCatalog() {
        for (query in listOf("", " \t ", "%", "_", "----", "unknown station")) {
            assertEquals(query, emptyList<SearchStation>(), stations.find(query))
        }
    }
}
