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

import androidx.lifecycle.ViewModel

/**
 * The pads that couldn't be read on this visit, kept through rotation to draw
 * on and share. They're never saved, even once storage returns, so what's
 * stored stays intact and is read again on the next visit.
 */
class ScratchPadViewModel : ViewModel() {
    val unsaved = HashMap<ScratchPadTemplate, ScratchPadStrokes>()
}
