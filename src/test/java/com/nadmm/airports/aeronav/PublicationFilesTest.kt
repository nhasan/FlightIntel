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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class PublicationFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val cycle = requireNotNull(chartCycle("24DEC2026", "0901Z 12/24/26", "0901Z 02/18/27"))
    private val now = cycle.starts.toEpochMilli()
    private val page = supplementIndex(cycle, listOf("sw_275_24DEC2026.pdf")).pages.single()
    private val graphic = classBGraphics(listOf("SFO")).single()
    private val sample = "%PDF-1.7\nExample\n%%EOF\n"

    @Test fun aReadOnlyCheckAndFailedReplacementProtectThePreviousEditionAndPreload() {
        val previous = folder.newFolder("29OCT2026")
        val upcoming = folder.newFolder("18FEB2027")
        val other = folder.newFolder("unrelated")
        assertEquals(PublicationFile.Missing, publicationFile(folder.root, page, now))
        val current = folder.root.resolve(cycle.code)
        assertFalse(current.exists())
        for (invalid in listOf("", "HTML error", "%PDF-1.7\ntruncated")) {
            assertEquals(PublicationError.INCOMPLETE, publicationFile(folder.root, page, now) {
                it.writeText(invalid)
                null
            })
            assertTrue(previous.exists())
            assertTrue(current.listFiles()!!.isEmpty())
        }
        val result = publicationFile(folder.root, page, now) {
            it.writeText(sample)
            null
        }
        assertEquals(current.resolve(page.name).absolutePath, (result as PublicationFile.Saved).path)
        assertFalse(previous.exists())
        assertTrue(upcoming.exists())
        assertTrue(other.exists())
        assertEquals(result, publicationFile(folder.root, page, now) { error("Already saved") })
    }

    @Test fun onlyACurrentMatchingCycleCanCleanUp() {
        val previous = folder.newFolder("29OCT2026")
        for (time in listOf(now - 1, cycle.expires.toEpochMilli())) {
            assertTrue(publicationFile(folder.root, page, time) {
                it.writeText(sample)
                null
            } is PublicationFile.Saved)
            assertTrue(previous.exists())
        }
        val wrong = page.copy(cycle = cycle.copy(code = "18FEB2027"))
        publicationFile(folder.root, wrong, now) { it.writeText(sample); null }
        assertTrue(previous.exists())
    }

    @Test fun interruptedTransfersAndDiskErrorsCanBeRetriedWithoutOpeningAnInvalidFile() {
        val damaged = folder.newFile(graphic.name).apply { writeText("%PDF-1.7\nbroken") }
        assertEquals(PublicationFile.Missing, publicationFile(folder.root, graphic, now))
        assertEquals(PublicationError.TRANSFER, publicationFile(folder.root, graphic, now) {
            it.writeText(sample)
            PublicationError.TRANSFER
        })
        assertEquals(PublicationError.STORAGE, publicationFile(folder.root, graphic, now) { throw IOException() })
        assertFalse(folder.root.resolve(graphic.name + ".part").exists())
        assertEquals("%PDF-1.7\nbroken", damaged.readText())
        val saved = publicationFile(folder.root, graphic, now) { it.writeText(sample); null }
        assertTrue(saved is PublicationFile.Saved)
        assertEquals("Open", saved.action(offline = true))
        assertEquals("Retry", PublicationError.TRANSFER.action(offline = false))
        assertNull(PublicationError.TRANSFER.action(offline = true))
        assertNull(PublicationFile.Missing.action(offline = true))
        assertEquals("Retry", PublicationError.STORAGE.action(offline = true))
        assertEquals("Download", PublicationFile.Stale.action(offline = false))
        assertNull(PublicationFile.Stale.action(offline = true))
    }

    @Test fun publicationRowHasNoActionUntilTheTransferHasFinished() {
        assertEquals("Download", PublicationFile.Missing.action(offline = false))
        for (percent in listOf(null, 0, 42, 100)) {
            val transfer = PublicationFile.Transferring(percent)
            assertNull(transfer.action(offline = false))
            assertNull(transfer.action(offline = true))
        }
        assertEquals("Retry", PublicationError.INCOMPLETE.action(offline = false))
        assertEquals("Open", PublicationFile.Saved(page.name, now).action(offline = true))
    }

    @Test fun lateCompletionCannotLaunchAnotherDocumentOrReopenAfterLeaving() {
        val initial = PublicationState(files = listOf(page, graphic).associateWith { PublicationFile.Missing })
        val downloading = initial.request(page)
        assertSame(downloading, downloading.request(page))
        val second = downloading.request(graphic)
        val saved = PublicationFile.Saved("example", now)
        assertNull(second.update(page, saved).viewer)
        val ready = second.update(graphic, saved)
        assertEquals(graphic, ready.update(page, saved).viewer)
        assertNull(second.copy(pending = null).update(graphic, saved).viewer)
        assertNull(second.update(graphic, PublicationError.TRANSFER).pending)
        assertSame(initial, initial.update(page, saved))
        assertSame(initial, initial.request(graphic.copy(name = "other.pdf")))
    }

    @Test fun refreshingDuringATransferKeepsProgressButChangingEditionsDropsTheOldRequest() {
        val index = SupplementIndex(cycle, listOf(page))
        val missing = mapOf(page to PublicationFile.Missing)
        val initial = PublicationState(true, index, missing)
        val progress = initial.request(page).update(page, PublicationFile.Transferring(30))
        assertEquals(progress, progress.inspected(index, missing, initial))
        val saved = progress.update(page, PublicationFile.Saved("example", now))
        assertEquals(page, saved.inspected(index, missing, progress).viewer)
        val replaced = saved.inspected(null, emptyMap(), saved)
        assertNull(replaced.viewer)
        assertNull(replaced.pending)
        assertFalse(replaced.canRequest(page))
    }

    @Test fun losingAFileOnReturnDoesNotBlockRedownloadingIt() {
        val index = SupplementIndex(cycle, listOf(page))
        val initial = PublicationState(true, index, mapOf(page to PublicationFile.Saved("example", now)), page)
        val missing = initial.inspected(index, mapOf(page to PublicationFile.Missing), initial)
        assertNull(missing.viewer)
        assertTrue(missing.canRequest(page))
        val storage = missing.inspected(index, mapOf(page to PublicationError.STORAGE), missing)
        assertEquals(PublicationFile.Missing, storage.inspected(index, missing.files, storage).files[page])
    }
}
