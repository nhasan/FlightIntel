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

    @Test fun onDeviceHasAStablePageWithoutReplacingTheFirstPublishedCategory() {
        val catalog = libraryContent(1, listOf(manuals, training), listOf(book, second)) as LibraryCatalog
        val reordered = libraryContent(2, listOf(training, manuals), listOf(book, second)) as LibraryCatalog
        assertEquals(manuals, catalog.pages[catalog.initialPage(null)])
        assertEquals(training, reordered.pages[reordered.initialPage("removed")])
        assertEquals(manuals, reordered.pages[reordered.initialPage(manuals.code)])
        assertEquals(OnDevice, reordered.pages[reordered.initialPage(OnDevice.code)])
        assertEquals(listOf(book, second), catalog.allBooks)
        assertEquals(listOf(second, book), reordered.allBooks)
        assertEquals(2, catalog.groups.size)
    }

    @Test fun librarySearchMatchesWordsAcrossFieldsAndPreservesCategoryAndEditionOrder() {
        val handbook = book.copy(title = "Instrument Flying Handbook", author = "FAA-H-8083-15B")
        val issue = second.copy(title = "Callback", author = "NASA", edition = "Issue 563 (Dec 2026)")
        val previous = issue.copy(name = "previous.pdf", edition = "Issue 562 (Nov 2026)")
        val catalog = libraryContent(
            1, listOf(manuals, training), listOf(issue, previous, handbook),
        ) as LibraryCatalog
        assertEquals(listOf(handbook, issue, previous), catalog.find("  "))
        assertEquals(listOf(handbook), catalog.find("8083  FLYING"))
        assertEquals(listOf(handbook), catalog.find("manuals faa-h-8083-15b"))
        assertEquals(listOf(issue, previous), catalog.find("nasa 2026"))
        assertEquals(listOf(issue), catalog.find(" 563 callback "))
        assertEquals(emptyList<Book>(), catalog.find("handbook nasa"))
    }

    @Test fun deleteAllStaysLimitedToTheConfirmedSavedCopiesAcrossCategories() {
        val later = book.copy(name = "new.pdf")
        val catalog = libraryContent(1, listOf(manuals, training), listOf(book, second, later)) as LibraryCatalog
        val snapshot = listOf(book.key, second.key)
        val saved = BookState.Downloaded("guide.pdf")
        assertEquals(listOf(book, second), catalog.confirmedCopies(snapshot) { saved })
        assertEquals(listOf(second), catalog.confirmedCopies(snapshot) {
            if (it == book) BookState.NotDownloaded else saved
        })
        assertEquals(emptyList<Book>(), catalog.confirmedCopies(snapshot) { saved.copy(deleting = true) })
        assertEquals(emptyList<Book>(), catalog.confirmedCopies(snapshot) { BookState.Queued })
    }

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

    @Test fun onlyAnExplicitTapOnASavedBookCanRequestAViewer() {
        val result = LibraryService.Result(LibraryService.ACTION_GET_BOOK, book.category, book.name, "/library/guide.pdf")
        for (state in listOf(
            BookState.NotDownloaded, BookState.Queued, BookState.Downloading(10, 20), BookState.Failed(BookProblem.OFFLINE),
        )) {
            assertNull(state.viewerRequest(book))
        }
        val saved = BookState.Queued.after(result)
        assertEquals(BookState.Downloaded("/library/guide.pdf"), saved)
        assertEquals(BookRequest(book, "/library/guide.pdf"), saved.viewerRequest(book))
    }

    @Test fun recheckingASavedPdfKeepsFailedDeletionActionable() {
        val state = BookState.Downloaded("/library/guide.pdf", BookProblem.DELETE)
        val check = LibraryService.Result(LibraryService.ACTION_CHECK_BOOKS, book.category, book.name, state.path)
        assertSame(state, state.after(check))
        assertEquals(BookState.NotDownloaded, state.after(check.copy(pdfPath = null)))
    }
}
