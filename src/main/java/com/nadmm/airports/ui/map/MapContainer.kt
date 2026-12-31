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

package com.nadmm.airports.ui.map

import android.annotation.SuppressLint
import android.content.Context
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.nadmm.airports.utils.OsmMaps
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.views.MapView

/** One view per map page. Only the camera and selection outlive a released AndroidView. */
@SuppressLint("ViewConstructor")
internal abstract class MapContainer(context: Context) : FrameLayout(context), DefaultLifecycleObserver {
    protected val map = MapView(context)
    private val scale = MapScaleOverlay(map)
    private lateinit var owner: LifecycleOwner
    var canZoomIn by mutableStateOf(false)
        private set
    var canZoomOut by mutableStateOf(false)
        private set

    init {
        addView(map)
        OsmMaps.setUp(map)
    }

    /** Called after the map has added its own overlays and set any custom zoom limits. */
    fun attach(owner: LifecycleOwner) {
        this.owner = owner
        map.overlays.add(scale)
        map.addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?) = false
            override fun onZoom(event: ZoomEvent?): Boolean {
                updateLimits()
                return false
            }
        })
        map.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateLimits() }
        owner.lifecycle.addObserver(this)
    }

    private fun updateLimits() {
        canZoomIn = map.canZoomIn()
        canZoomOut = map.canZoomOut()
    }

    protected open val zoomCenter get() = map.mapCenter

    fun zoom(inward: Boolean) {
        // osmdroid otherwise ignores another tap until the first animation ends.
        map.controller.stopAnimation(true)
        val level = map.zoomLevelDouble
        val next = (level + if (inward) 1 else -1).coerceIn(map.minZoomLevel, map.maxZoomLevel)
        // Fix the geographic center through the animation to avoid compounding pixel rounding.
        if (next == level) return
        map.controller.animateTo(zoomCenter, next, Configuration.getInstance().animationSpeedShort.toLong())
    }

    fun stopAnimation() = map.controller.stopAnimation(false)

    fun updateMap(offline: Boolean, renderer: MapScaleRenderer) {
        val online = !offline
        if (map.useDataConnection() == online && scale.renderer === renderer) return
        scale.renderer = renderer
        if (map.useDataConnection() != online) map.setUseDataConnection(online)
        map.invalidate()
    }

    override fun onResume(owner: LifecycleOwner) = map.onResume()
    override fun onPause(owner: LifecycleOwner) = map.onPause()

    open fun release() {
        owner.lifecycle.removeObserver(this)
        stopAnimation()
        map.onDetach()
    }
}
