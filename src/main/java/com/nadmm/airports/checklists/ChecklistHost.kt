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

package com.nadmm.airports.checklists

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.checklists.editor.ChecklistEditorScreen
import com.nadmm.airports.checklists.editor.ChecklistEditorViewModel
import com.nadmm.airports.checklists.list.ChecklistListScreen
import com.nadmm.airports.checklists.list.ChecklistListViewModel
import com.nadmm.airports.checklists.viewer.ChecklistScreen
import com.nadmm.airports.checklists.viewer.ChecklistViewModel
import com.nadmm.airports.ui.KeepScreenOn
import com.nadmm.airports.ui.navigation.DrawerContent
import com.nadmm.airports.ui.navigation.DrawerDestination

@Composable
internal fun ActivityBase.ChecklistHost(
    list: ChecklistListViewModel,
    onImport: () -> Unit,
    onSaveToFile: (ChecklistSummary) -> Unit,
) {
    val stack = rememberSerializable(serializer = NavBackStackSerializer<ChecklistRoute>()) {
        NavBackStack<ChecklistRoute>(ChecklistRoute.List)
    }
    KeepScreenOn(stack.last() is ChecklistRoute.Viewer)
    NavDisplay(
        backStack = stack,
        modifier = Modifier.fillMaxSize(),
        onBack = stack::popPage,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = { fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60)) },
        popTransitionSpec = { fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60)) },
        entryProvider = { route ->
            NavEntry(route) { page ->
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                fun active() = stack.last() == page && lifecycle.currentState == Lifecycle.State.RESUMED
                fun open(next: ChecklistRoute) {
                    if (active()) stack.openFrom(page, next)
                }
                fun back() {
                    if (active()) stack.popPage()
                }
                Surface(Modifier.fillMaxSize()) {
                    when (page) {
                        ChecklistRoute.List -> DrawerContent(DrawerDestination.CHECKLISTS) { drawer ->
                            ChecklistListScreen(
                                model = list,
                                onOpenDrawer = drawer,
                                onOpen = { open(ChecklistRoute.Viewer(it)) },
                                onNew = { open(ChecklistRoute.Editor()) },
                                onEdit = { open(ChecklistRoute.Editor(id = it)) },
                                onEditImported = { open(ChecklistRoute.Editor(draft = it, imported = true)) },
                                onImport = onImport,
                                onSaveToFile = onSaveToFile,
                                onShare = { startActivity(it) },
                            )
                        }
                        is ChecklistRoute.Viewer -> ChecklistScreen(
                            model = viewModel { ChecklistViewModel(page.id, list.repository) },
                            onBack = ::back,
                            onEdit = { open(ChecklistRoute.Editor(id = page.id)) },
                        )
                        is ChecklistRoute.Editor -> ChecklistEditorScreen(
                            model = viewModel { ChecklistEditorViewModel(page, list.repository, createSavedStateHandle()) },
                            onSaved = { id -> if (active()) stack.saved(page, id) },
                            onLeave = ::back,
                        )
                    }
                }
            }
        },
    )
}
