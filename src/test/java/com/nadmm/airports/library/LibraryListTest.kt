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

package com.nadmm.airports.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryListTest {
    private fun book(title: String, edition: String) =
        Book("periodicals", "$title-$edition.pdf", title, edition, "FAA", 1000, isNew = false)

    @Test
    fun blankOrRepeatedMetadataDoesNotLeaveSeparatorsAndIssueActionsNameThePublication() {
        val manual = book("Guidance", " Sep 2015 ").copy(author = "  ")
        assertEquals("Sep 2015", manual.detail(grouped = false))
        val issue = book("Callback", "Issue 563").copy(author = " NASA ")
        assertEquals("NASA", issue.detail(grouped = true))
        assertEquals("Callback · Issue 563", issue.label)
        assertEquals("Guidance", manual.copy(edition = "Guidance").label)
    }

    @Test
    fun issuesOfOnePeriodicalAreGroupedUnderItsTitle() {
        val groups = LibraryList.groups(listOf(
            book("Callback", "Issue 562"),
            book("Callback", "Issue 561"),
            book("FAA Safety Briefing", "Fall 2026"),
            book("Callback", "Issue 560"),
        ))
        assertEquals(listOf("Callback", "FAA Safety Briefing", "Callback"), groups.map { it.title })
        assertEquals(listOf("Issue 562", "Issue 561"), groups[0].books.map { it.edition })
        assertFalse(groups[0].single)
        assertTrue(groups[1].single)
        assertTrue(LibraryList.groups(emptyList()).isEmpty())
    }

    @Test
    fun pendingDeletionFollowsTheBookKeyAcrossReorderingAndRegrouping() {
        val selected = book("Callback", "Issue 561")
        val other = book("Callback", "Issue 562")
        for (order in listOf(listOf(selected, other), listOf(other, selected))) {
            val groups = LibraryList.groups(order)
            assertEquals(selected to "Callback, Issue 561", LibraryList.deletionTarget(groups, selected.key))
        }
        val single = LibraryList.groups(listOf(selected))
        assertEquals(selected to "Callback", LibraryList.deletionTarget(single, selected.key))
        assertNull(LibraryList.deletionTarget(single, other.key))
    }

    @Test
    fun categoryNamesReadAsTitles() {
        assertEquals("Handbooks", LibraryList.categoryTitle("HANDBOOKS"))
        assertEquals("Risk Management", LibraryList.categoryTitle("RISK MANAGEMENT"))
        assertEquals("Advisory Circulars", LibraryList.categoryTitle("ADVISORY  CIRCULARS"))
        assertEquals("PTS", LibraryList.categoryTitle("PTS"))
    }
}
