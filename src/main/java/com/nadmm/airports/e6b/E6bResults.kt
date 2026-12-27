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

package com.nadmm.airports.e6b

import androidx.annotation.StringRes
import com.nadmm.airports.R

/** Signed solver values keep their mathematical meaning until presented to the pilot. */
internal data class Reading(
    @param:StringRes val label: Int,
    val value: String,
    @param:StringRes val unit: Int?,
    val detail: String? = null,
    @param:StringRes val detailUnit: Int? = null,
)

internal fun E6bCalculator.readings(state: E6bCalculator.State): List<Reading> = outputs.mapIndexedNotNull { i, output ->
    val label = output.label ?: return@mapIndexedNotNull null
    val raw = state.values[i]
    val unsigned = raw.removePrefix("-")
    val negative = raw.startsWith('-')
    val magnitude = unsigned.toIntOrNull() ?: 0
    val next = outputs.getOrNull(i + 1)?.takeIf { it.label == null }
    when {
        next != null -> Reading(label, raw, output.unit, state.values[i + 1], next.unit)
        label == R.string.hwnd && negative -> Reading(R.string.tailwind, unsigned, output.unit)
        label == R.string.descent_rate && negative -> Reading(R.string.climb_rate, unsigned, output.unit)
        label == R.string.xwnd && magnitude > 0 ->
            Reading(label, unsigned, output.unit, if (negative) "From left" else "From right")
        label == R.string.wca && magnitude > 0 ->
            Reading(label, unsigned, output.unit, if (negative) "Left" else "Right")
        output.unit == R.string.min && magnitude >= 60 -> {
            val hours = magnitude / 60
            val minutes = magnitude % 60
            val duration = if (minutes == 0) "$hours h" else "$hours h $minutes min"
            Reading(label, duration, null, "$magnitude min")
        }
        else -> Reading(label, raw, output.unit)
    }
}
