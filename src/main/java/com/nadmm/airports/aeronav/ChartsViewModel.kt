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
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Dtpp
import com.nadmm.airports.data.DatabaseManager.DtppCycle
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkMonitor
import com.nadmm.airports.utils.CoroutineIntentService
import com.nadmm.airports.utils.ServiceStarter
import com.nadmm.airports.utils.forEach
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** A volume of the Terminal Procedures Publication, such as EC-1, and its charts */
data class TppVolume(val code: String, val total: Int) {
    /** The part of the country it covers, such as East Central */
    val region: String? get() = REGIONS[code.substringBefore('-')]

    companion object {
        private val REGIONS = mapOf(
            "AK" to "Alaska",
            "EC" to "East Central",
            "NC" to "North Central",
            "NE" to "Northeast",
            "NW" to "Northwest",
            "PC" to "Pacific",
            "SC" to "South Central",
            "SE" to "Southeast",
            "SW" to "Southwest",
        )
    }
}

/** What's being done to a volume's charts */
sealed interface VolumeWork {
    val volume: String
    /** Downloading: [done] of [total] charts gone through */
    data class Downloading(override val volume: String, val done: Int, val total: Int) : VolumeWork
    data class Deleting(override val volume: String) : VolumeWork
}

/** What the screen says that it can't work out itself */
sealed interface ChartsEvent {
    data class Message(val text: String) : ChartsEvent
}

/**
 * The AeroNav cycle's volumes and how many of each one's charts are
 * downloaded. One volume is downloaded or deleted at a time: [DtppService]
 * is given all its charts at once and reports each, and stops when asked or
 * when this screen is left. The charts downloaded are kept, so a volume
 * picks up where it stopped.
 */
