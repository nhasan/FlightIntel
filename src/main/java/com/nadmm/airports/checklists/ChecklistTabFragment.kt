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
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.widget.TextViewCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.databinding.ChecklistItemRowBinding
import com.nadmm.airports.databinding.ChecklistSectionRowBinding
import com.nadmm.airports.databinding.RecyclerViewLayoutBinding
import com.nadmm.airports.utils.UiUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One tab of a checklist: its Normal or its Emergency sections, each with
 * its items, in one list. Tapping an item checks it off, or unchecks it.
 * On the Normal tab, the next item to do is highlighted and kept in view;
 * emergency sections show all their items alike, with memory items in bold.
 */
class ChecklistTabFragment : FragmentBase() {
    private var _binding: RecyclerViewLayoutBinding? = null
    private val binding get() = _binding!!
    private lateinit var store: ChecklistStore
    private var checklistId = -1L
    private var kind = SectionKind.NORMAL
    private var sections: List<StoredSection> = emptyList()
    private val adapter = Adapter()

    private sealed interface Row {
        data class Header(val section: StoredSection) : Row
        // index and count place the item in its section, to shape its corners
        data class Item(val sectionId: Long, val item: StoredItem, val index: Int, val count: Int) : Row
        data object Footer : Row
    }

    private var rows: List<Row> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ChecklistStore(DatabaseManager.instance(requireContext()).userDataDb)
        checklistId = requireArguments().getLong(ARG_ID)
        kind = SectionKind.fromCode(requireArguments().getString(ARG_KIND))
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        _binding = RecyclerViewLayoutBinding.inflate(inflater, container, false)
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter
        UiUtils.setupWindowInsetsListener(binding.recyclerView)
        return createContentView(binding.root)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        reload(scrollToNext = savedInstanceState == null)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    /** Reads the sections again, as after Reset all. */
    fun reload(scrollToNext: Boolean = true) {
        viewLifecycleOwner.lifecycleScope.launch {
            val checklist = withContext(Dispatchers.IO) { store.load(checklistId) }
            sections = checklist?.sections?.filter { it.kind == kind } ?: emptyList()
            show()
            if (scrollToNext) scrollToNext()
            setFragmentContentShown(true)
        }
    }

    private fun show() {
        rows = buildList {
            for (section in sections) {
                add(Row.Header(section))
                section.items.forEachIndexed { i, item ->
                    add(Row.Item(section.id, item, i, section.items.size))
                }
            }
            add(Row.Footer)
        }
        @Suppress("NotifyDataSetChanged") // The rows are few, and any can change
        adapter.notifyDataSetChanged()
    }

    /** The first unchecked item on the Normal tab, which is next to do. */
    private val nextItemId: Long?
        get() = if (kind != SectionKind.NORMAL) null
            else sections.firstNotNullOfOrNull { s -> s.items.firstOrNull { !it.checked }?.id }

    private fun scrollToNext() {
        val next = nextItemId ?: return
        val position = rows.indexOfFirst { it is Row.Item && it.item.id == next }
        if (position < 0) return
        val recycler = _binding?.recyclerView ?: return
        // Leave the item before it, or its section's heading, in view above it
        val scroller = object : LinearSmoothScroller(requireContext()) {
            override fun getVerticalSnapPreference() = SNAP_TO_START
        }
        scroller.targetPosition = maxOf(0, position - 1)
        recycler.layoutManager?.startSmoothScroll(scroller)
    }

