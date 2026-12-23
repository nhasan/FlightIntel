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

package com.nadmm.airports.wx.windsaloft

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
import java.time.Instant
import kotlin.time.Duration.Companion.minutes

class WindsAloftRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val file get() = File(folder.root, "windsaloft_KSJC.json")
    private val hour = Instant.parse("2026-12-22T15:00:00Z").toEpochMilli()
    private val rows = WindsAloftBuilder.ALTITUDES_FT.map { altitude ->
        WindsAloftRow(altitude, 340, 23, if (altitude == 3000) null else -5)
    }

    private fun report(time: Long) = WindsAloft("KSJC", time, WindsAloftBuilder.HOURS_AHEAD.map {
        WindsAloftForecast(forecastHour(time) + it * forecastHourMillis, it, rows)
    })

    @Test fun reusesTheExistingStationFileUntilThirtyMinutesOrTheNextModelHour() = runBlocking {
        val first = report(hour)
        writeJson(file, first)
        val expiry = hour + 30.minutes.inWholeMilliseconds
        val fresh = WindsAloftRepository.load(folder.root, "KSJC", false, now = expiry - 1) { error("Fresh") }
        assertEquals(WindsAloftReport(first, ReportStatus.AVAILABLE), fresh)
        val later = report(hour + 57.minutes.inWholeMilliseconds)
        val refreshed = WindsAloftRepository.load(folder.root, "KSJC", false, now = expiry) { later }
        assertEquals(later, refreshed.winds)
        assertTrue(later.isFresh(hour + forecastHourMillis - 1))
        val nextHour = hour + forecastHourMillis
        val next = WindsAloftRepository.load(folder.root, "KSJC", false, now = nextHour) { report(nextHour) }
        assertEquals(nextHour, next.winds?.fetchTime)
        assertEquals(next.winds, readJsonOrNull<WindsAloft>(file))
    }

    @Test fun failedRefreshKeepsTheOriginalStationForecastAndFetchTime() = runBlocking {
        val first = report(hour)
        writeJson(file, first)
        val contents = file.readText()
        val modified = file.lastModified()
        var shown: WindsAloft? = null
        val failed = WindsAloftRepository.load(
            folder.root, "KSJC", true, now = hour, onCached = { shown = it },
        ) {
            assertEquals(first, shown)
            assertEquals(contents, file.readText())
            throw IOException("offline")
        }
        assertEquals(WindsAloftReport(first, ReportStatus.FAILED), failed)
        val invalid = first.forecasts.first()
        for (replacement in listOf(
            null, report(hour - 1), first.copy(stationId = "KDEN"), first.copy(forecasts = emptyList()),
            first.copy(forecasts = listOf(invalid, invalid)),
            first.copy(forecasts = listOf(invalid.copy(timeMillis = hour + forecastHourMillis))),
            first.copy(forecasts = listOf(invalid.copy(rows = rows.dropLast(1)))),
            first.copy(forecasts = listOf(invalid.copy(rows = rows.map { it.copy(hasWind = false) }))),
        )) {
            val result = WindsAloftRepository.load(folder.root, "KSJC", true, now = hour) { replacement }
            assertEquals(WindsAloftReport(first, ReportStatus.UNAVAILABLE), result)
            assertEquals(contents, file.readText())
            assertEquals(modified, file.lastModified())
        }
        val newer = report(hour + 1)
        val retry = WindsAloftRepository.load(folder.root, "KSJC", true, first, hour + 1) { newer }
        assertEquals(WindsAloftReport(newer, ReportStatus.AVAILABLE), retry)
        assertEquals(newer, readJsonOrNull<WindsAloft>(file))
    }

    @Test fun corruptOrWrongStationFilesNeverAppearAsTheSelectedStation() = runBlocking {
        file.writeText("{")
        val empty = WindsAloftRepository.load(folder.root, "KSJC", false, now = hour) { throw IOException() }
        assertEquals(ReportStatus.FAILED, empty.status)
        assertNull(empty.winds)
        assertFalse(file.exists())
        writeJson(file, report(hour).copy(stationId = "KORD"))
        val unavailable = WindsAloftRepository.load(folder.root, "KSJC", false, now = hour) { null }
        assertEquals(WindsAloftReport(null, ReportStatus.UNAVAILABLE), unavailable)
        val saved = report(hour - forecastHourMillis)
        val offline = WindsAloftRepository.load(folder.root, "KSJC", false, saved, hour) { throw IOException() }
        assertEquals(saved, offline.winds)
    }

    @Test fun keepsNewerInMemoryForecastWhenStorageIsUnavailable() = runBlocking {
        val readOnly = folder.newFile("blocked")
        val latest = report(hour)
        val received = WindsAloftRepository.load(readOnly, "KSJC", false, now = hour) { latest }
        assertEquals(WindsAloftReport(latest, ReportStatus.AVAILABLE), received)
        writeJson(file, report(hour - forecastHourMillis))
        val again = WindsAloftRepository.load(folder.root, "KSJC", false, latest, hour) { error("Newer in memory") }
        assertEquals(received, again)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotARefreshFailure() {
        runBlocking {
            WindsAloftRepository.load(folder.root, "KSJC", force = true) { throw CancellationException() }
        }
    }
}
