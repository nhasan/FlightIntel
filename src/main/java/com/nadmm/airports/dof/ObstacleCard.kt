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

package com.nadmm.airports.dof

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.map.MapBottomSheet
import com.nadmm.airports.utils.FormatUtils

@Composable
internal fun ObstacleCard(
    details: DofListDataModel, highlighted: Boolean, order: ObstacleOrder, onMap: () -> Unit,
) {
    Card(
        onClick = onMap,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).semantics { onClick(label = "Show on map", action = null) },
        colors = facilityCardColors(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            ObstacleSummary(details, highlighted, order)
        }
    }
}

@Composable
internal fun ObstacleSheet(details: DofListDataModel, highlighted: Boolean, modifier: Modifier, onDismiss: () -> Unit) {
    MapBottomSheet(onDismiss, modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
            ObstacleSummary(details, highlighted, ObstacleOrder.TALLEST)
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("FAA accuracy", style = MaterialTheme.typography.labelLarge)
            Text(details.accuracy, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ObstacleSummary(details: DofListDataModel, highlighted: Boolean, order: ObstacleOrder) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Column {
        val heading = @Composable {
            Text(details.obstacleType, style = typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(details.location, style = typography.bodyMedium, color = colors.onSurfaceVariant,
                fontWeight = if (order == ObstacleOrder.NEAREST) FontWeight.Bold else null)
        }
        val heights = @Composable {
            Text(
                FormatUtils.formatFeetAgl(details.aglHeight.toFloat()),
                style = typography.titleMedium, fontWeight = FontWeight.Bold,
                color = if (highlighted) colors.error else colors.onSurface,
            )
            Text(FormatUtils.formatFeetMsl(details.mslHeight.toFloat()),
                style = typography.bodyMedium, color = colors.onSurfaceVariant,
                fontWeight = if (order == ObstacleOrder.HIGHEST) FontWeight.Bold else null)
        }
        // At large text sizes give the bearing its own line and wrap between complete heights.
        if (LocalWindowInfo.current.containerDpSize.width < 56.dp + 250.dp * LocalDensity.current.fontScale) {
            heading()
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) { heights() }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { heading() }
                Column(horizontalAlignment = Alignment.End) { heights() }
            }
        }
        Row(
            Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val bulb = when (details.lighting) {
                ObstacleLighting.LIGHTED -> R.drawable.ic_obstacle_lighted
                ObstacleLighting.UNLIT -> R.drawable.ic_obstacle_unlit
                ObstacleLighting.UNKNOWN -> R.drawable.ic_outline_info_24
            }
            Icon(
                painterResource(bulb), contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (details.lighting == ObstacleLighting.LIGHTED) colors.primary else colors.onSurfaceVariant,
            )
            Text(
                "${details.lightingType}\u00a0· ${details.markingType}",
                style = typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
                color = colors.onSurfaceVariant,
            )
        }
    }
}
