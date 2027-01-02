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

package com.nadmm.airports.e6b

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.nadmm.airports.R
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.ScreenLayout
import com.nadmm.airports.ui.ToolbarNavigationIcon
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.navigation.LocalDrawerOpen
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.screenLayout
import com.nadmm.airports.ui.screenSideInsets

/** Leave room for all three wind readings even on a small portrait tablet. */
internal fun ScreenLayout.e6bCatalogWidth(width: Dp): Dp? {
    if (!isTablet || !fitsTwoColumns(width)) return null
    val scale = fontScale.coerceAtLeast(1f)
    return (width / 3).coerceIn(280.dp * scale, 360.dp * scale).coerceAtMost(width - 360.dp * scale)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun E6bScreen(model: E6bViewModel, openDrawer: () -> Unit) {
    val selected by model.selected.collectAsStateWithLifecycle()
    val query = model.search.query
    val recents by model.recents.collectAsStateWithLifecycle()
    val work by model.work.collectAsStateWithLifecycle()
    val undo by model.undo.collectAsStateWithLifecycle()
    val catalog = rememberLazyListState()
    val matches = key(query) { rememberLazyListState() }
    val feedback = rememberFeedback()
    val focus = LocalFocusManager.current
    val layout = screenLayout
    val titleStyle = MaterialTheme.typography.titleLarge
    val titleSize = remember(titleStyle) { TextAutoSize.StepBased(16.sp, titleStyle.fontSize, 1.sp) }

    LaunchedEffect(undo) {
        if (undo != null) {
            model.finishUndo(feedback.awaitUndo("Inputs reset"))
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(screenSideInsets)) {
        val catalogWidth = layout.e6bCatalogWidth(maxWidth)
        val split = catalogWidth != null
        val tool = E6bMenus.find(selected) ?: if (split) {
            model.defaultCalculator
        } else null
        val showCatalog = split || tool == null
        val menuModifier = if (catalogWidth != null) Modifier.width(catalogWidth) else Modifier
        val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val active = lifecycle == Lifecycle.State.RESUMED && !LocalDrawerOpen.current
        val action = e6bBackAction(split, tool, query)
        val back = {
            focus.clearFocus()
            when (action) {
                E6bBackAction.CLOSE_TOOL -> model.closeTool()
                E6bBackAction.CLOSE_SEARCH -> model.search.close()
                E6bBackAction.SYSTEM -> Unit
            }
        }
        BackHandler(enabled = active && !WindowInsets.isImeVisible && action != E6bBackAction.SYSTEM, onBack = back)

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Row {
                    if (showCatalog) {
                        TopAppBar(
                            modifier = menuModifier,
                            title = {
                                Text(
                                    stringResource(R.string.e6b), autoSize = titleSize, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            navigationIcon = {
                                ToolbarNavigationIcon(drawer = true) {
                                    focus.clearFocus()
                                    openDrawer()
                                }
                            },
                            actions = {
                                if (query == null) {
                                    TooltipIconButton(
                                        R.drawable.ic_outline_search_24, stringResource(R.string.search),
                                        onClick = model.search::open,
                                    )
                                }
                            },
                        )
                    }
                    if (tool != null) {
                        TopAppBar(
                            title = {
                                Text(
                                    tool.title, autoSize = titleSize, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    style = titleStyle,
                                )
                            },
                            navigationIcon = {
                                if (!split) ToolbarNavigationIcon(enabled = active, onClick = back)
                            },
                            actions = {
                                TextButton(
                                    onClick = {
                                        focus.clearFocus()
                                        model.reset(tool)
                                    },
                                    enabled = when (tool) {
                                        is E6bCalculator -> work.texts(tool) != tool.defaults ||
                                            (tool === E6bMenus.climbRate && work.percent)
                                        is E6bUnitConverter -> work.conversion.input.isNotEmpty() ||
                                            work.conversion.pair != UnitPair()
                                        is E6bMenu -> false
                                    },
                                ) { Text(stringResource(R.string.reset)) }
                            },
                        )
                    }
                }
            },
            snackbarHost = { FeedbackHost(feedback) },
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                if (showCatalog) {
                    E6bCatalog(
                        model.search, recents, tool, catalog, matches, menuModifier,
                    ) { entry ->
                        focus.clearFocus()
                        model.open(entry)
                    }
                }
                if (split) VerticalDivider()
                key(tool?.key) {
                    when (tool) {
                        is E6bCalculator -> {
                            val gradient = tool === E6bMenus.climbRate
                            val calculator = if (gradient && work.percent) E6bMenus.climbPercent else tool
                            CalculatorScreen(
                                calculator, work.texts(tool),
                                numberField = { index -> model.editor.field(tool, index, work) },
                                onChoice = { index, value -> model.enter(tool, index, value) },
                                onGradientUnit = if (gradient) model::usePercent else null,
                            )
                        }
                        is E6bUnitConverter -> UnitConverterScreen(work.conversion, model.editor.amount, model::convert)
                        else -> Unit
                    }
                }
            }
        }
    }
}
