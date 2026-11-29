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
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.MenuProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.databinding.ChecklistListItemBinding
import com.nadmm.airports.databinding.RecyclerViewLayoutBinding
import com.nadmm.airports.utils.UiUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The pilot's checklists, by name. Tapping one opens it; a long press offers
 * editing, duplicating, sharing, saving to a file and deleting it. The add
 * button types a new one or imports one from a file.
 */
class ChecklistListFragment : FragmentBase() {
    private var _binding: RecyclerViewLayoutBinding? = null
    private val binding get() = _binding!!
    private lateinit var store: ChecklistStore

    // The checklist whose text is being saved to a file the pilot picks
    private var savingId: Long? = null

    private val importFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { import(it) }
    }

    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val id = savingId ?: return@registerForActivityResult
        savingId = null
        uri?.let { saveTo(id, it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ChecklistStore(DatabaseManager.instance(requireContext()).userDataDb)
        savingId = savedInstanceState?.getLong(SAVING_ID, -1L)?.takeIf { it >= 0 }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        savingId?.let { outState.putLong(SAVING_ID, it) }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        _binding = RecyclerViewLayoutBinding.inflate(inflater, container, false)
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        UiUtils.setupWindowInsetsListener(binding.recyclerView)
        return createContentView(binding.root)
    }

    @SuppressLint("SetTextI18n")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setActionBarTitle("Checklists", "")
        binding.empty.text = "Add a checklist for your aircraft with the + button: type it in from " +
            "its POH, import one from a file, or start from the example."
        requireActivity().addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.checklists_menu, menu)
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
                R.id.menu_checklist_new -> {
                    startActivity(ChecklistEditActivity.newIntent(requireContext()))
                    true
                }
                R.id.menu_checklist_import -> {
                    importFile.launch(arrayOf("text/*", "application/octet-stream"))
                    true
                }
                R.id.menu_checklist_example -> {
                    addExample()
                    true
                }
                else -> false
            }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun refresh() {
        viewLifecycleOwner.lifecycleScope.launch {
            val checklists = withContext(Dispatchers.IO) { store.list() }
            val b = _binding ?: return@launch
            b.recyclerView.adapter = Adapter(checklists)
            b.recyclerView.visibility = if (checklists.isEmpty()) View.GONE else View.VISIBLE
            b.empty.visibility = if (checklists.isEmpty()) View.VISIBLE else View.GONE
            setFragmentContentShown(true)
        }
    }

    /** Opens the editor with the file's text, to check and save it. */
    private fun import(uri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) { ChecklistFiles.read(requireContext(), uri) }
            text.onSuccess { startActivity(ChecklistEditActivity.importIntent(requireContext(), it)) }
                .onFailure { UiUtils.showToast(requireContext(), "Can't import: ${it.message}") }
        }
    }

    /**
     * Adds the example checklist and opens it, or opens it if it's already
     * there, rather than adding another.
     */
    private fun addExample() {
        viewLifecycleOwner.lifecycleScope.launch {
            val id = withContext(Dispatchers.IO) {
                val text = requireContext().assets.open(EXAMPLE_ASSET).bufferedReader().use { it.readText() }
                val example = ChecklistFormat.parse(text).checklist ?: return@withContext null
                store.list().firstOrNull { it.name == example.name }?.id ?: store.save(null, example)
            }
            id?.let { startActivity(ChecklistActivity.newIntent(requireContext(), it)) }
        }
    }

    private fun saveTo(id: Long, uri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val text = store.text(id) ?: return@withContext Result.failure(Exception("It was deleted"))
                ChecklistFiles.write(requireContext(), uri, text)
            }
            UiUtils.showToast(requireContext(),
                result.fold({ "Checklist saved" }, { "Can't save: ${it.message}" }))
        }
    }

    private fun share(checklist: ChecklistSummary) {
        viewLifecycleOwner.lifecycleScope.launch {
            val intent = withContext(Dispatchers.IO) {
                store.text(checklist.id)?.let { ChecklistFiles.shareIntent(requireContext(), checklist.name, it) }
            }
            intent?.let { startActivity(it) }
        }
    }

    private fun duplicate(checklist: ChecklistSummary) {
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) { store.duplicate(checklist.id) }
            refresh()
        }
    }

    private fun confirmDelete(checklist: ChecklistSummary) {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete checklist")
            .setMessage("Delete \"${checklist.name}\"? This can't be undone.")
            .setPositiveButton("Delete") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { store.delete(checklist.id) }
                    refresh()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showRowMenu(anchor: View, checklist: ChecklistSummary) {
        PopupMenu(requireContext(), anchor).apply {
            inflate(R.menu.checklist_row_menu)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.menu_checklist_row_edit ->
                        startActivity(ChecklistEditActivity.editIntent(requireContext(), checklist.id))
                    R.id.menu_checklist_row_duplicate -> duplicate(checklist)
                    R.id.menu_checklist_row_share -> share(checklist)
                    R.id.menu_checklist_row_save -> {
                        savingId = checklist.id
                        saveFile.launch(ChecklistFiles.fileName(checklist.name))
                    }
                    R.id.menu_checklist_row_delete -> confirmDelete(checklist)
                }
                true
            }
            show()
        }
    }

    private inner class Adapter(private val checklists: List<ChecklistSummary>) :
        RecyclerView.Adapter<Adapter.Holder>() {

        inner class Holder(val row: ChecklistListItemBinding) : RecyclerView.ViewHolder(row.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ChecklistListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = checklists.size

        @SuppressLint("SetTextI18n")
        override fun onBindViewHolder(holder: Holder, position: Int) {
            val checklist = checklists[position]
            holder.row.apply {
                checklistName.text = checklist.name
                checklistNote.text = checklist.note
                checklistNote.visibility = if (checklist.note.isBlank()) View.GONE else View.VISIBLE
                checklistProgress.text = when {
                    checklist.itemCount == 0 -> "No items"
                    checklist.checkedCount == 0 -> "${checklist.itemCount} items"
                    else -> "${checklist.checkedCount} of ${checklist.itemCount} items checked"
                }
                root.setOnClickListener {
                    startActivity(ChecklistActivity.newIntent(requireContext(), checklist.id))
                }
                root.setOnLongClickListener {
                    showRowMenu(it, checklist)
                    true
                }
            }
        }
    }

    companion object {
        private const val SAVING_ID = "saving_id"
        const val EXAMPLE_ASSET = "checklists/example_c172s.checklist.txt"
    }
}
