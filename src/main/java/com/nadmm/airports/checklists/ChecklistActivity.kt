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

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.WindowManager
import androidx.core.view.MenuProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.nadmm.airports.R
import com.nadmm.airports.TabPagerActivityBase
import com.nadmm.airports.data.DatabaseManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A checklist in use, with a tab for its Normal sections and one for its
 * Emergency sections, when it has them. The screen stays on while it shows,
 * so it doesn't lock mid-checklist.
 */
class ChecklistActivity : TabPagerActivityBase() {
    private lateinit var store: ChecklistStore
    private var checklistId = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        store = ChecklistStore(DatabaseManager.instance(this).userDataDb)
        checklistId = intent.getLongExtra(EXTRA_ID, -1L)

        lifecycleScope.launch {
            val checklist = withContext(Dispatchers.IO) { store.load(checklistId) }
            if (checklist == null) {
                finish()
                return@launch
            }
            setActionBarTitle(checklist.name, "Checklist")
            for (kind in SectionKind.entries) {
                if (checklist.sections.any { it.kind == kind }) {
                    addTab(kind.title, ChecklistTabFragment::class.java,
                        ChecklistTabFragment.args(checklistId, kind))
                }
            }
        }

        addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.checklist_menu, menu)
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
                R.id.menu_checklist_edit -> {
                    // Editing can add or drop a tab, so this screen starts again after
                    startActivity(ChecklistEditActivity.editIntent(this@ChecklistActivity, checklistId, reopen = true))
                    finish()
                    true
                }
                R.id.menu_checklist_reset_all -> {
                    confirmResetAll()
                    true
                }
                else -> false
            }
        })
    }

    private fun confirmResetAll() {
        MaterialAlertDialogBuilder(this)
            .setMessage("Uncheck every item in this checklist?")
            .setPositiveButton("Reset all") { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) { store.resetAll(checklistId) }
                    supportFragmentManager.fragments.filterIsInstance<ChecklistTabFragment>()
                        .forEach { it.reload() }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    companion object {
        private const val EXTRA_ID = "checklist_id"

        fun newIntent(context: Context, id: Long): Intent =
            Intent(context, ChecklistActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
