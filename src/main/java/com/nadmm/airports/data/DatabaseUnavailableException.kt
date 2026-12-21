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

package com.nadmm.airports.data

import kotlinx.coroutines.CancellationException

/**
 * A database a screen asked for can't be opened, as while shared storage
 * is unavailable or after a file was damaged. The screen has already sent
 * the user to fix it, so the query that asked is cancelled without crashing
 * the app: thrown in a coroutine, it ends that coroutine quietly.
 */
class DatabaseUnavailableException(type: String) :
    CancellationException("The $type database can't be opened")
