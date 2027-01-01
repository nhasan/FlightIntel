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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.ViewModelStoreProvider
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.afd.AirportDetailsViewModel
import com.nadmm.airports.afd.AirportRoute
import com.nadmm.airports.afd.NotamEntry
import com.nadmm.airports.afd.airportResult
import com.nadmm.airports.afd.notamTarget
import com.nadmm.airports.ui.FlightPreview
import java.time.Instant

/** List and Map have separate entry registries. Keep only their shared selections and comparison
 * above them, keyed by the list's lifetime. Navigation clears the list's store when it is popped. */
@Composable
internal fun ActivityBase.rememberNotamSession(
    entry: NotamEntry, stores: ViewModelStoreProvider,
): NotamSession {
    val owner = rememberViewModelStoreOwner(entry.list.key, stores, savedStateRegistryOwner = null)
    var saved by rememberSerializable { mutableStateOf(NotamCheckpoint()) }
    val model = viewModel(owner) { NotamViewModel(application, saved) }
    val checkpoint = model.checkpoint
    SideEffect { saved = checkpoint }
    val preview = rememberSaveable {
        val route = entry.list.route as? AirportRoute.Notams
        mutableStateOf(route?.previewMillis?.let { FlightPreview(Instant.ofEpochMilli(it), route.presetHours) })
    }
    val options = rememberSerializable { mutableStateOf<Map<String, NotamOptions>>(emptyMap()) }
    return remember(model) { NotamSession(entry, model, preview, NotamCards(options)) }
}

internal class NotamSession(
    val entry: NotamEntry, val model: NotamViewModel, preview: MutableState<FlightPreview?>, val cards: NotamCards,
) {
    var preview by preview
    private var mapped: String? = null

    fun mapOpened(key: String) { mapped = key }

    fun takeHighlight(): String? = mapped.also { mapped = null }

    fun switchAirport(site: String) = AirportRoute.SwitchAirport(
        site, AirportRoute.Notams(previewMillis = preview?.instant?.toEpochMilli(), presetHours = preview?.presetHours),
    )
}

@Composable
internal fun ActivityBase.NotamPage(
    session: NotamSession, airport: AirportDetailsViewModel, page: AirportRoute.Page, localTime: Boolean,
    back: () -> Unit, open: (AirportRoute) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase by lifecycle.currentStateAsState()
    val interactive = phase == Lifecycle.State.RESUMED
    val model = session.model
    val map = page as? AirportRoute.NotamMap
    val facility = airportResult(model.facility)
    val current = airport.current
    val navaid = session.entry.list.route == AirportRoute.NavaidNotams
    val known = remember(session, current) {
        if (navaid) session.entry.station?.notamTarget()
        else current?.overview?.airport?.notamTarget(current.zone)
    }
    val target = known ?: facility.data
    fun resolve() = model.facility.load(Unit) { if (navaid) null else airport.catalog.notamTarget() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (target == null) resolve()
        if (map != null) session.mapOpened(map.key)
    }
    if (target != null) LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        model.load(target, force = false, map = map != null, airport::loadNotams)
    }
    val loaded by model.state.collectAsStateWithLifecycle()
    val refreshing by model.refreshing.collectAsStateWithLifecycle()
    val state = when {
        target == null && !facility.loading -> NotamState.Failed(null, "Facility details unavailable.")
        loaded is NotamState.Loading -> NotamState.Loading(target)
        else -> loaded
    }
    fun refresh() {
        if (lifecycle.currentState != Lifecycle.State.RESUMED) return
        if (target == null) resolve()
        else model.load(target, force = true, map = map != null, airport::loadNotams)
    }
    if (map != null) {
        NotamMapScreen(
            map.key, state, localTime, refreshing, session.cards, session.preview?.instant, interactive,
            onBack = back, onRefresh = ::refresh,
        )
    } else {
        val list = page as? AirportRoute.Notams
        NotamScreen(
            state, localTime, refreshing, session.cards, session.preview, interactive, list?.initialKey,
            onPreview = { session.preview = it }, onBack = back, onRefresh = ::refresh,
            onShowMap = { open(AirportRoute.NotamMap(it)) }, takeHighlight = session::takeHighlight,
            onSwitch = if (list == null) null else { { open(session.switchAirport(airport.catalog.site)) } },
        )
    }
}
