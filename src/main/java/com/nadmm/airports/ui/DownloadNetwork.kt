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

package com.nadmm.airports.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.preference.PreferenceManager
import com.nadmm.airports.PreferencesActivity
import com.nadmm.airports.R

/** Whether charts and books can be downloaded now, and if not, why */
enum class DownloadNetwork { OK, OFFLINE, METERED }

/**
 * Follows whether downloads can happen: the network, and on mobile data,
 * the Use mobile data freely setting, read again by [refresh] on return from Settings.
 * Database downloads always ask before using a metered network. [close] stops monitoring.
 */
class DownloadNetworkMonitor(context: Context, private val alwaysConfirmMetered: Boolean = false) {
    private val app = context.applicationContext
    private val connectivity = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val main = Handler(Looper.getMainLooper())

    var network by mutableStateOf(DownloadNetwork.OK)
        private set

    private var active: Network? = null

    // Use the capabilities from the callback. Polling during a handover can still return the lost network.
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            active = network
            update(capabilities)
        }

        override fun onLost(network: Network) {
            if (network == active) {
                active = null
                update(null)
            }
        }
    }

    init {
        connectivity.registerDefaultNetworkCallback(callback, main)
        refresh()
    }

    fun refresh() {
        active = connectivity.activeNetwork
        update(connectivity.getNetworkCapabilities(active))
    }

    private fun update(capabilities: NetworkCapabilities?) {
        val freely = !alwaysConfirmMetered && PreferenceManager.getDefaultSharedPreferences(app)
            .getBoolean(PreferencesActivity.KEY_AUTO_DOWNLOAD_ON_3G, false)
        network = when {
            capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true -> DownloadNetwork.OFFLINE
            !freely && !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ->
                DownloadNetwork.METERED
            else -> DownloadNetwork.OK
        }
    }

    fun close() {
        connectivity.unregisterNetworkCallback(callback)
    }
}

/**
 * Why downloads can't happen now, shown only then: [offline] when there's
 * no connection, [metered] on mobile data, with a way to Settings.
 */
@Composable
fun DownloadNetworkNote(
    network: DownloadNetwork,
    offline: String,
    metered: String,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (network == DownloadNetwork.OK) return
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_outline_error_outline_24), contentDescription = null)
            Text(
                if (network == DownloadNetwork.OFFLINE) offline else metered,
                Modifier.weight(1f).padding(horizontal = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (network == DownloadNetwork.METERED) TextButton(onClick = onSettings) { Text("Settings") }
        }
    }
}
