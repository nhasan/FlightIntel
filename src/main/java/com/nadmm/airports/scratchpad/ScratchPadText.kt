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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

private const val MARGIN = 6f
private const val MIN_GAP = 2f

/** Position text in page dp. Shrink it within the original cell so existing ink stays in place. */
internal data class PadTextPlacement(val origin: Offset, val scale: Float)

internal fun ScratchPadTemplate.Box.labelPlacement(width: Float, height: Float): PadTextPlacement {
    val availableWidth = right - left - 2 * MARGIN
    val halfHeight = (bottom - top) / 2
    val factor = minOf(1f, availableWidth / width, (halfHeight - MARGIN) / height).coerceAtLeast(0f)
    // On short rows borrow up to 2 dp from the top margin to separate descenders from the writing.
    val inset = (halfHeight - height * factor - MIN_GAP).coerceIn(0f, MARGIN)
    return PadTextPlacement(Offset(left + MARGIN, top + inset), factor)
}

internal fun ScratchPadTemplate.Box.letterPlacement(width: Float, baseline: Float): PadTextPlacement {
    // Allow for the curve of the C reaching slightly below the baseline.
    val factor = minOf(1f, (bottom - top - MARGIN - MIN_GAP) / baseline).coerceAtLeast(0f)
    val x = (ScratchPadTemplate.LETTER_MARGIN - width * factor) / 2
    return PadTextPlacement(Offset(x, top + MARGIN), factor)
}

/** One set of layouts per renderer, independent of the visible window, pen strokes and pan offset. */
internal class ScratchPadText(style: PadStyle) {
    private val measurer = TextMeasurer(style.fonts, style.locales, Density(1f), LayoutDirection.Ltr, cacheSize = 0)
    private val labels = style.label.copy(color = style.ink.copy(alpha = 0xAB / 255f))
    private val letters = style.label.copy(
        color = style.ink.copy(alpha = 0x44 / 255f), fontSize = 32.sp, fontWeight = FontWeight.Bold,
    )
    private var template: ScratchPadTemplate? = null
    private var form: PadSize? = null
    private var cells: List<Cell> = emptyList()

    fun layout(template: ScratchPadTemplate, form: PadSize): List<Cell> {
        if (template != this.template || form != this.form) {
            cells = template.layout(form.width, form.height, 0f).map { Cell(it) }
            this.template = template
            this.form = form
        }
        return cells
    }

    private fun measure(text: String, style: TextStyle) =
        measurer.measure(text, style, softWrap = false, overflow = TextOverflow.Visible)

    inner class Cell(val box: ScratchPadTemplate.Box) {
        private val label = measure(box.label, labels)
        private val position = box.labelPlacement(label.getLineRight(0), label.size.height.toFloat())
        private val letter = box.letter?.let { measure(it, letters) }
        private val center = letter?.let { box.letterPlacement(it.getLineRight(0), it.firstBaseline) }

        fun draw(scope: DrawScope) {
            scope.caption(label, position)
            if (letter != null && center != null) scope.caption(letter, center)
        }
    }

    private fun DrawScope.caption(text: TextLayoutResult, at: PadTextPlacement) {
        if (at.scale > 0f) scale(at.scale, at.origin) { drawText(text, topLeft = at.origin) }
    }
}
