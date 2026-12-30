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

package com.nadmm.airports.wx.utils

import androidx.compose.ui.geometry.Offset

/** North points up. Plot units are dp from the station, icon units are percentages from the center. */
internal enum class WindBarbGeometry(
    private val top: Float,
    private val bottom: Float,
    private val span: Float,
    private val length: Float,
    private val minStep: Float,
) {
    PLOT(top = -32f, bottom = 0f, span = 21f, length = 10f, minStep = 1f),
    ICON(top = -36f, bottom = 30.5f, span = 60f, length = 28f, minStep = 4f);

    private fun step(barb: WindBarb) = span / maxOf(5f, barb.pennants * 1.5f + barb.feathers)

    // Tight groups of pennants and feathers need a thinner line to stay distinct.
    fun strokeWidth(barb: WindBarb) = if (this == PLOT) 2.2f else minOf(6.2f, step(barb) * .8f)

    /** Trace the same endpoints for drawing and map collision checks. */
    inline fun trace(
        barb: WindBarb,
        line: (Offset, Offset) -> Unit,
        pennant: (Offset, Offset, Offset) -> Unit,
    ) {
        val step = step(barb)
        // Bound the work even if a damaged report contains an implausible speed.
        if (barb.knots <= 0 || step < minStep) return

        // In a standalone icon, leave room above the staff for the tip of the first feather.
        var y = if (this == ICON && barb.pennants == 0) top + step else top
        line(Offset(0f, bottom), Offset(0f, y))
        repeat(barb.pennants) {
            pennant(Offset(0f, y), Offset(length, y), Offset(0f, y + step * 1.25f))
            y += step * 1.5f
        }
        if (this == ICON && barb.pennants > 0) y += step * .5f
        // A lone half barb sits one space in from the tip.
        if (barb.pennants == 0 && barb.fullBarbs == 0) y += step
        repeat(barb.feathers) { index ->
            val fraction = if (index == barb.fullBarbs) .5f else 1f
            line(Offset(0f, y), Offset(length * fraction, y - step * fraction))
            y += step
        }
    }

    companion object {
        const val PLOT_HALO_WIDTH = 4.8f
    }
}
