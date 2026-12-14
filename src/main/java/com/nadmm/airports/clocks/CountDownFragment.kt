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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ListMenuFragment
import com.nadmm.airports.R
import com.nadmm.airports.clocks.CountDownService.CountDownBinder
import com.nadmm.airports.ui.FragmentColumn
import com.nadmm.airports.ui.KeepScreenOn
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.utils.ServiceStarter

/**
 * A countdown timer for timing approaches and holds: set with plus and
 * minus buttons for the minutes and seconds, then started. [CountDownService]
 * keeps the time, so it runs on while the screen is off or another app is in
 * front; leaving the screen with Back stops it.
 */
class CountDownFragment : FragmentBase(), CountDownService.OnTickHandler {
    private enum class Mode { SETTING, RUNNING, PAUSED, FINISHED }

    private var mService: CountDownService? = null
    private val mConnection = CountDownConnection()
    private val mHandler = Handler(Looper.getMainLooper())

    // The time set, to restart from or go back to
    private var mLastMillis: Long = 0

    // What the screen shows
    private var remaining by mutableLongStateOf(0L)
    private var mode by mutableStateOf(Mode.SETTING)
    private var connected by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ServiceStarter.start(activityBase, Intent(activityBase, CountDownService::class.java))
        @Suppress("DEPRECATION")
        retainInstance = true
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeView {
        // From Start until Reset, paused or blinking at zero too
        KeepScreenOn(mode != Mode.SETTING)
        FragmentColumn {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                ClockPanel {
                    // The time is set with these, and they keep their place while it runs
                    val setting = mode == Mode.SETTING
                    Row(Modifier.alpha(if (setting) 1f else 0f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Step(R.drawable.ic_outline_add_24, "Add a minute", setting) { addMinute() }
                        Step(R.drawable.ic_outline_add_24, "Add a second", setting) { addSecond() }
                    }
                    TimerDigits(formatTimer(remaining), blinking = mode == Mode.PAUSED || mode == Mode.FINISHED)
                    Row(Modifier.alpha(if (setting) 1f else 0f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Step(R.drawable.ic_outline_remove_24, "Take away a minute", setting) { takeMinute() }
                        Step(R.drawable.ic_outline_remove_24, "Take away a second", setting) { takeSecond() }
                    }
                }
                Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    when (mode) {
                        Mode.SETTING -> {
                            Button(::actionPressed, enabled = connected && remaining > 0) {
                                Text(stringResource(R.string.start))
                            }
                            if (remaining > 0) OutlinedButton(::resetPressed) { Text(stringResource(R.string.reset)) }
                        }
                        Mode.RUNNING -> Button(::actionPressed) { Text(stringResource(R.string.pause)) }
                        Mode.PAUSED -> {
                            Button(::actionPressed) { Text(stringResource(R.string.resume)) }
                            if (remaining > 0) OutlinedButton(::resetPressed) { Text(stringResource(R.string.reset)) }
                        }
                        Mode.FINISHED -> {
                            Button(::restartPressed) { Text(stringResource(R.string.restart)) }
                            OutlinedButton(::resetPressed) { Text(stringResource(R.string.reset)) }
                        }
                    }
                }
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
        activityBase.bindService(Intent(activityBase, CountDownService::class.java), mConnection, 0)
    }

    override fun onPause() {
        super.onPause()
        requireActivity().unbindService(mConnection)
        mHandler.removeCallbacksAndMessages(null)
    }

    override fun onTick(millis: Long) {
        remaining = millis
        // At zero, it shows 00:00.0 for a moment before it blinks
        if (millis == 0L) mHandler.postDelayed({ showState() }, DateUtils.SECOND_IN_MILLIS)
    }

    @Composable
    private fun Step(@DrawableRes icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
        FilledTonalIconButton(onClick = onClick, enabled = enabled) {
            Icon(painterResource(icon), contentDescription = description)
        }
    }

    // Setting the time: minutes wrap within the hour, seconds within the minute
    private fun addMinute() {
        remaining = (remaining + DateUtils.MINUTE_IN_MILLIS) % DateUtils.HOUR_IN_MILLIS
    }

    private fun takeMinute() {
        remaining = (remaining - DateUtils.MINUTE_IN_MILLIS + DateUtils.HOUR_IN_MILLIS) % DateUtils.HOUR_IN_MILLIS
    }

    private fun addSecond() {
        remaining = if (remaining % DateUtils.MINUTE_IN_MILLIS / DateUtils.SECOND_IN_MILLIS < 59) {
            remaining + DateUtils.SECOND_IN_MILLIS
        } else {
            remaining / DateUtils.MINUTE_IN_MILLIS * DateUtils.MINUTE_IN_MILLIS
        }
    }

    private fun takeSecond() {
        remaining = if (remaining % DateUtils.MINUTE_IN_MILLIS > 0) {
            remaining - DateUtils.SECOND_IN_MILLIS
        } else {
            (remaining / DateUtils.MINUTE_IN_MILLIS + 1) * DateUtils.MINUTE_IN_MILLIS - DateUtils.SECOND_IN_MILLIS
        }
    }

    private fun actionPressed() {
        val service = mService ?: return
        if (!service.isRunning) {
            if (service.isReset) mLastMillis = remaining
            service.startCountDown(remaining)
        } else {
            service.stopCountDown()
        }
        showState()
    }

    private fun resetPressed() {
        if (mode == Mode.SETTING) {
            remaining = 0
        } else {
            mService?.resetCountDown()
            remaining = mLastMillis
        }
        showState()
    }

    private fun restartPressed() {
        remaining = mLastMillis
        mService?.startCountDown(remaining)
        showState()
    }


    /** Shows what the service is doing */
    private fun showState() {
        val service = mService
        connected = service != null
        mode = when {
            service == null || service.isReset -> Mode.SETTING
            service.isRunning -> Mode.RUNNING
            service.isFinished -> Mode.FINISHED
            else -> Mode.PAUSED
        }
    }

    private inner class CountDownConnection : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            mService = (service as CountDownBinder).service.also { it.setOnTickHandler(this@CountDownFragment) }
            showState()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            mService?.setOnTickHandler(null)
            mService = null
            showState()
        }
    }
}
