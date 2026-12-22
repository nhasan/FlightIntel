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
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibraryFilesTest {
    @get:Rule val folder = TemporaryFolder()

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
