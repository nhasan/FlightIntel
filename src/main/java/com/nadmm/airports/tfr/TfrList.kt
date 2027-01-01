/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2025 Nadeem Hasan <nhasan@nadmm.com>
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

import com.nadmm.airports.ActivityBase
import com.nadmm.airports.utils.FormatUtils.formatFeetAgl
import com.nadmm.airports.utils.FormatUtils.formatFeetMsl

class TfrList {
    var fetchTime: Long = Long.MAX_VALUE
    var entries: ArrayList<Tfr> = ArrayList()

    enum class AltitudeType(val description: String) {
        AGL("AGL"),
        MSL("MSL"),
        Unknown("???");

        override fun toString() = description
    }

    /** A vertical limit of a TFR area. */
    class Altitude(val feet: Int, val type: AltitudeType)

    /** Repeating windows use the UTC clock portions of the timestamps,
     * which may span the entire effective period. */
    interface TimedArea {
        val activeTime: Long?
        val expireTime: Long?
        val dailyStart: Long?
        val dailyEnd: Long?
        val invalidTimes: Boolean
        val windows: List<TfrWindow> get() = emptyList()
    }

    /** An explicit schedule from the REST extension. Older responses carry only the area times. */
    class TfrWindow(
        override val activeTime: Long?,
        override val expireTime: Long?,
        override val dailyStart: Long?,
        override val dailyEnd: Long?,
        override val invalidTimes: Boolean,
        val dayCodes: List<String>,
    ) : TimedArea

    /** The merged footprint of an area as a closed polygon in decimal degrees. */
    class TfrShape(
        val latitudes: DoubleArray,
        val longitudes: DoubleArray,
        val minAltitude: Altitude? = null,
        val maxAltitude: Altitude? = null,
        override val activeTime: Long? = null,
        override val expireTime: Long? = null,
        override val dailyStart: Long? = null,
        override val dailyEnd: Long? = null,
        override val invalidTimes: Boolean = false,
        override val windows: List<TfrWindow> = emptyList(),
        internal val area: TfrArea? = null,
    ) : TimedArea {
        internal val areaLabel get() = area?.label
    }

    /** A position given as [bearing] degrees from a navaid, at [distance] NM. */
    class TfrFix(
        val navaid: String?,
        val navaidType: String?,
        val ident: String,
        val bearing: Int,
        val distance: Double
    )

    enum class TfrVertexType { POINT, CIRCLE, ARC_CW, ARC_CCW }

    /**
     * One step in the definition of an area: a point of a polygon, a circle,
     * or the center of an arc that runs on to the next point. [radius] is in
     * NM for circles and arcs.
     */
    class TfrVertex(
        val type: TfrVertexType,
        val latitude: Double,
        val longitude: Double,
        val radius: Double? = null,
        val fix: TfrFix? = null
    )

    /** A shape an area is built from, [excluded] when cut out of the others. */
    class TfrAreaPart(val excluded: Boolean, val vertices: ArrayList<TfrVertex>)

    /** One TFR area as the NOTAM defines it, with its limits and times. */
    class TfrArea(
        val name: String?,
        val minAltitude: Altitude?,
        val maxAltitude: Altitude?,
        override val activeTime: Long?,
        override val expireTime: Long?,
        override val dailyStart: Long?,
        override val dailyEnd: Long?,
        val parts: ArrayList<TfrAreaPart>,
        override val invalidTimes: Boolean = false,
        override val windows: List<TfrWindow> = emptyList(),
        internal val noticeIndex: Int? = null,
    ) : TimedArea {
        // The formatted FAA notice letters multiple areas in order. Keep the raw name for history.
        internal val label: String get() = when {
            noticeIndex == null -> name ?: "Area 1"
            noticeIndex < 26 -> "Area ${'A' + noticeIndex}"
            else -> "Area ${noticeIndex + 1}"
        }
    }

