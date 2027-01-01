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

package com.nadmm.airports.afd

import com.nadmm.airports.notams.NotamDisplay
import com.nadmm.airports.notams.NotamItem
import com.nadmm.airports.notams.NotamPosition
import com.nadmm.airports.notams.NotamResult
import com.nadmm.airports.notams.NotamTarget
import java.time.Instant
import java.time.ZoneId

/** Display the same code as Details. The service, histories and map references use the FAA code. */
internal fun AirportListDataModel.notamTarget(zone: ZoneId?): NotamTarget? {
    if (faa.isBlank()) return null
    val position = if (latitude != null && longitude != null &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0
    ) NotamPosition(latitude, longitude) else null
    return NotamTarget(faa, name, zone = zone, airport = position, displayCode = code)
}

internal fun AirportDestination.Navaid.notamTarget(): NotamTarget? =
    if (ident.isBlank() || type.isBlank()) null else NotamTarget(ident, name, type)

internal data class KeyNotam(val text: String, val timing: String, val key: String? = null) {
    val isUppercase = text.any(Char::isUpperCase) && text.none(Char::isLowerCase)
}

internal data class KeyNotams(
    val rows: List<KeyNotam>,
    val failed: Boolean,
    val savedAt: String?,
)

/** Keep the whole response so a notice can enter the 24-hour window while this page is open. */
internal class AirportNotams private constructor(
    private val items: List<NotamItem>,
    private val fetchedAt: Instant?,
    private val failed: Boolean,
) {
    companion object {
        fun from(result: NotamResult, location: String, previous: AirportNotams?): AirportNotams {
            return when (result) {
                is NotamResult.Loaded -> {
                    if (previous?.fetchedAt != null && previous.fetchedAt > result.fetchedAt) return previous
                    // Reopening the same cached file after a failed pull is not a successful refresh.
                    val cached = previous?.takeIf { it.fetchedAt == result.fetchedAt }
                    val items = cached?.items ?: result.items(NotamTarget(location, null))
                    AirportNotams(items, result.fetchedAt, result.error != null || cached?.failed == true)
                }
                is NotamResult.Failed -> AirportNotams(previous?.items.orEmpty(), previous?.fetchedAt, true)
            }
        }

        private val whitespace = Regex("\\s+")
    }

    fun preview(now: Instant, zone: ZoneId?): KeyNotams {
        val rows = NotamDisplay.keyNotams(items, now).map { item ->
            val text = NotamDisplay.keyText(item) ?: item.decodedText
            KeyNotam(text.replace(whitespace, " ").trim(), timing(item, now, zone), item.key.takeIf { item.identified })
        }
        val saved = if (failed && fetchedAt != null) NotamDisplay.time(fetchedAt, zone, now) else null
        return KeyNotams(rows, failed, saved)
    }

    private fun timing(item: NotamItem, now: Instant, zone: ZoneId?): String {
        if (item.schedule != null && item.activity == null) return "Check schedule · ${item.schedule}"
        val status = NotamDisplay.keyStatus(item, zone, now)
        return when {
            NotamDisplay.upcoming(item, now) -> "Upcoming · $status"
            item.activity != null && item.fieldCondition?.observed == null -> status
            else -> "Active · $status"
        }
    }
}
