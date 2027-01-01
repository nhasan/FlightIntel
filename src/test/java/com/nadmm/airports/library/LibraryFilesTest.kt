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
package com.nadmm.airports.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibraryFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun savedSizeIsMeasuredBeforeTheResultLeavesTheService() {
        val book = folder.newFile("handbook.pdf").apply { writeBytes(ByteArray(2048)) }
        val check = LibraryService.Result(LibraryService.ACTION_CHECK_BOOKS, "manuals", book.name, book.absolutePath)
        val saved = check.withPdfSize()
        book.writeBytes(ByteArray(4096))
        assertEquals(2048L, saved.bytes)
        assertEquals(4096L, check.withPdfSize().bytes)
        assertEquals(0L, check.copy(pdfPath = null).withPdfSize().bytes)
    }

    @Test
    fun deletionOnlyTouchesNamedFilesInTheCurrentCategory() {
        val manuals = folder.newFolder("manuals")
        val book = manuals.resolve("saved.pdf").apply { writeText("saved") }
        val later = manuals.resolve("later.pdf").apply { writeText("later") }
        val other = folder.newFolder("training").resolve(book.name).apply { writeText("other") }
        val subfolder = folder.newFolder("manuals", "folder")
        val stale = deleteBook(folder.root, manuals.name, book.name, current = false)
        assertEquals(BookProblem.DELETE, stale.problem)
        assertEquals("saved", book.readText())
        val invalid = deleteBook(folder.root, manuals.name, "../training/${book.name}", current = true)
        assertEquals(BookProblem.DELETE, invalid.problem)
        deleteBook(folder.root, manuals.name, subfolder.name, current = true)
        assertTrue(subfolder.isDirectory)
        val deleted = deleteBook(folder.root, manuals.name, book.name, current = true)
        assertEquals("manuals/saved.pdf", deleted.key)
        assertNull(deleted.problem)
        assertFalse(book.exists())
        assertEquals("later", later.readText())
        assertEquals("other", other.readText())
    }

    @Test
    fun deletedAndMissingBooksAreReportedGone() {
        val book = folder.root.resolve("handbook.pdf").apply { writeText("pdf") }
        assertNull(removeBook(folder.root, book.name))
        assertFalse(book.exists())
        assertNull(removeBook(folder.root, book.name))
    }

    @Test
    fun aBookThatCantBeDeletedStaysAvailable() {
        val dir = folder.newFolder("handbooks")
        val book = dir.resolve("handbook.pdf").apply { writeText("pdf") }
        dir.setWritable(false)
        try {
            // Root can delete regardless, so there's nothing to check there
            assumeFalse(dir.canWrite())
            assertEquals(book.absolutePath, removeBook(dir, book.name))
            assertEquals("pdf", book.readText())
        } finally {
            dir.setWritable(true)
        }
    }
}
