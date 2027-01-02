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

package com.nadmm.airports.wx

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.content.res.Configuration.ORIENTATION_PORTRAIT
import androidx.compose.runtime.mutableStateOf
import com.nadmm.airports.ui.ScreenLayout
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.metar.MetarRepository
import com.nadmm.airports.wx.metar.StationReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTabsTest {
    @Test fun untouchedRawReportsFollowTabletSizeEvenAfterRotationOrResize() {
        val choice = mutableStateOf<Boolean?>(null)
        for (orientation in listOf(ORIENTATION_PORTRAIT, ORIENTATION_LANDSCAPE)) {
            assertFalse(RawReportExpansion(ScreenLayout(599, orientation, 1f), choice).expanded)
            assertTrue(RawReportExpansion(ScreenLayout(600, orientation, 1.5f), choice).expanded)
        }
    }

    @Test fun rawReportChoicesSurviveRestorationAndStayIndependent() {
        val tablet = ScreenLayout(720, ORIENTATION_PORTRAIT, 1f)
        val phone = ScreenLayout(400, ORIENTATION_LANDSCAPE, 1f)
        val choice = mutableStateOf<Boolean?>(null)
        RawReportExpansion(tablet, choice).toggle()
        val restored = mutableStateOf(choice.value)
        assertFalse(RawReportExpansion(tablet, restored).expanded)
        assertTrue(RawReportExpansion(tablet, mutableStateOf(null)).expanded)
        RawReportExpansion(phone, restored).toggle()
        assertTrue(RawReportExpansion(phone, restored).expanded)
        assertFalse(RawReportExpansion(tablet, choice).expanded)
    }

    @Test fun reportsAndChartsKeepTheirSwipeOrder() {
        assertEquals(
            listOf("METAR", "TAF", "PIREP", "Winds Aloft", "GFA", "SIGMETs", "Prog Charts", "Icing"),
            WeatherTab.entries.map { it.label },
        )
        assertEquals(WeatherTab.METAR, WeatherTab.entries.first())
    }

    @Test fun reportsFromTheSameStationReuseTheObservationUntilItExpires() {
        val fetched = 1_780_000_000_000L
        val initial = StationDetailState()
        assertTrue(initial.needsObservation(fetched))
        assertFalse(initial.copy(refreshing = true).needsObservation(fetched))
        val report = StationReport(Metar(stationId = "KDEN", fetchTime = fetched), ReportStatus.AVAILABLE)
        val ready = initial.copy(report = report)
        assertTrue(ready.needsObservation(fetched - 1))
        assertFalse(ready.needsObservation(fetched))
        assertFalse(ready.needsObservation(fetched + MetarRepository.maxAge - 1))
        assertTrue(ready.needsObservation(fetched + MetarRepository.maxAge))
        assertTrue(initial.copy(report = StationReport(null, ReportStatus.FAILED)).needsObservation(fetched))
    }
}
