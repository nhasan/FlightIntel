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

package com.nadmm.airports.afd.chart

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.afd.SearchActivity
import com.nadmm.airports.afd.airportSummary
import com.nadmm.airports.afd.withAirport
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkMonitor
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.share
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AirportChartsActivity : ActivityBase() {
    private var browser: ChartBrowser? = null
    private lateinit var connection: DownloadNetworkMonitor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        connection = DownloadNetworkMonitor(this)
        val site = intent.getStringExtra(Airports.SITE_NUMBER)
        lifecycleScope.launch {
            val overview = withContext(Dispatchers.IO) {
                site?.let { getDatabase(DB_FADDS).withAirport(it) { row -> row.airportSummary() } }
            }
            val airport = overview?.airport?.sectionalChart()
            val search = { startActivity(Intent(this@AirportChartsActivity, SearchActivity::class.java)) }
            setContent {
                FlightIntelTheme {
                    if (airport == null) {
                        ChartUnavailable(overview, back = ::finish, search = search)
                        return@FlightIntelTheme
                    }
                    val feedback = rememberFeedback()
                    val viewer = remember(feedback) {
                        ChartBrowser(
                            airport, savedInstanceState, offline = { connection.network == DownloadNetwork.OFFLINE },
                            feedback = feedback,
                        ).also { browser = it }
                    }
                    AirportCharts(
                        overview, viewer, window, feedback, offline = connection.network == DownloadNetwork.OFFLINE,
                        finish = ::finish, search = search,
                        share = { chart ->
                            val title = "${overview.toolbarSubtitle} · ${chart.layer.title}"
                            feedback.share("chart link", "$title\n${chart.url}", link = chart.url)
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        browser?.resume()
    }

    override fun onPause() {
        browser?.pause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        browser?.save(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        connection.close()
        super.onDestroy()
    }
}
