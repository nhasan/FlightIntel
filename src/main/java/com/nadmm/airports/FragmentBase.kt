/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2025 Nadeem Hasan <nhasan@nadmm.com>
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

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.ActionBar
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.Fragment
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkRequest
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.utils.UiUtils

abstract class FragmentBase : Fragment(), IRefreshable {

    lateinit var activityBase: ActivityBase
        private set

    val applicationContext : Context
        get() = activityBase.applicationContext

    var isRefreshing: Boolean
        get() = activityBase.isRefreshing
        set(refreshing) {
            activityBase.isRefreshing = refreshing
        }

    val dbManager: DatabaseManager
        get() = activityBase.dbManager

    protected val supportActionBar: ActionBar?
        get() = activityBase.supportActionBar

    override fun onAttach(context: Context) {
        super.onAttach(context)
        activityBase = activity as ActivityBase
    }

    override fun onPause() {
        isRefreshing = false
        super.onPause()
        activityBase.enableDisableSwipeRefresh(false)
    }

    override fun onResume() {
        super.onResume()

        activityBase.onFragmentStarted(this)
        activityBase.enableDisableSwipeRefresh(isRefreshable())
    }

    override fun isRefreshable(): Boolean {
        return false
    }

    override fun requestDataRefresh() {}

    /**
     * Whether the page can scroll up, so a pull down scrolls it rather than
     * refreshing. A view that scrolls tells the refresh layout itself as the
     * drag starts; a Compose list does so too late, so its fragment answers here.
     */
    open fun canSwipeRefreshChildScrollUp(): Boolean = false

    /**
     * False for a page, such as a map, that takes every drag itself and so
     * never scrolls the toolbar away; the toolbar then stays put, and the page
     * ends at the bottom of the screen rather than below it.
     */
    open val scrollsAppBar: Boolean
        get() = true

    fun getDatabase(type: String): SQLiteDatabase {
        return activityBase.getDatabase(type)
    }

    protected fun createContentView(id: Int): View? {
        return activityBase.createContentView(id)
    }

    protected fun createContentView(view: View): View? {
        return activityBase.createContentView(view)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<View>(R.id.main_content)?.let {
            UiUtils.setupWindowInsetsListener(it)
        }
    }

    protected fun setContentShown(shown: Boolean) {
        activityBase.setContentShown(shown)
    }

    /**
     * Shows [msg] in place of this fragment's content, for when there is
     * nothing to show. Only this fragment's content changes, so the rest of
     * the screen, and going back from it, keep working.
     */
    protected fun setContentMsg(msg: String) {
        val container = view?.findViewById<ViewGroup>(R.id.INTERNAL_FRAGMENT_CONTAINER_ID) ?: return
        val tv = TextView(requireContext()).apply {
            TextViewCompat.setTextAppearance(this, R.style.TextSmall)
            gravity = Gravity.CENTER
            val padding = resources.getDimensionPixelSize(R.dimen.item_padding)
            setPadding(padding, padding, padding, padding)
            text = msg
        }
        container.removeAllViews()
        container.addView(tv, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    protected fun setFragmentContentShown(shown: Boolean) {
        activityBase.setContentShown(view, shown)
    }

    protected fun setFragmentContentShownNoAnimation(shown: Boolean) {
        activityBase.setContentShownNoAnimation(view, shown)
    }

    protected fun setActionBarTitle(c: Cursor, subtitle: String) {
        activityBase.setActionBarTitle(c, subtitle)
    }

    protected fun setActionBarTitle(title: String) {
        activityBase.setActionBarTitle(title)
    }

    protected fun setActionBarTitle(title: String, subTitle: String) {
        activityBase.setActionBarTitle(title, subTitle)
    }

    protected fun setActionBarSubtitle(subtitle: String) {
        activityBase.setActionBarSubtitle(subtitle)
    }

    fun getAirportDetails(siteNumber: String): Cursor? {
        return activityBase.getAirportDetails(siteNumber)
    }

    fun <T : View> findViewById(id: Int): T? {
        return view?.findViewById(id)
    }

    protected fun <T : View> inflate(id: Int): T {
        return activityBase.inflate(id)
    }

    protected fun <T : View> inflate(id: Int, root: ViewGroup): T {
        return activityBase.inflate(id, root)
    }

    protected fun onWorkCompletion(workRequest: WorkRequest, action: (WorkInfo) -> Unit) {
        WorkManager.getInstance(activityBase.applicationContext)
            .getWorkInfoByIdLiveData(workRequest.id)
            .observe(viewLifecycleOwner) { workInfo ->
                if (workInfo != null && workInfo.state == WorkInfo.State.SUCCEEDED)
                    action(workInfo)
            }
    }

}
