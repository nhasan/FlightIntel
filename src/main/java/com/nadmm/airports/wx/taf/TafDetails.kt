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

import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.remainingTime
import com.nadmm.airports.wx.utils.ReportField
import com.nadmm.airports.wx.utils.WxUtils
import com.nadmm.airports.wx.utils.ceilingField
import com.nadmm.airports.wx.utils.displayLayers
import com.nadmm.airports.wx.utils.reportTime
import com.nadmm.airports.wx.utils.reported
import com.nadmm.airports.wx.utils.weatherFields
import com.nadmm.airports.wx.utils.windDirection
import com.nadmm.airports.wx.utils.windField
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateTime = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)
private val hourMinute = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val zoneName = DateTimeFormatter.ofPattern("z", Locale.US)

internal fun TafPeriod.timing(now: Long): String? = when {
    now < from -> remainingTime(Duration.ofMillis(from - now))?.let { "In $it" }
    now >= to -> null
    conditional -> "In window"
    else -> "Now"
}

internal class TafDetails(val taf: Taf, private val zone: ZoneId, declination: Float = 0f) {
    val text = TafText(taf.rawText.orEmpty())
    val periods = taf.periods()
    val tracks = periods.timelineTracks()
    private val changes = periods.filter { it.conditional }
    val sharedProbability = changes.map { it.probability }.distinct().singleOrNull()
    val conditionalLabel = when {
        changes.all { taf.forecasts[it.index].changeIndicator == "TEMPO" } ->
            sharedProbability?.let { "Temporary · $it%" } ?: "Temporary"
        changes.none { taf.forecasts[it.index].changeIndicator == "TEMPO" } ->
            sharedProbability?.let { "$it% probability" } ?: "Probability"
        else -> sharedProbability?.let { "Temporary or probable · $it%" } ?: "Temporary or probable"
    }
    val issued = reportTime.format(local(taf.issueTime))
    val fetched = taf.fetchTime.takeIf { it > 0 }?.let { reportTime.format(local(it)) }
    val remarks = taf.remarks?.takeUnless { it.isBlank() || it == "AMD" || it == "COR" }
    val validity = if (taf.cancelled) null else range(taf.validTimeFrom, taf.validTimeTo)
    val fields = taf.forecasts.mapIndexed { index, forecast ->
        forecast.fields(declination, text.shear(index, forecast))
    }

    private fun local(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone)
    fun time(millis: Long): String = hourMinute.format(local(millis))
    fun timeZone(millis: Long): String = zoneName.format(local(millis))

    fun range(from: Long, to: Long): String {
        val start = local(from)
        val end = local(to)
        val first = if (start.offset == end.offset) dateTime.format(start) else reportTime.format(start)
        val last = if (start.toLocalDate() == end.toLocalDate()) hourMinute.format(end) else dateTime.format(end)
        return "$first – $last ${zoneName.format(end)}"
    }

    fun fraction(time: Long): Float =
        ((time - taf.validTimeFrom).toFloat() / (taf.validTimeTo - taf.validTimeFrom)).coerceIn(0f, 1f)

    private val boundaries = periods.flatMap { period ->
        listOf(period.from, period.to) + period.groups.mapNotNull { it.becoming }
    }.distinct().sorted()

    fun countdown(now: Long): ReportField? {
        if (taf.cancelled || now >= taf.validTimeTo) return null
        val next = boundaries.firstOrNull { it > now } ?: taf.validTimeTo
        val [label, target] = when {
            now < taf.validTimeFrom -> "Starts" to taf.validTimeFrom
            next == taf.validTimeTo -> "Ends" to taf.validTimeTo
            else -> "Next change" to next
        }
        val remaining = remainingTime(Duration.ofMillis(target - now))
            ?: return ReportField(label, reportTime.format(local(target)))
        return ReportField(if (now < taf.validTimeFrom) "In" else "$label in", remaining)
    }
}

private fun Forecast.fields(declination: Float, shear: WindShear?) = buildList {
    windField(windDirDegrees, windSpeedKnots, windGustKnots, declination)?.let(::add)
    if (visibilitySM.reported && visibilitySM >= 0) {
        val value = if (visibilitySM > 6) "6+ SM" else FormatUtils.formatStatuteMiles(visibilitySM)
        add(ReportField("Visibility", value))
    }
    val layers = skyConditions.displayLayers()
    if (vertVisibilityFeet in 0 until Int.MAX_VALUE) {
        add(ReportField("Vertical visibility", FormatUtils.formatFeetAgl(vertVisibilityFeet.toFloat())))
    } else {
        layers.ceilingField()?.let(::add)
    }
    addAll(wxList.weatherFields())
    for (layer in layers) {
        if (layer.skyCover != "OVX") add(ReportField(null, layer.toString(), layer.drawable))
    }
    if (shear != null) {
        val wind = buildString {
            if (shear.direction in 1..360) append(windDirection(shear.direction)).append(" at ")
            append("${shear.speed} kt")
            if (shear.height in 0 until Int.MAX_VALUE) append(" · ").append(FormatUtils.formatFeetAgl(shear.height.toFloat()))
        }
        add(ReportField("Wind shear", wind))
    }
    if (altimeterHg.reported && altimeterHg > 0) add(ReportField("Altimeter", FormatUtils.formatAltimeter(altimeterHg)))

    fun hazard(label: String, intensity: String?, base: Int, top: Int) {
        val heights = FormatUtils.formatFeetRangeAgl(base, top).ifBlank { null }
        val value = listOfNotNull(intensity, heights).joinToString(" · ")
        if (value.isNotBlank()) add(ReportField(label, value))
    }
    for (t in turbulenceConditions) {
        val strength = t.intensity.takeIf { it in 0..9 }?.let(WxUtils::decodeTurbulenceIntensity)
        hazard("Turbulence", strength, t.minAltitudeFeetAGL, t.maxAltitudeFeetAGL)
    }
    for (i in icingConditions) {
        val strength = i.intensity.takeIf { it in 0..9 }?.let(WxUtils::decodeIcingIntensity)
        hazard("Icing", strength, i.minAltitudeFeetAGL, i.maxAltitudeFeetAGL)
    }
}
