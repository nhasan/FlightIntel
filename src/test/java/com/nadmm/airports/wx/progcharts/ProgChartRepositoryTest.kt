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

package com.nadmm.airports.wx.progcharts

import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.chart.ChartState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes

class ProgChartRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val old = """{"prog":[
        {"fore":0,"vsecs":1797962400},{"fore":6,"vsecs":1797984000},{"fore":12,"vsecs":1798005600}
    ]}"""
    private val updated = """{"prog":[
        {"fore":0,"vsecs":1797984000},{"fore":6,"vsecs":1798005600},{"fore":12,"vsecs":1798027200}
    ]}"""
    private var clock = 1797972840000L
    private val schedule get() = folder.root.resolve("schedule.json")
    private val downloads = mutableListOf<String>()

    private suspend fun load(
        forecast: Long? = null, force: Boolean = false, previous: ChartState<String>? = null,
        times: suspend () -> String = { old }, image: String = "chart",
        loading: (ChartState<String>) -> Unit = {},
    ) = ProgChartRepository.load(
        folder.root, previous, forecast, force,
        decode = { it.readText().takeIf { value -> value.startsWith("chart") } },
        fetchSchedule = {
            downloads.add(it)
            times()
        },
        now = { clock },
        onLoading = { loading(it) },
    ) { path, file ->
        downloads.add(path)
        file.writeText(image)
        true
    }

    @Test fun loadsOnlyTheSelectedGifAndReusesItAcrossVisitsForThirtyMinutes() = runBlocking {
        val analysis = requireNotNull(load())
        assertEquals(listOf("date=202612222054", "/data/products/progs/F000_wpc_sfc.gif"), downloads)
        assertEquals(ReportStatus.AVAILABLE, analysis.status)
        assertEquals("analysis_1797962400.gif", analysis.chart.cacheName)
        assertTrue(schedule.isFile)
        downloads.clear()
        val forecast = requireNotNull(load(1797984000))
        assertEquals(listOf("/data/products/progs/F006_wpc_prog.gif"), downloads)
        assertEquals("forecast_1797984000.gif", forecast.chart.cacheName)
        downloads.clear()
        clock += 30.minutes.inWholeMilliseconds - 1
        assertEquals(analysis, load())
        assertEquals(forecast, load(1797984000))
        assertTrue(downloads.isEmpty())
        clock++
        assertEquals(clock, load()?.fetched)
        assertEquals(listOf("date=202612222124", "/data/products/progs/F000_wpc_sfc.gif"), downloads)
        downloads.clear()
        assertEquals(clock, load(1797984000)?.fetched)
        assertEquals(listOf("/data/products/progs/F006_wpc_prog.gif"), downloads)
    }

    @Test fun refreshKeepsTheValidTimeWhenTheLeadHourChanges() = runBlocking {
        val visible = requireNotNull(load(1798005600))
        assertEquals("F012_wpc_prog.gif", visible.chart.fileName)
        downloads.clear()
        clock += 10_000
        val latest = requireNotNull(load(1798005600, true, visible, { updated }, "chart 2"))
        assertEquals(visible.chart.cacheName, latest.chart.cacheName)
        assertEquals("F006_wpc_prog.gif", latest.chart.fileName)
        assertEquals("chart 2", latest.image)
        assertEquals(2, downloads.size)
        assertEquals(latest, load(1798005600))
    }

    @Test fun expiredForecastFallsBackToAnalysisWithoutRelabelingItsImage() = runBlocking {
        val selected = requireNotNull(load(1797984000, image = "chart forecast"))
        clock += 1.minutes.inWholeMilliseconds
        downloads.clear()
        val visible = mutableListOf<ChartState<String>>()
        val current = requireNotNull(load(
            1797984000, force = true, previous = selected, times = { updated },
            image = "chart analysis", loading = { visible.add(it) },
        ))
        assertEquals("chart forecast", visible.first().image)
        assertNull(visible.last().image)
        assertEquals(current.chart, visible.last().chart)
        assertNull((current.chart as ProgChart).forecast)
        assertEquals("chart analysis", current.image)
        assertEquals(listOf("/data/products/progs/F000_wpc_sfc.gif"), downloads.filter { it.endsWith(".gif") })
        assertEquals(current, load())
    }

    @Test fun missingChartRechecksTheScheduleBeforeUsingAReassignedFilename() = runBlocking {
        load()
        clock += 1.minutes.inWholeMilliseconds
        downloads.clear()
        val forecast = requireNotNull(load(1798005600, times = { updated }))
        assertEquals(listOf("date=202612222055", "/data/products/progs/F006_wpc_prog.gif"), downloads)
        assertEquals(1798005600L, (forecast.chart as ProgChart).forecast)
    }

    @Test fun aReusedFilenameOrForecastValidAtAnalysisTimeCannotSupplyTheWrongImage() = runBlocking {
        val early = requireNotNull(load(1797984000))
        val legacy = folder.newFile("F000_wpc_sfc.gif")
        legacy.writeText("chart legacy")
        clock += 2.minutes.inWholeMilliseconds
        val analysis = requireNotNull(load(previous = early, times = { updated }, image = "chart new analysis"))
        assertEquals("chart new analysis", analysis.image)
        assertEquals("analysis_1797984000.gif", analysis.chart.cacheName)
        val next = requireNotNull(load(1798005600, previous = early, image = "broken"))
        assertEquals(early.chart.fileName, next.chart.fileName)
        assertEquals(ReportStatus.FAILED, next.status)
        assertNull(next.image)
        assertEquals(0L, next.fetched)
        assertFalse(File(folder.root, early.chart.cacheName).exists())
        assertEquals("chart legacy", legacy.readText())
    }

    @Test fun failedScheduleRefreshKeepsTheSavedImageAndNeverUsesAnUnverifiedLeadHour() = runBlocking {
        val original = requireNotNull(load())
        val bytes = schedule.readText()
        clock += 30.minutes.inWholeMilliseconds
        downloads.clear()
        val states = mutableListOf<ChartState<String>>()
        val saved = load(times = { throw IOException("offline") }, loading = { states.add(it) })
        assertEquals(original.copy(status = ReportStatus.FAILED), saved)
        assertEquals(original.copy(status = ReportStatus.NOT_FETCHED), states.first())
        assertNull(load(1798005600, times = { "bad schedule" })?.image)
        assertTrue(downloads.none { it.endsWith(".gif") })
        assertEquals(bytes, schedule.readText())
    }

    @Test fun failedImageDuringRolloverRetainsThePriorAnalysisWithItsOriginalTimes() = runBlocking {
        val original = requireNotNull(load())
        val image = folder.root.resolve(original.chart.cacheName)
        clock += 30.minutes.inWholeMilliseconds
        val saved = load(force = true, times = { updated }, image = "incomplete")
        assertEquals(original.copy(status = ReportStatus.FAILED), saved)
        assertEquals(original.fetched, image.lastModified())
        assertEquals(original.image, image.readText())
        assertEquals(original.chart, load(times = { "offline" })?.chart)
        val retried = requireNotNull(load(force = true, times = { updated }, image = "chart 2"))
        assertEquals("chart 2", retried.image)
        assertEquals("analysis_1797984000.gif", retried.chart.cacheName)
        assertFalse(image.exists())
    }

    @Test fun corruptOrRegressingSchedulesCannotReplaceANewerCycle() = runBlocking {
        schedule.writeText("{")
        assertNull(load(times = { """{"prog":[]}""" }))
        val first = requireNotNull(load(times = { updated }))
        clock += 1000
        val regressed = load(force = true, times = { old })
        assertEquals(first.copy(status = ReportStatus.FAILED), regressed)
        assertEquals(first, load())
    }

    @Test fun cancelledScheduleLookupCannotStartALateDownload() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val late = launch {
            load(times = {
                started.complete(Unit)
                withContext(NonCancellable) { finish.await() }
                old
            })
            error("A cancelled chart reached the screen")
        }
        started.await()
        late.cancel()
        val latest = load(1798027200, times = { updated })
        finish.complete(Unit)
        late.join()
        assertTrue(late.isCancelled)
        assertEquals(1, downloads.count { it.endsWith(".gif") })
        assertEquals(latest, load(1798027200))
    }
}
