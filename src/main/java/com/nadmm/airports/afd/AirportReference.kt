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

package com.nadmm.airports.afd

import com.nadmm.airports.aeronav.ProcedureAvailability
import com.nadmm.airports.afd.chart.sectionalChart
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.GeoUtils
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

internal data class AirportFact(val label: String, val value: String, val note: String = "")

internal sealed interface AirportDestination {
    @Serializable
    data class Navaid(val rowId: Long, val ident: String, val type: String, val name: String) : AirportDestination
}

internal enum class AirportDetailPage : AirportDestination {
    PROCEDURES, CHARTS, AIRPORTS, NAVAIDS, OBSTACLES, FREQUENCIES, CONTACTS, SETTINGS, DOWNLOADS,
}

internal data class AirportLink(val title: String, val destination: AirportDestination?, val note: String = "")

internal val nearbyFacilities = listOf(
    AirportLink("Airports", AirportDetailPage.AIRPORTS),
    AirportLink("Navaids", AirportDetailPage.NAVAIDS),
    AirportLink("Obstacles", AirportDetailPage.OBSTACLES),
)

/** Keep unavailable publications visible, without a misleading tap target. */
internal fun AirportListDataModel.chartLinks(
    procedures: ProcedureAvailability?, sectional: String,
): List<AirportLink> = buildList {
    val title = "Instrument procedures"
    add(when (procedures) {
        null -> AirportLink(title, null, "Checking availability…")
        ProcedureAvailability.LISTED -> AirportLink(title, AirportDetailPage.PROCEDURES)
        ProcedureAvailability.NONE -> AirportLink(title, null, "None available")
        ProcedureAvailability.MISSING -> AirportLink(title, AirportDetailPage.DOWNLOADS, "Database unavailable · Downloads")
        ProcedureAvailability.UNREADABLE -> AirportLink(title, AirportDetailPage.PROCEDURES, "Catalog unreadable · Retry")
    })

    val charts = AirportDetailPage.CHARTS.takeIf { sectionalChart() != null }
    val note = buildList {
        if (sectional.isNotBlank()) add("$sectional Sectional")
        if (charts == null) add("Airport coordinates unavailable")
    }.joinToString(" · ")
    add(AirportLink("VFR & IFR charts", charts, note))
}

internal fun AirportListDataModel.operationFacts(
    timeZone: String?, airspace: AirportFact?, radar: String, declination: Float?, text: (String) -> String,
): List<AirportFact> = buildList {
    fun fact(label: String, value: String) {
        if (value.isNotBlank()) add(AirportFact(label, value))
    }
    fun flag(label: String, column: String) {
        if (text(column) == "Y") fact(label, "Yes")
    }

    fact("Use", when (use) {
        "PU" -> "Public"
        "PR" -> "Private"
        else -> "Unknown"
    })
    text(Airports.DISTANCE_FROM_CITY_NM).toFloatOrNull()?.let { distance ->
        val direction = text(Airports.DIRECTION_FROM_CITY)
        fact("From city center", "${FormatUtils.formatNauticalMiles(distance)} $direction".trim())
    }
    fact("FAA code", faa)
    fact("Local time zone", timeZone.orEmpty())
    fact("Activation date", text(Airports.ACTIVATION_DATE))
    if (airspace != null) add(airspace)
    fact("Control tower", if (tower == "Y") "Yes" else "No")
    fact("Tower radar", radar)
    fact("Wind indicator", DataUtils.decodeWindIndicator(text(Airports.WIND_INDICATOR)))
    fact("Segmented circle", if (text(Airports.SEGMENTED_CIRCLE) == "Y") "Yes" else "No")
    fact("Beacon", DataUtils.decodeBeacon(text(Airports.BEACON_COLOR)))
    fact("Airport lighting", lightingSchedule)
    fact("Beacon lighting", text(Airports.BEACON_LIGHTING_SCHEDULE))
    fact("Landing fee", if (text(Airports.LANDING_FEE) == "Y") "Yes" else "No")

    val direction = text(Airports.MAGNETIC_VARIATION_DIRECTION)
    val degrees = text(Airports.MAGNETIC_VARIATION_DEGREES).toIntOrNull()
    if (direction.isNotBlank() && degrees != null) {
        val year = text(Airports.MAGNETIC_VARIATION_YEAR)
        fact("Magnetic variation", "$degrees° $direction" + if (year.isBlank()) "" else " ($year)")
    } else if (declination != null) {
        val actual = declination.roundToInt()
        fact("Magnetic variation", "${abs(actual)}° ${if (actual >= 0) "W" else "E"} (actual)")
    }
    flag("International entry", Airports.INTL_ENTRY_AIRPORT)
    flag("Customs landing rights", Airports.CUSTOMS_LANDING_RIGHTS_AIRPORT)
    flag("Civil/military joint use", Airports.CIVIL_MILITARY_JOINT_USE)
    flag("Military landing rights", Airports.MILITARY_LANDING_RIGHTS)
    flag("Medical use", Airports.MEDICAL_USE)
}

internal sealed interface AirportHome {
    data object Unset : AirportHome
    data object Here : AirportHome
    data class Missing(val code: String) : AirportHome
    data class NoPosition(val code: String) : AirportHome
    data class Route(val facts: List<AirportFact>) : AirportHome
}

/** Use the shorter angle across north when deciding if the final bearing is worth showing. */
internal fun homeRoute(
    code: String, meters: Float, initialTrue: Float, finalTrue: Float,
    homeDeclination: Float, airportDeclination: Float,
): AirportHome.Route {
    val position = AirportPosition.fromMeters(meters, initialTrue, homeDeclination)
    val initial = position.bearing.roundToInt().mod(360)
    val final = (finalTrue + airportDeclination).roundToInt().mod(360)
    val distance = position.distance.roundToInt().toFloat()
    val direction = GeoUtils.getCardinalDirection(initial.toFloat())
    return AirportHome.Route(buildList {
        add(AirportFact("Distance from $code", "${FormatUtils.formatNauticalMiles(distance)} $direction"))
        add(AirportFact("Initial bearing", "${FormatUtils.formatDegrees(initial)} M"))
        val change = abs(final - initial)
        if (minOf(change, 360 - change) >= 10) {
            add(AirportFact("Final bearing", "${FormatUtils.formatDegrees(final)} M"))
        }
    })
}
