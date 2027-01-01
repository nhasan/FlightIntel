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

import android.location.Location
import com.nadmm.airports.afd.AirportListOrigin
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.GeoUtils.METERS_PER_NAUTICAL_MILE
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal const val TFR_RADIUS_NM = 50
internal const val EARTH_RADIUS_NM = 6_371_008.8 / METERS_PER_NAUTICAL_MILE

internal enum class TfrOrigin { AIRPORT, DEVICE }

/** Only validated catalog coordinates can be used as the center of an airport search. */
internal class TfrAirport(origin: AirportListOrigin.Fixed) {
    val code = origin.code
    val location = Location("airport").apply {
        latitude = origin.latitude
        longitude = origin.longitude
        altitude = origin.altitudeMeters
    }
    val search by lazy { TfrSearch(location) }
}

internal data class NearbyTfr(
    val tfr: Tfr,
    val shapes: List<TfrShape>,
    val distanceNm: Double,
    val bearing: Double,
    val origin: TfrOrigin,
)

/** Distance and direction to the nearest point of the published, merged footprint. */
internal class TfrSearch(
    latitude: Double,
    private val longitude: Double,
    private val declination: Double = 0.0,
) {
    // Both TFR screens use the variation at their origin, once per search.
    constructor(origin: Location) : this(
        origin.latitude, origin.longitude, GeoUtils.getMagneticDeclination(origin).toDouble(),
    )

    private val sinLat = sin(Math.toRadians(latitude))
    private val cosLat = cos(Math.toRadians(latitude))

    companion object {
        fun nationwide(
            entries: List<Tfr>, device: TfrSearch?, now: Long = System.currentTimeMillis(),
        ): List<TfrRow> {
            val rows = entries.filter { it.statusAt(now) != TfrStatus.EXPIRED }.map {
                TfrRow(it, device?.match(it, now, TfrOrigin.DEVICE))
            }
            // The parser already orders notices by most recent modification.
            if (device == null) return rows
            return rows.sortedWith(compareBy<TfrRow> { it.nearby?.distanceNm ?: Double.POSITIVE_INFINITY }
                .thenBy { it.timingAt(now).status })
        }
    }

    fun nearby(entries: List<Tfr>, now: Long = System.currentTimeMillis()): List<NearbyTfr> =
        entries.filter { it.expireTime > now }.mapNotNull { match(it, now, TfrOrigin.AIRPORT) }
            .sortedBy { it.distanceNm }

    private fun match(tfr: Tfr, now: Long, origin: TfrOrigin): NearbyTfr? {
        val matches = tfr.shapes.mapNotNull { shape ->
            if (tfr.schedules(shape).timingAt(now).status == TfrStatus.EXPIRED) return@mapNotNull null
            val point = nearest(shape)
            if (origin == TfrOrigin.AIRPORT && point.distanceNm > TFR_RADIUS_NM + 1e-8) null
            else shape to point
        }
        val closest = matches.minByOrNull { it.second.distanceNm }?.second ?: return null
        val bearing = GeoUtils.applyDeclination(closest.trueBearing, declination)
        return NearbyTfr(tfr, matches.map { it.first }, closest.distanceNm, bearing, origin)
    }

    // Local axes on the unit sphere. Retain the up component to distinguish
    // distant restrictions beyond the horizon from nearby ones.
    private data class Point(val east: Double, val north: Double, val up: Double) {
        val distanceNm = atan2(hypot(east, north), up) * EARTH_RADIUS_NM
        val trueBearing get() = Math.toDegrees(atan2(east, north))
    }

    private fun project(latitude: Double, lon: Double): Point {
        val lat = Math.toRadians(latitude)
        val delta = Math.toRadians(lon - longitude)
        val x = cos(lat) * cos(delta)
        val z = sin(lat)
        return Point(cos(lat) * sin(delta), cosLat * z - sinLat * x, sinLat * z + cosLat * x)
    }

    private fun nearest(shape: TfrShape): Point {
        fun vertex(i: Int) = project(shape.latitudes[i], shape.longitudes[i])
        var a = vertex(shape.latitudes.lastIndex)
        var best = a
        var inside = false
        for (i in shape.latitudes.indices) {
            val b = vertex(i)
            val dx = b.east - a.east
            val dy = b.north - a.north
            // Count crossings of the eastward ray, including the closing edge.
            if ((a.north > 0) != (b.north > 0) && a.east - a.north * dx / dy > 0) {
                inside = !inside
            }
            if (b.distanceNm < best.distanceNm) best = b
            // Project the reference direction onto the great-circle plane.
            // Both weights must be positive for the projection to lie on the minor arc.
            val dot = a.east * b.east + a.north * b.north + a.up * b.up
            val weightA = a.up - dot * b.up
            val weightB = b.up - dot * a.up
            if (weightA > 0 && weightB > 0) {
                val t = weightB / (weightA + weightB)
                val candidate = Point(a.east + t * dx, a.north + t * dy, a.up + t * (b.up - a.up))
                if (candidate.distanceNm < best.distanceNm) best = candidate
            }
            a = b
        }
        // The antipode also projects to the origin in the east/north plane.
        if ((inside && best.up > 0) || best.distanceNm < 1e-8) return Point(0.0, 0.0, 1.0)
        return best
    }
}
