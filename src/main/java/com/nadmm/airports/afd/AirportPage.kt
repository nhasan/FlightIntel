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

package com.nadmm.airports.afd

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.aeronav.DtppViewModel
import com.nadmm.airports.aeronav.InstrumentProcedures
import com.nadmm.airports.afd.chart.AirportChartsPage
import com.nadmm.airports.afd.communications.CommunicationsScreen
import com.nadmm.airports.afd.ils.IlsDetailsScreen
import com.nadmm.airports.afd.navaid.NavaidDetailsScreen
import com.nadmm.airports.afd.navaid.NearbyNavaidsScreen
import com.nadmm.airports.afd.runway.RunwayDetailsScreen
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.dof.AirportObstaclesPage
import com.nadmm.airports.notams.NotamPage
import com.nadmm.airports.notams.NotamSession
import com.nadmm.airports.tfr.AirportTfrPage
import com.nadmm.airports.tfr.TfrListViewModel
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.dial
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.wx.AirportWeatherPage
import com.nadmm.airports.wx.chart.WeatherCharts

@Composable
internal fun ActivityBase.AirportPage(
    airport: AirportDetailsViewModel, page: AirportRoute.Page, notices: NotamSession?,
    tfrs: TfrListViewModel?, weatherCharts: WeatherCharts?, navigate: () -> Unit, open: (AirportRoute) -> Unit,
) {
    val catalog = airport.catalog
    val search = { open(AirportRoute.SwitchAirport(catalog.site, page as? AirportRoute.Switchable)) }
    var localTime by remember { mutableStateOf(prefShowLocalTime) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { localTime = prefShowLocalTime }
    val width = LocalWindowInfo.current.containerDpSize.width
    val fontScale = LocalDensity.current.fontScale
    when (page) {
        is AirportRoute.Details -> AirportDetailsPage(airport, localTime, navigate, search, open)
        is AirportRoute.Communications -> {
            var contacts by rememberSaveable { mutableStateOf(page.contacts) }
            val title = if (width < 112.dp + 170.dp * fontScale) "Comms" else stringResource(R.string.communications)
            val switch = { open(AirportRoute.SwitchAirport(catalog.site, page.copy(contacts = contacts))) }
            AirportPageLayout(title, navigate, switch) {
                AirportContent("Communications unavailable.", catalog::communications) { data ->
                    Box(Modifier.fillMaxSize()) {
                        val feedback = rememberFeedback()
                        CommunicationsScreen(data, contacts, localTime, feedback::dial) { contacts = it }
                        FeedbackHost(feedback, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(screenInsets))
                    }
                }
            }
        }
        AirportRoute.Procedures -> InstrumentProcedures(
            model = viewModel { DtppViewModel(application, catalog, airport.current?.overview) },
            localTime = localTime, back = navigate, airportSearch = search,
            downloads = { code -> open(AirportRoute.Downloads(DatabaseType.PROCEDURES, code)) },
        )
        is AirportRoute.Charts -> {
            val current = airport.current?.overview
            val switch = { chart: AirportRoute.Charts -> open(AirportRoute.SwitchAirport(catalog.site, chart)) }
            // Use the same saveable call site when Details hasn't loaded after process recreation.
            AirportRecordPage(Unit, { current ?: catalog.overview() }) { result, retry ->
                val overview = result.data ?: current
                if (result.loading && overview == null) AirportProgress()
                else AirportChartsPage(overview, page, navigate, switch, retry)
            }
        }
        is AirportRoute.Obstacles -> {
            val current = airport.current?.overview?.airport
            AirportRecordPage(Unit, { current ?: catalog.identity() }) { result, retry ->
                val field = result.data ?: current
                if (result.loading && field == null) AirportProgress()
                else AirportObstaclesPage(field, page, navigate, retry, downloads = {
                    open(AirportRoute.Downloads(DatabaseType.OBSTACLES, field?.code))
                }) { destination ->
                    open(AirportRoute.SwitchAirport(catalog.site, destination))
                }
            }
        }
        is AirportRoute.Notams, AirportRoute.NavaidNotams, is AirportRoute.NotamMap -> NotamPage(
            checkNotNull(notices), airport, page, localTime, navigate, open,
        )
        is AirportRoute.NearbyTfrs, is AirportRoute.TfrDetails -> AirportTfrPage(
            checkNotNull(tfrs), airport, page, localTime, navigate, open,
        )
        is AirportRoute.NearbyWeather, is AirportRoute.WeatherStation -> AirportWeatherPage(
            airport, page, weatherCharts, localTime, navigate, open,
        )
        is AirportRoute.Runway -> AirportPageLayout(page.title(), navigate, search) {
            AirportContent(
                "Landing area details unavailable.", { catalog.runway(page.id, airport.current?.field) },
            ) { data ->
                val overview = data.field.overview
                val weather by airport.weather.collectAsStateWithLifecycle()
                if (!data.area.helipad && overview.airport.operational) {
                    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { airport.restoreRunwayWeather(overview.stationId) }
                }
                RunwayDetailsScreen(data, weather.reports[overview.stationId], localTime) { end ->
                    end.aids.ils?.let { open(AirportRoute.Ils(end.id, it)) }
                }
            }
        }
        is AirportRoute.Ils -> {
            val title = page.title(compact = width < 120.dp + 230.dp * fontScale)
            AirportPageLayout(title, navigate, search) {
                AirportContent(
                    "Landing system details unavailable.", { catalog.ils(page, airport.current?.overview) },
                ) { data -> IlsDetailsScreen(data, localTime) { open(AirportRoute.Notams()) } }
            }
        }
        AirportRoute.NearbyNavaids -> {
            var preferredRadius by remember { mutableIntStateOf(prefNearbyRadius) }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { preferredRadius = prefNearbyRadius }
            val radius = preferredRadius
            AirportRecordPage(radius, { catalog.navaids(airport.current?.overview)?.nearby(radius) }) { result, retry ->
                NearbyNavaidsScreen(result, radius, localTime, navigate, search, retry) { station ->
                    val key = AirportDestination.Navaid(station.rowId, station.ident, station.type, station.name)
                    open(AirportRoute.Navaid(key))
                }
            }
        }
        is AirportRoute.Navaid -> AirportPageLayout(stringResource(R.string.navaid_details), navigate, search) {
            val station = page.station
            AirportContent("Navaid details unavailable.", {
                catalog.navaids(airport.current?.overview)?.details(
                    station.rowId, station.ident, station.type, station.name,
                )
            }) { data ->
                NavaidDetailsScreen(data, localTime) { open(AirportRoute.NavaidNotams) }
            }
        }
    }
}

@Composable
private fun <T : Any> ActivityBase.AirportContent(message: String, read: () -> T?, content: @Composable (T) -> Unit) {
    AirportRecordPage(Unit, read) { result, retry ->
        if (result.data == null) AirportStatus(result.loading, message, retry)
        else content(result.data)
    }
}

@Composable
internal fun <K : Any, T : Any> ActivityBase.AirportRecordPage(
    request: K, read: () -> T?, content: @Composable (AirportResult<T>, () -> Unit) -> Unit,
) {
    val model = viewModel { AirportRecordViewModel<K, T>() }
    val result = airportResult(model.record)
    fun load() = model.record.load(request, dbManager.airportRevision, read)
    key(request) { LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { load() } }
    content(result, ::load)
}

@Composable
internal fun <T : Any> ActivityBase.airportResult(record: AirportRecord<*, T>): AirportResult<T> {
    val result by record.state.collectAsStateWithLifecycle()
    if (result.missingDatabase) LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { showDatabaseUnavailable() }
    return result
}

@Composable
internal fun AirportProgress() {
    Box(Modifier.fillMaxSize().windowInsetsPadding(screenInsets), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
internal fun AirportStatus(loading: Boolean, message: String, retry: (() -> Unit)? = null) {
    if (loading) return AirportProgress()
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(screenInsets).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (retry == null) Text(message, textAlign = TextAlign.Center)
        else InlineFeedback(message, Modifier.widthIn(max = 480.dp), onAction = retry)
    }
}
