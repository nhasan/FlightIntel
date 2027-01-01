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

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.SystemUtils
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.chart.ChartProduct
import com.nadmm.airports.wx.chart.ChartState
import com.nadmm.airports.wx.chart.WeatherChartRepository
import com.nadmm.airports.wx.utils.readJsonOrNull
import com.nadmm.airports.wx.utils.writeJson
import java.io.File
import java.io.IOException
import java.net.NoRouteToHostException
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

internal object ProgChartRepository {
    private const val SCHEDULE = "schedule.json"
    private val cachedChart = Regex("""(?:analysis|forecast)_\d+\.gif""")

    fun charts(
        context: Context, previous: ChartState<ImageBitmap>?, forecast: Long?, force: Boolean,
    ): Flow<ChartState<ImageBitmap>?> = flow {
        val directory = SystemUtils.getCacheDir(context, ChartProduct.PROG.cacheDirectory)
        val latest = load(
            directory, previous, forecast, force,
            decode = { WeatherChartRepository.decode(it, ChartProduct.PROG) },
            fetchSchedule = { query -> downloadSchedule(context, query) },
            onLoading = { emit(it) },
        ) { path, file ->
            NetworkUtils.doHttpsGet(context, NoaaService.AWC_HOST, path, file).also {
                if (!it) throw NoRouteToHostException()
            }
        }
        emit(latest)
    }.flowOn(Dispatchers.IO)

    private fun downloadSchedule(context: Context, query: String): String {
        val file = File.createTempFile("prog", ".json", context.cacheDir)
        return try {
            val success = NetworkUtils.doHttpsGet(
                context, NoaaService.AWC_HOST, "/api/site/progchart", query, file, null, null, null,
            )
            if (!success) throw NoRouteToHostException()
            file.readText()
        } finally {
            file.delete()
        }
    }

    internal suspend fun <T : Any> load(
        directory: File, previous: ChartState<T>?, forecast: Long?, force: Boolean,
        decode: (File) -> T?,
        fetchSchedule: suspend (String) -> String,
        now: () -> Long = System::currentTimeMillis,
        onLoading: suspend (ChartState<T>) -> Unit = {},
        fetch: suspend (String, File) -> Boolean,
    ): ChartState<T>? {
        val memory = (previous?.chart as? ProgChart)?.schedule
        val saved = readJsonOrNull<ProgSchedule>(directory.resolve(SCHEDULE))
        val schedule = listOfNotNull(memory, saved).maxByOrNull { it.fetched }

        fun request(times: ProgSchedule): ChartState<T> {
            val chart = times.select(forecast)
            val state = previous?.takeIf { it.chart.cacheName == chart.cacheName }
                ?.copy(chart = chart, status = ReportStatus.NOT_FETCHED) ?: ChartState<T>(chart)
            return WeatherChartRepository.cached(directory, state, decode)
        }

        val cached = schedule?.let(::request)
        val time = now()
        if (!force && cached != null && cached.isFresh(time)) return cached.copy(status = ReportStatus.AVAILABLE)
        if (cached != null) onLoading(cached)

        // Recheck the mapping before requesting a new GIF. Consecutive selections can
        // share the same minute's schedule, even while the user is stepping quickly.
        val latest = if (!force && schedule != null && time - schedule.fetched in 0 until 1.minutes.inWholeMilliseconds) {
            schedule
        } else try {
            val json = fetchSchedule(ProgSchedule.query(time))
            currentCoroutineContext().ensureActive()
            ProgSchedule.parse(json, now()).also {
                if (schedule != null) require(it.periods.first().validSeconds >= schedule.periods.first().validSeconds)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            // A saved lead hour may now point to a different valid time on the server.
            return cached?.copy(status = ReportStatus.failure(e))
        }

        val start = if (latest == schedule && cached != null) cached else request(latest)
        if (start != cached) onLoading(start)
        val result = WeatherChartRepository.load(directory, start, force, decode, now) { file ->
            fetch(start.chart.path, file)
        }
        currentCoroutineContext().ensureActive()
        if (result.status != ReportStatus.AVAILABLE && result.image == null && cached?.image != null) {
            // A cycle rolled over, but its replacement failed. Retain the original validity and image together.
            return cached.copy(status = result.status)
        }
        if (latest != saved) save(directory, latest)
        return result
    }

    @Synchronized
    private fun save(directory: File, schedule: ProgSchedule) {
        val file = directory.resolve(SCHEDULE)
        if ((readJsonOrNull<ProgSchedule>(file)?.fetched ?: 0L) > schedule.fetched) return
        try {
            writeJson(file, schedule)
        } catch (_: IOException) {
            return
        }
        val keep = schedule.periods.mapTo(mutableSetOf()) { it.cacheName }
        directory.listFiles()?.forEach { image ->
            if (image.name.matches(cachedChart) && image.name !in keep) image.delete()
        }
    }
}
