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

import android.app.Activity
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ui.composeView

/** One of the E6B's calculators, or its unit converter */
class E6bCalculatorFragment : FragmentBase() {
    private val entry: E6bEntry?
        get() = E6bMenus.find(arguments?.getString(E6B_KEY))

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeView {
        when (val entry = entry) {
            is E6bCalculator -> E6bCalculatorScreen(entry)
            is E6bUnitConverter -> UnitConverterScreen()
            else -> {}
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // A calculator names itself above its fields, and its menu below the
        // title; the converter has no name above its fields, so it puts its
        // own there. Set here, the name is back when the screen is recreated.
        val key = arguments?.getString(E6B_KEY)
        supportActionBar?.subtitle = when (val entry = entry) {
            is E6bUnitConverter -> entry.title
            else -> E6bMenus.menuOf(key)?.title
        }
    }

    override fun onResume() {
        super.onResume()
        hideKeyboard()
    }

    override fun onPause() {
        super.onPause()
        hideKeyboard()
    }

    private fun hideKeyboard() {
        val imm = requireActivity().getSystemService(Activity.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(requireView().rootView.windowToken, 0)
    }
}
