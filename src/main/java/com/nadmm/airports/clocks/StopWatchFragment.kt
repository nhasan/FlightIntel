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

import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ListMenuFragment
import com.nadmm.airports.R
import com.nadmm.airports.clocks.StopWatchService.StopWatchBinder
import com.nadmm.airports.ui.FragmentColumn
import com.nadmm.airports.ui.KeepScreenOn
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.utils.ServiceStarter

/**
 * A stop watch for timing legs and approaches. [StopWatchService] keeps the
 * time, so it runs on while the screen is off or another app is in front;
 * leaving the screen with Back stops it.
 */
class StopWatchFragment : FragmentBase(), StopWatchService.OnTickHandler {
    private var mService: StopWatchService? = null
    private val mConnection = StopWatchConnection()

    // What the screen shows, from the service
    private var connected by mutableStateOf(false)
    private var elapsed by mutableLongStateOf(0L)
    private var running by mutableStateOf(false)
    private var legs by mutableStateOf(emptyList<Long>())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ServiceStarter.start(activityBase, Intent(activityBase, StopWatchService::class.java))
        @Suppress("DEPRECATION")
        retainInstance = true
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeView {
        // From Start until Reset, paused too
        KeepScreenOn(running || elapsed > 0)
        FragmentColumn {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                ClockPanel {
                    TimerDigits(formatTimer(elapsed), blinking = !running && elapsed > 0)
                }
                Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    when {
                        running -> {
                            Button(::actionPressed) { Text(stringResource(R.string.pause)) }
                            OutlinedButton(::legPressed) { Text(stringResource(R.string.leg)) }
                        }
                        elapsed > 0 -> {
                            Button(::actionPressed) { Text(stringResource(R.string.resume)) }
                            OutlinedButton(::resetPressed) { Text(stringResource(R.string.reset)) }
                        }
                        else -> Button(::actionPressed, enabled = connected) { Text(stringResource(R.string.start)) }
                    }
                }
                if (legs.isNotEmpty()) Legs(legs)
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        arguments?.getString(ListMenuFragment.SUBTITLE_TEXT)?.let { supportActionBar?.subtitle = it }
    }

    override fun onDestroy() {
        super.onDestroy()
        mService?.stopSelf()
    }

    override fun onResume() {
        super.onResume()
        activityBase.setDrawerIndicatorEnabled(false)
        activityBase.bindService(Intent(activityBase, StopWatchService::class.java), mConnection, 0)
    }

    override fun onPause() {
        super.onPause()
        requireActivity().unbindService(mConnection)
    }

    override fun onTick(millis: Long) {
        elapsed = millis
    }

    private fun actionPressed() {
        val service = mService ?: return
        if (!service.isRunning) {
            service.startTimimg()
        } else {
            service.stopTimimg()
        }
        showState()
    }

    private fun resetPressed() {
        mService?.reset()
        showState()
    }

    private fun legPressed() {
        mService?.addLeg()
        showState()
    }


    /** Shows the service's time, whether it runs, and its legs */
    private fun showState() {
        val service = mService
        connected = service != null
        elapsed = service?.elapsedTime ?: 0
        running = service?.isRunning == true
        legs = service?.legs?.toList().orEmpty()
    }

    /** The legs, newest first: each one's own time and the total when it ended */
    @Composable
    private fun Legs(legs: List<Long>) {
        ClockPanel {
            legs.indices.reversed().forEach { i ->
                val leg = legs[i]
                val previous = if (i == 0) 0 else legs[i - 1]
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    val style = MaterialTheme.typography.titleMedium
                    Text("Leg ${i + 1}", Modifier.weight(1f), style = style, fontWeight = FontWeight.Bold)
                    Text(formatTimer(leg - previous), Modifier.weight(1f), style = style, textAlign = TextAlign.Center)
                    Text(formatTimer(leg), Modifier.weight(1f), style = style, textAlign = TextAlign.End)
                }
            }
        }
    }

    private inner class StopWatchConnection : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            mService = (service as StopWatchBinder).service.also { it.setOnTickHandler(this@StopWatchFragment) }
            showState()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            mService?.setOnTickHandler(null)
            mService = null
            showState()
        }
    }
}
