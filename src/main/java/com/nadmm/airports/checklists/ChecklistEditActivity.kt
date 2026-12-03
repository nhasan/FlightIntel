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

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.core.view.MenuProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import com.nadmm.airports.FragmentActivityBase
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.databinding.ChecklistEditViewBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Edits a checklist as text: a new one, an imported one, or one already saved. */
class ChecklistEditActivity : FragmentActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        addFragment(ChecklistEditFragment::class.java, intent.extras)
    }

    companion object {
        const val EXTRA_ID = "checklist_id"
        const val EXTRA_TEXT = "checklist_text"
        // Set when opened from the checklist, which the editor goes back to
        const val EXTRA_REOPEN = "checklist_reopen"

        fun newIntent(context: Context) = Intent(context, ChecklistEditActivity::class.java)

        fun editIntent(context: Context, id: Long, reopen: Boolean = false): Intent =
            newIntent(context).putExtra(EXTRA_ID, id).putExtra(EXTRA_REOPEN, reopen)

        fun importIntent(context: Context, text: String): Intent =
            newIntent(context).putExtra(EXTRA_TEXT, text)
    }
}

/**
 * The editor. It checks the text as the pilot types, listing what's wrong
 * by line or what the checklist will have, and saves it only when it reads
 * cleanly. Leaving with unsaved changes asks first.
 */
class ChecklistEditFragment : FragmentBase() {
    private var _binding: ChecklistEditViewBinding? = null
    private val binding get() = _binding!!
    private lateinit var store: ChecklistStore
    private var checklistId: Long? = null
    // The text as it was saved, to tell whether there are changes to lose
    private var savedText = ""
    private var checking: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ChecklistStore(DatabaseManager.instance(requireContext()).userDataDb)
        checklistId = arguments?.getLong(ChecklistEditActivity.EXTRA_ID, -1L)?.takeIf { it >= 0 }
        savedText = savedInstanceState?.getString(SAVED_TEXT) ?: ""
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SAVED_TEXT, savedText)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        _binding = ChecklistEditViewBinding.inflate(inflater, container, false)
        // The text field holds its text in a frame that only wraps it; let the
        // frame take the field's height, so the box fills the screen above
        // the status rather than growing with the text
        (binding.checklistEditText.parent as View).updateLayoutParams<LinearLayout.LayoutParams> {
            height = 0
            weight = 1f
        }
        return createContentView(binding.root)
    }

    @SuppressLint("SetTextI18n")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val importing = arguments?.getString(ChecklistEditActivity.EXTRA_TEXT)
        setActionBarTitle(when {
            checklistId != null -> "Edit checklist"
            importing != null -> "Import checklist"
            else -> "New checklist"
        }, "")
        binding.checklistEditHint.text = "# name   == Normal or Emergency   ## section   " +
            "item -- response   ! memory item   // comment"
        // Above the system bars, and above the keyboard while it shows, so the
        // status line under the text stays in view as the pilot types
        ViewCompat.setOnApplyWindowInsetsListener(binding.checklistEditRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, 0, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }

        if (savedInstanceState == null) {
            // The editor keeps its own text across a rotation; fill it the first time only
            when {
                checklistId != null -> viewLifecycleOwner.lifecycleScope.launch {
                    val text = withContext(Dispatchers.IO) { store.text(checklistId!!) } ?: ""
                    savedText = text
                    binding.checklistEditText.setText(text)
                    showContent()
                }
                importing != null -> {
                    binding.checklistEditText.setText(importing)
                    showContent()
                }
                else -> showContent()
            }
        } else {
            showContent()
        }
        binding.checklistEditText.doAfterTextChanged { scheduleCheck() }

        requireActivity().addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.checklist_edit_menu, menu)
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                if (menuItem.itemId != R.id.menu_checklist_save) return false
                save()
                return true
            }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)

        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (text() == savedText) {
                        leave()
                    } else {
                        confirmDiscard()
                    }
                }
            })
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun text() = _binding?.checklistEditText?.text?.toString() ?: ""

    private fun showContent() {
        check()
        setFragmentContentShown(true)
    }

    /** Checks the text once the pilot pauses typing. */
    private fun scheduleCheck() {
        checking?.cancel()
        checking = viewLifecycleOwner.lifecycleScope.launch {
            delay(CHECK_DELAY_MS)
            check()
        }
    }

    /** Says below the text what's wrong with it, or what it makes. */
    private fun check() {
        val field = _binding?.checklistEditField ?: return
        val text = text()
        if (text.isBlank()) {
            showStatus(field, "Start with the checklist's name, such as # N12345 Cessna 172S")
            return
        }
        val result = ChecklistFormat.parse(text)
        val checklist = result.checklist
        if (checklist != null) {
            val items = checklist.sections.sumOf { it.items.size }
            showStatus(field, "${plural(checklist.sections.size, "section")}, " +
                "${plural(items, "item")}. Ready to save.")
        } else {
            val shown = result.errors.take(MAX_ERRORS_SHOWN).joinToString("\n")
            val more = result.errors.size - MAX_ERRORS_SHOWN
            field.error = if (more > 0) "$shown\nand ${plural(more, "more problem")}" else shown
        }
    }

    private fun showStatus(field: TextInputLayout, status: String) {
        field.error = null
        field.helperText = status
    }

    private fun save() {
        checking?.cancel()
        check()
        val text = text()
        val checklist = ChecklistFormat.parse(text).checklist
        if (checklist == null) {
            Snackbar.make(binding.root, "Fix the lines listed below the text first", Snackbar.LENGTH_LONG).show()
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val wasNew = checklistId == null
            val id = withContext(Dispatchers.IO) { store.save(checklistId, checklist) }
            checklistId = id
            savedText = text
            if (wasNew) {
                // Show the new checklist, as the editor's Back would only lead to the list
                startActivity(ChecklistActivity.newIntent(requireContext(), id))
                requireActivity().finish()
            } else {
                leave()
            }
        }
    }

    /** Closes the editor, back to the checklist when it was opened from there. */
    private fun leave() {
        val id = checklistId
        if (id != null && arguments?.getBoolean(ChecklistEditActivity.EXTRA_REOPEN) == true) {
            startActivity(ChecklistActivity.newIntent(requireContext(), id))
        }
        requireActivity().finish()
    }

    private fun confirmDiscard() {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage("Discard your changes to this checklist?")
            .setPositiveButton("Discard") { _, _ -> leave() }
            .setNegativeButton("Keep editing", null)
            .show()
    }

    private fun plural(count: Int, noun: String) = if (count == 1) "1 $noun" else "$count ${noun}s"

    companion object {
        private const val SAVED_TEXT = "saved_text"
        private const val CHECK_DELAY_MS = 400L
        private const val MAX_ERRORS_SHOWN = 5
    }
}
