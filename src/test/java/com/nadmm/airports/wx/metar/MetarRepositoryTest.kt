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

package com.nadmm.airports.wx.metar

import com.nadmm.airports.utils.SystemUtils
import com.nadmm.airports.wx.FlightCategory
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.utils.conditionSummary
import com.nadmm.airports.wx.utils.measurementsSummary
import com.nadmm.airports.wx.utils.windSummary
import com.nadmm.airports.wx.withReports
import java.io.File
import java.io.IOException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MetarRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val clock = 1_780_000_000_000L
    private val old = Metar(stationId = "KAAA", observationTime = clock - 900_000L, fetchTime = clock,
        rawText = "METAR KAAA", isValid = true, flightCategory = "VFR")
    private val newer = old.copy(observationTime = clock + 3_600_000, rawText = "METAR KAAA NEW")
    private val ids = listOf("KAAA")

    private fun writeSaved(report: Metar = old, age: Long = 0L): File {
        return folder.root.resolve("metar_${report.stationId}.json").apply {
            writeText(Json.encodeToString(report))
            assertTrue(setLastModified(clock - age))
        }
    }

    @Test fun refreshUsesPrivateCacheDuringStorageOutageAndLeavesExternalReportsIntact() = runBlocking {
        val original = writeSaved()
        val cache = folder.newFolder("cache")
        val fallback = SystemUtils.cacheDirectory("wx/metar", null) { cache }
        assertEquals(cache.resolve("wx/metar"), fallback)
        val fresh = MetarRepository.load(fallback, ids, true, false) { listOf(newer) }
        assertEquals(StationReport(newer, ReportStatus.AVAILABLE), fresh.getValue("KAAA"))
        val offline = MetarRepository.load(fallback, ids, false, true) { error("unexpected request") }
        assertEquals(newer, offline.getValue("KAAA").metar)

        val restored = SystemUtils.cacheDirectory("wx/metar", folder.root) { error("unexpected fallback") }
        val saved = MetarRepository.load(restored, ids, false, true, clock) { error("unexpected request") }
        assertEquals(StationReport(old, ReportStatus.AVAILABLE), saved.getValue("KAAA"))
        assertEquals(clock, original.lastModified())
    }

    @Test fun freshCacheSurvivesAndStaleCacheIsReadBeforeDownload() = runBlocking {
        val file = writeSaved(age = MetarRepository.maxAge - 1)
        val cached = MetarRepository.load(folder.root, ids, false, false, clock) { error("unexpected request") }
        assertEquals(old, cached.getValue("KAAA").metar)
        assertFalse(cached.getValue("KAAA").saved)
        assertTrue(file.setLastModified(clock - MetarRepository.maxAge))
        var saved: Map<String, StationReport>? = null
        val fresh = MetarRepository.load(folder.root, ids, false, false, clock, { saved = it }) { missing ->
            assertEquals(ids, missing)
            assertEquals(old, saved?.get("KAAA")?.metar)
            listOf(newer)
        }
        assertEquals(newer, fresh.getValue("KAAA").metar)
        assertEquals(newer, Json.decodeFromString<Metar>(file.readText()))
    }

    @Test fun offlineRefreshKeepsLastGoodReportAndOriginalCacheAge() = runBlocking {
        val file = writeSaved(age = MetarRepository.maxAge + 1)
        val time = file.lastModified()
        val text = file.readText()
        val result = MetarRepository.load(folder.root, ids, true, false, clock) { throw IOException("offline") }
        assertEquals(StationReport(old, ReportStatus.FAILED), result.getValue("KAAA"))
        assertTrue(result.getValue("KAAA").saved)
        assertEquals(text, file.readText())
        assertEquals(time, file.lastModified())
        val retry = MetarRepository.load(folder.root, ids, false, false, clock) { listOf(newer) }
        assertEquals(newer, retry.getValue("KAAA").metar)
    }

    @Test fun offlineAndTimeoutRetainTheOriginalAgeAndAllowANewRequest() = runBlocking {
        val file = writeSaved()
        val time = file.lastModified()
        for ([failure, expected] in listOf(
            NoRouteToHostException() to ReportStatus.OFFLINE, SocketTimeoutException() to ReportStatus.TIMEOUT,
        )) {
            val reports = MetarRepository.load(folder.root, ids, true, false, clock) { throw failure }
            val saved = reports.getValue("KAAA")
            assertEquals(StationReport(old, expected), saved)
            assertTrue(saved.saved)
            assertEquals(time, file.lastModified())
        }
        val result = MetarRepository.load(folder.root, ids, true, false, clock) { listOf(newer) }
        assertEquals(StationReport(newer, ReportStatus.AVAILABLE), result.getValue("KAAA"))
    }

    @Test fun cacheOnlyNeverDownloadsOrClearsOldReportsEvenWhenForced() = runBlocking {
        val file = writeSaved(age = MetarRepository.maxAge + 1)
        val result = MetarRepository.load(folder.root, ids + "KBBB", true, true, clock) { error("unexpected request") }
        assertTrue(file.exists())
        assertEquals(StationReport(old, ReportStatus.NOT_FETCHED), result.getValue("KAAA"))
        assertEquals(StationReport(null, ReportStatus.NOT_FETCHED), result.getValue("KBBB"))
    }

    @Test fun partialRefreshIncludesEveryRequestedStationOnce() = runBlocking {
        writeSaved()
        val ids = listOf("KAAA", "KBBB", "KCCC")
        val report = newer.copy(stationId = "KBBB")
        val result = MetarRepository.load(folder.root, ids + "KAAA", true, false, clock) { missing ->
            assertEquals(ids, missing)
            listOf(Metar(stationId = "KAAA"), report, newer.copy(stationId = "KDDD"))
        }
        assertEquals(ids.toSet(), result.keys)
        assertEquals(StationReport(old, ReportStatus.UNAVAILABLE), result.getValue("KAAA"))
        assertEquals(StationReport(report, ReportStatus.AVAILABLE), result.getValue("KBBB"))
        assertEquals(StationReport(null, ReportStatus.UNAVAILABLE), result.getValue("KCCC"))
        assertFalse(folder.root.resolve("metar_KDDD.json").exists())
    }

    @Test fun anOlderInvalidOrUndatedResponseCannotReplaceANewerObservation() = runBlocking {
        val file = writeSaved(newer)
        for (report in listOf(old, newer.copy(isValid = false), newer.copy(observationTime = 0),
            newer.copy(rawText = " "))) {
            val result = MetarRepository.load(folder.root, ids, true, false, clock) { listOf(report) }
            assertEquals(newer, result.getValue("KAAA").metar)
            assertEquals(newer, Json.decodeFromString<Metar>(file.readText()))
        }
        val corrected = newer.copy(rawText = "COR KAAA")
        MetarRepository.load(folder.root, ids, true, false, clock) { listOf(corrected) }
        assertEquals(corrected, Json.decodeFromString<Metar>(file.readText()))
    }

    @Test fun unreadableOrMismatchedCacheDoesNotLeakAnotherStationsWeather() = runBlocking {
        val file = writeSaved()
        for (text in listOf("{", Json.encodeToString(old.copy(stationId = "KBBB")))) {
            file.writeText(text)
            val result = MetarRepository.load(folder.root, ids, false, true, clock) { error("unexpected request") }
            assertNull(result.getValue("KAAA").metar)
        }
        val result = MetarRepository.load(folder.root, ids, false, false, clock) { listOf(newer) }
        assertEquals(newer, result.getValue("KAAA").metar)
    }

    @Test fun failedBatchDoesNotDiscardOtherBatches() = runBlocking {
        val ids = List(122) { "K" + it.toString().padStart(3, '0') }
        var count = 0
        val result = MetarRepository.load(folder.root, ids, false, false, clock) { batch ->
            count++
            if (count == 1) throw IOException("failed")
            batch.map { old.copy(stationId = it) }
        }
        assertEquals(2, count)
        assertEquals(122, result.size)
        assertEquals(100, result.values.count { it.status == ReportStatus.FAILED })
        assertEquals(22, result.values.count { it.status == ReportStatus.AVAILABLE })
    }

    @Test fun reReadingAYoungCacheFileAfterAFailedPullKeepsTheReportSaved() {
        val saved = StationReport(old, ReportStatus.FAILED)
        val cached = StationReport(old, ReportStatus.AVAILABLE)
        val first = mapOf("KAAA" to saved)
        val reopened = first.withReports(mapOf("KAAA" to cached))
        assertEquals(first, reopened)
        val fresh = cached.copy(metar = old.copy(fetchTime = clock + 120_000))
        assertEquals(fresh, reopened.withReports(mapOf("KAAA" to fresh))["KAAA"])
    }

    @Test fun cachedReportsStayWithTheirStationAfterOutOfOrderResults() {
        val latest = StationReport(newer, ReportStatus.AVAILABLE)
        val first = mapOf("KAAA" to latest)
        val late = first.withReports(mapOf("KAAA" to StationReport(old, ReportStatus.AVAILABLE)))
        assertEquals(newer, late.getValue("KAAA").metar)
        val failed = first.withReports(mapOf("KAAA" to StationReport(null, ReportStatus.FAILED)))
        assertEquals(StationReport(newer, ReportStatus.FAILED), failed.getValue("KAAA"))
        assertEquals(latest, first.withReports(mapOf("KBBB" to StationReport(null, ReportStatus.UNAVAILABLE)))["KAAA"])
        val corrected = newer.copy(rawText = "COR KAAA", fetchTime = clock + 30_000)
        val correction = mapOf("KAAA" to StationReport(corrected, ReportStatus.AVAILABLE))
        assertEquals(correction, first.withReports(correction))
        assertEquals(correction, correction.withReports(first))
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotAWeatherFailure() {
        runBlocking {
            MetarRepository.load(folder.root, ids, false, false, clock) { throw CancellationException() }
        }
    }

    @Test fun xmlKeepsTheLatestObservationEvenWhenAnOlderReportAppearsLast() = runBlocking {
        val file = folder.newFile("observations.xml")
        fun report(time: String) = """
            <METAR><station_id>KAAA</station_id><observation_time>$time</observation_time>
            <raw_text>METAR KAAA</raw_text><flight_category>VFR</flight_category></METAR>
        """.trimIndent()
        val recent = "2026-07-03T16:00:00Z"
        file.writeText("<data>" + report(recent) + report("2026-07-03T15:00:00Z") + "</data>")
        val parsed = MetarParser().parse(file, ids)
        assertEquals(Instant.parse(recent).toEpochMilli(), parsed.single().observationTime)
    }

    @Test fun incompleteXmlDoesNotInventGoodVisibilityCalmWindOrFreezingTemperatures() = runBlocking {
        val file = folder.newFile("incomplete.xml")
        file.writeText("""
            <data>
              <METAR><station_id>KAAA</station_id><raw_text>KAAA RMK</raw_text>
                <observation_time>2026-07-03T16:00:00Z</observation_time>
                <visibility_statute_mi/><temp_c/><dewpoint_c/><wind_speed_kt/><altim_in_hg/>
              </METAR>
              <METAR><station_id>KAAA</station_id><raw_text> </raw_text>
                <observation_time>2026-07-03T17:00:00Z</observation_time>
              </METAR>
            </data>
        """.trimIndent())
        val metar = MetarParser().parse(file, ids).single()
        assertEquals("KAAA RMK", metar.rawText)
        assertEquals(FlightCategory.UNKNOWN, FlightCategory.of(metar.flightCategory))
        assertEquals("", metar.measurementsSummary())
        assertEquals("", metar.conditionSummary())
    }

    @Test fun reportedCategoriesAndVariableWindReachTheCards() = runBlocking {
        val file = folder.newFile("categories.xml")
        val stations = mapOf("KAAA" to "IFR", "KBBB" to "LIFR")
        file.writeText(stations.entries.joinToString("", "<data>", "</data>") { [id, category] ->
            """
                <METAR><station_id>$id</station_id><raw_text>$id VRB05KT</raw_text>
                    <observation_time>2026-07-03T16:00:00Z</observation_time>
                    <wind_dir_degrees>VRB</wind_dir_degrees><wind_speed_kt>5</wind_speed_kt>
                    <visibility_statute_mi>10+</visibility_statute_mi>
                    <sky_condition sky_cover="OVC" cloud_base_ft_agl="${if (category == "IFR") 800 else 400}"/>
                    <flight_category>$category</flight_category>
                </METAR>
            """.trimIndent()
        })
        val reports = MetarParser().parse(file, stations.keys.toList())
        assertEquals(stations, reports.associate { it.stationId to FlightCategory.of(it.flightCategory).label })
        for (report in reports) {
            assertEquals("VRB 5 kt", report.windSummary()?.replace('\u00a0', ' '))
            val ceiling = if (report.stationId == "KAAA") 800 else 400
            assertEquals("10+ SM · Ceiling $ceiling ft", report.conditionSummary().replace('\u00a0', ' '))
        }
    }
}
