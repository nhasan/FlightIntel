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
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.utils.GeoUtils.METERS_PER_NAUTICAL_MILE
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal const val TFR_RADIUS_NM = 50
internal const val EARTH_RADIUS_NM = 6_371_008.8 / METERS_PER_NAUTICAL_MILE

internal data class NearbyTfr(
    val tfr: Tfr,
    val shapes: List<TfrShape>,
    val distanceNm: Double,
    val bearing: Double,
)

/** Distance and direction to the nearest point of the published, merged footprint. */
internal class TfrSearch(latitude: Double, private val longitude: Double) {
    private val sinLat = sin(Math.toRadians(latitude))
    private val cosLat = cos(Math.toRadians(latitude))

    fun nearby(entries: List<Tfr>, now: Long = System.currentTimeMillis()): List<NearbyTfr> =
        entries.mapNotNull { tfr ->
            if (tfr.expireTime <= now) return@mapNotNull null
            val matches = tfr.shapes.mapNotNull { shape ->
                if ((shape.expireTime ?: Long.MAX_VALUE) <= now) null
                else nearest(shape)?.let { shape to it }
            }
            val closest = matches.minByOrNull { it.second.distanceNm }?.second ?: return@mapNotNull null
            NearbyTfr(tfr, matches.map { it.first }, closest.distanceNm, closest.bearing)
        }.sortedBy { it.distanceNm }

    private data class Point(val east: Double, val north: Double) {
        val squaredRadius get() = east * east + north * north
        val distanceNm get() = atan(hypot(east, north)) * EARTH_RADIUS_NM
        val bearing get() = (Math.toDegrees(atan2(east, north)) + 360) % 360
    }

    // Gnomonic projection centered on the airport. Great-circle edges are straight,
    // and distance from the origin increases monotonically with angular distance.
    private fun project(latitude: Double, lon: Double): Point? {
        val lat = Math.toRadians(latitude)
        val delta = Math.toRadians(lon - longitude)
        val x = cos(lat) * cos(delta)
        val z = sin(lat)
        val depth = sinLat * z + cosLat * x
        if (depth <= 0) return null // Beyond the local hemisphere
        return Point(cos(lat) * sin(delta) / depth, (cosLat * z - sinLat * x) / depth)
    }

    private fun nearest(shape: TfrShape): Point? {
        fun vertex(i: Int) = project(shape.latitudes[i], shape.longitudes[i])
        var a = vertex(shape.latitudes.lastIndex) ?: return null
        var best = a
        var inside = false
        for (i in shape.latitudes.indices) {
            val b = vertex(i) ?: return null
            val dx = b.east - a.east
            val dy = b.north - a.north
            // Count crossings of the eastward ray, including the closing edge.
            if ((a.north > 0) != (b.north > 0) && a.east - a.north * dx / dy > 0) {
                inside = !inside
            }
            val lengthSquared = dx * dx + dy * dy
            if (lengthSquared > 0) {
                val t = (-(a.east * dx + a.north * dy) / lengthSquared).coerceIn(0.0, 1.0)
                val candidate = Point(a.east + t * dx, a.north + t * dy)
                if (candidate.squaredRadius < best.squaredRadius) best = candidate
            }
            a = b
        }
        if (inside || best.distanceNm < 1e-8) return Point(0.0, 0.0)
        return best.takeIf { it.distanceNm <= TFR_RADIUS_NM + 1e-8 }
    }
}
