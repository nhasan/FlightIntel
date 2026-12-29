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

package com.nadmm.airports.ui.map

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.ui.screenSideInsets
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

private fun ConnectivityManager.offline() =
    getNetworkCapabilities(activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true

/** A handover can report the new network before the old one is lost. Include Data Saver blocks. */
private fun ConnectivityManager.mapConnectivity() = callbackFlow {
    val callback = object : ConnectivityManager.NetworkCallback() {
        private var current: Network? = null
        private var internet = false
        private var blocked = false

        override fun onAvailable(network: Network) {
            // A default network can be replaced without a loss callback for the previous one.
            current = network
            internet = false
            blocked = false
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            if (network != current) return
            internet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            trySend(!internet || blocked)
        }

        override fun onBlockedStatusChanged(network: Network, isBlocked: Boolean) {
            if (network != current) return
            blocked = isBlocked
            trySend(!internet || blocked)
        }

        override fun onLost(network: Network) {
            if (network != current) return
            current = null
            trySend(true)
        }
    }
    registerDefaultNetworkCallback(callback)
    trySend(offline())
    awaitClose { unregisterNetworkCallback(callback) }
}.distinctUntilChanged()

@Composable
internal fun mapOffline(): Boolean {
    val connectivity = LocalContext.current.applicationContext.getSystemService(ConnectivityManager::class.java)
    val flow = remember(connectivity) { connectivity.mapConnectivity() }
    val offline by flow.collectAsStateWithLifecycle(initialValue = remember(connectivity) { connectivity.offline() })
    return offline
}

@Composable
internal fun MapOfflineBanner(message: String = "Offline · Map detail may be limited") {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(screenSideInsets)
                .padding(horizontal = 12.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_outline_cloud_off_24), null, Modifier.size(18.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
