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

package com.nadmm.airports.tfr

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.afd.AirportRoute
import com.nadmm.airports.ui.FlightPreview
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import org.osmdroid.util.GeoPoint

/** The overview owns the comparison, clock and overview map even when Details is restored first.
 * Read the camera at save time so panning never recomposes the navigation host. */
internal class TfrBrowse(initial: FlightPreview? = null) {
    val preview = MutableStateFlow(initial)
    val map = TfrMapState()
    var pendingPick: TfrSavedPick? = null
    var baseline: ArrayList<String>? = null
    var recorded = false
    var retry = false

    private fun save() = Bundle().apply {
        preview.value?.let { selection ->
            putLong("instant", selection.instant.toEpochMilli())
            selection.presetHours?.let { putInt("hours", it) }
        }
        putStringArrayList("visit", baseline)
        putBoolean("recorded", recorded)
        putBoolean("retry", retry)
        map.camera?.let {
            putDoubleArray("camera", doubleArrayOf(it.center.latitude, it.center.longitude, it.zoom))
        }
        (map.pick?.save() ?: pendingPick)?.let { putString("pick", Json.encodeToString(it)) }
    }

    companion object {
        val saver = Saver<TfrBrowse, Bundle>(save = { it.save() }, restore = { saved ->
            val time = if (saved.containsKey("instant")) {
                FlightPreview(Instant.ofEpochMilli(saved.getLong("instant")), saved.getInt("hours").takeIf { it > 0 })
            } else null
            TfrBrowse(time).apply {
                baseline = saved.getStringArrayList("visit")
                recorded = saved.getBoolean("recorded")
                retry = saved.getBoolean("retry")
                saved.getDoubleArray("camera")?.takeIf { it.size == 3 }?.let {
                    map.camera = TfrCamera(GeoPoint(it[0], it[1]), it[2])
                }
                pendingPick = saved.getString("pick")?.let {
                    try {
                        Json.decodeFromString<TfrSavedPick>(it)
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                }
            }
        })
    }
}

@Composable
internal fun ActivityBase.rememberTfrModel(
    owner: ViewModelStoreOwner, initial: AirportRoute.NearbyTfrs? = null,
): TfrListViewModel {
    var browse by rememberSaveable(stateSaver = TfrBrowse.saver) {
        val time = initial?.previewMillis?.let { FlightPreview(Instant.ofEpochMilli(it), initial.presetHours) }
        mutableStateOf(TfrBrowse(time))
    }
    val model = viewModel(owner) { TfrListViewModel(application, browse) }
    // After rotation the retained model is newer than the saved snapshot.
    SideEffect { browse = model.browse }
    return model
}
