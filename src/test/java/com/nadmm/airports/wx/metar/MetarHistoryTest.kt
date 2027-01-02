/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.wx.metar

import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MetarHistoryTest {
    private val fetched = Instant.parse("2026-11-01T10:00:00Z").toEpochMilli()
    private val reports = listOf(24, 12, 8, 6, 2, 1).map {
        Metar(stationId = "KMCE", observationTime = fetched - it.hours.inWholeMilliseconds, metarType = "METAR")
    }
    private val saved = MetarHistory(reports, fetched)

    @Test fun windowsEndAtFetchTimeAndRetainOnlyVisibleSelection() {
        val day = HistoryWindow(saved, 24)
        val half = HistoryWindow(saved, 12)
        val recent = HistoryWindow(saved, 6)
        assertEquals(reports, day.observations)
        assertEquals(reports.drop(1), half.observations)
        assertEquals(reports.takeLast(3), recent.observations)
        assertSame(reports.last(), day.selected(null))
        assertSame(reports[2], half.selected(reports[2].historyKey))
        assertSame(reports.last(), recent.selected(reports[2].historyKey))
        assertNull(HistoryWindow(saved.copy(observations = reports.take(2)), 6).selected(null))
    }

    @Test fun correctionsStaySelectedAndDoNotHideSpecialObservations() {
        val routine = reports.last()
        val corrected = routine.copy(flags = mutableSetOf(MetarFlag.CORRECTED))
        val special = routine.copy(metarType = "SPECI")
        val window = HistoryWindow(MetarHistory(listOf(corrected, special), fetched), 6)
        assertSame(corrected, window.selected(routine.historyKey))
        assertSame(special, window.selected(special.historyKey))
        assertEquals("Corrected METAR", corrected.historyType)
        assertEquals("SPECI", special.historyType)
    }

    @Test fun coverageUsesActualObservationsAndDistinguishesRepeatedHours() {
        val window = HistoryWindow(saved.copy(observations = reports.takeLast(2)), 6)
        assertEquals("2 reports · Nov 1, 01:00 PDT – Nov 1, 01:00 PST", window.coverage(ZoneId.of("America/Los_Angeles")))
        val one = HistoryWindow(saved.copy(observations = reports.takeLast(1)), 6)
        assertEquals("1 report · Nov 1, 09:00 UTC", one.coverage(ZoneId.of("UTC")))
        assertTrue(HistoryWindow(saved, 24).coverage(ZoneId.of("UTC")).contains("Oct 31"))
    }

    @Test fun freshCacheAvoidsDownloadAndExpiryRefreshesJustOnce() = runBlocking {
        val updated = saved.copy(fetched = fetched + 30.minutes.inWholeMilliseconds)
        var calls = 0
        val loader = HistoryLoader({ saved }) {
            calls++
            updated
        }
        loader.load(false, updated.fetched - 1)
        assertEquals(0, calls)
        assertSame(saved, loader.state.value.history)
        loader.load(false, updated.fetched)
        loader.load(false, updated.fetched)
        assertEquals(1, calls)
        assertSame(updated, loader.state.value.history)
    }

    @Test fun failedForcedRefreshPreservesOriginalTimestampAndRetryCanReturnEmpty() = runBlocking {
        var offline = true
        val empty = MetarHistory(emptyList(), fetched + 100)
        val loader = HistoryLoader({ saved }) {
            if (offline) throw IOException()
            empty
        }
        loader.load(true, fetched + 100)
        assertEquals(HistoryState(saved, failed = true), loader.state.value)
        offline = false
        loader.load(true, fetched + 100)
        assertEquals(HistoryState(empty), loader.state.value)
    }

    @Test fun noCacheOnFailureIsDifferentFromNoObservations() = runBlocking {
        val loader = HistoryLoader({ null }) { throw IOException() }
        loader.load(false, fetched)
        assertEquals(HistoryState(failed = true), loader.state.value)
    }

    @Test fun overlappingRequestsStayWithTheirOwnStationAndCancellationKeepsCache() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val result = CompletableDeferred<MetarHistory>()
        var requests = 0
        val old = HistoryLoader({ saved }) {
            requests++
            started.complete(Unit)
            result.await()
        }
        val loading = launch { old.load(force = true) }
        started.await()
        old.load(force = true)
        assertEquals(1, requests)
        assertSame(saved, old.state.value.history)
        val other = saved.copy(observations = reports.map { it.copy(stationId = "KSFO") })
        val next = HistoryLoader({ null }) { other }
        next.load(force = false)
        loading.cancelAndJoin()
        assertFalse(old.state.value.refreshing)
        assertFalse(old.state.value.failed)
        assertSame(other, next.state.value.history)
    }
}
