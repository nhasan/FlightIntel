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

package com.nadmm.airports.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nadmm.airports.R
import com.nadmm.airports.ui.ActionTooltip
import com.nadmm.airports.ui.screenLayout
import kotlinx.coroutines.launch

/** Pager pages can register a Back handler after the drawer, even when composed underneath it. */
internal val LocalDrawerOpen = compositionLocalOf { false }

@Composable
internal fun FlightIntelDrawer(
    current: DrawerDestination,
    onSelect: (DrawerDestination) -> Unit,
    content: @Composable (openDrawer: () -> Unit) -> Unit,
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    // Reserve the sheet width for Material's anchors. Load icons and rows only on the first open.
    var menuReady by remember { mutableStateOf(drawer.isOpen) }
    var closing by remember { mutableStateOf(false) }

    fun open() {
        if (closing || drawer.targetValue == DrawerValue.Open) return
        menuReady = true
        focus.clearFocus()
        scope.launch { drawer.open() }
    }

    fun close(destination: DrawerDestination? = null) {
        if (closing || drawer.targetValue == DrawerValue.Closed) return
        closing = true
        scope.launch {
            try {
                drawer.close()
                // A cancelled close (for example on rotation) must never navigate twice.
                if (destination != null) onSelect(destination)
            } finally {
                closing = false
            }
        }
    }

    // The built-in drag handler spans the entire window. Only use it to close the sheet.
    val edge = if (current == DrawerDestination.SCRATCH_PAD) Modifier else Modifier.drawerEdge(drawer, ::open)
    ModalNavigationDrawer(
        modifier = edge,
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen && !closing,
        drawerContent = {
            DrawerSheet(current, drawer, menuReady, onClose = { close() }, onSelect = ::close)
        },
    ) {
        CompositionLocalProvider(LocalDrawerOpen provides (drawer.isOpen || drawer.isAnimationRunning)) {
            Box(if (drawer.isOpen) Modifier.clearAndSetSemantics {} else Modifier) { content(::open) }
        }
    }
}

@Composable
private fun DrawerSheet(
    current: DrawerDestination,
    drawer: DrawerState,
    menuReady: Boolean,
    onClose: () -> Unit,
    onSelect: (DrawerDestination) -> Unit,
) {
    val width = if (screenLayout.isTablet) 360.dp else 320.dp
    val selected = remember { BringIntoViewRequester() }
    BoxWithConstraints {
        ModalDrawerSheet(
            drawerState = drawer,
            modifier = Modifier.width(minOf(width, (maxWidth - 56.dp).coerceAtLeast(0.dp))),
            windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
        ) {
            if (menuReady) {
                DrawerHeader(onClose)
                DrawerItems(current, selected, onSelect)
                LaunchedEffect(drawer.isOpen) {
                    if (drawer.isOpen) selected.bringIntoView()
                }
            }
        }
    }
}

@Composable
private fun DrawerItems(
    current: DrawerDestination,
    selected: BringIntoViewRequester,
    onSelect: (DrawerDestination) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val itemColors = NavigationDrawerItemDefaults.colors(
        selectedContainerColor = colors.secondaryContainer,
        selectedIconColor = colors.onSecondaryContainer,
        selectedTextColor = colors.onSecondaryContainer,
        unselectedIconColor = colors.onSurfaceVariant,
        unselectedTextColor = colors.onSurface,
    )
    val heading = MaterialTheme.typography.labelLarge
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Allow all destinations to fit between the fixed header and system bars. Leave the
        // default Material height unconstrained when labels need room to wrap.
        val density = LocalDensity.current
        val headingHeight = with(density) { heading.lineHeight.toDp() } + 8.dp
        val reserved = headingHeight * 2 + 17.dp * 2 + 8.dp // Section headings, dividers and bottom gap.
        val available = (maxHeight - reserved) / DrawerDestination.entries.size
        val row = if (maxWidth >= 264.dp && density.fontScale <= 1.3f && available >= 48.dp) {
            Modifier.heightIn(max = available.value.toInt().dp)
        } else Modifier
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp).padding(bottom = 8.dp),
        ) {
            for ([section, destinations] in DrawerDestination.sections) {
                if (section != DrawerSection.FLIGHT) {
                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = colors.outlineVariant,
                    )
                }
                section.title?.let {
                    Text(
                        stringResource(it),
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics { heading() },
                        style = heading,
                        color = colors.onSurfaceVariant,
                    )
                }
                for (destination in destinations) {
                    val active = current == destination
                    NavigationDrawerItem(
                        modifier = if (active) row.bringIntoViewRequester(selected) else row,
                        selected = active,
                        onClick = { onSelect(destination) },
                        colors = itemColors,
                        icon = { Icon(painterResource(destination.icon), null, Modifier.size(24.dp)) },
                        label = {
                            Text(
                                stringResource(destination.label),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerHeader(onClose: () -> Unit) {
    val style = MaterialTheme.typography.titleLarge
    val size = remember(style) { TextAutoSize.StepBased(16.sp, style.fontSize, 1.sp) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.product_logo_144dp), null, Modifier.size(40.dp))
        Text(
            stringResource(R.string.app_name), Modifier.weight(1f),
            style = style, fontWeight = FontWeight.Medium, autoSize = size,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        val close = stringResource(R.string.drawer_close)
        ActionTooltip(close) {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_outline_close_24), close, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
