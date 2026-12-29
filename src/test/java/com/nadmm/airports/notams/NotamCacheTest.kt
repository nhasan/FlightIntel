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

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class NotamCacheTest {
    @get:Rule val folder = TemporaryFolder()
    private val cache = NotamCache()
    private val file get() = File(folder.root, "NOTAM_TTN.json")
    private val valid = """[{"classification":"DOM","notamID":"12/555","text":"RWY 06 CLSD"}]"""

    private fun load(force: Boolean = false, fetch: (File) -> Boolean): NotamResult = runBlocking {
        cache.load(folder.root, "TTN", force, fetch)
    }

    private fun install(text: String = valid) = load(true) { it.writeText(text); true } as NotamResult.Loaded

    @Test fun freshFileReusesTheSameDecodedFeedAndARefreshCanReplaceItWithNoNotices() {
        val first = install()
        assertEquals("12/555", first.notams.single().notamID)
        assertSame(first, load { error("Unexpected fetch") })
        val empty = install("[]")
        assertTrue(empty.notams.isEmpty())
        assertNull(empty.error)
        assertSame(empty, load { error("Empty is valid") })
        assertEquals("[]", file.readText())
    }

    @Test fun malformedOrInterruptedDownloadsKeepTheReadableCopyAndOriginalTimeUntilRetry() {
        val first = install()
        for (failure in listOf<(File) -> Boolean>(
            { it.writeText("[null]"); true },
            { it.writeText("[{}] {}"); true },
            { it.writeText("["); throw IOException("Interrupted") },
            { false },
        )) {
            val saved = load(true, failure) as NotamResult.Loaded
            assertTrue(!saved.error.isNullOrBlank())
            assertEquals(first.fetchedAt, saved.fetchedAt)
            assertEquals(first.fetchedAt.toEpochMilli(), file.lastModified())
            assertEquals(valid, file.readText())
            assertEquals(listOf(file), folder.root.listFiles()?.toList())
        }
        val retried = load { it.writeText("[]"); true } as NotamResult.Loaded
        assertNull(retried.error)
        assertTrue(retried.notams.isEmpty())
    }

    @Test fun oldCopiesHaveAnExplicitOfflineLimitAndBadFilesCannotMaskANewRequest() {
        val first = install()
        assertTrue(file.setLastModified(System.currentTimeMillis() - 16.minutes.inWholeMilliseconds))
        val saved = load { false } as NotamResult.Loaded
        assertNotSame(first, saved)
        assertTrue(!saved.error.isNullOrBlank())
        assertEquals(file.lastModified(), saved.fetchedAt.toEpochMilli())
        assertTrue(file.setLastModified(System.currentTimeMillis() - 25.hours.inWholeMilliseconds))
        assertTrue(load { false } is NotamResult.Failed)
        assertFalse(file.exists())
        file.writeText("[null]")
        val replaced = load { it.writeText(valid); true } as NotamResult.Loaded
        assertEquals("12/555", replaced.notams.single().notamID)
        assertNull(replaced.error)
    }

    @Test fun cancellationClearsThePendingRequestAndThePartialFile() {
        val first = install()
        assertThrows(CancellationException::class.java) {
            load(true) { it.writeText("["); throw CancellationException("Leaving") }
        }
        assertSame(first, load { error("Unexpected fetch") })
        assertEquals(listOf(file), folder.root.listFiles()?.toList())
        assertTrue(install("[]").notams.isEmpty())
    }
}
