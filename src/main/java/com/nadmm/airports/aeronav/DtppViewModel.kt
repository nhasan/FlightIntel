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
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.afd.AirportRowReader
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Dtpp
import com.nadmm.airports.data.DatabaseManager.DtppCycle
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkMonitor
import com.nadmm.airports.utils.CoroutineIntentService
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.ServiceStarter
import com.nadmm.airports.utils.forEach
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

/** A terminal procedure's chart, as an airport's list has it */
data class TppChart(
    val name: String,
    /** Its file, which charts on one page share, as takeoff minimums and diverse vector areas do */
    val pdfName: String,
    /** Added, Changed or Deleted in this cycle, or empty */
    val userAction: String,
    /** The procedure's code, such as PYE.BRINY2, or empty */
    val code: String,
) {
    val deleted get() = userAction.startsWith("D")
}

/** A group of an airport's charts, such as its approaches, under its title */
data class TppGroup(val title: String, val charts: List<TppChart>)

/** Where a chart is: not downloaded, on its way, or on this device */
sealed interface TppChartState {
    data object NotDownloaded : TppChartState
    data object Downloading : TppChartState
    data class Downloaded(val path: String) : TppChartState
}

/** What the screen does for the procedures that it can't do itself */
sealed interface DtppEvent {
    /** Opens a chart, warning first when its cycle has [expired] */
    data class Open(val path: String, val expired: Boolean) : DtppEvent
    data class Message(val text: String) : DtppEvent
}

/**
 * An airport's terminal procedures: its cycle and volume, its charts in
 * groups, and where each chart is. A chart tapped is downloaded if need be
 * and opened, the one tapped last when several are; all the airport's
 * charts can be downloaded at once, with progress and a way to stop, or
 * deleted. [DtppService] does the downloading, one request at a time.
 */
