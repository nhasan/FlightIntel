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
package com.nadmm.airports.dof

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.setValue
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint

/** The importer regenerates SQLite IDs. Verify the published code and position before reopening a sheet. */
private data class ObstacleKey(val code: String, val latitude: Double, val longitude: Double) {
    fun matches(row: ObstacleRow) = row.oasCode == code && row.latitude == latitude && row.longitude == longitude
}

private fun ObstacleRow.key() = oasCode?.takeIf(String::isNotBlank)?.let { ObstacleKey(it, latitude, longitude) }

/** Only an actual map layout supplies bounds. A restored List must also wait for that measurement. */
internal class ObstacleMapState(initialZoom: Double? = null) {
    var viewport: BoundingBox? = null
    var center: GeoPoint? = null
    var zoom = initialZoom ?: 0.0
    var following = true
    var recenterRequest by mutableIntStateOf(0)
        private set
    private var pending: ObstacleKey? = null
    private var current by mutableStateOf<ObstacleRow?>(null)
    var selected: ObstacleRow?
        get() = current
        set(value) {
            pending = null
            current = value
        }

    fun deferSelection() {
        current?.let { pending = it.key() }
        current = null
    }

    fun reconcile(rows: List<ObstacleRow>) {
        val previous = current
        // A shorter window can exclude the open sheet's row. Keep the verified selection
        // until dismissal. An edition change always defers it for fresh verification.
        if (previous != null && (previous in rows || viewport?.contains(previous.latitude, previous.longitude) == false)) {
            return
        }
        val target = previous?.key() ?: pending
        selected = target?.let { rows.singleOrNull(it::matches) }
    }

    fun recenter() {
        selected = null
        following = true
        recenterRequest++
    }

    /** Retain a manual view while reacquiring a fix after a visit. Actual location loss resets the map. */
    fun clearPosition(reacquiring: Boolean) {
        viewport = null
        if (reacquiring) {
            if (following) center = null
            deferSelection()
        } else {
            center = null
            zoom = 0.0
            recenter()
        }
    }

    /** Do not persist a device fix. Reacquire it before drawing a following camera. */
    fun save(device: Boolean): Map<String, Any> = buildMap {
        if (zoom > 0.0 && zoom.isFinite()) put("zoom", zoom)
        if (!device || !following) center?.let { put("center", doubleArrayOf(it.latitude, it.longitude)) }
        put("follow", following)
        (current?.key() ?: pending)?.let {
            put("code", it.code)
            put("position", doubleArrayOf(it.latitude, it.longitude))
        }
    }

    companion object {
        fun restore(values: Map<String, Any?>) = ObstacleMapState(values["zoom"] as? Double).apply {
            following = values["follow"] as? Boolean ?: true
            (values["center"] as? DoubleArray)?.let { center = GeoPoint(it[0], it[1]) }
            val code = values["code"] as? String
            val point = values["position"] as? DoubleArray
            if (code != null && point != null) pending = ObstacleKey(code, point[0], point[1])
        }

        fun saver(device: Boolean) = mapSaver(save = { state: ObstacleMapState -> state.save(device) }, restore = ::restore)
    }
}
