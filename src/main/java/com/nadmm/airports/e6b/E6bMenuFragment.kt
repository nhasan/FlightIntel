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

package com.nadmm.airports.e6b

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ui.MenuEntry
import com.nadmm.airports.ui.MenuList
import com.nadmm.airports.ui.composeView

/** The key of the E6B menu or calculator a fragment shows, in its arguments */
const val E6B_KEY = "E6B_KEY"

/** One of the E6B's menus; choosing an entry opens it in place of the menu */
class E6bMenuFragment : FragmentBase() {
    private val menu: E6bMenu
        get() = E6bMenus.find(arguments?.getString(E6B_KEY)) as? E6bMenu ?: E6bMenus.main

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeView {
        MenuList(menu.entries.map { entry ->
            MenuEntry(entry.title, entry.summary, entry.icon) { open(entry) }
        })
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // The main menu is the E6B itself; a menu inside it names itself below
        supportActionBar?.subtitle = menu.takeIf { it !== E6bMenus.main }?.title
    }

    private fun open(entry: E6bEntry) {
        val fragment = if (entry is E6bMenu) E6bMenuFragment::class.java else E6bCalculatorFragment::class.java
        activityBase.replaceFragment(fragment, bundleOf(
            ActivityBase.FRAGMENT_TAG_EXTRA to entry.key,
            E6B_KEY to entry.key,
        ))
    }
}
