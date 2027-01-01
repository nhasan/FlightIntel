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

package com.nadmm.airports.aeronav

import java.util.Locale

/** A number of charts: 1 chart, 1,000 charts */
fun chartCount(charts: Int) = if (charts == 1) "1 chart" else String.format(Locale.US, "%,d charts", charts)

internal fun chartStorageUsed(bytes: Long, locale: Locale): String {
    val size = if (bytes in 1..<100_000L) "<%.1f".format(locale, 0.1) else "%.1f".format(locale, bytes / 1_000_000.0)
    return "$size MB of storage used"
}
