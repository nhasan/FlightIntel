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

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.checklists.list.ChecklistListViewModel
import com.nadmm.airports.ui.FlightIntelTheme

/** The list is always the root. Keep its document launchers registered even during restoration. */
class ChecklistsActivity : ActivityBase() {
    private val model: ChecklistListViewModel by viewModels()

    private val importFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(model::import)
    }
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        model.saveTo(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FlightIntelTheme {
                ChecklistHost(
                    model,
                    onImport = { importFile.launch(arrayOf("text/*", "application/octet-stream")) },
                    onSaveToFile = { (val id, val name) ->
                        model.savingId = id
                        saveFile.launch(ChecklistFiles.fileName(name))
                    },
                )
            }
        }
    }
}
