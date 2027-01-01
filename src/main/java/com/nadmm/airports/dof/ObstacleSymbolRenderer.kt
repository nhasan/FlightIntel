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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.nadmm.airports.ui.map.ENLARGED_OBSTACLE_SCALE
import com.nadmm.airports.ui.map.FacilityLayers
import com.nadmm.airports.ui.map.ObstacleMark
import com.nadmm.airports.ui.map.TALL_OBSTACLE_AGL_FT
import kotlin.math.ceil

internal val ObstacleRow.tall get() = aglHeight >= TALL_OBSTACLE_AGL_FT

/** Pixel dimensions about the projected base of the symbol. Only the geometry grows with emphasis. */
internal class ObstacleSymbol(val kind: Int, density: Float, scale: Float) {
    val mark = ObstacleMark(kind and 1 != 0, density, scale)
    val height = mark.height
    val lighted = kind and 2 != 0
    val group = kind and 4 != 0
    val half = mark.half
    val offset = if (group) half * .9f else 0f
    val halfWidth = half + offset
    val gap = if (lighted) 2.5f * density * scale else 0f
    val ray = if (lighted) 4f * density * scale else 0f
    val rays = gap + ray
    val dot = 2f * density * scale
    val halo = 1.5f * density

    // Whole-pixel anchors keep the small cached images aligned with osmdroid's projected points.
    private val padding = dot + halo + 1f
    val anchor = Offset(ceil(halfWidth + rays + padding), ceil(height + rays + padding))
    val widthPx = 2 * anchor.x.toInt()
    val heightPx = anchor.y.toInt() + ceil(padding).toInt()
    val size = Size(widthPx.toFloat(), heightPx.toFloat())

    companion object {
        const val KINDS = 8
    }
}

/** The same eight shapes serve every row, regardless of the size of the viewport. */
internal class ObstacleSymbols(density: Float, scale: Float = 1f) {
    private val shapes = Array(ObstacleSymbol.KINDS) { ObstacleSymbol(it, density, scale) }

    operator fun get(tall: Boolean, lighted: Boolean, group: Boolean): ObstacleSymbol =
        shapes[(if (tall) 1 else 0) or (if (lighted) 2 else 0) or (if (group) 4 else 0)]

    operator fun get(row: ObstacleRow) = get(row.tall, row.isLighted, row.count > 1)
}

internal val NearColor = Color(0xffc62828)
internal val SelectedColor = Color(0xff1565c0)

/** Draw the legend, cached ordinary symbols and emphasized obstacles with identical geometry. */
internal class ObstacleSymbolRenderer(density: Float, graphics: GraphicsContext) {
    val plain = ObstacleSymbols(density)
    val highlighted = ObstacleSymbols(density, 1.3f)
    val enlarged = ObstacleSymbols(density, ENLARGED_OBSTACLE_SCALE)
    val positionRadius = 6f * density

    private val path = Path()
    private val line = stroke(2f * density)
    private val lineHalo = stroke(5f * density)
    private val selectedLine = stroke(2.8f * density)
    private val selectedHalo = stroke(5.8f * density)
    private val outline = Stroke(1.5f * density)

    // Hundreds of nearby obstacles can share the same few highlighted symbols.
    private val ranked = highlights(graphics, near = false)
    private val nearby = highlights(graphics, near = true)

    private fun highlights(graphics: GraphicsContext, near: Boolean) =
        FacilityLayers<ObstacleSymbol, ObstacleSymbol>(graphics, { it }) { shape, base ->
            draw(this, shape, base, near)
        }

    fun drawHighlight(scope: DrawScope, row: ObstacleRow, base: Offset, near: Boolean, accelerated: Boolean) {
        val shape = highlighted[row]
        val bounds = Rect(base - shape.anchor, shape.size)
        val layers = if (near) nearby else ranked
        layers.draw(scope, shape, bounds, base, accelerated)
    }

    fun release() {
        ranked.release()
        nearby.release()
    }

    private fun stroke(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun drawPosition(scope: DrawScope, point: Offset, outlined: Boolean = true) {
        scope.drawCircle(Color(0xff1e88e5), positionRadius, point)
        if (outlined) scope.drawCircle(Color.White, positionRadius, point, style = outline)
    }

    fun draw(
        scope: DrawScope, shape: ObstacleSymbol, base: Offset, near: Boolean = false, selected: Boolean = false,
    ) = with(shape) {
        val color = when {
            selected -> SelectedColor
            near -> NearColor
            else -> Color(0xffe65100)
        }
        val count = if (group) 2 else 1
        val tip = base.y - height
        path.rewind()
        repeat(count) { index ->
            val x = if (index == 0) base.x - offset else base.x + offset
            mark.addTo(path, x, base.y)
            if (lighted) {
                path.moveTo(x, tip - gap)
                path.lineTo(x, tip - gap - ray)
                path.moveTo(x - gap, tip - gap * .6f)
                path.lineTo(x - gap - ray * .8f, tip - gap * .6f - ray * .6f)
                path.moveTo(x + gap, tip - gap * .6f)
                path.lineTo(x + gap + ray * .8f, tip - gap * .6f - ray * .6f)
            }
        }
        scope.drawPath(path, Color.White, style = if (selected) selectedHalo else lineHalo)
        scope.drawPath(path, color, style = if (selected) selectedLine else line)
        repeat(count) { index ->
            val x = if (index == 0) base.x - offset else base.x + offset
            val center = Offset(x, base.y)
            scope.drawCircle(Color.White, dot + halo, center)
            scope.drawCircle(color, dot, center)
        }
    }
}