class ChartsViewModel(application: Application) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()

    var cycle by mutableStateOf<String?>(null)
        private set
    /** When the cycle starts, and ends, each null if unknown; a cycle is 28 days */
    var starts by mutableStateOf<Date?>(null)
        private set
    var expires by mutableStateOf<Date?>(null)
        private set
    val volumes = mutableStateListOf<TppVolume>()
    /** How many of each volume's charts are downloaded, by its code, once counted */
    val downloaded = mutableStateMapOf<String, Int>()
    var work by mutableStateOf<VolumeWork?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set

    private val monitor = DownloadNetworkMonitor(application)
    val network get() = monitor.network

    val expired get() = expires?.let { it.time < System.currentTimeMillis() } == true
    /** Installed ahead of its start, as a new cycle can be */
    val upcoming get() = starts?.let { it.time > System.currentTimeMillis() } == true

    private val _events = MutableSharedFlow<ChartsEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    // Charts that couldn't be downloaded, one after another; enough and it stops
    private var failuresInARow = 0
    // Ends a download the service has stopped reporting on, as if Android stopped it
    private var watchdog: Job? = null

    init {
        viewModelScope.launch {
            CoroutineIntentService.Events.events.filterIsInstance<DtppService.Result>().collect(::onResult)
        }
        viewModelScope.launch {
            load()
            volumes.forEach { count(it.code) }
        }
    }

    override fun onCleared() {
        // Leaving the screen stops a download; what's downloaded is kept
        (work as? VolumeWork.Downloading)?.let { DtppService.stop(it.volume) }
        monitor.close()
    }

    fun refreshNetwork() = monitor.refresh()

    /** Why a volume can't be downloaded now, or null if it can */
    fun whyNotDownload(): String? {
        refreshNetwork()
        return when {
            expired -> "This cycle has expired. Install the new one from Downloads."
            network == DownloadNetwork.OFFLINE -> "No internet connection"
            network == DownloadNetwork.METERED -> "Charts download on Wi-Fi unless Use mobile data freely is on"
            work != null -> "Wait for ${work?.volume} to finish"
            else -> null
        }
    }

    /** Downloads [volume]'s charts that aren't downloaded yet */
    fun download(volume: TppVolume) {
        whyNotDownload()?.let { _events.tryEmit(ChartsEvent.Message(it)); return }
        val cycle = cycle ?: return
        viewModelScope.launch {
            val names = withContext(Dispatchers.IO) { chartNames(volume.code) }
            if (names.isEmpty() || work != null) return@launch
            failuresInARow = 0
            work = VolumeWork.Downloading(volume.code, 0, names.size)
            DtppService.clearStop(volume.code)
            service(AeroNavService.ACTION_GET_CHARTS, cycle, volume.code) {
                putStringArrayListExtra(AeroNavService.PDF_NAMES, names)
                putExtra(AeroNavService.DOWNLOAD_IF_MISSING, true)
            }
            keepWatch()
        }
    }

    /** Stops the download before its next chart */
    fun stop() {
        val downloading = work as? VolumeWork.Downloading ?: return
        DtppService.stop(downloading.volume)
        finish(downloading.volume)
    }

    /** Deletes [volume]'s downloaded charts */
    fun delete(volume: TppVolume) {
        if (work != null) {
            _events.tryEmit(ChartsEvent.Message("Wait for ${work?.volume} to finish"))
            return
        }
        val cycle = cycle ?: return
        viewModelScope.launch {
            val names = withContext(Dispatchers.IO) { chartNames(volume.code) }
            work = VolumeWork.Deleting(volume.code)
            service(AeroNavService.ACTION_DELETE_CHARTS, cycle, volume.code) {
                putStringArrayListExtra(AeroNavService.PDF_NAMES, names)
            }
            // Counted once they're deleted, as the service does one thing at a time
            count(volume.code)
        }
    }

    private fun onResult(result: DtppService.Result) {
        if (result.cycle != cycle) return
        when (result.action) {
            AeroNavService.ACTION_COUNT_CHARTS -> {
                downloaded[result.volume] = result.count
                if ((work as? VolumeWork.Deleting)?.volume == result.volume) work = null
            }
            AeroNavService.ACTION_GET_CHARTS -> {
                val downloading = work as? VolumeWork.Downloading ?: return
                if (downloading.volume != result.volume) return
                val done = downloading.done + 1
                work = downloading.copy(done = done)
                failuresInARow = if (result.pdfPath.isEmpty()) failuresInARow + 1 else 0
                when {
                    failuresInARow >= MAX_FAILURES_IN_A_ROW -> {
                        DtppService.stop(downloading.volume)
                        finish(downloading.volume)
                        _events.tryEmit(ChartsEvent.Message(
                            "Stopped: ${downloading.volume}'s charts couldn't be downloaded. Try again later."))
                    }
                    done >= downloading.total -> finish(downloading.volume)
                    else -> keepWatch()
                }
            }
        }
    }

    private fun finish(volume: String) {
        watchdog?.cancel()
        work = null
        count(volume)
    }

    private fun keepWatch() {
        watchdog?.cancel()
        watchdog = viewModelScope.launch {
            delay(STALL_MILLIS)
            (work as? VolumeWork.Downloading)?.let {
                DtppService.stop(it.volume)
                finish(it.volume)
                _events.tryEmit(ChartsEvent.Message("${it.volume}'s download stopped. Tap it to carry on."))
            }
        }
    }

    private fun count(volume: String) {
        val cycle = cycle ?: return
        service(AeroNavService.ACTION_COUNT_CHARTS, cycle, volume) {}
    }

    private fun service(action: String, cycle: String, volume: String, extras: Intent.() -> Unit) {
        val intent = Intent(app, DtppService::class.java)
            .setAction(action)
            .putExtra(AeroNavService.CYCLE_NAME, cycle)
            .putExtra(AeroNavService.TPP_VOLUME, volume)
            .apply(extras)
        ServiceStarter.start(app, intent)
    }

    private fun db() = DatabaseManager.instance(app).getDatabase(DatabaseManager.DB_DTPP)

    /** A volume's charts still published, each once */
    private fun chartNames(volume: String): ArrayList<String> {
        val names = ArrayList<String>()
        db()?.query(true, Dtpp.TABLE_NAME, arrayOf(Dtpp.PDF_NAME),
            "${Dtpp.TPP_VOLUME} = ? AND ${Dtpp.USER_ACTION} != 'D'", arrayOf(volume),
            null, null, Dtpp.PDF_NAME, null)?.use { c -> c.forEach { names += c.getString(0) } }
        return names
    }

    private suspend fun load() {
        // Read off the main thread, shown on it
        val [info, list] = withContext(Dispatchers.IO) {
            val db = db() ?: return@withContext Pair<CycleInfo?, List<TppVolume>>(null, emptyList())
            val info = db.query(DtppCycle.TABLE_NAME,
                arrayOf(DtppCycle.TPP_CYCLE, DtppCycle.FROM_DATE, DtppCycle.TO_DATE),
                null, null, null, null, null).use { c ->
                if (c.moveToFirst()) CycleInfo(c.getString(0), parseDate(c.getString(1)), parseDate(c.getString(2)))
                else null
            }
            val list = ArrayList<TppVolume>()
            db.query(Dtpp.TABLE_NAME, arrayOf(Dtpp.TPP_VOLUME, "count(DISTINCT ${Dtpp.PDF_NAME})"),
                "${Dtpp.USER_ACTION} != 'D'", null, Dtpp.TPP_VOLUME, null, Dtpp.TPP_VOLUME).use { c ->
                c.forEach { list += TppVolume(c.getString(0), c.getInt(1)) }
            }
            info to list
        }
        info?.let {
            cycle = it.code
            starts = it.starts
            expires = it.ends
        }
        volumes.addAll(list)
        loaded = true
    }

    private class CycleInfo(val code: String, val starts: Date?, val ends: Date?)

    companion object {
        /** Charts in a row that can't be downloaded before the volume's download stops */
        private const val MAX_FAILURES_IN_A_ROW = 3
        /** How long without a chart before a download counts as stopped */
        private const val STALL_MILLIS = 60_000L

        /** A cycle's start or end, as the data gives it: 0901Z 12/24/26 */
        fun parseDate(text: String?): Date? = try {
            text?.let {
                SimpleDateFormat("HHmm'Z' MM/dd/yy", Locale.US)
                    .apply { timeZone = TimeZone.getTimeZone("UTC") }
                    .parse(it.trim().replace(Regex("\\s+"), " "))
            }
        } catch (_: ParseException) {
            null
        }
    }
}
