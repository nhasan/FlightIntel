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

package com.nadmm.airports.wx

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.wx.metar.MetarRepository
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.search.StationSearchRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/** Share the station index and observations across the visit. Each destination keeps its own UI state. */
internal class WeatherSession(application: Application) : AndroidViewModel(application) {
    val catalog = StationSearchRepository(DatabaseManager.instance(application))
    private val data = MutableStateFlow<Map<String, StationReport>>(emptyMap())
    val observations = data.asStateFlow()
    private val requests = ObservationRequests(viewModelScope) { ids, force, cacheOnly ->
        val latest = MetarRepository.load(application, ids, force, cacheOnly) { cached ->
            if (cached.isNotEmpty()) data.update { cached + it }
        }
        data.update { it.withReports(latest) }
    }

    suspend fun loadObservations(ids: Set<String>, force: Boolean, cacheOnly: Boolean) =
        requests.load(ids, force, cacheOnly)
}

/**
 * Called on Main. A station can open while the list is fetching a batch. Join that work and
 * request only missing IDs. A cache read must never suppress an explicit download.
 */
internal class ObservationRequests(
    private val scope: CoroutineScope, private val fetch: suspend (Set<String>, Boolean, Boolean) -> Unit,
) {
    private class Request(val job: Job, private val forced: Boolean, private val savedOnly: Boolean) {
        fun covers(force: Boolean, cacheOnly: Boolean) = cacheOnly || !savedOnly && (!force || forced)
    }

    private val pending = mutableMapOf<String, Request>()

    suspend fun load(ids: Set<String>, force: Boolean, cacheOnly: Boolean) {
        val jobs = mutableSetOf<Job>()
        val missing = ids.filterTo(mutableSetOf()) { id ->
            val running = pending[id]
            if (running != null && running.covers(force, cacheOnly)) {
                jobs.add(running.job)
                false
            } else true
        }
        if (missing.isNotEmpty()) {
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    fetch(missing, force, cacheOnly)
                } finally {
                    for (id in missing) if (pending[id]?.job == coroutineContext[Job]) pending.remove(id)
                }
            }
            val request = Request(job, force, cacheOnly)
            for (id in missing) pending[id] = request
            jobs.add(job)
            job.start()
        }
        jobs.joinAll()
    }
}

/** Keep a last good in-memory report even if its file was unavailable or an older request finished late. */
internal fun Map<String, StationReport>.withReports(latest: Map<String, StationReport>) = this +
    latest.mapValues { [id, incoming] ->
        val previous = get(id)
        val report = incoming.keepingNewer(previous?.metar)
        // A failed pull can leave a file younger than 30 minutes. Keep its saved label on return
        // until a subsequent download confirms the observation, including for runway winds.
        if (previous?.saved == true && report.status == ReportStatus.AVAILABLE &&
            report.metar?.fetchTime == previous.metar?.fetchTime &&
            report.metar?.observationTime == previous.metar?.observationTime
        ) previous else report
    }
