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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class ProcedureFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val example = "%PDF-1.4\n1 0 obj\nendobj\n%%EOF\n"

    @Test
    fun refusesTruncatedPdfsAndSuccessfulResponsesThatAreNotCharts() {
        val paper = folder.newFile("chart.pdf")
        paper.writeText("%PDF-1.4\ninterrupted")
        assertNull(downloadedPath(folder.root, paper.name, ::completePdf))
        val html = downloadedPath(folder.root, paper.name, ::completePdf) {
            it.writeText("<p>Page not found</p>")
            true
        }
        assertNull(html)
        assertFalse(folder.root.resolve("chart.pdf.part").exists())
        val repaired = downloadedPath(folder.root, paper.name, ::completePdf) {
            it.writeText(example)
            true
        }
        assertEquals(paper.absolutePath, repaired)
        assertEquals(paper.absolutePath, downloadedPath(folder.root, paper.name, ::completePdf) {
            error("A valid copy is already saved")
        })
    }

    @Test
    fun aCancelledEntryRemovesThePartialTransferAndLeavesCompletedFilesAlone() {
        val directory = folder.newFolder("2613", "SW-2")
        val files = ProcedureFiles(directory)
        val saved = directory.resolve("saved.PDF").apply { writeText(example) }
        val partial = directory.resolve("chart.PDF.part")
        assertThrows(CancellationException::class.java) {
            files.download("chart.PDF") {
                partial.writeText("%PDF-1.4")
                throw CancellationException("Airport changed")
            }
        }
        assertFalse(partial.exists())
        assertNull(files.saved("chart.PDF"))
        assertEquals(saved.absolutePath, files.saved(saved.name))
    }

    @Test
    fun aMissingDirectoryNeverDownloadsOrDeletesAndCanBeRetried() = runBlocking {
        assertNull(withProcedureFiles<String>(null, "2613", "SW-2") { error("No storage") })
        assertNull(withProcedureFiles<String>(folder.root, "2613", "..") { error("Invalid volume") })
        assertTrue(withProcedureFiles(folder.root, "2613", "SW-2") { saved("missing.PDF") == null } == true)
    }

    @Test
    fun volumeChecksAreReadOnlyAndIgnoreUnpublishedAndIncompleteFiles() = runBlocking {
        val volume = ChartVolume("SW-2", setOf("chart.PDF", "invalid.PDF", "partial.PDF", "missing.PDF"))
        assertNull(savedVolumeFiles(null, "2613", volume))
        assertEquals(emptyMap<String, Long>(), savedVolumeFiles(folder.root, "2613", volume))
        assertTrue(folder.root.listFiles()!!.isEmpty())
        val directory = folder.newFolder("2613", "SW-2")
        val chart = directory.resolve("chart.PDF").apply { writeText(example) }
        directory.resolve("invalid.PDF").writeText("<html>error</html>")
        directory.resolve("partial.PDF").writeText("%PDF-1.4\n")
        directory.resolve("old.PDF").writeText(example)
        directory.resolve("missing.PDF.part").writeText(example)
        assertEquals(mapOf(chart.name to chart.length()), savedVolumeFiles(folder.root, "2613", volume))
        folder.root.resolve("2613/SW-1").writeText("directory unavailable")
        assertNull(savedVolumeFiles(folder.root, "2613", ChartVolume("SW-1", emptySet())))
    }

    @Test
    fun aFutureOrExpiredCatalogCannotEvictCurrentChartsOrPreloadedVolumes() = runBlocking {
        val cycle = ProcedureCycle(
            "2613", Instant.parse("2026-12-24T09:01:00Z"), Instant.parse("2027-01-21T09:01:00Z"),
        )
        val previous = folder.newFolder("2612", "NE-2")
        val current = folder.newFolder("2613", "NE-2")
        val extra = folder.newFolder("other")
        val upcoming = requireNotNull(chartCycleDirectory(folder.root, "2701"))
        retireOldProcedures(folder.root, cycle, cycle.starts.minusSeconds(1))
        retireOldProcedures(folder.root, cycle, cycle.expires)
        retireOldProcedures(folder.root, cycle.copy(code = "9913"), cycle.starts)
        assertTrue(previous.exists())
        assertTrue(current.exists())
        retireOldProcedures(folder.root, cycle, cycle.starts)
        assertFalse(previous.exists())
        assertTrue(current.exists())
        assertTrue(upcoming.exists())
        assertTrue(extra.exists())
    }

    @Test
    fun confirmsDeletionOnlyAfterRemovingTheFileAndKeepsSharedLegends() = runBlocking {
        val cycle = folder.newFolder("2613")
        val volume = cycle.resolve("SW-2").also { it.mkdir() }
        val chart = volume.resolve("chart.PDF").apply { writeText(example) }
        val legends = cycle.resolve(LEGENDS).apply { writeText(example) }
        val blocked = volume.resolve("directory.PDF").apply { mkdir() }
        val result = withProcedureFiles(folder.root, "2613", "SW-2") {
            assertEquals(chart.absolutePath, saved(chart.name))
            assertEquals(legends.absolutePath, saved(LEGENDS))
            assertFalse(delete(LEGENDS))
            assertFalse(delete(blocked.name))
            assertFalse(delete("../$LEGENDS"))
            assertTrue(delete(chart.name))
            assertNull(saved(chart.name))
            assertTrue(delete(chart.name))
            assertTrue(legends.isFile)
            true
        }
        assertEquals(true, result)
    }
}
