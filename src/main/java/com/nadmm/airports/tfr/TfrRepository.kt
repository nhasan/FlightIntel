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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.time.Duration.Companion.minutes

/** A normal five-minute cache hit is current. Only a failed refresh needs a warning. */
internal data class TfrFeed(val list: TfrList, val refreshFailed: Boolean = false) {
    fun nearby(search: TfrSearch, now: Long = System.currentTimeMillis()) = NearbyTfrSummary(
        count = search.nearby(list.entries, now).size,
        cachedAt = list.fetchTime.takeIf { refreshFailed },
    )
}

/** A missing count means we could not check the airport, even using saved data. */
internal data class NearbyTfrSummary(val count: Int?, val cachedAt: Long? = null)

/** Both the nationwide list and airport views use the same five-minute feed. */
internal object TfrRepository {
    private val lock = Mutex()
    private val cache = TfrCache()

    suspend fun load(context: Context, force: Boolean = false): TfrFeed? = withContext(Dispatchers.IO) {
        val dir = context.getExternalFilesDir("tfr") ?: return@withContext null
        lock.withLock {
            cache.load(dir, force) { target ->
                NetworkUtils.doHttpsGet(
                    context, "api.flightintel.com", "/tfrs", "include=schedules", target,
                    receiver = null, result = null, filter = null,
                )
            }
        }
    }

    suspend fun nearby(context: Context, search: TfrSearch, force: Boolean = false): NearbyTfrSummary {
        val feed = load(context, force) ?: return NearbyTfrSummary(count = null)
        return withContext(Dispatchers.Default) { feed.nearby(search) }
    }
}

/** Access is serialized by the repository. Never change the saved file's age on failure. */
internal class TfrCache {
    // Share parsed notices across screens, but keep refresh failure and visit state out of the cache.
    private class Snapshot(val file: File, val list: TfrList) {
        private val modified = file.lastModified()
        private val size = file.length()

        fun matches(saved: File) =
            file == saved && saved.isFile && saved.lastModified() == modified && saved.length() == size
    }

    private var memory: Snapshot? = null

    // Retry on the next screen even if a failed manual refresh left a young file.
    private var retry = false

    fun load(dir: File, force: Boolean, download: (File) -> Boolean): TfrFeed? {
        val file = File(dir, "tfr.json")
        val age = System.currentTimeMillis() - file.lastModified()
        if (!force && !retry && age in 0 until 5.minutes.inWholeMilliseconds) {
            saved(file)?.let { return TfrFeed(it) }
        }
        val latest = refresh(file, download)
        retry = latest == null
        if (latest == null) return saved(file)?.let { TfrFeed(it, refreshFailed = true) }
        memory = Snapshot(file, latest)
        return TfrFeed(latest)
    }

    private fun saved(file: File): TfrList? {
        memory?.takeIf { it.matches(file) }?.let { return it.list }
        val list = read(file)
        memory = list?.let { Snapshot(file, it) }
        return list
    }

    /** Only replace the cached JSON after parsing the complete download. */
    private fun refresh(file: File, download: (File) -> Boolean): TfrList? {
        val temporary = File(file.parentFile, "tfr.json.part")
        try {
            if (!download(temporary)) return null
            val list = read(temporary) ?: return null
            return list.takeIf { temporary.renameTo(file) }
        } catch (e: CancellationException) {
            throw e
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
}
