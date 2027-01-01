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
import com.nadmm.airports.aeronav.completePdf
import com.nadmm.airports.aeronav.isFileName
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.utils.CoroutineIntentService
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.downloadedPath
import java.io.File
import java.io.FileNotFoundException
import java.net.SocketTimeoutException
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.runBlocking

class LibraryService : CoroutineIntentService("library") {

    override suspend fun onHandleIntent(intent: Intent?) {
        val category = intent?.getStringExtra(CATEGORY) ?: return
        if (intent.action == ACTION_DELETE_BOOK) {
            val names = intent.getStringArrayListExtra(BOOK_NAMES) ?: return
            val revision = intent.getLongExtra(REVISION, -1)
            val database = DatabaseManager.instance(this)
            for (book in names) {
                // A catalog repair can run while a batch waits behind a download.
                val current = database.isCurrent(DatabaseType.LIBRARY, revision)
                Events.post(deleteBook(localDataDir, category, book, current))
            }
            return
        }
        val dir = try {
            getCategoryDir(category)
        } catch (_: SecurityException) {
            null
        }
        if (intent.action == ACTION_CHECK_BOOKS) {
            val catalog = intent.getStringArrayListExtra(BOOK_NAMES)
            val books = catalog ?: listOf(intent.getStringExtra(BOOK_NAME) ?: return)
            // A queued check may outlive a catalog replacement. Never prune from a partial or stale list.
            if (catalog != null && dir != null &&
                DatabaseManager.instance(this).isCurrent(DatabaseType.LIBRARY, intent.getLongExtra(REVISION, -1))) {
                try {
                    cleanupBooks(dir, catalog)
                } catch (_: SecurityException) {
                    // Readable books may still be available even when Android blocks deletion.
                }
            }
            for (book in books) {
                val path = try {
                    downloadedPath(dir, book, valid = ::completePdf)
                } catch (_: SecurityException) {
                    null
                }
                Events.post(Result(ACTION_CHECK_BOOKS, category, book, path).withPdfSize())
            }
            return
        }
        val book = intent.getStringExtra(BOOK_NAME) ?: return
        val action = intent.action ?: return
        val result = try {
            when {
                dir == null -> Result(action, category, book, problem = BookProblem.STORAGE)
                action == ACTION_GET_BOOK -> getBook(dir, category, book)
                else -> return
            }
        } catch (_: SecurityException) {
            Result(action, category, book, problem = BookProblem.STORAGE)
        }
        Events.post(result.withPdfSize())
    }

    private fun getBook(dir: File, category: String, book: String): Result {
        var failure: BookProblem? = null
        val path = downloadedPath(dir, book, valid = ::completePdf) { file ->
            // The network or preference can change while an earlier book is downloading.
            failure = if (NetworkUtils.canDownloadData(this)) fetch(category, book, file) else BookProblem.METERED
            failure == null
        }
        val problem = if (path == null) failure ?: BookProblem.STORAGE else null
        return Result(ACTION_GET_BOOK, category, book, path, problem)
    }

    private fun fetch(category: String, book: String, file: File): BookProblem? = try {
        val success = NetworkUtils.doHttpsGet1(
            this, LIBRARY_HOST, "$LIBRARY_PATH/$category/$book.gz", null,
            file, GZIPInputStream::class.java, progress = { bundle ->
                val progress = Result(
                    ACTION_DOWNLOAD_PROGRESS, category, book,
                    done = bundle.getInt(NetworkUtils.CONTENT_PROGRESS).toLong(),
                    total = bundle.getInt(NetworkUtils.CONTENT_LENGTH).toLong(),
                )
                runBlocking { Events.post(progress) }
            }, result = Bundle(),
        )
        when {
            !success -> BookProblem.OFFLINE
            !completePdf(file) -> BookProblem.INVALID
            else -> null
        }
    } catch (_: SocketTimeoutException) {
        BookProblem.TIMEOUT
    } catch (_: FileNotFoundException) {
        BookProblem.STORAGE
    } catch (_: SecurityException) {
        BookProblem.STORAGE
    } catch (_: Exception) {
        if (NetworkUtils.isNetworkAvailable(this)) BookProblem.DOWNLOAD else BookProblem.OFFLINE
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

    internal data class Result(
        val action: String, val category: String, val bookName: String, val pdfPath: String? = null,
        val problem: BookProblem? = null, val done: Long = 0, val total: Long = 0, val bytes: Long = 0,
    ) {
        val key get() = "$category/$bookName"
    }

    companion object {
        const val LIBRARY_HOST = "commondatastorage.googleapis.com"
        const val LIBRARY_PATH = "/flightintel/library"
        const val ACTION_GET_BOOK = "flightintel.library.action.GET_BOOK"
        const val ACTION_DELETE_BOOK = "flightintel.library.action.DELETE_BOOK"
        const val ACTION_CHECK_BOOKS = "flightintel.library.action.CHECK_BOOKS"
        const val ACTION_DOWNLOAD_PROGRESS = "flightintel.library.action.PROGRESS"
        const val CATEGORY = "CATEGORY"
        const val BOOK_NAME = "BOOK_NAME"
        const val BOOK_NAMES = "BOOK_NAMES"
        const val REVISION = "REVISION"
    }
}

/** Measure the saved PDF on the service worker. The catalog lists the compressed transfer size. */
internal fun LibraryService.Result.withPdfSize(): LibraryService.Result {
    val path = pdfPath ?: return this
    return try {
        copy(bytes = File(path).length())
    } catch (_: SecurityException) {
        this
    }
}

/** Delete only the explicitly requested file, without creating or enumerating any directories. */
internal fun deleteBook(root: File?, category: String, book: String, current: Boolean): LibraryService.Result {
    val result = LibraryService.Result(LibraryService.ACTION_DELETE_BOOK, category, book)
    if (!current || !category.isFileName() || !book.isFileName()) return result.copy(problem = BookProblem.DELETE)
    if (root == null) return result.copy(problem = BookProblem.STORAGE)
    return try {
        result.copy(pdfPath = removeBook(root.resolve(category), book)).withPdfSize()
    } catch (_: SecurityException) {
        result.copy(problem = BookProblem.STORAGE)
    }
}

/**
 * Deletes [book] from [directory]. The result is the book's path when it's
 * still there and readable, so a failed removal leaves it available offline;
 * null once it's gone, including when it was already missing.
 */
internal fun removeBook(directory: File, book: String): String? {
    val file = directory.resolve(book)
    if (file.isFile) file.delete()
    return downloadedPath(directory, book)
}
