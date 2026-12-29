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
import android.location.Location
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.notams.NotamChange
import com.nadmm.airports.notams.NotamDisplay
import com.nadmm.airports.notams.NotamSeenStore
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.ui.FlightPreview
import com.nadmm.airports.ui.flightTimeTicks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.osmdroid.util.GeoPoint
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
}

/** Publish the time and matching rows together, including during a refresh. */
internal class TfrListState(data: TfrListData, val preview: FlightPreview?, live: Long = System.currentTimeMillis()) {
    val now = preview?.instant?.toEpochMilli() ?: live
    val rows = data.results?.rowsAt(now)
    val hasChanges = data.results?.hasChanges == true
    val loading = data.loading
    val failed = data.failed
    val cachedAt = data.cachedAt
    private val updatedAt = data.updatedAt?.let(Instant::ofEpochMilli)

    /** A preview moves the restriction clock only. Feed age always uses real elapsed time. */
    fun age(live: Long): String? = updatedAt?.let { NotamDisplay.age(it, Instant.ofEpochMilli(live)) }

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

internal class TfrListViewModel(application: Application, private val saved: SavedStateHandle) :
    AndroidViewModel(application) {
    val airport = saved.get<String>(TfrListActivity.AIRPORT)
    val location = saved.get<Location>(TfrListActivity.LOCATION)
    val mapState = TfrMapState()
    private val search = location?.let(::TfrSearch)
    private val restoredBaseline = saved.get<ArrayList<String>>("visit")?.toSet()
    private val visit by lazy {
        NotamSeenStore(application, "tfrs_seen").visit(tfrHistoryKey(airport), restored = restoredBaseline)
    }
    private val current = MutableStateFlow(TfrListData())
    val feed = current.asStateFlow()
    private val selectedTime = saved.getMutableStateFlow<FlightPreview?>("preview", null)
    val preview = selectedTime.asStateFlow()
    private var pendingPick: TfrSavedPick? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val state = preview.flatMapLatest { selected ->
        if (selected == null) combine(current, flightTimeTicks) { data, live -> TfrListState(data, null, live) }
        else current.map { data -> TfrListState(data, selected) }
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(),
        TfrListState(TfrListData(loading = true), preview.value),
    )

    init {
        saved.get<Bundle>("map")?.let { map ->
            map.getDoubleArray("camera")?.takeIf { it.size == 3 }?.let {
                mapState.camera = TfrCamera(GeoPoint(it[0], it[1]), it[2])
            }
            pendingPick = map.getString("pick")?.let { encoded ->
                try {
                    Json.decodeFromString<TfrSavedPick>(encoded)
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }
        saved.setSavedStateProvider("map") {
            Bundle().apply {
                mapState.camera?.let {
                    putDoubleArray("camera", doubleArrayOf(it.center.latitude, it.center.longitude, it.zoom))
                }
                (mapState.pick?.save() ?: pendingPick)?.let { putString("pick", Json.encodeToString(it)) }
            }
        }
        load(force = false)
    }

    fun refresh() = load(force = true)

    fun selectTime(selection: FlightPreview?) {
        pendingPick = null
        mapState.pick = null
        selectedTime.value = selection
    }

    private fun load(force: Boolean) {
        if (current.value.loading) return
        val previous = current.value
        // Keep the warning visible while retrying a saved feed.
        current.value = previous.copy(loading = true, failed = previous.cachedAt != null)
        viewModelScope.launch {
            val fix = if (search == null) async { deviceLocation(getApplication()) } else null
            val feed = TfrRepository.load(getApplication(), force)
            // Keep the current fix, filters and map selection if we already show this copy.
            if (feed == null || feed.refreshFailed && previous.updatedAt == feed.list.fetchTime) {
                fix?.cancel()
                current.value = previous.copy(failed = true)
                return@launch
            }
            val entries = feed.list.entries
            val device = if (entries.isEmpty()) {
                fix?.cancel()
                null
            } else fix?.await()?.let(::TfrSearch)
            val snapshot = withContext(Dispatchers.Default) { feed.resultsFor(visit, search, device) }
            saved["visit"] = visit.baselineEntries()
            pendingPick?.let { pick ->
                val now = preview.value?.instant?.toEpochMilli() ?: System.currentTimeMillis()
                val restored = withContext(Dispatchers.Default) { pick.resolve(snapshot.rowsAt(now), now) }
                if (pendingPick == pick) mapState.pick = restored
                pendingPick = null
            }
            current.value = TfrListData(snapshot, failed = feed.refreshFailed, updatedAt = feed.list.fetchTime)
        }
    }
}
