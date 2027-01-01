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
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.ui.DownloadNetworkMonitor
import com.nadmm.airports.utils.SystemUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

internal data class ChartsState(
    val catalog: ChartCatalog? = null,
    val unavailable: Boolean = false,
    val loading: Boolean = false,
    val saved: Map<String, VolumeUsage> = emptyMap(),
    val unreadable: Set<String> = emptySet(),
    val retry: Set<String> = emptySet(),
    val progress: VolumeProgress? = null,
    val deleting: String? = null,
) {
    val busy get() = loading || progress != null || deleting != null
}

/** A single batch belongs to this screen. Rotation and airport lookup keep the same queue. */
internal class ChartsViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val database = DatabaseManager.instance(application)
    private val notices = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = notices.asSharedFlow()
    private val app get() = getApplication<Application>()
    private val monitor = DownloadNetworkMonitor(app)
    val network get() = monitor.network
    private val mutable = MutableStateFlow(ChartsState())
    val state = mutable.asStateFlow()
    private var current: ChartsState
        get() = mutable.value
        set(value) {
            val cycle = value.catalog?.cycle?.code
            if (cycle != null && (cycle != current.catalog?.cycle?.code || value.retry != current.retry)) {
                saved["cycle"] = cycle
                saved["retry"] = ArrayList(value.retry)
            }
            mutable.value = value
        }

    private var refresh: Job? = null
    private var home = ""
    private var homeLookup: Job? = null
    private var airportRevision = -1L
    private var proceduresRevision = -1L
    private var refreshAfterWork = false

    override fun onCleared() = monitor.close()

    private fun root() = try {
        SystemUtils.getExternalDir(app, "dtpp")
    } catch (_: SecurityException) {
        null
    }

    fun resume(homeAirport: String) {
        monitor.refresh()
        val changed = homeAirport != home || airportRevision != database.airportRevision
        home = homeAirport
        if (current.loading) return
        when {
            current.catalog == null || !database.isCurrent(DatabaseType.PROCEDURES, proceduresRevision) -> refresh()
            changed -> updateHome()
        }
    }

    private fun updateHome() {
        val requested = home
        homeLookup?.cancel()
        homeLookup = viewModelScope.launch {
            val faa = withContext(Dispatchers.IO) { database.homeFaa(requested) }
            airportRevision = database.airportRevision
            current = current.copy(catalog = current.catalog?.withHome(faa))
        }
    }

    /** Verify volumes independently, home first, without waiting for every saved PDF to be read. */
    fun refresh() {
        if (current.progress != null || current.deleting != null) {
            refreshAfterWork = true
            return
        }
        homeLookup?.cancel()
        refresh?.cancel()
        val requestedHome = home
        refresh = viewModelScope.launch {
            current = current.copy(unavailable = false, loading = true)
            val result = withContext(Dispatchers.IO) {
                try {
                    database.chartCatalog(requestedHome)?.also { [catalog, revision] ->
                        if (database.isCurrent(DatabaseType.PROCEDURES, revision)) retireOldProcedures(root(), catalog.cycle)
                    }
                } catch (_: SQLiteException) {
                    null
                } catch (_: SecurityException) {
                    null
                } catch (_: IllegalStateException) {
                    // Database replacement can close a cursor while the catalog is being read.
                    null
                }
            }
            if (result == null) {
                current = ChartsState(unavailable = true)
                return@launch
            }
            val [catalog, revision] = result
            if (!database.isCurrent(DatabaseType.PROCEDURES, revision)) {
                refresh()
                return@launch
            }
            proceduresRevision = revision
            airportRevision = database.airportRevision
            val retry = catalog.retryVolumes(saved["cycle"], saved.get<ArrayList<String>>("retry").orEmpty())
            current = ChartsState(catalog, retry = retry)
            if (requestedHome != home) updateHome()
            for (volume in catalog.volumes) {
                val files = inspect(catalog.cycle, volume)
                record(volume.code, files)
            }
        }
    }

    private suspend fun inspect(cycle: ProcedureCycle, volume: ChartVolume) = withContext(Dispatchers.IO) {
        savedVolumeFiles(root(), cycle.code, volume)
    }

    private fun record(code: String, files: Map<String, Long>?) {
        current = if (files == null) current.copy(saved = current.saved - code, unreadable = current.unreadable + code)
        else current.copy(saved = current.saved + (code to VolumeUsage(files)), unreadable = current.unreadable - code)
    }

    fun stop() {
        val progress = current.progress ?: return
        current = current.copy(progress = progress.copy(stopping = true))
    }

    fun confirm(cycle: ProcedureCycle, code: String, delete: Boolean) {
        val catalog = current.catalog ?: return
        if (current.busy || cycle != catalog.cycle || code !in current.saved) return
        if (!database.isCurrent(DatabaseType.PROCEDURES, proceduresRevision)) {
            refresh()
            return
        }
        val volume = catalog.volume(code) ?: return
        monitor.refresh()
        current = if (delete) current.copy(deleting = code)
        else current.copy(progress = VolumeProgress(code, 0))
        viewModelScope.launch {
            // Files are shared with the airport screen. Recheck the selection just before operating on it.
            val files = inspect(cycle, volume)
            when {
                files == null -> record(code, null)
                delete -> delete(cycle, volume, files)
                else -> transfer(cycle, volume, files)
            }
            current = current.copy(progress = null, deleting = null)
            if (refreshAfterWork) {
                refreshAfterWork = false
                refresh()
            }
        }
    }

    private suspend fun transfer(cycle: ProcedureCycle, volume: ChartVolume, files: Map<String, Long>) {
        val code = volume.code
        val reason = volume.downloadMissing(
            files,
            interruption = {
                if (current.progress?.stopping == true) VolumeInterruption.STOPPED
                else cycle.interruption(network, Instant.now())
            },
            download = { name ->
                withContext(Dispatchers.IO) {
                    withProcedureFiles(root(), cycle.code, code) {
                        download(name)?.let { File(it).length() } ?: 0L
                    }
                }
            },
            report = { progress, saved ->
                current = current.copy(
                    saved = current.saved + (code to saved),
                    progress = progress.copy(stopping = current.progress?.stopping == true),
                )
            },
        )
        if (reason == VolumeInterruption.STORAGE) record(code, null)
        current = current.copy(
            retry = if (reason == null || reason == VolumeInterruption.STOPPED) current.retry - code
                else current.retry + code,
        )
        reason?.message?.let(notices::tryEmit)
    }

    private suspend fun delete(cycle: ProcedureCycle, volume: ChartVolume, files: Map<String, Long>) {
        val code = volume.code
        val failed = withContext(Dispatchers.IO) {
            withProcedureFiles(root(), cycle.code, code) { files.keys.count { !delete(it) } }
        }
        val remaining = inspect(cycle, volume)
        record(code, remaining)
        current = current.copy(retry = current.retry - code)
        notices.tryEmit(when {
            failed == null || remaining == null -> VolumeInterruption.STORAGE.message.orEmpty()
            failed > 0 || remaining.isNotEmpty() -> "Some charts couldn’t be deleted."
            else -> "Downloaded charts removed from $code."
        })
    }
}

internal fun ChartCatalog.retryVolumes(savedCycle: String?, volumes: List<String>): Set<String> =
    if (cycle.code == savedCycle) volumes.filterTo(mutableSetOf()) { volume(it) != null } else emptySet()
