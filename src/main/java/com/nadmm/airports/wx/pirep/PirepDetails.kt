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

package com.nadmm.airports.wx.pirep

import com.nadmm.airports.utils.AircraftTypeDesignators
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.wx.utils.ReportField
import com.nadmm.airports.wx.utils.reported
import com.nadmm.airports.wx.utils.weatherFields
import com.nadmm.airports.wx.utils.windField
import java.util.Locale

private const val METERS_PER_STATUTE_MILE = 1609.344
private val bulletin = Regex("""(?:^|\s)(?:([A-Z0-9]{3,4})\s+)?(UUA|UA)\s*$""")
private val remarkStart = Regex("""/RM\s*""")
private val phase = Regex("""\b(DURC|DURD)\b""")
private val flightLevel = Regex("""/FL\s*([^/]+)""")
private val levelRange = Regex("""(\d{3})\s*-\s*(\d{3})""")
private val agl = Regex("""\b(\d+)\s*(?:FT|')?\s*AGL\b""")
private val fractionalVisibility = Regex("""/WX\s*FV\s*(\d+\s+)?(\d+)/(\d+)\s*SM\b""")

internal data class PirepPosition(val meters: Float, val trueBearing: Float) {
    val withinRadius get() = meters <= (PIREP_RADIUS_SM * METERS_PER_STATUTE_MILE).toFloat()

    fun display(declination: Float): String {
        val nm = meters / GeoUtils.METERS_PER_NAUTICAL_MILE
        if (nm < 0.05f) return "Over station"
        val direction = GeoUtils.getCardinalDirection((trueBearing + declination + 360f) % 360f)
        return "${FormatUtils.formatNauticalMiles(nm)} $direction"
    }
}

/** Use the unrounded distance for inclusion. A location flagged by the source has no reliable bearing. */
internal fun Pirep.details(
    declination: Float, position: (Double, Double) -> PirepPosition?,
): List<PirepDetails> = entries.mapNotNull { entry ->
    val lat = entry.latitude
    val lon = entry.longitude
    val location = if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0 &&
        (lat != 0.0 || lon != 0.0) && PirepFlags.BadLocation !in entry.flags
    ) position(lat, lon) else null
    if (location != null && !location.withinRadius) return@mapNotNull null
    PirepDetails(entry, location?.display(declination), declination)
}.distinctBy { it.key }.sortedByDescending { it.observed }

internal class PirepDetails(entry: PirepEntry, val location: String?, declination: Float) {
    val raw = entry.rawText
    val observed = entry.observationTime?.takeIf { it in 1 until Long.MAX_VALUE && PirepFlags.NoTimeStamp !in entry.flags }
    val key = "$observed|$raw"

    // Some bulletins start with a sequence number and WMO header. Only the token immediately
    // before UA/UUA identifies the reporting facility. AIREP aircraft references can be callsigns.
    private val header = bulletin.find(raw.substringBefore('/'))
    private val source = entry.reportType.uppercase()
    val urgent = source == "URGENT PIREP" || source == "UUA" || header?.groupValues?.get(2) == "UUA"
    val type = when {
        urgent -> "Urgent"
        source == "PIREP" || source == "UA" || header != null -> "Routine"
        else -> entry.reportType.ifBlank { "Report" }
    }
    val rawType = if (source in listOf("AIREP", "AMDAR")) source else "PIREP"
    val hazards = if (rawType == "PIREP") entry.hazards() else emptyList()
    val facility = header?.groupValues?.get(1)?.takeIf { it.any(Char::isLetter) }
    val aircraft = entry.aircraftRef.trim().takeUnless {
        it.isEmpty() || it.uppercase() in listOf("UNKN", "UNK", "UNKNOWN")
    }
    val aircraftName = aircraft?.takeIf { rawType == "PIREP" }
        ?.let(AircraftTypeDesignators::getAircraftName)?.replaceFirst(", ", " ")?.ifBlank { null }
    private val level = flightLevel.find(raw)?.groupValues?.get(1)?.trim()
    val altitude = entry.altitude(level)
    val title = listOfNotNull(altitude, aircraft).joinToString(" · ")
    val hasIdentification = title.isNotEmpty() || facility != null
    val layers = entry.layers()
    val measurements = entry.measurements(declination)
    val remarks = remarkStart.find(raw)?.let { raw.substring(it.range.last + 1).trim() }
        ?.takeIf(String::isNotEmpty)?.let { text ->
            phase.replace(text) { match ->
                val phrase = if (match.value == "DURC") "during climb" else "during descent"
                when {
                    match.range.first == 0 -> phrase.replaceFirstChar(Char::uppercase)
                    text.none(Char::isLowerCase) -> phrase.uppercase()
                    else -> phrase
                }
            }
        }
    val hasConditions = layers.isNotEmpty() || measurements.isNotEmpty() || remarks != null
}

private fun PirepEntry.altitude(level: String?): String? {
    if (level == "DURD") return "During descent"
    if (level == "DURC") return "During climb"
    if (PirepFlags.NoFlightLevel in flags || level == "UNKN") return null
    val aboveGround = PirepFlags.AglIndicated in flags
    levelRange.matchEntire(level.orEmpty())?.let {
        val [from, to] = it.destructured
        val reference = if (aboveGround) "AGL" else "MSL"
        return "%,d–%,d ft %s".format(Locale.US, from.toInt() * 100, to.toInt() * 100, reference)
    }
    if (PirepFlags.FlightLevelRange in flags) return null
    val feet = altitudeFeetMsl?.takeIf { it != Int.MAX_VALUE } ?: return null
    if (feet == 0 && level != "000") return null
    // Some short-final reports specify the matching AGL height only in the original text.
    return if (aboveGround || agl.findAll(rawText).any { it.groupValues[1].toIntOrNull() == feet }) {
        FormatUtils.formatFeetAgl(feet.toFloat())
    } else FormatUtils.formatFeetMsl(feet.toFloat())
}

private fun PirepEntry.measurements(declination: Float) = buildList {
    // The XML visibility field is integral even for published fractions such as FV1/2SM.
    val fraction = fractionalVisibility.find(rawText)?.let {
        val [whole, numerator, denominator] = it.destructured
        if (denominator.toIntOrNull() == 0) null else "$whole$numerator/$denominator SM"
    }
    val visibility = fraction ?: visibilitySM?.takeIf { it in 0 until Int.MAX_VALUE }
        ?.let { FormatUtils.formatStatuteMiles(it.toFloat()) }
    if (visibility != null) add(ReportField("Visibility", visibility))
    addAll(wxList.weatherFields())
    windField(windDirDegrees ?: Int.MAX_VALUE, windSpeedKnots ?: Int.MAX_VALUE, Int.MAX_VALUE, declination)?.let(::add)
    vertGustKnots?.takeIf { it != Int.MAX_VALUE }?.let { add(ReportField("Vertical gust", "$it kt")) }
    tempCelsius?.takeIf { it.reported && it != Int.MAX_VALUE.toFloat() }?.let {
        add(ReportField("Temperature", FormatUtils.formatTemperature(it).replace(".0°C", "°C")))
    }
}
