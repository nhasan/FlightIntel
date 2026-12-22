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

import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import com.nadmm.airports.utils.CoroutineIntentService
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.UiUtils
import com.nadmm.airports.utils.downloadedPath
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.zip.GZIPInputStream

class LibraryService : CoroutineIntentService("library") {

    override suspend fun onHandleIntent(intent: Intent?) {
        intent?.let {
            when (intent.action) {
                ACTION_CHECK_BOOKS -> {
                    checkBooks(intent)
                }

                ACTION_GET_BOOK -> {
                    getBook(intent)
                }

                ACTION_DELETE_BOOK -> {
                    deleteBook(intent)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder?  = null

    private suspend fun checkBooks(intent: Intent) {
        intent.getStringExtra(CATEGORY)?.let { category ->
            intent.getStringArrayListExtra(BOOK_NAMES)?.let { books ->
                val dir = getCategoryDir(category)
                if (dir != null) cleanupBooks(dir, books)
                for (book in books) {
                    sendResult(ACTION_CHECK_BOOKS, category, book, downloadedPath(dir, book))
                }
            }
        }
    }

    private suspend fun getBook(intent: Intent) {
        intent.getStringExtra(CATEGORY)?.let { category ->
            intent.getStringExtra(BOOK_NAME)?.let { book ->
                val path = downloadedPath(getCategoryDir(category), book) { fetch(category, book, it) }
                sendResult(ACTION_GET_BOOK, category, book, path)
            }
        }
    }

    private suspend fun deleteBook(intent: Intent) {
        intent.getStringExtra(CATEGORY)?.let { category ->
            intent.getStringExtra(BOOK_NAME)?.let { book ->
                val dir = getCategoryDir(category)
                if (dir == null) {
                    UiUtils.showToast(this, "Library storage is unavailable")
                    return
                }
                val path = removeBook(dir, book)
                if (path != null) UiUtils.showToast(this, "Unable to delete the book")
                sendResult(ACTION_CHECK_BOOKS, category, book, path)
            }
        }
    }

    /** Downloads [book] into [file], reporting progress under the book's own name */
    private fun fetch(category: String, book: String, file: File): Boolean {
        try {
            val result = Bundle().apply {
                putString(ACTION, ACTION_DOWNLOAD_PROGRESS)
                putString(NetworkUtils.CONTENT_NAME, book)
            }
            val path = "$LIBRARY_PATH/$category/$book.gz"
            return NetworkUtils.doHttpsGet1(
                this, LIBRARY_HOST, path, null,
                file, GZIPInputStream::class.java, ::progress, result
            )
        } catch (e: Exception) {
            UiUtils.showToast(this, e.message)
        }
        return false
    }

    private fun progress(result: Bundle) {
        val progressResult = Result(
            action = result.getString(ACTION) ?: "",
            contentName = result.getString(NetworkUtils.CONTENT_NAME),
            contentLength = result.getInt(NetworkUtils.CONTENT_LENGTH, 0),
            contentProgress = result.getInt(NetworkUtils.CONTENT_PROGRESS, 0)
        )
        runBlocking { Events.post(progressResult) }
    }

    private suspend fun sendResult(action: String, category: String, book: String, pdfPath: String?) {
        val result = Result(
            action = action,
            category = category,
            bookName = book,
            pdfPath = pdfPath
        )
        Events.post(result)
    }

    private fun cleanupBooks(categoryDir: File, books: ArrayList<String>) {
        // Delete all books that are no longer in the library list for a category
        val list = categoryDir.listFiles()
        if (list != null) {
            for (pdfFile in list) {
                if (!books.contains(pdfFile.name) || pdfFile.length() == 0L) {
                    pdfFile.delete()
                }
            }
        }
    }

    private fun getCategoryDir(category: String): File? =
        localDataDir?.resolve(category)?.takeIf { it.isDirectory || it.mkdirs() }

    data class Result(
        val action: String,
        val category: String? = null,
        val bookName: String? = null,
        val pdfPath: String? = null,
        val contentName: String? = null,
        val contentLength: Int = 0,
        val contentProgress: Int = 0
    )

    companion object {
        const val LIBRARY_HOST = "commondatastorage.googleapis.com"
        const val LIBRARY_PATH = "/flightintel/library"
        const val ACTION_GET_BOOK = "flightintel.library.action.GET_BOOK"
        const val ACTION_DELETE_BOOK = "flightintel.library.action.DELETE_BOOK"
        const val ACTION_CHECK_BOOKS = "flightintel.library.action.CHECK_BOOKS"
        const val ACTION_DOWNLOAD_PROGRESS = "flightintel.library.action.PROGRESS"
        const val ACTION = "ACTION"
        const val CATEGORY = "CATEGORY"
        const val BOOK_NAME = "BOOK_NAME"
        const val BOOK_NAMES = "BOOK_NAMES"
        const val PDF_PATH = "PDF_PATH"
    }
}

/**
 * Deletes [book] from [directory]. The result is the book's path when it's
 * still there and readable, so a failed removal leaves it available offline;
 * null once it's gone, including when it was already missing.
 */
internal fun removeBook(directory: File, book: String): String? {
    directory.resolve(book).delete()
    return downloadedPath(directory, book)
}
