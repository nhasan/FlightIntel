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
package com.nadmm.airports.aeronav

import android.content.Intent
import android.os.IBinder
import com.nadmm.airports.utils.UiUtils
import com.nadmm.airports.utils.downloadedPath
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class DtppService : AeroNavService("dtpp") {

    override suspend fun onHandleIntent(intent: Intent?) {
        intent?.action?.let { action ->
            when (action) {
                ACTION_GET_CHARTS -> {
                    getCharts(intent)
                }

                ACTION_CHECK_CHARTS -> {
                    getCharts(intent)
                }

                ACTION_DELETE_CHARTS -> {
                    deleteCharts(intent)
                }

                ACTION_COUNT_CHARTS -> {
                    countCharts(intent)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun getCharts(intent: Intent) {
        val action = intent.action ?: return
        val tppCycle = intent.getStringExtra(CYCLE_NAME) ?: return
        val tppVolume = intent.getStringExtra(TPP_VOLUME) ?: return
        val pdfNames = intent.getStringArrayListExtra(PDF_NAMES) ?: return
        val cycleDir = getCycleDir(tppCycle)
        val dir = getVolumeDir(cycleDir, tppVolume)
        val download = intent.getBooleanExtra(DOWNLOAD_IF_MISSING, true)
        for (pdfName in pdfNames) {
            // Asked to stop, as when the pilot stops a volume's download
            if (stopping.remove(tppVolume)) break
            val folder = if (pdfName == "legendAD.pdf" || pdfName == "frntmatter.pdf") cycleDir else dir
            val path = if (download) {
                downloadedPath(folder, pdfName) { fetch("/d-tpp/$tppCycle/$pdfName", it) }
            } else {
                downloadedPath(folder, pdfName)
            }

            Events.post(Result(
                    action = action,
                    cycle = tppCycle,
                    volume = tppVolume,
                    pdfName = pdfName,
                    pdfPath = path.orEmpty()
                )
            )
        }
    }

    private suspend fun deleteCharts(intent: Intent) {
        val tppCycle = intent.getStringExtra(CYCLE_NAME) ?: return
        val tppVolume = intent.getStringExtra(TPP_VOLUME) ?: return
        val pdfNames = intent.getStringArrayListExtra(PDF_NAMES) ?: return
        val dir = getVolumeDir(getCycleDir(tppCycle), tppVolume)
        if (dir == null) UiUtils.showToast(this, "Chart storage is unavailable")
        for (pdfName in pdfNames) {
            dir?.resolve(pdfName)?.delete()

            Events.post(Result(
                    action = ACTION_CHECK_CHARTS,
                    cycle = tppCycle,
                    volume = tppVolume,
                    // Named, so the screen showing it marks it as no longer downloaded
                    pdfName = pdfName
                )
            )
        }
    }

    private suspend fun countCharts(intent: Intent) {
        val tppCycle = intent.getStringExtra(CYCLE_NAME) ?: return
        val tppVolume = intent.getStringExtra(TPP_VOLUME) ?: return
        val dir = getVolumeDir(getCycleDir(tppCycle), tppVolume)
        val files = dir?.list { _, name -> !name.endsWith(".part") }
        val count = files?.size ?: 0

        Events.post(Result(
                action = ACTION_COUNT_CHARTS,
                cycle = tppCycle,
                volume = tppVolume,
                count = count
            )
        )
    }

    private fun getVolumeDir(cycleDir: File?, volume: String): File? =
        cycleDir?.resolve(volume)?.takeIf { it.isDirectory || it.mkdir() }

    companion object {
        // The volumes whose download is to stop before its next chart
        private val stopping: MutableSet<String> = ConcurrentHashMap.newKeySet()

        /** Stops [volume]'s download before its next chart; those downloaded are kept */
        fun stop(volume: String) {
            stopping += volume
        }

        /** Forgets a stop asked for earlier, before [volume] downloads again */
        fun clearStop(volume: String) {
            stopping -= volume
        }
    }

    data class Result(
        val action: String,
        val cycle: String,
        val volume: String,
        val pdfName: String = "",
        val pdfPath: String = "",
        val count: Int = 0
    )
}
