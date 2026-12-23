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

package com.nadmm.airports.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A submitted query runs again. A selected facility opens by its stable ID. */
internal class RecentSearches(context: Context, private val source: Source) {
    enum class Source(val key: String) {
        AIRPORTS("recent_searches"),
        WEATHER("recent_weather_searches"),
    }

    @Serializable
    data class Entry(
        val text: String,
        val detail: String? = null,
        // Keep the JSON field written by the original airport search.
        @SerialName("siteNumber") val id: String? = null,
        val code: String? = null,
    ) {
        fun matches(other: Entry) = when {
            id != null || other.id != null -> id == other.id
            else -> text.equals(other.text, ignoreCase = true)
        }
    }

    private val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
    fun read() = decode(prefs.getString(source.key, null))

    // A second search can be opened from details while the first one stays on the back stack.
    val entries = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == source.key || key == null) trySend(read())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(read())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.conflate()

    fun add(entry: Entry) = save(withAdded(read(), entry))
    fun remove(entry: Entry) = save(read().filterNot { it.matches(entry) })
    fun clear() = save(emptyList())

    private fun save(entries: List<Entry>) = prefs.edit {
        if (entries.isEmpty()) remove(source.key)
        else putString(source.key, json.encodeToString(entries))
    }

    companion object {
        const val MAX = 5
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(stored: String?): List<Entry> {
            if (stored == null) return emptyList()
            return runCatching { json.decodeFromString<List<Entry>>(stored).take(MAX) }.getOrDefault(emptyList())
        }

        fun withAdded(entries: List<Entry>, entry: Entry): List<Entry> =
            (listOf(entry) + entries.filterNot { it.matches(entry) }).take(MAX)
    }
}

/** Count the typed text after trimming so padding cannot trigger a broad lookup. */
internal const val MIN_SEARCH_LENGTH = 3
internal fun String.searchTerm(): String? = trim().takeIf { it.length >= MIN_SEARCH_LENGTH }
