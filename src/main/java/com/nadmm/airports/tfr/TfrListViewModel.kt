/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.afd.AirportRecord
import com.nadmm.airports.notams.NotamChange
import com.nadmm.airports.notams.NotamDisplay
import com.nadmm.airports.notams.NotamSeenStore
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.ui.FlightPreview
import com.nadmm.airports.ui.flightTimeTicks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

internal data class TfrRow(
    val tfr: Tfr,
    val nearby: NearbyTfr? = null,
    val change: NotamChange? = null,
) {
    val shapes: List<TfrShape> get() = nearby?.shapes ?: tfr.shapes
    val airportShapes get() = nearby?.takeIf { it.origin == TfrOrigin.AIRPORT }?.shapes
    val schedules by lazy { tfr.schedules(airportShapes ?: tfr.timedAreas) }

    fun timingAt(now: Long) = schedules.timingAt(now)
}

/** Live ticks and previews reuse the downloaded notices and the original search location.
 * A partial expiry can change the nearest footprint, bearing and list order. */
internal class TfrResults(
    private val entries: List<Tfr>,
    private val airport: TfrSearch? = null,
    private val device: TfrSearch? = null,
    private val changes: Map<String, NotamChange> = emptyMap(),
) {
    val hasChanges get() = changes.isNotEmpty()

    /** Reorder the same feed without recording another visit or changing an airport search. */
    fun withDevice(fix: TfrSearch) = if (airport != null) this else TfrResults(entries, device = fix, changes = changes)

    // Use the full feed so a time tick or a scoped filter cannot replace the notice being read.
    fun notice(id: String) = entries.singleOrNull { it.notamId == id }

    fun rowsAt(now: Long): List<TfrRow> {
        val rows = if (airport != null) airport.nearby(entries, now).map { TfrRow(it.tfr, it) }
        else TfrSearch.nationwide(entries, device, now)
        if (!hasChanges) return rows
        return rows.map { row -> changes[row.tfr.notamId]?.let { row.copy(change = it) } ?: row }
    }
}

/** Keep the downloaded feed independent of the time used to browse it. */
internal data class TfrListData(
    val results: TfrResults? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val updatedAt: Long? = null,
) {
    val cachedAt: Long? get() = updatedAt?.takeIf { failed }

    /** On a failed refresh keep this copy, including its device distances and fetch time. */
    fun keepCurrent(feed: TfrFeed): Boolean {
        val previous = updatedAt ?: return false
        return feed.list.fetchTime < previous || feed.refreshFailed && feed.list.fetchTime == previous
    }
}

/** Publish the time and matching rows together, including during a refresh. */
internal class TfrListState(data: TfrListData, val preview: FlightPreview?, live: Long = System.currentTimeMillis()) {
    val now = preview?.instant?.toEpochMilli() ?: live
    val results = data.results
    val rows = results?.rowsAt(now)
    val loading = data.loading
    val failed = data.failed
    val cachedAt = data.cachedAt
    private val updatedAt = data.updatedAt?.let(Instant::ofEpochMilli)

    /** A preview moves the restriction clock only. Feed age always uses real elapsed time. */
    fun age(live: Long): String? = updatedAt?.let { NotamDisplay.age(it, Instant.ofEpochMilli(live)) }

    fun emptyMessage(airport: String?, searching: Boolean, searchMatched: Boolean): String = when {
        !rows.isNullOrEmpty() -> when {
            !searching -> "No TFRs match the filters"
            !searchMatched -> "No TFRs match your search"
            else -> "No TFRs match your search and filters"
        }
        failed -> "No matching TFRs in the saved data"
        preview != null -> "No matching TFRs in this preview. New notices may be published later."
        airport != null -> "No TFRs within $TFR_RADIUS_NM NM of $airport"
        else -> "No TFRs found"
    }

    fun subtitle(nearby: Boolean, visible: Int, mapped: Int?): String {
        val total = rows?.size ?: return if (failed) "Couldn't load TFRs" else "Loading…"
        if (total == 0 && failed) return "Saved data only"
        if (mapped != null && mapped < visible) return "$mapped of $visible mapped"
        val count = if (visible < total) "$visible of $total" else visible.toString()
        return when {
            nearby -> "$count within $TFR_RADIUS_NM NM"
            total == 1 -> "$count TFR"
            else -> "$count TFRs"
        }
    }
}

