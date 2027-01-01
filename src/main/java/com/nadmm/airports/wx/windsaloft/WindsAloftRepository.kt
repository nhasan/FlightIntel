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

import android.content.Context
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.SystemUtils
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.utils.readJsonOrNull
import com.nadmm.airports.wx.utils.writeJson
import java.io.File
import java.io.IOException
import java.net.NoRouteToHostException
import java.util.Locale
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class WindsAloftReport(val winds: WindsAloft?, val status: ReportStatus)

internal fun WindsAloft.isFresh(now: Long) =
    now - fetchTime in 0 until 30.minutes.inWholeMilliseconds && forecastHour(now) == forecastHour(fetchTime)

internal object WindsAloftRepository {
    private val lock = Mutex()

    suspend fun load(
        context: Context, id: String, station: WeatherStation?, force: Boolean, previous: WindsAloft?,
        onCached: (WindsAloft) -> Unit,
    ): WindsAloftReport = withContext(Dispatchers.IO) {
        val directory = SystemUtils.getCacheDir(context, "wx/windsaloft")
        lock.withLock {
            load(directory, id, force, previous, onCached = onCached) {
                if (station == null) null else download(context, station)
            }
        }
    }

    private fun download(context: Context, station: WeatherStation): WindsAloft? {
        val elevation = station.elevationFeet ?: return null
        // Include the forecast 24 hours ahead even if the hour changes during the request.
        val query = String.format(
            Locale.US, "latitude=%.4f&longitude=%.4f&hourly=%s&wind_speed_unit=kn&forecast_hours=26",
            station.latitude, station.longitude, WindsAloftBuilder.hourlyVariables(),
        )
        val json = File.createTempFile("windsaloft", ".tmp", context.cacheDir)
        return try {
            val success = NetworkUtils.doHttpsGet(
                context, "api.open-meteo.com", "/v1/gfs", query, json, null, null, null,
            )
            if (!success) throw NoRouteToHostException()
            WindsAloftBuilder.build(json.readText(), station.id, elevation, System.currentTimeMillis())
        } catch (_: NetworkUtils.NoContentException) {
            null
        } finally {
            json.delete()
        }
    }

    internal suspend fun load(
        directory: File, id: String, force: Boolean, previous: WindsAloft? = null,
        now: Long = System.currentTimeMillis(), onCached: (WindsAloft) -> Unit = {},
        fetch: suspend () -> WindsAloft?,
    ): WindsAloftReport {
        val file = File(directory, "windsaloft_$id.json")
        val saved = listOfNotNull(previous, readJsonOrNull<WindsAloft>(file))
            .filter { it.usableFor(id) }.maxByOrNull { it.fetchTime }
        if (saved != null) {
            if (!force && saved.isFresh(now)) return WindsAloftReport(saved, ReportStatus.AVAILABLE)
            onCached(saved)
        }
        val latest = try {
            fetch()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            return WindsAloftReport(saved, ReportStatus.failure(e))
        }
        if (latest == null || !latest.usableFor(id) || (saved != null && latest.fetchTime < saved.fetchTime)) {
            return WindsAloftReport(saved, ReportStatus.UNAVAILABLE)
        }
        try {
            writeJson(file, latest)
        } catch (_: IOException) {
            // Keep the new forecast in memory when the station cache is read-only.
        }
        return WindsAloftReport(latest, ReportStatus.AVAILABLE)
    }

    // Keep the existing JSON format. Only use tables from this station with matching
    // model times and altitude rows, so a partial file cannot misalign the comparison.
    private fun WindsAloft.usableFor(id: String): Boolean {
        if (stationId != id || fetchTime <= 0 || forecasts.isEmpty()) return false
        val seen = mutableSetOf<Int>()
        return forecasts.all { forecast ->
            val offset = forecast.hoursAhead
            offset in WindsAloftBuilder.HOURS_AHEAD && seen.add(offset) &&
                forecast.timeMillis == forecastHour(fetchTime) + offset * forecastHourMillis &&
                forecast.rows.map { it.altitudeFt } == WindsAloftBuilder.ALTITUDES_FT &&
                forecast.rows.any { it.hasWind } && forecast.rows.all { row ->
                    !row.hasWind || row.lightAndVariable ||
                        (row.directionDeg != null && row.directionDeg in 1..360 && row.speedKt != null && row.speedKt > 0)
                }
        }
    }
}
