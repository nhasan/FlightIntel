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
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.listitem.ListItemViewHolder
import com.google.android.material.snackbar.Snackbar
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.databinding.ChecklistListItemBinding
import com.nadmm.airports.databinding.ChecklistListViewBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The pilot's checklists, by name. Tapping one opens it; its menu button, or
 * a long press, offers editing, duplicating, sharing, saving to a file and
 * deleting it. The add button types a new one or imports one from a file.
 */
class ChecklistListFragment : FragmentBase() {
    private var _binding: ChecklistListViewBinding? = null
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
        _binding = ChecklistListViewBinding.inflate(inflater, container, false)
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        // The list scrolls under the navigation bar, keeping the room its own
        // padding leaves for the add button above it
        val list = binding.recyclerView
        val listPadding = Rect(list.paddingLeft, list.paddingTop, list.paddingRight, list.paddingBottom)
        ViewCompat.setOnApplyWindowInsetsListener(list) { v, insets ->
            val bars = insets.getInsets(SYSTEM_BARS)
            v.setPadding(listPadding.left + bars.left, listPadding.top,
                listPadding.right + bars.right, listPadding.bottom + bars.bottom)
            insets
        }
        // Above the navigation bar, and clear of a side one in landscape
        val margin = resources.getDimensionPixelSize(R.dimen.item_padding)
        ViewCompat.setOnApplyWindowInsetsListener(binding.checklistAdd) { v, insets ->
            val bars = insets.getInsets(SYSTEM_BARS)
            v.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                rightMargin = margin + bars.right
                leftMargin = margin + bars.left
                bottomMargin = margin + bars.bottom
            }
            insets
        }
        return createContentView(binding.root)
    }

    @SuppressLint("SetTextI18n")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setActionBarTitle("Checklists", "")
        binding.empty.text = "Add a checklist for your aircraft: type it in from its POH, " +
            "import one from a file, or start from the example."
        binding.checklistAdd.setOnClickListener { showAddMenu(it) }
        // Shrink to just its icon while the list scrolls down, out of the way
        binding.recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 0) binding.checklistAdd.shrink() else if (dy < 0) binding.checklistAdd.extend()
            }
        })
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

    private fun showAddMenu(anchor: View) {
        PopupMenu(requireContext(), anchor).apply {
            inflate(R.menu.checklist_add_menu)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.menu_checklist_new ->
                        startActivity(ChecklistEditActivity.newIntent(requireContext()))
                    R.id.menu_checklist_import ->
                        importFile.launch(arrayOf("text/*", "application/octet-stream"))
                    R.id.menu_checklist_example -> addExample()
                }
                true
            }
            show()
        }
    }

    /** Says [msg] above the add button, which would otherwise cover it. */
    private fun showMessage(msg: String) {
        val b = _binding ?: return
        Snackbar.make(b.root, msg, Snackbar.LENGTH_LONG).setAnchorView(b.checklistAdd).show()
    }

    /** Opens the editor with the file's text, to check and save it. */
    private fun import(uri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) { ChecklistFiles.read(requireContext(), uri) }
            text.onSuccess { startActivity(ChecklistEditActivity.importIntent(requireContext(), it)) }
                .onFailure { showMessage("Can't import: ${it.message}") }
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
            showMessage(result.fold({ "Checklist saved" }, { "Can't save: ${it.message}" }))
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
        MaterialAlertDialogBuilder(requireContext())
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

        inner class Holder(val row: ChecklistListItemBinding) : ListItemViewHolder(row.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ChecklistListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = checklists.size

        @SuppressLint("SetTextI18n")
        override fun onBindViewHolder(holder: Holder, position: Int) {
            val checklist = checklists[position]
            // Round the first and last of the group's corners
            holder.bind(position, checklists.size)
            holder.row.apply {
                checklistName.text = checklist.name
                checklistNote.text = checklist.note
                checklistNote.visibility = if (checklist.note.isBlank()) View.GONE else View.VISIBLE
                checklistProgress.text = when {
                    checklist.itemCount == 0 -> "No items"
                    checklist.checkedCount == 0 -> "${checklist.itemCount} items"
                    else -> "${checklist.checkedCount} of ${checklist.itemCount} items checked"
                }
                checklistCard.setOnClickListener {
                    startActivity(ChecklistActivity.newIntent(requireContext(), checklist.id))
                }
                checklistCard.setOnLongClickListener {
                    showRowMenu(checklistMenu, checklist)
                    true
                }
                checklistMenu.contentDescription = "More options for ${checklist.name}"
                checklistMenu.setOnClickListener { showRowMenu(it, checklist) }
            }
        }
    }

    companion object {
        private const val SAVING_ID = "saving_id"
        private val SYSTEM_BARS = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        const val EXAMPLE_ASSET = "checklists/example_c172s.checklist.txt"
    }
}
