/*
 * FlightIntel for Pilots
 *
 * Copyright 2016-2026 Nadeem Hasan <nhasan@nadmm.com>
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
import android.text.format.DateUtils
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.utils.ClassBUtils
import com.nadmm.airports.utils.UiUtils
import com.nadmm.airports.utils.downloadedPath
import java.io.File

class ClassBService : AeroNavService("classb") {

    override suspend fun onHandleIntent(intent: Intent?) {
        if (intent?.action != ACTION_GET_CLASSB_GRAPHIC) return
        val faaCode = intent.getStringExtra(Airports.FAA_CODE)
        val name = ClassBUtils.getClassBFilename(faaCode) ?: return
        val path = classBGraphicPath(localDataDir, name) { fetch("$CLASS_B_PATH/$name", it) }
        if (path == null) UiUtils.showToast(this, "Unable to open the Class B graphic")
        Events.post(Result(ACTION_GET_CLASSB_GRAPHIC, path, faaCode))
    }

    data class Result(
        val action: String,
        val path: String?,
        val faaCode: String?
    )

    companion object {
        const val ACTION_GET_CLASSB_GRAPHIC = "flightintel.intent.action.ACTION_GET_CLASSB_GRAPHIC"
        const val PDF_PATH = "PDF_PATH"
        private const val CLASS_B_PATH = "/visual/vfr_class_B/"
    }
}

/** The service resolves the directory for each request, after onCreate. */
internal fun classBGraphicPath(
    directory: File?, name: String, now: Long = System.currentTimeMillis(), download: (File) -> Boolean,
): String? {
    val files = directory?.listFiles() ?: return null
    for (file in files) {
        if (now - file.lastModified() > DateUtils.DAY_IN_MILLIS) {
            if (!file.delete() && file.name == name) return null
        }
    }
    return downloadedPath(directory, name, download = download)
}
