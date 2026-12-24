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

import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.utils.WxUtils
import com.nadmm.airports.wx.utils.isStaleObservation
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

internal data class AirportFrequency(
    val service: String, val value: String, val assignments: List<RadioAssignment> = emptyList(),
) {
    val title = when (service) {
        "TWR" -> "Tower"
        "GND" -> "Ground"
        else -> service
    }
}

/** Show both CTAF and UNICOM, including at towered fields. */
internal fun AirportListDataModel.overviewFrequencies() = buildList {
    fun addService(service: String, frequency: String?) {
        if (frequency == null) return
        val assignments = channels?.assignments?.get(service).orEmpty()
        val value = if (assignments.isEmpty()) frequency else "${assignments.size} freqs"
        add(AirportFrequency(service, value, assignments))
    }
    if (tower == "Y") {
        addService("TWR", channels?.tower)
        addService("GND", channels?.ground)
        addService("ATIS", channels?.atis)
    }
    if (ctaf.isNotBlank()) add(AirportFrequency("CTAF", ctaf))
    if (unicom.isNotBlank()) add(AirportFrequency("UNICOM", unicom))
    if (tower != "Y") addService("ATIS", channels?.atis)
}

private val faaDate = DateTimeFormatter.ofPattern("MM/dd/uuuu", Locale.US)

private val cycleLength = Duration.ofDays(28).toMillis()

internal fun airportCycleEnd(effectiveDate: String): Long? = try {
    LocalDate.parse(effectiveDate, faaDate).atTime(9, 1).toInstant(ZoneOffset.UTC).toEpochMilli() + cycleLength
} catch (_: DateTimeParseException) {
    null
}

internal data class AirportOverview(
    val airport: AirportListDataModel,
    val patternAgl: Int?,
    val cycleEnd: Long?,
    val runways: List<LandingArea>,
    val helipads: List<LandingArea>,
) {
    val cycleStart = cycleEnd?.minus(cycleLength)
    val toolbarSubtitle = listOf(airport.code, airport.name).filter(String::isNotBlank).joinToString(" · ")
    val location = listOf(airport.location, DataUtils.decodeLandingFacilityType(airport.siteNumber))
        .filter { it.isNotBlank() && it != "Airport" }.joinToString(" · ")
    val description = buildList {
        add(when (airport.use) {
            "PU" -> "Public"
            "PR" -> "Private"
            else -> "Use unknown"
        })
        when (airport.tower) {
            "Y" -> add("Towered")
            "N" -> add("Non-towered")
        }
        if (airport.operational) add("Operational")
    }.joinToString(" · ")
    val elevation = airport.elevation?.let(FormatUtils::formatFeetMsl)
    private val publishedPattern = patternAgl?.takeIf { it > 0 }
    val estimated = publishedPattern == null
    val pattern = airport.elevation?.let { FormatUtils.formatFeetMsl(it + (publishedPattern ?: 1000)) }
    val frequencies = airport.overviewFrequencies()
    // A suggestion can supply just the site number. Resolve the code from the airport record.
    val stationId = airport.icao ?: "K${airport.faa}"
    val datis = stationId.takeIf(DataUtils::isDatisAvailable)
    val mapUri = if (airport.latitude != null && airport.longitude != null) {
        "geo:${airport.latitude},${airport.longitude}?z=16"
    } else null
}

internal data class LandingArea(
    val id: String,
    val length: Int,
    val width: Int,
    val surface: String,
    val base: String,
    val reciprocal: String,
    val rightTraffic: List<String>,
    val magneticHeading: Int?,
) {
    val helipad = id.startsWith('H', ignoreCase = true)
    val dimensions = if (width > 0) {
        "${FormatUtils.formatNumber(length.toFloat())} × ${FormatUtils.formatFeet(width.toFloat())}"
    } else FormatUtils.formatFeet(length.toFloat())
    val traffic = rightTraffic.takeUnless { helipad || it.isEmpty() }?.joinToString(", ", prefix = "RP ")
}

/** Prefer a published true heading from either end. The runway number is already magnetic. */
internal fun runwayHeading(id: String, base: Int, reciprocal: Int, declination: Float): Int? = when {
    id.startsWith('H', ignoreCase = true) -> null
    base in 1..360 -> GeoUtils.applyDeclination(base, declination)
    reciprocal in 1..360 -> GeoUtils.applyDeclination(reciprocal + 180, declination)
    else -> DataUtils.getRunwayHeading(id).takeIf { it in 1..360 }
}

internal data class RunwayWind(
    val station: String,
    val observedAt: Long,
    val magneticDirection: Int,
    val speed: Int,
    val gust: Int?,
) {
    fun current(now: Long) = observedAt in 1..now && !isStaleObservation(observedAt, now)

    /** Preserve the existing headwind end and half-gust-spread calculation. */
    fun summary(runway: LandingArea): String? {
        if (runway.helipad) return null
        var heading = runway.magneticHeading ?: return null
        val direction = magneticDirection.toDouble()
        val knots = speed.toDouble()
        val tailwind = WxUtils.getHeadWindComponent(knots, direction, heading.toDouble()) < 0
        val end = if (tailwind) runway.reciprocal else runway.base
        if (end.isBlank()) return null
        if (tailwind) heading = (heading + 180) % 360
        val crosswind = WxUtils.getCrossWindComponent(knots, direction, heading.toDouble())
        return buildString {
            append("Rwy $end · ")
            if (crosswind == 0) append("No crosswind")
            else {
                append(abs(crosswind))
                append(if (crosswind > 0) " kt right crosswind" else " kt left crosswind")
            }
            if (gust != null && gust > speed) {
                val factor = round((gust - speed) / 2.0).toInt()
                append(" · $factor kt gust factor")
            }
        }
    }
}

/** Only a current observation from the field itself can supply runway winds. */
internal fun StationReport.runwayWind(airportStation: String, declination: Float, now: Long): RunwayWind? =
    if (status == ReportStatus.AVAILABLE) metar?.runwayWind(airportStation, declination)?.takeIf { it.current(now) }
    else null

internal fun Metar.runwayWind(airportStation: String, declination: Float): RunwayWind? {
    if (stationId != airportStation || !isValid || !WxUtils.isWindAvailable(this)) return null
    return RunwayWind(
        airportStation, observationTime, GeoUtils.applyDeclination(windDirDegrees, declination),
        windSpeedKnots, windGustKnots.takeIf { it < Int.MAX_VALUE },
    )
}

/** Keep the airport-relative position, sensor type and radio together in the compact preview. */
internal fun WeatherStation.airportSubtitle(airportStation: String): String {
    val position = when {
        id == airportStation || distance == 0f -> "On-site"
        distance != null && bearing != null ->
            "${FormatUtils.formatNauticalMiles(distance)} ${GeoUtils.getCardinalDirection(bearing)}".replace(' ', '\u00a0')
        else -> ""
    }
    return listOf(sensor, position, frequency).filter(String::isNotBlank).joinToString("\u00a0· ")
}
