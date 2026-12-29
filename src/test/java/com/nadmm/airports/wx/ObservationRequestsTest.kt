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

package com.nadmm.airports.wx

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ObservationRequestsTest {
    private val batch = setOf("KTTN", "KPHL")
    private val single = setOf("KPHL")

    @Test fun aStationHeaderAndAnOverlappingListJoinTheOriginalBatch() = runBlocking {
        val calls = mutableListOf<Set<String>>()
        val release = CompletableDeferred<Unit>()
        val requests = ObservationRequests(this) { ids, _, _ ->
            calls.add(ids)
            release.await()
        }
        val jobs = listOf(batch, single, setOf("KPHL", "KEWR")).map { ids ->
            launch(start = CoroutineStart.UNDISPATCHED) { requests.load(ids, force = false, cacheOnly = false) }
        }
        release.complete(Unit)
        jobs.joinAll()
        assertEquals(listOf(batch, setOf("KEWR")), calls)
        requests.load(single, force = false, cacheOnly = false)
        assertEquals(3, calls.size)
    }

    @Test fun previewNearbyAndStationOnlyRequestMissingIdsAndAllowTheIndividualReportOnMobile() = runBlocking {
        val preview = setOf("KTTN", "KDYL", "KPNE")
        val extra = setOf("KVAY", "KSMQ")
        val calls = mutableListOf<Pair<Set<String>, Boolean>>()
        val requests = ObservationRequests(this) { ids, _, cacheOnly -> calls.add(ids to cacheOnly) }
        val station = setOf("KDYL")
        val loads = listOf(preview to true, (preview + extra) to true, station to false, preview to true)
        loads.map { [ids, cacheOnly] ->
            launch(start = CoroutineStart.UNDISPATCHED) { requests.load(ids, force = false, cacheOnly) }
        }.joinAll()
        assertEquals(listOf(preview to true, extra to true, station to false), calls)
    }

    @Test fun aCacheReadOrAnOrdinaryLoadCannotBlockARequestedRefresh() = runBlocking {
        val calls = mutableListOf<Pair<Boolean, Boolean>>()
        val requests = ObservationRequests(this) { _, force, cacheOnly -> calls.add(force to cacheOnly) }
        val modes = listOf(false to true, false to false, true to false, true to false, false to false)
        modes.map { [force, cacheOnly] ->
            launch(start = CoroutineStart.UNDISPATCHED) { requests.load(single, force, cacheOnly) }
        }.joinAll()
        assertEquals(modes.take(3), calls)
    }

    @Test fun leavingOneScreenDoesNotCancelAnObservationNeededByAnother() = runBlocking {
        val release = CompletableDeferred<Unit>()
        var fetches = 0
        val requests = ObservationRequests(this) { _, _, _ ->
            fetches++
            release.await()
        }
        val list = launch(start = CoroutineStart.UNDISPATCHED) { requests.load(batch, true, false) }
        list.cancelAndJoin()
        val station = launch(start = CoroutineStart.UNDISPATCHED) { requests.load(single, false, false) }
        assertFalse(station.isCompleted)
        release.complete(Unit)
        station.join()
        assertEquals(1, fetches)
    }
}
