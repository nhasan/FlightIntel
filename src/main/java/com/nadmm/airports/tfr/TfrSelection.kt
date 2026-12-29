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

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrShape
import kotlinx.serialization.Serializable

/** Never associate an outline by label or by position in a list with rejected geometry removed. */
internal fun Tfr.shapesFor(area: TfrArea) = shapes.filter { it.area === area }

internal fun List<TfrShape>.linkedAreas() = mapNotNull { it.area }.distinct()

/** Only restore a pick against the exact areas at the time of the tap. Keep geometry out of saved state. */
@Serializable
internal data class TfrSavedPick(val hits: List<Hit>, val page: Int) {
    @Serializable
    data class Hit(val id: String, val version: String, val shapes: List<Int>)

    fun resolve(rows: List<TfrRow>, now: Long): TfrPick? {
        if (page !in hits.indices) return null
        val matches = hits.map { hit ->
            val row = rows.singleOrNull { it.tfr.notamId == hit.id } ?: return null
            if (row.tfr.selectionVersion != hit.version || hit.shapes.isEmpty()) return null
            val shapes = hit.shapes.map { index ->
                val shape = row.tfr.shapes.getOrNull(index) ?: return null
                if (shape !in row.shapes || row.tfr.schedules(shape).timingAt(now).status == TfrStatus.EXPIRED) {
                    return null
                }
                shape
            }
            TfrHit(row, shapes)
        }
        return TfrPick(matches).also { it.page = page }
    }
}

internal fun TfrPick.save() = TfrSavedPick(matches.map { hit ->
    val notice = hit.row.tfr
    TfrSavedPick.Hit(requireNotNull(notice.notamId), notice.selectionVersion, hit.shapes.map(notice.shapes::indexOf))
}, page)