    class Tfr : Comparable<Tfr> {
        var notamId: String? = null
        var name: String? = null
        var city: String? = null
        var state: String? = null
        var facility: String? = null
        var facilityType: String? = null
        var type: String? = null
        var text: String? = null
        var reason: String? = null
        var authority: String? = null
        var facilityName: String? = null
        var replacedNotamId: String? = null
        var replacedReason: String? = null
        var restriction: String? = null
        var instructions: ArrayList<String> = ArrayList()
        var areas: ArrayList<TfrArea> = ArrayList()
        val unmappedWindows = arrayListOf<TfrWindow>()
        var minAltitudeFeet: Int = Int.MAX_VALUE
        var minAltitudeType: AltitudeType = AltitudeType.Unknown
        var maxAltitudeFeet: Int = Int.MAX_VALUE
        var maxAltitudeType: AltitudeType = AltitudeType.Unknown
        var shapes: ArrayList<TfrShape> = ArrayList()
        var createTime: Long = Long.MAX_VALUE
        var modifyTime: Long = Long.MAX_VALUE
        var invalidTimes: Boolean = false
        var activeTime: Long = Long.MAX_VALUE
        var expireTime: Long = Long.MAX_VALUE

        internal var decodedText: String? = null
            private set
        internal var additionalInstructions: List<String> = emptyList()
            private set

        private var searchIndex: String? = null
        internal val searchText: String get() = searchIndex ?: buildSearchText()

        // Parsed notices are immutable after loading. Reuse the comparison made by visit history.
        internal val publishedVersion by lazy { fingerprint() }

        // Area links can change without a change to published times, limits or boundaries.
        // Invalidate old map and card selections without changing the visit comparison.
        internal val selectionVersion by lazy {
            val links = shapes.map { it.area?.let(areas::indexOf) }
            "$publishedVersion:${areas.map { it.noticeIndex }}:$links"
        }

        /** Called once after the parser has populated all published fields. */
        internal fun prepareText() {
            val body = text.noticeText()?.noticeBody(notamId)
            decodedText = body?.decodeNotice()
            additionalInstructions = findAdditionalInstructions(body)
            searchIndex = buildSearchText()
        }

        fun formatAltitudeRange(): String {
            val sb = StringBuilder()
            if (minAltitudeFeet < Int.MAX_VALUE && maxAltitudeFeet < Int.MAX_VALUE && maxAltitudeFeet > 0) {
                if (minAltitudeFeet == 0) {
                    sb.append("Surface")
                } else {
                    sb.append(formatAltitude(minAltitudeFeet, minAltitudeType))
                }
                sb.append(" up to ")
                if (maxAltitudeFeet >= 91000) {
                    sb.append("unlimited")
                } else {
                    sb.append(formatAltitude(maxAltitudeFeet, maxAltitudeType))
                }
            } else if (minAltitudeFeet < Int.MAX_VALUE
                && maxAltitudeFeet == Int.MAX_VALUE
            ) {
                if (minAltitudeFeet == 0) {
                    sb.append("Surface")
                } else {
                    sb.append(formatAltitude(minAltitudeFeet, minAltitudeType))
                }
                sb.append(" and above")
            } else if (minAltitudeFeet == Int.MAX_VALUE
                && maxAltitudeFeet < Int.MAX_VALUE
            ) {
                sb.append(formatAltitude(maxAltitudeFeet, maxAltitudeType))
                sb.append(" and below")
            } else {
                sb.append("Altitude not specified")
            }
            return sb.toString()
        }

        private fun formatAltitude(altitude: Int, type: AltitudeType): String {
            return if (type === AltitudeType.AGL) {
                formatFeetAgl(altitude.toFloat())
            } else {
                formatFeetMsl(altitude.toFloat())
            }
        }

        fun formatTimeRange(context: ActivityBase): String =
            TfrAreaFormat.period(context, activeTime, expireTime)

        fun formatLocation(): String = listOfNotNull(city, state).filter { it.isNotBlank() }.joinToString(", ")

        override fun compareTo(other: Tfr): Int {
            return other.modifyTime.compareTo(modifyTime)
        }
    }
}
