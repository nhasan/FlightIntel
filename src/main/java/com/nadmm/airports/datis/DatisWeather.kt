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

package com.nadmm.airports.datis

import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.WxSymbol
import java.util.Locale

/** Expand complete US weather groups only. The rest of a broadcast can contain similar runway IDs and dates. */
internal object DatisWeather {
    private val token = Regex("""(?<!\S)(?:\d{1,2} \d{1,2}/\d{1,2}SM|[^\s,.()]+)(?=[\s,.()]|$)""")
    private val wind = Regex("""(VRB|\d{3})(\d{2,3})(?:G(\d{2,3}))?KT""")
    private val variation = Regex("""(\d{3})V(\d{3})""")
    private val visibility = Regex("""([MP]?)((?:\d{1,2} )?\d{1,2}(?:/[1-9]\d?)?)SM""")
    private val runwayRange = Regex("""R((?:0[1-9]|[12]\d|3[0-6])[LCR]?)/([MP]?\d{4})(?:V([MP]?\d{4}))?FT""")
    private val layer = Regex("""(FEW|SCT|BKN|OVC|VV)(\d{3})(CB|TCU)?""")
    private val temperatures = Regex("""(M?\d{2})/(M?\d{2})""")
    private val altimeter = Regex("""A(\d{2})(\d{2})""")

    fun decode(text: String): String = buildString(text.length) {
        var end = 0
        var observing = false
        for (match in token.findAll(text)) {
            val gap = text.substring(end, match.range.first)
            if (gap.any { !it.isWhitespace() && it != ',' }) observing = false
            val code = match.value
            val meaning = decodeWind(code) ?: decodeVisibility(code) ?: decodeLayer(code)
                ?: if (observing) observation(code) else null
            if (meaning != null && observing && gap.isBlank()) append(',')
            append(gap)
            append(meaning ?: code)
            // Unknown words or the altimeter end the observation. Never read "RWY 04/22" as temperatures.
            observing = meaning != null && !altimeter.matches(code)
            end = match.range.last + 1
        }
        append(text, end, text.length)
    }

    private fun decodeWind(code: String): String? {
        if (code == "00000KT") return "WIND CALM"
        val [direction, speed, gust] = wind.matchEntire(code)?.destructured ?: return null
        val from = when {
            direction == "VRB" -> "VARIABLE"
            direction.toInt() in 1..360 -> "FROM $direction°"
            else -> return null
        }
        val gusts = if (gust.isEmpty()) "" else " GUSTING TO ${knots(gust)}"
        return "WIND $from AT ${knots(speed)}$gusts"
    }

    private fun knots(value: String) = if (value.toInt() == 1) "1 KNOT" else "${value.toInt()} KNOTS"

    private fun decodeVisibility(code: String): String? {
        val [bound, miles] = visibility.matchEntire(code)?.destructured ?: return null
        val units = if (miles == "1" || ('/' in miles && ' ' !in miles)) "MILE" else "MILES"
        return "VISIBILITY ${limit(bound)}$miles STATUTE $units"
    }

    private fun limit(prefix: String) = when (prefix) {
        "M" -> "LESS THAN "
        "P" -> "MORE THAN "
        else -> ""
    }

    private fun decodeLayer(code: String): String? {
        val [cover, height, type] = layer.matchEntire(code)?.destructured ?: return null
        val base = height.toInt() * 100
        if (base == 0) return null
        if (cover == "VV") return if (type.isEmpty()) "VERTICAL VISIBILITY ${feet(base)}" else null
        val cloud = when (type) {
            "CB" -> " (CUMULONIMBUS)"
            "TCU" -> " (TOWERING CUMULUS)"
            else -> ""
        }
        return "${SkyCondition.of(cover).description.uppercase()} AT ${feet(base)}$cloud"
    }

    private fun feet(value: Int) = "%,d FEET".format(Locale.US, value)

    private fun observation(code: String): String? {
        variation.matchEntire(code)?.let {
            val [from, to] = it.destructured
            if (from.toInt() in 1..360 && to.toInt() in 1..360) return "VARYING FROM $from° TO $to°"
        }
        runwayRange.matchEntire(code)?.let {
            val [runway, low, high] = it.destructured
            fun range(value: String) = limit(value.dropLast(4)) + feet(value.takeLast(4).toInt())
            val change = if (high.isEmpty()) "" else " TO ${range(high)}"
            return "RUNWAY $runway VISUAL RANGE ${range(low)}$change"
        }
        if (code == "CLR" || code == "SKC" || code == "NSC") return SkyCondition.of(code).description.uppercase()
        temperatures.matchEntire(code)?.let {
            val [air, dew] = it.destructured
            fun degrees(value: String) = (if (value.startsWith('M')) "-" else "") + value.takeLast(2).toInt() + "°C"
            return "TEMPERATURE ${degrees(air)}, DEW POINT ${degrees(dew)}"
        }
        altimeter.matchEntire(code)?.let {
            val [whole, fraction] = it.destructured
            return "ALTIMETER $whole.$fraction inHg"
        }
        return WxSymbol.descriptionFor(code)?.uppercase()
    }
}
