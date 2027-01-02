/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.utils

import android.content.Context
import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone as IcuTimeZone
import android.icu.util.ULocale
import android.text.format.DateUtils
import com.nadmm.airports.ActivityBase
import java.text.ParseException
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.Year
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object TimeUtils {
    private val ISO3339_FORMAT_UTC = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    private val ISO3339_FORMAT = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZZZZZ", Locale.US)
    private val ISO3339_MILLIS_FORMAT = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZZZZZ", Locale.US)
    private val FAA_FORMAT = SimpleDateFormat("MM/dd/yyyy", Locale.US)

    init {
        ISO3339_FORMAT_UTC.timeZone = TimeZone.getTimeZone("UTC")
        FAA_FORMAT.timeZone = TimeZone.getTimeZone("UTC")
    }

    private val utc = ZoneId.of("UTC")

    fun formatDateTime(activity: ActivityBase, millis: Long): String =
        if (activity.prefShowLocalTime) formatDateTimeLocal(activity, millis)
        else formatDateTimeUTC(activity, millis)

    fun formatDateTimeYear(activity: ActivityBase, millis: Long): String =
        if (activity.prefShowLocalTime) formatDateTimeYearLocal(activity, millis)
        else formatDateTimeYearUTC(activity, millis)

    fun formatDateRange(activity: ActivityBase, start: Calendar, end: Calendar): String =
        formatDateRange(activity, start.timeInMillis, end.timeInMillis)

    fun formatDateRange(activity: ActivityBase, startMillis: Long, endMillis: Long): String =
        if (activity.prefShowLocalTime) formatDateRangeLocal(activity, startMillis, endMillis)
        else formatDateRangeUTC(activity, startMillis, endMillis)

    fun formatDateTimeUTC(context: Context?, millis: Long): String =
        formatDates(context, utc, millis)

    fun formatDateTimeYearUTC(context: Context?, millis: Long): String =
        formatDates(context, utc, millis, showOtherYears = true)

    fun formatDateTimeLocal(context: Context?, millis: Long): String =
        formatDates(context, ZoneId.systemDefault(), millis)

    fun formatDateTimeYearLocal(context: Context?, millis: Long): String =
        formatDates(context, ZoneId.systemDefault(), millis, showOtherYears = true)

    fun formatDateRangeUTC(context: Context?, startMillis: Long, endMillis: Long): String =
        formatDates(context, utc, startMillis, endMillis)

    fun formatDateRangeLocal(context: Context?, startMillis: Long, endMillis: Long): String =
        formatDates(context, ZoneId.systemDefault(), startMillis, endMillis)

    private fun formatDates(
        context: Context?,
        zone: ZoneId,
        startMillis: Long,
        endMillis: Long = startMillis,
        showOtherYears: Boolean = false,
    ): String {
        val locale = context?.resources?.configuration?.locales?.get(0) ?: Locale.getDefault(Locale.Category.FORMAT)
        val currentYear = if (showOtherYears) Year.now(zone).value else null
        // Keep Android's localized date order, digits and compact 24-hour intervals.
        val calendar = ULocale.forLocale(locale).setKeywordValue("calendar", "gregorian")
        val timeZone = IcuTimeZone.getTimeZone(zone.id)
        return formatInterval(startMillis, endMillis, zone, locale, currentYear) { skeleton, from, to ->
            val formatter = DateIntervalFormat.getInstance(skeleton, calendar)
            formatter.timeZone = timeZone
            formatter.format(DateInterval(from, to))
        }
    }

    internal fun formatInterval(
        startMillis: Long,
        endMillis: Long,
        zone: ZoneId,
        locale: Locale,
        currentYear: Int?,
        format: (skeleton: String, from: Long, to: Long) -> String,
    ): String {
        val start = Instant.ofEpochMilli(startMillis).atZone(zone)
        val end = Instant.ofEpochMilli(endMillis).atZone(zone)
        val showYear = start.year != end.year || (currentYear != null && start.year != currentYear)
        val dateTime = if (showYear) "yMMMdHm" else "MMMdHm"
        val shortZone = DateTimeFormatter.ofPattern("z", locale)
        val endName = if (zone == utc) "UTC" else end.format(shortZone)
        if (start.offset == end.offset) return "${format(dateTime, startMillis, endMillis)} $endName"

        // A repeated clock time can represent two different instants. Never collapse them into one.
        val startName = start.format(shortZone)
        val first = format(dateTime, startMillis, startMillis)
        val last = format(if (start.toLocalDate() == end.toLocalDate()) "Hm" else dateTime, endMillis, endMillis)
        return if (startName == endName) "$first ${start.offset} – $last ${end.offset}"
        else "$first $startName – $last $endName"
    }

    fun formatElapsedTime(time: Long): CharSequence? {
        val now = Date()
        return formatElapsedTime(now.time, time)
    }

    fun formatElapsedTime(time1: Long, time2: Long): CharSequence? {
        if ((time1 - time2) < DateUtils.MINUTE_IN_MILLIS) {
            return "just now"
        }
        return DateUtils.getRelativeTimeSpanString(
            time2, time1,
            DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
        )
    }

    fun getTimeZoneAsString(tz: TimeZone): String {
        val now = Date()
        val tzName = tz.getDisplayName(tz.inDaylightTime(now), TimeZone.SHORT)
        val tzFormat = SimpleDateFormat("'(UTC'Z')'", Locale.US)
        tzFormat.timeZone = tz
        return String.format("%s %s", tzName, tzFormat.format(now))
    }

    @JvmStatic
    fun format3339(date: Date): String {
        return ISO3339_FORMAT_UTC.format(date) + "Z"
    }

    @JvmStatic
    fun parse3339(s: String): Date? {
        // This is needed as SimpleDateFormat does not parse RFC3339 "Z" for UTC.
        // Convert to ISO8601 format first if using "Z"
        val iso8601 = s.replace("Z$".toRegex(), "+00:00")
        var date: Date?
        date = try {
            ISO3339_FORMAT.parse(iso8601)
        } catch (_: ParseException) {
            null
        }

        if (date == null) {
            try {
                date = ISO3339_MILLIS_FORMAT.parse(iso8601)
            } catch (_: ParseException) {
            }
        }

        return date
    }

    fun parseFaaDate(s: String): Date? {
        val date: Date? = try {
            FAA_FORMAT.parse(s)
        } catch (_: ParseException) {
            null
        }

        return date
    }
}
