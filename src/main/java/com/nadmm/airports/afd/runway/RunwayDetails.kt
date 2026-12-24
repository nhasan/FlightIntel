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

import com.nadmm.airports.afd.AirportField
import com.nadmm.airports.afd.LandingArea
import com.nadmm.airports.afd.RunwayWind
import com.nadmm.airports.afd.runwayWind
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.utils.WxUtils
import kotlin.math.abs

internal class RunwayDetails(
    val field: AirportField,
    val area: LandingArea,
    val treatment: String?,
    val edgeLights: String?,
    val ends: List<RunwayEnd>,
    val remarks: Map<String, List<String>>,
) : RunwayState {
    fun wind(report: StationReport?, now: Long): RunwayWind? {
        val airport = field.overview.airport
        if (area.helipad || !airport.operational || airport.latitude == null || airport.longitude == null ||
            ends.none { it.heading != null }
        ) return null
        return report?.runwayWind(field.overview.stationId, field.declination, now)
    }
}

internal class RunwayEnd(
    val id: String,
    val heading: Int?,
    val estimated: Boolean,
    val elevation: Float?,
    val traffic: String?,
    val gradient: String?,
    val threshold: Int?,
    val markings: String?,
    val condition: String?,
    val devices: List<String>,
    val aids: ApproachAids,
    val distances: RunwayDistances,
    val obstruction: Obstruction?,
)

internal class ApproachAids(
    val ils: String?,
    val hasIlsDetails: Boolean,
    val indicator: String?,
    val angle: Float?,
    val approachLights: String?,
    val reil: String?,
    val rvr: String?,
    val centerline: String?,
    val touchdown: String?,
)

internal class RunwayDistances(
    val tora: Int?,
    val toda: Int?,
    val asda: Int?,
    val lda: Int?,
    val tch: Int?,
    val tdzElevation: Float?,
    val lahso: Int?,
    val holdShortOf: String?,
) {
    val declared = tora != null || toda != null || asda != null || lda != null
}

internal fun List<RunwayEnd>.distanceHeading() = when {
    any { it.distances.declared } -> "Declared distances"
    any { it.distances.lahso != null } -> "Runway distances and heights"
    else -> "Threshold and touchdown zone"
}

internal class Obstruction(
    private val code: String,
    val height: Int?,
    val distance: Int?,
    private val offsetCode: String?,
    private val lightingCode: String?,
    val slope: Int?,
) {
    val name = DataUtils.decodeControllingObject(code)
    val offset = offsetCode?.let(DataUtils::decodeControllingObjectOffset)
    val lighting = lightingCode?.let(DataUtils::decodeControllingObjectLighted)

    // A remark can also describe a different object, a displaced threshold or an additional hazard.
    // Match the entire statement and keep the original whenever any detail is unaccounted for.
    fun covers(end: String, remark: String): Boolean {
        val text = remark.uppercase().trimEnd('.').replace(thousandsSeparator, "").replace(spaces, " ")
            .removePrefix("RWY $end ").removePrefix("RY $end ").removePrefix("HAS ")
        if (text == code || text == name.uppercase()) return true
        if (slope != null && text in listOf("$slope:1", "APCH RATIO $slope:1", "APCH SLOPE $slope:1")) return true
        val match = description.matchEntire(text) ?: return false
        val [feet, light, obj, range, lateral, side, trailingLight] = match.destructured
        if (obj != code && !(code == "BERM" && obj == "DIKE")) return false
        if (height == null || distance == null || feet.toIntOrNull() != height || range.toIntOrNull() != distance) return false
        if (lateral.isNotEmpty() && "$lateral${side.first()}" != offsetCode) return false
        return (light.isEmpty() && trailingLight.isEmpty()) || lightingCode in setOf("L", "LM", "ML")
    }

    private companion object {
        val thousandsSeparator = Regex("""(?<=\d),(?=\d{3}\b)""")
        val spaces = Regex("""[,\s]+""")
        val description = Regex(
            """\+?(\d+) *(?:FT|') (?:(LGTD|LIGHTED) )?([A-Z]+) (?:AT )?(\d+) *(?:FT|')""" +
                """(?: (?:FM|FROM) (?:RY END|RWY END|EOR))?""" +
                """(?: (\d+) *(?:FT|') (L|R|LEFT|RIGHT)(?: OF CNTRLN)?)?(?: (?:OBSTN )?(LGTD|LIGHTED))?""",
        )
    }
}

