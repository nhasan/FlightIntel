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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.text.rememberTextMeasurer

internal val SectionalInk = Color(0xff17212b)

internal interface SectionalSymbols<M : SectionalMarker> {
    fun draw(scope: DrawScope, marker: M)
    fun labelColor(marker: M): Color
}

@Composable
internal fun <M : SectionalMarker> rememberSectionalPainter(symbols: SectionalSymbols<M>): FacilityPainter<M> {
    val graphics = LocalGraphicsContext.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    return remember(symbols, graphics, measurer) {
        SectionalPainter(symbols, SectionalText(measurer), graphics)
    }
}

/** The symbol stays over its coordinates even when the label moves, changes detail or disappears. */
private class SectionalPainter<M : SectionalMarker>(
    symbols: SectionalSymbols<M>, private val text: SectionalText, graphics: GraphicsContext,
) : FacilityPainter<M> {
    private val icons = FacilityLayers<M, M>(graphics, { it }) { marker, center ->
        translate(center.x, center.y) { symbols.draw(this, marker) }
    }
    private val labels = FacilityLayers<M, SectionalBlock>(graphics, { it.visibleBlock }) { marker, center ->
        text.draw(this, marker.block, center, symbols.labelColor(marker))
    }

    override fun layout(
        visible: List<M>, viewport: Rect, zoom: Double, origin: Offset?, selected: String?, card: Rect?,
    ) {
        layoutSectionalLabels(visible, viewport, origin, selected, zoom, text.measure, card)
        icons.retain(visible)
        labels.retain(visible)
    }

    override fun draw(scope: DrawScope, marker: M, selected: Boolean, hardwareAccelerated: Boolean) {
        if (selected) {
            scope.drawCircle(Color.White, SELECTED_RADIUS, marker.center)
            scope.drawCircle(SectionalInk, 13.5f, marker.center)
        }
        val icon = if (selected) Rect(marker.center, marker.symbolRadius) else marker.symbol
        icons.draw(scope, marker, icon, marker.center, hardwareAccelerated)
        labels.draw(scope, marker, marker.bounds, marker.bounds.center, hardwareAccelerated)
    }

    override fun release() {
        icons.release()
        labels.release()
    }
}
