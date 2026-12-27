/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteQueryBuilder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityOptionsCompat
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.data.DatabaseManager.States
import com.nadmm.airports.data.DatabaseManager.Companion.instance
import com.nadmm.airports.data.DatabaseUnavailableException
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.settings.FlightSettings
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.ExternalStorageActivity
import com.nadmm.airports.utils.SystemUtils
import java.util.Locale

abstract class ActivityBase : AppCompatActivity() {

    lateinit var dbManager: DatabaseManager
        private set

    private lateinit var mInflater: LayoutInflater
    private lateinit var mHandler: Handler
    private lateinit var settings: FlightSettings
    // Registered for every screen; the home screens ask with it
    protected val notificationPermission = NotificationPermission(this)

    /** Return true when this screen handled Back, for example to confirm leaving Clocks. */
    protected open fun deferBack(): Boolean = false

    val prefHomeAirport get() = settings.homeAirport
    val prefUseGps get() = settings.useGps
    val prefNearbyRadius get() = settings.radiusNm
    val prefAutoDownloadOnMeteredNetwork get() = settings.mobileData
    val prefDisclaimerAgreed get() = settings.disclaimerAgreed
    val prefShowLocalTime get() = settings.localTime
    internal val prefHomeScreen get() = settings.homeScreen
    val prefAlwaysShowNearby get() = settings.alwaysNearby

