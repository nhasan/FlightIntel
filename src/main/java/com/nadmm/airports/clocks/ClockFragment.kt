/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.clocks

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ListMenuFragment
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.ui.FragmentColumn
import com.nadmm.airports.ui.composeView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The current time and date in UTC, in the phone's time zone, and at the
 * home airport when one is set, ticking each second.
 */
class ClockFragment : FragmentBase() {
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeView {
        val now by produceState(Instant.now()) {
            while (true) {
                value = Instant.now()
                // At the next second
                delay(1000 - value.toEpochMilli() % 1000)
            }
        }
        val homeZone by produceState<ZoneId?>(null) { value = homeAirportZone() }
        FragmentColumn {
            Clock(stringResource(R.string.utc_time), now, ZoneOffset.UTC)
            Clock(stringResource(R.string.local_time), now, ZoneId.systemDefault())
            homeZone?.let { Clock(stringResource(R.string.home_time), now, it) }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        arguments?.getString(ListMenuFragment.SUBTITLE_TEXT)?.let { supportActionBar?.subtitle = it }
    }

    override fun onResume() {
        super.onResume()
        activityBase.setDrawerIndicatorEnabled(false)
    }

    /** The home airport's time zone, when one is set and known */
    private suspend fun homeAirportZone(): ZoneId? {
        val home = activityBase.prefHomeAirport?.takeIf { it.isNotBlank() } ?: return null
        return withContext(Dispatchers.IO) {
            getDatabase(DatabaseManager.DB_FADDS).query(
                Airports.TABLE_NAME, arrayOf(Airports.TIMEZONE_ID),
                "${Airports.FAA_CODE} = ? OR ${Airports.ICAO_CODE} = ?", arrayOf(home, home),
                null, null, null, "1",
            ).use { c ->
                c.takeIf { it.moveToFirst() }?.getString(0)?.takeIf { it.isNotBlank() }
            }
        }?.let { id -> try { ZoneId.of(id) } catch (_: DateTimeException) { null } }
    }

    @Composable
    private fun Clock(label: String, now: Instant, zone: ZoneId) {
        val time = now.atZone(zone)
        // UTC says so; a time zone by its abbreviation, such as EST or EDT
        val name = if (zone == ZoneOffset.UTC) "UTC" else zoneName.format(time)
        Text(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        ClockPanel {
            Text(
                "${timeFormat.format(time)} $name",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            Text(dateFormat.format(time), style = MaterialTheme.typography.bodyMedium)
        }
    }

    companion object {
        private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
        private val dateFormat = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US)
        private val zoneName = DateTimeFormatter.ofPattern("zzz", Locale.US)
    }
}
