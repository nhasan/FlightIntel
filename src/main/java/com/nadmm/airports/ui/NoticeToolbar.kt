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

package com.nadmm.airports.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoticeToolbar(
    title: String, subtitle: String?, navigate: () -> Unit, drawer: Boolean = false,
    detail: String? = null, age: String? = null, lifted: Boolean = false,
    switchAirport: (() -> Unit)? = null, searchField: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val background = if (lifted) colors.surfaceContainer else colors.surface
    Surface(color = background) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            // A separate search row on a landscape phone would leave little room for the map.
            val inline = searchField != null && maxWidth >= 600.dp && maxHeight < 540.dp
            val inlineSearchWidth = if (inline) minOf(maxWidth * 0.4f, 400.dp) else 0.dp
            val searchMargin = 8.dp
            // Leave space for navigation, the toolbar actions and their margins. Use the full width
            // for the subtitle on narrow screens or with enlarged text.
            val available = maxWidth - inlineSearchWidth - if (switchAirport != null) 184.dp else 160.dp
            val narrow = available < 166.dp * LocalDensity.current.fontScale
            // A single-line outlined field needs its text, vertical padding and half a floating
            // label. At large font scales it can exceed the standard app bar height.
            val defaultHeight = TopAppBarDefaults.TopAppBarExpandedHeight
            val type = MaterialTheme.typography
            val height = if (!inline) defaultHeight else with(LocalDensity.current) {
                val fieldHeight = type.bodyLarge.lineHeight.toDp() + 32.dp + type.bodySmall.lineHeight.toDp() / 2
                maxOf(defaultHeight, fieldHeight) + searchMargin * 2
            }
            Column {
                TopAppBar(
                    expandedHeight = height,
                    title = {
                        val style = if (narrow) MaterialTheme.typography.titleMedium else LocalTextStyle.current
                        if (switchAirport == null) {
                            Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = style)
                        } else {
                            val label = "Switch airport"
                            TooltipBox(
                                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
                                tooltip = { PlainTooltip { Text(label) } },
                                state = rememberTooltipState(),
                            ) {
                                Row(
                                    Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = switchAirport),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        title, Modifier.weight(1f, fill = false), maxLines = 2,
                                        overflow = TextOverflow.Ellipsis, style = style,
                                    )
                                    Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), null)
                                }
                            }
                        }
                    },
                    subtitle = { if (!narrow) NoticeSubtitle(subtitle, detail, age) },
                    navigationIcon = {
                        IconButton(onClick = navigate) {
                            if (drawer) {
                                Icon(painterResource(R.drawable.ic_outline_menu_24), stringResource(R.string.drawer_open))
                            } else {
                                Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Back")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = background),
                    actions = {
                        if (inline) {
                            Box(Modifier.width(inlineSearchWidth).padding(vertical = searchMargin)) { searchField() }
                        }
                        actions()
                    },
                )
                if (narrow && (!subtitle.isNullOrBlank() || !detail.isNullOrBlank() || age != null)) {
                    ProvideTextStyle(MaterialTheme.typography.labelMedium.copy(color = colors.onSurfaceVariant)) {
                        NoticeSubtitle(subtitle, detail, age, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
                    }
                }
                if (!inline && searchField != null) {
                    Box(Modifier.padding(vertical = searchMargin)) { searchField() }
                }
            }
        }
    }
}

@Composable
private fun NoticeSubtitle(name: String?, detail: String?, age: String?, modifier: Modifier = Modifier) {
    // Keep the type and data age visible when a long facility name needs shortening.
    Row(modifier.semantics(mergeDescendants = true) {}) {
        if (!name.isNullOrBlank()) {
            Text(name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!detail.isNullOrBlank()) Text(detail, Modifier.padding(start = 4.dp))
        if (age != null) {
            val separator = if (name.isNullOrBlank() && detail.isNullOrBlank()) "" else " · "
            Text(separator + age)
        }
    }
}

/** A preview is a fixed instant. Keep its date and time visible even when the filters have scrolled away. */
@Composable
internal fun NoticePreviewIndicator(label: String, onNow: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainerHigh) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(start = 16.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_outline_access_time_24), null, Modifier.size(18.dp))
            Text(
                label,
                Modifier.weight(1f).padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.labelLarge,
            )
            if (onNow != null) TextButton(onClick = onNow) { Text("Now") }
        }
    }
}
