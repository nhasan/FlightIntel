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

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.afd.SearchActivity
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.utils.SystemUtils

class DtppActivity : ActivityBase() {
    private val model: DtppViewModel by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FlightIntelTheme {
                InstrumentProcedures(
                    model, localTime, back = ::finish,
                    airportSearch = { startActivity(Intent(this, SearchActivity::class.java)) },
                    downloads = { startActivity(Intent(this, DownloadActivity::class.java)) },
                    read = ::openPdf,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        localTime = prefShowLocalTime
        model.resume()
    }

    private fun openPdf(path: String) {
        try {
            SystemUtils.startPDFViewer(this, path)
        } catch (_: ActivityNotFoundException) {
            model.message("Install a PDF viewer to open charts.")
        } catch (_: SecurityException) {
            model.message("Unable to open the chart.")
        }
    }
}
