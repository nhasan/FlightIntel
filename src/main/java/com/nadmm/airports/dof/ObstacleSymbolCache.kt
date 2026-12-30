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

package com.nadmm.airports.dof

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.LayoutDirection

/** Rasterize a plain symbol once at display density, even if thousands of rows share it. */
internal class ObstacleSymbolCache(private val renderer: ObstacleSymbolRenderer) {
    private val images = arrayOfNulls<ImageBitmap>(ObstacleSymbol.KINDS)
    private val offscreen = CanvasDrawScope()
    // Every cached image has the same opacity and filtering, even in a view with thousands of symbols.
    private val paint = Paint()

    fun draw(scope: DrawScope, row: ObstacleRow, base: Offset) {
        val shape = renderer.plain[row]
        val image = images[shape.kind] ?: ImageBitmap(shape.widthPx, shape.heightPx).also {
            offscreen.draw(scope, LayoutDirection.Ltr, Canvas(it), shape.size) {
                renderer.draw(this, shape, shape.anchor)
            }
            images[shape.kind] = it
        }
        scope.drawContext.canvas.drawImage(image, base - shape.anchor, paint)
    }

    fun clear() = images.fill(null)
}
