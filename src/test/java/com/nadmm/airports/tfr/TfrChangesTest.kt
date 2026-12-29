package com.nadmm.airports.tfr

import com.nadmm.airports.notams.NotamChange.MODIFIED
import com.nadmm.airports.notams.NotamChange.NEW
import com.nadmm.airports.notams.NotamVisit
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TfrChangesTest {
    private val saved = mutableMapOf<String, Set<String>>()
    private val origin = TfrSearch(0.0, 0.0)

    private fun visit(airport: String? = null): NotamVisit {
        val key = tfrHistoryKey(airport)
        return NotamVisit(saved[key]) { saved[key] = it }
    }

    private fun notice(id: String, longitude: Double = 0.2, end: Long = 500) = Tfr().apply {
        notamId = id
        name = "Test"
        reason = "Security"
        text = "REMAIN CLEAR"
        shapes += TfrShape(
            doubleArrayOf(-0.1, -0.1, 0.1, 0.1),
            doubleArrayOf(longitude, longitude + 0.1, longitude + 0.1, longitude),
            activeTime = 100, expireTime = end,
        )
    }

    private fun feed(vararg notices: Tfr, failed: Boolean = false) =
        TfrFeed(TfrList().apply { entries.addAll(notices) }, refreshFailed = failed)

    @Test fun restoringAVisitKeepsTheOriginalComparisonButANewVisitStartsFresh() {
        assertFalse(feed(notice("1")).resultsFor(visit(), null, null, 100).hasChanges)
        val browsing = visit()
        val next = feed(notice("1").apply { reason = "Fire" }, notice("2"))
        val changes = next.resultsFor(browsing, null, null, 100).rowsAt(100).map { it.change }
        assertEquals(listOf(MODIFIED, NEW), changes)
        val restored = NotamVisit(browsing.baselineEntries()?.toSet()) {}
        assertEquals(changes, next.resultsFor(restored, null, null, 120).rowsAt(120).map { it.change })
        assertFalse(next.resultsFor(visit(), null, null, 120).hasChanges)
    }

    @Test fun detailRestorationAndRetryKeepTheOriginalVisitHistoryAndBadges() {
        val first = feed(notice("1"))
        assertFalse(first.resultsFor(visit("KTTN"), origin, null, 100).hasChanges)
        val baseline = saved.toMap()
        val changed = feed(notice("1").apply { text = "UPDATED" }, notice("2"))
        val details = changed.resultsFor(visit("KTTN"), origin, null, 100, recordVisit = false)
        assertEquals(listOf(MODIFIED, NEW), details.rowsAt(200).map { it.change })
        assertTrue(details.rowsAt(500).isEmpty())
        assertEquals(baseline, saved)
        assertEquals("UPDATED", details.notice("1")?.text)
        val refreshed = changed.resultsFor(visit("KTTN"), origin, null, 100)
        assertEquals(listOf(MODIFIED, NEW), refreshed.rowsAt(100).map { it.change })
        assertNotEquals(baseline, saved)
        assertFalse(changed.resultsFor(visit("KTTN"), origin, null, 100).hasChanges)
    }

    @Test fun returningFromASwitchedPreviewRecordsOnlyTheThenLiveAirportNotices() {
        val feed = feed(notice("end", end = 120), notice("here"), notice("far", longitude = 2.0))
        val visit = visit("PHKO")
        val results = feed.resultsFor(visit, origin, null, 100, recordVisit = false)
        assertTrue(results.rowsAt(600).isEmpty())
        assertTrue(saved.isEmpty())
        val recorded = TfrLiveVisit(feed, visit, origin).record(120)
        assertEquals(listOf("here"), recorded?.map { it.substringBefore('\t') })
        assertEquals(mapOf(tfrHistoryKey("PHKO") to recorded?.toSet()), saved)
        assertEquals(listOf("here"), results.rowsAt(120).map { it.tfr.notamId })
    }

    @Test fun compareAgainstPreviousVisitThroughRefreshPreviewAndMapSelection() {
        val original = feed(notice("1"), notice("2"))
        assertFalse(original.resultsFor(visit(), null, null, 100).hasChanges)

        val next = visit()
        val changed = feed(notice("3", end = 200), notice("2"), notice("1").apply { reason = "Fire" })
        repeat(2) {
            val results = changed.resultsFor(next, null, null, 100)
            val rows = results.rowsAt(100)
            assertEquals(listOf(NEW, null, MODIFIED), rows.map { it.change })
            val hit = TfrHit(rows.last(), rows.last().shapes)
            assertEquals(MODIFIED, hit.row.change)
            assertEquals(listOf(null, MODIFIED), results.rowsAt(200).map { it.change })
            assertEquals(NEW, results.rowsAt(100).first().change)
        }
        assertFalse(changed.resultsFor(visit(), null, null, 100).hasChanges)
    }

    @Test fun compareOnlyWithinEachAirportsLiveRadiusAndIgnoreAirportInfoChecks() {
        val first = feed(notice("1"), notice("2", longitude = 3.0))
        assertFalse(first.resultsFor(visit(), null, null, 100).hasChanges)
        assertFalse(first.resultsFor(visit("KSFO"), origin, null, 100).hasChanges)
        val changed = feed(notice("2"), notice("1").apply { reason = "Fire" }, notice("3", longitude = 4.0))
        assertEquals(2, changed.nearby(origin, 100).count)
        assertFalse(changed.resultsFor(visit("KSQL"), origin, null, 100).hasChanges)
        val local = changed.resultsFor(visit("ksfo"), origin, null, 100).rowsAt(100)
        assertEquals(mapOf("1" to MODIFIED, "2" to NEW), local.associate { it.tfr.notamId to it.change })
        val nationwide = changed.resultsFor(visit(), null, origin, 100).rowsAt(100)
        assertEquals(mapOf("1" to MODIFIED, "2" to MODIFIED, "3" to NEW),
            nationwide.associate { it.tfr.notamId to it.change })
    }

    @Test fun failuresNeverEstablishOrReplaceHistoryAndAValidEmptyFeedDoes() {
        val stale = feed(notice("1"), failed = true)
        assertFalse(stale.resultsFor(visit(), null, null, 100).hasChanges)
        assertTrue(saved.isEmpty())
        val current = feed(notice("2"))
        assertFalse(current.resultsFor(visit(), null, null, 100).hasChanges)
        assertEquals(NEW, stale.resultsFor(visit(), null, null, 100).rowsAt(100).single().change)
        assertFalse(current.resultsFor(visit(), null, null, 100).hasChanges)
        assertTrue(feed().resultsFor(visit(), null, null, 100).rowsAt(100).isEmpty())
        assertEquals(NEW, current.resultsFor(visit(), null, null, 100).rowsAt(100).single().change)
    }

    @Test fun metadataClockPositionAndTextWrappingDoNotProduceModifications() {
        val original = notice("1").apply { text = "REMAIN\\nCLEAR" }
        val loadedAgain = notice("1").apply {
            createTime = 111
            modifyTime = 222
            text = "  REMAIN  \r\nCLEAR "
        }
        assertEquals(original.fingerprint(), loadedAgain.fingerprint())
        val old = feed(original).resultsFor(visit(), null, origin, 80)
        assertEquals(TfrStatus.UPCOMING, old.rowsAt(80).single().timingAt(80).status)
        val later = feed(loadedAgain).resultsFor(visit(), null, TfrSearch(1.0, 2.0), 120)
        assertEquals(TfrStatus.ACTIVE, later.rowsAt(120).single().timingAt(120).status)
        assertNull(later.rowsAt(120).single().change)
    }

    @Test fun publishedFieldsAndUnmappedNoticesAreCompared() {
        val original = notice("1").fingerprint()
        val updates = listOf(
            notice("1", longitude = 0.3), notice("1", end = 501),
            notice("1").apply { maxAltitudeFeet = 4500 },
            notice("1").apply { instructions += "Contact tower" },
            notice("1").apply { text = "DO NOT ENTER" },
        )
        for (updated in updates) assertNotEquals(original, updated.fingerprint())
        val unmapped = Tfr().apply { notamId = "2" }
        val first = feed(notice("1")).resultsFor(visit(), null, null, 100)
        assertFalse(first.hasChanges)
        val next = feed(unmapped).resultsFor(visit(), null, null, 100)
        assertEquals(NEW, next.rowsAt(100).single().change)
    }
}
