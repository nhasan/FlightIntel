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

package com.nadmm.airports.datis

import android.content.Context
import com.nadmm.airports.utils.NetworkUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.time.Duration.Companion.minutes

internal data class DatisFeed(val reports: List<Datis>, val fetchedAt: Long)

internal object DatisRepository {
    private val lock = Mutex()

    suspend fun load(context: Context, location: String, force: Boolean): DatisFeed? =
        withContext(Dispatchers.IO) {
            val dir = context.getExternalFilesDir("datis") ?: return@withContext null
            lock.withLock {
                load(File(dir, "datis_$location.json"), location, force) { file ->
                    NetworkUtils.doHttpsGet(context, "api.flightintel.com", "/datis/$location", file)
                }
            }
        }

    /** A successful response replaces the entire set, including when the airport has no reports. */
    internal fun load(file: File, location: String, force: Boolean, download: (File) -> Boolean): DatisFeed? {
        fun read(source: File) = DatisFeed(DatisParser.parse(location, source.readText()), source.lastModified())

        val age = System.currentTimeMillis() - file.lastModified()
        if (!force && age in 0 until 5.minutes.inWholeMilliseconds) {
            try {
                return read(file)
            } catch (_: Exception) {
                // Replace a corrupt cache entry from the network.
            }
        }

        val temporary = File(file.parentFile, "${file.name}.part")
        return try {
            if (!download(temporary)) return null
            val feed = read(temporary)
            feed.takeIf { temporary.renameTo(file) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // NetworkUtils also throws Exception for non-OK HTTP responses.
            null
        } finally {
            temporary.delete()
        }
    }
}
