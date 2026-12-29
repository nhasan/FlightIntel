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

import android.content.Context
import android.text.format.DateUtils
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.SystemUtils
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What [NotamRepository.load] got */
sealed interface NotamResult {
    /** [notams] as of [fetchedAt]; [error] says why newer ones couldn't be had, when they couldn't */
    data class Loaded(val notams: List<Notam>, val fetchedAt: Instant, val error: String? = null) : NotamResult {
        // Details and the list can decode the same large airport at once. Only share the
        // complete airport rows. Each navaid must apply its own equipment and ID checks.
        private var airport: Pair<String, List<NotamItem>>? = null

        @Synchronized
        internal fun items(target: NotamTarget): List<NotamItem> {
            if (target.navaidType != null) return target.items(notams)
            airport?.takeIf { it.first == target.location }?.let { return it.second }
            return target.items(notams).also { airport = target.location to it }
        }
    }

    /** None could be had, for the reason in [error] */
    data class Failed(val error: String) : NotamResult
}

/** Join concurrent reads by location. A manual refresh arriving during a disk read upgrades it
 * to a download. Only the caller doing the blocking IO owns the request, never a waiting screen. */
internal class NotamRequests {
    private class Request(var force: Boolean) {
        val result = CompletableDeferred<NotamResult>()
    }

    private val pending = mutableMapOf<String, Request>()

    suspend fun load(
        location: String, force: Boolean, cached: () -> NotamResult.Loaded?, download: () -> NotamResult,
    ): NotamResult {
        val request = Request(force)
        val active = synchronized(pending) {
            pending.getOrPut(location) { request }.also { if (force) it.force = true }
        }
        if (active !== request) return active.result.await()
        try {
            val saved = if (force) null else cached()
            // Commit a cache hit and stop accepting new waiters in the same critical section.
            val useSaved = saved != null && synchronized(pending) {
                !request.force && pending.remove(location, request)
            }
            val result = if (useSaved) checkNotNull(saved) else download()
            request.result.complete(result)
            return result
        } catch (e: Throwable) {
            request.result.completeExceptionally(e)
            throw e
        } finally {
            synchronized(pending) { pending.remove(location, request) }
        }
    }
}

/** All disk and network requests run off the main thread, including the first cache lookup. */
internal class NotamRepository(private val context: Context) {
    private val cache = NotamCache()

    suspend fun load(location: String, force: Boolean): NotamResult = withContext(Dispatchers.IO) {
        try {
            // Resolve the directory on every access, including a retry after storage recovery.
            cache.load(SystemUtils.getCacheDir(context, "notam"), location, force) { file ->
                val url = URL("https://api.flightintel.com/notams/$location")
                NetworkUtils.doHttpGet(context, url, file, null, null, null)
            }
        } catch (_: SecurityException) {
            NotamResult.Failed("Check available storage and try again.")
        }
    }
}

/** Reuse one parsed copy per airport visit. Match the file before trusting its contents or age. */
internal class NotamCache {
    private class Snapshot(val file: File, val feed: NotamResult.Loaded) {
        private val size = file.length()

        fun matches(saved: File) = saved == file && saved.isFile && saved.length() == size &&
            saved.lastModified() == feed.fetchedAt.toEpochMilli()
    }

    @Volatile private var latest: Snapshot? = null

    suspend fun load(dir: File, location: String, force: Boolean, download: (File) -> Boolean): NotamResult {
        removeOld(dir)
        val file = File(dir, "NOTAM_$location.json")
        return requests.load(file.absolutePath, force, cached = {
            saved(file, MAX_AGE)?.takeIf { it.error == null }
        }) {
            refresh(file, download).also { if (it is NotamResult.Loaded) latest = Snapshot(file, it) }
        }
    }

    private fun saved(file: File, maxAge: Long): NotamResult.Loaded? {
        if (!file.isFile || System.currentTimeMillis() - file.lastModified() !in 0 until maxAge) return null
        latest?.takeIf { it.matches(file) }?.let { return it.feed }
        return readOrNull(file)?.also { latest = Snapshot(file, it) }
    }

    private fun refresh(file: File, fetch: (File) -> Boolean): NotamResult {
        fun failed(reason: String) = saved(file, MAX_KEEP)?.copy(error = reason) ?: NotamResult.Failed(reason)
        val download = try {
            File.createTempFile(file.name, ".part", file.parentFile)
        } catch (_: IOException) {
            return failed("Check available storage and try again.")
        } catch (_: SecurityException) {
            return failed("Check available storage and try again.")
        }
        return try {
            if (!fetch(download)) return failed("No internet connection.")
            val loaded = readOrNull(download) ?: return failed("The response couldn’t be read.")
            if (!download.renameTo(file)) return failed("Check available storage and try again.")
            loaded
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            failed(notamFailure(e))
        } finally {
            download.delete()
        }
    }

    private fun readOrNull(file: File): NotamResult.Loaded? = try {
        if (!file.exists()) null
        else NotamResult.Loaded(file.inputStream().use(NotamParser::parse), Instant.ofEpochMilli(file.lastModified()))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Copies too old to serve even when no newer one can be had */
    private fun removeOld(dir: File) {
        val now = System.currentTimeMillis()
        dir.listFiles()?.filter { now - it.lastModified() > MAX_KEEP }?.forEach { it.delete() }
    }

    companion object {
        private val requests = NotamRequests()
        private const val MAX_AGE = 15 * DateUtils.MINUTE_IN_MILLIS
        private const val MAX_KEEP = DateUtils.DAY_IN_MILLIS
    }
}

internal fun notamFailure(error: Exception) = when (error) {
    is UnknownHostException, is ConnectException -> "Check your internet connection and try again."
    is SocketTimeoutException -> "The NOTAM service took too long to respond."
    is SecurityException, is FileNotFoundException -> "Check available storage and try again."
    else -> "The NOTAM service is unavailable. Try again later."
}
