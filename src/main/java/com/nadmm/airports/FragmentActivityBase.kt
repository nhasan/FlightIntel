/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2019 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports

import android.os.Bundle
import androidx.annotation.LayoutRes

abstract class FragmentActivityBase(@param:LayoutRes private val layout: Int = R.layout.activity_main) : ActivityBase() {

    private var mCurFragment: FragmentBase? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(layout)
    }

    override fun onFragmentStarted(fragment: FragmentBase) {
        super.onFragmentStarted(fragment)

        mCurFragment = fragment
        enableDisableSwipeRefresh(mCurFragment?.isRefreshable() == true)
    }

    override fun requestDataRefresh() {
        mCurFragment?.requestDataRefresh()
    }

    override fun canSwipeRefreshChildScrollUp(): Boolean =
        mCurFragment?.canSwipeRefreshChildScrollUp() ?: false

}
