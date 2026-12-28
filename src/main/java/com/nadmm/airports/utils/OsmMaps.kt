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
package com.nadmm.airports.utils

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import androidx.compose.ui.geometry.Rect
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import androidx.core.view.updateLayoutParams
import com.nadmm.airports.ui.map.mapScaleShift
import java.io.File
import java.util.Locale
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.ScaleBarOverlay

/** Shared setup for the app's OpenStreetMap maps. */
object OsmMaps {
    // Apply to the popup background only so text and controls stay opaque.
    internal const val POPUP_BACKGROUND_ALPHA = 0.85f

    private const val SCALE_BAR_OFFSET_DP = 12f
    // osmdroid's own offset for the attribution, from the bottom left
    private const val COPYRIGHT_OFFSET_PX = 10

    /**
     * Configures osmdroid. The OSM tile usage policy requires an identifying
     * user agent, and the tile cache stays in app storage so no storage
     * permission is needed. Call before inflating a MapView.
     */
    fun configure(context: Context) {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }
    }

    /**
     * Sets up a map that can survive tab changes. Call [MapView.onDetach]
     * when the map's owner is destroyed.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun setUp(map: MapView) {
        map.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
            // The pager detaches the page from the window when switching tabs
            // and attaches it again later, so the map must outlive that
            setDestroyMode(false)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            // Drags pan the map rather than swipe to the next page or pull to
            // refresh; the tabs still switch pages
            setOnTouchListener { v, _ ->
                v.parent?.requestDisallowInterceptTouchEvent(true)
                false
            }
        }
    }

    /**
     * Adds the scale bar in nautical miles at the bottom right, and the tile
     * attribution at the bottom left. Add them after the map's own overlays
     * and after attaching the map to its container.
     */
    fun addScaleAndAttribution(map: MapView) {
        val scale = NmScaleBarOverlay(map).apply {
            setUnitsOfMeasure(ScaleBarOverlay.UnitsOfMeasure.nautical)
            setAlignBottom(true)
            setAlignRight(true)
        }
        val attribution = CopyrightOverlay(map.context)
        map.overlays.add(scale)
        map.overlays.add(attribution)
        runUnderSystemBars(map, scale, attribution)
    }

    /** Safe part of the full map, in projected pixels. */
    internal fun safeArea(map: MapView): Rect {
        val container = map.parent as? ViewGroup ?: return Rect(0f, 0f, map.width.toFloat(), map.height.toFloat())
        return Rect(
            container.paddingLeft.toFloat(), 0f,
            (map.width - container.paddingRight).toFloat(), (map.height - container.paddingBottom).toFloat(),
        )
    }

    /** Extend tiles under system bars. Keep the scale and attribution inside the safe area. */
    private fun runUnderSystemBars(map: MapView, scale: ScaleBarOverlay, attribution: CopyrightOverlay) {
        val container = map.parent as? ViewGroup ?: return
        val density = map.resources.displayMetrics.density
        val offset = (SCALE_BAR_OFFSET_DP * density).toInt()
        container.clipToPadding = false
        var applied: Insets? = null
        fun positionScale() {
            val safe = safeArea(map)
            val shift = mapScaleShift(safe.width / density, safe.height / density)
            scale.setScaleBarOffset(
                offset + container.paddingRight + (shift * density).toInt(), offset + container.paddingBottom,
            )
        }
        map.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> positionScale() }
        // Compose can consume the window insets before they reach an embedded AndroidView.
        // All maps reach the window's sides and bottom, so read those edges at the root.
        fun applyBars(insets: WindowInsetsCompat) {
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            if (bars == applied) return
            applied = bars
            container.setPadding(bars.left, 0, bars.right, bars.bottom)
            map.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = -bars.left
                rightMargin = -bars.right
                bottomMargin = -bars.bottom
            }
            positionScale()
            attribution.setOffset(COPYRIGHT_OFFSET_PX + bars.left, COPYRIGHT_OFFSET_PX + bars.bottom)
            map.invalidate()
        }
        ViewCompat.setOnApplyWindowInsetsListener(container) { v, insets ->
            applyBars(ViewCompat.getRootWindowInsets(v) ?: insets)
            insets
        }
        container.doOnAttach {
            ViewCompat.getRootWindowInsets(it)?.let(::applyBars)
            ViewCompat.requestApplyInsets(it)
        }
    }

    /**
     * The scale bar labeled to the nearest 0.1 NM. osmdroid rounds to whole
     * NM from 5 NM up; below 0.1 NM it keeps osmdroid's label in feet.
     */
    private class NmScaleBarOverlay(map: MapView) : ScaleBarOverlay(map) {
        override fun scaleBarLengthText(meters: Double): String {
            val nm = meters / GeoUtils.METERS_PER_NAUTICAL_MILE
            return if (nm >= 0.1) String.format(Locale.getDefault(), "%.1f nm", nm)
            else super.scaleBarLengthText(meters)
        }
    }
}
