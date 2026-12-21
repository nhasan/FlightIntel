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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.utils.FormatUtils

@Composable
internal fun ObstacleCard(
    details: DofListDataModel, highlighted: Boolean, order: ObstacleOrder, onMap: () -> Unit,
) {
    Card(
        onClick = onMap,
        modifier = Modifier.fillMaxWidth().semantics { onClick(label = "Show on map", action = null) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        ObstacleDetails(details, highlighted, order)
    }
}

/** The map adds FAA accuracy and a close action to the same information as the list. */
@Composable
internal fun ObstacleDetails(
    details: DofListDataModel,
    highlighted: Boolean,
    order: ObstacleOrder = ObstacleOrder.TALLEST,
    compact: Boolean = false,
    dismiss: (() -> Unit)? = null,
) {
    val typography = MaterialTheme.typography
    if (compact && dismiss != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 6.dp, bottom = 6.dp)) {
                ObstacleSummary(details, highlighted, order)
                Text(details.accuracy, Modifier.padding(top = 4.dp), style = typography.bodySmall)
            }
            CloseDetails(dismiss)
        }
        return
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = if (dismiss == null) 12.dp else 8.dp)) {
        ObstacleSummary(details, highlighted, order)
        if (dismiss != null) {
            HorizontalDivider(Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(details.accuracy, Modifier.weight(1f), style = typography.bodySmall)
                CloseDetails(dismiss)
            }
        }
    }
}

@Composable
private fun CloseDetails(dismiss: () -> Unit) {
    IconButton(onClick = dismiss) {
        Icon(painterResource(R.drawable.ic_cancel_24), "Dismiss obstacle details")
    }
}

@Composable
private fun ObstacleSummary(details: DofListDataModel, highlighted: Boolean, order: ObstacleOrder) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(details.obstacleType, style = typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(details.location, style = typography.bodyMedium, color = colors.primary,
                    fontWeight = if (order == ObstacleOrder.NEAREST) FontWeight.Bold else null)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    FormatUtils.formatFeetAgl(details.aglHeight.toFloat()),
                    style = typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = if (highlighted) colors.error else colors.onSurface,
                )
                Text(FormatUtils.formatFeetMsl(details.mslHeight.toFloat()),
                    style = typography.bodyMedium, color = colors.onSurfaceVariant,
                    fontWeight = if (order == ObstacleOrder.HIGHEST) FontWeight.Bold else null)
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
