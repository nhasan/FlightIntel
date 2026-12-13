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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** What a NOTAM screen shows */
sealed interface NotamState {
    data object Loading : NotamState

    /**
     * [items] at [location], as of [fetchedAt]. [zone] is the location's
     * time zone, when it's known, for local times. [newKeys] are those not seen on the last
     * visit. [error] says why they couldn't be refreshed, when they couldn't.
     */
    data class Loaded(
        val location: String,
        val items: List<NotamItem>,
        val fetchedAt: Instant,
        val zone: ZoneId?,
        val newKeys: Set<String>,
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
    // What was seen before this screen opened, so its new NOTAMs stay new while it's open
    private var seenBefore: Set<String>? = null

    /**
     * Shows the NOTAMs at [location], only those about [subjects] when given.
     * Called again, as when the screen is recreated, it keeps what it has.
     */
    fun start(location: String, zone: ZoneId?, subjects: Set<NotamSubject>? = null) {
        if (this.location != null) return
        this.location = location
        this.zone = zone
        this.subjects = subjects
        seenBefore = seenStore.seen(seenKey)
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
                    val items = result.notams.map { NotamItem.from(it, location) }
                        .filter { subjects == null || it.subject in subjects }
                    val keys = items.map { it.key }.toSet()
                    seenStore.save(seenKey, keys)
                    NotamState.Loaded(
                        location = location,
                        items = items,
                        fetchedAt = result.fetchedAt,
                        zone = zone,
                        newKeys = NotamDisplay.newKeys(seenBefore, keys),
                        error = result.error,
                    )
                }
            }
            _refreshing.value = false
        }
    }
}
