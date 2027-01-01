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

package com.nadmm.airports.scratchpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScratchPadFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val template = ScratchPadTemplate.BLANK

    @Test
    fun onlyAnAccessibleDirectoryCanYieldANewEditablePad() {
        assertNull(readScratchPad<String>(null, template) { error("No image") })
        assertNull(readScratchPad<String>(folder.root.resolve("missing"), template) { error("No image") })
        val [pad, ink] = requireNotNull(readScratchPad(folder.root, template) { it.decodeToString() })
        assertTrue(pad.isEmpty)
        assertNull(ink)
    }

    @Test
    fun failedReadLeavesThePadOutOfTheSaveSetUntilRetry() {
        val file = folder.newFile(template.fileName).apply { writeText("strokes 1\n2.0 3.0 4.0\n") }
        val saved = folder.root.resolve("saved")
        assertTrue(file.renameTo(saved))
        // A directory at the listed path makes the actual read throw, even as root.
        assertTrue(file.mkdir())
        assertNull(readScratchPad<String>(folder.root, template) { error("No image") })
        assertTrue(file.delete())
        assertTrue(saved.renameTo(file))

        val [pad, _] = requireNotNull(readScratchPad(folder.root, template) { it.decodeToString() })
        assertEquals(file.readText(), pad.save())
        pad.add(Stroke(floatArrayOf(5f, 6f), 2f))
        assertEquals(2, ScratchPadStrokes.parse(pad.save()).size)
    }

    @Test
    fun unreadableImageLeavesThePadUnreadAndTheImageInPlace() {
        // A directory at the image's path makes reading it throw, as unavailable storage would
        val image = folder.root.resolve(IMAGE_FILE).apply { mkdir() }
        assertNull(readScratchPad<String>(folder.root, template) { error("Not decoded") })
        assertTrue(image.isDirectory)
        val [other, _] = requireNotNull(readScratchPad<String>(folder.root, ScratchPadTemplate.ATIS) {
            error("Only the blank pad reads legacy ink")
        })
        assertTrue(other.isEmpty)
    }

    @Test
    fun damagedImageLoadsThePadWithoutItSoTheNextSaveRemovesIt() {
        folder.newFile(IMAGE_FILE).writeText("not a picture")
        folder.newFile(template.fileName).writeText("strokes 1\n2.0 3.0 4.0\n")
        val [pad, ink] = requireNotNull(readScratchPad<String>(folder.root, template) { null })
        assertNull(ink)
        assertFalse(pad.background)
        assertEquals(1, ScratchPadStrokes.parse(pad.save()).size)
    }

    @Test
    fun inkAtTheCornerOrAcrossASampleDoesNotColorTheEntirePage() {
        val paper = 0x111111
        val ink = 0xffffff
        assertEquals(paper, legacyPaperColor(1080, 2040) { x, y ->
            if (x == 0 || y == 0 || x == 240 || y in 850..950) ink else paper
        })
        assertEquals(ink, legacyPaperColor(1, 1) { x, y ->
            assertEquals(0, x)
            assertEquals(0, y)
            ink
        })
    }

    @Test
    fun legacyImageLoadsAsBackgroundInk() {
        folder.newFile(IMAGE_FILE).writeText("ink")
        val [pad, ink] = requireNotNull(readScratchPad(folder.root, template) { it.decodeToString() })
        assertTrue(pad.background)
        assertEquals("ink", ink)
    }

    @Test
    fun autosaveWritesEachPadIndependentlyAndCanRestoreAnArchivedImageAfterClear() {
        val dir = folder.root
        val image = dir.resolve(IMAGE_FILE)
        val legacy = byteArrayOf(3, 1, 4)
        image.writeBytes(legacy)
        val blank = ScratchPadStrokes()
        blank.load(emptyList(), background = true)
        val atis = ScratchPadStrokes()
        atis.add(Stroke(floatArrayOf(4f, 10f), 2f))
        assertTrue(writeScratchPad(dir, ScratchPadTemplate.ATIS, atis.snapshot(), null))
        assertTrue(image.exists())
        blank.clear()
        assertTrue(writeScratchPad(dir, template, blank.snapshot(), legacy))
        assertFalse(image.exists())
        blank.undo()
        assertTrue(writeScratchPad(dir, template, blank.snapshot(), legacy))
        assertTrue(legacy.contentEquals(image.readBytes()))
        assertEquals(atis.save(), dir.resolve(ScratchPadTemplate.ATIS.fileName).readText())
        assertEquals(blank.save(), dir.resolve(template.fileName).readText())
        blank.redo()
        assertTrue(writeScratchPad(dir, template, blank.snapshot(), legacy))
        assertFalse(image.exists())
    }

    @Test
    fun failedSaveDoesNotRemoveTheExistingPadOrItsImage() {
        val dir = folder.root
        val strokeFile = folder.newFile(template.fileName).apply { writeText("strokes 1\n2.0 8 7\n") }
        val image = folder.newFile(IMAGE_FILE).apply { writeText("old image") }
        val blocked = folder.newFolder("${template.fileName}.tmp")
        val empty = ScratchPadStrokes().snapshot()
        assertFalse(writeScratchPad(null, template, empty, null))
        assertFalse(writeScratchPad(dir, template, empty, null))
        assertEquals("strokes 1\n2.0 8 7\n", strokeFile.readText())
        assertEquals("old image", image.readText())
        assertTrue(blocked.isDirectory)
        assertTrue(blocked.delete())
        assertTrue(writeScratchPad(dir, template, empty, null))
        assertEquals(empty.encode(), strokeFile.readText())
        assertFalse(image.exists())
    }

    @Test
    fun malformedAndUnsupportedPadsAreProtectedFromAutosave() {
        val file = folder.newFile(template.fileName)
        for (contents in listOf("", "strokes 2", "strokes 1\n2 8 6\n2 1", "strokes 1\n2.0 NaN 3")) {
            file.writeText(contents)
            assertNull(readScratchPad<String>(folder.root, template) { null })
            assertEquals(contents, file.readText())
        }
    }

    @Test
    fun savesSkipCleanTemporaryAndPendingPagesAndRetryTheLatestFailure() {
        val temporary = PadSaveState(temporary = true)
        assertFalse(temporary.submit(1))
        val saves = PadSaveState(temporary = false)
        assertFalse(saves.submit(0))
        assertTrue(saves.submit(1))
        assertFalse(saves.submit(1))
        assertTrue(saves.submit(2))
        saves.complete(1, success = false)
        assertFalse(saves.failed)
        saves.complete(2, success = false)
        assertTrue(saves.failed)
        assertTrue(saves.submit(2))
        saves.complete(2, success = true)
        assertFalse(saves.failed)
        assertFalse(saves.submit(2))
    }
}
