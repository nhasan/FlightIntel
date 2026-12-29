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

@file:MustUseReturnValues

package com.nadmm.airports.notams

import android.content.Context
import androidx.core.content.edit
import java.security.MessageDigest
import kotlin.time.Duration.Companion.days

private val whitespace = Regex("\\s+")

/** Compare the published fields, independent of display settings, clock and feed timestamps. */
internal fun Notam.fingerprint(): String {
    val content = listOf(
        text, icaoText, NotamDisplay.schedule(schedule), effectiveStart?.toInstant(),
        effectiveEnd?.toInstant(), estimatedEnd == "Y", selectionCode, traffic,
        minimumFL, maximumFL, coordinates, latitude, longitude, radius, location,
    ).joinToString("\u0000") { field ->
        if (field is String) field.trim().replace(whitespace, " ") else field?.toString().orEmpty()
    }
    return MessageDigest.getInstance("SHA-256").digest(content.toByteArray()).toHexString()
}

/** Keep the comparison fixed for this visit, even as refreshes update the next visit's history. */
internal class NotamVisit(
    saved: Set<String>?,
    private val save: (Set<String>) -> Unit,
) {
    // Older installations stored bare keys. Without a fingerprint we can only identify new notices.
    private var baseline = saved?.associate { entry ->
        entry.substringBefore('\t') to entry.substringAfter('\t', "")
    }

    /** The comparison for a restored visit is independent of the next visit saved to preferences. */
    fun baselineEntries(): ArrayList<String>? = baseline?.mapTo(arrayListOf()) { [id, hash] -> "$id\t$hash" }

    /** Update the next visit without changing the comparison for this one. */
    fun record(current: Map<String, String>) {
        val previous = baseline
        if (previous == null) {
            baseline = current
        } else if (previous.containsValue("")) {
            // Fill missing fingerprints on upgrade without absorbing new IDs into this visit.
            baseline = previous.mapValues { [key, hash] -> hash.ifEmpty { current[key].orEmpty() } }
        }
        save(current.mapTo(mutableSetOf()) { [key, hash] -> "$key\t$hash" })
    }

    fun compare(current: Map<String, String>, successful: Boolean): Map<String, NotamChange> {
        val previous = baseline
        if (successful) record(current)
        if (previous == null) return emptyMap()
        return buildMap {
            for ([key, hash] in current) {
                val old = previous[key]
                when {
                    old == null -> put(key, NotamChange.NEW)
                    old.isNotEmpty() && old != hash -> put(key, NotamChange.MODIFIED)
                }
            }
        }
    }
}

/** TFRs are also keyed by NOTAM number, but keep their own history. */
internal class NotamSeenStore(context: Context, file: String = "notams_seen") {
    private val prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE)
    private val retention = 30.days.inWholeMilliseconds

    fun visit(location: String, previousKey: String? = null, restored: Set<String>? = null): NotamVisit {
        val cutoff = System.currentTimeMillis() - retention
        fun history(key: String) =
            if (prefs.getLong(TIME + key, 0) >= cutoff) prefs.getStringSet(IDS + key, null) else null
        val saved = restored ?: history(location) ?: previousKey?.let(::history)
        return NotamVisit(saved) { entries -> save(location, entries) }
    }

    private fun save(location: String, entries: Set<String>) {
        val now = System.currentTimeMillis()
        val stale = prefs.all.keys
            .filter { it.startsWith(TIME) && prefs.getLong(it, 0) < now - retention }
            .map { it.removePrefix(TIME) }
        prefs.edit {
            stale.forEach { remove(IDS + it); remove(TIME + it) }
            putStringSet(IDS + location, entries)
            putLong(TIME + location, now)
        }
    }

    companion object {
        private const val IDS = "ids_"
        private const val TIME = "time_"
    }
}