internal class TfrListViewModel(application: Application, val browse: TfrBrowse) : AndroidViewModel(application) {
    val facility = AirportRecord<Unit, AirportListDataModel>(viewModelScope)
    val mapState = browse.map
    private val current = MutableStateFlow(TfrListData(loading = true))
    private var started = false
    private var returning: String? = null
    private var pendingVisit: TfrLiveVisit? = null
    private var recording: Job? = null
    private var loadJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val state = browse.preview.flatMapLatest { selected ->
        if (selected == null) combine(current, flightTimeTicks) { data, live -> TfrListState(data, null, live) }
        else current.map { data -> TfrListState(data, selected) }
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(),
        TfrListState(current.value, browse.preview.value),
    )

    fun takeHighlight(): String? = returning.also { returning = null }

    fun selectTime(selection: FlightPreview?) {
        browse.pendingPick = null
        mapState.pick = null
        browse.preview.value = selection
        recordIfLive()
    }

    private fun recordIfLive() {
        val pending = pendingVisit ?: return
        if (browse.preview.value != null || current.value.loading) return
        pendingVisit = null
        val live = System.currentTimeMillis()
        recording = viewModelScope.launch {
            browse.baseline = withContext(Dispatchers.Default) { pending.record(live) }
            browse.recorded = true
        }
    }

    /** One load per overview, even when Android recreates the task on Details. A fixed origin
     * is resolved by the airport host before entering here. Only nationwide can use a device fix. */
    fun load(
        airport: TfrAirport?, detailId: String?, force: Boolean,
        fetch: suspend (Boolean) -> TfrFeed?,
    ) {
        if (detailId != null) returning = detailId
        if (started && (!force || current.value.loading)) return
        started = true
        val previous = current.value
        current.value = previous.copy(loading = true, failed = previous.cachedAt != null)
        // A previous load can still be listening for a newer position after publishing its rows.
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val fixes = if (airport == null) deviceLocations(getApplication()).conflate().produceIn(this) else null
            val feed = fetch(force || browse.retry)
            if (feed == null || previous.keepCurrent(feed)) {
                fixes?.cancel()
                browse.retry = true
                pendingVisit = null
                current.value = previous.copy(loading = false, failed = true)
                return@launch
            }
            browse.retry = feed.refreshFailed
            if (feed.list.entries.isEmpty()) fixes?.cancel()
            recording?.join()
            // Never hold the feed for GPS. Use the newest position already available.
            val device = fixes?.tryReceive()?.getOrNull()?.let(::TfrSearch)
            val firstPreview = !browse.recorded && browse.preview.value != null
            val defer = !feed.refreshFailed && firstPreview && (detailId != null || !force)
            val record = detailId == null && !feed.refreshFailed && !defer && (force || !browse.recorded)
            val [snapshot, visit] = withContext(Dispatchers.Default) {
                val visit = NotamSeenStore(getApplication(), "tfrs_seen").visit(
                    tfrHistoryKey(airport?.code), restored = browse.baseline?.toSet(),
                )
                val results = feed.resultsFor(visit, airport?.search, device, recordVisit = record)
                results to visit
            }
            browse.baseline = visit.baselineEntries()
            pendingVisit = if (defer) TfrLiveVisit(feed, visit, airport?.search) else null
            if (record) browse.recorded = true
            restorePick(snapshot)
            current.value = TfrListData(snapshot, failed = feed.refreshFailed, updatedAt = feed.list.fetchTime)
            recordIfLive()
            if (fixes == null || feed.list.entries.isEmpty()) return@launch
            for (fix in fixes) {
                current.value = current.value.copy(results = snapshot.withDevice(TfrSearch(fix)))
            }
        }
    }

    private suspend fun restorePick(snapshot: TfrResults) {
        val pick = mapState.pick?.save() ?: browse.pendingPick ?: return
        val now = browse.preview.value?.instant?.toEpochMilli() ?: System.currentTimeMillis()
        val restored = withContext(Dispatchers.Default) { pick.resolve(snapshot.rowsAt(now), now) }
        // The user can dismiss the sheet or move to another overlap while a refresh is running.
        if (pick == (mapState.pick?.save() ?: browse.pendingPick)) mapState.pick = restored
        browse.pendingPick = null
    }
}
