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
package com.nadmm.airports.tfr

import com.nadmm.airports.ActivityBase
import com.nadmm.airports.tfr.TfrList.Altitude
import com.nadmm.airports.tfr.TfrList.AltitudeType
import com.nadmm.airports.tfr.TfrList.TfrFix
import com.nadmm.airports.utils.TimeUtils
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Text for the parts of a TFR area definition, as the details screen shows them. */
object TfrAreaFormat {
    internal fun period(activity: ActivityBase, start: Long?, end: Long?): String =
        period(start ?: Long.MAX_VALUE, end ?: Long.MAX_VALUE,
            { TimeUtils.formatDateTimeYear(activity, it) },
            { from, to -> TimeUtils.formatDateRange(activity, from, to) })

    /** A missing start does not imply an open-ended restriction. */
    internal fun period(
        start: Long,
        end: Long,
        time: (Long) -> String,
        range: (Long, Long) -> String,
    ): String = when {
        start != Long.MAX_VALUE && end != Long.MAX_VALUE -> range(start, end)
        start != Long.MAX_VALUE -> "${time(start)} onwards"
        end != Long.MAX_VALUE -> "Until ${time(end)}"
        else -> "Until further notice"
    }

    /** A position such as 39°02'55"N 84°40'04"W. */
    fun formatCoordinates(latitude: Double, longitude: Double): String =
        formatDms(latitude, 2, 'N', 'S') + " " + formatDms(longitude, 3, 'E', 'W')

    private fun formatDms(value: Double, degreeDigits: Int, positive: Char, negative: Char): String {
        // Round to whole seconds first so 59.6" carries into the minutes
        val totalSeconds = (abs(value) * 3600).roundToInt()
        val degrees = totalSeconds / 3600
        val minutes = totalSeconds % 3600 / 60
        val seconds = totalSeconds % 60
        val hemisphere = if (value < 0) negative else positive
        return String.format(Locale.US, "%0${degreeDigits}d°%02d'%02d\"%c",
            degrees, minutes, seconds, hemisphere)
    }

    /** A fix such as "Falmouth VOR/DME (FLM) 329° radial at 29.2 NM". */
    fun formatFix(fix: TfrFix): String {
        val navaid = listOfNotNull(fix.navaid?.takeIf { it.isNotBlank() }, fix.navaidType)
            .joinToString(" ")
        val name = if (navaid.isEmpty()) fix.ident else "$navaid (${fix.ident})"
        return "$name ${fix.bearing}° radial at ${formatNm(fix.distance)}"
    }

    /** A distance such as "5 NM" or "4.5 NM". */
    fun formatNm(nm: Double): String {
        val rounded = (nm * 10).roundToInt() / 10.0
        val text = if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString()
        else rounded.toString()
        return "$text NM"
    }

    /** Vertical limits such as "Surface up to 4,999 ft AGL". */
    fun formatAltitudeRange(min: Altitude?, max: Altitude?): String? = when {
        min != null && max != null -> "${formatLower(min)} up to ${formatUpper(max)}"
        min != null -> "${formatLower(min)} and above"
        max != null -> "Up to ${formatUpper(max)}"
        else -> null
    }

    private fun formatLower(altitude: Altitude) =
        if (altitude.feet == 0) "Surface" else formatAltitude(altitude)

    private fun formatUpper(altitude: Altitude) =
        if (altitude.feet >= 91000) "unlimited" else formatAltitude(altitude)

    private fun formatAltitude(altitude: Altitude): String {
        val type = if (altitude.type == AltitudeType.AGL) "AGL" else "MSL"
        return String.format(Locale.US, "%,d ft %s", altitude.feet, type)
    }
}

private val hourMinute = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val shortZone = DateTimeFormatter.ofPattern("z", Locale.US)

internal fun List<TfrSchedule>.label(activity: ActivityBase, now: Long): String? =
    if (size > 1) "Multiple time windows" else singleOrNull()?.label(activity, now)

internal fun TfrSchedule.description(activity: ActivityBase, now: Long): List<String> = listOfNotNull(
    TfrAreaFormat.period(activity, start.takeUnless { it == Long.MIN_VALUE }, end),
    label(activity, now),
)

internal fun TfrSchedule.label(activity: ActivityBase, now: Long): String? =
    label(now, if (activity.prefShowLocalTime) ZoneId.systemDefault() else ZoneOffset.UTC)

/** Convert the start weekday and both clocks together, using the current or next occurrence. */
internal fun TfrSchedule.label(now: Long, zone: ZoneId): String? {
    if (check || start >= end) return "See original TFR text"
    val rule = repeat ?: return null
    val time = at(now).start.takeUnless { it == Long.MIN_VALUE } ?: start
    val utc = Instant.ofEpochMilli(rule.startAtOrBefore(time)).atZone(ZoneOffset.UTC)
    val from = utc.withZoneSameInstant(zone)
    val until = from.plus(Duration.ofMillis(rule.duration))
    val shift = from.toLocalDate().toEpochDay() - utc.toLocalDate().toEpochDay()
    val days = if (rule.days.size == 7) "Daily" else rule.days.map { it.plus(shift) }.sorted()
        .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.US) }
    val startZone = if (from.offset == until.offset) "" else " " + from.format(shortZone)
    val endZone = if (zone == ZoneOffset.UTC) "UTC" else until.format(shortZone)
    val nextDay = if (until.toLocalDate() > from.toLocalDate()) " (+1 day)" else ""
    return "$days ${from.format(hourMinute)}$startZone–${until.format(hourMinute)} $endZone$nextDay"
}
