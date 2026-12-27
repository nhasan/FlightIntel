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
import com.nadmm.airports.utils.UiUtils
import java.util.concurrent.ConcurrentHashMap

/** Whole-volume work runs in this service. Airport requests use the same file operations in the screen's ViewModel. */
class DtppService : AeroNavService("dtpp") {
    override suspend fun onHandleIntent(intent: Intent?) {
        val action = intent?.action ?: return
        val cycle = intent.getStringExtra(CYCLE_NAME) ?: return
        val volume = intent.getStringExtra(TPP_VOLUME) ?: return
        if (action == ACTION_COUNT_CHARTS) {
            val count = withProcedureFiles(localDataDir, cycle, volume) { count() } ?: 0
            Events.post(Result(action, cycle, volume, count = count))
            return
        }
        val names = intent.getStringArrayListExtra(PDF_NAMES) ?: return
        when (action) {
            ACTION_GET_CHARTS -> for (name in names) {
                if (stopping.remove(volume)) break
                val path = withProcedureFiles(localDataDir, cycle, volume) { download(name) }
                Events.post(Result(action, cycle, volume, pdfPath = path.orEmpty()))
            }
            ACTION_DELETE_CHARTS -> {
                val failed = withProcedureFiles(localDataDir, cycle, volume) {
                    names.filterNot { it.isSharedLegend() }.count { !delete(it) }
                }
                when {
                    failed == null -> UiUtils.showToast(this, "Chart storage is unavailable")
                    failed > 0 -> UiUtils.showToast(this, "Some charts could not be deleted")
                }
            }
        }
    }

    companion object {
        private val stopping: MutableSet<String> = ConcurrentHashMap.newKeySet()

        fun stop(volume: String) {
            stopping += volume
        }

        fun clearStop(volume: String) {
            stopping -= volume
        }
    }

    data class Result(
        val action: String,
        val cycle: String,
        val volume: String,
        val pdfPath: String = "",
        val count: Int = 0,
    )
}
