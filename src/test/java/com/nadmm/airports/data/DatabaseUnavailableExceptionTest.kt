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

package com.nadmm.airports.data

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseUnavailableExceptionTest {
    @Test
    fun queryOffTheMainThreadIsCancelledWithoutReachingTheCrashHandler() = runBlocking {
        val crashes = mutableListOf<Throwable>()
        // Like a screen's lifecycleScope
        val scope = CoroutineScope(SupervisorJob() + CoroutineExceptionHandler { _, e -> crashes += e })
        var shown = false
        val query = scope.launch {
            withContext(Dispatchers.IO) { throw DatabaseUnavailableException(DatabaseManager.DB_FADDS) }
            shown = true
        }
        query.join()
        assertTrue(query.isCancelled)
        assertFalse(shown)
        assertEquals(emptyList<Throwable>(), crashes)

        // The screen's other work carries on until it's closed
        val other = scope.launch { shown = true }
        other.join()
        assertTrue(shown)
    }
}
