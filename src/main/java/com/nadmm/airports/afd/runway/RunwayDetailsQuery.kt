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

package com.nadmm.airports.afd.runway

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.nadmm.airports.afd.AirportField
import com.nadmm.airports.afd.LandingArea
import com.nadmm.airports.afd.ils.ILS_MATCH
import com.nadmm.airports.afd.runwayHeading
import com.nadmm.airports.afd.runwayRemarkTarget
import com.nadmm.airports.data.DatabaseManager.Ars
import com.nadmm.airports.data.DatabaseManager.Ils1
import com.nadmm.airports.data.DatabaseManager.Remarks
import com.nadmm.airports.data.DatabaseManager.Runways
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils

private fun Cursor.text(name: String) = getString(getColumnIndexOrThrow(name))?.trim()?.ifEmpty { null }

internal fun SQLiteDatabase.runwayDetails(field: AirportField, id: String): RunwayDetails? {
    val overview = field.overview
    val site = overview.airport.siteNumber
    val area = overview.runways.find { it.id == id } ?: overview.helipads.find { it.id == id } ?: return null
    val devices = if (area.helipad) emptyMap() else arrestingDevices(site, id)
    val notes = runwayRemarks(site)
    return query(
        Runways.TABLE_NAME, null, "${Runways.SITE_NUMBER} = ? AND ${Runways.RUNWAY_ID} = ?",
        arrayOf(site, id), null, null, null,
    ).use { row ->
        if (!row.moveToFirst()) return@use null
        val ends = runwayEnds(area, field.declination, devices, row::text) { end, type ->
            query(
                Ils1.TABLE_NAME, arrayOf(Ils1.RUNWAY_ID),
                ILS_MATCH,
                arrayOf(site, end, type), null, null, null,
            ).use { it.moveToFirst() }
        }
        RunwayDetails(
            field, area,
            row.text(Runways.SURFACE_TREATMENT)?.let(DataUtils::decodeSurfaceTreatment),
            row.text(Runways.EDGE_LIGHTS_INTENSITY)?.let(DataUtils::decodeRunwayEdgeLights),
            ends, groupRemarks(area, ends, notes),
        )
    }
}

/** Read both ends together. A runway may have multiple devices at either end. */
private fun SQLiteDatabase.arrestingDevices(site: String, id: String) = query(
    Ars.TABLE_NAME, arrayOf(Ars.RUNWAY_END_ID, Ars.ARRESTING_DEVICE),
    "${Ars.SITE_NUMBER} = ? AND ${Ars.RUNWAY_ID} = ?", arrayOf(site, id), null, null, null,
).use { cursor ->
    buildList {
        while (cursor.moveToNext()) {
            val end = cursor.text(Ars.RUNWAY_END_ID) ?: continue
            val device = cursor.text(Ars.ARRESTING_DEVICE) ?: continue
            add(end to device)
        }
    }.distinct().groupBy({ it.first }, { it.second })
}

private fun SQLiteDatabase.runwayRemarks(site: String) = query(
    Remarks.TABLE_NAME, arrayOf(Remarks.REMARK_NAME, Remarks.REMARK_TEXT),
    "${Remarks.SITE_NUMBER} = ? AND (${Remarks.REMARK_NAME} GLOB 'A[2-6]*-*' OR ${Remarks.REMARK_NAME} LIKE 'A81%')",
    arrayOf(site), null, null, "_id",
).use { cursor ->
    buildList {
        while (cursor.moveToNext()) {
            val code = cursor.text(Remarks.REMARK_NAME) ?: continue
            val text = cursor.text(Remarks.REMARK_TEXT) ?: continue
            add(code to text)
        }
    }
}

internal fun groupRemarks(
    area: LandingArea, ends: List<RunwayEnd>, notes: List<Pair<String, String>>,
): Map<String, List<String>> {
    val ids = (listOf(area.id) + ends.map { it.id }).distinct()
    val byTarget = notes.groupBy { runwayRemarkTarget(it.first) }
    return buildMap {
        for (id in ids) {
            val obstruction = if (area.helipad) null else ends.find { it.id == id }?.obstruction
            val texts = byTarget[id].orEmpty().mapNotNull { [code, text] ->
                if (obstruction != null && code.substringBefore('-') in "A52".."A58" &&
                    obstruction.covers(id, text)
                ) return@mapNotNull null
                text
            }.distinct()
            if (texts.isNotEmpty()) put(if (area.helipad) "Helipad $id" else "Runway $id", texts)
        }
        val lights = notes.filter { it.first.startsWith("A81") }.map { it.second }.distinct()
        if (lights.isNotEmpty()) put("Airport lighting", lights)
    }
}

