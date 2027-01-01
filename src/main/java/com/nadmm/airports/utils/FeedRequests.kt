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

package com.nadmm.airports.utils

import kotlinx.coroutines.CompletableDeferred

/** Join concurrent reads by file. A manual refresh arriving during a disk read upgrades it
 * to a download. Only the caller doing the blocking IO owns the request, never a waiting screen. */
internal class FeedRequests<T> {
    private class Request<T>(var force: Boolean) {
        val result = CompletableDeferred<T>()
    }

    private val pending = mutableMapOf<String, Request<T>>()

    suspend fun load(
        key: String, force: Boolean, cached: () -> T?, download: () -> T,
    ): T {
        val request = Request<T>(force)
        val active = synchronized(pending) {
            pending.getOrPut(key) { request }.also { if (force) it.force = true }
        }
        if (active !== request) return active.result.await()
        try {
            val saved = if (force) null else cached()
            // Commit a cache hit and stop accepting new waiters in the same critical section.
            val result = if (saved != null && acceptCached(key, request)) saved else download()
            request.result.complete(result)
            return result
        } catch (e: Throwable) {
            request.result.completeExceptionally(e)
            throw e
        } finally {
            synchronized(pending) { pending.remove(key, request) }
        }
    }

    private fun acceptCached(key: String, request: Request<T>) = synchronized(pending) {
        !request.force && pending.remove(key, request)
    }
}
