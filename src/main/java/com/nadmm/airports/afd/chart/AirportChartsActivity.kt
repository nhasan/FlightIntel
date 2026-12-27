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

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.afd.SearchActivity
import com.nadmm.airports.afd.airportSummary
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkMonitor
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.utils.UiUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AirportChartsActivity : ActivityBase() {
    private var browser: ChartBrowser? = null
    private lateinit var connection: DownloadNetworkMonitor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        connection = DownloadNetworkMonitor(this)
        val site = intent.getStringExtra(Airports.SITE_NUMBER) ?: return finish()
        lifecycleScope.launch {
            val overview = withContext(Dispatchers.IO) {
                getAirportDetails(site)?.use { it.airportSummary() }
            }
            val airport = overview?.airport?.sectionalChart()
            if (airport == null) {
                message("Airport coordinates unavailable.")
                return@launch finish()
            }
            val viewer = ChartBrowser(
                airport, savedInstanceState, offline = { connection.network == DownloadNetwork.OFFLINE },
                openBrowser = { launchExternal(Intent(Intent.ACTION_VIEW, it.toUri()), "No browser available.") },
                message = ::message,
            )
            browser = viewer
            setContent {
                FlightIntelTheme {
                    AirportCharts(
                        overview, viewer, window, offline = connection.network == DownloadNetwork.OFFLINE,
                        finish = ::finish,
                        search = { startActivity(Intent(this@AirportChartsActivity, SearchActivity::class.java)) },
                        share = { share(overview.toolbarSubtitle, it) },
                    )
                }
            }
        }
    }

    private fun share(airport: String, chart: AirportChart) {
        val title = "$airport · ${chart.layer.title}"
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "$title\n${chart.url}")
        launchExternal(Intent.createChooser(send, "Share chart link"), "No app available to share the chart.")
    }

    private fun launchExternal(intent: Intent, unavailable: String) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            message(unavailable)
        } catch (_: SecurityException) {
            message(unavailable)
        }
    }

    private fun message(text: String) = UiUtils.showToast(this, text)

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
