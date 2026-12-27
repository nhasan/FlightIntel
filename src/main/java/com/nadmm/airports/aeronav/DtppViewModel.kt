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
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkMonitor
import com.nadmm.airports.utils.SystemUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class ProcedureState(
    val page: ProcedurePage = ProcedurePage.Loading,
    val downloads: ProcedureDownloads = ProcedureDownloads(),
    val storageUnavailable: Boolean = false,
    val deleting: Boolean = false,
    val confirmMetered: Boolean = false,
    val message: String? = null,
) {
    val catalog get() = (page as? ProcedurePage.Ready)?.catalog
    val busy get() = downloads.active != null || deleting
    val missing get() = (catalog?.files?.size ?: 0) - downloads.saved.size
}

/** Own the queue for one airport visit. Rotation and opening a PDF keep it, leaving cancels unstarted files. */
internal class DtppViewModel(application: Application, saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()
    private val site: String? = saved[Airports.SITE_NUMBER]
    private val monitor = DownloadNetworkMonitor(application)
    val network get() = monitor.network

    private val mutable = MutableStateFlow(ProcedureState())
    val state = mutable.asStateFlow()
    private var current: ProcedureState
        get() = mutable.value
        set(value) { mutable.value = value }

    private var refresh: Job? = null

    override fun onCleared() = monitor.close()

    /** Also recheck the edition and saved files on return from Downloads or the PDF viewer. */
    fun resume() {
        monitor.refresh()
        if (current.busy || refresh?.isActive == true) return
        refresh = viewModelScope.launch {
            val page = withContext(Dispatchers.IO) {
                try {
                    DatabaseManager.instance(app).procedures(site).also { page ->
                        if (page is ProcedurePage.Ready) {
                            retireOldProcedures(SystemUtils.getExternalDir(app, "dtpp"), page.catalog.cycle)
                        }
                    }
                } catch (_: SQLiteException) {
                    ProcedurePage.Unavailable("Unable to read instrument procedures.")
                }
            }
            if (page !is ProcedurePage.Ready) {
                current = ProcedureState(page)
                return@launch
            }
            val catalog = page.catalog
            val saved = files(catalog) {
                buildMap {
                    for (name in catalog.files) saved(name)?.let { put(name, it) }
                }
            }
            val previous = current.downloads.takeIf { catalog.cycle == current.catalog?.cycle }
            val failed = previous?.failed.orEmpty().intersect(catalog.files.toSet()) - saved.orEmpty().keys
            val downloads = ProcedureDownloads(
                saved.orEmpty(), failed, retryBatch = failed.isNotEmpty() && previous?.retryBatch == true,
                viewer = previous?.viewer?.takeIf { saved?.containsKey(it) == true },
            )
            current = ProcedureState(
                page, downloads, storageUnavailable = saved == null,
                confirmMetered = previous != null && current.confirmMetered, message = current.message,
            )
        }
    }

    private suspend fun <T> files(catalog: ProcedureCatalog, action: ProcedureFiles.() -> T) =
        withContext(Dispatchers.IO) {
            withProcedureFiles(SystemUtils.getExternalDir(app, "dtpp"), catalog.cycle.code, catalog.volume, action)
        }

    fun message(text: String?) {
        current = current.copy(message = text)
    }

    fun dismissViewer() {
        current = current.copy(downloads = current.downloads.copy(viewer = null))
    }

    /** The device can lose access to an already listed chart while the screen is open. */
    suspend fun canOpen(name: String, path: String): Boolean {
        val readable = withContext(Dispatchers.IO) { completePdf(File(path)) }
        val downloads = current.downloads
        if (downloads.viewer != name || downloads.saved[name] != path) return false
        if (!readable) {
            current = current.copy(
                downloads = downloads.copy(saved = downloads.saved - name, viewer = null),
                message = "Saved chart unavailable. Tap it to download again.",
            )
        }
        return readable
    }

    fun open(chart: ProcedureChart) {
        if (chart.deleted || current.deleting || current.storageUnavailable) return
        val downloads = current.downloads
        if (chart.pdfName !in downloads.saved) {
            monitor.refresh()
            if (network == DownloadNetwork.OFFLINE) {
                message("Connect to the internet to download this chart.")
                return
            }
        }
        val next = downloads.request(chart.pdfName)
        current = current.copy(downloads = next)
        if (downloads.active == null && next.active != null) transfer(metered = false)
    }

    fun dismissMetered() {
        current = current.copy(confirmMetered = false)
    }

    fun downloadAll(metered: Boolean = false) {
        val catalog = current.catalog ?: return
        if (current.busy || current.storageUnavailable || current.missing == 0) return
        monitor.refresh()
        dismissMetered()
        when {
            network == DownloadNetwork.OFFLINE -> message("No internet connection.")
            network == DownloadNetwork.METERED && !metered -> current = current.copy(confirmMetered = true)
            else -> {
                current = current.copy(downloads = current.downloads.downloadAll(catalog.files))
                transfer(metered)
            }
        }
    }

    fun stop() {
        current = current.copy(downloads = current.downloads.stop())
    }

    private fun transfer(metered: Boolean) {
        val catalog = current.catalog ?: return
        refresh?.cancel()
        viewModelScope.launch {
            var consecutiveFailures = 0
            while (true) {
                val downloads = current.downloads
                val name = downloads.active ?: break
                val ask = downloads.bulk && network == DownloadNetwork.METERED && !metered
                if (ask || network == DownloadNetwork.OFFLINE) {
                    current = current.copy(downloads = downloads.interrupted(), confirmMetered = ask)
                    if (!ask) message("Download interrupted. Saved charts are still available.")
                    break
                }
                val path = files(catalog) { download(name).orEmpty() }
                // A tap or Stop can change the queue during the transfer. Complete against the latest state.
                val latest = current.downloads
                if (path == null) {
                    current = current.copy(downloads = latest.interrupted(), storageUnavailable = true)
                    break
                }
                val next = latest.completed(name, path.ifEmpty { null })
                current = current.copy(downloads = next)
                consecutiveFailures = if (path.isEmpty()) consecutiveFailures + 1 else 0
                if (consecutiveFailures >= 3 && next.bulk) {
                    current = current.copy(downloads = next.interrupted())
                    message("Download interrupted. Retry to continue with the missing charts.")
                    break
                }
                if (path.isEmpty() && latest.openAfter == name) {
                    message("Couldn’t download the chart. Tap it to retry.")
                } else if (latest.bulk && !next.bulk && !latest.stopping && next.failed.isNotEmpty()) {
                    message("Some charts couldn’t be downloaded. Retry to finish.")
                }
            }
        }
    }

    fun deleteAll() {
        val catalog = current.catalog ?: return
        if (current.busy || current.storageUnavailable) return
        val names = current.downloads.removable
        if (names.isEmpty()) return
        refresh?.cancel()
        current = current.copy(deleting = true)
        viewModelScope.launch {
            val removed = files(catalog) { names.filter(::delete) }
            val downloads = current.downloads
            current = current.copy(
                downloads = downloads.copy(
                    saved = downloads.saved - removed.orEmpty().toSet(), viewer = null, retryBatch = false,
                ),
                deleting = false, storageUnavailable = removed == null,
            )
            if (removed != null && removed.size < names.size) message("Some charts couldn’t be deleted.")
        }
    }
}
