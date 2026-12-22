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
import kotlin.time.Duration.Companion.days

class ChartFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun unavailableStorageNeverProducesARelativePathOrStartsADownload() {
        for (root in listOf(null, folder.newFile(), folder.root.resolve("missing"))) {
            val cycle = chartCycleDirectory(root, "2612")
            assertNull(cycle)
            assertNull(downloadedPath(cycle, "page.pdf") { error("No storage") })
            assertNull(classBGraphicPath(root, "SFO.pdf") { error("No storage") })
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
        val graphic = folder.newFile("SFO.pdf").apply {
            writeText("saved")
            assertTrue(setLastModified(cutoff))
        }
        val other = folder.newFile("BOS.pdf").apply { assertTrue(setLastModified(cutoff - 1000)) }
        assertEquals(graphic.absolutePath, classBGraphicPath(folder.root, graphic.name, now) {
            error("Exactly one day old")
        })
        assertFalse(other.exists())

        val path = classBGraphicPath(folder.root, graphic.name, now + 1000) {
            assertFalse(graphic.exists())
            it.writeText("updated")
            true
        }
        assertEquals(graphic.absolutePath, path)
        assertEquals("updated", graphic.readText())
    }
}
