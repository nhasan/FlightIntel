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
import com.nadmm.airports.utils.FeedRequests
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.SystemUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
internal data class NearbyTfrSummary(
    val count: Int?, val cachedAt: Long? = null, val missingPosition: Boolean = false,
)

/** Both the nationwide list and airport views use the same five-minute feed. */
internal object TfrRepository {
    private val cache = TfrCache()

    suspend fun load(context: Context, force: Boolean = false): TfrFeed? = withContext(Dispatchers.IO) {
        try {
            cache.load(SystemUtils.getCacheDir(context, "tfr"), force) { target ->
                NetworkUtils.doHttpsGet(
                    context, "api.flightintel.com", "/tfrs", "include=schedules", target,
                    receiver = null, result = null, filter = null,
                )
            }
        } catch (_: SecurityException) {
            null
        }
    }
}

/** Join overlapping reads and refreshes. Never change the saved file's age on failure. */
internal class TfrCache {
    // Share parsed notices across screens, but keep refresh failure and visit state out of the cache.
    private class Snapshot(val file: File, val list: TfrList) {
        private val modified = file.lastModified()
        private val size = file.length()

        fun matches(saved: File) =
            file == saved && saved.isFile && saved.lastModified() == modified && saved.length() == size
    }

    private val requests = FeedRequests<TfrFeed?>()
    @Volatile private var memory: Snapshot? = null

    // Retry on the next screen even if a failed manual refresh left a young file.
    @Volatile private var retry = false

    suspend fun load(dir: File, force: Boolean, download: (File) -> Boolean): TfrFeed? {
        val file = File(dir, "tfr.json")
        return requests.load(file.absolutePath, force, cached = {
            val age = System.currentTimeMillis() - file.lastModified()
            if (!retry && age in 0 until 5.minutes.inWholeMilliseconds) saved(file)?.let(::TfrFeed) else null
        }) {
            val previous = saved(file)
            val latest = refresh(file, previous?.fetchTime, download)
            retry = latest == null
            if (latest == null) previous?.let { TfrFeed(it, refreshFailed = true) }
            else {
                memory = Snapshot(file, latest)
                TfrFeed(latest)
            }
        }
    }

    private fun saved(file: File): TfrList? {
        memory?.takeIf { it.matches(file) }?.let { return it.list }
        val list = read(file)
        memory = list?.let { Snapshot(file, it) }
        return list
    }

    /** Only replace the cached JSON after parsing the complete download. */
    private fun refresh(file: File, previous: Long?, download: (File) -> Boolean): TfrList? {
        val temporary = File(file.parentFile, "tfr.json.part")
        try {
            if (!download(temporary)) return null
            val list = read(temporary) ?: return null
            if (previous != null && list.fetchTime < previous) return null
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
