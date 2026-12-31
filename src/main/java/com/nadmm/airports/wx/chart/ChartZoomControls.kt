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

package com.nadmm.airports.wx.chart

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.TooltipIconButton

@Composable
internal fun ChartZoomControls(zoom: ChartZoom, enabled: Boolean, modifier: Modifier = Modifier) {
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row {
            ZoomButton(R.drawable.ic_outline_remove_24, "Zoom out", enabled && zoom.canZoomOut, zoom::zoomOut)
            ZoomButton(R.drawable.ic_outline_fit_screen_24, "Fit chart", enabled && zoom.canZoomOut, zoom::fit)
            ZoomButton(R.drawable.ic_outline_add_24, "Zoom in", enabled && zoom.canZoomIn, zoom::zoomIn)
        }
    }
}

@Composable
private fun ZoomButton(@DrawableRes icon: Int, label: String, enabled: Boolean, action: () -> Unit) {
    TooltipIconButton(icon, label, Modifier.size(48.dp), enabled = enabled, above = true, onClick = action)
}
