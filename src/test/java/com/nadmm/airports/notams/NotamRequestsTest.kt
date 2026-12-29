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

import com.nadmm.airports.utils.FeedRequests
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NotamRequestsTest {
    private val requests = FeedRequests<NotamResult>()
    private val cache = NotamResult.Loaded(emptyList(), Instant.EPOCH)
    private val fresh = NotamResult.Loaded(emptyList(), Instant.EPOCH.plusSeconds(50))

    @Test fun manualRefreshUpgradesAnOverlappingCacheLookupAndAllThreeCallersGetFreshData() = runBlocking {
        val reading = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        var downloads = 0
        val details = async(Dispatchers.IO) {
            requests.load("SFO", false, cached = {
                reading.complete(Unit)
                assertTrue(release.await(5, TimeUnit.SECONDS))
                cache
            }) { downloads++; fresh }
        }
        withTimeout(5_000) { reading.await() }
        val list = async(start = CoroutineStart.UNDISPATCHED) {
            requests.load("SFO", true, { error("Repeated cache read") }) { error("Second download") }
        }
        val navaid = async(start = CoroutineStart.UNDISPATCHED) {
            requests.load("SFO", false, { error("Repeated cache read") }) { error("Third download") }
        }
        release.countDown()
        for (call in listOf(details, list, navaid)) assertSame(fresh, call.await())
        assertEquals(1, downloads)
        assertSame(cache, requests.load("SFO", false, { cache }) { error("Unneeded download") })
    }

    @Test fun cancellationOfAWaiterDoesNotAffectAnotherReaderOrBlockDifferentLocations() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val failed = cache.copy(error = "Offline")
        val owner = async(Dispatchers.IO) {
            requests.load("JFK", true, { error("Skipped refresh") }) {
                started.complete(Unit)
                assertTrue(release.await(5, TimeUnit.SECONDS))
                failed
            }
        }
        withTimeout(5_000) { started.await() }
        val waiter = async(start = CoroutineStart.UNDISPATCHED) {
            requests.load("JFK", false, { error("Duplicate") }) { error("Duplicate") }
        }
        val refresh = async(start = CoroutineStart.UNDISPATCHED) {
            requests.load("JFK", true, { error("Duplicate") }) { error("Duplicate") }
        }
        waiter.cancel()
        try {
            assertSame(cache, requests.load("TTN", false, { cache }) { error("Unexpected download") })
        } finally {
            release.countDown()
        }
        assertSame(failed, owner.await())
        assertSame(failed, refresh.await())
        assertSame(fresh, requests.load("JFK", true, { error("Skipped retry") }) { fresh })
    }

    @Test fun sharedResponseReusesDecodedAirportRowsButScopesEachRadioIndependently() {
        val airport = NotamTarget("JFK", "John F Kennedy Intl", displayCode = "KJFK")
        val vor = NotamTarget("JFK", "Kennedy", "VOR/DME")
        val vot = NotamTarget("JFK", "Kennedy", "VOT")
        val rows = listOf("NAV VOR U/S", "NAV DME U/S", "NAV VOT U/S", "NAV ILS RWY 22L U/S", "RWY 04R CLSD")
        val feed = fresh.copy(notams = rows.mapIndexed { index, text ->
            Notam().apply {
                this.text = text
                location = "JFK"
                classification = "DOM"
                notamID = "12/00$index"
            }
        })
        val preview = feed.items(NotamTarget("JFK", null))
        assertEquals(rows, preview.map { it.text })
        assertEquals(rows.take(2), feed.items(vor).map { it.text })
        assertEquals(listOf(rows[2]), feed.items(vot).map { it.text })
        assertSame(preview, feed.items(airport))
        assertNotSame(preview, feed.items(NotamTarget("TTN", "Trenton")))
    }
}
