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
import com.nadmm.airports.utils.SystemUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.time.Duration.Companion.minutes

internal data class DatisFeed(val reports: List<Datis>, val fetchedAt: Long)

private fun isFresh(fetchedAt: Long, now: Long) = now - fetchedAt in 0 until 5.minutes.inWholeMilliseconds

internal data class DatisState(
    val expanded: Boolean = false,
    val feed: DatisFeed? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
) {
    // Reopening a fresh report must not dismiss a failed refresh warning by rereading the same file.
    fun needsLoad(force: Boolean, now: Long = System.currentTimeMillis()) =
        force || feed == null || !isFresh(feed.fetchedAt, now)

    fun completed(result: DatisFeed?) = copy(
        feed = result ?: feed,
        loading = false,
        failed = result == null,
    )
}

internal object DatisRepository {
    private val lock = Mutex()

    suspend fun load(context: Context, location: String, force: Boolean): DatisFeed? =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val directory = SystemUtils.getCacheDir(context, "datis")
                load(directory, location, force) { file ->
                    NetworkUtils.doHttpsGet(context, "api.flightintel.com", "/datis/$location", file)
                }
            }
        }

    /** A successful response replaces the entire set, including when the airport has no reports. */
    internal fun load(directory: File, location: String, force: Boolean, download: (File) -> Boolean): DatisFeed? {
        val file = File(directory, "datis_$location.json")
        fun read(source: File) = DatisFeed(DatisParser.parse(location, source.readText()), source.lastModified())

        if (!force && isFresh(file.lastModified(), System.currentTimeMillis())) {
            try {
                return read(file)
            } catch (_: Exception) {
                // Replace a corrupt cache entry from the network.
            }
        }

        val temporary = File(directory, "${file.name}.part")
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
