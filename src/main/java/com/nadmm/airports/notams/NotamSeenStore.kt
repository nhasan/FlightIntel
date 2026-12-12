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

package com.nadmm.airports.notams

import android.content.Context
import androidx.core.content.edit
import java.util.concurrent.TimeUnit

/**
 * The NOTAMs seen at each location on the last visit, so the next can
 * mark the new ones. A location not visited for [FORGET_AFTER_DAYS] is
 * forgotten.
 */
class NotamSeenStore(context: Context) {
    private val prefs = context.getSharedPreferences("notams_seen", Context.MODE_PRIVATE)

    /** Null when [location] wasn't visited, or was forgotten */
    fun seen(location: String): Set<String>? = prefs.getStringSet(IDS + location, null)?.toSet()

    fun save(location: String, keys: Set<String>) {
        val now = System.currentTimeMillis()
        val forgetBefore = now - TimeUnit.DAYS.toMillis(FORGET_AFTER_DAYS)
        val stale = prefs.all.keys
            .filter { it.startsWith(TIME) && prefs.getLong(it, 0) < forgetBefore }
            .map { it.removePrefix(TIME) }
        prefs.edit {
            stale.forEach { remove(IDS + it); remove(TIME + it) }
            putStringSet(IDS + location, keys)
            putLong(TIME + location, now)
        }
    }

    companion object {
        private const val IDS = "ids_"
        private const val TIME = "time_"
        private const val FORGET_AFTER_DAYS = 30L
    }
}
