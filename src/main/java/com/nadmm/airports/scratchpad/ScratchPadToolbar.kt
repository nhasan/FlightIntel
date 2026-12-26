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

package com.nadmm.airports.scratchpad

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

internal enum class PadMenu { TEMPLATES, ACTIONS, ACTIONS_WITH_SHARE }

@Composable
internal fun ScratchPadToolbar(
    state: ScratchPadState, sharing: Boolean,
    openDrawer: () -> Unit, select: (ScratchPadTemplate) -> Unit, choose: (PadTool) -> Unit,
    undo: () -> Unit, redo: () -> Unit, share: () -> Unit, menu: (PadMenu) -> Unit,
) {
    val title = stringResource(R.string.scratch_pad)
    val typography = MaterialTheme.typography
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val templates = ScratchPadTemplate.entries
    val shareEnabled = state.pad != null && !sharing
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(
                WindowInsetsSides.Horizontal + WindowInsetsSides.Top,
            )).padding(horizontal = 4.dp),
        ) {
            // Measure the longest option so switching templates never moves the drawing controls.
            val compactTitle = with(density) {
                maxOf(
                    measure.measure(title, typography.labelMedium).size.width,
                    templates.maxOf { measure.measure(it.title, typography.titleMedium).size.width },
                ).toDp() + 32.dp
            }
            val fullTitle = with(density) { measure.measure(title, typography.titleLarge).size.width.toDp() } + 16.dp
            val slot = 48.dp
            val tools = slot * 4
            val available = maxWidth - tools - slot * 3 - 4.dp
            val segmentStyle = listOf(typography.labelLarge, typography.labelMedium, typography.labelSmall).firstOrNull { style ->
                val longest = templates.maxOf { measure.measure(it.title, style).size.width }
                with(density) { longest.toDp() } + 10.dp <= available / templates.size
            }
            val segmentWidth = minOf(available, 312.dp * density.fontScale.coerceAtLeast(1f))
            val showTitle = available >= segmentWidth + fullTitle
            val stacked = maxWidth < compactTitle + tools + slot * 2
            val directShare = segmentStyle != null ||
                maxWidth >= compactTitle + slot * 3 + (if (stacked) 0.dp else tools)
            Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = openDrawer) {
                        Icon(painterResource(R.drawable.ic_outline_menu_24), stringResource(R.string.drawer_open))
                    }
                    if (segmentStyle != null) {
                        if (showTitle) {
                            Text(title, Modifier.padding(start = 8.dp), style = typography.titleLarge)
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            PadSegments(state.template, select, segmentStyle, Modifier.width(segmentWidth))
                        }
                    } else {
                        TemplateButton(state.template, Modifier.weight(1f)) { menu(PadMenu.TEMPLATES) }
                    }
                    if (!stacked) Tools(state, choose, undo, redo)
                    if (directShare) {
                        IconButton(onClick = share, enabled = shareEnabled) {
                            Icon(painterResource(R.drawable.ic_outline_share_24), stringResource(R.string.scratchpad_share))
                        }
                    }
                    IconButton(onClick = { menu(if (directShare) PadMenu.ACTIONS else PadMenu.ACTIONS_WITH_SHARE) }) {
                        Icon(painterResource(R.drawable.ic_outline_more_vert_24), "More options")
                    }
                }
                if (stacked) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)) {
                        Tools(state, choose, undo, redo, spread = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateButton(current: ScratchPadTemplate, modifier: Modifier, open: () -> Unit) {
    val choose = stringResource(R.string.scratchpad_template)
    Row(
        modifier.clickable(role = Role.Button, onClickLabel = choose, onClick = open)
            .heightIn(min = 48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                stringResource(R.string.scratch_pad), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(current.title, style = MaterialTheme.typography.titleMedium)
        }
        Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), null)
    }
}

