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
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class TafReport(val taf: Taf?, val status: ReportStatus) {
    val saved get() = taf != null && status != ReportStatus.AVAILABLE
}

internal fun Taf.isFresh(now: Long) = stationId != null && now - fetchTime in 0 until TafRepository.maxAge &&
    (cancelled || now < validTimeTo)

internal object TafRepository {
    val maxAge = 30.minutes.inWholeMilliseconds
    private val lock = Mutex()
    private val legacyStation = Regex("""^(?:TAF\s+)?(?:(?:AMD|COR)\s+)?([A-Z0-9]{4})\s+\d{6}Z\b""")

    suspend fun load(
        context: Context, id: String, force: Boolean, previous: Taf?, onCached: (Taf) -> Unit,
    ): TafReport = withContext(Dispatchers.IO) {
        val directory = SystemUtils.getCacheDir(context, "wx/taf")
        lock.withLock {
            load(directory, id, force, previous, onCached = onCached) {
                val xml = File.createTempFile("taf", ".tmp", directory)
                try {
                    val success = NetworkUtils.doHttpsGet(
                        context, NoaaService.AWC_HOST, "/api/data/taf", "ids=$id&format=xml", xml, null, null, null,
                    )
                    if (!success) throw NoRouteToHostException()
                    TafParser().parse(xml, id)
                } catch (_: NetworkUtils.NoContentException) {
                    null
                } finally {
                    xml.delete()
                }
            }
        }
    }

    /** Keep the original issue and fetch times on a saved forecast, even after a forced refresh. */
    internal suspend fun load(
        directory: File, id: String, force: Boolean, previous: Taf? = null, now: Long = System.currentTimeMillis(),
        onCached: (Taf) -> Unit = {}, fetch: suspend () -> Taf?,
    ): TafReport {
        val file = File(directory, "taf_$id.json")
        val cached = readJsonOrNull<Taf>(file)
        val saved = listOfNotNull(previous, cached).filter { it.usableFor(id, allowLegacy = true) }
            .maxWithOrNull(compareBy<Taf> { it.issueTime }.thenBy { it.fetchTime })
        if (saved != null) {
            if (!force && saved.isFresh(now)) return TafReport(saved, ReportStatus.AVAILABLE)
            onCached(saved)
        }
        val result = try {
            fetch()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            return TafReport(saved, ReportStatus.failure(e))
        }
        if (result == null || !result.usableFor(id) ||
            (saved != null && (result.issueTime < saved.issueTime ||
                result.issueTime == saved.issueTime && result.fetchTime < saved.fetchTime))
        ) return TafReport(saved, ReportStatus.UNAVAILABLE)
        try {
            writeJson(file, result)
        } catch (_: IOException) {
            // Use the new forecast in memory even if the cache is read-only.
        }
        return TafReport(result, ReportStatus.AVAILABLE)
    }

    private fun Taf.usableFor(id: String, allowLegacy: Boolean = false): Boolean {
        if (!isValid || issueTime <= 0 || rawText.isNullOrBlank()) return false
        // Older files omitted the station ID and past periods. Match the published
        // station before using one offline and request the complete report on open.
        val station = stationId ?: if (allowLegacy) legacyStation.find(rawText.orEmpty())?.groupValues?.get(1) else null
        if (station != id) return false
        if (cancelled) return true
        return validTimeFrom > 0 && validTimeTo > validTimeFrom && forecasts.isNotEmpty() &&
            forecasts.all {
                it.timeFrom > 0 && it.timeTo > it.timeFrom && it.timeFrom < validTimeTo && it.timeTo > validTimeFrom
            }
    }
}
