/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrWindow
import com.nadmm.airports.tfr.TfrList.TimedArea
import com.nadmm.airports.utils.countdownLimit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration.Companion.days

/** Priority for overlapping outlines, popup pages and distance ties. */
internal enum class TfrStatus(val label: String) {
    ACTIVE("Active"), CHECK("Check schedule"), UPCOMING("Upcoming"), EXPIRED("Expired"),
}

/** The current interval or the next one, including its start and excluding its end. */
internal data class TfrTiming(
    val status: TfrStatus,
    val start: Long = Long.MIN_VALUE,
    val end: Long = Long.MAX_VALUE,
)

private val expired = TfrTiming(TfrStatus.EXPIRED)
private val uncertain = TfrTiming(TfrStatus.CHECK)
private val dayMillis = 1.days.inWholeMilliseconds
private val everyDay = DayOfWeek.entries.toSet()
private val hhmm = DateTimeFormatter.ofPattern("HHmm", Locale.US).withZone(ZoneOffset.UTC)
private val weekday = DayOfWeek.entries.joinToString("|") { it.name.take(3) }
private val dayRange = Regex(
    """(?:^|\)|\bUTC|\n)\s*(DLY|DAILY|(?:$weekday)(?:,\s*(?:$weekday))*)\s+(\d{4})-(\d{4})\b""",
)

internal fun List<String>.weekdays(): Set<DayOfWeek> {
    val codes = map { it.trim().uppercase(Locale.US) }.distinct()
    when (codes.singleOrNull()) {
        "DAILY", "DLY" -> return everyDay
    }
    return codes.mapTo(mutableSetOf()) { code ->
        DayOfWeek.entries.firstOrNull { code == it.name || code == it.name.take(3) } ?: return emptySet()
    }
}

/** Older responses omit weekdays. Accept a single matching UTC selector
 * in the original text, with no additional unpublished window. */
private fun Tfr.daysOfOperation(start: Long, end: Long): Set<DayOfWeek> {
    val from = hhmm.format(Instant.ofEpochMilli(start))
    val to = hhmm.format(Instant.ofEpochMilli(end))
    val windows = dayRange.findAll(text.noticeText().orEmpty().uppercase(Locale.US))
        .map { it.groupValues.drop(1) }.distinct().toList()
    if (windows.size > areas.ifEmpty { shapes }.count { it.dailyStart != null }.coerceAtLeast(1)) return emptySet()
    val match = windows.singleOrNull { [_, first, last] -> first == from && last == to } ?: return emptySet()
    return match.first().split(',').weekdays()
}

/** UTC weekday is the day on which the interval starts, even for an overnight window. */
internal data class TfrRepeat(val days: Set<DayOfWeek>, val offset: Long, val duration: Long) {
    fun startAtOrBefore(time: Long) = time - (time - offset).mod(dayMillis)
}

internal data class TfrSchedule(
    val start: Long,
    val end: Long,
    val repeat: TfrRepeat? = null,
    val check: Boolean = false,
) {
    fun at(now: Long): TfrTiming {
        if (now >= end) return expired
        if (check || start >= end) return uncertain
        if (repeat == null) return interval(now, start, end)
        val day = maxOf(start, now).floorDiv(dayMillis)
        // Yesterday can spill into today. The next eligible start is at most a week away.
        for (index in day - 1..day + 7) {
            val from = index * dayMillis + repeat.offset
            if (from >= end) break
            if (LocalDate.ofEpochDay(index).dayOfWeek !in repeat.days) continue
            var until = minOf(from + repeat.duration, end)
            if (until <= maxOf(now, start)) continue
            // Consecutive full weekdays have no interruption at the change of date.
            if (repeat.duration == dayMillis) {
                for (next in index + 1..index + 6) {
                    if (until >= end || LocalDate.ofEpochDay(next).dayOfWeek !in repeat.days) break
                    until = minOf(until + dayMillis, end)
                }
            }
            return interval(now, maxOf(from, start), until)
        }
        return expired
    }

    private fun interval(now: Long, from: Long, until: Long) =
        TfrTiming(if (now < from) TfrStatus.UPCOMING else TfrStatus.ACTIVE, from, until)
}

internal fun Tfr.schedule(area: TimedArea? = null): TfrSchedule {
    val effective = activeTime.takeUnless { it == Long.MAX_VALUE } ?: Long.MIN_VALUE
    val start = maxOf(effective, area?.activeTime ?: Long.MIN_VALUE)
    val end = minOf(expireTime, area?.expireTime ?: Long.MAX_VALUE)
    val from = area?.dailyStart
    val to = area?.dailyEnd
    if (invalidTimes || area?.invalidTimes == true || start >= end) return TfrSchedule(start, end, check = true)
    if (from == null && to == null) return TfrSchedule(start, end)
    if (from == null || to == null || from == to || to <= from - dayMillis) {
        return TfrSchedule(start, end, check = true)
    }
    val days = if (area is TfrWindow) area.dayCodes.weekdays() else daysOfOperation(from, to)
    if (days.isEmpty()) return TfrSchedule(start, end, check = true)
    val duration = (to - from).mod(dayMillis).takeUnless { it == 0L } ?: dayMillis
    if (duration == dayMillis && days == everyDay) return TfrSchedule(start, end)
    return TfrSchedule(maxOf(start, from), end, TfrRepeat(days, from.mod(dayMillis), duration))
}

// An area may have multiple outlines or none. Some notices have outlines only.
// Combine identical schedules once while preserving groups without geometry.
internal val Tfr.timedAreas: List<TimedArea> get() = areas + shapes + unmappedWindows

internal fun Tfr.schedules(area: TimedArea): List<TfrSchedule> =
    if (area.windows.isEmpty()) listOf(schedule(area)) else area.windows.map { schedule(it) }.distinct()

internal fun Tfr.schedules(areas: List<TimedArea> = timedAreas): List<TfrSchedule> =
    if (areas.isEmpty()) listOf(schedule()) else areas.flatMap { schedules(it) }.distinct()

internal fun List<TfrSchedule>.timingAt(now: Long): TfrTiming {
    if (size == 1) return first().at(now)
    val windows = map { it.at(now) }
    val active = windows.filter { it.status == TfrStatus.ACTIVE }
    if (active.isEmpty()) {
        if (uncertain in windows) return uncertain
        return windows.filter { it.status == TfrStatus.UPCOMING }.minByOrNull { it.start } ?: expired
    }
    // Overlapping areas can keep a notice active beyond the first window's end.
    // Follow adjoining intervals only while a countdown could be displayed.
    var end = active.maxOf { it.end }
    if (uncertain in windows) end = Long.MAX_VALUE
    while (end < now + countdownLimit.toMillis()) {
        end = map { it.at(end) }.filter { it.status == TfrStatus.ACTIVE }
            .maxOfOrNull { it.end } ?: break
    }
    return TfrTiming(TfrStatus.ACTIVE, active.minOf { it.start }, end)
}

internal fun Tfr.timingAt(now: Long) = schedules().timingAt(now)

internal fun Tfr.statusAt(now: Long) = timingAt(now).status
