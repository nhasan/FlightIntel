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

package com.nadmm.airports.utils

import java.time.Duration
import java.time.Instant

internal val countdownLimit: Duration = Duration.ofDays(10)

internal fun expirationLabel(end: Instant?, now: Instant, estimated: Boolean = false): String? {
    if (end == null) return null
    val remaining = remainingTime(Duration.between(now, end)) ?: return null
    val label = if (estimated) "Est. end in" else "Ends in"
    return "$label $remaining"
}

/** Compare the full interval before dropping smaller units for display. */
internal fun remainingTime(left: Duration): String? =
    when {
        left <= Duration.ZERO || left >= countdownLimit -> null
        left.toDays() >= 3 -> "${left.toDays()} d"
        left.toDays() > 0 -> {
            val hours = left.toHours() % 24
            "${left.toDays()} d" + if (hours > 0) " $hours h" else ""
        }
        left.toHours() > 0 -> {
            val minutes = left.toMinutes() % 60
            "${left.toHours()} h" + if (minutes > 0) " $minutes min" else ""
        }
        left.toMinutes() > 0 -> "${left.toMinutes()} min"
        else -> "<1 min"
    }
