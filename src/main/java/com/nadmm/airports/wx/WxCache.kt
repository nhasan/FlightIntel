/*
 * FlightIntel for Pilots
 *
 * Copyright 2025 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.wx

import android.content.Context
import android.text.format.DateUtils
import android.util.Log
import com.nadmm.airports.utils.SystemUtils
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.Date

class WxCache(
    val context: Context,
    val serviceName: String,
    val maxAgeMillis: Long = DEFAULT_CACHE_AGE_MILLIS
    ) {
    // The app cache stands in while shared storage is unavailable
    private val dataDirectory: File = SystemUtils.getCacheDir(context, "wx/$serviceName")

    init {
        // Ensure the directory exists
        if (!dataDirectory.exists()) {
            dataDirectory.mkdirs()
        }
        // Remove any old files from cache first
        cleanupCache()
    }

    private fun cleanupCache() {
        // Delete all files that are older
        val files = dataDirectory.listFiles() ?: return
        val now = Date()
        for (file in files) {
            val age = now.time - file.lastModified()
            if (age > maxAgeMillis) {
                Log.d(TAG, "Deleting aged cached file: ${file.name}")
                file.delete()
            }
        }
    }

    fun getFile(filename: String): File {
        return File(dataDirectory, filename)
    }

    fun createTempFile(): File {
        return File.createTempFile(serviceName, ".tmp", dataDirectory).apply {
            deleteOnExit() // Ensure the temp file is deleted when the JVM exits
        }
    }

    fun getCachedFile(stationId: String): File {
        return getFile("${serviceName}_${stationId}.json")
    }

    inline fun <reified T> serializeObject(obj: T, stationId: String) {
        writeJson(getCachedFile(stationId), obj)
    }

    inline fun <reified T> deserializeObject(stationId: String): T? =
        readJsonOrNull(getCachedFile(stationId))

    companion object {
        const val TAG = "WxCache"
        // Default cache age is 3 hours
        const val DEFAULT_CACHE_AGE_MILLIS = 3 * DateUtils.HOUR_IN_MILLIS
    }
}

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
