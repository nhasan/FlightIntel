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

import android.content.Context
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.SystemUtils
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.utils.readJsonOrNull
import com.nadmm.airports.wx.utils.writeJson
import java.io.File
import java.io.IOException
import java.net.NoRouteToHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

@Serializable
internal data class MetarHistory(val observations: List<Metar>, val fetched: Long)

/** Station history never writes to the current reports used by the map, station list and runway winds. */
internal object MetarHistoryRepository {
    private const val DIRECTORY = "wx/metar-history"
    private const val MAX_STATIONS = 20
    private val station = Regex("[A-Za-z0-9_-]+")
    private val lock = Mutex()

    @Serializable
    private data class Snapshot(val stationId: String, val history: MetarHistory)

    suspend fun cached(context: Context, id: String): MetarHistory? = withContext(Dispatchers.IO) {
        try {
            cached(SystemUtils.getCacheDir(context, DIRECTORY), id)
        } catch (_: SecurityException) {
            null
        }
    }

    suspend fun refresh(context: Context, id: String): MetarHistory = withContext(Dispatchers.IO) {
        val directory = try {
            SystemUtils.getCacheDir(context, DIRECTORY)
        } catch (failure: SecurityException) {
            throw IOException(failure)
        }
        refresh(directory, id) { query, xml ->
            NetworkUtils.doHttpsGet(context, NoaaService.AWC_HOST, "/api/data/metar", query, xml, null, null, null)
        }
    }

    internal suspend fun cached(directory: File, id: String): MetarHistory? = lock.withLock {
        if (!station.matches(id)) return null
        val snapshot = readJsonOrNull<Snapshot>(directory.resolve("history_$id.json")) ?: return null
        snapshot.history.takeIf { history ->
            snapshot.stationId == id && history.fetched > 0 &&
                history.observations.all {
                    it.stationId == id && it.isValid && !it.rawText.isNullOrBlank() &&
                        it.observationTime in 1..history.fetched && (it.metarType == "METAR" || it.metarType == "SPECI")
                } && history.observations.zipWithNext().all { (val first, val second) ->
                    observationOrder.compare(first, second) < 0
                }
        }
    }

    internal suspend fun refresh(
        directory: File, id: String, now: () -> Long = System::currentTimeMillis,
        download: (query: String, xml: File) -> Boolean,
    ): MetarHistory {
        val history = try {
            require(station.matches(id))
            val xml = File.createTempFile("history", ".xml", directory)
            try {
                if (!download("ids=$id&hours=24&format=xml", xml)) throw NoRouteToHostException()
                currentCoroutineContext().ensureActive()
                val fetched = now()
                MetarHistory(MetarParser().parseHistory(xml, id, fetched), fetched)
            } catch (_: NetworkUtils.NoContentException) {
                MetarHistory(emptyList(), now())
            } finally {
                xml.delete()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: IOException) {
            throw failure
        } catch (failure: Exception) {
            throw IOException("Unable to load METAR history", failure)
        }
        lock.withLock {
            currentCoroutineContext().ensureActive()
            save(directory, id, history)
        }
        return history
    }

    private fun save(directory: File, id: String, history: MetarHistory) {
        val file = directory.resolve("history_$id.json")
        try {
            writeJson(file, Snapshot(id, history))
            directory.listFiles().orEmpty()
                .filter { it != file && it.isFile && it.name.startsWith("history_") && it.extension == "json" }
                .sortedByDescending { it.lastModified() }
                .drop(MAX_STATIONS - 1)
                .forEach { it.delete() }
        } catch (_: IOException) {
            // A full or read-only cache must still allow viewing the downloaded observations.
        } catch (_: SecurityException) {
            // Storage access can change while the request is in progress.
        }
    }
}
