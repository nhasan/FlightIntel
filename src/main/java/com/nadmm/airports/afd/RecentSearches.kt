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

import android.content.Context
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The last few searches, newest first, offered when the search box is
 * empty: text that was searched for, which searches again, or an airport
 * picked from the suggestions, which opens it again.
 */
object RecentSearches {
    const val MAX = 5
    private const val PREF_KEY = "recent_searches"
    private val json = Json { ignoreUnknownKeys = true }

    /** The action of the suggestion that clears the recent searches. */
    const val ACTION_CLEAR = "com.nadmm.airports.action.CLEAR_RECENT_SEARCHES"

    @Serializable
    data class Entry(
        /** The text searched for, or the airport's name, such as "Trenton Mercer". */
        val text: String,
        /** For an airport, its city and state. */
        val detail: String? = null,
        /** For an airport, its site number; null for searched text. */
        val siteNumber: String? = null,
        /** For an airport, its ICAO code, or FAA code without one, such as KTTN. */
        val code: String? = null,
    ) {
        val isAirport get() = siteNumber != null
    }

    fun get(context: Context): List<Entry> {
        val stored = prefs(context).getString(PREF_KEY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<Entry>>(stored) }.getOrDefault(emptyList())
    }

    fun addQuery(context: Context, query: String) {
        val text = query.trim()
        if (text.isNotEmpty()) add(context, Entry(text))
    }

    fun addAirport(context: Context, siteNumber: String, code: String?, name: String, detail: String?) =
        add(context, Entry(name, detail, siteNumber, code))

    fun clear(context: Context) = prefs(context).edit { remove(PREF_KEY) }

    private fun add(context: Context, entry: Entry) {
        val entries = withAdded(get(context), entry)
        prefs(context).edit { putString(PREF_KEY, json.encodeToString(entries)) }
    }

    /**
     * [entries] with [entry] first, and any earlier copy of it removed, kept
     * to [MAX]. An airport is the same as one with its site number; searched
     * text the same as text that differs only in case.
     */
    fun withAdded(entries: List<Entry>, entry: Entry): List<Entry> =
        (listOf(entry) + entries.filterNot { it.isSameAs(entry) }).take(MAX)

    private fun Entry.isSameAs(other: Entry) =
        if (isAirport || other.isAirport) siteNumber == other.siteNumber
        else text.equals(other.text, ignoreCase = true)

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)
}
