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
package com.nadmm.airports.notams

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.Toolbar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.view.MenuProvider
import androidx.core.view.children
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.preference.PreferenceManager
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.ui.composeView
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds

/**
 * A screen of NOTAMs at one location. Subclasses find the location, and
 * call [showNotams] with it. The title bar names it, and says how many
 * NOTAMs there are and how fresh they are; its button refreshes them, and
 * its menu shows them in plain language.
 */
abstract class NotamFragmentBase : FragmentBase() {
    private val model: NotamViewModel by viewModels()
    private var listScrolledDown = false
    // The setting may change in Settings while this screen is behind it
    private var showLocalTime by mutableStateOf(false)
    private var locationName by mutableStateOf<String?>(null)
    private var location: String? = null
    private var reference: NotamPosition? = null
    private var plainLanguage by mutableStateOf(false)
    private val prefs by lazy { PreferenceManager.getDefaultSharedPreferences(requireContext()) }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeView {
        val state by model.state.collectAsStateWithLifecycle()
        val refreshing by model.refreshing.collectAsStateWithLifecycle()
        // Pull-to-refresh's spinner only while NOTAMs shown are refreshed: the
        // first load, or one after a failure, shows the screen's own progress
        LaunchedEffect(refreshing, state) { isRefreshing = refreshing && state is NotamState.Loaded }
        // "updated 3 min ago" keeps up with the clock
        LaunchedEffect(state, locationName) {
            while (true) {
                val loaded = state as? NotamState.Loaded
                showSubtitle(locationName, NotamDisplay.subtitleDetails(loaded?.fetchedAt, Instant.now()))
                delay(60_000.milliseconds)
            }
        }
        NotamScreen(
            state,
            onRetry = model::refresh,
            onCopy = ::copy,
            onShare = ::share,
            onShowMap = ::showMap,
            showLocalTime = showLocalTime,
            plainLanguage = plainLanguage,
            onScrolledDown = { listScrolledDown = it },
        )
    }

    override fun canSwipeRefreshChildScrollUp() = listScrolledDown

    /**
     * Sets the title bar's second line to [name] and [details]. When it's
     * too long for the bar, only the name is shortened, so the details, how
     * fresh the NOTAMs are, always show; the title names the location.
     */
    private fun showSubtitle(name: String?, details: List<String>) {
        val full = (listOfNotNull(name?.takeIf { it.isNotBlank() }) + details).joinToString(NotamDisplay.SEPARATOR)
        setActionBarSubtitle(full)
        if (name.isNullOrBlank() || details.isEmpty()) return
        val toolbar = activity?.findViewById<Toolbar>(R.id.toolbar_actionbar) ?: return
        // Once the bar has laid the line out, and cut it if it didn't fit
        toolbar.post {
            val view = toolbar.children.filterIsInstance<TextView>().firstOrNull { it.text.toString() == full }
                ?: return@post
            val layout = view.layout ?: return@post
            if (layout.getEllipsisCount(0) == 0) return@post
            val tail = details.joinToString(NotamDisplay.SEPARATOR, prefix = NotamDisplay.SEPARATOR)
            val room = view.width - view.totalPaddingLeft - view.totalPaddingRight - view.paint.measureText(tail)
            if (room <= 0) return@post
            val shortName = TextUtils.ellipsize(name, view.paint, room, TextUtils.TruncateAt.END)
            setActionBarSubtitle("$shortName$tail")
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.notam_menu, menu)
            }

            override fun onPrepareMenu(menu: Menu) {
                menu.findItem(R.id.menu_notam_plain_language)?.isChecked = plainLanguage
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
                R.id.menu_notam_refresh -> {
                    model.refresh()
                    true
                }
                R.id.menu_notam_plain_language -> {
                    plainLanguage = !plainLanguage
                    prefs.edit { putBoolean(KEY_PLAIN_LANGUAGE, plainLanguage) }
                    menuItem.isChecked = plainLanguage
                    true
                }
                else -> false
            }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)
    }

    override fun onResume() {
        super.onResume()
        showLocalTime = activityBase.prefShowLocalTime
        plainLanguage = prefs.getBoolean(KEY_PLAIN_LANGUAGE, false)
    }

    /**
     * Shows the NOTAMs at [location], called [name], only those about
     * [subjects] when given. [zone] is where their local times are, when the
     * setting asks for them. [reference], where the location is, is marked on
     * a NOTAM's map.
     */
    protected fun showNotams(
        location: String,
        name: String?,
        zone: ZoneId?,
        subjects: Set<NotamSubject>? = null,
        reference: NotamPosition? = null,
    ) {
        setActionBarTitle("$location NOTAMs")
        locationName = name
        this.location = location
        this.reference = reference
        model.start(location, zone, subjects)
    }

    private fun showMap(item: NotamItem) {
        if (item.shapes.isEmpty()) return
        val location = location ?: return
        val intent = Intent(requireContext(), NotamMapActivity::class.java)
            .putExtra(NotamMapFragment.EXTRA_NUMBER, item.number)
            .putExtra(NotamMapFragment.EXTRA_LOCATION, item.otherLocation ?: location)
            // Its name, Helena Rgnl, when the NOTAM is at the location shown
            .putExtra(NotamMapFragment.EXTRA_LOCATION_NAME, locationName.takeIf { item.otherLocation == null })
            .putExtra(NotamMapFragment.EXTRA_SHAPES, ArrayList(item.shapes))
            .putExtra(NotamMapFragment.EXTRA_OBSTACLE, item.subject == NotamSubject.OBSTACLES)
        // What the NOTAM says it's measured from, (2.76NM SW HLN), for the map to match
        NotamGeometry.statedReference(item.text)?.let { intent.putExtra(NotamMapFragment.EXTRA_STATED, it) }
        NotamGeometry.obstacleHeights(item.text)?.let { [msl, agl] ->
            intent.putExtra(NotamMapFragment.EXTRA_HEIGHT_MSL, msl).putExtra(NotamMapFragment.EXTRA_HEIGHT_AGL, agl)
        }
        reference?.let {
            intent.putExtra(NotamMapFragment.EXTRA_REFERENCE, it)
                .putExtra(NotamMapFragment.EXTRA_REFERENCE_NAME, location)
        }
        startActivity(intent)
    }

    override fun isRefreshable() = true

    override fun requestDataRefresh() = model.refresh()

    // primaryClip can't be set as a property: its getter is nullable, its setter not
    @Suppress("UsePropertyAccessSyntax")
    private fun copy(text: String) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("NOTAM", text))
        // Android 13 shows its own confirmation
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(requireContext(), "NOTAM copied", Toast.LENGTH_SHORT).show()
        }
    }

    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, "Share NOTAM"))
    }

    companion object {
        /** Whether NOTAMs are shown with their contractions written out */
        private const val KEY_PLAIN_LANGUAGE = "notam_plain_language"
    }
}
