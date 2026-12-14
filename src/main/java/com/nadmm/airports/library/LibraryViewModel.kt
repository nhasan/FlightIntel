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
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.provider.BaseColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.preference.PreferenceManager
import com.nadmm.airports.PreferencesActivity
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.BookCategories
import com.nadmm.airports.data.DatabaseManager.Library
import com.nadmm.airports.utils.CoroutineIntentService
import com.nadmm.airports.utils.ServiceStarter
import com.nadmm.airports.utils.forEach
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Whether books can be downloaded now, and if not, why */
enum class LibraryNetwork { OK, OFFLINE, METERED }

/** What the screen does for the library that it can't do itself */
sealed interface LibraryEvent {
    data class Open(val path: String) : LibraryEvent
    /** A message, with a way to Settings when [toSettings] */
    data class Message(val text: String, val toSettings: Boolean = false) : LibraryEvent
}

/**
 * The library's categories and books, where each book is, and whether books
 * can be downloaded. [LibraryService] downloads, checks and deletes them one
 * request at a time, so downloads asked for while another runs wait their
 * turn; the one asked for last opens when it's done.
 */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()

    val categories = mutableStateListOf<Category>()
    /** Each category's books, by its code */
    val books = mutableStateMapOf<String, List<Book>>()
    /** Each book's state, by [Book.key]; a book not here isn't downloaded */
    val states = mutableStateMapOf<String, BookState>()
    var network by mutableStateOf(LibraryNetwork.OK)
        private set
    /** Whether the library has been read, so an empty one shows as such */
    var loaded by mutableStateOf(false)
        private set

    private val _events = MutableSharedFlow<LibraryEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    // The book to open once it's downloaded: the one asked for last
    private var openWhenDone: String? = null

    private val connectivity = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = refreshLater()
        override fun onLost(network: Network) = refreshLater()
    }

    init {
        // Listen before asking, so no answer is missed
        viewModelScope.launch {
            CoroutineIntentService.Events.events.filterIsInstance<LibraryService.Result>().collect(::onResult)
        }
        viewModelScope.launch {
            load()
            categories.forEach { checkBooks(it.code) }
        }
        connectivity.registerDefaultNetworkCallback(networkCallback)
        refreshNetwork()
    }

    override fun onCleared() {
        connectivity.unregisterNetworkCallback(networkCallback)
    }

    fun state(book: Book): BookState = states[book.key] ?: BookState.NotDownloaded

    /** Opens [book], downloading it first if it isn't downloaded */
    fun open(book: Book) {
        when (val state = state(book)) {
            is BookState.Downloaded -> _events.tryEmit(LibraryEvent.Open(state.path))
            // Already on its way: open it when it's here
            BookState.Queued, is BookState.Downloading -> openWhenDone = book.key
            BookState.NotDownloaded -> download(book)
        }
    }

    fun delete(book: Book) {
        service(LibraryService.ACTION_DELETE_BOOK, book.category) {
            putExtra(LibraryService.BOOK_NAME, book.name)
        }
    }

    /** Reads the network and the mobile data setting again, as when coming back from Settings */
    fun refreshNetwork() {
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        val freely = PreferenceManager.getDefaultSharedPreferences(app)
            .getBoolean(PreferencesActivity.KEY_AUTO_DOWNLOAD_ON_3G, false)
        network = when {
            capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true -> LibraryNetwork.OFFLINE
            !freely && !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ->
                LibraryNetwork.METERED
            else -> LibraryNetwork.OK
        }
    }

    // Network callbacks come on another thread
    private fun refreshLater() {
        viewModelScope.launch(Dispatchers.Main) { refreshNetwork() }
    }

    private fun download(book: Book) {
        refreshNetwork()
        when (network) {
            LibraryNetwork.OFFLINE -> {
                _events.tryEmit(LibraryEvent.Message("No internet connection: ${book.title} can't be downloaded now"))
                return
            }
            LibraryNetwork.METERED -> {
                _events.tryEmit(LibraryEvent.Message("Books download on Wi-Fi unless Use mobile data freely is on",
                    toSettings = true))
                return
            }
            LibraryNetwork.OK -> {}
        }
        states[book.key] = BookState.Queued
        openWhenDone = book.key
        service(LibraryService.ACTION_GET_BOOK, book.category) {
            putExtra(LibraryService.BOOK_NAME, book.name)
        }
    }

    private fun checkBooks(category: String) {
        val names = books[category]?.map { it.name } ?: return
        service(LibraryService.ACTION_CHECK_BOOKS, category) {
            putStringArrayListExtra(LibraryService.BOOK_NAMES, ArrayList(names))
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
        if (result.action == LibraryService.ACTION_DOWNLOAD_PROGRESS) {
            // Progress names the file alone
            val book = findByName(result.contentName) ?: return
            states[book.key] = BookState.Downloading(result.contentProgress.toLong(), result.contentLength.toLong())
            return
        }
        val category = result.category ?: return
        val book = books[category]?.firstOrNull { it.name == result.bookName } ?: return
        val path = result.pdfPath
        val waiting = state(book).let { it == BookState.Queued || it is BookState.Downloading }
        when {
            path != null -> {
                states[book.key] = BookState.Downloaded(path)
                if (result.action == LibraryService.ACTION_GET_BOOK && openWhenDone == book.key) {
                    openWhenDone = null
                    _events.tryEmit(LibraryEvent.Open(path))
                }
            }
            result.action == LibraryService.ACTION_GET_BOOK -> {
                states.remove(book.key)
                if (openWhenDone == book.key) openWhenDone = null
                _events.tryEmit(LibraryEvent.Message("Couldn't download ${book.title}"))
            }
            // A check while it downloads doesn't undo that
            !waiting -> states.remove(book.key)
        }
    }

    private fun findByName(name: String?) = name?.let { n ->
        books.values.asSequence().flatten().firstOrNull { it.name == n }
    }

    private suspend fun load() {
        val (cats, all) = withContext(Dispatchers.IO) {
            val db = DatabaseManager.instance(app).getDatabase(DatabaseManager.DB_LIBRARY)
                ?: return@withContext emptyList<Category>() to emptyMap<String, List<Book>>()
            val cats = ArrayList<Category>()
            db.query(BookCategories.TABLE_NAME, arrayOf(BookCategories.CATEGORY_CODE, BookCategories.CATEGORY_NAME),
                null, null, null, null, BaseColumns._ID).use { c ->
                c.forEach { cats += Category(c.getString(0), LibraryList.categoryTitle(c.getString(1))) }
            }
            val all = HashMap<String, ArrayList<Book>>()
            db.query(Library.TABLE_NAME,
                arrayOf(Library.CATEGORY_CODE, Library.BOOK_NAME, Library.BOOK_DESC, Library.EDITION,
                    Library.AUTHOR, Library.DOWNLOAD_SIZE, Library.FLAG),
                null, null, null, null, BaseColumns._ID).use { c ->
                c.forEach {
                    val book = Book(c.getString(0), c.getString(1), c.getString(2), c.getString(3),
                        c.getString(4), c.getLong(5), isNew = c.getString(6) == "N")
                    all.getOrPut(book.category) { ArrayList() } += book
                }
            }
            // Only the categories that have books
            cats.filter { all[it.code]?.isNotEmpty() == true } to all
        }
        books.putAll(all)
        categories.addAll(cats)
        loaded = true
    }
}
