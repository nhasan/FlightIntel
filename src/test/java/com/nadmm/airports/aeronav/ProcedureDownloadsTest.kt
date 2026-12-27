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

package com.nadmm.airports.aeronav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcedureDownloadsTest {
    private val files = listOf("A", "B", "B", "C", "D", LEGENDS)
    private val ready = ProcedureDownloads(mapOf("B" to "/B", LEGENDS to "/front"))
    private val batch = ready.downloadAll(files)

    @Test
    fun countsFilesOnceAndDistinguishesTheCurrentTransferFromTheQueue() {
        assertEquals(3, batch.total)
        assertEquals(0, batch.done)
        assertEquals(ProcedureFileState.DOWNLOADING, batch.status("A"))
        assertEquals(ProcedureFileState.SAVED, batch.status("B"))
        assertEquals(ProcedureFileState.QUEUED, batch.status("D"))
        assertEquals(listOf("B"), batch.removable)
        assertSame(batch, batch.downloadAll(files))
        assertSame(batch, batch.completed("C", "/C"))
    }

    @Test
    fun tappingDuringDownloadAllMakesTheRequestedChartNextAndOpensItOnlyOnce() {
        val requested = batch.request("D").request("D")
        assertEquals(listOf("D", "C"), requested.waiting)
        val first = requested.completed("A", "/A")
        assertNull(first.viewer)
        assertEquals("D", first.active)
        val next = first.completed("D", "/D")
        assertEquals("D", next.viewer)
        assertEquals("/D", next.saved[next.viewer])
        assertEquals(2, next.done)
        assertEquals("C", next.active)
        val done = next.copy(viewer = null).completed("C", "/C")
        assertNull(done.viewer)
        assertFalse(done.bulk)
        assertTrue(done.waiting.isEmpty())
        assertSame(done, done.downloadAll(files))
    }

    @Test
    fun onlyTheLastTapCanOpenAPdfEvenWhenItIsAlreadySaved() {
        val latest = ready.request("A").request("D")
        assertNull(latest.completed("A", "/A").viewer)
        assertEquals("D", latest.completed("A", "/A").completed("D", "/D").viewer)
        assertEquals("A", batch.request("D").request("A").completed("A", "/A").viewer)
        val saved = batch.request("D").request("B")
        assertEquals("B", saved.viewer)
        assertNull(saved.openAfter)
        assertNull(saved.copy(viewer = null).completed("A", "/A").completed("D", "/D").viewer)
    }

    @Test
    fun stopPreservesTheActiveFileAndRestartOnlyDownloadsTheRemainingFiles() {
        val stopping = batch.request("D").stop()
        assertTrue(stopping.stopping)
        assertEquals("A", stopping.active)
        assertTrue(stopping.waiting.isEmpty())
        assertNull(stopping.openAfter)
        val stopped = stopping.completed("A", "/A")
        assertFalse(stopped.bulk)
        assertNull(stopped.active)
        assertEquals(ProcedureFileState.MISSING, stopped.status("D"))
        val restarted = stopped.downloadAll(files)
        assertEquals("C", restarted.active)
        assertEquals(listOf("D"), restarted.waiting)
        assertEquals(2, restarted.total)
    }

    @Test
    fun singleChartFailuresNeverPresentAnAirportWideRetry() {
        val single = ready.request("A").completed("A", null)
        assertFalse(single.retryBatch)
        assertEquals(ProcedureFileState.FAILED, single.status("A"))
        val partial = batch.completed("A", null)
        assertTrue(partial.retryBatch)
        val retry = partial.request("A")
        assertEquals(1, retry.done)
        assertEquals("A", retry.waiting.first())
        assertFalse(retry.completed("C", "/C").completed("A", "/A").retryBatch)
    }

    @Test
    fun aFailedOrInterruptedTransferNeverOpensAndRetriesAreLimitedToMissingFiles() {
        val partial = batch.request("A").completed("A", null).completed("C", "/C")
        assertEquals(ProcedureFileState.FAILED, partial.status("A"))
        assertNull(partial.viewer)
        val stopped = partial.interrupted()
        assertFalse(stopped.bulk)
        assertNull(stopped.active)
        assertEquals(ProcedureFileState.MISSING, stopped.status("D"))
        val retry = stopped.downloadAll(files)
        assertEquals(2, retry.total)
        assertEquals("A", retry.active)
        assertEquals(listOf("D"), retry.waiting)
        val result = retry.request("A").completed("A", "/A")
        assertEquals("A", result.viewer)
        assertTrue(result.failed.isEmpty())
        assertEquals(ProcedureFileState.SAVED, result.status("A"))
    }
}
