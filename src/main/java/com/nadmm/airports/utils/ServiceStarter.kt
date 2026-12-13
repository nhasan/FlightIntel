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

package com.nadmm.airports.utils

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * Starts the app's own services. Since Android 12 the system refuses to
 * start a service while it counts the app as in the background
 * (BackgroundServiceStartNotAllowedException), which it may briefly do even
 * as an activity resumes, such as after the screen is unlocked. A start it
 * refuses then waits rather than crash: while the app is visible, it's
 * tried again shortly; else once the app is in the foreground again.
 */
object ServiceStarter {
    private val TAG = ServiceStarter::class.java.simpleName
    private val main = Handler(Looper.getMainLooper())

    /** Started once the app is in the foreground again */
    private val waiting = ArrayList<Intent>()
    private var observing = false

    /** Retries while the app is visible: every 200 ms, for up to 2 s */
    private const val RETRY_MILLIS = 200L
    private const val RETRIES = 10

    /** Starts [intent]'s service, or does so as soon as the system allows */
    fun start(context: Context, intent: Intent) {
        val app = context.applicationContext
        main.post { tryStart(app, intent, RETRIES) }
    }

    private fun tryStart(app: Context, intent: Intent, retries: Int) {
        try {
            app.startService(intent)
        } catch (e: IllegalStateException) {
            // BackgroundServiceStartNotAllowedException is one
            val lifecycle = ProcessLifecycleOwner.get().lifecycle
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && retries > 0) {
                Log.w(TAG, "Couldn't start ${intent.component?.shortClassName} yet, retrying: ${e.message}")
                main.postDelayed({ tryStart(app, intent, retries - 1) }, RETRY_MILLIS)
            } else {
                Log.w(TAG, "Couldn't start ${intent.component?.shortClassName}, waiting for the foreground: ${e.message}")
                waiting += intent
                whenInForeground(app, lifecycle)
            }
        }
    }

    private fun whenInForeground(app: Context, lifecycle: Lifecycle) {
        if (observing) return
        observing = true
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                owner.lifecycle.removeObserver(this)
                observing = false
                val intents = waiting.toList()
                waiting.clear()
                // Posted, so a refusal now retries rather than re-enters here at once
                intents.forEach { main.postDelayed({ tryStart(app, it, RETRIES) }, RETRY_MILLIS) }
            }
        })
    }
}
