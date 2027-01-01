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

package com.nadmm.airports.wx.taf

import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.utils.readJsonOrNull
import com.nadmm.airports.wx.utils.writeJson
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TafRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private val hour = 3_600_000L
    private val now = 1_798_000_000_000L
    private val file get() = File(folder.root, "taf_KAAA.json")

    private fun forecast(
        id: String = "KAAA", raw: String = "TAF KAAA", issue: Long = now - hour,
        fetch: Long = now, end: Long = now + 7 * hour,
    ) = Taf(
        isValid = true, stationId = id, rawText = raw, issueTime = issue, fetchTime = fetch,
        validTimeFrom = now - hour, validTimeTo = end,
        forecasts = arrayListOf(Forecast(timeFrom = now - hour, timeTo = end, visibilitySM = 6.1f,
            skyConditions = arrayListOf(SkyCondition.of("SKC")))),
    )

    @Test fun cacheIsReusedForThirtyMinutesAndAForceRefreshReplacesItOnlyAfterSuccess() = runBlocking {
        var downloads = 0
        suspend fun load(at: Long, force: Boolean = false) =
            TafRepository.load(folder.root, "KAAA", force, now = at) {
                downloads++
                forecast(fetch = at)
            }
        assertEquals(ReportStatus.AVAILABLE, load(now).status)
        assertEquals(now, load(now + TafRepository.maxAge - 1).taf?.fetchTime)
        assertEquals(1, downloads)
        assertEquals(now + TafRepository.maxAge, load(now + TafRepository.maxAge).taf?.fetchTime)
        assertEquals(2, downloads)
        val refreshed = now + TafRepository.maxAge + 10
        load(refreshed, force = true)
        assertEquals(3, downloads)
        assertEquals(refreshed, readJsonOrNull<Taf>(file)?.fetchTime)
    }

    @Test fun failureAndInvalidOrOlderReportsPreserveTheSavedForecastAndFileAge() = runBlocking {
        val original = forecast(fetch = now - hour)
        writeJson(file, original)
        val modified = file.lastModified()
        val content = file.readText()
        val failed = TafRepository.load(folder.root, "KAAA", true, now = now, onCached = {
            assertEquals(original.fetchTime, it.fetchTime)
        }) { throw IOException("offline") }
        assertEquals(ReportStatus.FAILED, failed.status)
        assertTrue(failed.saved)
        assertEquals(original.rawText, failed.taf?.rawText)
        for (next in listOf(null, Taf(), forecast("KBBB"), forecast(raw = ""), forecast(issue = now - 2 * hour),
            forecast().apply { forecasts.clear() }, forecast().apply { forecasts[0].timeFrom = 0 },
            forecast().apply { forecasts[0].timeFrom = validTimeTo; forecasts[0].timeTo = validTimeTo + hour })) {
            val missing = TafRepository.load(folder.root, "KAAA", true, now = now) { next }
            assertEquals(ReportStatus.UNAVAILABLE, missing.status)
            assertEquals(original.fetchTime, missing.taf?.fetchTime)
            assertEquals(content, file.readText())
            assertEquals(modified, file.lastModified())
        }
    }

    @Test fun newestInMemoryForecastSurvivesLateCacheReadsAndAcceptsACorrection() = runBlocking {
        writeJson(file, forecast(issue = now - 2 * hour))
        val previous = forecast(raw = "TAF AMD KAAA", fetch = now - 1)
        val result = TafRepository.load(folder.root, "KAAA", true, previous, now) { throw IOException() }
        assertEquals(previous, result.taf)
        val correction = forecast(raw = "TAF COR KAAA")
        val update = TafRepository.load(folder.root, "KAAA", true, previous, now) { correction }
        assertEquals(correction, update.taf)
        assertFalse(update.saved)
        assertEquals(correction.rawText, readJsonOrNull<Taf>(file)?.rawText)
    }

    @Test fun expiredForecastIsRefetchedAndACancellationSupersedesIt() = runBlocking {
        writeJson(file, forecast(end = now))
        val expired = TafRepository.load(folder.root, "KAAA", false, now = now) { null }
        assertTrue(expired.saved)
        assertFalse(expired.taf!!.isFresh(now))
        val cancelled = forecast(raw = "TAF AMD KAAA 222200Z 2222/2322 CNL").apply { forecasts.clear() }
        val result = TafRepository.load(folder.root, "KAAA", false, now = now) { cancelled }
        assertTrue(result.taf!!.cancelled)
        assertTrue(result.taf.periods().isEmpty())
        assertTrue(readJsonOrNull<Taf>(file)!!.cancelled)
    }

    @Test fun earlierCacheUsesTheRawStationOnlyForOfflineFallback() = runBlocking {
        val legacy = forecast(raw = "TAF AMD KAAA 221900Z 2220/2308 VRB04KT P6SM SKC").apply { stationId = null }
        writeJson(file, legacy)
        val result = TafRepository.load(folder.root, "KAAA", false, now = now) { throw IOException() }
        assertTrue(result.saved)
        assertEquals(legacy.rawText, result.taf?.rawText)
        legacy.rawText = "TAF KBBB 221900Z 2220/2308 VRB04KT P6SM SKC"
        writeJson(file, legacy)
        assertNull(TafRepository.load(folder.root, "KAAA", false, now = now) { null }.taf)
    }

    @Test fun corruptOrMissingCacheWithNoReportDoesNotInventAForecast() = runBlocking {
        file.writeText("partial")
        val failed = TafRepository.load(folder.root, "KAAA", false, now = now) { throw IOException() }
        assertNull(failed.taf)
        assertFalse(failed.saved)
        assertEquals(ReportStatus.FAILED, failed.status)
        val empty = TafRepository.load(folder.root, "KAAA", false, now = now) { null }
        assertNull(empty.taf)
        assertEquals(ReportStatus.UNAVAILABLE, empty.status)
    }
}
