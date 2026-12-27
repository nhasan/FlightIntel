package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.ui.FlightPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours

class TfrPreviewTest {
    private val start = Instant.parse("2026-12-20T18:00:00Z")
    private fun at(hour: Int) = start.toEpochMilli() + hour.hours.inWholeMilliseconds

    private fun area(from: Int, until: Int, longitude: Double = 0.0) = TfrShape(
        doubleArrayOf(-0.1, -0.1, 0.1, 0.1),
        doubleArrayOf(longitude, longitude + 0.1, longitude + 0.1, longitude),
        activeTime = at(from), expireTime = at(until),
    )

    @Test fun presetsRecalculateCountsAndCountdownsAndNowRestoresSkippedNotices() {
        val old = Tfr().apply { shapes += area(0, 2) }
        val future = Tfr().apply { shapes += area(2, 6) }
        val data = TfrListData(TfrResults(listOf(old, future)))
        val active = mapOf(TfrField.STATUS to TfrStatus.ACTIVE.name)
        fun filtered(state: TfrListState) = TfrFilters(requireNotNull(state.rows), state.now, active)
        val live = TfrListState(data, null, at(0))
        assertEquals(old, filtered(live).visible.single().tfr)
        assertEquals(listOf(2, 1, 1), filtered(live).choices(TfrField.STATUS).map { it.count })
        val two = TfrListState(data, FlightPreview.after(2, start), at(0))
        assertEquals(future, filtered(two).visible.single().tfr)
        assertEquals(listOf(1, 1, 0), filtered(two).choices(TfrField.STATUS).map { it.count })
        assertEquals("Ends in 4 h", future.countdown(two.now))
        assertTrue(filtered(TfrListState(data, FlightPreview.after(6, start), at(0))).visible.isEmpty())
        assertEquals(old, filtered(TfrListState(data, null, at(1))).visible.single().tfr)
    }

    @Test fun airportAndMapUseOnlyUnexpiredFootprintsAtTheSelectedTime() {
        val near = area(0, 2)
        val far = area(2, 6, longitude = 2.0)
        val notice = Tfr().apply { shapes.addAll(listOf(near, far)) }
        val entries = listOf(notice)
        val search = TfrSearch(0.0, 0.0)
        val airport = TfrListData(TfrResults(entries, airport = search))
        val nationwide = TfrListData(TfrResults(entries, device = search))
        val preview = FlightPreview.after(2, start)
        assertTrue(requireNotNull(TfrListState(airport, preview, at(0)).rows).isEmpty())
        val state = TfrListState(nationwide, preview, at(0))
        val row = requireNotNull(state.rows).single()
        assertEquals(listOf(far), row.shapes)
        assertFalse(TfrFootprint(row, near).isVisibleAt(state.now))
        assertTrue(TfrFootprint(row, far).isVisibleAt(state.now))
        assertEquals(TfrStatus.ACTIVE, TfrHit(row, row.shapes).timingAt(state.now).status)
        assertEquals(listOf(near), requireNotNull(TfrListState(airport, null, at(1)).rows).single().shapes)
    }

    @Test fun refreshChangesTheFeedButKeepsThePreviewAndActualCacheTimestampSeparate() {
        val old = TfrListData(TfrResults(listOf(Tfr().apply { shapes += area(0, 2) })), updatedAt = at(-1))
        val selected = FlightPreview.after(6, start)
        val saved = TfrListState(old.copy(loading = true, failed = true), selected, at(0))
        assertTrue(saved.loading)
        assertEquals(at(-1), saved.cachedAt)
        assertTrue(requireNotNull(saved.rows).isEmpty())
        val new = Tfr().apply { shapes += area(4, 8) }
        val refreshed = TfrListState(TfrListData(TfrResults(listOf(new)), updatedAt = at(1)), selected, at(1))
        assertEquals(saved.now, refreshed.now)
        assertNull(refreshed.cachedAt)
        assertEquals(TfrStatus.ACTIVE, requireNotNull(refreshed.rows).single().timingAt(refreshed.now).status)
    }

    @Test fun toolbarCountsMatchingNoticesAndSeparatesUnmappedAndExpiredAreas() {
        val multi = Tfr().apply { shapes.addAll(listOf(area(0, 2), area(2, 6))) }
        val noOutline = Tfr().apply {
            activeTime = at(0)
            expireTime = at(6)
        }
        val firstOnly = Tfr().apply { shapes += area(0, 1) }
        val data = TfrListData(TfrResults(listOf(multi, noOutline, firstOnly)))
        val live = TfrListState(data, null, at(0))
        val rows = requireNotNull(live.rows)
        val mapped = rows.mappedAt(live.now)
        assertEquals(listOf(multi, firstOnly), mapped.map { it.tfr })
        assertEquals("3 TFRs", live.subtitle(false, rows.size, null))
        assertEquals("2 of 3 TFRs", live.subtitle(false, 2, null))
        assertEquals("2 of 3 mapped", live.subtitle(false, rows.size, mapped.size))
        assertEquals("0 of 1 mapped", live.subtitle(false, 1, 0))
        assertEquals("1 of 3 within 50 NM", live.subtitle(true, 1, null))
        assertEquals("3 within 50 NM", live.subtitle(true, 3, 3))
        assertEquals(listOf(multi), rows.mappedAt(at(2)).map { it.tfr })
        assertTrue(rows.mappedAt(at(6)).isEmpty())
    }

    @Test fun toolbarUsesLiveFeedAgeEvenWhilePreviewingAndRetryingSavedData() {
        val saved = TfrListData(TfrResults(emptyList()), loading = true, failed = true, updatedAt = at(0))
        val preview = TfrListState(saved, FlightPreview.after(6, start), at(1))
        assertEquals("just now", preview.age(at(0)))
        assertEquals("3 min ago", preview.age(at(0) + 180_000))
        assertEquals("1 h ago", preview.age(at(1)))
        assertEquals(at(6), preview.now)
        assertEquals("Saved data only", preview.subtitle(false, 0, null))
        val success = TfrListState(saved.copy(loading = false, failed = false), null, at(1))
        assertEquals("0 TFRs", success.subtitle(false, 0, null))
        assertEquals("1 h ago", success.age(at(1)))
        assertNull(success.cachedAt)
    }

    @Test fun toolbarDistinguishesAnEmptyResultFromNoFeed() {
        val loading = TfrListState(TfrListData(loading = true), null, at(0))
        val failed = TfrListState(TfrListData(failed = true), null, at(0))
        assertEquals("Loading…", loading.subtitle(false, 0, null))
        assertEquals("Couldn't load TFRs", failed.subtitle(false, 0, null))
        assertNull(failed.age(at(1)))
        val tfr = Tfr().apply { shapes += area(0, 2) }
        val single = TfrListState(TfrListData(TfrResults(listOf(tfr))), null, at(0))
        assertEquals("1 TFR", single.subtitle(false, 1, 1))
    }

    @Test fun bannerUsesTheSelectedInstantsDateAndDaylightOffset() {
        val zone = ZoneId.of("America/New_York")
        assertEquals("Preview · Dec 21, 2026 00:00 UTC", previewLabel(at(6), ZoneId.of("UTC")))
        assertEquals("Preview · Dec 20, 2026 19:00 EST", previewLabel(at(6), zone))
        val summer = Instant.parse("2027-07-01T17:00:00Z")
        assertEquals("Preview · Jul 1, 2027 13:00 EDT", previewLabel(summer.toEpochMilli(), zone))
    }
}
