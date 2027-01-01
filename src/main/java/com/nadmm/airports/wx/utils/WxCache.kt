/*
 * FlightIntel for Pilots
 *
 * Copyright 2025-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.wx.utils

import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/**
 * Writes [obj] to [file] as JSON through a temporary file, so a write cut
 * short never leaves a partial file in its place.
 */
inline fun <reified T> writeJson(file: File, obj: T) {
    val temporary = File(file.parentFile, "${file.name}.part")
    try {
        temporary.writeText(Json.encodeToString(obj))
        if (!temporary.renameTo(file)) throw IOException("Unable to replace $file")
    } finally {
        temporary.delete()
    }
}

/**
 * The object saved in [file], or null when there is none. A file that can't
 * be read or decoded, such as one left empty, is deleted so it's fetched again.
 */
inline fun <reified T> readJsonOrNull(file: File): T? {
    if (!file.isFile) return null
    return try {
        Json.decodeFromString<T>(file.readText())
    } catch (_: IllegalArgumentException) {
        // Includes SerializationException
        file.delete()
        null
    } catch (_: IOException) {
        null
    }
}