    override fun onCreate(savedInstanceState: Bundle?) {
        settings = FlightSettings(flightPreferences)

        enableEdgeToEdge()

        // Follow system night mode setting
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (supportFragmentManager.backStackEntryCount > 0) {
                    supportFragmentManager.popBackStack()
                } else if (!deferBack()) {
                    // Lastly, it will rely on the system behavior for back
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        dbManager = instance(this)
        mInflater = layoutInflater

        mHandler = Handler(Looper.getMainLooper())
    }

    override fun startActivity(intent: Intent?) {
        val options = ActivityOptionsCompat.makeCustomAnimation(
            this,
            R.anim.fade_in, // Animation for the new Activity entering
            R.anim.fade_out  // Animation for the current Activity exiting
        )
        startActivity(intent, options.toBundle())
    }

    open fun onFragmentStarted(fragment: FragmentBase) {}

    protected open fun externalStorageStatusChanged() {
        if (!SystemUtils.isExternalStorageAvailable) {
            val intent = Intent(this, ExternalStorageActivity::class.java)
            startActivity(intent)
        }
    }

    fun createContentView(id: Int): View? {
        return createContentView(inflate(id))
    }

    fun createContentView(view: View?): View? {
        view ?: return null
        val root = FrameLayout(this)
        root.layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        val pframe = LinearLayout(this)
        pframe.id = R.id.INTERNAL_PROGRESS_CONTAINER_ID
        pframe.gravity = Gravity.CENTER

        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleLarge)
        pframe.addView(progress, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(pframe, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val lframe = FrameLayout(this)
        lframe.id = R.id.INTERNAL_FRAGMENT_CONTAINER_ID
        lframe.visibility = View.GONE

        lframe.addView(view, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(lframe, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        return root
    }

    fun setContentShown(shown: Boolean) {
        val root = findViewById<View>(android.R.id.content)
        setContentShown(root, shown, true)
    }

    fun setContentShown(view: View?, shown: Boolean) {
        setContentShown(view, shown, true)
    }

    fun setContentShownNoAnimation(view: View?, shown: Boolean) {
        setContentShown(view, shown, false)
    }

    private fun setContentShown(view: View?, shown: Boolean, animation: Boolean) {
        view ?: return
        val progress = view.findViewById<View>(R.id.INTERNAL_PROGRESS_CONTAINER_ID)
        progress ?: return
        val content = view.findViewById<View>(R.id.INTERNAL_FRAGMENT_CONTAINER_ID)
        content ?: return

        // Already in that state: fading again would only flash the content
        val showing = content.isVisible && progress.isGone
        if (shown == showing) return

        if (shown) {
            if (animation) {
                progress.startAnimation(AnimationUtils.loadAnimation(this, R.anim.fade_out))
                content.startAnimation(AnimationUtils.loadAnimation(this, R.anim.fade_in))
            }
            progress.visibility = View.GONE
            content.visibility = View.VISIBLE
        } else {
            if (animation) {
                progress.startAnimation(AnimationUtils.loadAnimation(this, R.anim.fade_in))
                content.startAnimation(AnimationUtils.loadAnimation(this, R.anim.fade_out))
            }
            progress.visibility = View.VISIBLE
            content.visibility = View.GONE
        }
    }

    fun replaceFragment(clss: Class<*>, args: Bundle?, addToStack: Boolean): Fragment {
        return replaceFragment(clss, args, R.id.fragment_container, addToStack)
    }

    @JvmOverloads
    fun replaceFragment(
        clss: Class<*>, args: Bundle?, id: Int = R.id.fragment_container,
        addToStack: Boolean = true,
    ): Fragment {
        var tag = clss.simpleName
        if (args != null && args.containsKey(FRAGMENT_TAG_EXTRA)) {
            val extra = args.getString(FRAGMENT_TAG_EXTRA)
            if (extra != null) {
                tag += extra
            }
        }
        val fm = supportFragmentManager
        var f = fm.findFragmentByTag(tag)
        if (f == null) {
            f = fm.fragmentFactory.instantiate(classLoader, clss.name)
            f.arguments = args
        }
        val ft = fm.beginTransaction()
        ft.replace(id, f, tag)
        if (addToStack) {
            ft.addToBackStack(tag)
        }
        ft.commit()
        return f
    }

    @Suppress("DEPRECATION")
    @JvmOverloads
    protected fun addFragment(
        clss: Class<*>, args: Bundle?,
        id: Int = R.id.fragment_container,
    ): Fragment {
        val tag = clss.simpleName
        val fm = supportFragmentManager
        var f = fm.findFragmentByTag(tag)
        if (f == null) {
            f = Fragment.instantiate(this, clss.name, args)
            val ft = fm.beginTransaction()
            ft.add(id, f, tag)
            ft.commit()
        }
        return f
    }

    fun <T : View> inflate(resId: Int): T {
        return inflate(resId, null)
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : View> inflate(resId: Int, root: ViewGroup?): T {
        return mInflater.inflate(resId, root, false) as T
    }

    fun getAirportDetails(siteNumber: String): Cursor? {
        val db = getDatabase(DB_FADDS)
        val builder = SQLiteQueryBuilder()
        builder.tables = "${Airports.TABLE_NAME} a LEFT OUTER JOIN ${States.TABLE_NAME} s " +
                "ON a.${Airports.ASSOC_STATE} = s.${States.STATE_CODE}"
        var c = builder.query(db, arrayOf("*"), "${Airports.SITE_NUMBER} = ?",
                arrayOf(siteNumber), null, null, null, null)
        if (!c.moveToFirst()) {
            c.close()
            c = null
        }

        return c
    }

    /**
     * The database of [type], for a query a screen runs in a coroutine, often
     * off the main thread. When it can't be opened, this screen gives way to
     * the storage retry dialog or to Download, and the query is cancelled with
     * [DatabaseUnavailableException] rather than crashing the app.
     */
    fun getDatabase(type: String): SQLiteDatabase =
        dbManager.getDatabase(type) ?: run {
            runOnUiThread(::showDatabaseUnavailable)
            throw DatabaseUnavailableException(type)
        }

    private fun showDatabaseUnavailable() {
        // Several queries can fail together; the first one redirects
        if (isFinishing || isDestroyed) return
        val intent = if (dbManager.databaseDirectory == null) {
            Intent(this, ExternalStorageActivity::class.java)
        } else {
            DownloadActivity.setupIntent(this)
        }
        startActivity(intent)
        finish()
    }

    fun postRunnable(r: Runnable, delayMillis: Long) {
        mHandler.postDelayed(r, delayMillis)
    }

    fun setActionBarTitle(c: Cursor) {
        val siteNumber = c.getString(c.getColumnIndexOrThrow(Airports.SITE_NUMBER))
        val type = DataUtils.decodeLandingFacilityType(siteNumber)
        val name = c.getString(c.getColumnIndexOrThrow(Airports.FACILITY_NAME))
        var code: String? = c.getString(c.getColumnIndexOrThrow(Airports.ICAO_CODE))
        if (code.isNullOrBlank()) {
            code = c.getString(c.getColumnIndexOrThrow(Airports.FAA_CODE))
        }
        supportActionBar?.title = "$code - $name $type"
    }

    fun setActionBarTitle(c: Cursor, subtitle: String) {
        var code: String? = c.getString(c.getColumnIndexOrThrow(Airports.ICAO_CODE))
        if (code.isNullOrBlank()) {
            code = c.getString(c.getColumnIndexOrThrow(Airports.FAA_CODE)) ?: ""
        }
        var title = code
        val isScreenWide = resources.getBoolean(R.bool.IsScreenWide)
        if (isScreenWide) {
            val siteNumber = c.getString(c.getColumnIndexOrThrow(Airports.SITE_NUMBER))
            val type = DataUtils.decodeLandingFacilityType(siteNumber)
            val name = c.getString(c.getColumnIndexOrThrow(Airports.FACILITY_NAME))
            title = "$code - $name $type"
        }

        setActionBarTitle(title, subtitle)
    }

    fun setActionBarTitle(title: String) {
        supportActionBar?.apply {
            this.subtitle = getTitle()
            this.title = title
        }
    }

    open fun setActionBarTitle(title: String, subtitle: String?) {
        supportActionBar?.apply {
            this.title = title
            this.subtitle = subtitle
        }
    }

    open fun setActionBarSubtitle(subtitle: String) {
        supportActionBar?.subtitle = subtitle
    }

    companion object {
        const val FRAGMENT_TAG_EXTRA = "FRAGMENT_TAG_EXTRA"
    }

}
