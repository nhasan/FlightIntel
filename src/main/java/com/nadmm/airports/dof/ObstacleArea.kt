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
package com.nadmm.airports.dof

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.provider.BaseColumns
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.DOF
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.data.effectiveEditions
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.PointL

/** An obstacle as loaded for an area: what choosing and drawing it need. */
class ObstacleRow(
    val id: Long,
    val latitude: Double,
    val longitude: Double,
    val aglHeight: Int,
    val mslHeight: Int,
    val type: String,
    val count: Int,
    val lightingCode: String?,
    val markingCode: String?,
    // "O" when the FAA has verified it, "U" when not
    val verification: String?,
    // The FAA's codes for how far off its position and height may be
    val horizontalAccuracy: String?,
    val verticalAccuracy: String?,
    val oasCode: String? = null,
) {
    val isLighted = DofListDataModel.isLighted(lightingCode)
    val typeName = DofListDataModel.typeName(type)

    /**
     * Its position on the map's projection, the same at every zoom, worked
     * out by [ObstacleOverlay] the first time it draws it, so it needn't do
     * the trigonometry for thousands of obstacles each frame.
     */
    var projected: PointL? = null
}

/**
 * The obstacles in [box], tallest first, held so the map can show the tallest
 * in its view as it moves without searching the database each time. Even with
 * the database's index on position, loading a wide area takes a good part of
 * a second; choosing from those held takes a few milliseconds.
 */
internal class ObstacleArea(val box: BoundingBox, private val rows: List<ObstacleRow>) {

    suspend fun visibleIn(view: BoundingBox): List<ObstacleRow> {
        val context = currentCoroutineContext()
        return rows.filterIndexed { index, row ->
            if (index % 4096 == 0) context.ensureActive()
            row.latitude in view.latSouth..view.latNorth && view.includesLongitude(row.longitude)
        }
    }

    companion object {
        suspend fun load(db: SQLiteDatabase, box: BoundingBox): ObstacleArea {
            val context = currentCoroutineContext()
            // The same type and code texts repeat over thousands of rows
            val shared = HashMap<String, String>()
            fun share(text: String?) = text?.let { shared.getOrPut(it) { it } }

            val rows = ArrayList<ObstacleRow>()
            val longitude = DOF.LONGITUDE_DEGREES
            val longitudeRange = if (box.lonWest > box.lonEast) "($longitude >= ? OR $longitude <= ?)"
                else "$longitude BETWEEN ? AND ?"
            db.query(DOF.TABLE_NAME,
                arrayOf(DOF.LATITUDE_DEGREES, DOF.LONGITUDE_DEGREES, DOF.HEIGHT_AGL,
                    DOF.HEIGHT_MSL, DOF.OBSTACLE_TYPE, DOF.COUNT, DOF.LIGHTING_TYPE,
                    DOF.MARKING_TYPE, DOF.VERIFICATION_STATUS, DOF.ACCURACY_HOR,
                    DOF.ACCURACY_VER, BaseColumns._ID, DOF.OAS_CODE),
                "${DOF.LATITUDE_DEGREES} BETWEEN ? AND ? AND $longitudeRange",
                arrayOf(box.latSouth.toString(), box.latNorth.toString(),
                    box.lonWest.toString(), box.lonEast.toString()),
                null, null, null
            ).use { c ->
                rows.ensureCapacity(c.count)
                while (c.moveToNext()) {
                    if (rows.size % 4096 == 0) context.ensureActive()
                    rows.add(ObstacleRow(
                        c.getLong(11), c.getDouble(0), c.getDouble(1), c.getInt(2), c.getInt(3),
                        share(c.getString(4)).orEmpty(), c.getInt(5),
                        share(c.getString(6)), share(c.getString(7)),
                        share(c.getString(8)), share(c.getString(9)), share(c.getString(10)),
                        c.getString(12)?.trim()?.takeIf(String::isNotEmpty)))
                }
            }
            context.ensureActive()
            rows.sortByDescending { it.aglHeight }
            return ObstacleArea(box, rows)
        }
    }
}

private fun BoundingBox.includesLongitude(longitude: Double) =
    if (lonWest <= lonEast) longitude in lonWest..lonEast else longitude >= lonWest || longitude <= lonEast

/** A buffered area may span the date line even when the displayed map does not. */
internal fun BoundingBox.covers(view: BoundingBox): Boolean =
    view.latNorth <= latNorth && view.latSouth >= latSouth &&
        view.longitudeSpanWithDateLine <= longitudeSpanWithDateLine &&
        includesLongitude(view.lonWest) && includesLongitude(view.lonEast)

internal sealed interface ObstacleCatalog

internal enum class ObstacleProblem(val message: String) : ObstacleCatalog {
    UNAVAILABLE("Obstacle data is unavailable."), READ("Unable to load obstacles."),
}

/** Retry missing files even when the other databases are open. A repair may reuse a filename. */
internal fun DatabaseManager.obstacleCatalog(scope: CoroutineScope): ObstacleCatalog {
    val type = DatabaseType.OBSTACLES
    return try {
        val [db, revision] = catalogDatabase(type) ?: return when {
            databaseDirectory == null || type in effectiveEditions(installedFiles(), Instant.now()) -> ObstacleProblem.READ
            else -> ObstacleProblem.UNAVAILABLE
        }
        ObstacleAreaCache(scope, { isCurrent(type, revision) }) { box -> ObstacleArea.load(db, box) }
    } catch (_: SQLiteException) {
        ObstacleProblem.READ
    } catch (_: SecurityException) {
        ObstacleProblem.READ
    } catch (_: IllegalStateException) {
        ObstacleProblem.READ
    }
}

/** Keep one viewport on each side. A new sort, filter or small pan can await the same database read. */
internal class ObstacleAreaCache(
    private val scope: CoroutineScope,
    private val current: () -> Boolean = { true },
    private val read: suspend (BoundingBox) -> ObstacleArea?,
) : ObstacleCatalog {
    private class Pending(val box: BoundingBox, val job: Deferred<ObstacleArea?>)

    private var loaded: ObstacleArea? = null
    private var pending: Pending? = null
    val isCurrent get() = current()

    suspend fun forView(view: BoundingBox): ObstacleArea? {
        if (!isCurrent) return null
        val cached = loaded
        if (cached != null && cached.box.covers(view)) {
            cancelPending()
            return cached
        }
        val load = pending?.takeIf { it.box.covers(view) } ?: start(view)
        val result = load.job.await()?.takeIf { isCurrent }
        if (load === pending) {
            pending = null
            if (result != null) loaded = result
        }
        return result
    }

    private fun start(view: BoundingBox): Pending {
        cancelPending()
        val box = view.increaseByScale(3f)
        val job = scope.async(Dispatchers.IO) {
            try {
                read(box)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SQLiteException) {
                null
            } catch (_: SecurityException) {
                null
            } catch (_: IllegalStateException) {
                // Downloads can replace an open database while its cursor is in use.
                null
            }
        }
        return Pending(box, job).also { pending = it }
    }

    private fun cancelPending() {
        pending?.job?.cancel()
        pending = null
    }

    fun clear() {
        cancelPending()
        loaded = null
    }
}
