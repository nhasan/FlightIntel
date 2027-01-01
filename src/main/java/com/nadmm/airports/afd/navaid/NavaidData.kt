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

package com.nadmm.airports.afd.navaid

import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.afd.AirportPosition
import com.nadmm.airports.ui.map.MapOrigin
import com.nadmm.airports.utils.FormatUtils
import java.util.Locale
import kotlin.math.roundToInt

internal enum class NavaidOrder(val label: String) {
    NEAREST("Nearest first"), IDENTIFIER("Identifier"), NAME("Name"), TYPE("Type");

    fun sort(rows: List<Navaid>): List<Navaid> {
        val nearest = compareBy<Navaid> { it.position.distance }.thenBy { it.ident }.thenBy { it.rowId }
        return rows.sortedWith(when (this) {
            NEAREST -> nearest
            IDENTIFIER -> compareBy<Navaid> { it.ident }.then(nearest)
            NAME -> compareBy(String.CASE_INSENSITIVE_ORDER, Navaid::name).then(nearest)
            TYPE -> compareBy<Navaid> { it.type }.then(nearest)
        })
    }
}

internal class NearbyNavaids(val overview: AirportOverview, val origin: MapOrigin, val rows: List<Navaid>) {
    val count = if (rows.size == 1) "1 navaid" else "${rows.size} navaids"
}

/** The row ID identifies the selected record within the installed catalog. Even type + ident can repeat. */
internal data class Navaid(
    val rowId: Long,
    val ident: String,
    val type: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val frequency: String?,
    val channel: String?,
    val position: AirportPosition,
    val radial: Int?,
) {
    val morse = when (type) {
        "VOT", "FAN MARKER" -> null
        else -> morseIdent(ident)
    }
    val location = if (position.distance == 0f) "On-site"
        else FormatUtils.formatDistanceAndCourse(position.distance, position.bearing)
    val radialLabel = radial?.let { "$ident R-${it.toString().padStart(3, '0')}" }
    val channelLabel = channel?.let { "Ch $it" }
}

internal class NavaidDetails(
    val overview: AirportOverview,
    val navaid: Navaid,
    val cityState: String,
    val use: String?,
    val elevation: String?,
    val facts: List<Pair<String, String>>,
    val outlets: List<RadioOutlet>,
    val remarks: NavaidRemarks,
)

internal data class RadioOutlet(val name: String, val frequencies: List<String>)

internal data class NavaidRemarks(val lines: List<String>, val shared: Boolean)

internal fun String.hasRadials() = this == "VOR" || this == "VOR/DME" || this == "VORTAC" || this == "TACAN"

private val morse = mapOf(
    'A' to "•–", 'B' to "–•••", 'C' to "–•–•", 'D' to "–••", 'E' to "•", 'F' to "••–•", 'G' to "––•",
    'H' to "••••", 'I' to "••", 'J' to "•–––", 'K' to "–•–", 'L' to "•–••", 'M' to "––", 'N' to "–•",
    'O' to "–––", 'P' to "•––•", 'Q' to "––•–", 'R' to "•–•", 'S' to "•••", 'T' to "–", 'U' to "••–",
    'V' to "•••–", 'W' to "•––", 'X' to "–••–", 'Y' to "–•––", 'Z' to "––••",
    '0' to "–––––", '1' to "•––––", '2' to "••–––", '3' to "•••––", '4' to "••••–",
    '5' to "•••••", '6' to "–••••", '7' to "––•••", '8' to "–––••", '9' to "––––•",
)

internal fun morseIdent(ident: String): String? {
    if (ident.isBlank()) return null
    return ident.map { morse[it] ?: return null }.joinToString("  ")
}

/** The true azimuth is measured at the station, toward the airport. Use the station's published alignment. */
internal fun stationRadial(trueAzimuth: Float, variation: Int?, direction: String): Int? {
    if (!trueAzimuth.isFinite() || variation == null || variation !in 0..180) return null
    val correction = when (direction) {
        "W" -> variation
        "E" -> -variation
        else -> return null
    }
    return (trueAzimuth + correction + 360f).roundToInt() % 360
}

internal fun navaidFrequency(type: String, raw: String, transmitOnly: Boolean = false): String? {
    val value = raw.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.stripTrailingZeros() ?: return null
    if (type.contains("NDB")) return "${value.toPlainString()} kHz"
    val mhz = value.setScale(maxOf(2, value.scale())).toPlainString()
    return if (transmitOnly) "${mhz}T MHz" else "$mhz MHz"
}

/** When only a channel is listed, keep the paired tuning frequency distinct from a published frequency. */
internal fun pairedFrequency(channel: String?): String? {
    if (channel == null || !channel.endsWith('X') && !channel.endsWith('Y')) return null
    val number = channel.dropLast(1).toIntOrNull() ?: return null
    val offset = when (number) {
        in 17..59 -> 10630
        in 70..126 -> 10530
        else -> return null
    }
    val hundredths = offset + number * 10 + if (channel.endsWith('Y')) 5 else 0
    return "%.2f MHz".format(Locale.US, hundredths / 100.0)
}

private val hoursRange = Regex("""([01]\d|2[0-3])([0-5]\d)-((?:[01]\d|2[0-3])[0-5]\d|2400)(Z\+?|)""")

internal fun navaidHours(hours: String): String = when (hours) {
    "24", "24HRS", "24 HRS", "24 HOURS" -> "24 hours"
    "FULL-TIME" -> "Full time"
    "PART TIME" -> "Part time"
    "SEE RMRKS", "SEE REMARKS", "SEE RMK" -> "See remarks"
    else -> {
        val match = hoursRange.matchEntire(hours)
        if (match == null) hours else {
            val [hour, minute, end, suffix] = match.destructured
            "$hour:$minute–${end.take(2)}:${end.takeLast(2)}$suffix"
        }
    }
}

internal fun serviceVolume(code: String) = when (code) {
    "T" -> "Terminal"
    "L" -> "Low"
    "H" -> "High"
    "VL", "DL" -> "Low ($code)"
    "VH", "DH" -> "High ($code)"
    // Older catalogs retained only the first character of VH and VL.
    "V" -> "Incomplete (V)"
    else -> code
}

internal fun yesNo(value: String) = when (value) {
    "Y" -> "Yes"
    "N" -> "No"
    else -> null
}

/** COM uses nine-character fields, including the R/T suffix. The last field can be unpadded. */
internal fun outletFrequencies(text: String) = text.chunked(9).map(String::trim).filter(String::isNotEmpty)