/** FAA columns have identical suffixes under BASE_END_ and RECIPROCAL_END_. */
internal fun runwayEnds(
    area: LandingArea, declination: Float, devices: Map<String, List<String>>, read: (String) -> String?,
    hasIls: (String, String) -> Boolean = { _, _ -> false },
): List<RunwayEnd> {
    fun end(id: String, base: Boolean): RunwayEnd {
        val prefix = if (base) "BASE_END_" else "RECIPROCAL_END_"
        fun text(key: String) = read(prefix + key)?.takeIf(String::isNotBlank)
        fun number(key: String) = text(key)?.toIntOrNull()?.takeIf { it > 0 }
        fun decimal(key: String) = text(key)?.toFloatOrNull()?.takeIf(Float::isFinite)
        fun choice(key: String, yes: String = "Yes", no: String = "No") = when (text(key)) {
            "Y" -> yes
            "N" -> no
            else -> null
        }

        val own = number("HEADING") ?: 0
        val opposite = read(if (base) Runways.RECIPROCAL_END_HEADING else Runways.BASE_END_HEADING)?.toIntOrNull() ?: 0
        val gradient = decimal("GRADIENT")?.let { value ->
            val direction = text("GRADIENT_DIRECTION")
            listOfNotNull("${FormatUtils.formatNumber(value)}%", direction).joinToString(" ")
        }
        val obstruction = text("CONTROLLING_OBJECT")?.let { name ->
            Obstruction(
                name, number("CONTROLLING_OBJECT_HEIGHT"),
                text("CONTROLLING_OBJECT_DISTANCE")?.toIntOrNull()?.takeIf { it >= 0 },
                text("CONTROLLING_OBJECT_OFFSET"), text("CONTROLLING_OBJECT_LIGHTED"),
                number("CONTROLLING_OBJECT_SLOPE"),
            )
        }
        val ils = text("ILS_TYPE")
        return RunwayEnd(
            id = id,
            heading = runwayHeading(id, own, opposite, declination),
            estimated = own !in 1..360 && opposite !in 1..360,
            elevation = decimal("RUNWAY_ELEVATION"),
            traffic = choice("RIGHT_TRAFFIC", "Right", "Left"),
            gradient = gradient,
            threshold = number("DISPLACED_THRESHOLD_LENGTH"),
            markings = text("MARKING_TYPE")?.let(DataUtils::decodeRunwayMarking),
            condition = text("MARKING_CONDITION")?.let(DataUtils::decodeRunwayMarkingCondition),
            devices = devices[id].orEmpty(),
            aids = ApproachAids(
                ils, ils != null && hasIls(id, ils), text("VISUAL_GLIDE_SLOPE")?.let(DataUtils::decodeGlideSlope),
                decimal("GLIDE_ANGLE")?.takeIf { it > 0f }, text("APCH_LIGHT_SYSTEM"),
                choice("REIL_AVAILABLE"), text("RVR_LOCATIONS")?.let(DataUtils::decodeRVRLocations),
                choice("CENTERLINE_LIGHTS_AVAILABLE"), choice("TOUCHDOWN_LIGHTS_AVAILABLE"),
            ),
            distances = RunwayDistances(
                number("TORA"), number("TODA"), number("ASDA"), number("LDA"),
                number("THRESHOLD_CROSSING_HEIGHT"), decimal("TDZ_ELEVATION"),
                number("LAHSO_DISTANCE"), text("LAHSO_RUNWAY"),
            ),
            obstruction = obstruction,
        )
    }

    if (area.helipad) return listOf(end(area.id, true))
    return buildList {
        if (area.base.isNotBlank()) add(end(area.base, true))
        if (area.reciprocal.isNotBlank()) add(end(area.reciprocal, false))
    }
}
