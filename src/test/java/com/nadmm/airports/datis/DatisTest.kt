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

package com.nadmm.airports.datis

import com.nadmm.airports.utils.SystemUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant
import kotlin.time.Duration.Companion.minutes

class DatisTest {
    @get:Rule val folder = TemporaryFolder()
    private val file get() = File(folder.root, "datis_KSFO.json")
    private val combined = """
        [{"icaolocation":"KSFO","atistype":"C","atiscode":"K","issuedtimestamp":"2026-12-19T10:53:00-08:00",
          "atisbody":"-  SFO ATIS INFO K 1853Z.\n  RWY 28L.","xmlmessage":"unused"}]
    """.trimIndent()
    private val separate = """
        [{"icaolocation":"KSFO","atistype":"D","atiscode":null,"issuedtimestamp":"bad","atisbody":"DEP"},
         {"icaolocation":"KSFO","atistype":"A","atiscode":"a","atisbody":"19L IN USE"}]
    """.trimIndent()

    private fun load(directory: File = folder.root, force: Boolean = false, download: (File) -> Boolean) =
        DatisRepository.load(directory, "KSFO", force, download)

    @Test fun combinedReportKeepsPublishedLinesAndConvertsOffset() {
        val report = DatisParser.parse("KSFO", combined).single()
        assertEquals(DatisType.Combined, report.type)
        assertEquals("KILO", report.phonetic)
        assertEquals(Instant.parse("2026-12-19T18:53:00Z"), report.issued)
        assertEquals("SFO ATIS INFORMATION KILO 18:53 UTC.\n  RUNWAY 28L.", report.decodedText)
        assertEquals("SFO ATIS INFO K 1853Z.\n  RWY 28L.", report.text)
    }

    @Test fun theBodyUsesTheSameAlphabetAsTheHeaderAndKeepsTheRawBroadcast() {
        for (letter in 'A'..'Z') {
            val raw = "INFO $letter 1853Z.\nBA ADZYS IN EFCT.\nADZ YOU HAVE INFORMATION $letter."
            val report = Datis(DatisType.Combined, letter.toString(), null, raw)
            assertTrue(report.phonetic.isNotBlank())
            assertEquals(
                "INFORMATION ${report.phonetic} 18:53 UTC.\nBRAKING ACTION ADVISORIES IN EFFECT.\n" +
                    "ADVISE YOU HAVE INFORMATION ${report.phonetic}.",
                report.decodedText,
            )
            assertEquals(raw, report.text)
        }
    }

    @Test fun arrivalPrecedesDepartureEvenWithMissingMetadata() {
        val [arrival, departure] = DatisParser.parse("KSFO", separate)
        assertEquals(DatisType.Arrival, arrival.type)
        assertEquals("19L IN USE", arrival.text)
        assertEquals("ALPHA", arrival.phonetic)
        assertNull(arrival.issued)
        assertEquals(DatisType.Departure, departure.type)
        assertEquals("DEP", departure.text)
        assertEquals("", departure.phonetic)
        assertNull(departure.issued)
    }

    @Test fun cacheHonorsFiveMinutesAndManualRefresh() {
        file.writeText(combined)
        val cached = checkNotNull(load { error("Fresh report should be reused") })
        assertEquals(file.lastModified(), cached.fetchedAt)
        assertTrue(file.setLastModified(System.currentTimeMillis() - 5.minutes.inWholeMilliseconds))
        val updated = checkNotNull(load { it.writeText(separate); true })
        assertEquals(2, updated.reports.size)
        val refreshed = checkNotNull(load(force = true) { it.writeText(combined); true })
        assertEquals(cached.reports, refreshed.reports)
    }

    @Test fun privateCacheSupportsRefreshAndOfflineReadsUntilExternalStorageReturns() {
        file.writeText(combined)
        val original = checkNotNull(load { error("Expected external report") })
        val fallback = SystemUtils.cacheDirectory("datis", null) { folder.newFolder("cache") }
        val fresh = checkNotNull(load(fallback, force = true) { it.writeText(separate); true })
        assertEquals(2, fresh.reports.size)
        val offline = load(fallback) { error("Expected private reports") }
        assertEquals(fresh, offline)

        val restored = SystemUtils.cacheDirectory("datis", folder.root) { error("Unexpected fallback") }
        val saved = load(restored) { error("Expected external report") }
        assertEquals(original, saved)
        assertEquals(combined, file.readText())
    }

    @Test fun badRefreshDoesNotReplaceGoodDataOrChangeItsAge() {
        file.writeText(separate)
        val fetched = file.lastModified()
        for (bad in listOf(combined.dropLast(1), combined.replace("KSFO", "KSEA"), "{}", "[null]")) {
            assertNull(load(force = true) { it.writeText(bad); true })
            assertEquals(separate, file.readText())
            assertEquals(fetched, file.lastModified())
        }
        assertNull(load(force = true) { false })
        assertFalse(File(folder.root, "datis_KSFO.json.part").exists())
    }

    @Test fun corruptCacheIsRefetchedAndEmptyResponseClearsEarlierCards() {
        file.writeText("[")
        val loaded = DatisState().completed(load { it.writeText(separate); true })
        assertEquals(2, loaded.feed?.reports?.size)
        val failed = loaded.completed(null)
        assertTrue(failed.failed)
        assertFalse(failed.loading)
        assertSame(loaded.feed, failed.feed)
        val recovered = failed.completed(load(force = true) { it.writeText("[]"); true })
        assertTrue(checkNotNull(recovered.feed).reports.isEmpty())
        assertFalse(recovered.failed)
        assertEquals("[]", file.readText())
    }

    @Test fun unavailableFirstLoadEndsProgressWithoutShowingExpiredReports() {
        file.writeText(combined)
        assertTrue(file.setLastModified(System.currentTimeMillis() - 6.minutes.inWholeMilliseconds))
        val failed = DatisState().completed(load { false })
        assertTrue(failed.failed)
        assertFalse(failed.loading)
        assertNull(failed.feed)
    }

    @Test fun completingARequestPreservesTheCurrentExpansionAndFetchTime() {
        val initial = DatisState()
        assertFalse(initial.expanded)
        assertFalse(initial.loading)
        val loaded = initial.copy(expanded = true, loading = true).completed(load { it.writeText(combined); true })
        assertTrue(loaded.expanded)
        assertFalse(loaded.loading)
        val failed = loaded.copy(loading = true).completed(null)
        assertTrue(failed.expanded)
        assertTrue(failed.failed)
        assertSame(loaded.feed, failed.feed)
        val refreshing = failed.copy(loading = true)
        val result = checkNotNull(load(force = true) { it.writeText(separate); true })
        val closed = refreshing.copy(expanded = false).completed(result)
        assertFalse(closed.expanded)
        assertFalse(closed.failed)
        assertFalse(closed.loading)
        assertSame(result, closed.feed)
    }

    @Test fun reopeningFreshReportsPreservesSavedWarningUntilRetryOrExpiry() {
        val fetched = 1_000_000L
        val saved = DatisState().completed(DatisFeed(emptyList(), fetched)).completed(null)
        val expiry = fetched + 5.minutes.inWholeMilliseconds
        assertTrue(DatisState().needsLoad(force = false, now = fetched))
        assertTrue(saved.failed)
        assertFalse(saved.needsLoad(force = false, now = expiry - 1))
        assertTrue(saved.needsLoad(force = true, now = fetched))
        assertTrue(saved.needsLoad(force = false, now = expiry))
        assertTrue(saved.needsLoad(force = false, now = fetched - 1))
    }
}
