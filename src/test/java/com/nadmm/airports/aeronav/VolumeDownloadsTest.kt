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

import com.nadmm.airports.ui.DownloadNetwork
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale

class VolumeDownloadsTest {
    private val cycle = ProcedureCycle(
        "2613", Instant.parse("2026-12-24T09:01:00Z"), Instant.parse("2027-01-21T09:01:00Z"),
    )
    private val volume = ChartVolume("NE-2", linkedSetOf("a.pdf", "b.pdf", "c.pdf", "d.pdf", "e.pdf"))

    @Test
    fun indexesDistinctPublishedPagesForEveryAirportAndOrdersTheHomeVolumeFirst() {
        val index = VolumeIndex().apply {
            add("SW-2", "SJC", "sw.pdf", "A")
            add("NE-2", "TTN", "shared.pdf", "")
            add("AK-1", "ANC", "ak.pdf", "C")
            add("NE-2", "TTN", "shared.pdf", "")
            add("NE-2", "SYR", "shared.pdf", "")
            add("NE-2", "TTN", "deleted.pdf", "D")
            add("NE-3", "OLD", "retired.pdf", "D2")
            add("SW-2", "SJC", LEGENDS, "")
            add("SW-2", "SJC", "../page.pdf", "")
            add("", "BAD", "missing.pdf", "")
        }
        val charts = requireNotNull(index.catalog(cycle, "TTN"))
        assertEquals("NE-2", charts.home)
        assertEquals(listOf("NE-2", "AK-1", "SW-2"), charts.volumes.map { it.code })
        assertEquals(1, charts.volume("NE-2")?.total)
        assertEquals("NE-2", charts.byAirport["SYR"])
        assertEquals("SW-2", charts.byAirport["SJC"])
        assertNull(charts.byAirport["BAD"])
        assertNull(charts.byAirport["OLD"])
        assertEquals(setOf("sw.pdf"), charts.volume("SW-2")?.files)
        val noHome = requireNotNull(index.catalog(cycle, "NIL"))
        assertNull(noHome.home)
        assertEquals(listOf("AK-1", "NE-2", "SW-2"), noHome.volumes.map { it.code })
        assertNull(VolumeIndex().catalog(cycle, null))
    }

    @Test
    fun storageLabelsUseMegabytesEvenForASingleSmallChart() {
        assertEquals("<0.1 MB of storage used", chartStorageUsed(8_000, Locale.US))
        assertEquals("0.1 MB of storage used", chartStorageUsed(100_000, Locale.US))
        assertEquals("0.2 MB of storage used", chartStorageUsed(214_000, Locale.US))
        assertEquals("123.5 MB of storage used", chartStorageUsed(123_480_000, Locale.US))
        assertEquals("123,5 MB of storage used", chartStorageUsed(123_480_000, Locale.GERMANY))
    }

    @Test
    fun regionStorageIncludesOnlySavedChartsAndWaitsForEveryVolume() {
        val other = ChartVolume("NE-1", setOf("f.pdf"))
        val northeast = ChartRegion("NE", listOf(other, volume), isHome = false)
        val partial = mapOf("NE-2" to VolumeUsage(2, 800), "SW-1" to VolumeUsage(5, 900))
        assertNull(northeast.usage(partial))
        assertEquals(VolumeUsage(2, 800), northeast.usage(partial + ("NE-1" to VolumeUsage())))
        assertEquals(VolumeUsage(3, 1200), northeast.usage(partial + ("NE-1" to VolumeUsage(1, 400))))
    }

    @Test
    fun retriesOnlyMissingFilesAndCountsBytesAndSuccessfulSavesSeparatelyFromAttempts() = runBlocking {
        val files = mutableMapOf("a.pdf" to 10L, "c.pdf" to 20L)
        val called = mutableListOf<String>()
        val progress = mutableListOf<VolumeProgress>()
        val saved = mutableListOf<VolumeUsage>()
        val failed = volume.downloadMissing(files, { null }, { name ->
            called += name
            if (name == "d.pdf") 0L else 30L.also { files[name] = it }
        }) { batch, usage ->
            progress += batch
            saved += usage
        }
        assertEquals(VolumeInterruption.FAILED, failed)
        assertEquals(listOf("b.pdf", "d.pdf", "e.pdf"), called)
        assertEquals(listOf(0, 1, 2, 3), progress.map { it.done })
        assertTrue(progress.all { it.total == 3 })
        assertEquals(listOf(2, 3, 3, 4), saved.map { it.count })
        assertEquals(90L, saved.last().bytes)
        called.clear()
        val retried = volume.downloadMissing(files, { null }, { called += it; 42L }) { batch, usage ->
            assertEquals(1, batch.total)
            saved += usage
        }
        assertNull(retried)
        assertEquals(listOf("d.pdf"), called)
        assertEquals(VolumeUsage(5, 132L), saved.last())
    }

    @Test
    fun stopAndNetworkHandoverFinishTheCurrentFileAndLeaveTheRestForLater() = runBlocking {
        for (reason in listOf(VolumeInterruption.STOPPED, VolumeInterruption.METERED, VolumeInterruption.OFFLINE)) {
            var interrupted: VolumeInterruption? = null
            var latest: VolumeUsage? = null
            val called = mutableListOf<String>()
            val result = volume.downloadMissing(emptyMap(), { interrupted }, { name ->
                called += name
                interrupted = reason
                31L
            }) { _, usage -> latest = usage }
            assertEquals(reason, result)
            assertEquals(listOf("a.pdf"), called)
            assertEquals(VolumeUsage(1, 31L), latest)
        }
    }

    @Test
    fun checksNetworkAndExpiryBeforeStartingAnotherFile() {
        assertNull(cycle.interruption(DownloadNetwork.OK, cycle.starts.minusSeconds(1)))
        assertNull(cycle.interruption(DownloadNetwork.OK, cycle.starts))
        assertEquals(VolumeInterruption.OFFLINE, cycle.interruption(DownloadNetwork.OFFLINE, cycle.starts))
        assertEquals(VolumeInterruption.METERED, cycle.interruption(DownloadNetwork.METERED, cycle.starts))
        assertEquals(VolumeInterruption.EXPIRED, cycle.interruption(DownloadNetwork.OK, cycle.expires))
    }

    @Test
    fun stopsOnLostStorageOrThreeConsecutiveFailures() = runBlocking {
        var attempts = 0
        val storage = volume.downloadMissing(emptyMap(), { null }, { attempts++; null }) { _, _ -> }
        assertEquals(VolumeInterruption.STORAGE, storage)
        assertEquals(1, attempts)
        attempts = 0
        val failed = volume.downloadMissing(emptyMap(), { null }, { attempts++; 0L }) { _, _ -> }
        assertEquals(VolumeInterruption.FAILED, failed)
        assertEquals(3, attempts)
        attempts = 0
        volume.downloadMissing(emptyMap(), { null }, { if (++attempts == 3) 10L else 0L }) { _, _ -> }
        assertEquals(5, attempts)
    }
}
