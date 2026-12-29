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

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import com.nadmm.airports.ui.navigation.DrawerDestination
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecklistRouteTest {
    private val list = ChecklistRoute.List
    private val viewer = ChecklistRoute.Viewer(41)
    private val editor = ChecklistRoute.Editor(viewer.id)

    private fun restore(vararg pages: ChecklistRoute): NavBackStack<ChecklistRoute> {
        val stack = NavBackStack<ChecklistRoute>(list)
        for (page in pages) assertTrue(stack.openFrom(stack.last(), page))
        val serializer = NavBackStackSerializer<ChecklistRoute>()
        val encoded = Json.encodeToString(serializer, stack)
        return Json.decodeFromString(serializer, encoded).also { assertEquals(stack.toList(), it.toList()) }
    }

    @Test fun drawerVisitsReturnToTheListAndCannotCoverAViewerOrEditor() {
        val pages = DrawerDestination.entries.mapNotNull(checklistDrawer::route)
        assertEquals(listOf(ChecklistRoute.Settings, ChecklistRoute.Downloads, ChecklistRoute.About), pages)
        for (page in pages) {
            val stack = restore(page)
            assertFalse(stack.openFrom(list, page))
            assertFalse(stack.openFrom(page, page))
            assertFalse(stack.openFrom(page, viewer))
            assertFalse(stack.openFrom(page, editor))
            assertFalse(restore(viewer).openFrom(viewer, page))
            assertFalse(restore(editor).openFrom(editor, page))
            stack.popPage()
            assertEquals(list, stack.single())
        }
    }

    @Test fun anImportCanOpenOnceThePickerAndSettingsHaveBothReturned() {
        val settings = ChecklistRoute.Settings
        val picker = ChecklistRoute.ChooseHomeAirport
        val imported = ChecklistRoute.Editor(draft = "pending", imported = true)
        val stack = restore(settings, picker)
        assertFalse(stack.openFrom(settings, picker))
        assertFalse(stack.openFrom(list, imported))
        stack.popPage()
        assertEquals(settings, stack.last())
        assertFalse(stack.openFrom(settings, imported))
        stack.popPage()
        assertFalse(stack.openFrom(list, picker))
        assertTrue(stack.openFrom(list, imported))
        assertFalse(stack.openFrom(list, imported))
        stack.saved(imported, viewer.id)
        assertEquals(listOf(list, viewer), stack.toList())
    }

    @Test fun editingReturnsToTheActualCallerEvenAfterRestoration() {
        val direct = restore(editor)
        direct.saved(editor, viewer.id)
        assertEquals(list, direct.single())
        val fromViewer = restore(viewer, editor)
        fromViewer.saved(editor, viewer.id)
        assertEquals(viewer, fromViewer.last())
        fromViewer.saved(editor, viewer.id)
        fromViewer.popPage()
        fromViewer.popPage()
        assertEquals(list, fromViewer.single())
    }

    @Test fun newAndImportedChecklistsReplaceTheEditorOnSaveOnly() {
        for (page in listOf(ChecklistRoute.Editor(), ChecklistRoute.Editor(imported = true))) {
            val stack = restore(page)
            assertEquals(page.draft, (stack.last() as ChecklistRoute.Editor).draft)
            stack.saved(page, -1)
            assertEquals(page, stack.last())
            stack.saved(page, viewer.id)
            assertEquals(listOf(list, viewer), stack.toList())
            stack.popPage()
            assertEquals(list, stack.single())
            val cancelled = restore(page)
            cancelled.popPage()
            assertEquals(list, cancelled.single())
        }
    }

    @Test fun onlyTheCurrentPageCanOpenTheMatchingChecklist() {
        val stack = restore()
        assertFalse(stack.openFrom(list, list))
        assertFalse(stack.openFrom(list, ChecklistRoute.Viewer(0)))
        assertFalse(stack.openFrom(list, ChecklistRoute.Editor(-1)))
        assertFalse(stack.openFrom(list, editor.copy(imported = true)))
        assertTrue(stack.openFrom(list, viewer))
        assertFalse(stack.openFrom(list, viewer))
        assertFalse(stack.openFrom(viewer, ChecklistRoute.Editor()))
        assertFalse(stack.openFrom(viewer, editor.copy(id = 11)))
        assertTrue(stack.openFrom(viewer, editor))
        assertFalse(stack.openFrom(viewer, editor))
        stack.saved(editor, 11)
        assertEquals(editor, stack.last())
        stack.popPage()
        assertEquals(viewer, stack.last())
    }
}