@Composable
private fun PadSegments(
    current: ScratchPadTemplate, select: (ScratchPadTemplate) -> Unit, style: TextStyle, modifier: Modifier,
) {
    val templates = ScratchPadTemplate.entries
    SingleChoiceSegmentedButtonRow(modifier) {
        for ([index, template] in templates.withIndex()) {
            SegmentedButton(
                selected = template == current, onClick = { select(template) },
                shape = SegmentedButtonDefaults.itemShape(index, templates.size),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                icon = {},
            ) { Text(template.title, style = style) }
        }
    }
}

@Composable
private fun RowScope.Tools(
    state: ScratchPadState, choose: (PadTool) -> Unit, undo: () -> Unit, redo: () -> Unit, spread: Boolean = false,
) {
    val strokes = state.pad?.strokes
    val scheme = MaterialTheme.colorScheme
    val colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
        containerColor = Color.Transparent,
        contentColor = scheme.onSurfaceVariant,
        checkedContainerColor = scheme.secondaryContainer,
        checkedContentColor = scheme.onSecondaryContainer,
    )
    Row(Modifier.selectableGroup()) {
        FilledTonalIconToggleButton(
            checked = state.tool == PadTool.DRAW, onCheckedChange = { choose(PadTool.DRAW) },
            enabled = strokes != null, colors = colors,
        ) { Icon(painterResource(R.drawable.ic_outline_draw_24), stringResource(R.string.scratchpad_draw)) }
        FilledTonalIconToggleButton(
            checked = state.tool == PadTool.ERASE, onCheckedChange = { choose(PadTool.ERASE) },
            enabled = strokes != null, colors = colors,
        ) { Icon(painterResource(R.drawable.ic_outline_erase_24), stringResource(R.string.scratchpad_erase)) }
    }
    if (spread) Spacer(Modifier.weight(1f))
    IconButton(onClick = undo, enabled = strokes?.canUndo == true) {
        Icon(painterResource(R.drawable.ic_outline_undo_24), stringResource(R.string.scratchpad_undo))
    }
    IconButton(onClick = redo, enabled = strokes?.canRedo == true) {
        Icon(painterResource(R.drawable.ic_outline_redo_24), stringResource(R.string.scratchpad_redo))
    }
}

/** Keep Back and outside touches in the same window. An edge swipe can dismiss a separate
 * popup while Android is still dispatching predictive Back events to it. */
@Composable
internal fun ScratchPadMenu(
    menu: PadMenu, state: ScratchPadState, sharing: Boolean,
    select: (ScratchPadTemplate) -> Unit, share: () -> Unit, clear: () -> Unit, dismiss: () -> Unit,
) {
    val templates = menu == PadMenu.TEMPLATES
    val title = if (templates) stringResource(R.string.scratchpad_template) else "More options"
    Box(
        Modifier.fillMaxSize().clickable(
            interactionSource = null, indication = null, onClickLabel = "Close menu", onClick = dismiss,
        ).padding(start = if (templates) 52.dp else 4.dp, end = 4.dp),
        contentAlignment = if (templates) Alignment.TopStart else Alignment.TopEnd,
    ) {
        Surface(
            shape = MenuDefaults.shape, color = MenuDefaults.containerColor, shadowElevation = MenuDefaults.ShadowElevation,
            modifier = Modifier.semantics { paneTitle = title },
        ) {
            Column(Modifier.width(IntrinsicSize.Max).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                if (templates) {
                    for (template in ScratchPadTemplate.entries) {
                        DropdownMenuItem(
                            modifier = Modifier.semantics { selected = state.template == template },
                            text = { Text(template.title) },
                            trailingIcon = {
                                if (state.template == template) Icon(painterResource(R.drawable.ic_outline_check_24), null)
                            },
                            onClick = { select(template) },
                        )
                    }
                } else {
                    if (menu == PadMenu.ACTIONS_WITH_SHARE) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.scratchpad_share)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_outline_share_24), null) },
                            enabled = state.pad != null && !sharing, onClick = share,
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.scratchpad_clear)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_outline_delete_24), null) },
                        enabled = state.pad?.strokes?.isEmpty == false, onClick = clear,
                    )
                }
            }
        }
    }
}
