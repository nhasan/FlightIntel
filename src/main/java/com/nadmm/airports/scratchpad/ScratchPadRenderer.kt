/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.scratchpad

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

internal data class PadStyle(
    val paper: Color, val ink: Color, val density: Float, val label: TextStyle,
    val fonts: FontFamily.Resolver, val locales: LocaleList,
) {
    fun legacySize(mask: ImageBitmap?) = mask?.let { PadSize.fromPixels(it.width, it.height, density) }
}

/** Freeze the whole page, independently of the visible window and later edits. */
internal class ScratchPadImage(
    private val template: ScratchPadTemplate,
    private val form: PadSize,
    private val style: PadStyle,
    private val snapshot: StrokeSnapshot,
    private val legacy: ImageBitmap?,
) {
    fun render(): ImageBitmap {
        val page = form.including(snapshot.strokes, style.legacySize(legacy))
        val scale = page.exportScale(style.density)
        val [width, height] = page.pixels(scale)
        val renderer = ScratchPadRenderer(style, width, height, scale)
        renderer.drawPage(template, form, page.width, snapshot.strokes, legacy, PadOffset())
        return renderer.image
    }
}

/** Use identical quadratic segments for live ink, saved strokes and exports. */
internal fun Path.addPoint(previous: Offset?, point: Offset) {
    if (previous == null) {
        rewind()
        moveTo(point.x, point.y)
    } else {
        val middle = (previous + point) / 2f
        quadraticTo(previous.x, previous.y, middle.x, middle.y)
    }
}

internal fun DrawScope.drawInk(path: Path, color: Color, width: Float) {
    drawPath(path, color, style = StrokeStyle(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

internal inline fun DrawScope.onPage(scale: Float, offset: PadOffset, draw: DrawScope.() -> Unit) {
    withTransform({
        scale(scale, scale, pivot = Offset.Zero)
        translate(-offset.x, -offset.y)
    }, draw)
}

/** One bitmap for the visible window, or a separate bounded bitmap for a full-page export. */
internal class ScratchPadRenderer(
    private val style: PadStyle, width: Int, height: Int, private val scale: Float = style.density,
) {
    val image = ImageBitmap(width, height)
    private val canvas = Canvas(image)
    private val scope = CanvasDrawScope()
    private val size = Size(width.toFloat(), height.toFloat())
    private val density = Density(1f)
    private val ink = style.ink
    private val rule = ink.copy(alpha = 0x42 / 255f)
    private val tint = ColorFilter.tint(ink)
    private val text = ScratchPadText(style)
    private val path = Path()

    fun drawPage(
        template: ScratchPadTemplate, form: PadSize, width: Float, strokes: List<Stroke>,
        legacy: ImageBitmap?, offset: PadOffset,
    ) = scope.draw(density, LayoutDirection.Ltr, canvas, size) {
        drawRect(style.paper)
        onPage(scale, offset) {
            for (cell in text.layout(template, form)) {
                val box = cell.box
                if (box.left == 0f || box.letter != null) {
                    drawLine(rule, Offset(0f, box.top), Offset(width, box.top), strokeWidth = 1f)
                }
                if (box.left > 0f && box.letter == null) {
                    drawLine(rule, Offset(box.left, box.top), Offset(box.left, box.bottom), strokeWidth = 1f)
                }
                cell.draw(this)
            }
            // Old PNGs are in display pixels. Keep their fractional page bounds at any export scale.
            if (legacy != null) scale(1f / style.density, Offset.Zero) {
                drawImage(legacy, colorFilter = tint)
            }
            for (stroke in strokes) drawStroke(stroke)
        }
    }

    fun append(stroke: Stroke, offset: PadOffset) = scope.draw(density, LayoutDirection.Ltr, canvas, size) {
        onPage(scale, offset) { drawStroke(stroke) }
    }

    private fun DrawScope.drawStroke(stroke: Stroke) {
        val points = stroke.points
        var last = Offset(points[0], points[1])
        if (stroke.size == 1) {
            drawCircle(ink, stroke.width / 2, last)
            return
        }
        path.addPoint(null, last)
        for (i in 2 until points.size step 2) {
            val point = Offset(points[i], points[i + 1])
            path.addPoint(last, point)
            last = point
        }
        path.lineTo(last.x, last.y)
        drawInk(path, ink, stroke.width)
    }
}
