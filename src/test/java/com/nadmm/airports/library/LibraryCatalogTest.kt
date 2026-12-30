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

package com.nadmm.airports.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LibraryCatalogTest {
    private val manuals = Category("manuals", "Manuals")
    private val training = Category("training", "Training")
    private val book = Book(manuals.code, "guide.pdf", "Guide", "2026", "FAA", 241, false)
    private val second = book.copy(category = training.code)

    @Test fun replacingACatalogKeepsTheTabByCodeWithoutDuplicatingBooksOrEmptyTabs() {
        val original = libraryContent(1, listOf(manuals, training), listOf(book, second)) as LibraryCatalog
        val replacement = libraryContent(
            2, listOf(training, manuals, training, Category("empty", "Empty")), listOf(book, second, book),
        ) as LibraryCatalog
        assertEquals(1, replacement.page(original.codes.first()))
        assertEquals(listOf(training, manuals), replacement.categories)
        assertEquals(listOf(book), replacement.books[manuals.code])
        assertEquals(setOf(book.key, second.key), replacement.keys)
        val removed = libraryContent(3, listOf(training), listOf(book, second)) as LibraryCatalog
        assertEquals(0, removed.page(manuals.code))
        assertEquals(0, removed.page(null))
        assertEquals(setOf(second.key), removed.keys)
    }

    @Test fun anEmptyOrMalformedReadCannotStartACategoryCleanup() {
        assertEquals(LibraryIssue.EMPTY, libraryContent(0, listOf(training), emptyList()))
        assertEquals(LibraryIssue.EMPTY, libraryContent(0, listOf(manuals), listOf(second)))
        assertEquals(LibraryIssue.UNREADABLE, libraryContent(0, listOf(training), listOf(second.copy(name = "../a"))))
        assertEquals(LibraryIssue.UNREADABLE, libraryContent(0, listOf(manuals.copy(code = "..")), listOf(book)))
    }

    @Test fun finishingAHiddenDownloadUpdatesTheBookWithoutRequestingAViewer() {
        val result = LibraryService.Result(LibraryService.ACTION_GET_BOOK, book.category, book.name, "/library/guide.pdf")
        val request = BookRequest(book)
        assertSame(request, request.after(result.copy(category = training.code)))
        assertSame(request, request.after(result.copy(action = LibraryService.ACTION_CHECK_BOOKS)))
        assertEquals(result.pdfPath, request.after(result)?.path)
        assertNull(request.after(result.copy(pdfPath = null, problem = BookProblem.OFFLINE)))
        val hidden: BookRequest? = null
        assertNull(hidden.after(result))
        assertEquals(BookState.Downloaded("/library/guide.pdf"), BookState.Queued.after(result))
    }

    @Test fun recheckingASavedPdfKeepsFailedDeletionActionable() {
        val state = BookState.Downloaded("/library/guide.pdf", BookProblem.DELETE)
        val check = LibraryService.Result(LibraryService.ACTION_CHECK_BOOKS, book.category, book.name, state.path)
        assertSame(state, state.after(check))
        assertEquals(BookState.NotDownloaded, state.after(check.copy(pdfPath = null)))
    }
}
