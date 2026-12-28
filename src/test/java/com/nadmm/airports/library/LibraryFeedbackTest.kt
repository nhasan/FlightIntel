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
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFeedbackTest {
    private val name = "handbook.pdf"
    private val first = LibraryService.Result(
        LibraryService.ACTION_DOWNLOAD_PROGRESS, "manuals", name, done = 7, total = 11,
    )
    private val second = first.copy(category = "training")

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
        val saved = BookState.Downloaded("/saved/$name")
        val delete = first.copy(action = LibraryService.ACTION_DELETE_BOOK)
        assertEquals(saved.copy(deletionError = BookProblem.DELETE), saved.after(delete.copy(pdfPath = saved.path)))
        val storage = delete.copy(problem = BookProblem.STORAGE)
        assertEquals(saved.copy(deletionError = BookProblem.STORAGE), saved.after(storage))
        assertEquals(BookState.NotDownloaded, saved.after(delete))
    }
}
