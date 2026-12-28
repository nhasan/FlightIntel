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

package com.nadmm.airports.aeronav

import com.nadmm.airports.utils.downloadedPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.time.Duration.Companion.days

class ChartFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val example = "%PDF-1.4\n1 0 obj\nendobj\n%%EOF\n"
    private val sfo = classBGraphics(listOf("SFO")).single()

    @Test
    fun unavailableStorageNeverProducesARelativePathOrStartsADownload() {
        for (root in listOf(null, folder.newFile(), folder.root.resolve("missing"))) {
            val cycle = chartCycleDirectory(root, "2612")
            assertNull(cycle)
            assertNull(downloadedPath(cycle, "page.pdf") { error("No storage") })
            assertEquals(PublicationError.STORAGE, publicationFile(root, sfo, 0) { error("No storage") })
        }
    }

    @Test
    fun failedAndEmptyDownloadsDoNotReachTheViewerOrPoisonTheRetry() {
        val cycle = requireNotNull(chartCycleDirectory(folder.root, "2612"))
        val file = cycle.resolve("page.pdf")
        assertNull(downloadedPath(cycle, file.name) { it.writeText("partial"); false })
        assertNull(downloadedPath(cycle, file.name) { it.createNewFile() })
        assertNull(downloadedPath(cycle, file.name))
        assertTrue(cycle.listFiles()!!.isEmpty())

        val path = downloadedPath(cycle, file.name) { it.writeText("complete"); true }
        assertEquals(file.absolutePath, path)
        assertEquals(path, downloadedPath(cycle, file.name) { error("Already downloaded") })
        assertEquals("complete", file.readText())
    }

    @Test
    fun classBExpiresOnlyAfterOneDayAndCleansOtherGraphicsOnTheSameRequest() {
        val now = 1_800_000_000_000L
        val cutoff = now - 1.days.inWholeMilliseconds
        val graphic = folder.newFile(sfo.name).apply {
            writeText(example)
            assertTrue(setLastModified(cutoff))
        }
        val other = folder.newFile("BOS.pdf").apply { assertTrue(setLastModified(cutoff - 1000)) }
        val saved = PublicationFile.Saved(graphic.absolutePath, cutoff)
        assertEquals(saved, publicationFile(folder.root, sfo, now) { error("Exactly one day old") })
        assertFalse(other.exists())
        assertEquals(PublicationFile.Stale, sfo.displayFile(saved, now + 1))
        assertEquals(PublicationFile.Stale, publicationFile(folder.root, sfo, now + 1))
        assertTrue(graphic.exists())
        val result = publicationFile(folder.root, sfo, now + 1000) {
            assertFalse(graphic.exists())
            it.writeText(example)
            null
        }
        assertEquals(graphic.absolutePath, (result as PublicationFile.Saved).path)
        assertEquals(example, graphic.readText())
    }

    @Test fun transfersCheckLengthsAndReportProgressOnlyWithAKnownTotal() {
        val input = ByteArray(32 * 1024) { it.toByte() }
        val events = mutableListOf<Int>()
        fun copy(length: Long): PublicationError? {
            events.clear()
            val output = ByteArrayOutputStream()
            val result = copyPdf(input.inputStream(), output, length) { events += it }
            assertTrue(input.contentEquals(output.toByteArray()))
            return result
        }
        assertNull(copy(input.size.toLong()))
        assertEquals(listOf(25, 50, 75, 99), events)
        assertNull(copy(-1))
        assertTrue(events.isEmpty())
        assertEquals(PublicationError.INCOMPLETE, copy(input.size - 1L))
        assertEquals(PublicationError.INCOMPLETE, copy(input.size + 1L))
        assertEquals(PublicationError.INCOMPLETE, copyPdf("".byteInputStream(), ByteArrayOutputStream(), -1) {})
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("Interrupted")
        }
        assertEquals(PublicationError.TRANSFER, copyPdf(broken, ByteArrayOutputStream(), 1024) {})
    }
}
