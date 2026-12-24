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

import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.utils.ClassBUtils
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.GeoUtils
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class AirportFact(val label: String, val value: String, val note: String = "")

internal sealed interface AirportDestination {
    data class Supplement(val cycle: String, val page: String) : AirportDestination
    data class Chart(val title: String, val url: String) : AirportDestination
    data class ClassB(val faa: String) : AirportDestination
}

internal enum class AirportDetailPage : AirportDestination {
    PROCEDURES, AIRPORTS, FSS, NAVAIDS, OBSTACLES, SERVICES, OWNERSHIP, AIRCRAFT_OPS, REMARKS, ATTENDANCE,
    ALMANAC, SETTINGS,
}

internal data class AirportLink(val title: String, val destination: AirportDestination?, val note: String = "")

internal val nearbyFacilities = listOf(
    AirportLink("Airports", AirportDetailPage.AIRPORTS),
    AirportLink("FSS outlets", AirportDetailPage.FSS),
    AirportLink("Navaids", AirportDetailPage.NAVAIDS),
    AirportLink("Obstacles", AirportDetailPage.OBSTACLES),
)

internal val otherAirportDetails = listOf(
    AirportLink("Ownership and contact", AirportDetailPage.OWNERSHIP),
    AirportLink("Aircraft operations", AirportDetailPage.AIRCRAFT_OPS),
    AirportLink("Additional remarks", AirportDetailPage.REMARKS),
    AirportLink("Attendance", AirportDetailPage.ATTENDANCE),
    AirportLink("Sunrise and sunset", AirportDetailPage.ALMANAC),
)

/** Keep unavailable publications visible, without a misleading tap target. */
internal fun AirportListDataModel.publications(
    cycle: String?, page: String?, hasProcedures: Boolean, sectional: String, classBAirports: List<String>,
): List<AirportLink> = buildList {
    add(when {
        cycle.isNullOrBlank() -> AirportLink("Chart Supplement", null, "Data not installed")
        page.isNullOrBlank() -> AirportLink("Chart Supplement", null, "No page for this airport")
        else -> AirportLink("Chart Supplement", AirportDestination.Supplement(cycle, page))
    })
    if (hasProcedures) {
        add(AirportLink("Instrument procedures", AirportDetailPage.PROCEDURES))
    } else {
        add(AirportLink("Instrument procedures", null, "None available"))
    }

    if (latitude != null && longitude != null) {
        fun chart(type: String, title: String, label: String = title) {
            val url = "https://vfrmap.com/?type=$type&lat=$latitude&lon=$longitude&zoom=10"
            add(AirportLink(label, AirportDestination.Chart(title, url)))
        }
        val name = if (sectional.isBlank()) "Sectional" else "$sectional Sectional"
        chart("vfrc", name, "$name VFR")
        chart("ifrlc", "Low-altitude IFR")
        chart("ehc", "High-altitude IFR")
    } else {
        add(AirportLink("Sectional chart", null, sectional.ifBlank { "Not listed" }))
    }

    // Airports sharing a Class B area point to the same graphic. Keep the closest one.
    val seen = mutableSetOf<String>()
    for (faa in classBAirports) {
        val name = ClassBUtils.getClassBName(faa) ?: continue
        if (seen.add(name)) add(AirportLink("$name Class B airspace", AirportDestination.ClassB(faa)))
    }
}

internal fun AirportListDataModel.operationFacts(
    timeZone: String?, airspace: AirportFact?, radar: String, declination: Float, text: (String) -> String,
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
    val variation = if (direction.isNotBlank() && degrees != null) {
        val year = text(Airports.MAGNETIC_VARIATION_YEAR)
        "$degrees° $direction" + if (year.isBlank()) "" else " ($year)"
    } else {
        val actual = declination.roundToInt()
        "${abs(actual)}° ${if (actual >= 0) "W" else "E"} (actual)"
    }
    fact("Magnetic variation", variation)
    flag("International entry", Airports.INTL_ENTRY_AIRPORT)
    flag("Customs landing rights", Airports.CUSTOMS_LANDING_RIGHTS_AIRPORT)
    flag("Civil/military joint use", Airports.CIVIL_MILITARY_JOINT_USE)
    flag("Military landing rights", Airports.MILITARY_LANDING_RIGHTS)
    flag("Medical use", Airports.MEDICAL_USE)
}

internal fun AirportListDataModel.serviceFacts(text: (String) -> String) = listOf(
    AirportFact("Fuel available", DataUtils.decodeFuelTypes(fuel).ifBlank { "None listed" }),
    AirportFact("Airframe repair", text(Airports.AIRFRAME_REPAIR_SERVICE).ifBlank { "None listed" }),
    AirportFact("Power plant repair", text(Airports.POWER_PLANT_REPAIR_SERVICE).ifBlank { "None listed" }),
)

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
