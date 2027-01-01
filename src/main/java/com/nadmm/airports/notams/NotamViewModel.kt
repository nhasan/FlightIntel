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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.afd.AirportRecord
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal sealed interface NotamState {
    val target: NotamTarget?

    data class Loading(override val target: NotamTarget? = null) : NotamState

    data class Loaded(
        override val target: NotamTarget,
        val items: List<NotamItem>,
        val fetchedAt: Instant,
        val changes: Map<String, NotamChange>,
        val error: String?,
    ) : NotamState {
        val savedAt get() = fetchedAt.takeIf { error != null }

        // A restored map must never fall back to a different notice or a list position.
        fun mappedNotice(key: String) = items.singleOrNull { it.mapKey == key }
    }

    data class Failed(override val target: NotamTarget?, val error: String) : NotamState
}

/** Scope the feed before computing either the list or the visit comparison. */
internal suspend fun NotamResult.Loaded.forVisit(
    target: NotamTarget, visit: NotamVisit, restored: Boolean = false,
): NotamState.Loaded = withContext(Dispatchers.Default) {
    val items = items(target)
    val fingerprints = items.filter { it.identified }.associate { it.key to it.version }
    currentCoroutineContext().ensureActive()
    NotamState.Loaded(
        target = target, items = items, fetchedAt = fetchedAt,
        changes = visit.compare(fingerprints, successful = error == null && !restored), error = error,
    )
}

/** The original comparison must survive process recreation even when Map is the visible entry. */
@Serializable
internal data class NotamCheckpoint(
    val baseline: List<String>? = null, val fetched: Long? = null, val error: String? = null,
)

internal class NotamViewModel(application: Application, initial: NotamCheckpoint) :
    AndroidViewModel(application) {
    val facility = AirportRecord<Unit, NotamTarget>(viewModelScope)
    var checkpoint by mutableStateOf(initial)
        private set
    private val seenStore = NotamSeenStore(application)
    private val _state = MutableStateFlow<NotamState>(NotamState.Loading())
    val state = _state.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing = _refreshing.asStateFlow()

    private var comparison: NotamVisit? = null

    fun load(
        target: NotamTarget, force: Boolean, map: Boolean, read: suspend (String, Boolean) -> NotamResult,
    ) {
        if (_refreshing.value || !force && state.value.target != null) return
        val previous = state.value as? NotamState.Loaded
        if (previous == null) _state.value = NotamState.Loading(target)
        _refreshing.value = true
        viewModelScope.launch {
            try {
                val visit = comparison ?: withContext(Dispatchers.IO) {
                    seenStore.visit(target.seenKey, target.previousSeenKey, restored = checkpoint.baseline?.toSet())
                }.also { comparison = it }
                val next = when (val result = read(target.location, force)) {
                    is NotamResult.Failed ->
                        previous?.copy(error = result.error) ?: NotamState.Failed(target, result.error)
                    is NotamResult.Loaded -> {
                        // Restoring a recent cache after a failed pull must keep the Saved warning.
                        val restored = !force && result.fetchedAt.toEpochMilli() == checkpoint.fetched
                        val feed = if (restored && result.error == null && checkpoint.error != null) {
                            result.copy(error = checkpoint.error)
                        } else result
                        if (previous?.fetchedAt == feed.fetchedAt && feed.error != null) previous.copy(error = feed.error)
                        else feed.forVisit(target, visit, restored || map)
                    }
                }
                if (next is NotamState.Loaded) {
                    checkpoint = NotamCheckpoint(visit.baselineEntries(), next.fetchedAt.toEpochMilli(), next.error)
                }
                _state.value = next
            } finally {
                _refreshing.value = false
            }
        }
    }
}
