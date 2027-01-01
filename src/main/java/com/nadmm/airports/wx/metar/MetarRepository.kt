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

import android.content.Context
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.ReportStatus
import java.io.File
import java.io.IOException
import java.net.NoRouteToHostException
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

internal data class StationReport(val metar: Metar?, val status: ReportStatus) {
    val saved = metar != null && status != ReportStatus.AVAILABLE

    /** A failed refresh or a late cache read mustn't replace a newer observation or correction. */
    fun keepingNewer(previous: Metar?): StationReport = when {
        previous == null -> this
        metar == null || metar.observationTime < previous.observationTime ->
            StationReport(previous, if (status == ReportStatus.AVAILABLE) ReportStatus.UNAVAILABLE else status)
        metar.observationTime == previous.observationTime && metar.fetchTime < previous.fetchTime ->
            copy(metar = previous)
        else -> this
    }
}

/** One cache for station lists, station reports and Airport Details. */
internal object MetarRepository {
    val maxAge = 30.minutes.inWholeMilliseconds
    private val lock = Mutex()

    suspend fun load(
        context: Context, ids: Collection<String>, force: Boolean, cacheOnly: Boolean,
        onCached: (Map<String, StationReport>) -> Unit = {},
    ): Map<String, StationReport> = withContext(Dispatchers.IO) {
        val directory = context.getExternalFilesDir("wx/metar")
            ?: return@withContext ids.associateWith { StationReport(null, ReportStatus.FAILED) }
        lock.withLock {
            load(directory, ids, force, cacheOnly, onCached = onCached) { missing ->
                val xml = File.createTempFile("metar", ".tmp", directory)
                try {
                    val query = "ids=${missing.joinToString(",")}&format=xml"
                    val success = NetworkUtils.doHttpsGet(
                        context, NoaaService.AWC_HOST, "/api/data/metar", query, xml, null, null, null,
                    )
                    if (!success) throw NoRouteToHostException()
                    MetarParser().parse(xml, missing)
                } catch (_: NetworkUtils.NoContentException) {
                    emptyList()
                } finally {
                    xml.delete()
                }
            }
        }
    }

    /** Cache age controls downloads. Observation time determines which report is newer. */
    internal suspend fun load(
        directory: File, ids: Collection<String>, force: Boolean, cacheOnly: Boolean,
        now: Long = System.currentTimeMillis(),
        onCached: (Map<String, StationReport>) -> Unit = {},
        fetch: suspend (List<String>) -> List<Metar>,
    ): Map<String, StationReport> {
        val pending = mutableListOf<String>()
        val reports = ids.distinct().associateWithTo(mutableMapOf()) { id ->
            val file = File(directory, "metar_$id.json")
            val cached = read(file, id)
            val fresh = cached != null && now - file.lastModified() in 0 until maxAge
            if (!cacheOnly && (force || !fresh)) pending.add(id)
            StationReport(cached, if (fresh) ReportStatus.AVAILABLE else ReportStatus.NOT_FETCHED)
        }
        if (pending.isEmpty()) return reports
        onCached(reports.filterValues { it.metar != null })

        // Bound the request URL even for a large favorites list.
        for (batch in pending.chunked(100)) {
            currentCoroutineContext().ensureActive()
            val received = try {
                fetch(batch).associateBy { it.stationId }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = ReportStatus.failure(e)
                for (id in batch) reports[id] = StationReport(reports.getValue(id).metar, failure)
                continue
            }
            for (id in batch) {
                val previous = reports.getValue(id).metar
                val report = received[id]
                reports[id] = when {
                    report == null || !report.isValid || report.rawText.isNullOrBlank() ||
                        report.observationTime <= 0 || report.observationTime < (previous?.observationTime ?: 0) ->
                        StationReport(previous, ReportStatus.UNAVAILABLE)
                    else -> {
                        save(File(directory, "metar_$id.json"), report)
                        StationReport(report, ReportStatus.AVAILABLE)
                    }
                }
            }
        }
        return reports
    }

    private fun read(file: File, id: String): Metar? {
        if (!file.isFile) return null
        return try {
            Json.decodeFromString<Metar>(file.readText()).takeIf {
                it.stationId == id && it.isValid && it.observationTime > 0 && !it.rawText.isNullOrBlank()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun save(file: File, metar: Metar) {
        val temporary = File(file.parentFile, "${file.name}.part")
        try {
            temporary.writeText(Json.encodeToString(metar))
            temporary.renameTo(file)
        } catch (_: IOException) {
            // A read-only cache should not prevent showing the new report in memory.
        } finally {
            temporary.delete()
        }
    }
}
