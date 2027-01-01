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

package com.nadmm.airports.wx.chart

import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.gfa.GfaForecast
import com.nadmm.airports.wx.gfa.GfaLayer
import com.nadmm.airports.wx.gfa.GfaRegion
import com.nadmm.airports.wx.icing.IcingAltitude
import com.nadmm.airports.wx.icing.IcingForecast
import com.nadmm.airports.wx.sigmet.SigmetCategory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.time.Duration.Companion.minutes

class WeatherChartRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val request = ChartState<String>(GfaForecast())
    private val file get() = folder.root.resolve(request.chart.fileName)
    private val time = 1_800_000_000_000L
    private val expired = time - 30.minutes.inWholeMilliseconds

    private fun seed(fetched: Long = expired, data: String = "chart 1") {
        file.writeText(data)
        assertTrue(file.setLastModified(fetched))
    }

    private suspend fun load(
        start: ChartState<String> = request, force: Boolean = false,
        onCached: (ChartState<String>) -> Unit = {},
        fetch: suspend (File) -> Boolean,
    ) = WeatherChartRepository.load(
        folder.root, start, force, decode = { it.readText().takeIf { content -> content.startsWith("chart") } },
        now = { time }, onCached = { onCached(it) }, fetch = fetch,
    )

    @Test fun reusesExistingPngAndForcesAnAtomicReplacementOnRefresh() = runBlocking {
        seed(time - 1000)
        val first = load { error("Unexpected download") }
        assertEquals(ChartState(request.chart, "chart 1", time - 1000, ReportStatus.AVAILABLE), first)
        val refreshed = load(first.beginLoad(first.chart), force = true) { temp ->
            temp.writeText("chart 2")
            assertEquals("chart 1", file.readText())
            true
        }
        assertEquals(ChartState(request.chart, "chart 2", time, ReportStatus.AVAILABLE), refreshed)
        assertEquals("chart 2", file.readText())
        assertEquals(time, file.lastModified())
        assertEquals(listOf(file), folder.root.listFiles()?.toList())
    }

    @Test fun onlyARequestWithoutAMatchingImageNeedsAPlaceholder() {
        assertTrue(request.waitingForImage)
        val unavailable = request.copy(status = ReportStatus.OFFLINE)
        assertFalse(unavailable.waitingForImage)
        assertTrue(unavailable.beginLoad(request.chart).waitingForImage)

        val shown = request.copy(image = "chart 1", fetched = expired, status = ReportStatus.AVAILABLE)
        assertFalse(shown.waitingForImage)

        val updating = shown.beginLoad(shown.chart)
        assertFalse(updating.waitingForImage)
        val saved = updating.copy(status = ReportStatus.OFFLINE)
        assertFalse(saved.waitingForImage)
        assertFalse(saved.beginLoad(shown.chart).waitingForImage)

        val changed = updating.beginLoad(GfaForecast(hour = 6))
        assertTrue(changed.loading)
        assertTrue(changed.waitingForImage)
        assertNull(changed.image)
    }

    @Test fun refreshReusesTheDecodedImageUntilAValidReplacementArrives() = runBlocking {
        seed()
        val replacement = Any()
        var decodes = 0
        suspend fun refresh(state: ChartState<Any>, data: String) = WeatherChartRepository.load(
            folder.root, state.beginLoad(state.chart), force = true,
            decode = {
                decodes++
                if (it.readText() == "chart 2") replacement else null
            },
            now = { time },
        ) { temp ->
            temp.writeText(data)
            true
        }

        val shown = ChartState(request.chart, Any(), expired, ReportStatus.AVAILABLE)
        val failed = refresh(shown, "incomplete")
        assertSame(shown.image, failed.image)
        assertEquals(expired, failed.fetched)
        assertEquals(ReportStatus.FAILED, failed.status)
        val updated = refresh(failed, "chart 2")
        assertSame(replacement, updated.image)
        assertEquals(ReportStatus.AVAILABLE, updated.status)
        assertEquals(time, updated.fetched)
        assertEquals(2, decodes)
    }

    @Test fun showsExpiredChartDuringDownloadAndRetainsItOnAnyFailure() = runBlocking {
        seed()
        val failures: List<suspend (File) -> Boolean> = listOf(
            { false }, { throw IOException("offline") }, { true }, { it.writeText("incomplete"); true },
            { throw SSLHandshakeException("Untrusted certificate") },
            { throw SSLPeerUnverifiedException("Hostname mismatch") },
        )
        for (failure in failures) {
            var saved: ChartState<String>? = null
            val result = load(onCached = { saved = it }) {
                assertEquals(request.copy(image = "chart 1", fetched = expired), saved)
                failure(it)
            }
            assertEquals(saved?.copy(status = ReportStatus.FAILED), result)
            assertEquals("chart 1", file.readText())
            assertEquals(expired, file.lastModified())
            assertEquals(listOf(file), folder.root.listFiles()?.toList())
        }
        val unavailable = load { throw NetworkUtils.NoContentException() }
        assertEquals(ReportStatus.UNAVAILABLE, unavailable.status)
        assertEquals("chart 1", unavailable.image)
        val next = load { it.writeText("chart 2"); true }
        assertEquals(ReportStatus.AVAILABLE, next.status)
        assertEquals("chart 2", file.readText())
    }

    @Test fun unreadableFileIsAMissAndOnlyAValidDownloadIsSaved() = runBlocking {
        seed(time, "broken")
        val failed = load { it.writeText("error page"); true }
        assertNull(failed.image)
        assertEquals(ReportStatus.FAILED, failed.status)
        val replacement = load { it.writeText("chart 2"); true }
        assertEquals("chart 2", replacement.image)
        assertEquals("chart 2", file.readText())
    }

    @Test fun differentSelectionsNeverBorrowASavedImage() = runBlocking {
        seed(time)
        val shown = load { error("Unexpected download") }
        for (choice in listOf(
            GfaForecast(hour = 6), GfaForecast(region = GfaRegion.EAST), GfaForecast(layer = GfaLayer.SURFACE),
        )) {
            val offline = load(shown.beginLoad(choice)) { false }
            assertEquals(ChartState<String>(choice, status = ReportStatus.FAILED), offline)
            assertFalse(folder.root.resolve(choice.fileName).exists())
        }
    }

    @Test fun sigmetsReuseTheOldGifAndNeverShowItForAnotherCategory() = runBlocking {
        val all = SigmetCategory.ALL
        val gif = folder.newFile("sigmet_all.gif")
        gif.writeText("chart without polygons")
        assertTrue(gif.setLastModified(expired + 1000))
        val shown = load(ChartState(all)) { error("Unexpected download") }
        assertEquals(ChartState(all, "chart without polygons", expired + 1000, ReportStatus.AVAILABLE), shown)

        val failed = load(shown.beginLoad(all), force = true) { false }
        assertEquals(shown.copy(status = ReportStatus.FAILED), failed)
        for (category in SigmetCategory.entries.drop(1)) {
            val next = failed.beginLoad(category)
            assertEquals(ChartState<String>(category), next)
            assertEquals(next.copy(status = ReportStatus.FAILED), load(next) { false })
        }
        assertEquals(listOf(gif), folder.root.listFiles()?.toList())
    }

    @Test fun icingReusesOnlyTheSelectedPeriodAndAltitudeEvenWhenOffline() = runBlocking {
        val forecast = IcingForecast(6, IcingAltitude.MSL_6000)
        val gif = folder.newFile("F06_fip_060_sev.gif")
        gif.writeText("chart 6h at 6000")
        assertTrue(gif.setLastModified(expired + 1000))
        val shown = load(ChartState(forecast)) { error("Unexpected download") }
        assertEquals(ChartState(forecast, "chart 6h at 6000", expired + 1000, ReportStatus.AVAILABLE), shown)

        val failed = load(shown.beginLoad(forecast), force = true) { false }
        assertEquals(shown.copy(status = ReportStatus.FAILED), failed)
        for (choice in listOf(
            forecast.copy(hour = 0), forecast.copy(hour = 9),
            forecast.copy(altitude = IcingAltitude.MAX), forecast.copy(altitude = IcingAltitude.MSL_9000),
        )) {
            val next = failed.beginLoad(choice)
            assertEquals(ChartState<String>(choice, status = ReportStatus.FAILED), load(next) { false })
        }
        assertEquals(listOf(gif), folder.root.listFiles()?.toList())
        assertEquals(expired + 1000, gif.lastModified())
    }

    @Test fun missingSigmetAndValidChartHaveDistinctStates() = runBlocking {
        val start = ChartState<String>(SigmetCategory.IFR)
        val missing = load(start) { throw NetworkUtils.NoContentException() }
        assertEquals(start.copy(status = ReportStatus.UNAVAILABLE), missing)
        val result = load(start) { it.writeText("chart IFR"); true }
        assertEquals(start.copy(image = "chart IFR", fetched = time, status = ReportStatus.AVAILABLE), result)
        assertEquals("chart IFR", folder.root.resolve("sigmet_if.gif").readText())
    }

    @Test fun newerInMemoryChartSurvivesAStorageFailure() = runBlocking {
        seed()
        val latest = request.copy(image = "chart 2", fetched = time)
        val retained = load(latest, force = true) { throw IOException("offline") }
        assertEquals(latest.copy(status = ReportStatus.FAILED), retained)
    }

    @Test fun cancelledDownloadCannotOverwriteANewerRequestForTheSameChart() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val late = launch {
            load {
                started.complete(Unit)
                // Simulate a blocking request that finishes after the user has switched away and back.
                withContext(NonCancellable) { finish.await() }
                it.writeText("chart 1")
                true
            }
            error("A cancelled download reached the UI")
        }
        started.await()
        late.cancel()
        val fresh = load { it.writeText("chart 2"); true }
        finish.complete(Unit)
        late.join()
        assertTrue(late.isCancelled)
        assertEquals("chart 2", fresh.image)
        assertEquals("chart 2", file.readText())
        assertEquals(listOf(file), folder.root.listFiles()?.toList())
    }
}
