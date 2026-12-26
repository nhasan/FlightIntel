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

package com.nadmm.airports.notams

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.Serializable
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Rebuild one notice's schedule and shapes on the map, even after process recreation.
 * The parsed schedule can contain functions that do not belong in an Intent.
 */
internal data class NotamMapRequest(
    val target: NotamTarget, val notice: Notam, val change: NotamChange?, val preview: Instant?,
    val savedAt: Instant? = null,
) : Serializable {
    fun item() = target.item(notice)
}

internal sealed interface NotamState {
    val target: NotamTarget?

    data class Loading(override val target: NotamTarget? = null) : NotamState

    data class Loaded(
        override val target: NotamTarget,
        val items: List<NotamItem>,
        val fetchedAt: Instant,
        val changes: Map<String, NotamChange>,
        val error: String?,
        private val mapped: Map<String, Notam>,
    ) : NotamState {
        fun mapRequest(item: NotamItem, preview: Instant?) = mapped[item.key]?.let {
            NotamMapRequest(target, it, changes[item.key], preview, savedAt = fetchedAt.takeIf { error != null })
        }
    }

    data class Failed(override val target: NotamTarget?, val error: String) : NotamState
}

/** Keep the issued text only for notices that have a Map action. Opening one never starts a second visit. */
internal suspend fun NotamResult.Loaded.forVisit(target: NotamTarget, visit: NotamVisit): NotamState.Loaded {
    val [items, fingerprints, mapped] = withContext(Dispatchers.Default) {
        val fingerprints = mutableMapOf<String, String>()
        val mapped = mutableMapOf<String, Notam>()
        val items = notams.mapNotNull { notice ->
            val item = target.item(notice) ?: return@mapNotNull null
            fingerprints[item.key] = notice.fingerprint()
            if (item.shapes.isNotEmpty()) mapped[item.key] = notice
            item
        }
        Triple(items, fingerprints, mapped)
    }
    return NotamState.Loaded(
        target = target, items = items, fetchedAt = fetchedAt, mapped = mapped,
        changes = visit.compare(fingerprints, successful = error == null), error = error,
    )
}

internal class NotamViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = NotamRepository(application)
    private val seenStore = NotamSeenStore(application)

    private val _state = MutableStateFlow<NotamState>(NotamState.Loading())
    val state: StateFlow<NotamState> = _state.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private lateinit var visit: NotamVisit

    /** Keep the same visit and facility when the screen is recreated. */
    fun start(target: NotamTarget?) {
        if (state.value.target != null) return
        if (target == null) {
            _state.value = NotamState.Failed(null, "Facility details unavailable")
            return
        }
        _state.value = NotamState.Loading(target)
        visit = seenStore.visit(target.seenKey, target.previousSeenKey)
        load(force = false)
    }

    fun refresh() = load(force = true)

    private fun load(force: Boolean) {
        val target = state.value.target ?: return
        if (_refreshing.value) return
        val location = target.location
        // Without NOTAMs on screen, a try again shows the screen's own progress
        if (_state.value is NotamState.Failed) _state.value = NotamState.Loading(target)
        viewModelScope.launch {
            _refreshing.value = true
            _state.value = when (val result = repository.load(location, force)) {
                is NotamResult.Failed ->
                    // NOTAMs already shown stay, with the reason they couldn't be refreshed
                    (_state.value as? NotamState.Loaded)?.copy(error = result.error) ?: NotamState.Failed(target, result.error)
                is NotamResult.Loaded -> result.forVisit(target, visit)
            }
            _refreshing.value = false
        }
    }
}
