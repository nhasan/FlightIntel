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

package com.nadmm.airports.wx

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

internal enum class ChartProduct(
    val folder: String, val cacheDirectory: String, private val mimeType: String, val aspectRatio: Float,
    val maxAge: Duration = 30.minutes, val source: String = "NOAA Aviation Weather Center",
) {
    GFA("gfa", "wx/gfa", "image/png", 1500f / 1050f),
    SIGMET("sigmet", "wx/airsigmet", "image/gif", 1000f / 720f),
    ICING("icing", "wx/icing", "image/gif", 1000f / 720f),
    PROG("progs", "wx/progchart", "image/gif", 1000f / 720f, 3.hours, "NOAA Weather Prediction Center");

    fun accepts(mime: String, width: Int, height: Int) =
        mime == mimeType && width > 0 && height > 0 && width.toLong() * height <= 16_000_000
}

internal sealed interface WeatherChart {
    val product: ChartProduct
    val fileName: String
    val cacheName get() = fileName
    val description: String
    val path get() = "/data/products/${product.folder}/$fileName"

    // Charts covering the same area can share the full-screen viewport.
    val zoomKey: String get() = product.folder
}

internal enum class SigmetCategory(val label: String, code: String, override val description: String) : WeatherChart {
    ALL("All", "all", "All active SIGMETs"),
    CONVECTIVE("Convective", "cb", "Convective SIGMETs and Outlooks"),
    ICING("Icing", "ic", "Icing SIGMETs"),
    IFR("IFR", "if", "IFR SIGMETs"),
    TURBULENCE("Turbulence", "tb", "Turbulence SIGMETs");

    override val product get() = ChartProduct.SIGMET
    override val fileName = "sigmet_$code.gif"
}

internal data class ChartState<T : Any>(
    val chart: WeatherChart,
    val image: T? = null,
    val fetched: Long = 0,
    val status: ReportStatus = ReportStatus.NOT_FETCHED,
) {
    val loading get() = status == ReportStatus.NOT_FETCHED

    fun isFresh(now: Long) = image != null && fetched > 0 &&
        now - fetched in 0 until chart.product.maxAge.inWholeMilliseconds

    // A previous image may stay visible during refresh only for the exact same chart.
    fun beginLoad(next: WeatherChart): ChartState<T> =
        if (next == chart) copy(status = ReportStatus.NOT_FETCHED) else ChartState(next)
}
