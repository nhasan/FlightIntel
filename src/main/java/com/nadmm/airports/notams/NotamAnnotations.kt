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

import com.nadmm.airports.ui.map.TALL_OBSTACLE_AGL_FT
import com.nadmm.airports.utils.GeoUtils
import java.util.Locale

internal class NotamObstacle(val tall: Boolean, val label: String?)

/** A pair of published heights can be assigned unambiguously only to a lone obstacle. */
internal fun NotamItem.mapObstacle(): NotamObstacle? {
    if (subject != NotamSubject.OBSTACLES) return null
    val heights = if (shapes.singleOrNull() is NotamShape.Point) NotamGeometry.obstacleHeights(text) else null
    val label = heights?.let { [msl, agl] -> String.format(Locale.US, "%,d' (%,d')", msl, agl) }
    return NotamObstacle((heights?.second ?: 0) >= TALL_OBSTACLE_AGL_FT, label)
}

/** A stated distance is measured to the position it follows, even on a multi-point notice. */
internal class NotamMapReferences(
    shapes: List<NotamShape>, airport: NotamReference?, named: NotamReference?, stated: StatedReference?,
) {
    val points: List<NotamReference>
    val distance: NotamDistance?

    init {
        val nearby = airport?.takeIf { NotamGeometry.near(it.position, shapes) }
        val from = named ?: nearby
        val target = if (named != null) stated?.position else NotamGeometry.middle(shapes)
        points = listOfNotNull(from, nearby).distinctBy { it.position }
        distance = if (from == null || target == null) null else {
            val nm = NotamGeometry.distanceNm(from.position, target)
            if (nm >= 0.5) NotamDistance(from.position, target, nm) else null
        }
    }
}

internal class NotamDistance(val from: NotamPosition, val to: NotamPosition, private val nm: Double) {
    val midpoint = NotamPosition(
        (from.latitude + to.latitude) / 2, NotamGeometry.meanLongitude(listOf(from.longitude, to.longitude)),
    )

    fun label(declination: Double): String {
        val heading = GeoUtils.applyDeclination(NotamGeometry.bearing(from, to), declination)
        return String.format(Locale.US, "%.1f NM %s", nm, GeoUtils.getCardinalDirection(heading.toFloat()))
    }
}
