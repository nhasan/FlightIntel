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

import com.nadmm.airports.ui.FilterChoice
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotamFiltersTest {
    private val now = Instant.parse("2026-12-29T15:00:00Z")
    private val target = NotamTarget("SFO", "San Francisco")
    private fun notice(id: Int, body: String, start: Long = -1, end: Long = 5) = Notam().apply {
        classification = "DOM"
        notamID = "12/00$id"
        text = body
        effectiveStart = now.plusSeconds(start * 3600).atOffset(ZoneOffset.UTC)
        effectiveEnd = now.plusSeconds(end * 3600).atOffset(ZoneOffset.UTC)
    }

    private val notices = target.items(listOf(
        notice(1, "RWY 10L/28R CLSD").apply { icaoText = "Other\nICAO  Text" },
        notice(2, "RWY 01L/19R WIP", start = 1),
        notice(3, "TWY A CLSD"),
        notice(4, "NAV VOR U/S", start = 1),
        notice(5, "TWY B WIP").apply { schedule = "DLY 1600-1900" },
        notice(6, "RWY 10R/28L CLSD", end = 0),
    ))
    private val changes = mapOf(
        notices[0].key to NotamChange.NEW, notices[1].key to NotamChange.MODIFIED,
        notices[2].key to NotamChange.MODIFIED,
    )
    private val current = NotamIndex(notices, now, changes)
    private fun results(
        filters: NotamFilters = NotamFilters(), query: String = "", index: NotamIndex = current,
    ) = NotamResults(index, query, filters)

    @Test fun zeroCountRowsHideOnlyWhenThereIsNothingToFilterOrReset() {
        val empty = NotamIndex(emptyList(), now, emptyMap())
        assertFalse(results(index = empty).showFilters(preview = false))
        assertTrue(results(index = empty).showFilters(preview = true))
        assertTrue(results(index = empty, query = "VOR").showFilters(preview = false))
        assertTrue(results(NotamFilters(serious = true), index = empty).showFilters(preview = false))
        assertTrue(results(query = "none").showFilters(preview = false))
    }

    @Test fun eachCountUsesTheOtherSelectionsAndEitherSelectedChangeMatches() {
        val selected = NotamFilters(
            status = NotamFilter.ACTIVE, serious = true, subject = NotamSubject.RUNWAYS,
            changes = NotamChange.entries.toSet(),
        )
        assertEquals(selected, Json.decodeFromString<NotamFilters>(Json.encodeToString(selected)))
        val narrowed = results(selected)
        assertEquals(mapOf(NotamChange.NEW to 1), narrowed.changeCounts)
        assertEquals(1, narrowed.seriousCount)
        assertEquals(1, narrowed.statusCounts[NotamFilter.ALL])
        assertEquals(0, narrowed.statusCounts[NotamFilter.UPCOMING])
        assertEquals(mapOf(NotamSubject.RUNWAYS to 1, NotamSubject.TAXIWAYS to 1), narrowed.subjectCounts)
        assertEquals(listOf(notices[0]), narrowed.groups.values.flatten())
        val withoutSubject = results(selected.copy(subject = null))
        assertEquals(listOf(notices[0], notices[2]), withoutSubject.groups.values.flatten())
        assertEquals(2, withoutSubject.seriousCount)
        assertEquals(3, results().seriousCount)
    }

    @Test fun closuresAndChangesCanBeClearedIndependentlyAfterAnEmptyIntersection() {
        val selected = NotamFilters(
            status = NotamFilter.UPCOMING, serious = true, changes = setOf(NotamChange.MODIFIED),
        )
        val empty = results(selected)
        assertTrue(empty.groups.isEmpty())
        assertTrue(empty.showChanges)
        assertEquals(0, empty.seriousCount)
        assertEquals(0, empty.changeCounts[NotamChange.MODIFIED] ?: 0)

        val modified = results(selected.copy(serious = false))
        assertEquals(listOf(notices[1]), modified.groups.values.flatten())
        assertEquals(1, modified.changeCounts[NotamChange.MODIFIED])

        val outages = results(selected.copy(changes = emptySet()))
        assertEquals(listOf(notices[3]), outages.groups.values.flatten())
        assertEquals(1, outages.seriousCount)
        assertFalse(outages.showChanges)
    }

    @Test fun subjectMenuCountsAllMatchesAndKeepsAnEmptySelectionAvailableToClear() {
        val selected = NotamFilters(status = NotamFilter.ACTIVE, subject = NotamSubject.AERODROME)
        val choices = results(selected, query = "CLSD").subjectChoices()
        assertEquals(FilterChoice(null, "All", 2), choices.first())
        assertEquals(1, choices.single { it.value == NotamSubject.RUNWAYS }.count)
        assertEquals(1, choices.single { it.value == NotamSubject.TAXIWAYS }.count)
        assertEquals(FilterChoice(NotamSubject.AERODROME, "Aerodrome", 0), choices.single { it.value == selected.subject })
        assertEquals(0, results(selected, query = "no hits").subjectChoices().first().count)
    }

    @Test fun decodedRawIdentifierSubjectAndIcaoSearchUseTheSameIndexAndCollapseWhitespace() {
        for (term in listOf("  rwy  10L", "runway 10l", "12/001", "OTHER  icao text", "runways")) {
            val matches = results(NotamFilters(serious = true), term)
            assertEquals(term, listOf(notices.first()), matches.groups.values.flatten())
        }
        assertTrue(results(query = "10R/28L").groups.isEmpty())
        assertFalse(results(query = "nonsense").showChanges)
        assertFalse(results(index = NotamIndex(notices, now, emptyMap())).showChanges)
        assertTrue(results(NotamFilters(changes = setOf(NotamChange.NEW)), "nonsense").showChanges)
    }

    @Test fun previewUsesBothPublishedTimesAndScheduleBoundariesAndCanReturnToNow() {
        val active = NotamFilter.ACTIVE
        val upcoming = NotamFilter.UPCOMING
        fun at(hours: Long) = results(index = NotamIndex(notices, now.plusSeconds(hours * 3600), changes))
        assertEquals(2, at(0).statusCounts[active])
        assertEquals(3, at(0).statusCounts[upcoming])
        assertEquals(5, at(1).statusCounts[active])
        assertEquals(0, at(1).statusCounts[upcoming])
        assertEquals(4, at(4).statusCounts[active])
        assertTrue(at(5).groups.isEmpty())
        assertEquals(5, at(0).statusCounts[NotamFilter.ALL])
    }

    @Test fun selectedSubjectWithNoMoreResultsRemainsClearable() {
        val filters = NotamFilters(subject = NotamSubject.AERODROME)
        val matches = results(filters)
        assertTrue(matches.groups.isEmpty())
        assertTrue(filters.applied)
        assertTrue(NotamSubject.AERODROME in matches.subjects)
        assertFalse(NotamFilters().applied)
        assertEquals(3, results().subjects.size)
    }

    @Test fun filteredJumpCountsOnlyVisibleHeadersAndRows() {
        val matches = results(query = "CLSD")
        val runways = NotamSubject.RUNWAYS.name
        val taxiways = NotamSubject.TAXIWAYS.name
        assertEquals(NotamJump(4, emptySet()), matches.jumpTo(notices[2].key, setOf(taxiways)))
        assertEquals(NotamJump(3, setOf(runways)), matches.jumpTo(notices[2].key, setOf(runways, taxiways)))
        assertNull(matches.jumpTo(notices[4].key, setOf(taxiways)))
    }

    @Test fun subjectIndexOpensOnlyTheChosenGroupAndLandsAboveItsFirstNotice() {
        val all = results()
        val runways = NotamSubject.RUNWAYS
        val taxiways = NotamSubject.TAXIWAYS
        val folded = setOf(runways.name, taxiways.name, NotamSubject.NAVAIDS.name)
        assertEquals(NotamJump(1, folded - runways.name), all.jumpTo(runways, folded))
        assertEquals(NotamJump(2, folded - taxiways.name), all.jumpTo(taxiways, folded))
        assertEquals(NotamJump(4, emptySet()), all.jumpTo(taxiways, emptySet()))
        assertEquals(NotamJump(5, emptySet()), all.jumpTo(notices[2].key, emptySet()))
        assertEquals(NotamFilters(), all.filters)
    }

    @Test fun subjectIndexFollowsSearchAndPreviewWithoutOfferingFilteredOutGroups() {
        val taxiways = NotamSubject.TAXIWAYS
        val closures = results(query = "CLSD")
        assertEquals(NotamJump(3, emptySet()), closures.jumpTo(taxiways, emptySet()))
        assertNull(closures.jumpTo(NotamSubject.NAVAIDS, emptySet()))
        val runwaysOnly = results(NotamFilters(subject = NotamSubject.RUNWAYS))
        // The Subject menu can switch to Taxiways even though the index has no such heading.
        assertEquals(2, runwaysOnly.subjectCounts[taxiways])
        assertNull(runwaysOnly.jumpTo(taxiways, emptySet()))
        val expired = results(index = NotamIndex(notices, now.plusSeconds(5 * 3600), changes))
        assertNull(expired.jumpTo(taxiways, emptySet()))
    }

    @Test fun jumpOpensJustTheRequestedGroupAndUsesCurrentSortOrderAndFolds() {
        val all = results()
        val folded = setOf(NotamSubject.RUNWAYS.name, NotamSubject.TAXIWAYS.name, NotamSubject.NAVAIDS.name)
        assertEquals(NotamJump(2, emptySet()), all.jumpTo(notices.first().key, emptySet()))
        assertEquals(NotamJump(5, emptySet()), all.jumpTo(notices[2].key, emptySet()))
        assertEquals(NotamJump(4, folded - NotamSubject.TAXIWAYS.name), all.jumpTo(notices[4].key, folded))
        assertNull(all.jumpTo(notices.last().key, folded))
        assertNull(all.jumpTo("withdrawn", emptySet()))
    }
}
