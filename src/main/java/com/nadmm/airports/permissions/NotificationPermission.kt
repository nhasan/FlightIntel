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

package com.nadmm.airports.permissions

import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.nadmm.airports.R
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.ui.navigation.LocalDrawerOpen

private const val KEY_ASKED = "notification_permission_asked"

/** Only composed by the Airports and Weather home screens, once the initial source is known. */
@Composable
internal fun NotificationPermission(coordinator: PermissionCoordinator, nearby: Boolean, loaded: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val prefs = context.flightPreferences
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Display is controlled by Android. The result never changes Firebase subscriptions.
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (lifecycle != Lifecycle.State.RESUMED || LocalDrawerOpen.current ||
        !coordinator.canOfferNotifications(nearby, loaded) || prefs.getBoolean(KEY_ASKED, false)
    ) return

    // Wait for the host window to be in front. The dialog itself will take focus.
    val focused = LocalWindowInfo.current.isWindowFocused
    var showing by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (focused && context.checkSelfPermission(POST_NOTIFICATIONS) != PERMISSION_GRANTED) showing = true
    }
    if (showing) {
        NotificationPermissionDialog { proceed ->
            if (!showing) return@NotificationPermissionDialog
            showing = false
            prefs.edit { putBoolean(KEY_ASKED, true) }
            if (proceed) launcher.launch(POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun NotificationPermissionDialog(onChoice: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onChoice(false) },
        icon = { Icon(painterResource(R.drawable.ic_outline_notifications_24), null) },
        title = { Text("Get FlightIntel updates?") },
        text = {
            Text(
                "Receive occasional notifications about FlightIntel and new data releases. " +
                    "You can change this later in Android’s notification settings."
            )
        },
        confirmButton = { TextButton(onClick = { onChoice(true) }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = { onChoice(false) }) { Text("Not now") } },
    )
}
