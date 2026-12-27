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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.fragmentInsets

internal enum class NearbyContent(val nameInSentence: String, val searchLabel: String? = null) {
    AIRPORTS("airports", "Search airports"),
    WEATHER("weather stations", "Search stations"),
    OBSTACLES("obstacles"),
}

private data class LocationMessage(val title: String, val body: String? = null, val action: String? = null)

@Composable
internal fun LocationPermissionContent(
    state: LocationPermissionState,
    content: NearbyContent,
    onAction: () -> Unit,
    search: (() -> Unit)? = null,
) {
    val subject = content.nameInSentence
    val explanation = "Allow location access to find $subject near you and calculate distances and directions."
    val [title, body, action] = when (state) {
        LocationPermissionState.FIRST_USE -> LocationMessage("Find nearby $subject", explanation, "Use location")
        LocationPermissionState.DENIED -> LocationMessage("Location access needed", explanation, "Allow location")
        LocationPermissionState.BLOCKED -> LocationMessage(
            "Location permission disabled",
            "In Android settings, open Permissions and allow FlightIntel to use your location to find nearby $subject.",
            "Open settings",
        )
        LocationPermissionState.OFF -> LocationMessage(
            "Location is off", "Turn on location on this device to find nearby $subject.", "Turn on location",
        )
        LocationPermissionState.SETTINGS -> LocationMessage(
            "Check location settings", "Review the location settings needed to find nearby $subject.", "Review settings",
        )
        LocationPermissionState.FINDING -> LocationMessage("Finding your location…")
        LocationPermissionState.TIMED_OUT -> LocationMessage(
            "Location unavailable",
            "FlightIntel couldn’t get a recent position. You can retry or wait for a location update.",
            "Retry",
        )
        LocationPermissionState.UNAVAILABLE -> LocationMessage(
            "Location unavailable", "FlightIntel couldn’t start location updates. Please try again.", "Retry",
        )
        LocationPermissionState.READY -> return
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets),
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxHeight < 300.dp
        Column(
            Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = if (compact) 8.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp),
        ) {
            val icon = Modifier.size(if (compact) 32.dp else 48.dp)
            if (state == LocationPermissionState.FINDING) {
                CircularProgressIndicator(icon)
            } else {
                Icon(painterResource(R.drawable.ic_outline_my_location_24), null, icon,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                title, Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            )
            if (body != null) {
                Text(body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                maxItemsInEachRow = if (compact) 2 else 1,
            ) {
                if (action != null) Button(onClick = onAction) { Text(action, textAlign = TextAlign.Center) }
                if (content.searchLabel != null && search != null) {
                    TextButton(onClick = search) { Text(content.searchLabel) }
                }
            }
        }
    }
}
