/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import android.content.Context
import com.nadmm.airports.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.time.Duration.Companion.minutes

/** Both the nationwide list and airport views use the same five-minute feed. */
internal object TfrRepository {
    private val lock = Mutex()

    suspend fun load(context: Context, force: Boolean = false): TfrList? = withContext(Dispatchers.IO) {
        val dir = context.getExternalFilesDir("tfr") ?: return@withContext null
        lock.withLock {
            cachedList(dir, force) { target ->
                NetworkUtils.doHttpsGet(
                    context, "api.flightintel.com", "/tfrs", "include=schedules", target,
                    receiver = null, result = null, filter = null,
                )
            }
        }
    }

    /** Only replace the cached JSON after parsing the complete download. */
    internal fun cachedList(dir: File, force: Boolean, download: (File) -> Boolean): TfrList? {
        val file = File(dir, "tfr.json")
        if (!force && System.currentTimeMillis() - file.lastModified() in 0 until 5.minutes.inWholeMilliseconds) {
            read(file)?.let { return it }
        }
        val temporary = File(dir, "tfr.json.part")
        try {
            if (!download(temporary)) return null
            val list = read(temporary) ?: return null
            return list.takeIf { temporary.renameTo(file) }
        } catch (_: Exception) {
            // NetworkUtils also throws Exception for non-OK HTTP responses.
            return null
        } finally {
            temporary.delete()
        }
    }

    private fun read(file: File): TfrList? = try {
        file.takeIf { it.isFile }?.let(TfrParser::parse)
    } catch (_: Exception) {
        null
    }

    suspend fun nearby(context: Context, search: TfrSearch, force: Boolean = false): List<NearbyTfr>? {
        val list = load(context, force) ?: return null
        return withContext(Dispatchers.Default) { search.nearby(list.entries) }
    }
}
