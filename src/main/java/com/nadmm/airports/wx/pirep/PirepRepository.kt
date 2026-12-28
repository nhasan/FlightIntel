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

import android.content.Context
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.SystemUtils
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.utils.readJsonOrNull
import com.nadmm.airports.wx.utils.writeJson
import java.io.File
import java.io.IOException
import java.net.NoRouteToHostException
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val PIREP_RADIUS_SM = 50

internal data class PirepResult(val reports: Pirep?, val status: ReportStatus)

internal fun Pirep.isFresh(now: Long) = now - fetchTime in 0 until 1.hours.inWholeMilliseconds

internal object PirepRepository {
    private val lock = Mutex()

    suspend fun load(
        context: Context, id: String, force: Boolean, previous: Pirep?, onCached: (Pirep) -> Unit,
    ): PirepResult = withContext(Dispatchers.IO) {
        val directory = SystemUtils.getCacheDir(context, "wx/pirep")
        lock.withLock {
            load(directory, id, force, previous, onCached = onCached) {
                val xml = File.createTempFile("pirep", ".tmp", directory)
                try {
                    val success = NetworkUtils.doHttpsGet(
                        context, NoaaService.AWC_HOST, "/api/data/pirep",
                        "id=$id&distance=$PIREP_RADIUS_SM&format=xml", xml, null, null, null,
                    )
                    if (!success) throw NoRouteToHostException()
                    PirepParser.parse(xml)
                } catch (_: NetworkUtils.NoContentException) {
                    // HTTP 204 is a successful search with no reports.
                    emptyList()
                } finally {
                    xml.delete()
                }
            }
        }
    }

    internal suspend fun load(
        directory: File, id: String, force: Boolean, previous: Pirep? = null, now: Long = System.currentTimeMillis(),
        onCached: (Pirep) -> Unit = {}, fetch: suspend () -> List<PirepEntry>,
    ): PirepResult {
        val file = File(directory, "pirep_$id.json")
        val saved = listOfNotNull(previous, readJsonOrNull<Pirep>(file))
            .filter { it.stationId == id && it.fetchTime > 0 && it.entries.all { entry -> entry.rawText.isNotBlank() } }
            .maxByOrNull { it.fetchTime }
        if (saved != null) {
            if (!force && saved.isFresh(now)) return PirepResult(saved, ReportStatus.AVAILABLE)
            onCached(saved)
        }
        val reports = try {
            Pirep(now, id, fetch())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            return PirepResult(saved, ReportStatus.failure(e))
        }
        try {
            writeJson(file, reports)
        } catch (_: IOException) {
            // The downloaded reports are still usable when storage is read-only.
        }
        return PirepResult(reports, ReportStatus.AVAILABLE)
    }
}