class DtppViewModel(application: Application, saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()
    private val siteNumber: String? = saved[Airports.SITE_NUMBER]

    internal var airport by mutableStateOf<AirportListDataModel?>(null)
        private set
    val faaCode get() = airport?.faa
    var cycle by mutableStateOf<String?>(null)
        private set
    var starts by mutableStateOf<Date?>(null)
        private set
    var expires by mutableStateOf<Date?>(null)
        private set
    var volume by mutableStateOf<String?>(null)
        private set
    val groups = mutableStateListOf<TppGroup>()
    /** Each chart's state, by its file; one not here isn't downloaded */
    val states = mutableStateMapOf<String, TppChartState>()
    /** Download all's progress: charts gone through of [allTotal], while it runs */
    var allDone by mutableStateOf<Int?>(null)
        private set
    var allTotal by mutableStateOf(0)
        private set
    var deleting by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        private set

    private val monitor = DownloadNetworkMonitor(application)
    val network get() = monitor.network

    val expired get() = expires?.let { it.time < System.currentTimeMillis() } == true

    private val _events = MutableSharedFlow<DtppEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    // The chart to open once it's downloaded: the one tapped last
    private var openWhenDone: String? = null
    // The files Download all and Delete all are going through
    private val allPending = HashSet<String>()
    private val deletePending = HashSet<String>()

    init {
        viewModelScope.launch {
            CoroutineIntentService.Events.events.filterIsInstance<DtppService.Result>().collect(::onResult)
        }
        viewModelScope.launch {
            load()
            check()
        }
    }

    override fun onCleared() {
        // Leaving the screen stops Download all; what's downloaded is kept
        if (allDone != null) volume?.let { DtppService.stop(it) }
        monitor.close()
    }

    fun refreshNetwork() = monitor.refresh()

    fun state(chart: TppChart): TppChartState = states[chart.pdfName] ?: TppChartState.NotDownloaded

    /** The charts' files that can be had: those not deleted from the cycle, each once */
    private val files get() = groups.flatMap { it.charts }.filterNot { it.deleted }.map { it.pdfName }.distinct()

    /** How many of the airport's charts aren't on this device yet */
    val missing get() = files.count { states[it] !is TppChartState.Downloaded }

    /** How many are, apart from the legends, which all airports share */
    val downloadedCount get() = files.count { it != LEGENDS && states[it] is TppChartState.Downloaded }

    /** Opens [chart], downloading it first if it isn't on this device */
    fun open(chart: TppChart) {
        if (chart.deleted) return
        when (val state = state(chart)) {
            is TppChartState.Downloaded -> _events.tryEmit(DtppEvent.Open(state.path, expired))
            TppChartState.Downloading -> openWhenDone = chart.pdfName
            TppChartState.NotDownloaded -> {
                // One chart is small, so mobile data is fine; only no connection stops it
                refreshNetwork()
                if (network == DownloadNetwork.OFFLINE) {
                    _events.tryEmit(DtppEvent.Message("No internet connection: ${chart.name} can't be downloaded now"))
                    return
                }
                states[chart.pdfName] = TppChartState.Downloading
                openWhenDone = chart.pdfName
                // A stop asked for after Download all had finished would end this before it starts
                if (allDone == null) volume?.let { DtppService.clearStop(it) }
                service(AeroNavService.ACTION_GET_CHARTS, arrayListOf(chart.pdfName))
            }
        }
    }

    /** Downloads all the airport's charts not on this device yet */
    fun downloadAll() {
        refreshNetwork()
        if (network == DownloadNetwork.OFFLINE) {
            _events.tryEmit(DtppEvent.Message("No internet connection"))
            return
        }
        val names = files.filter { states[it] !is TppChartState.Downloaded }
        if (names.isEmpty() || allDone != null || deleting) return
        allPending.clear()
        allPending += names
        allTotal = names.size
        allDone = 0
        names.forEach { states[it] = TppChartState.Downloading }
        volume?.let { DtppService.clearStop(it) }
        service(AeroNavService.ACTION_CHECK_CHARTS, ArrayList(names)) {
            putExtra(AeroNavService.DOWNLOAD_IF_MISSING, true)
        }
    }

    /** Stops Download all before its next chart; those downloaded are kept */
    fun stopAll() {
        if (allDone == null) return
        volume?.let { DtppService.stop(it) }
        endAll()
    }

    /** Deletes the airport's downloaded charts, but not the legends, which all airports share */
    fun deleteAll() {
        if (allDone != null || deleting) return
        val names = files.filter { it != LEGENDS && states[it] is TppChartState.Downloaded }
        if (names.isEmpty()) return
        deletePending.clear()
        deletePending += names
        deleting = true
        service(AeroNavService.ACTION_DELETE_CHARTS, ArrayList(names))
    }

    private fun endAll() {
        allDone = null
        allPending.clear()
        // Those it didn't get to aren't on their way any more
        states.entries.removeAll { it.value == TppChartState.Downloading && it.key != openWhenDone }
    }

    private fun onResult(result: DtppService.Result) {
        if (result.cycle != cycle || result.volume != volume) return
        val name = result.pdfName
        if (name.isEmpty() || name !in files) return
        val path = result.pdfPath
        if (path.isNotEmpty()) {
            states[name] = TppChartState.Downloaded(path)
        } else {
            states.remove(name)
        }
        when (result.action) {
            AeroNavService.ACTION_GET_CHARTS -> if (openWhenDone == name) {
                openWhenDone = null
                if (path.isNotEmpty()) {
                    _events.tryEmit(DtppEvent.Open(path, expired))
                } else {
                    _events.tryEmit(DtppEvent.Message("Couldn't download the chart"))
                }
            }
            AeroNavService.ACTION_CHECK_CHARTS -> {
                if (allPending.remove(name)) {
                    allDone = (allDone ?: 0) + 1
                    if (allPending.isEmpty()) {
                        val failed = files.count { states[it] !is TppChartState.Downloaded }
                        endAll()
                        if (failed > 0) {
                            _events.tryEmit(DtppEvent.Message("${chartCount(failed)} couldn't be downloaded"))
                        }
                    }
                }
                if (deletePending.remove(name) && deletePending.isEmpty()) deleting = false
            }
        }
    }

    /** Asks which charts are on this device, downloading none */
    private fun check() {
        val names = files
        if (names.isEmpty()) return
        volume?.let { DtppService.clearStop(it) }
        service(AeroNavService.ACTION_CHECK_CHARTS, ArrayList(names)) {
            putExtra(AeroNavService.DOWNLOAD_IF_MISSING, false)
        }
    }

    private fun service(action: String, names: ArrayList<String>, extras: Intent.() -> Unit = {}) {
        val cycle = cycle ?: return
        val volume = volume ?: return
        val intent = Intent(app, DtppService::class.java)
            .setAction(action)
            .putExtra(AeroNavService.CYCLE_NAME, cycle)
            .putExtra(AeroNavService.TPP_VOLUME, volume)
            .putStringArrayListExtra(AeroNavService.PDF_NAMES, names)
            .apply(extras)
        ServiceStarter.start(app, intent)
    }

    private suspend fun load() {
        val site = siteNumber ?: return
        val info = withContext(Dispatchers.IO) { read(site) } ?: run { loaded = true; return }
        airport = info.airport
        cycle = info.cycle
        starts = info.starts
        expires = info.expires
        volume = info.volume
        groups.addAll(info.groups)
        loaded = true
    }

    private class Info(
        val airport: AirportListDataModel, val cycle: String?, val starts: Date?, val expires: Date?,
        val volume: String?, val groups: List<TppGroup>,
    )

    private fun read(site: String): Info? {
        val manager = DatabaseManager.instance(app)
        val fadds = manager.getDatabase(DatabaseManager.DB_FADDS) ?: return null
        val airport = fadds.query(
            Airports.TABLE_NAME, null, "${Airports.SITE_NUMBER} = ?", arrayOf(site), null, null, null,
        ).use { c ->
            if (!c.moveToFirst()) return null
            AirportRowReader(c).read()
        }
        // The summary uses the ICAO identifier when present. Procedure records are keyed by FAA code.
        val faaCode = airport.faa
        val db = manager.getDatabase(DatabaseManager.DB_DTPP)
            ?: return Info(airport, null, null, null, null, emptyList())
        var cycle: String? = null
        var starts: Date? = null
        var expires: Date? = null
        db.query(DtppCycle.TABLE_NAME, arrayOf(DtppCycle.TPP_CYCLE, DtppCycle.FROM_DATE, DtppCycle.TO_DATE),
            null, null, null, null, null).use { c ->
            if (c.moveToFirst()) {
                cycle = c.getString(0)
                starts = ChartsViewModel.parseDate(c.getString(1))
                expires = ChartsViewModel.parseDate(c.getString(2))
            }
        }
        val volume = db.query(Dtpp.TABLE_NAME, arrayOf(Dtpp.TPP_VOLUME), "${Dtpp.FAA_CODE} = ?",
            arrayOf(faaCode), null, null, null, "1").use { c -> if (c.moveToFirst()) c.getString(0) else null }
        val groups = ArrayList<TppGroup>()
        for (codes in CHART_GROUPS) {
            val charts = ArrayList<TppChart>()
            db.query(Dtpp.TABLE_NAME,
                arrayOf(Dtpp.CHART_NAME, Dtpp.PDF_NAME, Dtpp.USER_ACTION, Dtpp.FAANFD18_CODE),
                "${Dtpp.FAA_CODE} = ? AND ${Dtpp.CHART_CODE} IN (${codes.joinToString(",") { "?" }})",
                arrayOf(faaCode, *codes.toTypedArray()), null, null, null).use { c ->
                c.forEach {
                    charts += TppChart(c.getString(0), c.getString(1), c.getString(2).orEmpty(), c.getString(3).orEmpty())
                }
            }
            if (charts.isNotEmpty()) groups += TppGroup(DataUtils.decodeChartCode(codes.first()), charts)
        }
        // The legends and general information, at the end of the publication
        groups += TppGroup("Other", listOf(TppChart("Legends & General Information", LEGENDS, "", "")))
        return Info(airport, cycle, starts, expires, volume, groups)
    }

    companion object {
        /** The publication's front matter: its legends, abbreviations and general information */
        const val LEGENDS = "frntmatter.pdf"

        /**
         * The groups of charts, in the order shown, each by its chart codes.
         * The d-TPP data gives arrivals as STR and obstacle departures as
         * ODP; STAR and DPO, which this screen once looked for, are kept in
         * case older data has them.
         */
        val CHART_GROUPS = listOf(
            listOf("APD"),
            listOf("MIN"),
            listOf("STR", "STAR"),
            listOf("IAP"),
            listOf("DP"),
            listOf("DAU"),
            listOf("ODP", "DPO"),
            listOf("LAH"),
            listOf("HOT"),
        )
    }
}
