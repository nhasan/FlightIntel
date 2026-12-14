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

/**
 * A form drawn faintly behind the ink on the scratch pad, to copy a clearance
 * or an ATIS into. Each has its own pad, kept in [fileName].
 */
enum class ScratchPadTemplate(
    val title: String,
    val fileName: String,
    private val rows: List<Row>,
) {
    BLANK("Blank", "scratchpad.strokes", emptyList()),

    CLEARANCE(
        "Clearance", "scratchpad-clearance.strokes", listOf(
            Row(1f, Cell("Clearance limit", letter = "C")),
            Row(2f, Cell("Route", letter = "R")),
            Row(1.5f, Cell("Altitude / expect", letter = "A")),
            Row(1f, Cell("Departure frequency", letter = "F")),
            Row(1f, Cell("Transponder", letter = "T")),
            Row(1.5f, Cell("Notes")),
        )
    ),

    ATIS(
        "ATIS", "scratchpad-atis.strokes", listOf(
            Row(1f, Cell("Information"), Cell("Time")),
            Row(1f, Cell("Wind"), Cell("Visibility")),
            Row(1f, Cell("Sky condition")),
            Row(1f, Cell("Temperature"), Cell("Dew point"), Cell("Altimeter", 1.4f)),
            Row(1f, Cell("Approach / runway")),
            Row(2f, Cell("Remarks / NOTAMs")),
        )
    );

    /** A box to write in: [label] at its top, [letter] large in a margin to its left */
    class Cell(val label: String, val weight: Float = 1f, val letter: String? = null)

    /** A row of boxes, as tall as its share, [weight], of the page */
    class Row(val weight: Float, vararg val cells: Cell)

    /** Where a box is on the page, in dp; [left] is after any letter's margin */
    data class Box(
        val label: String,
        val letter: String?,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    )

    /**
     * The boxes on a page [width] by [height] dp, starting [top] dp down,
     * below the toolbar; the rows share the height by weight.
     */
    fun layout(width: Float, height: Float, top: Float): List<Box> {
        val total = rows.sumOf { it.weight.toDouble() }.toFloat()
        if (total == 0f || height <= top) return emptyList()
        val unit = (height - top) / total
        val boxes = ArrayList<Box>()
        var y = top
        for (row in rows) {
            val bottom = y + row.weight * unit
            val margin = if (row.cells.any { it.letter != null }) LETTER_MARGIN else 0f
            val cellsWeight = row.cells.sumOf { it.weight.toDouble() }.toFloat()
            var x = margin
            for (cell in row.cells) {
                val right = x + (width - margin) * cell.weight / cellsWeight
                boxes += Box(cell.label, cell.letter, x, y, right, bottom)
                x = right
            }
            y = bottom
        }
        return boxes
    }

    companion object {
        /** The margin a row's letter takes, as for C, R, A, F and T, in dp */
        const val LETTER_MARGIN = 40f

        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: BLANK
    }
}
