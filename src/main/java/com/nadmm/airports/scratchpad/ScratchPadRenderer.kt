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

package com.nadmm.airports.scratchpad

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withScale
import kotlin.math.max
import kotlin.math.min

internal data class PadStyle(val paper: Int, val ink: Int, val density: Float, val labelSize: Float) {
    fun legacySize(mask: Bitmap?) = mask?.let { PadSize(it.width / density, it.height / density) }
}

/** A snapshot of the whole page, independent of the view, pan position and any edits made during export. */
internal class ScratchPadImage(
    private val template: ScratchPadTemplate,
    private val form: PadSize,
    private val style: PadStyle,
    private val snapshot: StrokeSnapshot,
    private val legacy: Bitmap?,
) {
    fun render(): Bitmap {
        val page = form.including(snapshot.strokes, style.legacySize(legacy))
        val scale = page.exportScale(style.density)
        val [width, height] = page.pixels(scale)
        val image = createBitmap(width, height)
        Canvas(image).withScale(scale, scale) {
            ScratchPadRenderer(style).drawPage(this, template, form, page.width, snapshot.strokes, legacy)
        }
        return image
    }
}

/** The screen and shared PNG use the same drawing code, in page coordinates (dp). */
internal class ScratchPadRenderer(private val colors: PadStyle) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.ink
        this.style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.ink }
    private val rule = Paint().apply {
        color = ColorUtils.setAlphaComponent(colors.ink, 0x42)
        strokeWidth = 1f
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ColorUtils.setAlphaComponent(colors.ink, 0xAB)
    }
    private val letter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ColorUtils.setAlphaComponent(colors.ink, 0x44)
        textSize = 32f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()

    fun drawPage(
        canvas: Canvas, template: ScratchPadTemplate, form: PadSize, width: Float, strokes: List<Stroke>, legacy: Bitmap?,
    ) {
        canvas.drawColor(colors.paper)
        for (box in template.layout(form.width, form.height, 0f)) {
            if (box.left == 0f || box.letter != null) canvas.drawLine(0f, box.top, width, box.top, rule)
            if (box.left > 0f && box.letter == null) {
                canvas.drawLine(box.left, box.top, box.left, box.bottom, rule)
            }
            // Preserve the ink's position when the system text size changes. Fit each label inside its cell.
            label.textSize = colors.labelSize
            val available = max(1f, box.right - box.left - 2 * MARGIN)
            label.textSize *= min(1f, available / label.measureText(box.label))
            canvas.drawText(box.label, box.left + MARGIN, box.top + MARGIN - label.ascent(), label)
            box.letter?.let {
                canvas.drawText(it, ScratchPadTemplate.LETTER_MARGIN / 2, box.top + MARGIN - letter.ascent(), letter)
            }
        }
        if (legacy != null) {
            val size = requireNotNull(colors.legacySize(legacy))
            canvas.drawBitmap(legacy, null, RectF(0f, 0f, size.width, size.height), dot)
        }
        for (stroke in strokes) drawStroke(canvas, stroke)
    }

    fun drawStroke(canvas: Canvas, stroke: Stroke) {
        val pts = stroke.points
        if (stroke.size == 1) {
            canvas.drawCircle(pts[0], pts[1], stroke.width / 2, dot)
            return
        }
        path.rewind()
        path.moveTo(pts[0], pts[1])
        for (i in 2 until pts.size step 2) {
            val x = pts[i - 2]
            val y = pts[i - 1]
            path.quadTo(x, y, (x + pts[i]) / 2, (y + pts[i + 1]) / 2)
        }
        path.lineTo(pts[pts.size - 2], pts.last())
        drawPath(canvas, path, stroke.width)
    }

    fun drawPath(canvas: Canvas, path: Path, width: Float) {
        ink.strokeWidth = width
        canvas.drawPath(path, ink)
    }

    private companion object {
        const val MARGIN = 6f
    }
}
