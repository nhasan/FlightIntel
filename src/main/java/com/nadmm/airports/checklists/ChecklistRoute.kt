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

import androidx.navigation3.runtime.NavKey
import java.util.UUID
import kotlinx.serialization.Serializable

/** Only small keys go into the saved navigation stack, even for large imports. */
@Serializable
internal sealed interface ChecklistRoute : NavKey {
    @Serializable data object List : ChecklistRoute
    @Serializable data class Viewer(val id: Long) : ChecklistRoute
    @Serializable data class Editor(
        val id: Long? = null,
        val draft: String = UUID.randomUUID().toString(),
        val imported: Boolean = false,
    ) : ChecklistRoute
}

internal fun MutableList<ChecklistRoute>.openFrom(from: ChecklistRoute, next: ChecklistRoute): Boolean {
    if (lastOrNull() != from) return false
    val valid = when (next) {
        ChecklistRoute.List -> false
        is ChecklistRoute.Viewer -> from == ChecklistRoute.List && next.id > 0
        is ChecklistRoute.Editor -> when (from) {
            ChecklistRoute.List -> next.id == null || (next.id > 0 && !next.imported)
            is ChecklistRoute.Viewer -> next.id == from.id && !next.imported
            is ChecklistRoute.Editor -> false
        }
    }
    return valid && add(next)
}

/** Existing edits return to their caller. New and imported checklists replace the editor. */
internal fun MutableList<ChecklistRoute>.saved(editor: ChecklistRoute.Editor, id: Long) {
    if (lastOrNull() != editor || size < 2 || id <= 0) return
    if (editor.id == null) this[lastIndex] = ChecklistRoute.Viewer(id)
    else if (editor.id == id) popPage()
}

internal fun MutableList<ChecklistRoute>.popPage() {
    if (size > 1) removeAt(lastIndex)
}
