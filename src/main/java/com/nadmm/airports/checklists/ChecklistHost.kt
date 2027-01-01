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

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.checklists.editor.ChecklistEditorScreen
import com.nadmm.airports.checklists.editor.ChecklistEditorViewModel
import com.nadmm.airports.checklists.list.ChecklistListScreen
import com.nadmm.airports.checklists.list.ChecklistListViewModel
import com.nadmm.airports.checklists.viewer.ChecklistScreen
import com.nadmm.airports.checklists.viewer.ChecklistViewModel
import com.nadmm.airports.ui.keepScreenOnIf
import com.nadmm.airports.ui.navigation.AppDestination
import com.nadmm.airports.ui.navigation.AppDestinationContent
import com.nadmm.airports.ui.navigation.AppDrawerContent
import com.nadmm.airports.ui.navigation.AppNavDisplay
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.appEntry
import com.nadmm.airports.ui.navigation.rememberSettingsModel

@Composable
internal fun ActivityBase.ChecklistHost() {
    // Keep both launchers registered across child entries and task restoration.
    val list = viewModel<ChecklistListViewModel>()
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(list::import)
    }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain"), list::saveTo)
    val stack = rememberSerializable(serializer = NavBackStackSerializer<ChecklistRoute>()) {
        NavBackStack<ChecklistRoute>(ChecklistRoute.List)
    }
    val stores = rememberViewModelStoreProvider()
    val settings = rememberSettingsModel(stores, stack)
    AppNavDisplay(stack, stores, stack::popPage) { page ->
        appEntry(page) {
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            fun active() = stack.last() == page && lifecycle.currentState == Lifecycle.State.RESUMED
            fun open(next: ChecklistRoute) {
                if (active()) stack.openFrom(page, next)
            }
            fun back() {
                if (active()) stack.popPage()
            }
            when (page) {
                ChecklistRoute.List -> AppDrawerContent(
                    DrawerDestination.CHECKLISTS, checklistDrawer, ::active, ::open,
                ) { drawer ->
                    ChecklistListScreen(
                        model = list,
                        onOpenDrawer = drawer,
                        onOpen = { open(ChecklistRoute.Viewer(it)) },
                        onNew = { open(ChecklistRoute.Editor()) },
                        onEdit = { open(ChecklistRoute.Editor(id = it)) },
                        onEditImported = { draft ->
                            active() && stack.openFrom(page, ChecklistRoute.Editor(draft = draft, imported = true))
                        },
                        onImport = {
                            if (active()) importFile.launch(arrayOf("text/*", "application/octet-stream"))
                        },
                        onSaveToFile = { (val id, val name) ->
                            if (active()) {
                                list.savingId = id
                                saveFile.launch(ChecklistFiles.fileName(name))
                            }
                        },
                        onShare = { if (active()) startActivity(it) },
                    )
                }
                is ChecklistRoute.Viewer -> ChecklistScreen(
                    model = viewModel { ChecklistViewModel(page.id, list.repository) },
                    onBack = ::back,
                    onEdit = { open(ChecklistRoute.Editor(id = page.id)) },
                    modifier = Modifier.keepScreenOnIf(stack.last() == page),
                )
                is ChecklistRoute.Editor -> ChecklistEditorScreen(
                    model = viewModel { ChecklistEditorViewModel(page, list.repository, createSavedStateHandle()) },
                    onSaved = { id -> if (active()) stack.saved(page, id) },
                    onLeave = ::back,
                )
                is AppDestination -> AppDestinationContent(page, settings, ::active, stack::popPage) {
                    open(ChecklistRoute.ChooseHomeAirport)
                }
            }
        }
    }
}
