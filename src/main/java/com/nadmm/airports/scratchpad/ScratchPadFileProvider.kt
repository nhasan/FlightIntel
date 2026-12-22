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

import androidx.core.content.FileProvider

/**
 * Shares scratch pad images from the app cache under an authority of its own.
 * FileProvider keeps the roots it finds on first use for each authority, so
 * sharing a pad while shared storage is unavailable would otherwise leave the
 * external roots for PDFs and checklists out until the process restarts.
 */
class ScratchPadFileProvider : FileProvider() {
    companion object {
        const val AUTHORITY = "com.nadmm.airports.scratchpad.fileprovider"
    }
}
