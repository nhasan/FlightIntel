package com.nadmm.airports.data

import com.nadmm.airports.data.RecentSearches.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecentSearchesTest {
    private val ttn = Entry("Trenton Mercer", "Trenton, NJ", "17542.*A", "KTTN")

    @Test
    fun newestFirst() {
        var list = emptyList<Entry>()
        list = RecentSearches.withAdded(list, Entry("mercer"))
        list = RecentSearches.withAdded(list, ttn)
        assertEquals(listOf(ttn, Entry("mercer")), list)
    }

    @Test
    fun keepsOnlyTheLastFive() {
        var list = emptyList<Entry>()
        for (i in 1..7) list = RecentSearches.withAdded(list, Entry("search $i"))
        assertEquals(RecentSearches.MAX, list.size)
        assertEquals((7 downTo 3).map { Entry("search $it") }, list)
    }

    @Test
    fun repeatingASearchMovesItToTheTop() {
        var list = listOf(Entry("princeton"), Entry("mercer"), ttn)
        // Text differing only in case is the same search
        list = RecentSearches.withAdded(list, Entry("Mercer"))
        assertEquals(listOf(Entry("Mercer"), Entry("princeton"), ttn), list)
        // An airport is the same airport by its site number
        list = RecentSearches.withAdded(list, ttn.copy(code = "TTN"))
        assertEquals(listOf(ttn.copy(code = "TTN"), Entry("Mercer"), Entry("princeton")), list)
    }

    @Test
    fun textAndAnAirportAreDifferent() {
        // Searching for an airport's name isn't the same as picking it
        val list = RecentSearches.withAdded(listOf(ttn), Entry("Trenton Mercer"))
        assertEquals(2, list.size)
    }

    @Test fun originalAirportHistorySurvivesTheUpgrade() {
        val saved = """[{"text":"Trenton Mercer","detail":"Trenton, NJ","siteNumber":"17542.*A","code":"KTTN"},{"text":"New York"}]"""
        assertEquals("recent_searches", RecentSearches.Source.AIRPORTS.key)
        assertNotEquals(RecentSearches.Source.AIRPORTS.key, RecentSearches.Source.WEATHER.key)
        assertEquals(listOf(ttn, Entry("New York")), RecentSearches.decode(saved))
        assertEquals(emptyList<Entry>(), RecentSearches.decode("invalid"))
        assertEquals(emptyList<Entry>(), RecentSearches.decode(null))
    }

    @Test fun stationAndQueryWithSameTextStayDistinctAndRemoveIndependently() {
        val station = Entry("Syracuse", "Syracuse, NY", "KSYR", "KSYR")
        val query = Entry("Syracuse")
        val others = listOf(Entry("Rochester"), query, station)
        val refreshed = station.copy(detail = "Syracuse, NY · ASOS")
        val result = RecentSearches.withAdded(others, refreshed)
        assertEquals(listOf(refreshed, Entry("Rochester"), query), result)
        assertEquals(listOf(Entry("Rochester"), query), result.filterNot { it.matches(station) })
        assertEquals(listOf(refreshed, Entry("Rochester")), result.filterNot { it.matches(Entry("syracuse")) })
    }

    @Test fun searchesRequireThreeCharactersAfterTrimming() {
        for (short in listOf("", "K", "  KS ", " \n  ", "6B\t")) {
            assertNull(short.searchTerm())
        }
        assertEquals("6B9", " 6B9 ".searchTerm())
        assertEquals("KSJ", "KSJ".searchTerm())
        assertEquals("San Jose", "San Jose".searchTerm())
    }

    @Test fun resubmittingATrimmedQueryAtCapacityKeepsTheFacilityAndOldestEntry() {
        val previous = listOf(ttn, Entry("Trenton Mercer"), Entry("Boston"), Entry("SFO"), Entry("New York"))
        val query = checkNotNull("  trenton mercer  ".searchTerm())
        assertEquals(
            listOf(Entry("trenton mercer"), ttn, Entry("Boston"), Entry("SFO"), Entry("New York")),
            RecentSearches.withAdded(previous, Entry(query)),
        )
    }
}
