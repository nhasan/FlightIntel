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

package com.nadmm.airports.data

import android.app.Application
import android.database.sqlite.SQLiteFullException
import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

internal enum class DownloadWork { IDLE, CHECKING, TRANSFERRING, DELETING }

internal enum class DownloadProblem(val message: String) {
    STORAGE("Database storage is unavailable. Check device storage and try again."),
    CATALOG("Couldn’t read the installed databases. Try again."),
    SPACE("There isn’t enough space. Free up device storage and try again."),
    CHECK("Couldn’t check for updates. Showing the last available information."),
    TRANSFER("The download was interrupted. Completed databases have been kept."),
    INSTALL("Couldn’t install the database. Previously installed data has been kept."),
    STOPPED("Download stopped. Completed databases have been kept."),
    METERED("The connection changed to a metered network. Confirm before continuing."),
    DELETE("Some databases couldn’t be deleted. Check storage and try again."),
    CLEANUP("Couldn’t finish updating the database catalog. Check your installed data."),
}

internal data class DownloadState(
    val work: DownloadWork = DownloadWork.IDLE,
    val installed: List<DatabaseFile>? = null,
    val manifest: DownloadManifest? = null,
    val problem: DownloadProblem? = null,
    val failedFile: DatabaseType? = null,
    val progress: DownloadProgress? = null,
    val stopping: Boolean = false,
    val confirmMetered: List<DatabaseFile> = emptyList(),
    val interrupted: List<DatabaseFile> = emptyList(),
) {
    val busy get() = work != DownloadWork.IDLE
    val canRead get() = installed != null && problem != DownloadProblem.STORAGE && problem != DownloadProblem.CATALOG
    fun inventory(now: Instant) = DownloadInventory(installed.orEmpty(), manifest, now)
}

/** Owns the queue through rotation. All data operations run on IO, independently of visible rows. */
internal class DownloadViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DownloadRepository(application)
    private val monitor = DownloadNetworkMonitor(application, alwaysConfirmMetered = true)
    val network get() = monitor.network
    private val mutable = MutableStateFlow(DownloadState())
    val state = mutable.asStateFlow()

    init {
        checkForUpdates(force = false)
    }

    override fun onCleared() {
        monitor.close()
    }

    fun refresh() {
        monitor.refresh()
        checkForUpdates(force = true)
    }

    fun reconnected() {
        if (state.value.problem == null && state.value.confirmMetered.isEmpty() &&
            state.value.manifest?.fresh(Instant.now()) != true
        ) {
            checkForUpdates(force = false)
        }
    }

    private fun checkForUpdates(force: Boolean) = runWork(DownloadWork.CHECKING) {
        // Publish local data first. Losing the network must never hide the catalog.
        refreshDatabases()
        if (!readInstalled()) return@runWork
        val saved = repository.savedManifest() ?: state.value.manifest
        mutable.update { it.copy(manifest = saved) }
        if (network == DownloadNetwork.OFFLINE || !force && saved?.fresh(Instant.now()) == true) return@runWork
        val manifest = repository.fetchManifest()
        mutable.update { it.copy(manifest = manifest) }
    }

    private fun refreshDatabases() {
        try {
            repository.refreshDatabases()
        } catch (e: Exception) {
            fail(e, DownloadProblem.CLEANUP)
        }
    }

    private fun readInstalled(): Boolean = try {
        val files = repository.installed()
        mutable.update { it.copy(installed = files) }
        true
    } catch (e: Exception) {
        fail(e, DownloadProblem.CATALOG)
        false
    }

    fun deleteAll() = runWork(DownloadWork.DELETING) {
        repository.deleteAll()
    }

    fun dismissMetered() = mutable.update { it.copy(confirmMetered = emptyList()) }

    fun download(selection: List<DatabaseFile>) = transfer(selection, approved = false)

    fun approveMetered() = transfer(state.value.confirmMetered, approved = true)

    private fun transfer(selection: List<DatabaseFile>, approved: Boolean) {
        val snapshot = state.value
        if (snapshot.busy || !snapshot.canRead) return
        val files = snapshot.inventory(Instant.now()).outstanding(selection)
        if (files.isEmpty()) return dismissMetered()
        monitor.refresh()
        if (network == DownloadNetwork.OFFLINE) return dismissMetered()
        if (network == DownloadNetwork.METERED && !approved) {
            mutable.update { it.copy(confirmMetered = files) }
            return
        }
        runWork(DownloadWork.TRANSFERRING, DownloadProgress(files)) {
            fun checkActive() {
                coroutineContext.ensureActive()
                if (state.value.stopping) throw CancellationException("Download stopped")
                if (network == DownloadNetwork.OFFLINE) {
                    mutable.update { it.copy(problem = DownloadProblem.TRANSFER, failedFile = it.progress?.active?.type) }
                    throw CancellationException("Offline")
                }
                if (!approved && network == DownloadNetwork.METERED) {
                    mutable.update { it.copy(problem = DownloadProblem.METERED) }
                    throw CancellationException("Metered network")
                }
            }
            for ([index, file] in files.withIndex()) {
                checkActive()
                val active = DownloadProgress(files, index)
                mutable.update { it.copy(progress = active) }
                repository.install(file, ::checkActive, { bytes ->
                    mutable.update { it.copy(progress = active.copy(bytes = bytes)) }
                }, {
                    mutable.update { it.copy(progress = active.copy(bytes = file.size, installing = true)) }
                })
            }
        }
    }

    fun stop() {
        mutable.update { if (it.work == DownloadWork.TRANSFERRING) it.copy(stopping = true) else it }
    }

    private fun runWork(work: DownloadWork, progress: DownloadProgress? = null, action: CoroutineScope.() -> Unit) {
        if (state.value.busy) return
        mutable.update {
            it.copy(
                work = work, problem = null, failedFile = null, confirmMetered = emptyList(), progress = progress,
                interrupted = emptyList(),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            // A new activity may open while a previous transfer is still closing its files.
            databaseLock.withLock {
                var complete = false
                try {
                    action()
                    complete = true
                } catch (e: CancellationException) {
                    if (state.value.problem == null) mutable.update { it.copy(problem = DownloadProblem.STOPPED) }
                    throw e
                } catch (e: Exception) {
                    if (state.value.problem == null) fail(e, when (work) {
                        DownloadWork.CHECKING -> DownloadProblem.CHECK
                        DownloadWork.DELETING -> DownloadProblem.DELETE
                        else -> DownloadProblem.TRANSFER
                    })
                } finally {
                    // Still running on IO, even when the job is cancelled. Reopen completed files on partial success.
                    if (work == DownloadWork.TRANSFERRING) refreshDatabases()
                    if (work != DownloadWork.CHECKING) readInstalled()
                    mutable.update {
                        it.copy(
                            work = DownloadWork.IDLE, progress = null, stopping = false,
                            interrupted = if (complete) emptyList() else progress?.files.orEmpty(),
                        )
                    }
                }
            }
        }
    }

    private fun fail(error: Exception, fallback: DownloadProblem) {
        val problem = when {
            error is DatabaseStorageUnavailable -> DownloadProblem.STORAGE
            generateSequence<Throwable>(error) { it.cause }.any {
                it is SQLiteFullException || it is ErrnoException && it.errno == OsConstants.ENOSPC
            } -> DownloadProblem.SPACE
            error is DatabaseInstallFailure -> DownloadProblem.INSTALL
            else -> fallback
        }
        Log.w("Downloads", problem.message, error)
        mutable.update { it.copy(problem = problem, failedFile = it.progress?.active?.type) }
    }

    private companion object {
        val databaseLock = Mutex()
    }
}
