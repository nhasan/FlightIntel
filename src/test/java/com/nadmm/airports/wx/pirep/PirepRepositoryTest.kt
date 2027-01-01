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

package com.nadmm.airports.wx.pirep

import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.utils.readJsonOrNull
import com.nadmm.airports.wx.utils.writeJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.hours

class PirepRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val file get() = File(folder.root, "pirep_KAAA.json")
    private val now = 1_798_000_000_000L
    private val hour = 1.hours.inWholeMilliseconds
    private val entries = listOf(PirepEntry(rawText = "AAA UA /OV AAA/TM 1234/TP C172"))

    @Test fun successfulEmptySearchReplacesOldReportsAndUsesTheSameHourCache() = runBlocking {
        val first = PirepRepository.load(folder.root, "KAAA", false, now = now) { entries }
        assertEquals(ReportStatus.AVAILABLE, first.status)
        val cached = PirepRepository.load(folder.root, "KAAA", false, now = now + hour - 1) { error("Unexpected fetch") }
        assertEquals(ReportStatus.AVAILABLE, cached.status)
        assertEquals(now, cached.reports?.fetchTime)
        val empty = PirepRepository.load(folder.root, "KAAA", true, now = now + hour - 1) { emptyList() }
        assertEquals(ReportStatus.AVAILABLE, empty.status)
        assertTrue(empty.reports!!.entries.isEmpty())
        val saved = PirepRepository.load(folder.root, "KAAA", false, now = now + hour) { error("Unexpected fetch") }
        assertEquals(empty, saved)
        val expired = PirepRepository.load(folder.root, "KAAA", false, now = now + 2 * hour - 1) { entries }
        assertEquals(entries, expired.reports?.entries)
    }

    @Test fun forcedRefreshAndMalformedResponsesKeepTheSavedFileAndTimestamp() = runBlocking {
        writeJson(file, Pirep(now - hour, "KAAA", entries))
        val content = file.readText()
        val modified = file.lastModified()
        val xml = folder.newFile("response.xml")
        for (response in listOf(
            null, "<html>Unavailable</html>", "<response><data num_results='0'>",
            "<html><data num_results='0'/></html>",
            "<response><errors>Station unavailable</errors><data num_results='0'/></response>",
            "<response><errors><error>Failed</error></errors><data num_results='0'/></response>",
            "<response><data num_results='1'/></response>",
            "<response><data num_results='1'><AircraftReport/></data></response>",
            "<response><data_source name='tafs'/><data num_results='0'/></response>",
        )) {
            var callback: Long? = null
            val result = PirepRepository.load(folder.root, "KAAA", force = true, now = now, onCached = {
                callback = it.fetchTime
            }) {
                if (response == null) throw IOException("offline")
                xml.writeText(response)
                PirepParser.parse(xml)
            }
            assertEquals(now - hour, callback)
            assertEquals(ReportStatus.FAILED, result.status)
            assertEquals(now - hour, result.reports?.fetchTime)
            assertEquals(entries.single().rawText, result.reports?.entries?.single()?.rawText)
            assertEquals(content, file.readText())
            assertEquals(modified, file.lastModified())
        }
        xml.writeText("<response><data num_results='0'/></response>")
        val retry = PirepRepository.load(folder.root, "KAAA", false, now = now) { PirepParser.parse(xml) }
        assertEquals(Pirep(now, "KAAA"), retry.reports)
        assertEquals(retry.reports, readJsonOrNull<Pirep>(file))
    }

    @Test fun oldCacheCanBeReadWithoutReusingItsGuessedFacilityOrDistance() = runBlocking {
        file.writeText("""
            {"fetchTime":$now,"stationId":"KAAA","entries":[{"isValid":true,"stationId":"000",
             "receiptTime":$now,"latitude":40.0,"longitude":-70.0,"distanceNM":21,"bearing":80,
             "rawText":"000 UBUS31 KWBC 220525 PRCUS AAA UA /OV AAA/TP C172/RM DURC",
             "remarks":["DURC","During climb"],"tempCelsius":-1,
             "skyConditions":[{"skyCover":"BKN","baseFeetMSL":3000,"topFeetMSL":2147483647}]}]}
        """.trimIndent())
        val result = PirepRepository.load(folder.root, "KAAA", false, now = now) { error("Unexpected fetch") }
        assertEquals(ReportStatus.AVAILABLE, result.status)
        val item = result.reports!!.details(0f) { _, _ -> PirepPosition(1852f, 270f) }.single()
        assertEquals("AAA", item.facility)
        assertEquals("1 NM W", item.location)
        assertEquals("Base 3,000 ft MSL", item.layers.single().height)
        assertEquals("During climb", item.remarks)
        assertEquals("-1°C (30°F)", item.measurements.single().value)
    }

    @Test fun corruptOrWrongStationDataDoesNotMasqueradeAsAnEmptySearch() = runBlocking {
        file.writeText("{bad")
        val failed = PirepRepository.load(folder.root, "KAAA", false, now = now) { throw IOException() }
        assertEquals(ReportStatus.FAILED, failed.status)
        assertNull(failed.reports)
        assertFalse(file.exists())
        writeJson(file, Pirep(now, "KBBB", entries))
        val wrong = PirepRepository.load(folder.root, "KAAA", false, now = now) { throw IOException() }
        assertNull(wrong.reports)
        val previous = Pirep(now - hour, "KAAA", entries)
        val fallback = PirepRepository.load(folder.root, "KAAA", true, previous, now) { throw IOException() }
        assertEquals(previous, fallback.reports)
    }

    @Test(expected = CancellationException::class)
    fun cancellationDoesNotBecomeARefreshFailure() {
        runBlocking {
            PirepRepository.load(folder.root, "KAAA", true) { throw CancellationException() }
        }
    }
}
