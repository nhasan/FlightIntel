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

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkMonitor
import com.nadmm.airports.utils.CoroutineIntentService
import com.nadmm.airports.utils.ServiceStarter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()
    private val database = DatabaseManager.instance(application)
    private val states = mutableStateMapOf<String, BookState>()
    private val monitor = DownloadNetworkMonitor(application)
    val network get() = monitor.network
    private var loading: Job? = null
    var content by mutableStateOf<LibraryContent?>(null)
        private set
    var viewer by mutableStateOf<BookRequest?>(null)
        private set
    private var lastOpened: Book? = null

    init {
        // Keep listening while Settings, Downloads or About covers the Library entry.
        viewModelScope.launch {
            CoroutineIntentService.Events.events.filterIsInstance<LibraryService.Result>().collect(::onResult)
        }
    }

    override fun onCleared() = monitor.close()

    fun resume() {
        monitor.refresh()
        val catalog = content as? LibraryCatalog
        val book = lastOpened
        lastOpened = null
        if (catalog == null || !database.isCurrent(DatabaseType.LIBRARY, catalog.revision)) {
            refresh()
        } else if (book != null) {
            // Only the file just handed to an external viewer needs another check.
            service(LibraryService.ACTION_CHECK_BOOKS, book.category) { putExtra(LibraryService.BOOK_NAME, book.name) }
        }
    }

    fun refresh() {
        if (loading?.isActive == true) return
        viewer = null
        if (content is LibraryIssue) content = null
        loading = viewModelScope.launch {
            var result: LibraryContent
            do {
                result = withContext(Dispatchers.IO) { database.libraryContent() }
            } while (result is LibraryCatalog && !database.isCurrent(DatabaseType.LIBRARY, result.revision))
            content = result
            if (result !is LibraryCatalog) return@launch
            states.keys.retainAll(result.keys)
            for ([category, books] in result.books) {
                service(LibraryService.ACTION_CHECK_BOOKS, category) {
                    putExtra(LibraryService.REVISION, result.revision)
                    putStringArrayListExtra(LibraryService.BOOK_NAMES, books.mapTo(ArrayList()) { it.name })
                }
            }
        }
    }

    fun state(book: Book): BookState = states[book.key] ?: BookState.NotDownloaded

    private fun currentCatalog(): LibraryCatalog? {
        val catalog = content as? LibraryCatalog ?: return null
        if (database.isCurrent(DatabaseType.LIBRARY, catalog.revision)) return catalog
        refresh()
        return null
    }

    private fun current(book: Book) = currentCatalog()?.keys?.contains(book.key) == true

    fun open(book: Book) {
        if (current(book)) viewer = state(book).viewerRequest(book)
    }

    fun missingBook(path: String) = states.markMissingBook(path)

    fun dismissViewer() {
        viewer = null
    }

    fun consumeViewer(path: String): Boolean {
        val request = viewer?.takeIf { it.path == path } ?: return false
        viewer = null
        return current(request.book) && state(request.book).viewerRequest(request.book) == request
    }

    fun opened(book: Book) {
        lastOpened = book
    }

    fun delete(books: List<Book>) {
        val catalog = currentCatalog() ?: return
        val batches = states.beginDeletion(catalog, books)
        viewer?.book?.let { if (it.name in batches[it.category].orEmpty()) dismissViewer() }
        for ([category, names] in batches) {
            service(LibraryService.ACTION_DELETE_BOOK, category) {
                putExtra(LibraryService.REVISION, catalog.revision)
                putStringArrayListExtra(LibraryService.BOOK_NAMES, names)
            }
        }
    }

    fun download(book: Book) {
        if (!current(book)) return
        val state = state(book)
        if (state != BookState.NotDownloaded && state !is BookState.Failed) return
        dismissViewer()
        monitor.refresh()
        val blocked = when (network) {
            DownloadNetwork.OFFLINE -> BookProblem.OFFLINE
            DownloadNetwork.METERED -> BookProblem.METERED
            DownloadNetwork.OK -> null
        }
        if (blocked != null) {
            states[book.key] = BookState.Failed(blocked)
            return
        }
        states[book.key] = BookState.Queued
        service(LibraryService.ACTION_GET_BOOK, book.category) {
            putExtra(LibraryService.BOOK_NAME, book.name)
        }
    }

    private fun service(action: String, category: String, extras: Intent.() -> Unit) {
        val intent = Intent(app, LibraryService::class.java)
            .setAction(action)
            .putExtra(LibraryService.CATEGORY, category)
            .apply(extras)
        ServiceStarter.start(app, intent)
    }

    private fun onResult(result: LibraryService.Result) {
        val key = result.key
        if (key !in states && (content as? LibraryCatalog)?.keys?.contains(key) != true) return
        val previous = states[key] ?: BookState.NotDownloaded
        val state = previous.after(result)
        if (state == BookState.NotDownloaded) states.remove(key) else states[key] = state
    }
}
