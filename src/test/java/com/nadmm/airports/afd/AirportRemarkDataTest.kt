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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportRemarkDataTest {
    @Test fun routesWholeCodesWithoutMovingGeneralNotesIntoOwnerOrRunwayDetails() {
        val rows = listOf(
            "A11" to "Owner", "A15A" to "Manager", "A110-2" to "General", "A111" to "Other",
            "A17" to "Hours", "A17 1" to "Exceptions", "A17 2" to "Weekends", "A81-BCN" to "Lights",
            "A23-06/24" to "Pattern", "A30A-H-A" to "Pad", "A33-10/28 1" to "Soft when wet",
            "A42-09L 1" to "Markings", "A46A-09L" to "End", "A58-24" to "Tree", "A63-24" to "Landing",
            "E147" to "Traffic", "A3" to "Name", "A24" to "Use", "A70" to "Fuel", "A75" to "Storage",
            "A82" to "Wind", "A70-FUEL-100L" to "100LL", "A110*G" to "Survey", "A5" to "County",
        )
        val groups = airportRemarkGroups(rows, listOf("Radio"))
        assertEquals(listOf("Traffic", "Name", "Use", "Fuel", "Storage", "Wind", "Radio"), groups.operational)
        assertEquals(listOf("Hours", "Exceptions", "Weekends"), groups.attendance)
        assertEquals(listOf("A11" to "Owner", "A15A" to "Manager"), groups.ownership)
        assertEquals(listOf("100LL", "Survey", "General", "Other"), groups.additional)
    }

    @Test fun sortsNumbersWithinTheFieldAndSequenceWhilePreservingSourceOrderForTies() {
        val rows = listOf(
            "A110-10" to "Ten", "A110-20" to "Twenty", "A110-2" to "Two", "A110-1" to "One",
            "A100" to "Air taxi", "A90" to "BASED ACFT 40 SEASONALLY MAY-SEP.", "A110-2" to "Also two",
            "A110-101" to "Last", "A96" to "Gliders", "A105" to "Military", "A2" to "First",
        )
        assertEquals(
            listOf(
                "First", "BASED ACFT 40 SEASONALLY MAY-SEP.", "Gliders", "Air taxi", "Military",
                "One", "Two", "Also two", "Ten", "Twenty", "Last",
            ),
            airportRemarkGroups(rows).additional,
        )
    }

    @Test fun noEmptyRowsOrRepeatsFromTheMainCardButSeparateFieldsKeepTheSameText() {
        val rows = listOf(
            "A71" to " CALL - AMGR. ", "A75" to "CALL - AMGR.", "A75 1" to "CALL AHEAD",
            "A110-2" to "Radio", "A110-3" to "  ", "A14" to "", "A17" to " ", "A3" to " ",
            "E60-31" to "Same", "E60-13" to "Same", "E60-13 1" to "Other",
        )
        val groups = airportRemarkGroups(rows, listOf("Radio"))
        assertEquals(listOf("CALL - AMGR.", "Radio"), groups.operational)
        assertEquals(listOf("CALL AHEAD", "Same", "Other", "Same"), groups.additional)
        assertTrue(groups.ownership.isEmpty())
        assertTrue(groups.attendance.isEmpty())
        assertTrue(airportRemarkGroups(listOf("A17" to "Hours", "A110-1" to " ")).additional.isEmpty())
    }

    @Test fun findUsesLiteralTextAndHighlightsEveryMatchWithoutChangingThePublishedWords() {
        val notes = listOf("No match", "Rwy 1. RwY 1.", "RWY 10", "Rwy 1. RwY 1.")
        val matches = matchingRemarks(notes, " rwy 1. ")
        assertEquals(listOf(1, 3), matches.map { it.index })
        for (match in matches) {
            assertEquals("Rwy 1. RwY 1.", match.text)
            assertEquals(listOf(0..5, 7..12), match.ranges)
        }
        assertTrue(matchingRemarks(notes, "[").isEmpty())
        assertEquals(notes, matchingRemarks(notes, null).map { it.text })
        assertEquals(notes, matchingRemarks(notes, "  ").map { it.text })
        assertTrue(matchingRemarks(notes, "").all { it.ranges.isEmpty() })
    }
}
