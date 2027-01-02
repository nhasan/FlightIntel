/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.wx.FlightCategory
import com.nadmm.airports.wx.utils.reported
import java.io.IOException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MetarHistoryRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val repository = MetarHistoryRepository
    private val fetched = Instant.parse("2027-01-02T06:00:00Z").toEpochMilli()
    private val id = "KMCE"
    private val saved get() = folder.root.resolve("history_$id.json")

    private fun row(
        time: String = "2027-01-02T05:53:00Z", raw: String = "METAR KMCE 020553Z", station: String = id,
        fields: String = "",
    ) = """
        <METAR><station_id>$station</station_id><raw_text>$raw</raw_text>
        <observation_time>$time</observation_time>$fields</METAR>
    """.trimIndent()

    private fun response(vararg rows: String) = """
        <response><data_source name="metar"/><errors/><data num_results="${rows.size}">
        ${rows.joinToString("")}</data></response>
    """.trimIndent()

    private suspend fun refresh(body: String, now: Long = fetched) =
        repository.refresh(folder.root, id, { now }) { query, xml ->
            assertEquals("ids=KMCE&hours=24&format=xml", query)
            xml.writeText(body)
            true
        }

    @Test fun historyKeepsRoutineAndSpecialReportsAtOneInstantAndCorrectionsInEitherOrder() = runBlocking {
        val original = row()
        val corrected = row(raw = "METAR KMCE 020553Z COR 32003KT")
        val special = row(raw = "SPECI KMCE 020553Z")
        val correctedSpecial = row(raw = "KMCE 020553Z VRB05KT", fields = """
            <metar_type>SPECI</metar_type><quality_control_flags><corrected>TRUE</corrected></quality_control_flags>
        """)
        val earlier = row("2027-01-02T00:31:00Z", "SPECI KMCE 020031Z AUTO 31007KT RMK COR")
        val rows = listOf(corrected, original, original, special, correctedSpecial, earlier)
        for (order in listOf(rows, rows.reversed())) {
            val history = refresh(response(*order.toTypedArray()))
            assertEquals(fetched, history.fetched)
            val reports = history.observations
            assertEquals(listOf("SPECI", "METAR", "SPECI"), reports.map { it.metarType })
            assertEquals(listOf(false, true, true), reports.map { MetarFlag.CORRECTED in it.flags })
            assertEquals("METAR KMCE 020553Z COR 32003KT", reports[1].rawText)
            assertTrue(reports.all { it.fetchTime == fetched && it.isValid })
            assertEquals(reports.map { it.rawText }, repository.cached(folder.root, id)?.observations?.map { it.rawText })
        }
    }

    @Test fun onlyRequestedDatedRowsInTheLastDaySurviveAndLatestParserStillReturnsOnePerStation() = runBlocking {
        val start = row("2027-01-01T06:00:00Z", "METAR KMCE 010600Z")
        val end = row("2027-01-02T06:00:00Z", "METAR KMCE 020600Z")
        val other = row(station = "KDEN", raw = "METAR KDEN 020553Z")
        val history = refresh(response(
            end, row(raw = " "), row(time = "bad"), other, row("2027-01-02T06:00:01Z"),
            row("2027-01-01T05:59:59Z"), start,
        ))
        assertEquals(listOf("METAR KMCE 010600Z", "METAR KMCE 020600Z"), history.observations.map { it.rawText })
        val xml = folder.newFile("latest.xml").apply { writeText(response(end, other, start)) }
        val current = MetarParser().parse(xml, listOf(id, "KDEN", "KSFO"))
        assertEquals(listOf("METAR KMCE 020600Z", "METAR KDEN 020553Z", null), current.map { it.rawText })
        assertFalse(current.last().isValid)
    }

    @Test fun historyUsesTheSharedDecoderAndCachesMissingMeasurementsWithoutInventingACategory() = runBlocking {
        refresh(response(
            row(fields = """
                <visibility_statute_mi>10+</visibility_statute_mi>
                <wind_dir_degrees>VRB</wind_dir_degrees><wind_speed_kt>5</wind_speed_kt>
                <sky_condition sky_cover="OVC" cloud_base_ft_agl="800"/>
            """),
            row("2027-01-02T03:53:00Z", fields = "<temp_c>NaN</temp_c><altim_in_hg>Infinity</altim_in_hg>"),
            row("2027-01-02T04:53:00Z", fields = "<flight_category>MVFR</flight_category>"),
        ))
        val reports = checkNotNull(repository.cached(folder.root, id)).observations
        assertEquals(listOf("Unknown", "MVFR", "IFR"), reports.map { FlightCategory.of(it.flightCategory).label })
        assertFalse(reports.first().tempCelsius.reported)
        assertFalse(reports.first().altimeterHg.reported)
        assertEquals(Int.MAX_VALUE, reports.first().windSpeedKnots)
        assertEquals(0, reports.last().windDirDegrees)
        assertEquals(5, reports.last().windSpeedKnots)
        assertEquals(10.1f, reports.last().visibilitySM)
    }

    @Test fun categoryFallbackUsesOnlyObservedCeilingsAndPreservesPublishedCategories() = runBlocking {
        fun report(minute: Int, cover: String, visibility: Int = 10, extra: String = "") =
            row("2027-01-02T05:${minute}:00Z", fields = """
                <visibility_statute_mi>$visibility</visibility_statute_mi>
                <sky_condition sky_cover="$cover"/>$extra
            """)
        val observations = refresh(response(
            report(10, "OVC"), report(11, "SKM"), report(12, "OVX"),
            report(13, "OVX", extra = "<vert_vis_ft>750</vert_vis_ft>"),
            report(14, "CLR"), report(15, "CLR", visibility = 2),
            report(16, "BKN", extra = "<flight_category>MVFR</flight_category>"),
        )).observations
        val plot = HistoryPlot(observations, observations.first().observationTime, fetched)
        assertEquals(
            listOf("Unknown", "Unknown", "Unknown", "IFR", "VFR", "IFR", "MVFR"),
            plot.categories.map { it.label },
        )
        assertEquals(listOf(null, null, null, 1.5f, 0f, 0f, null), plot.ceiling.rows)
    }

    @Test fun cacheRejectsDuplicateOrUnorderedObservationKeys() = runBlocking {
        val reports = refresh(response(row("2027-01-02T04:53:00Z"), row())).observations
        val original = saved.readText()
        for (time in listOf(reports.last().observationTime, fetched)) {
            saved.writeText(original.replace(reports.first().observationTime.toString(), time.toString()))
            assertNull(repository.cached(folder.root, id))
        }
    }

    @Test fun malformedOrUnrelatedResponsesNeverReplaceSavedHistory() = runBlocking {
        refresh(response(row()))
        val original = saved.readText()
        val modified = saved.lastModified()
        for (body in listOf(
            "", "<html><data num_results='0'/></html>", "<response><data num_results='0'>",
            "<response><data_source name='tafs'/><data num_results='0'/></response>",
            "<response><errors>Failure</errors><data num_results='0'/></response>",
            "<response><errors><error>Failure</error></errors><data num_results='0'/></response>",
            "<response><data num_results='1'/></response>", "<response><data/></response>",
            "<response><data num_results='0'><TAF/></data></response>",
            response(row(station = "KDEN")), response(row(raw = "")), response(row(time = "bad")),
        )) {
            assertTrue(runCatching { refresh(body, fetched + 1000) }.exceptionOrNull() is IOException)
            assertEquals(original, saved.readText())
            assertEquals(modified, saved.lastModified())
        }
        assertEquals(fetched, repository.cached(folder.root, id)?.fetched)
        assertEquals(listOf(saved), folder.root.listFiles().orEmpty().toList())
    }

    @Test fun emptyXmlAndHttp204AreSuccessfulEmptySnapshots() = runBlocking {
        refresh(response(row()))
        val empty = refresh(response(), fetched + 1000)
        assertEquals(MetarHistory(emptyList(), fetched + 1000), empty)
        assertEquals(empty, repository.cached(folder.root, id))
        val noContent = repository.refresh(folder.root, id, { fetched + 2000 }) { _, _ ->
            throw NetworkUtils.NoContentException()
        }
        assertEquals(MetarHistory(emptyList(), fetched + 2000), noContent)
        assertEquals(noContent, repository.cached(folder.root, id))
    }

    @Test fun offlineTimeoutAndCancellationKeepTheOriginalCacheAndRemoveTemporaryFiles() = runBlocking {
        refresh(response(row()))
        val offline = runCatching { repository.refresh(folder.root, id) { _, _ -> false } }
        assertTrue(offline.exceptionOrNull() is NoRouteToHostException)
        for (failure in listOf(SocketTimeoutException(), CancellationException())) {
            val error = runCatching { repository.refresh(folder.root, id) { _, _ -> throw failure } }
            assertEquals(failure, error.exceptionOrNull())
        }
        assertEquals(fetched, repository.cached(folder.root, id)?.fetched)
        assertEquals(listOf(saved), folder.root.listFiles().orEmpty().toList())
    }

    @Test fun cacheReadRejectsWrongStationAndCorruptJson() = runBlocking {
        refresh(response(row()))
        val mismatched = saved.copyTo(folder.root.resolve("history_KDEN.json"))
        assertNull(repository.cached(folder.root, "KDEN"))
        assertTrue(mismatched.isFile)
        saved.writeText("{")
        assertNull(repository.cached(folder.root, id))
        assertNull(repository.cached(folder.root, "../KMCE"))
    }

    @Test fun failedAtomicWriteLeavesSavedHistoryIntactAndReturnsTheNewReport() = runBlocking {
        refresh(response(row()))
        val temporary = folder.newFolder("${saved.name}.part")
        temporary.resolve("block").writeText("simulate an unwritable staging file")
        val fresh = refresh(response(row(raw = "METAR KMCE 020553Z COR")), fetched + 1000)
        assertEquals("METAR KMCE 020553Z COR", fresh.observations.single().rawText)
        val original = checkNotNull(repository.cached(folder.root, id))
        assertEquals(fetched, original.fetched)
        assertEquals("METAR KMCE 020553Z", original.observations.single().rawText)
    }

    @Test fun onlyTheTwentyMostRecentlyDownloadedStationsAreKeptAndCurrentReportsStaySeparate() = runBlocking {
        val latest = folder.newFile("metar_K000.json").apply { writeText("current observation") }
        repeat(21) { index ->
            val station = "K" + index.toString().padStart(3, '0')
            repository.refresh(folder.root, station, { fetched + index }) { _, _ ->
                throw NetworkUtils.NoContentException()
            }
            assertTrue(folder.root.resolve("history_$station.json").setLastModified(fetched + index * 1000L))
        }
        assertNull(repository.cached(folder.root, "K000"))
        assertEquals(fetched + 1, repository.cached(folder.root, "K001")?.fetched)
        assertEquals(fetched + 20, repository.cached(folder.root, "K020")?.fetched)
        assertEquals(21, folder.root.listFiles().orEmpty().size)
        assertEquals("current observation", latest.readText())
    }
}
