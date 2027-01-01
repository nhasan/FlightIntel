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

package com.nadmm.airports.aeronav

import android.database.sqlite.SQLiteDatabase
import com.nadmm.airports.data.DatabaseManager.Dafd
import com.nadmm.airports.data.DatabaseManager.DafdCycle
import com.nadmm.airports.data.DownloadDates
import com.nadmm.airports.utils.remainingTime
import java.time.Duration

/** Supplements use an FAA edition directory. A Class B graphic has a stable URL and a one-day cache. */
internal data class Publication(
    val name: String, val title: String, val cycle: ProcedureCycle? = null, val detail: String = "",
) {
    val directory get() = if (cycle == null) "classb" else "dafd"
    val remotePath get() = if (cycle == null) "/visual/vfr_class_B/$name" else "/afd/${cycle.code}/$name"
}

internal data class SupplementIndex(val cycle: ProcedureCycle, val pages: List<Publication>)

private val regions = mapOf(
    "ak" to "Alaska", "ec" to "East Central", "nc" to "North Central", "ne" to "Northeast",
    "nw" to "Northwest", "pac" to "Pacific", "sc" to "South Central", "se" to "Southeast", "sw" to "Southwest",
)

private val pageName = Regex("""([a-z]+)_(\d+)_[a-z0-9]+\.pdf""", RegexOption.IGNORE_CASE)

/** Preserve FAA order, including airports with a second regional listing. Old indexes have only main pages. */
internal fun supplementIndex(cycle: ProcedureCycle, names: List<String>): SupplementIndex {
    val pages = names.filter { it.isFileName() && it.endsWith(".pdf", ignoreCase = true) }.distinct()
    val notices = pages.count { "_notices_" in it.lowercase() }
    return SupplementIndex(cycle, pages.map { name ->
        val region = regions[name.substringBefore('_').lowercase()].orEmpty()
        if ("_notices_" in name.lowercase()) {
            Publication(name, "Supplement notices", cycle, if (notices > 1) region else "")
        } else {
            val number = pageName.matchEntire(name)?.groupValues?.get(2)
            val detail = listOfNotNull(region.ifBlank { null }, number?.let { "Page $it" }).joinToString(" · ")
            Publication(name, "Chart Supplement", cycle, detail)
        }
    })
}

internal fun SQLiteDatabase.supplementIndex(faa: String): SupplementIndex? {
    val cycle = query(
        DafdCycle.TABLE_NAME, arrayOf(DafdCycle.AFD_CYCLE, DafdCycle.FROM_DATE, DafdCycle.TO_DATE),
        null, null, null, null, null,
    ).use { cursor ->
        if (!cursor.moveToFirst()) return null
        chartCycle(cursor.getString(0), cursor.getString(1), cursor.getString(2)) ?: return null
    }
    val names = query(
        Dafd.TABLE_NAME, arrayOf(Dafd.PDF_NAME), "${Dafd.FAA_CODE} = ?", arrayOf(faa), null, null, "_id",
    ).use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.getString(0).orEmpty().trim()) }
    }
    return supplementIndex(cycle, names)
}

internal fun ProcedureCycle.supplementDate(dates: DownloadDates): String {
    val upcoming = dates.now < starts
    if (dates.now >= expires) return "Expired ${dates.at(expires)}"
    val target = if (upcoming) starts else expires
    val action = if (upcoming) "Effective" else "Expires"
    val left = remainingTime(Duration.between(dates.now, target))
    return if (left == null) "$action ${dates.at(target)}" else "$action in $left"
}
