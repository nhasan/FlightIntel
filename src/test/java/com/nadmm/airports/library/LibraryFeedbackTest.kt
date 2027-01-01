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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFeedbackTest {
    private val name = "handbook.pdf"
    private val first = LibraryService.Result(
        LibraryService.ACTION_DOWNLOAD_PROGRESS, "manuals", name, done = 7, total = 11,
    )
    private val second = first.copy(category = "training")
    private val manual = Book(first.category, name, "Manual", "2026", "FAA", 100, false)

    @Test fun deletionBatchesOnlyTheConfirmedSavedBooksStillInTheCatalog() {
        val other = manual.copy(category = second.category)
        val issue = manual.copy(name = "issue.pdf")
        val later = manual.copy(name = "later.pdf")
        val queued = manual.copy(name = "queued.pdf")
        val removed = manual.copy(name = "removed.pdf")
        val categories = listOf(Category(first.category, "Manuals"), Category(second.category, "Training"))
        val catalog = libraryContent(1, categories, listOf(manual, issue, other, later, queued)) as LibraryCatalog
        val states = mutableMapOf<String, BookState>(queued.key to BookState.Queued)
        for (book in listOf(manual, issue, other, later, removed)) {
            states[book.key] = BookState.Downloaded("/${book.key}", bytes = 25)
        }
        val confirmed = listOf(manual, other, issue, manual, queued, removed)
        val batches = states.beginDeletion(catalog, confirmed)
        assertEquals(mapOf("manuals" to listOf(name, issue.name), "training" to listOf(name)), batches)
        assertTrue(states.beginDeletion(catalog, confirmed).isEmpty())
        assertSame(BookState.Queued, states[queued.key])
        for (book in listOf(later, removed)) assertEquals(BookState.Downloaded("/${book.key}", bytes = 25), states[book.key])
        for (book in listOf(manual, issue, other)) {
            assertEquals(BookState.Downloaded("/${book.key}", bytes = 25, deleting = true), states[book.key])
        }
    }

    @Test fun pendingDeletionBlocksOpeningAndRechecksUntilItsOwnResult() {
        val saved = BookState.Downloaded("/${manual.key}", BookProblem.DELETE, bytes = 150)
        val states = mutableMapOf<String, BookState>(manual.key to saved)
        val catalog = libraryContent(1, listOf(Category(first.category, "Manuals")), listOf(manual)) as LibraryCatalog
        states.beginDeletion(catalog, listOf(manual))
        val deleting = states.getValue(manual.key)
        assertEquals(saved.copy(deletionError = null, deleting = true), deleting)
        assertNull(deleting.viewerRequest(manual))
        assertFalse(states.markMissingBook(saved.path))
        assertSame(deleting, deleting.after(first.copy(action = LibraryService.ACTION_CHECK_BOOKS)))
        val delete = first.copy(action = LibraryService.ACTION_DELETE_BOOK)
        assertSame(BookState.NotDownloaded, deleting.after(delete))
        val failed = deleting.after(delete.copy(problem = BookProblem.DELETE))
        assertEquals(saved, failed)
        assertEquals(BookRequest(manual, saved.path), failed.viewerRequest(manual))
    }

    @Test fun failingOneDownloadLeavesTheOtherEditionQueued() {
        val books = mutableMapOf<String, BookState>(first.key to BookState.Queued, second.key to BookState.Queued)
        assertNotEquals(first.key, second.key)
        fun receive(event: LibraryService.Result) {
            books[event.key] = books.getValue(event.key).after(event)
        }
        receive(first)
        assertEquals(BookState.Downloading(7, 11), books[first.key])
        receive(first.copy(action = LibraryService.ACTION_GET_BOOK, problem = BookProblem.TIMEOUT))
        assertEquals(BookState.Failed(BookProblem.TIMEOUT), books[first.key])
        assertEquals(BookState.Queued, books[second.key])
        receive(second)
        assertEquals(BookState.Downloading(7, 11), books[second.key])
        receive(first.copy(action = LibraryService.ACTION_GET_BOOK, pdfPath = "/saved/$name"))
        assertEquals(BookState.Downloaded("/saved/$name"), books[first.key])
    }

    @Test fun checkingTheCatalogDoesNotOverwriteAnActiveRequestOrItsFailure() {
        val check = first.copy(action = LibraryService.ACTION_CHECK_BOOKS)
        for (state in listOf(BookState.Queued, BookState.Downloading(5, 9), BookState.Failed(BookProblem.OFFLINE))) {
            assertSame(state, state.after(check))
        }
    }

    @Test fun savedSizeComesFromThePdfAndIsRecheckedWithoutClearingDeletionErrors() {
        val fetched = first.copy(action = LibraryService.ACTION_GET_BOOK, pdfPath = "/saved/$name", bytes = 150)
        val saved = BookState.Downloaded("/saved/$name", bytes = 150)
        assertEquals(saved, BookState.Downloading(7, 11).after(fetched))
        val check = fetched.copy(action = LibraryService.ACTION_CHECK_BOOKS)
        assertEquals(saved, BookState.NotDownloaded.after(check))
        val failed = saved.copy(deletionError = BookProblem.DELETE)
        assertEquals(failed.copy(bytes = 240), failed.after(check.copy(bytes = 240)))
        assertSame(failed, failed.after(check.copy(bytes = 0)))
    }

    @Test fun disappearingFileOffersRetryForOnlyThatEdition() {
        val stored = BookState.Downloaded("/manuals/$name")
        val other = BookState.Downloaded("/training/$name")
        val states = mutableMapOf<String, BookState>(first.key to stored, second.key to other)
        assertTrue(states.markMissingBook(stored.path))
        assertEquals(BookState.Failed(BookProblem.INVALID), states[first.key])
        assertSame(other, states[second.key])
        states[first.key] = BookState.Queued
        assertFalse(states.markMissingBook(stored.path))
        assertSame(BookState.Queued, states[first.key])
    }

    @Test fun aFailedDeletionRetainsTheSavedFileAndTheDeleteAction() {
        val saved = BookState.Downloaded("/saved/$name", bytes = 150)
        val delete = first.copy(action = LibraryService.ACTION_DELETE_BOOK)
        val retained = delete.copy(pdfPath = saved.path, bytes = saved.bytes)
        assertEquals(saved.copy(deletionError = BookProblem.DELETE), saved.after(retained))
        assertEquals(saved.copy(deletionError = BookProblem.DELETE), saved.after(retained.copy(bytes = 0)))
        val storage = delete.copy(problem = BookProblem.STORAGE)
        assertEquals(saved.copy(deletionError = BookProblem.STORAGE), saved.after(storage))
        assertEquals(BookState.NotDownloaded, saved.after(delete))
    }
}
