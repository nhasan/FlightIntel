/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.notams

import android.database.sqlite.SQLiteDatabase
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Nav1

/** Resolve only a reference explicitly named in the NOTAM, and only at the stated distance. */
internal fun StatedReference.resolve(db: SQLiteDatabase): NotamReference? =
    NotamGeometry.matchReference(this, referencesNamed(db, ident))

/** The airports and navaids called [ident], as points a NOTAM may be measured from */
private fun referencesNamed(db: SQLiteDatabase, ident: String): List<NotamReference> {
    val found = ArrayList<NotamReference>()
    db.query(Airports.TABLE_NAME, arrayOf(Airports.REF_LATTITUDE_DEGREES, Airports.REF_LONGITUDE_DEGREES),
        "${Airports.FAA_CODE} = ?", arrayOf(ident), null, null, null).use { c ->
        while (c.moveToNext()) {
            if (!c.isNull(0) && !c.isNull(1)) found += NotamReference(ident, NotamPosition(c.getDouble(0), c.getDouble(1)), true)
        }
    }
    db.query(Nav1.TABLE_NAME, arrayOf(Nav1.NAVAID_TYPE, Nav1.REF_LATTITUDE_DEGREES, Nav1.REF_LONGITUDE_DEGREES),
        "${Nav1.NAVAID_ID} = ?", arrayOf(ident), null, null, null).use { c ->
        while (c.moveToNext()) {
            if (c.isNull(1) || c.isNull(2)) continue
            // Such as HLN VORTAC
            val name = listOfNotNull(ident, c.getString(0)?.trim()?.ifEmpty { null }).joinToString(" ")
            found += NotamReference(name, NotamPosition(c.getDouble(1), c.getDouble(2)), false)
        }
    }
    return found
}
