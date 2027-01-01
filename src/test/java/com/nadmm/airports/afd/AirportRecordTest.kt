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

import com.nadmm.airports.data.DatabaseUnavailableException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportRecordTest {
    @Test fun repairedAirportDatabaseInvalidatesTheSameRequestButKeepsThePageReadable() = runBlocking {
        val record = AirportRecord<Unit, String>(this)
        record.load(Unit, 8) { "Old" }
        assertEquals("Old", record.state.first { !it.loading }.data)
        record.load(Unit, 8) { error("Unchanged catalog") }
        record.load(Unit, 9) { "New" }
        assertEquals("Old", record.state.value.data)
        assertEquals(8L, record.state.value.revision)
        assertEquals("New", record.state.first { !it.loading }.data)
        assertEquals(9L, record.state.value.revision)
    }

    @Test fun duplicateLoadsShareOneReadAndChangingPreferencesKeepsThePageVisible() = runBlocking {
        val record = AirportRecord<AirportDetailsOptions, String>(this)
        val original = AirportDetailsOptions("KPAO", 30)
        record.load(original) { "Palo Alto" }
        record.load(original) { error("The first query is still in progress") }
        assertEquals("Palo Alto", record.state.first { !it.loading }.data)
        record.load(original) { error("The first query has already finished") }
        record.load(original.copy(home = "KSJC")) { "San Jose" }
        assertTrue(record.state.value.loading)
        assertEquals("Palo Alto", record.state.value.data)
        assertEquals("San Jose", record.state.first { !it.loading }.data)
        record.load(AirportDetailsOptions("KSJC", 60)) { "Wider radius" }
        assertEquals("Wider radius", record.state.first { !it.loading }.data)
    }

    @Test fun aSupersededReadCannotOverwriteTheCurrentRadius() = runBlocking {
        val record = AirportRecord<Int, Int>(this)
        val started = CompletableDeferred<Unit>()
        val finish = CountDownLatch(1)
        try {
            record.load(30) {
                started.complete(Unit)
                check(finish.await(10, TimeUnit.SECONDS))
                30
            }
            withTimeout(5000) { started.await() }
            record.load(60) { 60 }
            assertEquals(60, withTimeout(5000) { record.state.first { !it.loading }.data })
        } finally {
            finish.countDown()
        }
        coroutineContext.job.children.toList().forEach { it.join() }
        assertEquals(60, record.state.value.data)
    }

    @Test fun missingDatabaseIsDistinctFromAMissingRecordAndCanRecover() = runBlocking {
        val record = AirportRecord<Unit, String>(this)
        record.load(Unit) { throw DatabaseUnavailableException("fadds") }
        assertTrue(record.state.first { !it.loading }.missingDatabase)
        record.load(Unit) { null }
        val unavailable = record.state.first { !it.loading }
        assertNull(unavailable.data)
        assertFalse(unavailable.missingDatabase)
        record.load(Unit) { "airport" }
        assertEquals("airport", record.state.first { !it.loading }.data)
    }
}
