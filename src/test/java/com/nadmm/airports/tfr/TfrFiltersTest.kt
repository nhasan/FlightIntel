package com.nadmm.airports.tfr

import com.nadmm.airports.notams.NotamChange.MODIFIED
import com.nadmm.airports.notams.NotamChange.NEW
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.ui.FilterChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TfrFiltersTest {
    private fun row(configure: Tfr.() -> Unit = {}) = TfrRow(Tfr().apply {
        state = "California"
        facility = "ZOA"
        facilityName = "Oakland"
        type = "Security"
        configure()
        prepareText()
    })

    @Test fun hideChangesWhenNoCandidateChangedButKeepSelectedChipsAvailable() {
        val rows = listOf(row { city = "Pasadena" }, row { city = "Dallas" }.copy(change = MODIFIED))
        assertTrue(TfrFilters(rows, 100, emptyMap()).showChanges)
        val regular = rows.matchingText("pasadena")
        assertFalse(TfrFilters(regular, 100, emptyMap()).showChanges)
        val selected = TfrFilters(regular, 100, emptyMap(), setOf(NEW))
        assertTrue(selected.showChanges)
        assertTrue(selected.visible.isEmpty())
        assertTrue(TfrFilters(emptyList(), 100, emptyMap(), setOf(MODIFIED)).showChanges)
    }

    @Test fun searchMatchesPartialIdsNamesLocationsReasonsAndOriginalText() {
        val launch = row {
            notamId = "6/4159"
            name = "Launch corridor"
            city = "Starbase"
            state = "Texas"
            type = "Space Operations"
            reason = "Rocket flight"
            text = "AIRCRAFT MUST\\nREMAIN   CLEAR\r\nOF AREA."
        }
        val rows = listOf(TfrRow(Tfr()), launch)
        val queries = listOf(
            "6/4159", "4159", "nch corr", "STARBASE", " TexAs ", "operations",
            "rocket", "must remain", "clear  of area", "area.",
        )
        for (query in queries) {
            assertEquals(query, listOf(launch), rows.matchingText(query))
        }
        assertTrue(rows.matchingText("Starbase Texas").isEmpty())
        assertTrue(rows.matchingText(".*").isEmpty())
        assertEquals(rows, rows.matchingText(" \t "))
    }

    @Test fun originalAndDecodedPhrasesMatchOnceWithoutIndexingTheGeneralRestriction() {
        val first = row {
            notamId = "6/3083"
            text = "!FDC 6/3083 FDC AIRSPACE NOTICE...ACFT\\nBLW 400 FT AGL"
            restriction = "No pilots may operate an aircraft in this area."
        }
        val unrelated = row { restriction = first.tfr.restriction }
        val rows = listOf(unrelated, first)
        for (query in listOf("!FDC 6/3083", "ACFT BLW", "Aircraft  BELOW", "400 feet above ground level")) {
            assertEquals(query, listOf(first), rows.matchingText(query))
        }
        assertTrue(rows.matchingText("No pilots may operate").isEmpty())
        assertTrue(rows.matchingText("security !FDC").isEmpty())
    }

    @Test fun instructionsAreSearchableInBothFormsEvenWithMissingOrDifferentOriginalText() {
        val first = row {
            instructions += "ACFT MUST CTC\\nTOWER"
            instructions += "VFR ONLY"
        }
        val second = row {
            text = "ACFT MUST CTC TOWER. UAS OPS."
            instructions += "USE 300 FT AGL"
        }
        val rows = listOf(second, first)
        for (query in listOf("ctc tower", "aircraft must contact tower")) {
            assertEquals(query, rows, rows.matchingText(query))
        }
        assertEquals(listOf(second), rows.matchingText("unmanned aircraft system operations"))
        assertEquals(listOf(second), rows.matchingText("above ground level"))
        assertEquals(listOf(first), rows.matchingText("vfr only"))
        assertTrue(rows.matchingText("tower vfr").isEmpty())
        assertEquals(listOf("USE 300 FT AGL"), TfrDetailText(second.tfr).restrictions)
    }

    @Test fun operatorRequirementsExpandInTheNoticeAndInstructionSearch() {
        val notice = row {
            text = "ACFT OPR MUST MEET NTL SECURITY RQMNTS."
            instructions += "CK WITH CD. PROCEED DCT KNTL"
        }
        assertEquals("AIRCRAFT OPERATORS MUST MEET NATIONAL SECURITY REQUIREMENTS.", notice.tfr.decodedText)
        val rows = listOf(notice)
        assertEquals(rows, rows.matchingText("check with clearance delivery"))
        assertEquals(rows, rows.matchingText("proceed dct KNTL"))
        assertEquals(rows, rows.matchingText("proceed direct KNTL"))
    }

    @Test fun decodedSearchRespectsPartBoundariesAndKeepsPublishedIdentifiers() {
        val first = "!FDC 4/2565 ZDC PART 1 OF 2 MAINTENANCE TEST 2406241600-PERM END PART 1 OF 2"
        val second = "!FDC 4/2565 ZDC PART 2 OF 2 FLIGHTS. 2406241600-PERM END PART 2 OF 2"
        val complete = row { notamId = "4/2565"; text = "$first $second" }
        val broken = row { notamId = "4/2565"; text = "$first ${second.replace("ZDC", "ZFW")}" }
        val rows = listOf(complete, broken)
        assertEquals(listOf(complete), rows.matchingText("maintenance test flights"))
        assertEquals(rows, rows.matchingText("END PART 1 OF 2"))
        assertEquals(rows, rows.matchingText("4/2565"))
    }

    @Test fun changeCountsRespectTimeSearchAndDropdownsButIgnoreTheChangeSelection() {
        val fresh = row { city = "Oakland" }.copy(change = NEW)
        val modified = row {
            city = "Oakland"
            activeTime = 200
        }.copy(change = MODIFIED)
        val unchanged = row { city = "Oakland" }
        val other = row {
            city = "Oakland"
            state = "Oregon"
        }.copy(change = NEW)
        val expired = row {
            city = "Oakland"
            expireTime = 99
        }.copy(change = NEW)
        val rows = listOf(modified, fresh, unchanged, other, expired, row().copy(change = NEW))
            .matchingText("Oak")
        val state = mapOf(TfrField.STATE to "California")
        val filters = TfrFilters(rows, 100, state, setOf(NEW))
        assertEquals(listOf(fresh), filters.visible)
        assertEquals(1, filters.changeCounts[NEW])
        assertEquals(1, filters.changeCounts[MODIFIED])
        assertEquals(listOf(1, 1, 0), filters.choices(TfrField.STATUS).map { it.count })
        assertEquals(listOf(2, 1, 1), filters.choices(TfrField.STATE).map { it.count })
        assertEquals(listOf(modified), TfrFilters(rows, 100, state, setOf(MODIFIED)).visible)
        val both = setOf(NEW, MODIFIED)
        assertEquals(listOf(modified, fresh), TfrFilters(rows, 100, state, both).visible)
        val active = state + (TfrField.STATUS to "ACTIVE")
        assertTrue(TfrFilters(rows, 100, active, setOf(MODIFIED)).visible.isEmpty())
        assertEquals(listOf(modified, fresh), TfrFilters(rows, 200, active, both).visible)
        assertEquals(listOf(modified, fresh, unchanged), TfrFilters(rows, 100, state).visible)
    }

    @Test fun searchNarrowsFilterCountsWithoutChangingOrderOrSavedChoices() {
        val active = row { city = "Oakland" }
        val future = row {
            city = "Oakland"
            activeTime = 200
        }
        val other = row { city = "Richmond" }
        val rows = listOf(future, other, active)
        val selected = mapOf(TfrField.STATE to "California", TfrField.STATUS to "ACTIVE")
        val matches = rows.matchingText("oak")
        assertEquals(listOf(future, active), matches)
        val filters = TfrFilters(matches, 100, selected)
        assertEquals(listOf(active), filters.visible)
        assertEquals(listOf(2, 1, 1), filters.choices(TfrField.STATUS).map { it.count })
        assertEquals(listOf(future, active), TfrFilters(matches, 200, selected).visible)
        val empty = TfrFilters(rows.matchingText("no such city"), 100, selected)
        assertTrue(empty.visible.isEmpty())
        assertTrue(FilterChoice("California", "California", 0) in empty.choices(TfrField.STATE))
        assertEquals(listOf(other, active), TfrFilters(rows.matchingText(""), 100, selected).visible)
    }

    @Test fun statusCountsRespectOtherFiltersAndCountEachNoticeOnce() {
        val active = row {
            shapes += TfrShape(doubleArrayOf(), doubleArrayOf(), activeTime = 10)
            shapes += TfrShape(doubleArrayOf(), doubleArrayOf(), activeTime = 200)
        }
        val upcoming = row { activeTime = 200 }
        val uncertain = row { invalidTimes = true }
        val other = row { state = "Nevada" }
        val southernCalifornia = row { facility = "ZLA"; facilityName = "Los Angeles" }
        val rows = listOf(
            active, other, upcoming, uncertain, row { expireTime = 100 },
            row { type = "VIP" }, southernCalifornia,
        )
        val selected = mapOf(
            TfrField.STATE to "California", TfrField.TYPE to "Security",
            TfrField.STATUS to TfrStatus.ACTIVE.name,
        )
        val filters = TfrFilters(rows, 100, selected)
        assertEquals(listOf(active, southernCalifornia), filters.visible)
        assertEquals(listOf(
            FilterChoice(null, "All", 4),
            FilterChoice("ACTIVE", "Active", 2),
            FilterChoice("UPCOMING", "Upcoming", 1),
        ), filters.choices(TfrField.STATUS))
        assertEquals(listOf(
            FilterChoice(null, "All", 3),
            FilterChoice("California", "California", 2),
            FilterChoice("Nevada", "Nevada", 1),
        ), filters.choices(TfrField.STATE))
        assertEquals(listOf(active, upcoming, uncertain, southernCalifornia),
            TfrFilters(rows, 100, selected - TfrField.STATUS).visible)
    }

    @Test fun sameNoticesMoveBetweenFiltersWithoutARefresh() {
        val changing = row {
            shapes += TfrShape(doubleArrayOf(), doubleArrayOf(), activeTime = 100, expireTime = 200)
            shapes += TfrShape(doubleArrayOf(), doubleArrayOf(), activeTime = 300, expireTime = 400)
        }
        val rows = listOf(changing)
        fun selected(now: Long, status: TfrStatus) =
            TfrFilters(rows, now, mapOf(TfrField.STATUS to status.name)).visible
        assertEquals(rows, selected(99, TfrStatus.UPCOMING))
        assertEquals(rows, selected(100, TfrStatus.ACTIVE))
        assertTrue(selected(100, TfrStatus.UPCOMING).isEmpty())
        assertEquals(rows, selected(200, TfrStatus.UPCOMING))
        assertEquals(rows, selected(300, TfrStatus.ACTIVE))
        assertTrue(TfrFilters(rows, 400, emptyMap()).visible.isEmpty())
    }

    @Test fun uncertainNoticesStayInAllWithoutTheirOwnFilterOrAStaleSelection() {
        val first = row { invalidTimes = true }
        val second = row { invalidTimes = true }
        val rows = listOf(first, row(), second)
        val filters = TfrFilters(rows, 100, mapOf(TfrField.STATUS to TfrStatus.CHECK.name))
        assertTrue(filters.selected.isEmpty())
        assertEquals(rows, filters.visible)
        assertEquals(listOf("All", "Active", "Upcoming"), filters.choices(TfrField.STATUS).map { it.label })
        assertEquals(listOf(rows[1]), TfrFilters(rows, 100, mapOf(TfrField.STATUS to "ACTIVE")).visible)
        assertEquals(rows, TfrFilters(rows, 100, emptyMap()).visible)
    }

    @Test fun absentSelectionsAndMissingFieldsKeepTheirLabelsAndCounts() {
        val rows = listOf(row(), row { type = null })
        val filters = TfrFilters(rows, 100, mapOf(TfrField.STATUS to TfrStatus.UPCOMING.name))
        assertTrue(filters.visible.isEmpty())
        assertTrue(FilterChoice("UPCOMING", "Upcoming", 0) in filters.choices(TfrField.STATUS))
        val saved = TfrFilters(rows, 100, mapOf(TfrField.STATE to "Oregon"))
        assertTrue(FilterChoice("Oregon", "Oregon", 0) in saved.choices(TfrField.STATE))
        val all = TfrFilters(rows, 100, emptyMap())
        assertEquals(listOf("All", "Security", "Unknown"), all.choices(TfrField.TYPE).map { it.label })
    }
}