    private fun toggle(sectionId: Long, item: StoredItem) {
        val checked = !item.checked
        sections = sections.map { s ->
            if (s.id != sectionId) s
            else s.copy(items = s.items.map { if (it.id == item.id) it.copy(checked = checked) else it })
        }
        show()
        if (checked) scrollToNext()
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) { store.setChecked(item.id, checked) }
    }

    private fun reset(section: StoredSection) {
        sections = sections.map { s ->
            if (s.id != section.id) s else s.copy(items = s.items.map { it.copy(checked = false) })
        }
        show()
        scrollToNext()
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) { store.resetSection(section.id) }
    }

    private inner class Adapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = rows.size

        override fun getItemViewType(position: Int) = when (rows[position]) {
            is Row.Header -> TYPE_HEADER
            is Row.Item -> TYPE_ITEM
            Row.Footer -> TYPE_FOOTER
        }

        @SuppressLint("SetTextI18n")
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return when (viewType) {
                TYPE_HEADER -> HeaderHolder(ChecklistSectionRowBinding.inflate(inflater, parent, false))
                TYPE_ITEM -> ItemHolder(ChecklistItemRowBinding.inflate(inflater, parent, false))
                else -> FooterHolder(TextView(parent.context).apply {
                    TextViewCompat.setTextAppearance(this,
                        com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
                    setTextColor(MaterialColors.getColor(parent,
                        com.google.android.material.R.attr.colorOnSurfaceVariant))
                    gravity = Gravity.CENTER
                    val padding = resources.getDimensionPixelSize(R.dimen.item_padding)
                    setPadding(padding, padding * 2, padding, padding * 2)
                    text = "Verify every checklist against your aircraft's POH or AFM."
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                })
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = rows[position]) {
                is Row.Header -> (holder as HeaderHolder).bind(row.section)
                is Row.Item -> (holder as ItemHolder).bind(row.sectionId, row.item,
                    row.item.id == nextItemId, row.index, row.count)
                Row.Footer -> {}
            }
        }
    }

    private inner class HeaderHolder(val row: ChecklistSectionRowBinding) : RecyclerView.ViewHolder(row.root) {
        @SuppressLint("SetTextI18n")
        fun bind(section: StoredSection) {
            val done = section.checkedCount
            val total = section.items.size
            row.sectionName.text = section.name
            row.sectionProgress.text = when {
                total == 0 -> ""
                done == total -> "Done"
                else -> "$done of $total"
            }
            row.sectionReset.visibility = if (done > 0) View.VISIBLE else View.GONE
            row.sectionReset.setOnClickListener { reset(section) }
        }
    }

    private inner class ItemHolder(val row: ChecklistItemRowBinding) : RecyclerView.ViewHolder(row.root) {
        // The card's own color, for when it is no longer the next item
        private val background = row.itemCard.cardBackgroundColor

        fun bind(sectionId: Long, stored: StoredItem, isNext: Boolean, index: Int, count: Int) {
            // Round the corners of the section's first and last items
            row.root.updateAppearance(index, count)
            val item = stored.item
            row.itemChallenge.text = item.challenge
            row.itemResponse.text = item.response
            row.itemResponse.visibility = if (item.response.isEmpty()) View.GONE else View.VISIBLE
            row.itemCheck.isChecked = stored.checked
            for (tv in listOf(row.itemChallenge, row.itemResponse)) {
                tv.paintFlags = if (stored.checked) tv.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                    else tv.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                tv.alpha = if (stored.checked) 0.5f else 1f
            }
            row.itemChallenge.setTypeface(null, if (item.memory) Typeface.BOLD else Typeface.NORMAL)
            // The next item to do stands out from the rest of its section
            if (isNext) {
                row.itemCard.setCardBackgroundColor(MaterialColors.getColor(row.root,
                    com.google.android.material.R.attr.colorSecondaryContainer))
            } else {
                row.itemCard.setCardBackgroundColor(background)
            }
            row.itemCard.contentDescription = buildString {
                append(item.challenge)
                if (item.response.isNotEmpty()) append(", ").append(item.response)
                if (item.memory) append(", memory item")
                append(if (stored.checked) ", checked" else ", not checked")
            }
            row.itemCard.setOnClickListener { toggle(sectionId, stored) }
        }
    }

    private class FooterHolder(view: View) : RecyclerView.ViewHolder(view)

    companion object {
        private const val ARG_ID = "checklist_id"
        private const val ARG_KIND = "checklist_kind"
        private const val TYPE_HEADER = 0
        private const val TYPE_ITEM = 1
        private const val TYPE_FOOTER = 2

        fun args(id: Long, kind: SectionKind) = bundleOf(ARG_ID to id, ARG_KIND to kind.code)
    }
}
