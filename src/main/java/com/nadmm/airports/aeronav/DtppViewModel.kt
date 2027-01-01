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
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.afd.AirportCatalog
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkMonitor
import com.nadmm.airports.utils.SystemUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class ProcedureState(
    val page: ProcedurePage,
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

/** Only this Navigation entry owns the queue. Covering it with the picker keeps work in flight. */
internal class DtppViewModel(
    application: Application, private val airport: AirportCatalog, overview: AirportOverview?,
) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()
    private val monitor = DownloadNetworkMonitor(application)
    val network get() = monitor.network

    private val mutable = MutableStateFlow(ProcedureState(ProcedurePage.Loading(overview)))
    val state = mutable.asStateFlow()
    private var current: ProcedureState
        get() = mutable.value
        set(value) { mutable.value = value }

    private var refresh: Job? = null
    private var airportRevision = airport.revision

    override fun onCleared() = monitor.close()

    private fun directory() = try {
        SystemUtils.getExternalDir(app, "dtpp")
    } catch (_: SecurityException) {
        null
    }

    /** Also recheck the edition and saved files on return from Downloads or the PDF viewer. */
    fun resume() {
        monitor.refresh()
        if (current.busy || refresh?.isActive == true) return
        refresh = viewModelScope.launch {
            val revision = airport.revision
            val overview = current.page.airport.takeIf { revision == airportRevision }
            val page = withContext(Dispatchers.IO) {
                airport.procedures(overview)
            }
            airportRevision = revision
            if (page !is ProcedurePage.Ready) {
                current = ProcedureState(page)
                return@launch
            }
            val catalog = page.catalog
            withContext(Dispatchers.IO) { retireOldProcedures(directory(), catalog.cycle) }
            val saved = files(catalog) {
                buildMap {
                    for (name in catalog.files) saved(name)?.let { put(name, it) }
                }
            }
            val previous = current.downloads.takeIf { catalog == current.catalog }
            val downloads = previous?.inspected(saved.orEmpty(), catalog.files.size) ?: ProcedureDownloads(saved.orEmpty())
            current = ProcedureState(
                page, downloads, storageUnavailable = saved == null,
                confirmMetered = saved != null && previous != null && current.confirmMetered && saved.size < catalog.files.size,
                message = current.message,
            )
        }
    }

    private suspend fun <T> files(catalog: ProcedureCatalog, action: ProcedureFiles.() -> T) =
        withContext(Dispatchers.IO) {
            withProcedureFiles(directory(), catalog.cycle.code, catalog.volume, action)
        }

    fun message(text: String?) {
        current = current.copy(message = text)
    }

    fun dismissViewer() {
        current = current.copy(downloads = current.downloads.copy(requested = null))
    }

    fun consume(chart: ProcedureChart, path: String): Boolean {
        val next = current.downloads.consume(chart, path) ?: return false
        current = current.copy(downloads = next)
        return true
    }

    fun missingFile(path: String): Boolean {
        val downloads = current.downloads
        current = current.copy(
            downloads = downloads.copy(saved = downloads.saved.filterValues { it != path }),
            message = "Saved chart unavailable. Tap it to download again.",
        )
        return true
    }

    fun open(chart: ProcedureChart) {
        val catalog = current.catalog ?: return
        if (chart.deleted || current.deleting || current.storageUnavailable) return
        if (catalog.groups.none { chart in it.charts }) return
        val downloads = current.downloads
        if (chart.pdfName !in downloads.saved) {
            monitor.refresh()
            if (network == DownloadNetwork.OFFLINE) {
                dismissViewer()
                message("Connect to the internet to download this chart.")
                return
            }
        }
        val next = downloads.request(chart)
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
                // Stop finishes this file. Popping the entry cancels even a partially written PDF.
                val path = files(catalog) { download(name) { ensureActive() }.orEmpty() }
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
                if (path.isEmpty() && latest.requested?.pdfName == name) {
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
        current = current.copy(deleting = true, downloads = current.downloads.copy(requested = null))
        viewModelScope.launch {
            val removed = files(catalog) { names.filter(::delete) }
            val downloads = current.downloads
            current = current.copy(
                downloads = downloads.copy(
                    saved = downloads.saved - removed.orEmpty().toSet(), retryBatch = false,
                ),
                deleting = false, storageUnavailable = removed == null,
            )
            if (removed != null && removed.size < names.size) message("Some charts couldn’t be deleted.")
        }
    }
}
