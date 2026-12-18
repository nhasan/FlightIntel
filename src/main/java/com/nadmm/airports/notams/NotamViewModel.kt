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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** What a NOTAM screen shows */
sealed interface NotamState {
    data object Loading : NotamState

    /**
     * [items] at [location], as of [fetchedAt]. [zone] is the location's
     * time zone, when it's known, for local times. [changes] compares each NOTAM
     * with the previous visit. [error] says why they couldn't be refreshed, when they couldn't.
     */
    data class Loaded(
        val location: String,
        val items: List<NotamItem>,
        val fetchedAt: Instant,
        val zone: ZoneId?,
        val changes: Map<String, NotamChange>,
        val error: String?,
    ) : NotamState

    data class Failed(val error: String) : NotamState
}

class NotamViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = NotamRepository(application)
    private val seenStore = NotamSeenStore(application)

    private val _state = MutableStateFlow<NotamState>(NotamState.Loading)
    val state: StateFlow<NotamState> = _state.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private var location: String? = null
    private var zone: ZoneId? = null
    private var subjects: Set<NotamSubject>? = null
    private lateinit var visit: NotamVisit

    /**
     * Shows the NOTAMs at [location], only those about [subjects] when given.
     * Called again, as when the screen is recreated, it keeps what it has.
     */
    fun start(location: String, zone: ZoneId?, subjects: Set<NotamSubject>? = null) {
        if (this.location != null) return
        this.location = location
        this.zone = zone
        this.subjects = subjects
        visit = seenStore.visit(seenKey)
        load(force = false)
    }

    /**
     * What the NOTAMs seen here are kept under: the location, and the
     * subjects when only some are shown, so a navaid's screen doesn't mark
     * the rest at an airport of the same ident as new.
     */
    private val seenKey: String
        get() = listOfNotNull(location, subjects?.map { it.name }?.sorted()?.joinToString(",")).joinToString("/")

    fun refresh() {
        if (location != null) load(force = true)
    }

    private fun load(force: Boolean) {
        val location = location ?: return
        if (_refreshing.value) return
        val subjects = subjects
        // Without NOTAMs on screen, a try again shows the screen's own progress
        if (_state.value is NotamState.Failed) _state.value = NotamState.Loading
        viewModelScope.launch {
            _refreshing.value = true
            _state.value = when (val result = repository.load(location, force)) {
                is NotamResult.Failed ->
                    // NOTAMs already shown stay, with the reason they couldn't be refreshed
                    (_state.value as? NotamState.Loaded)?.copy(error = result.error) ?: NotamState.Failed(result.error)
                is NotamResult.Loaded -> {
                    (val notams, val fetchedAt, val error) = result
                    val [items, fingerprints] = withContext(Dispatchers.Default) {
                        val fingerprints = mutableMapOf<String, String>()
                        val items = notams.mapNotNull { notice ->
                            val item = NotamItem.from(notice, location)
                            if (subjects != null && item.subject !in subjects) return@mapNotNull null
                            fingerprints[item.key] = notice.fingerprint()
                            item
                        }
                        items to fingerprints
                    }
                    NotamState.Loaded(
                        location = location,
                        items = items,
                        fetchedAt = fetchedAt,
                        zone = zone,
                        changes = visit.compare(fingerprints, successful = error == null),
                        error = error,
                    )
                }
            }
            _refreshing.value = false
        }
    }
}
