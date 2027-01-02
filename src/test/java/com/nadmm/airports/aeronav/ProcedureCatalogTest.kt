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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ProcedureCatalogTest {
    private val entries = listOf(
        ProcedureChart(1, "MIN", "TAKEOFF MINIMUMS", "SW2TO.PDF"),
        ProcedureChart(2, "MIN", "DIVERSE VECTOR AREA", "SW2TO.PDF"),
        ProcedureChart(3, "STAR", "BRINY TWO", "00693BRINY.PDF", "PYE.BRINY2"),
        ProcedureChart(4, "STR", "POINT REYES THREE", "00375POINTREYES.PDF", "PYE.PYE3", "C"),
        ProcedureChart(5, "IAP", "ILS OR LOC RWY 30L", "00693IL30L.PDF"),
        ProcedureChart(6, "IAP", "RNAV (GPS) Y RWY 30L", "00693RY30L.PDF"),
        ProcedureChart(7, "IAP", "RNAV (RNP) Z RWY 12R", "00693RRZ12R.PDF"),
        ProcedureChart(8, "APD", "AIRPORT DIAGRAM", "00693AD.PDF"),
        ProcedureChart(9, "DP", "ALMDN FOUR (RNAV)", "00693ALMDN.PDF", "ALMDN4.ALMDN"),
        ProcedureChart(10, "DPO", "OBSTACLE DEPARTURE", "DELETED_JOB.PDF", action = "D"),
    )
    private val groups = groupProcedures(entries)

    private fun find(query: String) = groups.findProcedures(procedureTerms(query))
    private fun ids(query: String) = find(query).flatMap { it.charts }.map { it.id.toInt() }

    @Test
    fun usesPublishedGroupsAndPreservesChartOrderWithinEachGroup() {
        assertEquals(listOf("APD", "MIN", "STR", "IAP", "DP", "ODP", "OTHER"), groups.map { it.type })
        assertEquals(listOf(8, 1, 2, 3, 4, 5, 6, 7, 9, 10, -1), ids(""))
        assertSame(groups, find("    "))
        assertTrue(groupProcedures(emptyList()).isEmpty())
    }

    @Test
    fun indexCountsVisibleChartRowsAndKeepsSpaceForWarningsAndOfflineStatus() {
        val approaches = groups.single { it.type == "IAP" }
        val folded = listOf("STR", "IAP")
        // Cycle, Find, three headings, one diagram and two Minimums sharing a file.
        assertEquals(8, groups.headingIndex(approaches, folded, finding = false, showWarning = false, showStorage = false))
        assertEquals(10, groups.headingIndex(approaches, folded, finding = false, showWarning = true, showStorage = true))
        assertEquals(2, groups.headingIndex(groups.first(), folded, finding = false, showWarning = false, showStorage = false))
    }

    @Test
    fun indexDuringFindUsesOnlyMatchingEntriesAndIgnoresFoldedGroups() {
        val matches = find("RNAV")
        assertEquals(listOf("IAP", "DP"), matches.map { it.type })
        val folded = listOf("IAP", "DP")
        assertEquals(3, matches.headingIndex(matches.last(), folded, finding = true, showWarning = false, showStorage = false))
        assertEquals(4, matches.headingIndex(matches.last(), folded, finding = true, showWarning = true, showStorage = false))
    }

    @Test
    fun findsShortRunwaysProceduresAndCodesInAnyOrderWithoutCaseOrPunctuation() {
        assertEquals(listOf(7), ids("12r"))
        assertEquals(listOf(5, 6), ids("30L"))
        assertEquals(listOf(6), ids(" 30l    rNaV "))
        assertEquals(listOf(6), ids("(GPS) 30l"))
        assertEquals(listOf(5), ids("ILS 30L"))
        assertEquals(listOf(3), ids("PYE.briny-2"))
        assertEquals(listOf(3), ids("briny"))
        assertEquals(listOf(6), ids(" 30L, GPS (RNAV)"))
        assertTrue(ids("ILS 12R").isEmpty())
        assertTrue(find("not-a-procedure").isEmpty())
    }

    @Test
    fun findHighlightsOnlyTheCategoryTermAndCountsOnlyVisibleCharts() {
        val terms = procedureTerms("approach 30L")
        val group = groups.findProcedures(terms).single()
        val matches = group.title.procedureMatches(terms.filter(group::matchesCategory))
        assertEquals(listOf("Approach"), matches.map { group.title.substring(it) })
        assertEquals(2, group.charts.size)
        assertEquals(3, groups.single { it.type == group.type }.charts.size)
    }

    @Test
    fun categoryAliasesAndCodesCanBeCombinedWithOtherTerms() {
        assertEquals(listOf(3, 4), ids("STAR"))
        assertEquals(listOf(3, 4), ids("arrivals"))
        assertEquals(listOf(3), ids("STR briny"))
        assertEquals(listOf(6, 7), ids("RNAV APPROACH"))
        assertEquals(listOf(5, 6, 7), ids("IAP"))
        assertEquals(listOf(9), ids("SID"))
        assertEquals(listOf(10), ids("ODP"))
        assertEquals(listOf(-1), ids("legends"))
    }

    @Test fun partialCategoriesStartAtWordsButNamesAndCodesStillMatchSubstrings() {
        assertEquals(listOf(1, 2), ids("min"))
        assertEquals(listOf(3, 4), ids("arr"))
        assertEquals(listOf(3), ids("riny"))
        assertEquals(listOf(4), ids("ye3"))
        assertEquals(listOf(8), ids("airport-diagram"))
    }

    @Test
    fun helicopterMarkingRequiresAWholeWordInThePublishedTitle() {
        val chart = ProcedureChart(1, "IAP", "COPTER RNAV (GPS) 210", "210.PDF")
        assertTrue(chart.helicopter)
        assertTrue(chart.copy(name = "HUDSN ONE (Copter) (RNAV)").helicopter)
        assertTrue(chart.copy(name = "Helicopter VOR RWY 36").helicopter)
        assertFalse(chart.copy(name = "RNAV (GPS) 210", pdfName = "COPTER.PDF", code = "COPTER").helicopter)
        assertFalse(chart.copy(name = "COPTERFIELD ONE").helicopter)
        assertFalse(chart.copy(name = "QUADCOPTER TWO").helicopter)
    }

    @Test
    fun findCombinesHelicopterWithProcedureTypeAndChartTextWithoutChangingFiles() {
        val ordinary = ProcedureChart(10, "IAP", "RNAV (GPS) Y RWY 30L", "RNAV.PDF")
        val approach = ProcedureChart(11, "IAP", "COPTER ILS OR LOC/DME RWY 13", "ILS.PDF", action = "C")
        val departure = ProcedureChart(12, "DP", "HUDSN ONE (COPTER) (RNAV)", "HUDSN.PDF")
        val deleted = ProcedureChart(13, "IAP", "COPTER NDB RWY 34", "DELETED_JOB.PDF", action = "D")
        val catalog = groupProcedures(listOf(ordinary, approach, departure, deleted))
        fun search(query: String) = catalog.findProcedures(procedureTerms(query)).flatMap { it.charts }
        assertEquals(listOf(approach, deleted, departure), search("helicopter"))
        assertEquals(search("COPTER"), search("Heli"))
        assertEquals(listOf(approach), search("13 HELICOPTER approach"))
        assertEquals(listOf(departure), search("sid helicopter rnav"))
        assertTrue(search("helicopter 30L").isEmpty())
        assertEquals(listOf("RNAV.PDF", "ILS.PDF", "HUDSN.PDF", LEGENDS), catalog.publishedFiles())
    }

    @Test
    fun duplicateEntriesShareOneFileAndDeletedRowsStayVisibleWithoutDownloading() {
        val files = groups.publishedFiles()
        assertEquals(2, ids("minimums").size)
        assertEquals(1, files.count { it == "SW2TO.PDF" })
        assertEquals(1, files.count { it == LEGENDS })
        assertFalse("DELETED_JOB.PDF" in files)
        assertTrue(find("obstacle").single().charts.single().deleted)
    }

    @Test fun matchHighlightsReferToThePublishedTextAfterRemovingPunctuationAndSpacing() {
        fun highlighted(text: String, query: String) =
            text.procedureMatches(procedureTerms(query)).map { text.substring(it) }
        assertEquals(listOf("PYE.BRINY2"), highlighted("PYE.BRINY2", "Pye-briny.2"))
        assertEquals(listOf("GPS", "30L"), highlighted("RNAV (GPS) Y RWY 30L", "gps 30l GPS"))
        assertEquals(listOf("Approach"), highlighted("Approaches", "approach"))
        assertEquals(listOf("3", "3"), highlighted("RWY 33", "3"))
        assertEquals(listOf("RWY 08"), highlighted("ILS RWY 08", "rwy08"))
        assertTrue(highlighted("RNAV", " . - / ").isEmpty())
        assertTrue(highlighted("RNAV (GPS)", "ILS").isEmpty())
    }

    @Test
    fun datesAreUtcAndValidityChangesAtTheExactPublishedInstants() {
        val start = Instant.parse("2026-12-24T09:01:00Z")
        val end = Instant.parse("2027-01-21T09:01:00Z")
        assertEquals(start, procedureDate("0901Z  12/24/26 "))
        assertEquals(end, procedureDate("0901Z 01/21/27"))
        assertNull(procedureDate("0901Z 02/30/27"))
        assertNull(procedureDate("0901Z 01/21/27junk"))
        assertNull(procedureDate(null))
        val cycle = ProcedureCycle("2613", start, end)
        assertEquals(ProcedureValidity.UPCOMING, cycle.validity(start.minusMillis(1)))
        assertEquals(ProcedureValidity.CURRENT, cycle.validity(start))
        assertEquals(ProcedureValidity.CURRENT, cycle.validity(end.minusMillis(1)))
        assertEquals(ProcedureValidity.EXPIRED, cycle.validity(end))
    }
}
