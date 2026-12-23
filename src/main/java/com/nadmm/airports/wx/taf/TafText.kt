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

package com.nadmm.airports.wx.taf

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val changeGroup = Regex("""(?<!\S)(?:FM\d{6}|BECMG|PROB\d{2}(?:\s+TEMPO)?|TEMPO)(?!\S)""")
private val remarksStart = Regex("""\s+RMK\b""")
private val shearGroup = Regex("""(?<!\S)WS(\d{3})/(\d{3})(\d{2,3})KT(?=\s|=|$)""")
private val fromTime = DateTimeFormatter.ofPattern("ddHHmm", Locale.US).withZone(ZoneOffset.UTC)
private val withdrawn = Regex("""(?:^|\s)(?:CNL|NIL)(?=\s|=|$)""")

internal val Taf.cancelled get() = withdrawn.containsMatchIn(rawText.orEmpty().split(remarksStart, limit = 2).first())

internal data class WindShear(val height: Int, val direction: Int, val speed: Int)

/** Format the display separately. Copy and Share always use the untouched report. */
internal class TafText(raw: String) {
    private val body = raw.substringBeforeRemarks()
    private val changes = changeGroup.findAll(body).toList()
    private val starts = listOf(0) + changes.map { it.range.first } + body.length
    private val groups = starts.zipWithNext { start, end -> body.substring(start, end).trim() }
    val formatted = groups.joinToString("\n") + raw.substring(body.length)
    val revision = when (body.removePrefix("TAF ").substringBefore(' ')) {
        "AMD" -> "Amended"
        "COR" -> "Corrected"
        else -> null
    }

    // The XML can omit WS even when the original forecast contains it. Match by
    // position AND UTC start, and never borrow shear from a different change group.
    fun shear(index: Int, forecast: Forecast): WindShear? {
        if (forecast.windShearSpeedKnots != Int.MAX_VALUE) {
            return WindShear(forecast.windShearHeightFeetAGL, forecast.windShearDirDegrees, forecast.windShearSpeedKnots)
        }
        val group = groups.getOrNull(index) ?: return null
        val time = fromTime.format(Instant.ofEpochMilli(forecast.timeFrom))
        val matches = when (forecast.changeIndicator) {
            null, "" -> index == 0 && " ${time.take(4)}/" in group
            "FM" -> group.startsWith("FM$time ")
            "BECMG" -> group.startsWith("BECMG ${time.take(4)}/")
            else -> false
        }
        if (!matches) return null
        val [height, dir, speed] = shearGroup.find(group)?.destructured ?: return null
        return WindShear(height.toInt() * 100, dir.toInt(), speed.toInt())
    }

    private fun String.substringBeforeRemarks() = substring(0, remarksStart.find(this)?.range?.first ?: length)
}
