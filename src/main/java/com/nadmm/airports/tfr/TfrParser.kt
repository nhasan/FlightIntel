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

import com.nadmm.airports.tfr.TfrList.Altitude
import com.nadmm.airports.tfr.TfrList.AltitudeType
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrAreaPart
import com.nadmm.airports.tfr.TfrList.TfrFix
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.tfr.TfrList.TfrVertex
import com.nadmm.airports.tfr.TfrList.TfrVertexType
import com.nadmm.airports.tfr.TfrList.TfrWindow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.DateTimeException
import java.time.OffsetDateTime

/** Both the original /tfrs response and the optional schedule extension. */
internal object TfrParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(file: File): TfrList {
        val feed = json.decodeFromString<Feed>(file.readText())
        require(feed.count == feed.tfrs.size)
        // An ambiguous ID cannot safely identify a list row or a restored detail destination.
        val ids = mutableSetOf<String>()
        require(feed.tfrs.all { ids.add(it.notamId.trim()) })
        return TfrList().apply {
            fetchTime = feed.loaded?.let { requireNotNull(timestamp(it)) } ?: file.lastModified()
            feed.tfrs.mapTo(entries) { it.notice() }
            entries.sort()
        }
    }

    @Serializable
    private class Feed(val loaded: String?, val count: Int, val tfrs: List<Notice>)

    @Serializable
    private class Notice(
        val notamId: String,
        val name: String? = null,
        val type: String? = null,
        val city: String? = null,
        val state: String? = null,
        val facility: String? = null,
        val facilityType: String? = null,
        val facilityName: String? = null,
        val created: String? = null,
        val modified: String? = null,
        val active: String? = null,
        val expires: String? = null,
        val minAltitude: Limit? = null,
        val maxAltitude: Limit? = null,
        val reason: String? = null,
        val authority: String? = null,
        val restriction: String? = null,
        val replaced: Replaced? = null,
        val instructions: List<String> = emptyList(),
        val text: String? = null,
        val shapes: List<Area> = emptyList(),
        val areas: List<Area> = emptyList(),
        val schedules: List<Schedule> = emptyList(),
    )

    @Serializable
    private class Replaced(val notamId: String, val reason: String? = null)

    private fun Notice.notice(): Tfr {
        require(notamId.isNotBlank())
        val tfr = Tfr()
        tfr.notamId = notamId.trim()
        tfr.name = name?.trim()
        tfr.type = type?.trim()
        tfr.city = city?.trim()
        tfr.state = state?.trim()
        tfr.facility = facility?.trim()
        tfr.facilityType = facilityType?.trim()
        tfr.facilityName = facilityName?.trim()
        tfr.reason = reason?.trim()
        tfr.authority = authority?.trim()
        tfr.restriction = restriction?.trim()
        tfr.replacedNotamId = replaced?.notamId
        tfr.replacedReason = replaced?.reason
        tfr.text = text?.trim()
        instructions.map(String::trim).filterTo(tfr.instructions) { it.isNotEmpty() }
        tfr.createTime = timestamp(created) ?: Long.MAX_VALUE
        tfr.modifyTime = timestamp(modified)?.takeUnless { it == 0L } ?: tfr.createTime
        val start = timestamp(active)
        val end = timestamp(expires)
        tfr.invalidTimes = active != null && start == null || expires != null && end == null
        tfr.activeTime = start ?: Long.MAX_VALUE
        tfr.expireTime = end ?: Long.MAX_VALUE
        minAltitude?.altitude()?.let {
            tfr.minAltitudeFeet = it.feet
            tfr.minAltitudeType = it.type
        }
        maxAltitude?.altitude()?.let {
            tfr.maxAltitudeFeet = it.feet
            tfr.maxAltitudeType = it.type
        }

        // The references are indexes in the original arrays, before malformed geometry is skipped.
        val areaTimes = arrayOfNulls<List<TfrWindow>>(areas.size)
        val shapeTimes = arrayOfNulls<List<TfrWindow>>(shapes.size)
        // Legacy notices without schedule links can pair one outline per area in feed order.
        val shapeAreas = Array<Int?>(shapes.size) { i ->
            i.takeIf { schedules.isEmpty() && shapes.size == areas.size }
        }
        val allWindows = schedules.flatMap { schedule ->
            val windows = schedule.times()
            schedule.areaIndex?.let {
                require(it in areas.indices && areaTimes[it] == null)
                areaTimes[it] = windows
            }
            for (index in schedule.shapeIndices) {
                require(index in shapes.indices && shapeTimes[index] == null)
                shapeTimes[index] = windows
                shapeAreas[index] = schedule.areaIndex
            }
            windows
        }
        val parsedAreas = areas.mapIndexed { i, a ->
            a.area(areaTimes[i].orEmpty(), i.takeIf { areas.size > 1 })
        }
        parsedAreas.filterNotNullTo(tfr.areas)
        shapes.mapIndexedNotNullTo(tfr.shapes) { i, shape ->
            val area = shapeAreas[i]?.let { parsedAreas[it] }
            shape.shape(shapeTimes[i].orEmpty(), area)
        }
        // A missing or unusable outline must not lose the timing of the notice.
        if (allWindows.isNotEmpty()) {
            val mapped = (tfr.areas + tfr.shapes).flatMapTo(mutableSetOf()) { it.windows }
            allWindows.filterNotTo(tfr.unmappedWindows) { it in mapped }
        }
        tfr.prepareText()
        return tfr
    }

    @Serializable
    private class Schedule(
        val areaIndex: Int? = null,
        val shapeIndices: List<Int> = emptyList(),
        val scheduled: Boolean? = null,
        val dayCodes: List<String> = emptyList(),
        val windows: List<Window> = emptyList(),
    ) {
        fun times(): List<TfrWindow> = windows.ifEmpty { listOf(Window()) }.map { w ->
            val days = w.dayCodes.ifEmpty { dayCodes }
            val missingHours = w.dailyStart == null && w.dailyEnd == null
            val fixed = w.separate == false && (w.active != null || w.expires != null)
            val invalid = missingHours && (w.separate == true ||
                scheduled == true && w.active == null && w.expires == null ||
                days.isNotEmpty() && !(fixed && days.weekdays().size == 7))
            val times = Times(w.active, w.expires, w.dailyStart, w.dailyEnd)
            TfrWindow(times.start, times.end, times.from, times.to, invalid || times.invalid, days)
        }
    }

    @Serializable
    private class Window(
        val active: String? = null,
        val expires: String? = null,
        val dailyStart: String? = null,
        val dailyEnd: String? = null,
        val separate: Boolean? = null,
        val dayCodes: List<String> = emptyList(),
    )

    private fun timestamp(value: String?): Long? = try {
        value?.let { OffsetDateTime.parse(it.trim()).toInstant().toEpochMilli() }
    } catch (_: DateTimeException) {
        null
    }

    private class Times(active: String?, expires: String?, dailyStart: String?, dailyEnd: String?) {
        val start = timestamp(active)
        val end = timestamp(expires)
        val from = timestamp(dailyStart)
        val to = timestamp(dailyEnd)
        val invalid = active != null && start == null || expires != null && end == null ||
            dailyStart != null && from == null || dailyEnd != null && to == null
    }

    @Serializable
    private class Limit(val feet: Int, val reference: String) {
        fun altitude() = when (reference) {
            "AGL" -> Altitude(feet, AltitudeType.AGL)
            "MSL" -> Altitude(feet, AltitudeType.MSL)
            else -> null
        }
    }

    /** The API gives areas and merged shapes the same vertical and time fields. */
    @Serializable
    private class Area(
        val name: String? = null,
        val minAltitude: Limit? = null,
        val maxAltitude: Limit? = null,
        val active: String? = null,
        val expires: String? = null,
        val dailyStart: String? = null,
        val dailyEnd: String? = null,
        val parts: List<Part> = emptyList(),
        val points: List<List<Double>> = emptyList(),
    ) {
        fun shape(windows: List<TfrWindow>, area: TfrArea?): TfrShape? {
            val valid = points.filter { it.size == 2 && validCoordinates(it[0], it[1]) }
            if (valid.size < 3) return null
            val times = Times(active, expires, dailyStart, dailyEnd)
            return TfrShape(
                DoubleArray(valid.size) { valid[it][0] }, DoubleArray(valid.size) { valid[it][1] },
                minAltitude?.altitude(), maxAltitude?.altitude(),
                times.start, times.end, times.from, times.to, times.invalid, windows, area,
            )
        }

        fun area(windows: List<TfrWindow>, noticeIndex: Int?): TfrArea? {
            val valid = parts.mapNotNullTo(arrayListOf()) { part ->
                val vertices = part.vertices.mapNotNullTo(arrayListOf()) { it.vertex() }
                if (vertices.isEmpty()) null else TfrAreaPart(part.op == "SUBTR", vertices)
            }
            if (valid.isEmpty()) return null
            val times = Times(active, expires, dailyStart, dailyEnd)
            return TfrArea(
                name?.trim()?.ifBlank { null }, minAltitude?.altitude(), maxAltitude?.altitude(),
                times.start, times.end, times.from, times.to, valid, times.invalid, windows, noticeIndex,
            )
        }
    }

    @Serializable
    private class Part(val op: String, val vertices: List<Vertex> = emptyList())

    private fun validCoordinates(lat: Double, lon: Double) = lat in -90.0..90.0 && lon in -180.0..180.0

    @Serializable
    private class Vertex(
        val kind: String,
        val lat: Double,
        val lon: Double,
        val radiusNm: Double? = null,
        val direction: String? = null,
        val navaid: String? = null,
        val navaidType: String? = null,
        val ident: String? = null,
        val bearing: Int? = null,
        val distanceNm: Double? = null,
    ) {
        fun vertex(): TfrVertex? {
            if (!validCoordinates(lat, lon)) return null
            val type = when (kind) {
                "POINT" -> TfrVertexType.POINT
                "CIRCLE" -> TfrVertexType.CIRCLE
                "ARC" -> if (direction == "CCW") TfrVertexType.ARC_CCW else TfrVertexType.ARC_CW
                else -> return null
            }
            val fix = if (ident != null && bearing != null && distanceNm != null) {
                TfrFix(navaid, navaidType, ident, bearing, distanceNm)
            } else null
            return TfrVertex(type, lat, lon, radiusNm, fix)
        }
    }
}
