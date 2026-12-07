package com.nadmm.airports.afd

import com.nadmm.airports.afd.RecentSearches.Entry
import org.junit.Assert.assertEquals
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
}
