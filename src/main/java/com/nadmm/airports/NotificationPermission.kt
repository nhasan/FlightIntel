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
package com.nadmm.airports

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.preference.PreferenceManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Ask once on Android 13 and later. Android controls whether notifications appear. */
class NotificationPermission(private val activity: ActivityBase) {
    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* The permission result does not change topic subscriptions. */ }

    fun askOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getBoolean(KEY_ASKED, false)) return
        // Let the screen's fragments start their own requests first
        activity.postRunnable({
            if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                || LocationFragmentBase.isRequestingPermission
                || prefs.getBoolean(KEY_ASKED, false)
            ) {
                // Asked again from onResume once the other request is done
                return@postRunnable
            }
            prefs.edit { putBoolean(KEY_ASKED, true) }
            MaterialAlertDialogBuilder(activity)
                .setTitle("Allow notifications?")
                .setMessage("FlightIntel sends occasional updates about the app and its data. " +
                        "You can change your choice later in Android’s notification settings.")
                .setPositiveButton("Continue") { _, _ ->
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                .setNegativeButton("Not now", null)
                .setCancelable(false)
                .show()
        }, PROMPT_DELAY_MILLIS)
    }

    private companion object {
        const val KEY_ASKED = "notification_permission_asked"
        const val PROMPT_DELAY_MILLIS = 500L
    }
}
