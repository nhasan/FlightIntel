/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2022 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.clocks

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ListMenuFragment
import com.nadmm.airports.R
import com.nadmm.airports.ui.MenuEntry
import com.nadmm.airports.ui.MenuList
import com.nadmm.airports.ui.composeView

/** The Clocks screen: the current time, a stop watch and a countdown timer */
class ClocksMenuFragment : FragmentBase() {
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeView {
        MenuList(listOf(
            entry(R.id.TIME_CLOCKS, "Current Time", "Display UTC clock, local clock",
                R.drawable.ic_outline_access_time_40, ClockFragment::class.java),
            entry(R.id.TIME_STOPWATCH, "Stop Watch", "Stop watch for timing legs and approaches",
                R.drawable.ic_outline_timer_40, StopWatchFragment::class.java),
            entry(R.id.TIME_COUNTDOWN, "Countdown Timer", "Countdown timer for timing approaches and holds",
                R.drawable.ic_outline_timelapse_40, CountDownFragment::class.java),
        ))
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        supportActionBar?.subtitle = arguments?.getString(ListMenuFragment.SUBTITLE_TEXT)
    }

    override fun onResume() {
        super.onResume()
        activityBase.setDrawerIndicatorEnabled(true)
    }

    /** A clock in the menu, which opens with its title below the screen's */
    private fun entry(id: Int, title: String, summary: String, icon: Int, fragment: Class<*>) =
        MenuEntry(title, summary, icon) {
            activityBase.replaceFragment(fragment, bundleOf(
                ActivityBase.FRAGMENT_TAG_EXTRA to id.toString(),
                ListMenuFragment.SUBTITLE_TEXT to title,
            ))
        }
}
