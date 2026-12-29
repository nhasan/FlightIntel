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

package com.nadmm.airports.aeronav

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkMonitor
import com.nadmm.airports.utils.SystemUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class PublicationState(
    val loaded: Boolean = false,
    val supplement: SupplementIndex? = null,
    val files: Map<Publication, PublicationFile> = emptyMap(),
    val pending: Publication? = null,
    val procedures: ProcedureAvailability? = null,
) {
    val viewer get() = pending?.takeIf { files[it] is PublicationFile.Saved }

    fun canRequest(document: Publication) =
        document in files && files[document] !is PublicationFile.Transferring && pending != document

    fun request(document: Publication): PublicationState {
        if (!canRequest(document)) return this
        return copy(files = files + (document to PublicationFile.Transferring()), pending = document)
    }

    /** Merge an off-thread scan without losing a tap or transfer that completed during the scan. */
    fun inspected(
        index: SupplementIndex?, saved: Map<Publication, PublicationFile>, before: PublicationState,
    ): PublicationState {
        val results = saved.mapValues { [doc, file] ->
            val current = files[doc]
            when {
                current is PublicationFile.Transferring -> current
                current != null && before.files[doc] != current -> current
                current is PublicationError && current != PublicationError.STORAGE && file == PublicationFile.Missing -> current
                else -> file
            }
        }
        val request = pending?.takeIf { results[it] is PublicationFile.Transferring || results[it] is PublicationFile.Saved }
        return copy(loaded = true, supplement = index, files = results, pending = request)
    }

    /** Ignore a result from a retired edition. Only the last requested document can launch a viewer. */
    fun update(document: Publication, result: PublicationFile): PublicationState {
        if (files[document] !is PublicationFile.Transferring) return this
        val failed = result !is PublicationFile.Saved && result !is PublicationFile.Transferring
        return copy(files = files + (document to result), pending = pending?.takeUnless { it == document && failed })
    }
}

// Different airports can share both a Supplement page and a graphic, including the staging path.
private val fileAccess = Mutex()

/** The Airport Details entry owns its requests. Keep transfers through rotation and files on disk. */
internal class PublicationViewModel(application: Application) : AndroidViewModel(application) {
    private val db = DatabaseManager.instance(application)
    private val monitor = DownloadNetworkMonitor(application)
    val offline get() = monitor.network == DownloadNetwork.OFFLINE
    private val mutable = MutableStateFlow(PublicationState())
    val state = mutable.asStateFlow()
    private var inspection: Job? = null

    override fun onCleared() = monitor.close()

    private fun directory(document: Publication) = try {
        SystemUtils.getExternalDir(getApplication(), document.directory)
    } catch (_: SecurityException) {
        null
    }

    fun resume(faa: String, graphics: List<Publication>) {
        monitor.refresh()
        inspection?.cancel()
        inspection = viewModelScope.launch {
            val before = state.value
            // Like the Supplement index, d-TPP can be installed or replaced while this airport is open.
            val procedures = withContext(Dispatchers.IO) { db.procedureAvailability(faa) }
            val index = withContext(Dispatchers.IO) {
                try {
                    db.getDatabase(DatabaseManager.DB_DAFD)?.supplementIndex(faa)
                } catch (_: SQLiteException) {
                    null
                }
            }
            val documents = index?.pages.orEmpty() + graphics
            val saved = withContext(Dispatchers.IO) {
                documents.associateWith { publicationFile(directory(it), it, System.currentTimeMillis()) }
            }
            mutable.update { it.inspected(index, saved, before).copy(procedures = procedures) }
        }
    }

    fun request(document: Publication) {
        val previous = mutable.getAndUpdate { it.request(document) }
        if (!previous.canRequest(document)) return
        monitor.refresh()
        viewModelScope.launch(Dispatchers.IO) {
            val file = fileAccess.withLock {
                publicationFile(directory(document), document, System.currentTimeMillis()) { temp ->
                    if (offline) return@publicationFile PublicationError.OFFLINE
                    fetchPdf(document.remotePath, temp) { percent ->
                        ensureActive()
                        mutable.update { it.update(document, PublicationFile.Transferring(percent)) }
                    }
                }
            }
            mutable.update { it.update(document, file) }
        }
    }

    /** A queued launch must not follow the user to a different screen. */
    fun dismiss() {
        mutable.update { it.copy(pending = null) }
    }

    suspend fun takeFile(document: Publication): String? {
        val file = withContext(Dispatchers.IO) {
            publicationFile(directory(document), document, System.currentTimeMillis())
        }
        if (state.value.viewer != document) return null
        val result = if (file == PublicationFile.Missing) PublicationError.INCOMPLETE else file
        mutable.update { it.copy(files = it.files + (document to result), pending = null) }
        return (file as? PublicationFile.Saved)?.path
    }
}