internal fun Int.feet() = FormatUtils.formatFeet(toFloat())
internal fun Int.headingText() = FormatUtils.formatDegrees(if (this == 0) 360 else this)

internal class ComparisonRow(
    val label: String, val values: List<String?>, val ils: Boolean = false,
)

/** All cards keep the published end order, even when only the second end has a value. */
internal class EndTable(val ends: List<RunwayEnd>) {
    private val readings = mutableListOf<ComparisonRow>()
    val rows: List<ComparisonRow> get() = readings

    fun row(label: String, ils: Boolean = false, value: RunwayEnd.() -> String?) {
        val values = ends.map(value)
        if (values.any { it != null }) readings.add(ComparisonRow(label, values, ils))
    }
}

internal fun List<RunwayEnd>.endTable() = EndTable(this).apply {
    row("Magnetic heading") { heading?.let { it.headingText() + if (estimated) " (est.)" else "" } }
    row("Elevation MSL") { elevation?.let(FormatUtils::formatFeet) }
    row("Traffic pattern") { traffic }
    row("Gradient") { gradient }
    row("Displaced threshold") { threshold?.feet() }
    row("Markings") { markings }
    row("Condition") { condition }
    row("Arresting device") { devices.takeIf { it.isNotEmpty() }?.joinToString("\n") }
}

internal fun List<RunwayEnd>.aidsTable() = EndTable(this).apply {
    row("Landing system", ils = true) { aids.ils }
    row("Visual glide slope") { aids.indicator }
    row("Glide angle") { aids.angle?.let(FormatUtils::formatDegrees) }
    row("Approach lights") { aids.approachLights }
    row("REIL") { aids.reil }
    row("RVR equipment") { aids.rvr }
    row("Centerline lights") { aids.centerline }
    row("Touchdown lights") { aids.touchdown }
}

internal fun List<RunwayEnd>.distancesTable() = EndTable(this).apply {
    row("TORA") { distances.tora?.feet() }
    row("TODA") { distances.toda?.feet() }
    row("ASDA") { distances.asda?.feet() }
    row("LDA") { distances.lda?.feet() }
    row("TCH") { distances.tch?.feet() }
    row("TDZ elevation MSL") { distances.tdzElevation?.let(FormatUtils::formatFeet) }
    row("LAHSO") {
        distances.lahso?.let { it.feet() + (distances.holdShortOf?.let { id -> " to $id" } ?: "") }
    }
}

internal fun List<RunwayEnd>.approachDescriptions() = mapNotNull { end ->
    val code = end.aids.approachLights ?: return@mapNotNull null
    DataUtils.getApproachLightSystemDescription(code).takeIf { it.isNotBlank() }?.let { "$code · $it" }
}.distinct()

internal fun RunwayWind.components(ends: List<RunwayEnd>): EndTable {
    val knots = speed.toDouble()
    val direction = magneticDirection.toDouble()
    fun RunwayEnd.headwind() = heading?.let { WxUtils.getHeadWindComponent(knots, direction, it.toDouble()) }
    return EndTable(ends).apply {
        row("Headwind") { headwind()?.takeIf { it >= 0 }?.let { "$it kt" } }
        row("Tailwind") { headwind()?.takeIf { it < 0 }?.let { "${-it} kt" } }
        row("Crosswind") {
            heading?.let {
                val cross = WxUtils.getCrossWindComponent(knots, direction, it.toDouble())
                when {
                    cross == 0 -> "0 kt"
                    cross > 0 -> "$cross kt right"
                    else -> "${abs(cross)} kt left"
                }
            }
        }
        row("Gust factor") { if (heading == null) null else gustFactor?.let { "$it kt" } }
    }
}
