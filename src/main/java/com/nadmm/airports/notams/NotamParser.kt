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

import com.google.gson.GsonBuilder
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import java.io.InputStream
import java.io.InputStreamReader
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** Reads the NOTAMs FlightIntel-api sends: a JSON list of them. */
object NotamParser {
    private val gson = GsonBuilder()
        .registerTypeAdapter(Int::class.javaPrimitiveType, IntTypeAdapter())
        .registerTypeAdapter(Int::class.javaObjectType, IntTypeAdapter())
        .registerTypeAdapter(OffsetDateTime::class.java, DateTypeAdapter())
        .create()

    fun parse(input: InputStream): List<Notam> =
        JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
            val notams = ArrayList<Notam>()
            reader.beginArray()
            while (reader.hasNext()) {
                // Reject null entries before a temporary download can replace the readable feed.
                require(reader.peek() == JsonToken.BEGIN_OBJECT) { "Expected a NOTAM object" }
                notams += gson.fromJson<Notam>(reader, Notam::class.java)
            }
            reader.endArray()
            require(reader.peek() == JsonToken.END_DOCUMENT) { "Unexpected data after NOTAM list" }
            notams
        }

    /** Reads a number given as a string, an empty one as 0 */
    private class IntTypeAdapter : TypeAdapter<Int?>() {
        override fun read(reader: JsonReader): Int? {
            if (reader.peek() == JsonToken.NULL) {
                reader.nextNull()
                return null
            }
            return reader.nextString().toIntOrNull() ?: 0
        }

        override fun write(out: JsonWriter, value: Int?) {}
    }

    /** Reads a time, one that isn't as null */
    private class DateTypeAdapter : TypeAdapter<OffsetDateTime?>() {
        override fun read(reader: JsonReader): OffsetDateTime? {
            if (reader.peek() == JsonToken.NULL) {
                reader.nextNull()
                return null
            }
            return try {
                OffsetDateTime.parse(reader.nextString())
            } catch (_: DateTimeParseException) {
                null
            }
        }

        override fun write(out: JsonWriter, value: OffsetDateTime?) {}
    }
}
